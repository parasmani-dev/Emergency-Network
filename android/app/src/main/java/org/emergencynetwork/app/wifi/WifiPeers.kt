package org.emergencynetwork.app.wifi

import java.io.*
import java.net.*
import java.util.concurrent.*
import java.util.concurrent.atomic.*
import javax.net.ssl.*
import org.emergencynetwork.app.peer.*

data class WifiPeerView(val actor:String,val sent:Long,val received:Long)

/** Encrypted local TCP. Four direct peers, bounded candidates/queues and full reconnect snapshots. */
class WifiPeers(private val tls:SSLContext,private val signer:PeerSigner,
    private val snapshot:()->List<PeerEvent>,private val receive:(PeerEvent,String)->Unit,
    private val approve:(String,(Boolean)->Unit)->Unit,
    private val changed:(String)->Unit,private val remembered:()->Set<String> = {emptySet()},
    private val approved:(String)->Unit={},private val bindSocket:(Socket)->Unit={}):Closeable {
    private data class Frame(val event:PeerEvent?)
    private val running=AtomicBoolean(false)
    private val acceptor=Executors.newSingleThreadExecutor()
    private val handshakes=Executors.newFixedThreadPool(4)
    private val io=Executors.newFixedThreadPool(8)
    private val timer=Executors.newSingleThreadScheduledExecutor()
    private val pending=ConcurrentHashMap.newKeySet<SSLSocket>()
    private val links=ConcurrentHashMap<String,Link>()
    private val budget=ConnectionBudget()
    @Volatile private var server:SSLServerSocket?=null
    val port:Int get()=server?.localPort?:0
    fun isRunning()=running.get()
    fun count()=links.size
    fun peers()=links.values.map{WifiPeerView(it.actor,it.sent.get(),it.received.get())}.sortedBy{it.actor}
    private fun status(s:String){runCatching{changed(s)}}
    fun start():Int {
        check(!acceptor.isShutdown);if(!running.compareAndSet(false,true))return port
        try{server=(tls.serverSocketFactory.createServerSocket(0) as SSLServerSocket).apply{needClientAuth=true;enabledProtocols=enabledProtocols.filter{it in listOf("TLSv1.2","TLSv1.3")}.toTypedArray()}}
        catch(e:Exception){running.set(false);throw e}
        acceptor.execute{while(running.get())try{val socket=server!!.accept() as SSLSocket;if(!reserve(socket)){socket.close();continue};negotiate(socket,false)}catch(_:Exception){if(running.get()){close();status("Wi-Fi listener stopped. Tap Start Wi-Fi sharing again.")};break}}
        timer.scheduleAtFixedRate({val now=System.nanoTime();links.values.forEach{l->if(now-l.lastRead>TimeUnit.SECONDS.toNanos(75)||(l.writing!=0L&&now-l.writing>TimeUnit.SECONDS.toNanos(25)))l.close()else if(now-l.lastHeartbeat>TimeUnit.SECONDS.toNanos(20)){l.lastHeartbeat=now;l.offer(null)}}},5,5,TimeUnit.SECONDS)
        status("Wi-Fi sharing ready. Both phones must be on the same Wi-Fi or hotspot.");return port
    }
    @Synchronized private fun reserve(socket:SSLSocket):Boolean {
        if(!running.get()||pending.size>=4||links.size>=4||!WifiEndpoint.allowed(socket.inetAddress)||!budget.allow(socket.inetAddress.hostAddress?:"unknown"))return false
        pending.add(socket);return true
    }
    fun connect(host:InetAddress,port:Int) {
        require(WifiEndpoint.allowed(host)&&port in 1024..65535);check(running.get())
        val raw=tls.socketFactory.createSocket() as SSLSocket
        // Reserve before dialing: no unbounded sockets or executor queue from repeated taps.
        try{synchronized(this){require(pending.size<4&&links.size<4&&budget.allow(host.hostAddress?:"unknown")){"Wi-Fi connection budget busy; wait and retry"};pending.add(raw)};handshakes.execute{try{status("Wi-Fi connecting: local socket");bindSocket(raw);raw.connect(InetSocketAddress(host,port),10000);perform(raw,true)}catch(_:Exception){drop(raw);status("Could not connect. Check Wi-Fi, host address/port and keep both apps open.")}}}catch(e:Exception){drop(raw);throw e}
    }
    private fun negotiate(socket:SSLSocket,outgoing:Boolean){try{handshakes.execute{perform(socket,outgoing)}}catch(_:Exception){drop(socket)}}
    private fun perform(socket:SSLSocket,outgoing:Boolean) {
        var stage="TLS"
        val deadline=timer.schedule({if(pending.contains(socket))drop(socket)},120,TimeUnit.SECONDS)
        try {
            status("Wi-Fi connecting: TLS negotiation")
            socket.soTimeout=15000;socket.enabledProtocols=socket.enabledProtocols.filter{it in listOf("TLSv1.2","TLSv1.3")}.toTypedArray();socket.startHandshake()
            val input=DataInputStream(socket.inputStream);val output=DataOutputStream(socket.outputStream)
            status("Wi-Fi connecting: signed device proof")
            stage="device proof"
            val identity=LinkHandshake.exchange(input,output,signer,outgoing,WifiTls.binding(socket,outgoing))
            stage="sharing approval"
            val choice=AtomicBoolean(false);val answered=AtomicBoolean(false);val latch=CountDownLatch(1)
            if(identity.actor in remembered()){choice.set(true);answered.set(true);latch.countDown()}
            else approve(identity.actor){yes->if(answered.compareAndSet(false,true)){choice.set(yes);latch.countDown()}}
            if(!latch.await(60,TimeUnit.SECONDS)){answered.compareAndSet(false,true);choice.set(false)}
            socket.soTimeout=75000
            LinkApproval.exchange(input,output,identity.sessionId,choice.get())
            synchronized(this){
                check(running.get()&&pending.contains(socket)&&!socket.isClosed)
                val previous=links[identity.actor]
                if(previous!=null){val incomingWins=LinkHandshake.preferIncoming(signer.actor,identity.actor);if(outgoing==incomingWins){drop(socket);return};previous.close()}
                require(links.size<4)
                approved(identity.actor)
                val link=Link(socket,identity.actor,input,output);links[identity.actor]=link;pending.remove(socket)
                io.execute{link.write()};io.execute{link.read()}
            }
            status("Wi-Fi connected: ${links.size} approved phone(s). Signed history is syncing.")
        }catch(_:SharingDeclined){drop(socket);status("Wi-Fi sharing was declined or timed out. Reconnect and allow sharing on both phones.")}
        catch(e:Exception){drop(socket);status("Wi-Fi connection closed at $stage (${e.javaClass.simpleName}/${e.cause?.javaClass?.simpleName?:"none"}). Check sharing approval and app versions; tap the phone to reconnect.")}
        finally{deadline.cancel(false)}
    }
    private fun drop(socket:SSLSocket){pending.remove(socket);runCatching{socket.close()}}
    fun broadcast(event:PeerEvent,exclude:String?=null){links.values.filter{"wifi:${it.actor}"!=exclude}.forEach{it.offer(event)}}
    fun disconnect(actor:String){links[actor]?.close()}
    @Synchronized override fun close(){if(!running.getAndSet(false)&&acceptor.isShutdown)return;runCatching{server?.close()};server=null;pending.toList().forEach{drop(it)};links.values.toList().forEach{it.close()};acceptor.shutdownNow();handshakes.shutdownNow();io.shutdownNow();timer.shutdownNow()}
    private inner class Link(val socket:SSLSocket,val actor:String,val input:DataInputStream,val output:DataOutputStream) {
        val active=AtomicBoolean(true);val sent=AtomicLong();val received=AtomicLong()
        private val queue=ArrayBlockingQueue<Frame>(64)
        @Volatile var lastRead=System.nanoTime();@Volatile var writing=0L;@Volatile var lastHeartbeat=System.nanoTime()
        fun offer(e:PeerEvent?){if(active.get()&&!queue.offer(Frame(e)))close()}
        fun write(){try{val writer=EventStreamWriter(output){sent.incrementAndGet()};fun send(e:PeerEvent?){writing=System.nanoTime();writer.send(e);writing=0L};snapshot().forEach{send(it)};while(active.get())send(queue.take().event)}catch(_:Exception){close()}}
        fun read(){try{var window=System.nanoTime();var count=0;while(active.get()){val size=input.readInt();require(size in 0..PeerEvent.MAX_EVENT);lastRead=System.nanoTime();if(lastRead-window>TimeUnit.MINUTES.toNanos(1)){window=lastRead;count=0};require(++count<=640);if(size==0)continue;val bytes=ByteArray(size);input.readFully(bytes);val event=PeerEvent.decode(bytes);received.incrementAndGet();receive(event,"wifi:$actor")}}catch(_:Exception){close()}}
        fun close(){if(!active.compareAndSet(true,false))return;runCatching{socket.close()};queue.clear();queue.offer(Frame(null));if(links.remove(actor,this))status("Wi-Fi peer disconnected; signed history is retained. Tap it to reconnect.")}
    }
}
