package org.emergencynetwork.app.wifi

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.*
import android.provider.Settings
import android.text.InputFilter
import android.text.InputType
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import org.emergencynetwork.app.profile.LocalAccessActivity
import org.emergencynetwork.app.profile.LocalAccess
import org.emergencynetwork.app.peer.*
import org.emergencynetwork.app.ui.NetworkUi
import java.net.NetworkInterface

/** Shared router or app-created local-only hotspot; no password/code inside the app's peer join. */
class WifiConnections(private val activity:LocalAccessActivity,private val session:()->PeerSession?,private val getPeers:()->WifiPeers?,private val setPeers:(WifiPeers?)->Unit,private val changed:()->Unit) {
    private val handler=Handler(Looper.getMainLooper())
    private val prefs=activity.getSharedPreferences("wifi_approved_keys",Context.MODE_PRIVATE)
    private val found=linkedMapOf<String,WifiFound>()
    private var discovery:WifiDiscovery?=null
    private var hotspot:WifiManager.LocalOnlyHotspotReservation?=null
    private var hotspotPending=false
    private var hotspotGeneration=0
    private var closed=false
    private var dialog:AlertDialog?=null
    private var approval:AlertDialog?=null
    private var content:LinearLayout?=null
    private var message="Wi-Fi sharing stopped. Join the same Wi-Fi or create a hotspot."
    private var hotspotText=""
    private var afterPermission:(()->Unit)?=null
    private val permission=activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){result->val next=afterPermission;afterPermission=null;if(result.isNotEmpty()&&result.values.all{it})next?.invoke()else update("Wi-Fi permission denied. You can still join a router/hotspot using Android Wi-Fi settings.")}
    private fun t(en:String,hi:String)=NetworkUi.words(activity,en,hi)
    private fun update(s:String){handler.post{if(!closed){message=s;render();changed()}}}
    fun summary()=message
    private fun allowed()=session()?.profile()!=null && (!LocalAccess.required(activity)||LocalAccess.unlocked)
    private fun remembered():Set<String> = prefs.getStringSet("actors",emptySet()).orEmpty().filter{it.matches(Regex("[0-9a-f]{64}"))}.take(32).toSet()
    fun show(){val body=NetworkUi.column(activity);content=body;dialog=AlertDialog.Builder(activity).setTitle(t("Wi-Fi sharing","वाई-फ़ाई साझाकरण")).setView(ScrollView(activity).apply{addView(body)}).setPositiveButton(t("Done","पूरा"),null).create();dialog!!.setOnDismissListener{content=null;dialog=null};render();dialog!!.show()}
    private fun render(){val body=content?:return;body.removeAllViews()
        NetworkUi.notice(activity,body,t("Both phones need the same Wi-Fi network or hotspot. Internet is not needed. Tap a phone, then Allow sharing once—no connection code. Approved devices reconnect without approval. Keep the app open.","दोनों फ़ोन एक वाई-फ़ाई या हॉटस्पॉट पर हों। इंटरनेट ज़रूरी नहीं। फ़ोन चुनें और पहली बार अनुमति दें—कनेक्शन कोड नहीं। अनुमत डिवाइस दोबारा बिना अनुमति जुड़ते हैं। ऐप खुला रखें।"))
        body.addView(NetworkUi.text(activity,message,14f))
        if(hotspotText.isNotBlank())body.addView(NetworkUi.text(activity,hotspotText,14f).apply{setTextIsSelectable(true)})
        NetworkUi.button(activity,body,t("Start Wi-Fi sharing / find phones","वाई-फ़ाई साझाकरण / फ़ोन खोजें")){start()}
        NetworkUi.button(activity,body,t("Create offline hotspot","ऑफलाइन हॉटस्पॉट बनाएँ")){createHotspot()}
        NetworkUi.button(activity,body,t("Join Wi-Fi / hotspot in Android settings","Android सेटिंग में वाई-फ़ाई / हॉटस्पॉट जोड़ें")){activity.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))}
        val current=getPeers()
        current?.peers()?.forEach{p->val card=NetworkUi.card(activity,body);card.addView(NetworkUi.text(activity,t("Connected device","जुड़ा डिवाइस")+" ${session()?.displayName(p.actor)?:p.actor.take(12)} · Tx ${p.sent} / Rx ${p.received}",14f));NetworkUi.button(activity,card,t("Disconnect","अलग करें")){current.disconnect(p.actor)}}
        found.values.toList().forEach{p->NetworkUi.button(activity,body,t("Connect: ","जोड़ें: ")+"${p.name} · ${p.host.hostAddress}:${p.port}"){runCatching{start();getPeers()?.connect(p.host,p.port)}.onFailure{update(it.message?:"Wi-Fi connection failed")}}}
        val more=NetworkUi.disclosure(activity,body,t("Host address & more options","होस्ट पता और अन्य विकल्प"))
        val addresses=runCatching{NetworkInterface.getNetworkInterfaces().toList().filter{it.isUp&&!it.isLoopback&&!it.name.startsWith("rmnet")&&!it.name.startsWith("ccmni")&&!it.name.startsWith("tun")}.flatMap{it.inetAddresses.toList()}.filter{WifiEndpoint.allowed(it)&&!it.isLoopbackAddress&&it.address.size==4}.mapNotNull{it.hostAddress}.distinct()}.getOrDefault(emptyList())
        more.addView(NetworkUi.text(activity,t("This phone's local addresses","इस फ़ोन के स्थानीय पते")+": "+addresses.joinToString()+"\n"+t("Port","पोर्ट")+": ${current?.port?:0}",13f).apply{setTextIsSelectable(true)})
        NetworkUi.button(activity,more,t("Connect by host address","होस्ट पते से जोड़ें")){manual()}
        NetworkUi.button(activity,more,t("Forget approved Wi-Fi devices","अनुमत वाई-फ़ाई डिवाइस भूलें")){AlertDialog.Builder(activity).setMessage(t("Forget Wi-Fi approvals and disconnect? Saved history is retained.","वाई-फ़ाई अनुमति हटाकर अलग करें? सहेजा इतिहास रहेगा।")).setNegativeButton(t("Cancel","रद्द"),null).setPositiveButton(t("Forget","भूलें")){_,_->stop();synchronized(prefs){prefs.edit().remove("actors").commit()};update("Wi-Fi approvals forgotten; history retained.")}.show()}
        NetworkUi.button(activity,more,t("Stop Wi-Fi sharing / hotspot","वाई-फ़ाई / हॉटस्पॉट बंद करें")){stop()}
    }
    fun start(){
        if(!allowed()){update("Unlock and set up your profile first.");return}
        val manager=activity.getSystemService(android.net.wifi.WifiManager::class.java)
        if(!manager.isWifiEnabled && hotspot==null){
            update("Wi-Fi is off. Enable it in Android settings, join the camp router/hotspot, then tap Start again.")
            activity.startActivity(Intent(if(Build.VERSION.SDK_INT>=29)Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS));return
        }
        val connectivity=activity.getSystemService(android.net.ConnectivityManager::class.java)
        if(hotspot==null && connectivity.allNetworks.none{connectivity.getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)==true}){
            update("Wi-Fi is enabled but no shared network is connected. Join the camp router/hotspot, or create an offline hotspot here.");return
        }
        if(getPeers()?.isRunning()==true){update("Wi-Fi sharing is already running. On both phones join the same network; if discovery is empty use Host address & more options.");return}
        val s=session()?:return
        try{
            val peers=WifiPeers(WifiTls.context(s.signer.actor),s.signer,{s.snapshot()},{e,source->s.receive(e,source)},
                {actor,reply->handler.post{
                    if(closed||!allowed()||approval!=null)reply(false)
                    else {val body=NetworkUi.column(activity);NetworkUi.notice(activity,body,t("Allow this device to receive your group's reports and history? A device key is not a verified person or medical qualification. Only approve a phone you intend to share with.","इस डिवाइस को समूह रिपोर्ट और इतिहास दें? डिवाइस कुंजी व्यक्ति या चिकित्सा योग्यता का प्रमाण नहीं। केवल चुने फ़ोन को अनुमति दें।"));val key=NetworkUi.disclosure(activity,body,t("Device fingerprint (compare in person)","डिवाइस कुंजी (सामने मिलाएँ)"));key.addView(NetworkUi.text(activity,actor,12f).apply{setTextIsSelectable(true)});val request=AlertDialog.Builder(activity).setTitle(t("Allow Wi-Fi phone?","वाई-फ़ाई फ़ोन को अनुमति दें?")).setView(body).setPositiveButton(t("Allow & remember","अनुमति दें और याद रखें")){_,_->reply(true)}.setNegativeButton(t("Reject","अस्वीकार")){_,_->reply(false)}.setOnCancelListener{reply(false)}.create();approval=request;request.setOnDismissListener{reply(false);if(approval===request)approval=null};request.show();handler.postDelayed({if(approval===request)request.cancel()},60000)}
                }},{update(it)},{remembered()},{actor->synchronized(prefs){val keys=remembered();require(actor in keys||keys.size<32){"Wi-Fi approval limit reached"};check(prefs.edit().putStringSet("actors",keys+actor).commit())}},bindSocket={socket->val manager=activity.getSystemService(android.net.ConnectivityManager::class.java);manager.allNetworks.firstOrNull{n->manager.getNetworkCapabilities(n)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)==true}?.bindSocket(socket)})
            setPeers(peers);val port=peers.start()
            discovery?.close();discovery=WifiDiscovery(activity,s.signer.actor,{p->handler.post{if(!closed&&found.size<32){found[p.name]=p;render()}}},{name->handler.post{found.remove(name);render()}},{update(it)}).also{it.start(port)}
            update("Wi-Fi sharing started. Choose a discovered phone, or use its host address.")
        }catch(e:Exception){getPeers()?.close();setPeers(null);update("Wi-Fi start failed (${e.javaClass.simpleName}). Join the same camp router/hotspot; enable Wi-Fi in Android settings and try again.")}
    }
    private fun manual(){val body=NetworkUi.column(activity);val host=EditText(activity).apply{hint=t("Host phone IPv4 (e.g. 192.168.1.20)","होस्ट फ़ोन IPv4 (जैसे 192.168.1.20)");inputType=InputType.TYPE_CLASS_PHONE;filters=arrayOf(InputFilter.LengthFilter(15))};val port=EditText(activity).apply{hint=t("Port shown on host phone","होस्ट फ़ोन पर दिखा पोर्ट");inputType=InputType.TYPE_CLASS_NUMBER;filters=arrayOf(InputFilter.LengthFilter(5))};body.addView(host);body.addView(port);val d=AlertDialog.Builder(activity).setTitle(t("Connect by host address","होस्ट पते से जोड़ें")).setView(body).setNegativeButton(t("Cancel","रद्द"),null).setPositiveButton(t("Connect","जोड़ें"),null).create();d.setOnShowListener{d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{runCatching{val a=WifiEndpoint.parse(host.text.toString());val p=port.text.toString().toInt();require(p in 1024..65535);start();checkNotNull(getPeers()).connect(a,p);d.dismiss()}.onFailure{host.error=t("Check the local host address and port","स्थानीय होस्ट पता और पोर्ट जाँचें")}}};d.show()}
    @Suppress("DEPRECATION") private fun createHotspot(){
        if(!allowed()){update("Unlock and set up your profile first.");return};if(hotspot!=null||hotspotPending)return
        val needed=if(Build.VERSION.SDK_INT>=33)arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        if(needed.any{activity.checkSelfPermission(it)!=PackageManager.PERMISSION_GRANTED}){afterPermission={createHotspot()};permission.launch(needed);return}
        hotspotPending=true;val generation=++hotspotGeneration
        try{activity.applicationContext.getSystemService(WifiManager::class.java).startLocalOnlyHotspot(object:WifiManager.LocalOnlyHotspotCallback(){
            override fun onStarted(reservation:WifiManager.LocalOnlyHotspotReservation){if(generation!=hotspotGeneration){reservation.close();return};hotspotPending=false;if(closed||!allowed()){reservation.close();return};hotspot=reservation
                val name:String?;val pass:String?
                if(Build.VERSION.SDK_INT>=30){name=reservation.softApConfiguration.ssid;pass=reservation.softApConfiguration.passphrase}else{name=reservation.wifiConfiguration?.SSID;pass=reservation.wifiConfiguration?.preSharedKey}
                hotspotText=t("Offline hotspot","ऑफलाइन हॉटस्पॉट")+": $name\n"+t("Wi-Fi password","वाई-फ़ाई पासवर्ड")+": $pass\n"+t("On the other phone, join this network in Android Wi-Fi settings, then start Wi-Fi sharing.","दूसरे फ़ोन की Android वाई-फ़ाई सेटिंग में यह नेटवर्क जोड़ें, फिर वाई-फ़ाई साझाकरण शुरू करें।");start();update("Offline hotspot ready. Network credentials appear only on this phone.")}
            override fun onStopped(){if(generation!=hotspotGeneration)return;hotspotPending=false;hotspot=null;hotspotText="";stopTransport();update("Offline hotspot stopped. Restart Wi-Fi sharing on your current network.")}
            override fun onFailed(reason:Int){if(generation!=hotspotGeneration)return;hotspotPending=false;update("Hotspot unavailable ($reason). Enable Wi-Fi/location services or use a shared router/system hotspot.")}
        },handler)}catch(_:Exception){hotspotPending=false;update("Could not create hotspot. Use Android hotspot settings or a shared Wi-Fi network.")}
    }
    private fun stopTransport(){discovery?.close();discovery=null;getPeers()?.close();setPeers(null);found.clear();approval?.cancel();approval=null}
    fun stop(){hotspotGeneration++;stopTransport();hotspotPending=false;hotspot?.close();hotspot=null;hotspotText="";update("Wi-Fi sharing stopped; saved history is retained.")}
    fun close(){closed=true;stop();dialog?.dismiss();handler.removeCallbacksAndMessages(null)}
}
