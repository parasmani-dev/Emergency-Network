package org.emergencynetwork.app.peer

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.*
import androidx.appcompat.app.AlertDialog
import org.emergencynetwork.app.ui.ReadableDialogBuilder
import org.emergencynetwork.app.profile.LocalAccessActivity
import org.emergencynetwork.app.R
import org.emergencynetwork.app.ui.NetworkUi
import org.emergencynetwork.app.profile.*
import org.emergencynetwork.app.nativecore.NativeCore
import org.emergencynetwork.app.hazards.HazardActivity
import org.emergencynetwork.app.hazards.HazardBridge
import java.util.concurrent.Executors

/** Foreground, user-approved sharing. Device evidence never implies a verified person. */
class PeerActivity:LocalAccessActivity() {
    private val worker=Executors.newSingleThreadExecutor()
    private var session:PeerSession?=null
    private val peers:BluetoothPeers? get()=MeshRuntime.bluetooth
    private var wifi:org.emergencynetwork.app.wifi.WifiPeers?=null
    private lateinit var wifiConnections:org.emergencynetwork.app.wifi.WifiConnections
    private lateinit var wifiStatus:TextView
    private lateinit var phoneConnections:PhoneConnections
    private lateinit var rememberedPhones:RememberedPhones
    private lateinit var list:LinearLayout
    private lateinit var connection:TextView
    private lateinit var identity:TextView
    private var working=false
    private val clauseSummaries=linkedMapOf<String,String>()
    private var showingProfile=false
    private lateinit var triage:org.emergencynetwork.app.triage.TriagePanel
    private var hubTab=0
    private lateinit var map: org.emergencynetwork.app.radar.NearbyMapPanel
    private lateinit var nearbyPane: LinearLayout
    private lateinit var pairButton: Button
    private lateinit var hubScroll: ScrollView
    private var connectedActors = emptySet<String>()
    private lateinit var requestsPane:LinearLayout
    private lateinit var censusPane:LinearLayout
    private lateinit var radar:org.emergencynetwork.app.radar.RadarPanel
    private val tabButtons=mutableListOf<Button>()
    private var showResolved=false
    private lateinit var myName:TextView
    private val locked:()->Unit={if(LocalAccess.required(this)){if(::connection.isInitialized)connection.text=t("App locked. Background Bluetooth sharing continues until you stop it.","ऐप लॉक है। ब्लूटूथ साझाकरण बंद करने तक चलता रहेगा।")}}
    private lateinit var summary:TextView
    private val expandedReports=mutableSetOf<String>()
    private fun t(en:String,hi:String)=if(resources.configuration.locales[0].language=="hi")hi else en
    private fun column()=LinearLayout(this).apply {orientation=LinearLayout.VERTICAL;setPadding(NetworkUi.dp(this@PeerActivity,16),NetworkUi.dp(this@PeerActivity,8),NetworkUi.dp(this@PeerActivity,16),NetworkUi.dp(this@PeerActivity,8))}
    private fun label(parent:LinearLayout,text:String,size:Float=16f)=NetworkUi.text(this,text,size).also {it.setTextIsSelectable(true);parent.addView(it)}
    private fun button(parent:LinearLayout,text:String,action:()->Unit)=NetworkUi.button(this,parent,text,action=action)
    private fun notice(message:String){if(!isDestroyed)Toast.makeText(this,message,Toast.LENGTH_LONG).show()}
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        wifiConnections=org.emergencynetwork.app.wifi.WifiConnections(this,{session},{wifi},{wifi=it}){if(::wifiStatus.isInitialized)wifiStatus.text=wifiConnections.summary();if(::radar.isInitialized && hubTab==3)radar.refresh();if(session!=null)runCatching{org.emergencynetwork.app.alerts.StageNotifications(this).linkCountChanged((peers?.count()?:0)+(wifi?.count()?:0))}}
        MeshRuntime.uiOwner=this
        MeshRuntime.approval={device,actor,reply->
            if(isDestroyed || !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) || (LocalAccess.required(this) && !LocalAccess.unlocked))reply(false)
            else ReadableDialogBuilder(this).setTitle("Allow this Bluetooth phone?").setMessage("${device.address}\nDevice key: $actor\nAll group reports will be shared. Compare keys in person.")
                .setPositiveButton("Allow & remember"){_,_->reply(true)}.setNegativeButton("Reject"){_,_->reply(false)}.setOnCancelListener{reply(false)}.show()
        }
        rememberedPhones=RememberedPhones(this)
        phoneConnections=PhoneConnections(this,
            {session?.profile()!=null},{auto->startSharing(auto)},{peers},
            {stopService(Intent(this,MeshSharingService::class.java));MeshRuntime.stop();connection.text=t("Sharing stopped. Saved phone approvals and history are retained.","साझाकरण बंद। फ़ोन की अनुमति और इतिहास सुरक्षित हैं।")},
            {message->if(::connection.isInitialized)connection.text=message},rememberedPhones)
        radar=org.emergencynetwork.app.radar.RadarPanel(this, { session }, { wifi?.peers().orEmpty().map { it.actor }.toSet() }, ::connectionDialog)
        map=org.emergencynetwork.app.radar.NearbyMapPanel(this, ::named, ::connectionDialog)
        val scroll=ScrollView(this);hubScroll=scroll;val root=column();scroll.addView(root)
        LocalAccess.lockListeners.add(locked)
        pairButton = NetworkUi.button(this, root, t("Pair a nearby phone", "पास का फ़ोन पेयर करें")) { connectionDialog() }
        (pairButton as com.google.android.material.button.MaterialButton).apply {
            setIconResource(R.drawable.ic_bluetooth)
            iconGravity=com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_START
            iconTint=android.content.res.ColorStateList.valueOf(getColor(R.color.primary))
        }
        MeshRuntime.onMapPin = { id ->
            val peer = peers?.mapPeers()?.firstOrNull { it.sessionId == id && (it.pin != null || it.live?.phase == LivePhase.INCOMING) }
            if (peer != null && hubTab != 2 && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) &&
                (!LocalAccess.required(this) || LocalAccess.unlocked)) {
                com.google.android.material.snackbar.Snackbar.make(hubScroll, (if (peer.live?.phase == LivePhase.INCOMING) t("Live map invitation · ", "लाइव नक्शे का आमंत्रण · ") else t("Location shared by ", "स्थान साझा किया · ")) + named(peer.actor),
                    com.google.android.material.snackbar.Snackbar.LENGTH_LONG).setAction(t("Open map","नक्शा खोलें")) { selectHubTab(2) }.show()
            }
        }
        val network=NetworkUi.card(this,root).apply{visibility=android.view.View.GONE}
        NetworkUi.notice(this,network,t("Bluetooth sharing continues with a persistent notification. Uses battery; stop it explicitly. Group members can read reports. Receipt ≠ rescue.","परीक्षण ऐप · साझा करते समय ऐप खुला रखें। समूह रिपोर्ट पढ़ सकता है। प्राप्ति ≠ बचाव।"))

        NetworkUi.badge(this,network,t("BLUETOOTH · APPROVED PHONES","ब्लूटूथ · अनुमत फ़ोन"))
        connection=label(network,t("Bluetooth sharing stopped. Reports are queued locally.","ब्लूटूथ साझाकरण बंद है। रिपोर्ट इस फ़ोन पर सहेजी जाएँगी।"))
        button(network,t("Connect phones / manage sharing","फ़ोन जोड़ें / साझाकरण प्रबंधित करें")){connectionDialog()}
        val community=NetworkUi.disclosure(this,network,t("Community Wi-Fi · optional","समुदाय वाई-फ़ाई · वैकल्पिक"))
        label(community,t("For camps and shelters using one router or hotspot. No internet required; this is not long-range Wi-Fi mesh.","कैंप में एक राउटर या हॉटस्पॉट पर साझाकरण। इंटरनेट ज़रूरी नहीं।"),13f)
        wifiStatus=label(community,t("Wi-Fi sharing stopped.","वाई-फ़ाई साझाकरण बंद है।"),14f)
        button(community,t("Connect over Wi-Fi","वाई-फ़ाई से जोड़ें")){wifiConnections.show()}
        val identityPanel=NetworkUi.disclosure(this,network,t("Profile, identity & alerts","प्रोफ़ाइल, पहचान और अलर्ट"))
        myName=label(identityPanel,t("Your local profile","आपकी स्थानीय प्रोफ़ाइल"),16f)
        myName.setOnClickListener{editProfile()}
        button(identityPanel,t("My profile","मेरी प्रोफ़ाइल")){editProfile()}
        button(identityPanel,t("Alerts & sounds","अलर्ट और आवाज़")){ProfileDialogs.alerts(this)}
        identity=label(identityPanel,t("Loading device identity…","डिवाइस पहचान लोड हो रही है…"),12f)
        label(identityPanel,t("Compare the device key in person. Keys do not verify identity or qualifications. No end-to-end relay encryption yet. Use fictional test data only.","डिवाइस कुंजी सामने मिलाएँ। कुंजी पहचान या योग्यता साबित नहीं करती। रिले एन्क्रिप्शन अभी नहीं है। केवल काल्पनिक परीक्षण डेटा इस्तेमाल करें।"),13f)
        triage=org.emergencynetwork.app.triage.TriagePanel(this){block->action(success=t("Observation saved locally. Individual radio delivery is not confirmed.","अवलोकन स्थानीय रूप से सहेजा गया। अलग रेडियो प्राप्ति की पुष्टि नहीं है।"),block=block)}

        val tabs=LinearLayout(this).apply {
            val pad = NetworkUi.dp(this@PeerActivity, 4)
            setPadding(pad, pad, pad, pad)
            background = NetworkUi.shape(this@PeerActivity, R.color.info_surface, 16, false)
        }
        listOf(t("Requests","अनुरोध"),t("Census","गणना"),t("Map","नक्शा"),t("Radar","रडार")).forEachIndexed{i,title->
            val b=NetworkUi.toggle(this,title,i==0).apply{setOnClickListener{selectHubTab(i)}}
            b.textSize=13f; tabs.addView(b,LinearLayout.LayoutParams(0,-2,1f));tabButtons+=b
        };root.addView(tabs, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = NetworkUi.dp(this@PeerActivity, 12) })
        requestsPane=NetworkUi.column(this);root.addView(requestsPane)
        censusPane=NetworkUi.column(this).apply{visibility=android.view.View.GONE};root.addView(censusPane)
        button(censusPane,t("New casualty assessment","नया घायल आकलन")){triage.create()}
        censusPane.addView(triage.banner);censusPane.addView(triage.cards)
        nearbyPane=NetworkUi.column(this).apply { visibility=android.view.View.GONE }
        root.addView(nearbyPane)
        nearbyPane.addView(map.view)
        root.addView(radar.view)
        radar.view.visibility=android.view.View.GONE
        summary=label(requestsPane,t("Loading saved reports…","सहेजी रिपोर्ट लोड हो रही हैं…"),19f)
        list=NetworkUi.column(this);requestsPane.addView(list)
        val extra=NetworkUi.disclosure(this,requestsPane,t("Report tools & resolved history","रिपोर्ट विकल्प और पूरा इतिहास"))
        button(extra,t("Reviews to give & my score","समीक्षाएँ और मेरा स्कोर")){pendingReviews()}
        button(extra,t("Share reports with officials","अधिकारियों को रिपोर्ट साझा करें")){org.emergencynetwork.app.authority.ReportHandoff.show(this,session,worker)}
        button(extra,t("Active / resolved history","सक्रिय / पूरे अनुरोध")){showResolved=!showResolved;render()}
        NetworkUi.shell(this,t("Emergency Network","आपातकालीन नेटवर्क"),"",0,scroll,
            t("New report","नई रिपोर्ट") to {reportDialog()},settings={network.visibility=if(network.visibility==android.view.View.GONE)android.view.View.VISIBLE else android.view.View.GONE})
        if (intent.action == LiveLocationService.OPEN_MAP) selectHubTab(2)
        worker.execute {
            try {
                NativeCore.selfTest(filesDir)
                val loaded=MeshRuntime.session(applicationContext)
                runOnUiThread {if(!isDestroyed){MeshRuntime.observer={if(!isDestroyed){connection.text=MeshRuntime.status;render();phoneConnections.refresh()}};MeshRuntime.extraOutgoing={event,source->wifi?.broadcast(event,source)};session=loaded;connection.text=MeshRuntime.status;HazardBridge.attach(loaded);identity.text=t("This device key (compare in person):\n","इस डिवाइस की कुंजी (सामने मिलाएँ):\n")+loaded.signer.actor;render();ensureProfile();phoneConnections.resume()}}
            }catch(e:Exception){runOnUiThread{connection.text=t("History/identity could not load. Existing data is preserved. ","इतिहास/पहचान लोड नहीं हुई। पुराना डेटा सुरक्षित है। ")+e.message}}
             catch(_:LinkageError){runOnUiThread{connection.text=t("Native library unavailable. Actions disabled.","नेटिव लाइब्रेरी उपलब्ध नहीं। कार्रवाई बंद है।")}}
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == LiveLocationService.OPEN_MAP) selectHubTab(2)
    }

    private fun selectHubTab(index:Int){
        if (hubTab != index) hubScroll.scrollTo(0, 0)
        hubTab=index
        pairButton.visibility=if(index==0)android.view.View.VISIBLE else android.view.View.GONE
        radar.view.visibility=if(index==3)android.view.View.VISIBLE else android.view.View.GONE
        findViewById<android.view.View>(android.R.id.content).findViewWithTag<android.view.View>("primary_action_bar")?.visibility=if(index==0)android.view.View.VISIBLE else android.view.View.GONE
        requestsPane.visibility=if(index==0)android.view.View.VISIBLE else android.view.View.GONE
        censusPane.visibility=if(index==1)android.view.View.VISIBLE else android.view.View.GONE
        nearbyPane.visibility=if(index==2)android.view.View.VISIBLE else android.view.View.GONE
        tabButtons.forEachIndexed{i,b->(b as android.widget.ToggleButton).isChecked=i==index}
        radar.setVisible(index==3)
        map.setVisible(index==2)
    }
    override fun onStop(){if(::map.isInitialized)map.setVisible(false, leavingTab = false);if(::radar.isInitialized)radar.setVisible(false);super.onStop()}
    override fun onResume(){super.onResume();if(::radar.isInitialized)radar.setVisible(hubTab==3);if(::map.isInitialized)map.setVisible(hubTab==2);ensureProfile();if(session!=null)render();if(::phoneConnections.isInitialized)phoneConnections.resume()}
    override fun onLocalUnlock(){if(::map.isInitialized && hubTab==2)map.setVisible(true);ensureProfile();if(::phoneConnections.isInitialized)phoneConnections.resume()}
    private fun ensureProfile(){if(session!=null && session!!.profile()==null && !showingProfile && (!LocalAccess.required(this) || LocalAccess.unlocked))editProfile()}
    private fun editProfile() {
        val s=session?:return
        if(showingProfile || (LocalAccess.required(this) && !LocalAccess.unlocked))return
        showingProfile=true
        ProfileDialogs.edit(this,s,s.profile()==null) {name,role,protect,done->
            worker.execute {
                val result=runCatching{s.saveProfile(name,role)}
                runOnUiThread{if(!isDestroyed){result.onSuccess{
                    getSharedPreferences("local_access",MODE_PRIVATE).edit().putString("display_name",name).apply();LocalAccess.configure(this,protect);LocalAccess.unlocked=true;updatePrivacy();showingProfile=false;done();render();phoneConnections.resume()
                }.onFailure{notice(it.message?:"Profile could not be saved")}}}
            }
        }.setOnDismissListener{showingProfile=false}
    }
    private fun named(actor:String)=session?.displayName(actor)?:t("Unknown profile","अज्ञात प्रोफ़ाइल")
    private fun reviewScore(actor:String):String {
        val s=session?:return "No reviews"
        val ratings=SharedProfiles.countedReviews(s.snapshot(),s.views(),actor)
        return if(ratings.isEmpty())"No interaction reviews" else "${"%.1f".format(ratings.map{it.level.toInt()}.average())}/5 · ${ratings.size} reviewing device(s)"
    }
    private fun profileDetails(actor:String) {
        val s=session?:return;val events=s.snapshot();val views=s.views();val counted=SharedProfiles.countedReviews(events,views,actor)
        val body=column();label(body,named(actor),21f)
        val key=NetworkUi.disclosure(this,body,t("Full device key (compare in person)","पूरी डिवाइस कुंजी (सामने मिलाएँ)"));label(key,actor,12f)
        label(body,t("Self-declared profile. Device keys do not verify people, qualifications or the truth of an emergency.","खुद का प्रोफ़ाइल दावा। डिवाइस कुंजी व्यक्ति, योग्यता या घटना की सच्चाई साबित नहीं करती।"),14f)
        label(body,if(counted.isEmpty())t("No eligible interaction reviews yet","अभी योग्य सहयोग समीक्षा नहीं") else
            t("${"%.1f".format(counted.map{it.level.toInt()}.average())}/5 · ${counted.size} reviewing device(s)","${"%.1f".format(counted.map{it.level.toInt()}.average())}/5 · ${counted.size} समीक्षा करने वाले फ़ोन"),18f)
        label(body,t("One contribution per reviewing device. Devices are not verified independent people; ratings can be manipulated and never establish route safety or clinical competence.","हर समीक्षा डिवाइस का एक योगदान। डिवाइस स्वतंत्र व्यक्ति होने का प्रमाण नहीं; रेटिंग बदली जा सकती है और रास्ते की सुरक्षा या चिकित्सा योग्यता नहीं बताती।"),13f)
        SharedProfiles.reviews(events,views,actor).takeLast(24).forEach{e->label(body,"${e.level}/5 · ${named(e.actor)}\n${e.text}\n"+t("Completed interaction ","पूरा सहयोग ")+e.incident.take(8),14f)}
        ReadableDialogBuilder(this).setTitle(t("Profile & interaction feedback","प्रोफ़ाइल और सहयोग की समीक्षा")).setView(ScrollView(this).apply{addView(body)}).setPositiveButton("OK",null).show()
    }
    private fun pendingReviews(){
        val s=session?:return
        val body=column();label(body,"Your received feedback: "+reviewScore(s.signer.actor),18f)
        label(body,"Both participants can review each other after confirmed completion. Reviews are signed interaction claims, not verified identity, clinical skill or route safety.",13f)
        val pending=s.views().mapNotNull{v->val other=if(v.report.actor==s.signer.actor)v.chosen?.actor else v.report.actor;if(other!=null&&SharedProfiles.mayReview(s.snapshot(),v,s.signer.actor,other))v to other else null}
        if(pending.isEmpty())label(body,"No eligible completed interactions awaiting your review.")
        pending.forEach{(v,other)->button(body,(if(v.report.actor==s.signer.actor)"Review helper: "else "Review requester: ")+named(other)){reviewDialog(v,other)}}
        button(body,"My received reviews"){profileDetails(s.signer.actor)}
        ReadableDialogBuilder(this).setTitle("Two-way interaction reviews").setView(ScrollView(this).apply{addView(body)}).setPositiveButton("Done",null).show()
    }
    private fun reviewDialog(view:IncidentView,target:String) {
        val body=column();label(body,t("Review only your actual interaction with ","केवल अपने वास्तविक सहयोग की समीक्षा करें: ")+named(target),16f)
        val rating=Spinner(this);rating.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,(1..5).map{"$it / 5"});rating.setSelection(4);body.addView(rating)
        val note=field(body,t("What went well or needs improvement?","क्या अच्छा हुआ या सुधार चाहिए?"),240)
        label(body,t("Shared with approved phones as your signed statement. No private medical details. Only one review per interaction; it cannot be silently edited or deleted.","आपके हस्ताक्षर वाले बयान के रूप में अनुमति दिए फ़ोन से साझा होगा। निजी चिकित्सा विवरण न दें। हर सहयोग की एक समीक्षा; इसे चुपचाप बदल या मिटा नहीं सकते।"),13f)
        ReadableDialogBuilder(this).setTitle(t("Review this interaction","इस सहयोग की समीक्षा करें")).setView(ScrollView(this).apply{addView(body)})
            .setPositiveButton(t("Share signed review","हस्ताक्षर समीक्षा साझा करें")){_,_->val text=note.text.toString();action{session!!.review(view.report.id,target,rating.selectedItemPosition+1,text)}}.setNegativeButton(t("Cancel","रद्द"),null).show()
    }
    private fun connectionDialog(){phoneConnections.show()}
    private fun action(announce:Boolean=true,success:String?=null,block:()->Unit) {
        if(session==null || working || session!!.profile()==null || (LocalAccess.required(this) && !LocalAccess.unlocked)){notice(t("Wait for the current action to finish.","वर्तमान कार्रवाई पूरी होने दें।"));return}
        working=true
        worker.execute {
            val error=runCatching{block()}.exceptionOrNull()
            runOnUiThread {if(!isDestroyed){working=false;render();if(error!=null)notice(error.message?:"Action failed") else if(announce)notice(success?:t("Saved. Peer receipt stays pending until the other phone acknowledges.","सहेजा गया। दूसरे फ़ोन की पुष्टि तक प्राप्ति लंबित रहेगी।"))}}
        }
    }
    private fun hasPermission()=Build.VERSION.SDK_INT<31 || listOf(Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_ADVERTISE).all{checkSelfPermission(it)==PackageManager.PERMISSION_GRANTED}
    @SuppressLint("MissingPermission") private fun startSharing(autoReconnect:Boolean=true):Boolean {
        if(session==null || session!!.profile()==null || (LocalAccess.required(this) && !LocalAccess.unlocked)){notice(t("Unlock and set up your profile first.","पहले अनलॉक करके प्रोफ़ाइल बनाएँ।"));return false}
        if(!hasPermission()){notice(t("Allow Nearby devices from Connect phones first.","पहले फ़ोन जोड़ें में आस-पास की डिवाइस की अनुमति दें।"));return false}

        try {
            val intent=Intent(this,MeshSharingService::class.java).putExtra("reconnect",autoReconnect)
            androidx.core.content.ContextCompat.startForegroundService(this,intent)
            MeshRuntime.start(applicationContext,autoReconnect)
            connection.text=t("Starting background Bluetooth sharing…","पृष्ठभूमि ब्लूटूथ साझाकरण शुरू हो रहा है…")
            return true
        }catch(e:Exception){stopService(Intent(this,MeshSharingService::class.java));MeshRuntime.stop();notice("Could not start Bluetooth sharing: ${e.javaClass.simpleName}");return false}
    }
    private fun field(parent:LinearLayout,hint:String,max:Int):EditText=EditText(this).also {
        it.hint=hint;it.inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        it.filters=arrayOf(android.text.InputFilter.LengthFilter(max));parent.addView(it)
    }
    private fun reportDialog() {
        val body=column();val text=field(body,t("What happened? English / Hindi / Hinglish","क्या हुआ? अंग्रेज़ी / हिंदी / हिंग्लिश"),500)
        button(body,t("Try a demo sentence","उदाहरण वाक्य आज़माएँ")){
            val examples=org.emergencynetwork.app.nativecore.DemoSentences.examples
            ReadableDialogBuilder(this).setTitle("Demo examples · interpreted by the real parser").setItems(examples.toTypedArray()){_,i->text.setText(examples[i])}.show()
        }
        val location=field(body,t("Location / landmark (manual, unverified)","स्थान / पहचान (खुद लिखा, अप्रमाणित)"),256)
        val urgency=Spinner(this);val levels=arrayOf("LOW","MEDIUM","HIGH","CRITICAL")
        urgency.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,levels);urgency.setSelection(2);body.addView(urgency)
        label(body,t("Understood automatically — review before sharing","अपने आप समझा गया अर्थ — साझा करने से पहले जाँचें"),14f)
        val previewLabel=label(body,"",14f)
        val cancelPreview=org.emergencynetwork.app.nativecore.ClausePreview.bind(text,previewLabel,worker,filesDir,resources.configuration.locales[0].language=="hi")
        label(body,t("You select urgency. The app does not diagnose or verify the emergency. Approved connected group members receive the report.","गंभीरता आप चुनते हैं। ऐप निदान या घटना की पुष्टि नहीं करता। अनुमति दिए समूह को रिपोर्ट मिलेगी।"),14f)
        ReadableDialogBuilder(this).setTitle(t("Report a need","मदद की रिपोर्ट" )).setView(ScrollView(this).apply{addView(body)})
            .setPositiveButton(t("Save and share","सहेजें और साझा करें")){_,_->
                val raw=text.text.toString();val place=location.text.toString();val level=levels[urgency.selectedItemPosition]
                action {require(raw.isNotBlank());NativeCore.analyze(raw,filesDir);session!!.publish("REPORT",text=raw,detail=place,level=level)}
            }.setNegativeButton(t("Cancel","रद्द"),null).create().also{it.setOnDismissListener{cancelPreview()};it.show()}
    }
    private fun prompt(title:String,hint:String,max:Int=256,submit:(String)->Unit) {
        val body=column();val field=field(body,hint,max)
        ReadableDialogBuilder(this).setTitle(title).setView(body)
            .setPositiveButton(t("Confirm","पुष्टि")){_,_->val value=field.text.toString();action{require(value.isNotBlank());submit(value)}}
            .setNegativeButton(t("Cancel","रद्द"),null).show()
    }
    private fun render() {
        val s=session?:return
        triage.render(s)
        if(hubTab==3)radar.refresh()
        val actors = peers?.mapPeers().orEmpty().map { it.actor }.toSet()
        pairButton.text = if (actors.isEmpty()) t("Pair a nearby phone", "पास का फ़ोन पेयर करें")
            else t("Bluetooth phones · ${actors.size}", "ब्लूटूथ फ़ोन · ${actors.size}")
        if ((actors - connectedActors).isNotEmpty() && hubTab != 2 &&
            lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) &&
            (!LocalAccess.required(this) || LocalAccess.unlocked)) {
            com.google.android.material.snackbar.Snackbar.make(hubScroll, t("Bluetooth phone connected", "ब्लूटूथ फ़ोन जुड़ा"), com.google.android.material.snackbar.Snackbar.LENGTH_LONG)
                .setAction(t("Open map", "नक्शा खोलें")) { selectHubTab(2) }.show()
        }
        connectedActors = actors
        val allViews=s.views()
        val views=allViews.filter{if(showResolved)it.resolved else !it.resolved}
        myName.text=s.profile()?.let{named(s.signer.actor)+" · "+reviewScore(s.signer.actor)}?:t("Set up your local profile","स्थानीय प्रोफ़ाइल बनाएँ")
        summary.text=(if(showResolved)t("Resolved history","पूरे अनुरोधों का इतिहास") else t("Active requests","सक्रिय अनुरोध"))+" · ${views.size}"
        list.removeAllViews()
        val trust=org.emergencynetwork.app.authority.AuthorityStore(this).keys()
        val events=s.snapshot()
        val advisories=events.filter{it.kind=="OFFICIAL_ADVISORY"}
        if(advisories.isNotEmpty()) {
            label(list,t("Camps & public advisories (${advisories.size})","कैंप और सार्वजनिक सलाह (${advisories.size})"),22f)
            val panel=list
            advisories.forEach { e ->
                val c=NetworkUi.card(this,panel)
                label(c,if(org.emergencynetwork.app.authority.AuthorityPolicy.verified(e,events,trust)) t("AUTHORITY ADVISORY · locally approved key","अधिकारी की सलाह · स्थानीय अनुमति वाली कुंजी") else t("UNVERIFIED AUTHORITY CLAIM","अप्रमाणित अधिकारी दावा"),13f)
                label(c,org.emergencynetwork.app.authority.AdvisoryPresentation.category(e.detail),18f)
                label(c,e.text,18f)
                label(c,org.emergencynetwork.app.authority.AdvisoryPresentation.delivery(e,events,s.signer.actor),13f)
                label(c,t("Source: ","स्रोत: ")+named(e.actor),13f)
                label(c,t("Reported location/instructions; confirm before travelling. No verified map position.","बताया स्थान / निर्देश; जाने से पहले पुष्टि करें।"),13f)
            }
        }
        if(views.isEmpty()) {
            val empty=NetworkUi.card(this,list)
            label(empty,if(showResolved)t("No resolved requests yet","अभी कोई पूरा अनुरोध नहीं") else t("No active requests","कोई सक्रिय अनुरोध नहीं"),22f)
            NetworkUi.bodyText(this,empty,t("New reports from your group will appear here.","समूह की नई रिपोर्ट यहाँ दिखाई देंगी।"))
        }
        views.reversed().forEach {view->
            val card=NetworkUi.card(this,list)
            NetworkUi.badge(this,card,t("${view.report.level} · reporter-selected urgency","${view.report.level} · रिपोर्टर की चुनी गंभीरता"),view.report.level in setOf("HIGH","CRITICAL"))
            label(card,t("From: ","रिपोर्टर: ")+named(view.report.actor)+" · "+reviewScore(view.report.actor),13f)
            val interpretation=clauseSummaries[view.report.id]?:runCatching{
                org.emergencynetwork.app.nativecore.ClausePresentation.summary(NativeCore.analyze(view.report.text,filesDir),resources.configuration.locales[0].language=="hi")
            }.getOrNull()?.also{if(clauseSummaries.size>=32)clauseSummaries.remove(clauseSummaries.keys.first());clauseSummaries[view.report.id]=it}

            NetworkUi.metaText(this,card,t("Interpretation · confirm with reporter","समझा अर्थ · रिपोर्टर से पुष्टि करें"))
            NetworkUi.cardTitle(this,card,interpretation?:view.report.text)
            label(card,t("Location (unverified): ","स्थान (अप्रमाणित): ")+view.report.detail.ifBlank{t("Unknown","अज्ञात")})
            label(card,view.status)
            val official=org.emergencynetwork.app.authority.AuthorityPolicy.dispatches(view,events,trust)
            view.officialClaims.forEach { e ->
                NetworkUi.badge(this,card,if(e in official)t("OFFICIAL RESPONSE · locally approved key","अधिकारी सहायता · स्थानीय अनुमति वाली कुंजी") else t("UNVERIFIED AUTHORITY CLAIM","अप्रमाणित अधिकारी दावा"))
                label(card,"${e.detail}: ${e.text}",14f)
            }
            if(official.isNotEmpty())NetworkUi.notice(this,card,t("Coordinate with the responding unit before volunteering. This commitment is not arrival or rescue; existing responders remain assigned.","स्वयंसेवा से पहले सहायता यूनिट से समन्वय करें। सहमति आगमन या बचाव नहीं है; पुराने सहायक नियुक्त रहेंगे।"))
            view.chosen?.let{label(card,t("Selected helper: ","चुना सहायक: ")+named(it.actor)+" · "+reviewScore(it.actor),15f)}
            label(card,t("Delivery status: ","वितरण स्थिति: ")+view.deliveryStatus(),13f)
            if(view.unsafe.isNotEmpty())NetworkUi.notice(this,card,t("Concern raised: ","चिंता दर्ज: ")+view.unsafe.last().text)
            val more=NetworkUi.disclosure(this,card,t("Explain & more actions","समझें और अन्य विकल्प"),view.report.id in expandedReports)
            NetworkUi.metaText(this,more,t("Original message","मूल संदेश"))
            label(more,view.report.text,15f)
            val toggle=(more.parent as LinearLayout).getChildAt(0)
            toggle.setOnClickListener {
                more.visibility=if(more.visibility==android.view.View.VISIBLE)android.view.View.GONE else android.view.View.VISIBLE
                val open=more.visibility==android.view.View.VISIBLE
                if(open)expandedReports.add(view.report.id) else expandedReports.remove(view.report.id)
                (toggle as Button).text=(if(open) "−  " else "+  ")+t("Explain & more actions","समझें और अन्य विकल्प")
                toggle.contentDescription=toggle.text.toString()+if(open) t(", expanded",", खुला") else t(", collapsed",", बंद")
            }
            label(more,view.explanation().let{raw->view.events.map{it.actor}.distinct().fold(raw){value,actor->value.replace("device ${actor.take(12)}",named(actor))}},14f)
            label(more,t("Reported by device ","रिपोर्ट करने वाली डिवाइस ")+named(view.report.actor)+" · "+view.report.id.take(8),12f)
            button(more,t("Explain parsing and show signed history","पार्सिंग समझें और हस्ताक्षर इतिहास देखें")){details(view)}
            button(more,t("View shared hazards","साझा खतरे देखें")){startActivity(Intent(this,HazardActivity::class.java).putExtra("incident",view.report.id))}
            button(more,t("Reporter profile & reviews","रिपोर्टर की प्रोफ़ाइल और समीक्षा")){profileDetails(view.report.actor)}
            view.chosen?.let{helper->button(more,t("Selected helper: ","चुना सहायक: ")+named(helper.actor)){profileDetails(helper.actor)}}
            val mine=s.signer.actor==view.report.actor
            val other=if(s.signer.actor==view.report.actor)view.chosen?.actor else view.report.actor
            if(other!=null && SharedProfiles.mayReview(s.snapshot(),view,s.signer.actor,other))button(card,if(mine)t("Review helper","सहायक की समीक्षा") else t("Review requester","रिपोर्टर की समीक्षा")){reviewDialog(view,other)}
            if(!view.resolved && !mine && view.assignments.isEmpty() && view.unsafe.isEmpty() && view.volunteers.none{it.actor==s.signer.actor}) {
                button(card,t("Volunteer — state capability and reason","स्वयंसेवा — क्षमता और कारण बताएँ")){
                    val body=column();val skills=field(body,t("Available capability / equipment (self-declared)","उपलब्ध क्षमता / उपकरण (खुद का दावा)"),500)
                    val reason=field(body,t("Why can you help now? Limits / physical ability?","अभी मदद कैसे करेंगे? सीमाएँ / शारीरिक क्षमता?"),256)
                    label(body,(if(official.isNotEmpty())t("An authority response is recorded. Coordinate to avoid duplicate teams.\n","अधिकारी सहायता दर्ज है। दूसरी टीम भेजने से पहले समन्वय करें।\n") else "")+t("Volunteering is not assignment. Credentials, route and emergency are unverified. Wait for the reporter to select you before moving.","स्वयंसेवा नियुक्ति नहीं है। योग्यता, रास्ता और घटना अप्रमाणित हैं। चलने से पहले रिपोर्टर के चयन का इंतज़ार करें।"),14f)
                    ReadableDialogBuilder(this).setTitle(t("Explicit volunteer consent","स्वयंसेवा की स्पष्ट सहमति")).setView(body)
                        .setPositiveButton(t("I volunteer","मैं स्वयंसेवा करता हूँ")){_,_->val a=skills.text.toString();val b=reason.text.toString();action{s.volunteer(view.report.id,a,b)}}
                        .setNegativeButton(t("Cancel","रद्द"),null).show()
                }
            }
            if(!view.resolved && mine && view.assignments.isEmpty() && view.unsafe.isEmpty())view.volunteers.forEach {offer->
                button(more,t("Volunteer profile: ","स्वयंसेवक की प्रोफ़ाइल: ")+named(offer.actor)){profileDetails(offer.actor)}
                button(card,t("Select volunteer ","स्वयंसेवक चुनें ")+named(offer.actor)){
                    ReadableDialogBuilder(this).setMessage("${offer.text}\n${offer.detail}\n"+t("These are unverified claims. Have you checked suitability and discussed the risk? Selecting sends an assignment to the group.","ये अप्रमाणित दावे हैं। उपयुक्तता और जोखिम पर बात की? चयन की सूचना समूह को मिलेगी।"))
                        .setPositiveButton(t("Assign this volunteer","इन्हें नियुक्त करें")){_,_->action{s.assign(view.report.id,offer.id)}}.setNegativeButton(t("Cancel","रद्द"),null).show()
                }
            }
            if(mine && view.assignment!=null && view.confirmations.isEmpty())label(card,t("Private arrival code: ","निजी आगमन कोड: ")+s.arrivalCode(view.report.id)+t("\nShare in person when the assigned responder reaches you. Never post it in a report. Code exchange is not proof of GPS location.","\nनियुक्त व्यक्ति के सामने पहुँचने पर दें। रिपोर्ट में न डालें। यह GPS स्थान का प्रमाण नहीं है।"),14f)
            if(view.chosen?.actor==s.signer.actor && view.arrivals.isEmpty() && view.assignment!=null)
                button(card,t("At the location — enter reporter's code","स्थान पर पहुँचे — रिपोर्टर का कोड डालें")){prompt(t("Report arrival","आगमन बताएँ"),t("Code received from reporter in person","सामने मिले रिपोर्टर का कोड"),32){s.arrive(view.report.id,it)}}
            if(mine && view.arrivals.isNotEmpty() && view.confirmations.isEmpty() && view.assignments.size==1)
                button(card,t("I see the assigned responder — confirm arrival","नियुक्त व्यक्ति सामने हैं — आगमन की पुष्टि")){
                    ReadableDialogBuilder(this).setMessage(t("Confirm only if you personally see the assigned responder. This records your statement, not a verified rescue outcome.","केवल सामने नियुक्त व्यक्ति को देखकर पुष्टि करें। यह आपका बयान है, बचाव पूरा होने का प्रमाण नहीं।"))
                        .setPositiveButton(t("Confirm I see them","हाँ, सामने देख रहा हूँ")){_,_->action{s.confirm(view.report.id)}}.setNegativeButton(t("Cancel","रद्द"),null).show()
                }
            if(!mine && view.witnesses.none{it.actor==s.signer.actor})button(more,t("Add firsthand observation (not proof)","अपना प्रत्यक्ष अवलोकन जोड़ें (प्रमाण नहीं)")){
                prompt(t("What did you personally observe?","आपने खुद क्या देखा?"),t("Observation and uncertainty","अवलोकन और अनिश्चितता")){s.publish("WITNESS",view.report.id,view.report.id,it)}
            }
            if(view.chosen?.actor==s.signer.actor && view.confirmations.isNotEmpty() && view.care.isEmpty())
                button(card,t("I have started helping — record statement","मैंने मदद शुरू की — बयान दर्ज करें")){
                    ReadableDialogBuilder(this).setMessage(t("Record only assistance you actually started. This does not certify treatment or a successful rescue.","केवल वास्तव में शुरू की मदद दर्ज करें। यह उपचार या सफल बचाव का प्रमाण नहीं है।"))
                        .setPositiveButton(t("Record help started","मदद शुरू दर्ज करें")){_,_->action{s.startCare(view.report.id)}}.setNegativeButton(t("Cancel","रद्द"),null).show()
                }
            if(!view.resolved && view.assignments.any{a->view.volunteers.any{it.id==a.ref && it.actor==s.signer.actor}})
                button(card,t("Cannot continue — withdraw and reopen request","मदद जारी नहीं रख सकते — अनुरोध फिर खोलें")){
                    prompt(t("Withdraw your commitment","अपनी सहमति वापस लें"),t("Why can you no longer help? The request will need a replacement.","मदद क्यों जारी नहीं रख सकते? नए सहायक की ज़रूरत होगी।")) {s.withdraw(view.report.id,it)}
                }
            if(mine && view.care.isNotEmpty() && view.outcomes.isEmpty())
                button(card,t("Need resolved — record reporter outcome","ज़रूरत पूरी — रिपोर्टर का परिणाम दर्ज करें")){
                    prompt(t("What need was resolved?","कौन सी ज़रूरत पूरी हुई?"),t("Your observed outcome; no medical diagnosis","आपने देखा परिणाम; चिकित्सा निदान नहीं")){s.resolve(view.report.id,it)}
                }
            button(more,t("Flag hazard / suspicious report","खतरा / संदिग्ध रिपोर्ट बताएँ")){
                prompt(t("State the concern","चिंता बताएँ"),t("What is unsafe or uncertain?","क्या असुरक्षित या अनिश्चित है?")){s.publish("UNSAFE",view.report.id,view.report.id,it)}
            }
        }
    }
    private fun details(view:IncidentView) {
        action(announce=false) {
            val analysis=NativeCore.analyze(view.report.text,filesDir)
            val claims=analysis.optJSONArray("extracted_claims")?:org.json.JSONArray()
            val parsed=(0 until claims.length()).joinToString("\n"){
                val c=claims.getJSONObject(it)
                val role=c.optString("role","Unknown")
                val rule=c.optString("rule_path","pattern")
                val isUncertain=c.optBoolean("is_uncertain",false)
                val span=c.optJSONArray("char_span")?.let { s -> "[${s.optInt(0)}..${s.optInt(1)}]" } ?: ""
                "• ${c.optString("tag")}: ${c.optString("negation_status")} (Role: $role${if(isUncertain) ", UNCERTAIN" else ""})\n  Matched $span: ‘${c.optString("matched_fragment")}’\n  Rule: $rule"
            }
            val reqConfirm=analysis.optBoolean("requires_human_confirmation",false)
            val lang=analysis.optString("language","unknown")
            val clauseText=org.emergencynetwork.app.nativecore.ClausePresentation.format(analysis,resources.configuration.locales[0].language=="hi")
            val explanation=clauseText+"\n\n"+view.explanation()+(if(reqConfirm) "\n⚠️ "+t("Human confirmation recommended: unmodeled phrases or uncertainty detected.","मानव पुष्टि अनुशंसित: अप्रमाणित वाक्यांश या अनिश्चितता पाई गई।") else "")
            val history=view.events.joinToString("\n"){"${it.kind} · ${named(it.actor)} · event ${it.id.take(8)}\n${it.text} ${it.detail}"}
            runOnUiThread {if(!isDestroyed)ReadableDialogBuilder(this).setTitle(t("Evidence and explanation","प्रमाण और व्याख्या"))
                .setMessage(explanation+"\n\n"+t("Rule-based parsing; no medical diagnosis. Negated claims are not capabilities. No recognized word means unknown, not safe.","नियम आधारित पार्सिंग; चिकित्सा निदान नहीं। नकारा दावा क्षमता नहीं है। शब्द न मिलना अज्ञात है, सुरक्षित नहीं।")+"\n(Detected language: $lang)\n\n"+parsed.ifBlank{"No known claims found / कोई ज्ञात दावा नहीं"}+"\n\nSigned device history (not verified human identities):\n"+history)
                .setPositiveButton("OK",null)
                .setNeutralButton(t("Submit human clarification","मानव सुधार / स्पष्टीकरण")){_,_->
                    prompt(t("Human clarification / correction","मानव स्पष्टीकरण / सुधार"),t("Clarify actual need or role (recorded as signed witness)","वास्तविक ज़रूरत या सुधार स्पष्ट करें (साक्षी के रूप में दर्ज)")){
                        session?.publish("WITNESS",view.report.id,view.report.id,it)
                    }
                }.show()}
        }
    }
    override fun onDestroy(){
        if(::radar.isInitialized)radar.close()
        LocalAccess.lockListeners.remove(locked)
        if(::phoneConnections.isInitialized)phoneConnections.close()
        if(::wifiConnections.isInitialized)wifiConnections.close()
        wifi=null
        if(MeshRuntime.uiOwner===this){
            MeshRuntime.uiOwner=null
            MeshRuntime.observer=null
            MeshRuntime.onMapPin=null
            MeshRuntime.approval=null
            MeshRuntime.extraOutgoing=null
        }
        worker.shutdown()
        super.onDestroy()
    }
}
