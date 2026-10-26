package org.emergencynetwork.app.hazards

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.InputType
import android.widget.*
import androidx.appcompat.app.AlertDialog
import org.emergencynetwork.app.profile.LocalAccessActivity
import org.emergencynetwork.app.R
import org.emergencynetwork.app.ui.NetworkUi
import org.emergencynetwork.app.peer.PeerEvent
import java.util.concurrent.Executors

class HazardActivity:LocalAccessActivity() {
    private val worker=Executors.newSingleThreadExecutor()
    private lateinit var location:ForegroundLocation
    private lateinit var board:LinearLayout
    private lateinit var output:TextView
    private lateinit var gpsStatus:TextView
    private lateinit var first:EditText
    private lateinit var second:EditText
    private var originFix:GeoEstimate?=null
    private var lastCandidates=emptyList<RouteCandidate>()
    private var busy=false
    private var dirty=false
    private var publishing=false
    private val clock=android.os.Handler(android.os.Looper.getMainLooper())
    private val tick=object:Runnable {override fun run(){if(lastCandidates.isNotEmpty())refresh();clock.postDelayed(this,30_000)}}
    private var generation=0
    private val observation:()->Unit={if(!isDestroyed)refresh()}
    private fun t(en:String,hi:String)=if(resources.configuration.locales[0].language=="hi")hi else en
    private fun column()=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(NetworkUi.dp(this@HazardActivity,16),NetworkUi.dp(this@HazardActivity,8),NetworkUi.dp(this@HazardActivity,16),NetworkUi.dp(this@HazardActivity,8))}
    private fun label(parent:LinearLayout,text:String,size:Float=14f)=NetworkUi.text(this,text,size).also{it.setTextIsSelectable(true);parent.addView(it)}
    private fun button(parent:LinearLayout,text:String,block:()->Unit)=NetworkUi.button(this,parent,text,action=block)
    private fun field(parent:LinearLayout,hint:String,max:Int=256)=NetworkUi.field(this,parent,hint,max,maxLines=3).apply {
        inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
    }
    private fun notice(message:String){if(!isDestroyed)Toast.makeText(this,message,Toast.LENGTH_LONG).show()}
    override fun onCreate(state:Bundle?) {
        super.onCreate(state);location=ForegroundLocation(this)
        val root=column();val scroll=ScrollView(this);scroll.addView(root)
        NetworkUi.shell(this,t("Hazard awareness","खतरों की जानकारी"),t("Shared observations • Report hazards","साझा अवलोकन • खतरे की रिपोर्ट"),1,scroll,
            t("Report a hazard to the group","समूह को खतरे की रिपोर्ट दें") to {hazardDialog()})
        NetworkUi.notice(this,root,t("Unverified observations · Missing reports do not mean safe conditions.","अप्रमाणित अवलोकन · रिपोर्ट न होना सुरक्षा का प्रमाण नहीं है।")).apply {
            background=NetworkUi.shape(this@HazardActivity,R.color.warning_surface,14,false)
            setTextColor(getColor(R.color.warning_text))
        }
        // Route assessment engine remains tested; its coordinate-entry UI is removed for this sprint.
        first=EditText(this);second=EditText(this);output=TextView(this)
        NetworkUi.sectionHeader(this,root,t("Shared observations","साझा अवलोकन"))
        board=NetworkUi.column(this);root.addView(board)
        HazardBridge.observe(observation);refresh()
    }
    private fun pointLine(fix:GeoEstimate)="${fix.latitude},${fix.longitude},${fix.uncertaintyM}"
    private fun parsePath(name:String,raw:String):RouteCandidate {
        val lines=raw.lines().filter{it.isNotBlank()};require(lines.size in 2..16){"Supply 2–16 waypoints for path $name"}
        val points=lines.map { line ->
            val f=line.trim().split(',');require(f.size==3){"Each waypoint needs latitude,longitude,uncertainty metres (or ? for unknown uncertainty)"}
            GeoEstimate(f[0].trim().toDouble(),f[1].trim().toDouble(),if(f[2].trim()=="?")null else f[2].trim().toDouble(),null,FixSource.MANUAL).also{it.validate()}
        }.toMutableList()
        originFix?.let { fix -> if(pointLine(fix)==pointLine(points.first()))points[0]=fix }
        return RouteCandidate(name,points)
    }
    private fun refresh() {
        if(busy){generation++;dirty=true;return}
        busy=true;val token=++generation
        val candidates=lastCandidates.toList()
        if(candidates.isNotEmpty())output.text=t("Assessing current received hazards and location age… No route clearance assumed.","मिले खतरों और स्थान की उम्र का आकलन… रास्ता सुरक्षित नहीं माना गया।")
        worker.execute {
            val result=runCatching {
                val events=HazardBridge.withSession{it.snapshot()};val groups=HazardHistory.groups(events)
                val now=System.currentTimeMillis()
                val assessments=candidates.map{HazardRouteAssessment.assess(it,groups,now,elapsedNowMs=android.os.SystemClock.elapsedRealtime())}
                Triple(groups,assessments,HazardBridge.withSession{it.signer.actor})
            }
            runOnUiThread {
                if(!isDestroyed) {
                    busy=false
                    if(token==generation)result.onSuccess { (groups,assessments,actor) ->
                        if(assessments.isNotEmpty())output.text=assessments.joinToString("\n\n"){it.explanation()}+
                            if(assessments.size>1)"\nComparison is advisory. Neither path is certified safe; the app does not pick or dispatch a responder." else ""
                        board.removeAllViews()
                        if(groups.isEmpty()) {
                            val empty=NetworkUi.card(this,board)
                            NetworkUi.cardTitle(this,empty,t("No observations received","कोई अवलोकन नहीं मिला"))
                            NetworkUi.bodyText(this,empty,t("Report what you see, including landmarks and uncertainty. Connect approved phones to exchange observations.","जो देखें उसे स्थान और अनिश्चितता के साथ बताएँ। अवलोकन साझा करने के लिए अनुमत फ़ोन जोड़ें।"))
                            NetworkUi.metaText(this,empty,t("No reports is not an all-clear.","रिपोर्ट न होना सुरक्षा का प्रमाण नहीं है।"))
                        }
                        groups.reversed().forEach { group ->
                            val card=NetworkUi.card(this,board)
                            NetworkUi.badge(this,card,t("REPORTED HAZARD · unverified","खतरे की रिपोर्ट · अप्रमाणित"),true)
                            NetworkUi.cardTitle(this,card,group.root.text)
                            label(card,t("Shared by: ","साझा करने वाला: ")+HazardBridge.withSession{it.displayName(group.root.actor)},13f)
                            label(card,t("${group.observations.size} observations · ${group.clearClaims.size} clearance claims · zones remain active","${group.observations.size} अवलोकन · ${group.clearClaims.size} हटने के दावे · क्षेत्र आकलन में रहेंगे"),13f)
                            val evidence=NetworkUi.disclosure(this,card,t("Observation details & actions","अवलोकन विवरण और विकल्प"))
                            label(evidence,"${HazardBridge.withSession{it.displayName(group.root.actor)}} · ${group.root.id.take(8)}",12f)
                            group.observations.forEach { e ->
                                val h=HazardObservation.parse(e.detail,e.level);val now=System.currentTimeMillis();val age=h.observedEpochMs?.let{if(it<=now)now-it else null}
                                label(evidence,"${h.kind} / ${h.restriction}\n${e.text}\n"+
                                    "Location: ${h.location.latitude?:"unknown"}, ${h.location.longitude?:"unknown"}; uncertainty ±${h.location.uncertaintyM?:"unknown"}m; radius ${h.radiusM}m\n"+
                                    "Source claim: ${h.location.source}; location-fix age: ${h.location.age(now)?.let{"${it/1000}s"}?:"unknown"}; hazard observed: ${age?.let{"${it/60_000} min ago"}?:"unknown/future"}. No independent location/truth verification.",14f)
                            }
                            label(evidence,t("Clearance claims: ","खतरा हटने के दावे: ")+group.clearClaims.size+t(". Original/updated zones remain in assessment; self-clearance or multiple keys cannot establish safety.","। मूल और नई रिपोर्ट के क्षेत्र आकलन में रहेंगे; खुद की पुष्टि या कई कुंजियाँ सुरक्षा साबित नहीं करतीं।"),14f)
                            group.clearClaims.forEach{label(evidence,"${HazardBridge.withSession{s->s.displayName(it.actor)}}: ${it.text}",14f)}
                            if(actor==group.root.actor)button(evidence,t("Add a new observation / update","नया अवलोकन / बदलाव जोड़ें")){hazardDialog(group.root)}
                            button(evidence,t("Record a clearance claim (does not reopen route)","खतरा हटने का दावा दर्ज करें (रास्ता नहीं खुलेगा)")){clearDialog(group.root)}
                        }
                    }.onFailure{output.text=it.message?:"Assessment unavailable; no route assumed safe"}
                    if(dirty){dirty=false;refresh()}
                }
            }
        }
    }
    private fun publish(block:()->Unit) {
        if(publishing){notice(t("Wait for the current save to finish.","वर्तमान सहेजने का काम पूरा होने दें।"));return}
        publishing=true
        worker.execute {
            val failure=runCatching{block()}.exceptionOrNull()
            runOnUiThread{if(!isDestroyed){publishing=false;notice(failure?.message?:t("Saved to signed history. Disconnected phones receive it after synchronization; no route is cleared.","हस्ताक्षर इतिहास में सहेजा। कटे फ़ोन सिंक के बाद पाएँगे; कोई रास्ता साफ़ घोषित नहीं हुआ।"));refresh()}}
        }
    }
    private fun hazardDialog(root:PeerEvent?=null) {
        val body=column();val form=ScrollView(this);form.addView(body)
        val note=field(body,t("What did you observe? Landmark and uncertainty","क्या देखा? पहचान और अनिश्चितता"),500)
        val latitude=field(body,"Latitude (optional) / अक्षांश (वैकल्पिक)")
        val longitude=field(body,"Longitude (optional) / देशांतर (वैकल्पिक)")
        val accuracy=field(body,"Uncertainty metres, or ? / अनिश्चितता मीटर या ?")
        accuracy.setText("?")
        val radius=field(body,"Affected radius metres / प्रभावित दायरा मीटर");radius.setText("50")
        val observedAge=field(body,t("Hazard observed minutes ago (0 = now, ? = unknown)","खतरा कितने मिनट पहले देखा (0 = अभी, ? = अज्ञात)"));observedAge.setText("?")
        val kind=Spinner(this);kind.adapter=NetworkUi.spinnerAdapter(this,HazardKind.entries.map{it.name});body.addView(kind)
        val severity=Spinner(this);severity.adapter=NetworkUi.spinnerAdapter(this,Restriction.entries.map{it.name});severity.setSelection(1);body.addView(severity)
        val fixStatus=label(body,t("No GPS assumed. This is a new observation claim; previous zones remain.","GPS नहीं माना गया। यह नए अवलोकन का दावा है; पुराने क्षेत्र रहेंगे।"),14f)
        var captured:GeoEstimate?=null
        button(body,t("Fill with a fresh device fix","डिवाइस से नया स्थान भरें")){
            requestFix { fix,message ->
                fixStatus.text=message;captured=fix
                if(fix!=null){latitude.setText(fix.latitude.toString());longitude.setText(fix.longitude.toString());accuracy.setText(fix.uncertaintyM.toString())}
            }
        }
        label(body,t("Share only with approved test group. Coordinates are optional; unknown positions cannot be excluded from route risk. GPS accuracy and observation time are claims. A boat claim never overrides a blocked area.","केवल अनुमति दिए परीक्षण समूह से साझा करें। निर्देशांक वैकल्पिक हैं; अज्ञात स्थान को रास्ते के जोखिम से बाहर नहीं कर सकते। GPS की सटीकता और समय दावे हैं। नाव का दावा बंद क्षेत्र को नहीं खोलता।"),14f)
        val dialog=AlertDialog.Builder(this).setTitle(if(root==null)t("Report hazard","खतरे की रिपोर्ट") else t("Update observation","अवलोकन बदलें"))
            .setView(form).setPositiveButton(t("Save and share observation","सहेजें और अवलोकन साझा करें"),null).setNegativeButton(t("Cancel","रद्द"),null).create()
        dialog.setOnShowListener {dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            try {
                val lat=latitude.text.toString().trim();val lon=longitude.text.toString().trim();val acc=accuracy.text.toString().trim()
                val manual=GeoEstimate(if(lat.isBlank())null else lat.toDouble(),if(lon.isBlank())null else lon.toDouble(),if(acc=="?" || acc.isBlank())null else acc.toDouble(),System.currentTimeMillis(),FixSource.MANUAL)
                manual.validate()
                val geo=captured?.takeIf{it.latitude==manual.latitude && it.longitude==manual.longitude && it.uncertaintyM==manual.uncertaintyM}?:manual
                val ageText=observedAge.text.toString().trim()
                val hazardTime=if(ageText.isBlank() || ageText=="?")null else ageText.toDouble().let {minutes ->
                    require(minutes.isFinite() && minutes in 0.0..10_080.0){"Observation age must be 0–10080 minutes or unknown"}
                    (System.currentTimeMillis()-(minutes*60_000).toLong()).coerceAtLeast(0)
                }
                val h=HazardObservation(geo,radius.text.toString().toDouble(),HazardKind.entries[kind.selectedItemPosition],Restriction.entries[severity.selectedItemPosition],hazardTime);h.validate()
                val text=note.text.toString();require(text.isNotBlank()){"Describe the observation"}
                publish {HazardBridge.withSession {session ->
                    if(root!=null)require(session.signer.actor==root.actor){"Only the original device may update this observation; report a separate hazard instead"}
                    session.publish(if(root==null)"HAZARD" else "HAZARD_UPDATE",root?.incident?:intent.getStringExtra("incident"),root?.id?:"",text,h.detail(),h.level())
                }};dialog.dismiss()
            }catch(e:Exception){fixStatus.text=e.message?:"Invalid input"}
        }}
        dialog.setOnDismissListener{location.cancel()};dialog.show()
    }
    private fun clearDialog(root:PeerEvent) {
        val body=column();val note=field(body,t("What did you personally observe? Why uncertain?","खुद क्या देखा? अनिश्चितता क्या है?"),500)
        label(body,t("This only records a claim. It never deletes hazard history or declares a route safe, even if submitted by the original reporter.","यह केवल दावा दर्ज करता है। मूल रिपोर्टर का दावा भी इतिहास नहीं मिटाता या रास्ता सुरक्षित नहीं बताता।"),14f)
        AlertDialog.Builder(this).setTitle(t("Clearance claim — not verified","खतरा हटने का दावा — अप्रमाणित")).setView(body)
            .setPositiveButton(t("Record claim","दावा दर्ज करें")){_,_->val text=note.text.toString();publish{require(text.isNotBlank());HazardBridge.withSession{it.publish("HAZARD_CLEAR",root.incident,root.id,text)}}}
            .setNegativeButton(t("Cancel","रद्द"),null).show()
    }
    private var waitingFix:((GeoEstimate?,String)->Unit)?=null
    private fun requestFix(callback:(GeoEstimate?,String)->Unit) {
        if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
            waitingFix=callback;requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION),91)
        }else runCatching{location.request(callback)}.onFailure{callback(null,"Location unavailable. No fix assumed.")}
    }
    override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray) {
        super.onRequestPermissionsResult(code,permissions,results)
        if(code==91){val callback=waitingFix;waitingFix=null;if(callback!=null) {
            if(results.any{it==PackageManager.PERMISSION_GRANTED})runCatching{location.request(callback)}.onFailure{callback(null,"Location provider unavailable")}
            else callback(null,"Location permission denied. Manual coordinates remain available; no GPS assumed.")
        }}
    }
    override fun onSaveInstanceState(out:Bundle){out.putString("a",first.text.toString());out.putString("b",second.text.toString());super.onSaveInstanceState(out)}
    override fun onStart(){super.onStart();refresh();clock.postDelayed(tick,30_000)}
    override fun onStop(){clock.removeCallbacks(tick);location.cancel();waitingFix=null;super.onStop()}
    override fun onDestroy(){HazardBridge.remove(observation);location.cancel();generation++;worker.shutdown();super.onDestroy()}
}
