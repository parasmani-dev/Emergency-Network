package org.emergencynetwork.app.peer

import android.annotation.SuppressLint
import android.bluetooth.*
import java.io.*
import java.util.UUID
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicBoolean

/** Foreground paired RFCOMM group. Device-key proof is not a verified human identity. */
@SuppressLint("MissingPermission")
class BluetoothPeers(
    private val adapter: BluetoothAdapter,
    private val snapshot: () -> List<PeerEvent>,
    private val receive: (PeerEvent, String) -> Unit,
    private val changed: (String) -> Unit,
    private val approve: (BluetoothDevice, (Boolean) -> Unit) -> Unit,
    private val signer: PeerSigner,
    val router: GroupRouter = GroupRouter(signer.actor)
) : Closeable {
    private data class Frame(val event: PeerEvent?)
    private val connectionBudget = ConnectionBudget()
    private val running = AtomicBoolean(false)
    private val io = Executors.newFixedThreadPool(9) // accept + two workers per direct link
    private val handshakes = Executors.newFixedThreadPool(4)
    private val timer = Executors.newSingleThreadScheduledExecutor()
    private val links = ConcurrentHashMap<String, Link>()
    private val candidates = ConcurrentHashMap.newKeySet<BluetoothSocket>()
    private val outgoing = ConcurrentHashMap<String, BluetoothSocket>()
    private val approved = ConcurrentHashMap<String, BluetoothDevice>()
    private val pinnedActors = ConcurrentHashMap<String, String>()
    private val retries = ConcurrentHashMap<String, ScheduledFuture<*>>()
    private val attempts = ConcurrentHashMap<String, Int>()
    @Volatile private var server: BluetoothServerSocket? = null
    private val uuid = UUID.fromString("469b7ed9-c224-40ac-a3e7-61d954aa701c")
    private fun status(message: String) { runCatching { changed(message) } }

    fun start() {
        check(!io.isShutdown) { "Create a new sharing session after stopping" }
        if (!running.compareAndSet(false, true)) return
        try { server = adapter.listenUsingRfcommWithServiceRecord("EmergencyNetworkPeer3", uuid) }
        catch (e: Exception) { running.set(false); throw e }
        io.execute {
            while (running.get()) {
                try {
                    val socket = server?.accept() ?: break
                    if (!reserve(socket)) { socket.close(); continue }
                    negotiate(socket, incoming = true)
                } catch (_: IOException) {
                    if (running.get()) status("Bluetooth listening stopped; stop and restart sharing.")
                    break
                }
            }
        }
        timer.scheduleAtFixedRate({
            links.values.forEach { link ->
                val now = System.nanoTime()
                if (now - link.lastRead > TimeUnit.SECONDS.toNanos(75) ||
                    (link.writeStarted != 0L && now - link.writeStarted > TimeUnit.SECONDS.toNanos(25))) link.close()
                else link.offer(null)
            }
        }, 20, 20, TimeUnit.SECONDS)
        status("Listening. Pair phones in Android settings. All phones need version 0.8 or newer.")
    }

    @Synchronized private fun reserve(socket: BluetoothSocket): Boolean {
        if (!running.get() || candidates.size >= 8) return false
        val address = socket.remoteDevice.address
        val reservedAddresses = (links.keys + candidates.map { it.remoteDevice.address }).toSet()
        if (address !in reservedAddresses && reservedAddresses.size >= 4) return false
        if (!connectionBudget.allow(address)) return false
        candidates.add(socket)
        return true
    }

    fun connect(device: BluetoothDevice) {
        check(running.get()) { "Start Bluetooth sharing first" }
        require(approved.size < 32 || approved.containsKey(device.address)) { "Session device limit reached; restart sharing to approve more phones" }
        retries.remove(device.address)?.cancel(false)
        attempts[device.address] = 0
        approved[device.address] = device // explicit local Connect action
        initiate(device)
    }

    @Synchronized private fun initiate(device: BluetoothDevice) {
        val address = device.address
        if (!running.get() || links.containsKey(address) || outgoing.containsKey(address)) return
        val socket = device.createRfcommSocketToServiceRecord(uuid)
        if (!reserve(socket)) { socket.close(); status("Four direct phones or connection attempts already active."); return }
        outgoing[address] = socket
        router.registerPeer(address, device.name ?: "Paired phone", PeerLinkState.CONNECTING)
        negotiate(socket, incoming = false)
    }

    private fun negotiate(socket: BluetoothSocket, incoming: Boolean) {
        val address = socket.remoteDevice.address
        // Covers approval, connect, handshake and queued candidates, not just socket.connect().
        val timeout = timer.schedule({ if (socket in candidates) runCatching { socket.close() } }, 35, TimeUnit.SECONDS)
        handshakes.execute {
            var attached = false
            try {
                val device = socket.remoteDevice
                if (incoming && !approved.containsKey(address)) {
                    val decision = CompletableFuture<Boolean>()
                    approve(device) { decision.complete(it) }
                    require(decision.get(25, TimeUnit.SECONDS)) { "Sharing declined" }
                    synchronized(this) {
                        require(approved.size < 32 || approved.containsKey(address))
                        approved[address] = device
                    }
                }
                if (!incoming) socket.connect()
                check(running.get())
                val input = DataInputStream(socket.inputStream)
                val output = DataOutputStream(socket.outputStream)
                val identity = LinkHandshake.exchange(input, output, signer, outgoing = !incoming)
                synchronized(this) {
                    check(running.get())
                    val previousActor = pinnedActors.putIfAbsent(address, identity.actor)
                    require(previousActor == null || previousActor == identity.actor) { "Device key changed; restart and approve again" }
                    val old = links[address]
                    val preferred = incoming == LinkHandshake.preferIncoming(signer.actor, identity.actor)
                    if (old == null || (preferred && !old.preferred)) {
                        val link = Link(address, socket, input, output, preferred)
                        candidates.remove(socket) // handshake timeout must never close an attached link
                        links[address] = link // replacement installed before closing the old link
                        old?.close()
                        router.registerPeer(address, device.name ?: "Paired phone", PeerLinkState.CONNECTED)
                        router.setPeerActor(address, identity.actor)
                        retries.remove(address)?.cancel(false)
                        io.execute { link.read() }
                        io.execute { link.write() }
                        attached = true
                    }
                }
                if (attached) status("Connected to ${links.size} phone(s). Synchronizing; storage receipts confirm delivery.")
            } catch (_: Exception) {
                if (running.get() && !links.containsKey(address)) status("Connection not established. Check pairing, approval and matching app versions.")
            } finally {
                candidates.remove(socket); outgoing.remove(address, socket); timeout.cancel(false)
                if (!attached) runCatching { socket.close() }
                if (!links.containsKey(address)) scheduleReconnect(address)
            }
        }
    }

    @Synchronized private fun scheduleReconnect(address: String) {
        if (!running.get() || !approved.containsKey(address) || links.containsKey(address) ||
            outgoing.containsKey(address) || candidates.any { it.remoteDevice.address == address } || retries.containsKey(address)) return
        val attempt = (attempts[address] ?: 0) + 1
        attempts[address] = attempt
        if (attempt > GroupRouter.MAX_RECONNECT_ATTEMPTS) {
            router.updatePeerState(address, PeerLinkState.DISCONNECTED)
            status("Reconnect limit reached. Tap Connect to try again."); return
        }
        val delay = GroupRouter.backoffDelayForAttempt(attempt)
        router.updatePeerState(address, PeerLinkState.RECONNECTING, attempt, delay)
        retries[address] = timer.schedule({
            retries.remove(address)
            approved[address]?.let { device -> runCatching { initiate(device) }.onFailure { scheduleReconnect(address) } }
        }, delay.toLong(), TimeUnit.SECONDS)
        status("Peer disconnected. Retrying in ${delay}s ($attempt/5); history retained.")
    }

    fun broadcast(event: PeerEvent, excludeAddress: String? = null) {
        router.selectRecipientsForForwarding(event, excludeAddress).forEach { links[it]?.offer(event) }
    }
    fun count() = links.size
    fun peersList(): List<PeerLinkInfo> = router.snapshotPeers()

    @Synchronized override fun close() {
        running.set(false)
        runCatching { server?.close() }; server = null
        retries.values.forEach { it.cancel(false) }; retries.clear()
        approved.clear()
        candidates.forEach { runCatching { it.close() } }; candidates.clear(); outgoing.clear()
        links.values.toList().forEach { it.close() }; links.clear()
        timer.shutdownNow(); handshakes.shutdownNow(); io.shutdownNow()
    }

    private inner class Link(val address: String, val socket: BluetoothSocket,
        val input: DataInputStream, val output: DataOutputStream, val preferred: Boolean) {
        private val active = AtomicBoolean(true)
        private val queue = ArrayBlockingQueue<Frame>(64)
        @Volatile var lastRead = System.nanoTime()
        @Volatile var writeStarted = 0L
        fun offer(event: PeerEvent?) { if (active.get() && !queue.offer(Frame(event))) close() }
        fun write() {
            try {
                val writer = EventStreamWriter(output) { if (links[address] === this) router.recordFrameSent(address) }
                fun send(event: PeerEvent?) {
                    if (!active.get()) throw EOFException()
                    writeStarted = System.nanoTime()
                    writer.send(event)
                    writeStarted = 0L
                }
                // Every new authenticated socket receives the entire bounded durable journal.
                // Enqueue/write success never substitutes for a peer's signed storage receipt.
                snapshot().forEach { send(it) }
                while (active.get()) send(queue.take().event)
            } catch (_: Exception) { close() }
        }
        fun read() {
            try {
                var window = System.nanoTime(); var count = 0
                while (active.get()) {
                    val size = input.readInt(); require(size in 0..PeerEvent.MAX_EVENT)
                    lastRead = System.nanoTime()
                    if (lastRead - window > TimeUnit.MINUTES.toNanos(1)) { window = lastRead; count = 0 }
                    require(++count <= 640) { "Peer traffic budget exceeded" }
                    if (size == 0) continue
                    val bytes = ByteArray(size); input.readFully(bytes)
                    val event = PeerEvent.decode(bytes)
                    router.recordFrameReceived(address)
                    receive(event, address)
                }
            } catch (_: Exception) { close() }
        }
        fun close() {
            if (!active.compareAndSet(true, false)) return
            runCatching { socket.close() }; queue.clear(); queue.offer(Frame(null))
            if (links.remove(address, this)) {
                router.updatePeerState(address, PeerLinkState.DISCONNECTED)
                scheduleReconnect(address)
                status("Peer disconnected; ${links.size} phone(s) connected. History retained for resync.")
            }
        }
    }
}
