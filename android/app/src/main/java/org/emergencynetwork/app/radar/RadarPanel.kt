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
import org.emergencynetwork.app.triage.TriageNative
import org.emergencynetwork.app.ui.NetworkUi
import java.io.Closeable

/** Discovery hints and signed census only. Polar positions deliberately have no geographic meaning. */
@SuppressLint("MissingPermission")
class RadarPanel(private val activity:LocalAccessActivity,private val session:()->PeerSession?):Closeable {
    val view=NetworkUi.column(activity)
    private val main=Handler(Looper.getMainLooper())
    private val found=linkedMapOf<String,String>()
    private var visible=false;private var closed=false;private var ownsScan=false;private var tags=false
    private var registered=false
    private var message="Tap Scan nearby devices. No scan runs automatically."
    private val status=NetworkUi.text(activity,message,14f)
    private val totals=NetworkUi.text(activity,"Shared census loading…",13f)
    private val rows=NetworkUi.column(activity)
    private val chart=RadarChart(activity)
    private val adapter get()=activity.getSystemService(BluetoothManager::class.java)?.adapter
    private val permissions=activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){grants->if(grants.isNotEmpty()&&grants.values.all{it})scan()else say("Scan permission denied. Existing shared census remains available.")}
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
        NetworkUi.notice(activity,view,"Schematic dots: no distance or direction. Counts are shared tags, not nearby people.")
        val modes=LinearLayout(activity)
        val devices=NetworkUi.toggle(activity,"Devices",true)
        val casualties=NetworkUi.toggle(activity,"Casualty tags")
        devices.setOnClickListener{tags=false;devices.isChecked=true;casualties.isChecked=false;refresh()}
        casualties.setOnClickListener{tags=true;devices.isChecked=false;casualties.isChecked=true;refresh()}
        modes.addView(devices,LinearLayout.LayoutParams(0,-2,1f));modes.addView(casualties,LinearLayout.LayoutParams(0,-2,1f));view.addView(modes)
        view.addView(totals);view.addView(chart,LinearLayout.LayoutParams(-1,NetworkUi.dp(activity,230)));view.addView(status)
        NetworkUi.button(activity,view,"Scan nearby devices"){scan()}
        NetworkUi.button(activity,view,"Stop scan"){stopScan();say("Scan stopped. Saved history unchanged.")}
        val more=NetworkUi.disclosure(activity,view,"Devices / tag details")
        more.addView(NetworkUi.text(activity,"Device dots: green = authenticated connected Bluetooth link; amber = discovery hint. Tag colours are provisional clinical categories, not verified people. Black never establishes death. Discovery is limited to 8 seconds / 32 hints and can briefly slow Bluetooth sharing. Nothing is dispatched by this radar.",13f))
        more.addView(rows)
        registerDiscoveryReceiver()
        refresh()
    }
    private fun registerDiscoveryReceiver():Boolean {
        if(registered)return true
        registered=runCatching{ContextCompat.registerReceiver(activity,receiver,IntentFilter(BluetoothDevice.ACTION_FOUND).apply{addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)},ContextCompat.RECEIVER_EXPORTED);true}.getOrDefault(false)
        return registered
    }
    private fun say(text:String){message=text;status.text=text}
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
    private fun stopScan(){if(ownsScan)say("Scan stopped. Observations are last seen, not guaranteed current.");main.removeCallbacks(timeout);if(ownsScan)runCatching{adapter?.cancelDiscovery()};ownsScan=false;chart.scanning=false}
    fun refresh(){
        if(closed)return
        val s=session();rows.removeAllViews()
        val census=s?.let{runCatching{TriageNative.census(it.snapshot(),activity.filesDir)}.getOrNull()}
        totals.text=if(census==null)"Shared casualty census unavailable"else "Shared tags: ${census.optInt("total_casualties")} · RED ${census.optInt("red_immediate")} · YELLOW ${census.optInt("yellow_delayed")} · GREEN ${census.optInt("green_minor")} · BLACK ${census.optInt("black_triage")} · UNASSESSED ${census.optInt("unassessed")}"
        val dots=mutableListOf<RadarDot>()
        if(tags){
            val values=census?.optJSONArray("casualties")
            for(i in 0 until (values?.length()?:0)){
                val item=values!!.getJSONObject(i);val id=item.getString("casualty_id");val level=item.getString("level")
                dots+=RadarDot(id,when(level){"RED"->Color.rgb(197,40,40);"YELLOW"->Color.rgb(220,166,0);"GREEN"->Color.rgb(20,140,70);"BLACK"->Color.DKGRAY;else->Color.GRAY})
                rows.addView(NetworkUi.text(activity,"${i+1}. $level · Tag ${id.take(8)} · ${item.getString("reason")} · position unknown",14f))
            }
        }else{
            val allowed=Build.VERSION.SDK_INT<31||activity.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED
            val connected=if(allowed)MeshRuntime.bluetooth?.peersList()?.filter{it.state==PeerLinkState.CONNECTED}.orEmpty()else emptyList()
            val addresses=(connected.map{it.address}+found.keys).distinct().take(36)
            addresses.forEachIndexed{i,address->
                val p=connected.firstOrNull{it.address==address};val actor=p?.actor
                dots+=RadarDot(address,if(actor!=null)Color.rgb(20,140,70)else Color.rgb(220,166,0))
                val name=if(actor!=null)s?.displayName(actor)?:"Connected device"else found[address]?:"Bluetooth device"
                val values=census?.optJSONArray("casualties")
                val reported=if(actor==null)null else (0 until (values?.length()?:0)).count{values!!.getJSONObject(it).optString("actor")==actor}
                rows.addView(NetworkUi.text(activity,"${i+1}. $name · ${if(actor!=null)"authenticated connected link" else "discovered Bluetooth hint; app identity unknown"}\n${if(reported==null)"Casualty information: unknown"else "$reported shared tag(s) attributed to this assessor device, not physically located here"}",14f))
            }
        }
        chart.dots=dots;chart.scanning=ownsScan&&!tags;chart.invalidate()
        chart.contentDescription="Schematic ${if(tags)"casualty tag" else "device"} radar: ${dots.size} real record(s). Positions are arbitrary, not geographic."
        if(dots.isEmpty())rows.addView(NetworkUi.text(activity,if(tags)"No received casualty tags."else "No observed devices. Scan while the other phone is discoverable, or connect through Settings.",14f))
    }
    override fun close(){closed=true;stopScan();if(registered)runCatching{activity.unregisterReceiver(receiver)};registered=false;found.clear()}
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
        dots.forEachIndexed{i,d->val h=d.id.hashCode().toLong() and 0xffffffffL;val angle=(h%360)*Math.PI/180;val r=radius*(.25f+((h/360)%60)/100f);val x=cx+(kotlin.math.cos(angle)*r).toFloat();val y=cy+(kotlin.math.sin(angle)*r).toFloat();paint.style=Paint.Style.FILL;paint.alpha=255;paint.color=d.colour;canvas.drawCircle(x,y,NetworkUi.dp(context,6).toFloat(),paint);paint.color=context.getColor(R.color.on_surface);paint.textSize=NetworkUi.dp(context,11).toFloat();canvas.drawText("${i+1}",x+9,y-6,paint)}
        paint.style=Paint.Style.FILL;paint.alpha=255;paint.color=context.getColor(R.color.text_secondary);paint.textSize=NetworkUi.dp(context,11).toFloat();canvas.drawText("SCHEMATIC · NO DISTANCE / DIRECTION",12f,height-10f,paint)
    }
}
