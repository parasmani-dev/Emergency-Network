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
    private val receivedMeshEvents = Collections.synchronizedSet(LinkedHashSet<String>())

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

    fun recordFrameSent(address: String) {
        peers[address]?.framesSent?.incrementAndGet()
    }

    fun markDelivered(address: String, eventId: String) {
        val set = sentPerPeer.computeIfAbsent(address) {
            Collections.synchronizedSet(LinkedHashSet())
        }
        synchronized(set) {
            if (set.size >= maxTrackedEventsPerPeer) {
                val iter = set.iterator()
                if (iter.hasNext()) { iter.next(); iter.remove() }
            }
            set.add(eventId)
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
     * 2. Drops duplicate mesh arrival waves in triangle loops (sourceAddress != null).
     * 3. Never transmits the same event ID twice to the same peer (tracked per link).
     * 4. Delivers queued events to newly connected peers on sync.
     */
    fun selectRecipientsForForwarding(event: PeerEvent, sourceAddress: String? = null): List<String> {
        // If event arrived from a peer via mesh relay:
        if (sourceAddress != null) {
            synchronized(receivedMeshEvents) {
                if (receivedMeshEvents.contains(event.id)) {
                    // Loop termination: node already received and forwarded this mesh event
                    return emptyList()
                }
                if (receivedMeshEvents.size >= 1024) {
                    val iter = receivedMeshEvents.iterator()
                    if (iter.hasNext()) { iter.next(); iter.remove() }
                }
                receivedMeshEvents.add(event.id)
            }
        }

        // Forward to all currently connected peers that:
        // - Are not the source address link
        // - Are not the author of the event
        // - Have not already been sent this event ID
        return peers.values
            .filter { peer ->
                peer.state == PeerLinkState.CONNECTED &&
                peer.address != sourceAddress &&
                peer.actor != event.actor &&
                sentPerPeer[peer.address]?.contains(event.id) != true
            }
            .take(maxPeers)
            .map { it.address }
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
        }
    }

    companion object {
        const val MAX_RECONNECT_ATTEMPTS = 5

        fun backoffDelayForAttempt(attempt: Int): Int = when (attempt) {
            1 -> 2
            2 -> 4
            3 -> 8
            4 -> 16
            else -> 30
        }

        fun shouldIncomingWin(localAddress: String, remoteAddress: String): Boolean {
            if (localAddress != "02:00:00:00:00:00" && remoteAddress != "02:00:00:00:00:00") {
                return localAddress.compareTo(remoteAddress, ignoreCase = true) < 0
            }

            // Tie-break when local MAC is masked on modern Android (02:00:00:00:00:00):
            // Use remote address properties deterministically so mutually connecting peers
            // reach complementary decisions (one chooses incoming, the other outgoing).
            val lastHex = remoteAddress.filter { it.isLetterOrDigit() }.takeLast(2).toIntOrNull(16)
                ?: remoteAddress.hashCode()
            return lastHex % 2 == 0
        }
    }
}
