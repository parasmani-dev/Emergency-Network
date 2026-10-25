package org.emergencynetwork.app.peer

import android.annotation.SuppressLint
import android.bluetooth.*
import java.io.*
import java.util.UUID
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicBoolean

/** Paired, authenticated RFCOMM sockets. No insecure socket fallback, GPS or Internet. */
@SuppressLint("MissingPermission")
class BluetoothPeers(private val adapter:BluetoothAdapter, private val snapshot:()->List<PeerEvent>,
    private val receive:(PeerEvent)->Unit, private val changed:(String)->Unit,
    private val approve:(BluetoothDevice,(Boolean)->Unit)->Unit) : Closeable {
    private val running=AtomicBoolean(false)
    private val pool=Executors.newFixedThreadPool(10)
    private val timer=Executors.newSingleThreadScheduledExecutor()
    private val links=ConcurrentHashMap<String,Link>()
    private val pending=ConcurrentHashMap<String,BluetoothSocket>()
    @Volatile private var server:BluetoothServerSocket?=null
    private val uuid=UUID.fromString("469b7ed9-c224-40ac-a3e7-61d954aa701c")
    fun start() {
        if(!running.compareAndSet(false,true))return
        try { server=adapter.listenUsingRfcommWithServiceRecord("EmergencyNetworkPeer1",uuid) }
        catch(e:Exception){running.set(false);throw e}
        pool.execute {
            while(running.get()) {
                try {
                    val socket=server!!.accept()
                    val address=socket.remoteDevice.address
                    if(links.size+pending.size>=4){socket.close();continue}
                    pending[address]=socket
                    val decision=CompletableFuture<Boolean>()
                    approve(socket.remoteDevice){decision.complete(it)}
                    try { if(decision.get(30,TimeUnit.SECONDS))attach(socket) else socket.close() }
                    catch(_:Exception){runCatching{socket.close()}}
                    finally {pending.remove(address,socket)}
                }
                catch(_:IOException){ if(running.get())changed("Bluetooth listening stopped; tap Stop, then Start again.");break }
            }
        }
        timer.scheduleAtFixedRate({
            links.values.forEach { link ->
                if(System.nanoTime()-link.lastRead>TimeUnit.SECONDS.toNanos(75) ||
                    (link.writeStarted!=0L && System.nanoTime()-link.writeStarted>TimeUnit.SECONDS.toNanos(25))) link.close()
                else link.offer(null)
            }
        },20,20,TimeUnit.SECONDS)
        changed("Listening. Pair phones in Android Bluetooth settings, then connect one phone to the other.")
    }
    fun connect(device:BluetoothDevice) {
        check(running.get()){"Start Bluetooth sharing first"}
        synchronized(this) {
            require(links.size+pending.size<4){"Maximum four direct connections"}
            require(!links.containsKey(device.address) && !pending.containsKey(device.address)){"Already connected or connecting"}
            pending[device.address]=device.createRfcommSocketToServiceRecord(uuid)
        }
        val socket=pending[device.address]!!
        timer.schedule({ if(pending[device.address]===socket)runCatching {socket.close()} },25,TimeUnit.SECONDS)
        pool.execute {
            try { socket.connect();attach(socket) }
            catch(_:Exception){runCatching{socket.close()};changed("Connection failed. Both apps must be listening; check Bluetooth pairing and permissions.")}
            finally {pending.remove(device.address,socket)}
        }
    }
    @Synchronized private fun attach(socket:BluetoothSocket) {
        val address=socket.remoteDevice.address
        if(!running.get() || links.size>=4 || links.containsKey(address)){socket.close();return}
        val link=Link(address,socket)
        links[address]=link
        pool.execute {link.read()}
        pool.execute {link.write()}
        changed("Connected to ${links.size} phone(s). Synchronizing signed history; receipt pending until acknowledged.")
    }
    fun broadcast(event:PeerEvent){links.values.forEach {it.offer(event)}}
    fun count()=links.size
    @Synchronized override fun close() {
        running.set(false);runCatching{server?.close()};server=null
        pending.values.forEach {runCatching{it.close()}};pending.clear()
        links.values.forEach {it.close()};links.clear()
        timer.shutdownNow();pool.shutdownNow()
    }
    private inner class Link(val address:String,val socket:BluetoothSocket) {
        private val active=AtomicBoolean(true)
        private val queue=ArrayBlockingQueue<ByteArray>(64)
        @Volatile var lastRead=System.nanoTime()
        @Volatile var writeStarted=0L
        fun offer(event:PeerEvent?) {
            if(!queue.offer(event?.encode()?:byteArrayOf()))close()
        }
        fun write() {
            try {
                val output=DataOutputStream(socket.outputStream)
                fun send(bytes:ByteArray){writeStarted=System.nanoTime();output.writeInt(bytes.size);output.write(bytes);output.flush();writeStarted=0}
                snapshot().forEach {send(it.encode())}
                while(active.get()){send(queue.take())}
            }catch(_:Exception){close()}
        }
        fun read() {
            try {
                val input=DataInputStream(socket.inputStream)
                var window=System.nanoTime();var count=0
                while(active.get()) {
                    val size=input.readInt();require(size in 0..PeerEvent.MAX_EVENT)
                    lastRead=System.nanoTime()
                    if(lastRead-window>TimeUnit.MINUTES.toNanos(1)){window=lastRead;count=0}
                    require(++count<=640){"Peer traffic budget exceeded"}
                    if(size==0)continue
                    val bytes=ByteArray(size);input.readFully(bytes)
                    receive(PeerEvent.decode(bytes))
                }
            } catch(_:Exception){close()}
        }
        fun close() {
            if(active.compareAndSet(true,false)) {
                runCatching{socket.close()};links.remove(address,this)
                // Wake a writer blocked on its bounded queue.
                queue.clear();queue.offer(byteArrayOf())
                changed("Peer disconnected. Stored history is retained; reconnect to synchronize. ${links.size} connected.")
            }
        }
    }
}
