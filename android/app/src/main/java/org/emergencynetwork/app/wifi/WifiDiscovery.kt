package org.emergencynetwork.app.wifi

import android.content.Context
import android.net.nsd.*
import java.io.Closeable
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean

data class WifiFound(val name:String,val host:InetAddress,val port:Int)

/** Android NSD discovery; advertisements are untrusted until the device-key handshake. */
class WifiDiscovery(c:Context,private val actor:String,private val found:(WifiFound)->Unit,private val lost:(String)->Unit,private val status:(String)->Unit):Closeable {
    private val nsd=c.getSystemService(NsdManager::class.java)
    private val multicast=c.applicationContext.getSystemService(android.net.wifi.WifiManager::class.java).createMulticastLock("emergency-discovery").apply{setReferenceCounted(false)}
    private val active=AtomicBoolean(false)
    private var registered=false;private var discovering=false
    private val queued=java.util.ArrayDeque<NsdServiceInfo>()
    private val resolving=mutableSetOf<String>()
    private var busy=false
    private val registration=object:NsdManager.RegistrationListener {
        override fun onServiceRegistered(s:NsdServiceInfo){if(active.get())status("Wi-Fi discoverable as ${s.serviceName}")else runCatching{nsd.unregisterService(this)}}
        override fun onRegistrationFailed(s:NsdServiceInfo,error:Int){status("Wi-Fi discovery unavailable ($error). Manual host address still works.")}
        override fun onServiceUnregistered(s:NsdServiceInfo){}
        override fun onUnregistrationFailed(s:NsdServiceInfo,error:Int){}
    }
    private val discovery=object:NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(type:String){}
        override fun onDiscoveryStopped(type:String){}
        override fun onStartDiscoveryFailed(type:String,error:Int){status("Nearby Wi-Fi discovery unavailable ($error). Use the host address.")}
        override fun onStopDiscoveryFailed(type:String,error:Int){}
        override fun onServiceLost(s:NsdServiceInfo){if(active.get())lost(s.serviceName)}
        override fun onServiceFound(s:NsdServiceInfo){
            if(!active.get()||!s.serviceName.startsWith("Emergency-")||s.serviceName.startsWith("Emergency-${actor.take(12)}"))return
            synchronized(resolving){if(resolving.size>=32||!resolving.add(s.serviceName))return;queued.addLast(s)}
            resolveNext()

        }
    }
    private fun resolveNext(){
        val next=synchronized(resolving){if(!active.get()||busy||queued.isEmpty())return;busy=true;queued.removeFirst()}
        fun done(){synchronized(resolving){resolving.remove(next.serviceName);busy=false};resolveNext()}
        runCatching{nsd.resolveService(next,object:NsdManager.ResolveListener {
            override fun onResolveFailed(info:NsdServiceInfo,error:Int){done()}
            override fun onServiceResolved(info:NsdServiceInfo){val host=info.host;if(active.get()&&host!=null&&info.port in 1024..65535&&WifiEndpoint.allowed(host))found(WifiFound(info.serviceName,host,info.port));done()}
        })}.onFailure{done()}
    }
    fun start(port:Int){
        if(!active.compareAndSet(false,true))return
        runCatching{multicast.acquire()}
        try{nsd.registerService(NsdServiceInfo().apply{serviceName="Emergency-${actor.take(12)}";serviceType=TYPE;setPort(port)},NsdManager.PROTOCOL_DNS_SD,registration);registered=true}catch(_:Exception){status("Discovery registration failed. Use the host address shown below.")}
        try{nsd.discoverServices(TYPE,NsdManager.PROTOCOL_DNS_SD,discovery);discovering=true}catch(_:Exception){status("Discovery search failed. Use the host address shown below.")}
    }
    override fun close(){active.set(false);if(multicast.isHeld)runCatching{multicast.release()};if(discovering)runCatching{nsd.stopServiceDiscovery(discovery)};if(registered)runCatching{nsd.unregisterService(registration)};discovering=false;registered=false;synchronized(resolving){resolving.clear();queued.clear();busy=false}}
    companion object {const val TYPE="_emergnet._tcp."}
}
