package org.emergencynetwork.app.radar

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.*
import android.os.*
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import org.emergencynetwork.app.R
import org.emergencynetwork.app.peer.*
import org.emergencynetwork.app.profile.*
import org.emergencynetwork.app.ui.NetworkUi
import java.io.Closeable

/** Shows direct app links and separate Bluetooth discovery hints. */
@SuppressLint("MissingPermission")
class RadarPanel(
    private val activity: LocalAccessActivity,
    private val session: () -> PeerSession?,
    private val wifiActors: () -> Set<String>,
    private val pair: () -> Unit
) : Closeable {
    private fun t(en: String, hi: String) = NetworkUi.words(activity, en, hi)
    val view=NetworkUi.column(activity)
    private val main=Handler(Looper.getMainLooper())
    private val found=linkedMapOf<String,String>()
    private var visible=false;private var closed=false;private var ownsScan=false
    private var registered=false
    private val status = NetworkUi.text(activity, "", 13f, true)
    private val total = NetworkUi.text(activity, "", 21f)
    private val rows = NetworkUi.column(activity)
    private val chart = RadarChart(activity)
    private var previous: List<RadarDevice>? = null
    private lateinit var scanButton: Button
    private val adapter get()=activity.getSystemService(BluetoothManager::class.java)?.adapter
    private val permissions=activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){grants->if(grants.isNotEmpty()&&grants.values.all{it})scan()else say("Scan permission denied. Existing shared links remain available.")}
    private val enable=activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()){if(adapter?.isEnabled==true&&visible)scan()else say("Bluetooth was not enabled; no scan performed.")}
    private val timeout=Runnable{stopScan();say("Scan finished. ${found.size} visible Bluetooth device(s) observed. Devices may have moved or switched off.")}
    private val receiver=object:BroadcastReceiver(){override fun onReceive(c:Context,i:Intent){
        if(!visible||closed)return
        when(i.action){
            BluetoothDevice.ACTION_FOUND->{
                @Suppress("DEPRECATION") val d=i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)?:return
                runCatching{val address=d.address;if(found.size<32||address in found)found[address]=(d.name?:"Unnamed Bluetooth device").filter{!it.isISOControl()}.take(48)}
                refresh()
            }
            BluetoothAdapter.ACTION_DISCOVERY_FINISHED->{if(ownsScan){ownsScan=false;chart.scanning=false;main.removeCallbacks(timeout);say("Scan finished. ${found.size} device(s) observed; app identity is not yet verified.")}}
        }
    }}
    init {
        val display = NetworkUi.card(activity, view)
        display.addView(total)
        display.addView(chart, LinearLayout.LayoutParams(-1, NetworkUi.dp(activity, 220)))
        NetworkUi.metaText(activity, display, t("Connection diagram · Positions are schematic",
            "कनेक्शन आरेख · स्थान सांकेतिक हैं"))
        val actions = LinearLayout(activity)
        display.addView(actions)
        scanButton = NetworkUi.button(activity, actions, t("Scan nearby devices", "पास की डिवाइस खोजें")) {
            if (ownsScan) stopScan() else scan()
        }.apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        NetworkUi.button(activity, actions, t("Pair phone", "फ़ोन पेयर करें"), true, pair).apply {
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = NetworkUi.dp(activity, 8) }
        }
        display.addView(status)
        view.addView(rows)
        registerDiscoveryReceiver()
        refresh()
    }

    private fun registerDiscoveryReceiver():Boolean {
        if(registered)return true
        registered=runCatching{ContextCompat.registerReceiver(activity,receiver,IntentFilter(BluetoothDevice.ACTION_FOUND).apply{addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)},ContextCompat.RECEIVER_EXPORTED);true}.getOrDefault(false)
        return registered
    }
    private fun say(text: String) {
        status.text = text
        scanButton.text = if (ownsScan) t("Stop scan", "खोज बंद करें") else t("Scan nearby devices", "पास की डिवाइस खोजें")
    }
    fun setVisible(value:Boolean){visible=value;if(!value)stopScan();if(value)refresh()}
    private fun scan(){
        if(!visible||closed||session()?.profile()==null||(LocalAccess.required(activity)&&!LocalAccess.unlocked)){say("Open and unlock Radar with a configured profile first.");return}
        val needed=if(Build.VERSION.SDK_INT>=31)arrayOf(Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_CONNECT)else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        if(needed.any{activity.checkSelfPermission(it)!=PackageManager.PERMISSION_GRANTED}){permissions.launch(needed);return}
        if(!registerDiscoveryReceiver()){say("Discovery permission unavailable. Check Nearby devices in Android settings.");return}
        val bluetooth=adapter?:run{say("No Bluetooth adapter available.");return}
        if(!bluetooth.isEnabled){enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));return}
        if(bluetooth.isDiscovering){say("Android already has a discovery running. Wait for it to finish, then retry.");return}
        found.clear()
        runCatching{ownsScan=bluetooth.startDiscovery();check(ownsScan)}.onSuccess{chart.scanning=true;say("Scanning for visible Bluetooth devices for up to 8 seconds…");main.removeCallbacks(timeout);main.postDelayed(timeout,8000);refresh()}.onFailure{ownsScan=false;chart.scanning=false;say("Android could not start discovery. Check Nearby devices / Location services and make the other phone discoverable.")}
    }
    private fun stopScan() {
        main.removeCallbacks(timeout)
        if (!ownsScan) return
        ownsScan = false
        runCatching { adapter?.cancelDiscovery() }
        chart.scanning = false
        say(t("Scan stopped. Showing last observations.", "खोज बंद। आखिरी देखी डिवाइस दिखाई जा रही हैं।"))
    }
    fun refresh() {
        if (closed) return
        val s = session()
        val bluetooth = MeshRuntime.bluetooth?.peersList().orEmpty().filter { it.state == PeerLinkState.CONNECTED && it.actor != null }
        val connected = radarConnections(bluetooth, wifiActors())
        val devices = connected.map { device ->
            val actor = device.id
            RadarDevice(actor, s?.profile(actor)?.name ?: bluetooth.firstOrNull { it.actor == actor }?.name
                ?: t("Phone", "फ़ोन") + " " + actor.take(6), device.transports)
        } + found.filterKeys { address -> bluetooth.none { it.address == address } }
            .map { (address, name) -> RadarDevice(address, name, emptyList()) }
        if (devices == previous) return
        previous = devices

        total.text = t("${connected.size} connected", "${connected.size} जुड़ी डिवाइस")
        rows.removeAllViews()
        chart.dots = devices.map { RadarDot(it.id, activity.getColor(if (it.transports.isEmpty()) R.color.accent_amber else R.color.primary)) }
        chart.invalidate()
        chart.contentDescription = t("${connected.size} connected phones, ${devices.size - connected.size} scan results. Positions are not geographic.",
            "${connected.size} जुड़े फ़ोन, ${devices.size - connected.size} खोज नतीजे। स्थान सांकेतिक हैं।")
        if (devices.isEmpty()) {
            NetworkUi.bodyText(activity, rows, t("Pair a phone to see it here, or scan for nearby Bluetooth devices.",
                "यहाँ देखने के लिए फ़ोन पेयर करें या पास की ब्लूटूथ डिवाइस खोजें।"))
        }
        var discoveredHeader = false
        devices.forEachIndexed { index, device ->
            if (device.transports.isEmpty() && !discoveredHeader) {
                NetworkUi.sectionHeader(activity, rows, t("Discovered devices", "खोज में मिली डिवाइस"))
                discoveredHeader = true
            }
            val row = NetworkUi.card(activity, rows)
            NetworkUi.cardTitle(activity, row, "${index + 1}   ${device.name}")
            NetworkUi.metaText(activity, row, if (device.transports.isEmpty()) t("Discovered · unconnected", "खोज में मिली · जुड़ी नहीं")
                else t("Connected", "जुड़ी") + " · " + device.transports.joinToString(" + "))
        }
    }
    override fun close(){closed=true;stopScan();if(registered)runCatching{activity.unregisterReceiver(receiver)};registered=false;found.clear()}
}

internal data class RadarConnection(val id: String, val transports: List<String>)
private data class RadarDevice(val id: String, val name: String, val transports: List<String>)

internal fun radarConnections(bluetooth: List<PeerLinkInfo>, wifiActors: Set<String>): List<RadarConnection> {
    val bluetoothActors = bluetooth.filter { it.state == PeerLinkState.CONNECTED }.mapNotNull { it.actor }.toSet()
    return (bluetoothActors + wifiActors).sorted().map { actor ->
        RadarConnection(actor, buildList {
            if (actor in bluetoothActors) add("Bluetooth")
            if (actor in wifiActors) add("Wi-Fi")
        })
    }
}

data class RadarDot(val id:String,val colour:Int)
class RadarChart(c:Context):View(c){
    var dots:List<RadarDot> = emptyList()
    var scanning=false;set(value){field=value;invalidate()}
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(canvas:Canvas){
        super.onDraw(canvas);val cx=width/2f;val cy=height/2f;val radius=minOf(width,height)*.42f
        paint.style=Paint.Style.STROKE;paint.strokeWidth=2f;paint.color=context.getColor(R.color.text_secondary);paint.alpha=90
        for(i in 1..3)canvas.drawCircle(cx,cy,radius*i/3,paint)
        canvas.drawLine(cx-radius,cy,cx+radius,cy,paint);canvas.drawLine(cx,cy-radius,cx,cy+radius,paint)
        if(scanning){val angle=(SystemClock.elapsedRealtime()%4000)/4000.0*2*Math.PI;paint.color=Color.rgb(20,140,70);paint.alpha=210;canvas.drawLine(cx,cy,cx+(kotlin.math.cos(angle)*radius).toFloat(),cy+(kotlin.math.sin(angle)*radius).toFloat(),paint);postInvalidateDelayed(60)}
        paint.style = Paint.Style.FILL
        paint.color = context.getColor(R.color.outline)
        canvas.drawCircle(cx, cy, NetworkUi.dp(context, 4).toFloat(), paint)
        dots.forEachIndexed { index, dot ->
            val angle = index * 2.399963229728653 - Math.PI / 2
            val distance = radius * kotlin.math.sqrt((index + 2.0) / (dots.size + 2.0))
            val x = cx + (kotlin.math.cos(angle) * distance).toFloat()
            val y = cy + (kotlin.math.sin(angle) * distance).toFloat()
            paint.color = dot.colour
            canvas.drawCircle(x, y, NetworkUi.dp(context, 5).toFloat(), paint)
            paint.color = context.getColor(R.color.on_surface)
            paint.textSize = NetworkUi.dp(context, 12).toFloat()
            canvas.drawText("${index + 1}", x + NetworkUi.dp(context, 7), y - NetworkUi.dp(context, 5), paint)
        }
    }
}
