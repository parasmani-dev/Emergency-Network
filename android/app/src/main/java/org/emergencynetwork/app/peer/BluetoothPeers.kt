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
    private val approve: (BluetoothDevice, String, (Boolean) -> Unit) -> Unit,
    private val signer: PeerSigner,
    val router: GroupRouter = GroupRouter(signer.actor),
    remembered: List<RememberedPhone> = emptyList(),
    private val authenticated: (RememberedPhone) -> Unit = {},
    private val pinAvailable: (String) -> Unit = {}
) : Closeable {
    private data class Frame(val event: PeerEvent?, val pin: MapPin? = null, val live: LiveFrame? = null)
    private val pins=PeerPins(remembered)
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

    fun start(autoReconnect:Boolean=true) {
        check(!io.isShutdown) { "Create a new sharing session after stopping" }
        if (!running.compareAndSet(false, true)) return
        try { server = adapter.listenUsingRfcommWithServiceRecord("EmergencyNetworkPeer5", uuid) }
        catch (e: Exception) { running.set(false); throw e }
        io.execute {
            while (running.get()) {
                try {
                    val socket = server?.accept() ?: break
                    if (!reserve(socket)) { runCatching{socket.close()}; continue }
                    negotiate(socket, incoming = true)
                } catch (_: Exception) {
                    if (running.get()){close();status("Bluetooth listening stopped. Tap Start / reconnect approved phones to recover.")}
                    break
                }
            }
        }
        timer.scheduleAtFixedRate({
            links.values.forEach { link ->
                val now = System.nanoTime()
                if (now - link.lastRead > TimeUnit.SECONDS.toNanos(75) ||
                    (link.writeStarted != 0L && now - link.writeStarted > TimeUnit.SECONDS.toNanos(25))) link.close()
                else {
                    if(now-link.establishedAt>=TimeUnit.SECONDS.toNanos(60))attempts[link.address]=0
                    link.offer(null)
                }
            }
        }, 20, 20, TimeUnit.SECONDS)
        status("Ready. Find a phone or make this phone visible. Previously approved phones reconnect automatically.")
        pins.snapshot().forEach { phone ->
            val device=adapter.getRemoteDevice(phone.address)
            if(device.bondState==BluetoothDevice.BOND_BONDED){
                approved[phone.address]=device;pinnedActors[phone.address]=phone.actor
                router.registerPeer(phone.address,phone.name,PeerLinkState.DISCONNECTED)
            }
        }
        if(autoReconnect)reconnectApproved()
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

    fun reconnectApproved() {
        pins.snapshot().asReversed().take(4).forEach { phone ->
            approved[phone.address]?.let{device->runCatching{connect(device)}.onFailure{scheduleReconnect(device.address)}}
        }
    }
    @Synchronized fun connect(device: BluetoothDevice) {
        check(running.get()) { "Start Bluetooth sharing first" }
        require(approved.size < 32 || approved.containsKey(device.address)) { "Session device limit reached; restart sharing to approve more phones" }
        if(links.containsKey(device.address))return
        // An explicit selection takes precedence over an unreachable remembered-phone attempt.
        if((links.keys+candidates.map{it.remoteDevice.address}).toSet().size>=4 && !outgoing.containsKey(device.address)) {
            outgoing.entries.firstOrNull{it.key!=device.address}?.let { victim ->
                outgoing.remove(victim.key,victim.value);candidates.remove(victim.value);runCatching{victim.value.close()}
            }
        }
        retries.remove(device.address)?.cancel(false)
        attempts[device.address] = 0
        approved[device.address] = device // explicit local Connect action
        initiate(device)
    }

    @Synchronized private fun initiate(device: BluetoothDevice) {
        val address = device.address
        if (!running.get() || links.containsKey(address) || outgoing.containsKey(address)) return
        require(device.bondState==BluetoothDevice.BOND_BONDED){"Finish the Android pairing confirmation first"}
        // Android discovery competes with RFCOMM and can cause slow/failed connects.
        adapter.cancelDiscovery()
        val socket = device.createRfcommSocketToServiceRecord(uuid)
        if (!reserve(socket)) { socket.close(); router.updatePeerState(address,PeerLinkState.DISCONNECTED);status("Connection slots or retry budget are busy. Wait a minute or stop an unused connection."); return }
        outgoing[address] = socket
        router.registerPeer(address, device.name ?: "Paired phone", PeerLinkState.CONNECTING)
        negotiate(socket, incoming = false)
    }

    private fun negotiate(socket: BluetoothSocket, incoming: Boolean) {
        val address = socket.remoteDevice.address
        // Queue/approval/connect/proof have separate bounded budgets; approval no longer eats handshake time.
        val timeout = timer.schedule({ if (socket in candidates) runCatching { socket.close() } }, 120, TimeUnit.SECONDS)
        handshakes.execute {
            var attached = false
            try {
                val device = socket.remoteDevice
                if (!incoming) {
                    status("Connecting to ${device.name?:"phone"}. Keep the other app open; approve it there if asked.")
                    val connectTimeout=timer.schedule({runCatching{socket.close()}},30,TimeUnit.SECONDS)
                    try{socket.connect()}finally{connectTimeout.cancel(false)}
                }
                check(running.get())
                val input = DataInputStream(socket.inputStream)
                val output = DataOutputStream(socket.outputStream)
                val handshakeTimeout=timer.schedule({runCatching{socket.close()}},15,TimeUnit.SECONDS)
                val identity = try{LinkHandshake.exchange(input, output, signer, outgoing = !incoming, liveMap = true)}finally{handshakeTimeout.cancel(false)}
                require(pins.accepts(address,identity.actor)){"Device key changed. Forget this phone and compare keys again."}
                val readinessTimeout=timer.schedule({runCatching{socket.close()}},75,TimeUnit.SECONDS)
                val mapCapable = try {
                    var allowed=true
                    if(incoming && !approved.containsKey(address)) {
                        status("A phone wants to share. Verify its device key and approve on this screen.")
                        val decision=CompletableFuture<Boolean>()
                        approve(device,identity.actor){decision.complete(it)}
                        allowed=try{decision.get(45,TimeUnit.SECONDS)}catch(_:TimeoutException){false}
                    }
                    check(running.get() && socket in candidates)
                    val supported = LinkApproval.exchange(input,output,identity.sessionId,allowed, mapPins = true)
                    synchronized(this){
                        check(running.get() && socket in candidates)
                        require(approved.size<32 || approved.containsKey(address))
                        approved[address]=device
                    }
                    supported
                } finally {readinessTimeout.cancel(false)}
                synchronized(this) {
                    check(running.get() && socket in candidates)
                    require(pins.accepts(address,identity.actor)){"Device key changed. Forget this phone, compare its key, then approve again."}
                    val previousActor = pinnedActors.putIfAbsent(address, identity.actor)
                    require(previousActor == null || previousActor == identity.actor) { "Device key changed; restart and approve again" }
                    val old = links[address]
                    val preferred = incoming == LinkHandshake.preferIncoming(signer.actor, identity.actor)
                    if (old == null || (preferred && !old.preferred)) {
                        val phone=RememberedPhone(address,identity.actor,(device.name?:"Approved phone").take(80))
                        authenticated(phone) // persist only after consent AND fresh key proof; never on pairing alone
                        pins.remember(phone)
                        val link = Link(address, socket, input, output, preferred, identity, mapCapable)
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
            } catch (e: Exception) {
                if (running.get() && !links.containsKey(address)) {
                    val changedKey=e.message?.contains("key changed",ignoreCase=true)==true
                    if(e is SharingDeclined){approved.remove(address);router.updatePeerState(address,PeerLinkState.DISCONNECTED);status(e.message?:"Sharing declined")}
                    else if(changedKey){approved.remove(address);retries.remove(address)?.cancel(false);status("Phone identity changed. Forget the remembered phone and compare its new key before reconnecting.")}
                    else status("Not connected yet. Keep the other app open, allow its join request and check both app versions. Retrying approved phones automatically.")
                }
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
    @Synchronized fun forget(address:String) {
        approved.remove(address);pinnedActors.remove(address);pins.forget(address)
        retries.remove(address)?.cancel(false);attempts.remove(address)
        candidates.filter{it.remoteDevice.address==address}.forEach{candidates.remove(it);runCatching{it.close()}}
        outgoing.remove(address)?.let{runCatching{it.close()}}
        links[address]?.close();router.removePeer(address)
        status("Phone forgotten. Previously shared history cannot be recalled.")
    }
    fun mapPeers(): List<MapPeer> {
        val now = android.os.SystemClock.elapsedRealtime()
        return links.values.map { link ->
            MapPeer(link.identity.sessionId, link.identity.actor, link.mapCapable, link.lastPin?.takeIf { it.fresh(now) }, link.live?.snapshot(now))
        }.sortedBy { it.actor }
    }

    fun sharePin(sessionId: String, pin: MapPin): Boolean =
        links.values.firstOrNull { it.identity.sessionId == sessionId }?.offerPin(pin) == true

    private fun linkFor(id: String) = links.values.firstOrNull { it.identity.sessionId == id }
    fun agreeLive(id: String, round: UUID?) = linkFor(id)?.live?.agree(round, android.os.SystemClock.elapsedRealtime()) == true
    fun stopLive(id: String, round: UUID?) { linkFor(id)?.live?.stop(round) }
    fun offerLive(id: String, pin: MapPin) = linkFor(id)?.live?.offer(pin, android.os.SystemClock.elapsedRealtime()) == true

    fun isRunning()=running.get()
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
        val input: DataInputStream, val output: DataOutputStream, val preferred: Boolean,
        val identity: LinkHandshake.Identity, val mapCapable: Boolean) {
        @Volatile var lastPin: MapPin? = null
        fun offerPin(pin: MapPin) = active.get() && mapCapable &&
            pin.fresh(android.os.SystemClock.elapsedRealtime()) && queue.offer(Frame(null, pin))
        private val active = AtomicBoolean(true)
        private val queue = ArrayBlockingQueue<Frame>(64)
        val live = if (mapCapable && identity.liveMap) LiveMapChannel { frame ->
            val queued = active.get() && queue.offer(Frame(null, live = frame))
            if (!queued && frame.kind != LiveFrame.FIX) close()
            queued
        } else null
        val establishedAt=System.nanoTime()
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
                while (active.get()) {
                    val frame = queue.take()
                    val update = frame.live
                    if (update != null) {
                        if (update.kind != LiveFrame.FIX || live?.mayWrite(update.round) == true) {
                            writeStarted = System.nanoTime()
                            update.write(output, android.os.SystemClock.elapsedRealtime())
                            writeStarted = 0L
                        }
                        continue
                    }
                    val pin = frame.pin
                    if (pin == null) send(frame.event) else {
                        writeStarted = System.nanoTime()
                        pin.writeIfFresh(output, android.os.SystemClock.elapsedRealtime())
                        writeStarted = 0L
                    }
                }
            } catch (_: Exception) { close() }
        }
        fun read() {
            try {
                var window = System.nanoTime(); var count = 0
                while (active.get()) {
                    val size = input.readInt()
                    lastRead = System.nanoTime()
                    if (lastRead - window > TimeUnit.MINUTES.toNanos(1)) { window = lastRead; count = 0 }
                    require(++count <= 640) { "Peer traffic budget exceeded" }
                    if (size in LiveFrame.FIX..LiveFrame.INVITE && live != null) {
                        val now = android.os.SystemClock.elapsedRealtime()
                        val frame = LiveFrame.read(size, input, now)
                        if (live.receive(frame, now) && links[address] === this) pinAvailable(identity.sessionId)
                        continue
                    }
                    if (size == MapPin.FRAME && mapCapable) {
                        val now = android.os.SystemClock.elapsedRealtime()
                        val notify = lastPin?.fresh(now) != true
                        lastPin = MapPin.read(input, now)
                        if (notify && links[address] === this) pinAvailable(identity.sessionId)
                        continue
                    }
                    require(size in 0..PeerEvent.MAX_EVENT)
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
