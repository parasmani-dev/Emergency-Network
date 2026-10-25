package org.emergencynetwork.app.peer

import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

enum class PeerLinkState {
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    DISCONNECTED
}

data class PeerLinkInfo(
    val address: String,
    val name: String,
    val state: PeerLinkState,
    val actor: String? = null,
    val framesSent: Int = 0,
    val framesReceived: Int = 0,
    val reconnectAttempt: Int = 0,
    val nextRetrySec: Int = 0,
    val lastReadEpochMs: Long = 0L
)

/**
 * Pure, bounded mesh router and loop-prevention engine.
 * Decoupled from Android Bluetooth hardware APIs so graph topologies (A-B-C, triangles, partitions)
 * can be deterministically verified in automated tests.
 */
class GroupRouter(
    val localNodeId: String,
    private val maxPeers: Int = 4,
    private val maxTrackedEventsPerPeer: Int = 512
) {
    private val peers = ConcurrentHashMap<String, MutablePeerState>()
    private val sentPerPeer = ConcurrentHashMap<String, MutableSet<String>>()
    private val seenEventIds = Collections.synchronizedSet(LinkedHashSet<String>())

    private class MutablePeerState(
        val address: String,
        @Volatile var name: String,
        @Volatile var state: PeerLinkState,
        @Volatile var actor: String? = null,
        val framesSent: AtomicInteger = AtomicInteger(0),
        val framesReceived: AtomicInteger = AtomicInteger(0),
        @Volatile var reconnectAttempt: Int = 0,
        @Volatile var nextRetrySec: Int = 0,
        @Volatile var lastReadEpochMs: Long = System.currentTimeMillis()
    )

    fun registerPeer(address: String, name: String, state: PeerLinkState = PeerLinkState.CONNECTING) {
        val entry = peers.computeIfAbsent(address) {
            MutablePeerState(address, name, state)
        }
        entry.name = name
        entry.state = state
        sentPerPeer.computeIfAbsent(address) {
            Collections.synchronizedSet(LinkedHashSet())
        }
    }

    fun updatePeerState(address: String, state: PeerLinkState, reconnectAttempt: Int = 0, nextRetrySec: Int = 0) {
        peers[address]?.let {
            it.state = state
            it.reconnectAttempt = reconnectAttempt
            it.nextRetrySec = nextRetrySec
        }
    }

    fun setPeerActor(address: String, actor: String) {
        peers[address]?.actor = actor
    }

    fun recordFrameReceived(address: String) {
        peers[address]?.let {
            it.framesReceived.incrementAndGet()
            it.lastReadEpochMs = System.currentTimeMillis()
        }
    }

    fun removePeer(address: String) {
        peers.remove(address)
        sentPerPeer.remove(address)
    }

    /**
     * Determines which connected peers should receive this event.
     * Guaranteed invariants:
     * 1. Never echoes back to the link that provided the event (sourceAddress).
     * 2. Drops events that this node has already processed (loop prevention in triangles).
     * 3. Never transmits the same event ID twice to the same peer.
     * 4. Bounded tracking set per peer to prevent memory growth.
     */
    fun selectRecipientsForForwarding(event: PeerEvent, sourceAddress: String? = null): List<String> {
        // Loop prevention: If this node has already processed this event, drop immediately
        synchronized(seenEventIds) {
            if (seenEventIds.contains(event.id)) {
                return emptyList()
            }
            if (seenEventIds.size >= maxTrackedEventsPerPeer * 2) {
                val it = seenEventIds.iterator()
                if (it.hasNext()) {
                    it.next()
                    it.remove()
                }
            }
            seenEventIds.add(event.id)
        }

        // Mark that sourceAddress already has this event
        if (sourceAddress != null) {
            sentPerPeer.computeIfAbsent(sourceAddress) {
                Collections.synchronizedSet(LinkedHashSet())
            }.add(event.id)
        }

        val recipients = mutableListOf<String>()
        for ((address, peer) in peers) {
            if (peer.state != PeerLinkState.CONNECTED) continue
            if (sourceAddress != null && address == sourceAddress) continue

            val sentSet = sentPerPeer.computeIfAbsent(address) {
                Collections.synchronizedSet(LinkedHashSet())
            }

            synchronized(sentSet) {
                if (!sentSet.contains(event.id)) {
                    if (sentSet.size >= maxTrackedEventsPerPeer) {
                        val iterator = sentSet.iterator()
                        if (iterator.hasNext()) {
                            iterator.next()
                            iterator.remove()
                        }
                    }
                    sentSet.add(event.id)
                    peer.framesSent.incrementAndGet()
                    recipients.add(address)
                }
            }
        }
        return recipients
    }

    fun snapshotPeers(): List<PeerLinkInfo> {
        return peers.values.map {
            PeerLinkInfo(
                address = it.address,
                name = it.name,
                state = it.state,
                actor = it.actor,
                framesSent = it.framesSent.get(),
                framesReceived = it.framesReceived.get(),
                reconnectAttempt = it.reconnectAttempt,
                nextRetrySec = it.nextRetrySec,
                lastReadEpochMs = it.lastReadEpochMs
            )
        }.sortedBy { it.address }
    }

    companion object {
        val BACKOFF_DELAYS_SEC = listOf(2, 4, 8, 16, 30)
        const val MAX_RECONNECT_ATTEMPTS = 5

        fun backoffDelayForAttempt(attempt: Int): Int {
            val idx = (attempt - 1).coerceIn(0, BACKOFF_DELAYS_SEC.size - 1)
            return BACKOFF_DELAYS_SEC[idx]
        }

        /**
         * Deterministic tie-breaking for simultaneous bidirectional connection attempts.
         * Returns true if the incoming connection wins and the outgoing pending attempt should be aborted.
         */
        fun shouldIncomingWin(localAddress: String, remoteAddress: String): Boolean {
            if (localAddress.isBlank() || localAddress == "02:00:00:00:00:00") return true
            return remoteAddress > localAddress
        }
    }
}
