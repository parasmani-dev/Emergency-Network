package org.emergencynetwork.app.peer

import android.annotation.SuppressLint
import android.bluetooth.*
import java.io.*
import java.util.UUID
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Paired, authenticated RFCOMM sockets with multi-hop relaying,
 * bounded duplicate prevention, simultaneous connection tie-breaking,
 * and bounded exponential backoff reconnection.
 *
 * No insecure socket fallback, GPS, Internet, or uncalibrated diagnostic claims.
 */
@SuppressLint("MissingPermission")
class BluetoothPeers(
    private val adapter: BluetoothAdapter,
    private val snapshot: () -> List<PeerEvent>,
    private val receive: (PeerEvent, String) -> Unit,
    private val changed: (String) -> Unit,
    private val approve: (BluetoothDevice, (Boolean) -> Unit) -> Unit,
    val router: GroupRouter = GroupRouter(runCatching { adapter.address }.getOrNull() ?: UUID.randomUUID().toString()),
    private val createHandshake: (() -> PeerEvent?)? = null
) : Closeable {
    private val running = AtomicBoolean(false)
    private val pool = Executors.newFixedThreadPool(12)
    private val timer = Executors.newSingleThreadScheduledExecutor()
    private val links = ConcurrentHashMap<String, Link>()
    private val pending = ConcurrentHashMap<String, BluetoothSocket>()
    private val approvedDevices = ConcurrentHashMap<String, BluetoothDevice>()
    private val reconnectTasks = ConcurrentHashMap<String, ScheduledFuture<*>>()

    @Volatile private var server: BluetoothServerSocket? = null
    private val uuid = UUID.fromString("469b7ed9-c224-40ac-a3e7-61d954aa701c")

    fun start() {
        if (!running.compareAndSet(false, true)) return
        try {
            server = adapter.listenUsingRfcommWithServiceRecord("EmergencyNetworkPeer1", uuid)
        } catch (e: Exception) {
            running.set(false)
            throw e
        }
        pool.execute {
            while (running.get()) {
                try {
                    val socket = server?.accept() ?: break
                    val device = socket.remoteDevice
                    val address = device.address

                    // Capacity check
                    if (links.size + pending.size >= 4) {
                        socket.close()
                        continue
                    }

                    // Simultaneous connection tie-breaking
                    if (pending.containsKey(address)) {
                        val localAddr = runCatching { adapter.address }.getOrNull() ?: ""
                        if (GroupRouter.shouldIncomingWin(localAddr, address)) {
                            // Incoming wins: abort pending outgoing attempt
                            val outgoingSocket = pending.remove(address)
                            runCatching { outgoingSocket?.close() }
                        } else {
                            // Outgoing wins: reject incoming socket
                            runCatching { socket.close() }
                            continue
                        }
                    }

                    if (links.containsKey(address)) {
                        runCatching { socket.close() }
                        continue
                    }

                    pending[address] = socket
                    router.registerPeer(address, device.name ?: "Peer", PeerLinkState.CONNECTING)

                    val decision = CompletableFuture<Boolean>()
                    approve(device) { decision.complete(it) }

                    try {
                        if (decision.get(30, TimeUnit.SECONDS)) {
                            approvedDevices[address] = device
                            attach(socket, device.name ?: "Peer")
                        } else {
                            socket.close()
                            router.updatePeerState(address, PeerLinkState.DISCONNECTED)
                        }
                    } catch (_: Exception) {
                        runCatching { socket.close() }
                        router.updatePeerState(address, PeerLinkState.DISCONNECTED)
                    } finally {
                        pending.remove(address, socket)
                    }
                } catch (_: IOException) {
                    if (running.get()) changed("Bluetooth listening stopped; tap Stop, then Start again.")
                    break
                }
            }
        }

        // Heartbeat and dead-link eviction
        timer.scheduleAtFixedRate({
            links.values.forEach { link ->
                val now = System.nanoTime()
                if (now - link.lastRead > TimeUnit.SECONDS.toNanos(75) ||
                    (link.writeStarted != 0L && now - link.writeStarted > TimeUnit.SECONDS.toNanos(25))
                ) {
                    link.close()
                } else {
                    link.offer(null)
                }
            }
        }, 20, 20, TimeUnit.SECONDS)

        changed("Listening. Pair phones in Android Bluetooth settings, then connect one phone to the other.")
    }

    fun connect(device: BluetoothDevice) {
        check(running.get()) { "Start Bluetooth sharing first" }
        reconnectTasks.remove(device.address)?.cancel(false)
        initiateConnect(device, attempt = 0)
    }

    private fun initiateConnect(device: BluetoothDevice, attempt: Int) {
        val address = device.address
        synchronized(this) {
            require(links.size + pending.size < 4) { "Maximum four direct connections" }
            if (links.containsKey(address) || pending.containsKey(address)) return
            try {
                pending[address] = device.createRfcommSocketToServiceRecord(uuid)
            } catch (e: Exception) {
                router.updatePeerState(address, PeerLinkState.DISCONNECTED)
                throw e
            }
        }

        router.registerPeer(address, device.name ?: "Peer", PeerLinkState.CONNECTING)
        val socket = pending[address] ?: return

        // 25 second connection timeout
        timer.schedule({
            if (pending[address] === socket) runCatching { socket.close() }
        }, 25, TimeUnit.SECONDS)

        pool.execute {
            try {
                socket.connect()
                approvedDevices[address] = device
                attach(socket, device.name ?: "Peer")
            } catch (_: Exception) {
                runCatching { socket.close() }
                pending.remove(address, socket)
                if (running.get() && approvedDevices.containsKey(address)) {
                    scheduleReconnect(device, attempt + 1)
                } else {
                    router.updatePeerState(address, PeerLinkState.DISCONNECTED)
                    changed("Connection failed. Both apps must be listening; check Bluetooth pairing and permissions.")
                }
            } finally {
                pending.remove(address, socket)
            }
        }
    }

    private fun scheduleReconnect(device: BluetoothDevice, attempt: Int) {
        val address = device.address
        if (!running.get() || !approvedDevices.containsKey(address)) return
        if (links.containsKey(address) || pending.containsKey(address)) return

        if (attempt > GroupRouter.MAX_RECONNECT_ATTEMPTS) {
            router.updatePeerState(address, PeerLinkState.DISCONNECTED, reconnectAttempt = attempt, nextRetrySec = 0)
            changed("Peer ${device.name ?: address} disconnected. Max reconnect attempts reached (5); tap Connect to retry.")
            return
        }

        val delaySec = GroupRouter.backoffDelayForAttempt(attempt)
        router.updatePeerState(address, PeerLinkState.RECONNECTING, reconnectAttempt = attempt, nextRetrySec = delaySec)
        changed("Peer disconnected. Reconnecting to ${device.name ?: address} in ${delaySec}s (attempt $attempt/5)…")

        val future = timer.schedule({
            reconnectTasks.remove(address)
            if (running.get() && approvedDevices.containsKey(address) && !links.containsKey(address) && !pending.containsKey(address)) {
                initiateConnect(device, attempt)
            }
        }, delaySec.toLong(), TimeUnit.SECONDS)

        reconnectTasks[address] = future
    }

    @Synchronized private fun attach(socket: BluetoothSocket, peerName: String) {
        val address = socket.remoteDevice.address
        if (!running.get() || links.size >= 4 || links.containsKey(address)) {
            socket.close()
            return
        }
        val link = Link(address, socket)
        links[address] = link
        router.registerPeer(address, peerName, PeerLinkState.CONNECTED)

        pool.execute { link.read() }
        pool.execute { link.write() }

        changed("Connected to ${links.size} phone(s). Synchronizing signed history; receipt pending until acknowledged.")
    }

    /**
     * Broadcasts event to all connected peers, excluding sourceAddress to prevent transmission loops.
     * Evaluates duplicate tracking per recipient link via router.
     */
    fun broadcast(event: PeerEvent, excludeAddress: String? = null) {
        val recipients = router.selectRecipientsForForwarding(event, excludeAddress)
        recipients.forEach { addr ->
            links[addr]?.offer(event)
            router.markDelivered(addr, event.id)
        }
    }

    fun count() = links.size

    fun peersList(): List<PeerLinkInfo> = router.snapshotPeers()

    @Synchronized override fun close() {
        running.set(false)
        runCatching { server?.close() }
        server = null

        reconnectTasks.values.forEach { it.cancel(false) }
        reconnectTasks.clear()
        approvedDevices.clear()

        pending.values.forEach { runCatching { it.close() } }
        pending.clear()

        links.values.forEach { it.close() }
        links.clear()

        router.snapshotPeers().forEach {
            router.updatePeerState(it.address, PeerLinkState.DISCONNECTED)
        }

        timer.shutdownNow()
        pool.shutdownNow()
    }

    private inner class Link(val address: String, val socket: BluetoothSocket) {
        private val active = AtomicBoolean(true)
        private val queue = ArrayBlockingQueue<ByteArray>(64)
        @Volatile var lastRead = System.nanoTime()
        @Volatile var writeStarted = 0L

        fun offer(event: PeerEvent?) {
            if (!queue.offer(event?.encode() ?: byteArrayOf())) close()
        }

        fun write() {
            try {
                val output = DataOutputStream(socket.outputStream)
                fun send(bytes: ByteArray) {
                    writeStarted = System.nanoTime()
                    output.writeInt(bytes.size)
                    output.write(bytes)
                    output.flush()
                    writeStarted = 0
                }

                // Direct peer identity handshake: authenticate direct peer key
                createHandshake?.invoke()?.let { hs ->
                    send(hs.encode())
                }

                // Initial synchronization: send current snapshot through router forwarding filter
                snapshot().forEach { ev ->
                    val shouldSend = router.selectRecipientsForForwarding(ev, null).contains(address)
                    if (shouldSend) {
                        send(ev.encode())
                        router.markDelivered(address, ev.id)
                    }
                }

                while (active.get()) {
                    send(queue.take())
                }
            } catch (_: Exception) {
                close()
            }
        }

        fun read() {
            try {
                val input = DataInputStream(socket.inputStream)
                var window = System.nanoTime()
                var count = 0

                while (active.get()) {
                    val size = input.readInt()
                    require(size in 0..PeerEvent.MAX_EVENT)
                    lastRead = System.nanoTime()

                    if (lastRead - window > TimeUnit.MINUTES.toNanos(1)) {
                        window = lastRead
                        count = 0
                    }
                    require(++count <= 640) { "Peer traffic budget exceeded" }

                    if (size == 0) continue // Heartbeat ping

                    val bytes = ByteArray(size)
                    input.readFully(bytes)
                    val event = PeerEvent.decode(bytes)

                    router.recordFrameReceived(address)

                    // Authenticated direct peer handshake frame binds direct peer actor without letting relayed authors overwrite it
                    if (event.kind == "WITNESS" && event.detail == "PEER_IDENTITY") {
                        router.setPeerActor(address, event.actor)
                        continue
                    }

                    // Deliver to session with the source address for multi-hop mesh forwarding
                    receive(event, address)
                }
            } catch (_: Exception) {
                close()
            }
        }

        fun close() {
            if (active.compareAndSet(true, false)) {
                runCatching { socket.close() }
                links.remove(address, this)
                queue.clear()
                queue.offer(byteArrayOf()) // unblock writer if blocked

                router.updatePeerState(address, PeerLinkState.DISCONNECTED)

                val device = approvedDevices[address]
                if (running.get() && device != null) {
                    scheduleReconnect(device, attempt = 1)
                } else {
                    changed("Peer disconnected. Stored history is retained; reconnect to synchronize. ${links.size} connected.")
                }
            }
        }
    }
}
