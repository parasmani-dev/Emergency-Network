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
import androidx.appcompat.app.AppCompatActivity
import org.emergencynetwork.app.MainActivity
import org.emergencynetwork.app.R
import org.emergencynetwork.app.nativecore.NativeCore
import org.emergencynetwork.app.hazards.HazardActivity
import org.emergencynetwork.app.hazards.HazardBridge
import java.util.concurrent.Executors

/** Foreground, user-approved sharing. Device evidence never implies a verified person. */
class PeerActivity:AppCompatActivity() {
    private val worker=Executors.newSingleThreadExecutor()
    private var session:PeerSession?=null
    private var peers:BluetoothPeers?=null
    private lateinit var list:LinearLayout
    private lateinit var connection:TextView
    private lateinit var identity:TextView
    private var working=false
    private fun t(en:String,hi:String)=if(resources.configuration.locales[0].language=="hi")hi else en
    private fun column()=LinearLayout(this).apply {orientation=LinearLayout.VERTICAL;setPadding(24,16,24,16)}
    private fun label(parent:LinearLayout,text:String,size:Float=16f)=TextView(this).also {
        it.text=text;it.textSize=size;it.setTextColor(getColor(R.color.on_surface));it.setPadding(0,12,0,12);it.setTextIsSelectable(true);parent.addView(it)
    }
    private fun button(parent:LinearLayout,text:String,action:()->Unit)=Button(this).also {it.text=text;parent.addView(it);it.setOnClickListener{action()}}
    private fun notice(message:String){if(!isDestroyed)Toast.makeText(this,message,Toast.LENGTH_LONG).show()}
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        val scroll=ScrollView(this);val root=column();scroll.addView(root);setContentView(scroll)
        label(root,t("Emergency Network · Bluetooth","आपातकालीन नेटवर्क · ब्लूटूथ"),24f)
        label(root,t("Research build. Foreground sharing only. Keep this screen open while sharing. Only share fictional test data with phones you trust. Connected group members can read the reports and signed history; there is no end-to-end relay encryption yet.","परीक्षण ऐप। केवल फ़ोरग्राउंड साझाकरण। साझा करते समय यह स्क्रीन खुली रखें। केवल भरोसेमंद फ़ोन से काल्पनिक रिपोर्ट साझा करें। जुड़े समूह में रिपोर्ट और इतिहास पढ़ा जा सकता है; रिले एन्क्रिप्शन अभी नहीं है।"),14f)
        identity=label(root,t("Loading device identity…","डिवाइस पहचान लोड हो रही है…"),12f)
        connection=label(root,t("Bluetooth sharing stopped. Reports are queued locally.","ब्लूटूथ साझाकरण बंद है। रिपोर्ट इस फ़ोन पर सहेजी जाएँगी।"))
        button(root,t("1 · Pair phones in Bluetooth settings","1 · सेटिंग्स में फ़ोन पेयर करें")){startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))}
        button(root,t("2 · Start / allow Bluetooth sharing","2 · ब्लूटूथ साझाकरण शुरू करें")){startSharing()}
        button(root,t("3 · Connect a paired phone","3 · पेयर किए फ़ोन से जुड़ें")){choosePeer()}
        button(root,t("Stop sharing","साझाकरण बंद करें")){peers?.close();peers=null;connection.text=t("Stopped. History is retained; reconnect to sync.","बंद। इतिहास सुरक्षित है; सिंक करने के लिए फिर जुड़ें।");render()}
        button(root,t("New report for the connected group","जुड़े समूह के लिए नई रिपोर्ट")){reportDialog()}
        button(root,t("Shared hazards and proposed paths","साझा खतरे और प्रस्तावित रास्ते")){startActivity(Intent(this,HazardActivity::class.java))}
        button(root,t("Previous local-only reports (not shared)","पुरानी स्थानीय रिपोर्ट (साझा नहीं)")){startActivity(Intent(this,MainActivity::class.java))}
        label(root,t("Shared incident timeline","साझा घटना का इतिहास"),22f)
        list=column();root.addView(list)
        worker.execute {
            try {
                NativeCore.selfTest(filesDir)
                val loaded=PeerSession(applicationContext)
                loaded.changed={HazardBridge.changed();runOnUiThread{if(!isDestroyed)render()}}
                loaded.meshOutgoing={event,sourceAddr->peers?.broadcast(event,excludeAddress=sourceAddr)}
                loaded.outgoing={peers?.broadcast(it)}
                runOnUiThread {if(!isDestroyed){session=loaded;HazardBridge.attach(loaded);identity.text=t("This device key (compare in person):\n","इस डिवाइस की कुंजी (सामने मिलाएँ):\n")+loaded.signer.actor;render()}}
            }catch(e:Exception){runOnUiThread{connection.text=t("History/identity could not load. Existing data is preserved. ","इतिहास/पहचान लोड नहीं हुई। पुराना डेटा सुरक्षित है। ")+e.message}}
             catch(_:LinkageError){runOnUiThread{connection.text=t("Native library unavailable. Actions disabled.","नेटिव लाइब्रेरी उपलब्ध नहीं। कार्रवाई बंद है।")}}
        }
    }
    private fun action(announce:Boolean=true,block:()->Unit) {
        if(session==null || working){notice(t("Wait for the current action to finish.","वर्तमान कार्रवाई पूरी होने दें।"));return}
        working=true
        worker.execute {
            val error=runCatching{block()}.exceptionOrNull()
            runOnUiThread {if(!isDestroyed){working=false;render();if(error!=null)notice(error.message?:"Action failed") else if(announce)notice(t("Saved. Peer receipt stays pending until the other phone acknowledges.","सहेजा गया। दूसरे फ़ोन की पुष्टि तक प्राप्ति लंबित रहेगी।"))}}
        }
    }
    private fun hasPermission()=Build.VERSION.SDK_INT<31 || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED
    @SuppressLint("MissingPermission") private fun startSharing() {
        if(session==null){notice(t("Engine is not ready.","इंजन तैयार नहीं है।"));return}
        if(!hasPermission()){requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT),81);return}
        if(peers!=null){notice(t("Already listening.","पहले से सुन रहा है।"));return}
        val adapter=getSystemService(BluetoothManager::class.java)?.adapter
        if(adapter==null){notice(t("This device has no Bluetooth adapter.","इस डिवाइस में ब्लूटूथ नहीं है।"));return}
        if(!adapter.isEnabled){notice(t("Turn Bluetooth on in settings, then tap Start again.","सेटिंग्स में ब्लूटूथ चालू करें, फिर शुरू करें।"));startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS));return}
        try {
            val network=BluetoothPeers(adapter,{session!!.snapshot()},
                {event,sourceAddr->session!!.receive(event,sourceAddr)},
                {message->runOnUiThread{if(!isDestroyed){connection.text=message;render()}}},
                {device,reply->runOnUiThread {
                    if(isDestroyed)reply(false) else AlertDialog.Builder(this)
                        .setTitle(t("Allow this paired phone?","इस पेयर किए फ़ोन को अनुमति दें?"))
                        .setMessage("${device.name?:"Paired phone"}\n${device.address}\n"+t("All group reports and history will be shared. Compare device key fingerprints in person. Pairing is not proof of identity or credentials.","समूह की सभी रिपोर्ट और इतिहास साझा होंगे। डिवाइस कुंजियाँ सामने मिलाएँ। पेयरिंग पहचान या योग्यता का प्रमाण नहीं है।"))
                        .setPositiveButton(t("Allow group sharing","समूह साझाकरण की अनुमति")){_,_->reply(true)}
                        .setNegativeButton(t("Reject","अस्वीकार")){_,_->reply(false)}.setOnCancelListener{reply(false)}.show()
                }})
            peers=network;network.start()
        }catch(e:Exception){peers?.close();peers=null;notice(e.message?:"Bluetooth failed")}
    }
    override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray) {
        super.onRequestPermissionsResult(code,permissions,results)
        if(code==81 && results.isNotEmpty() && results.all{it==PackageManager.PERMISSION_GRANTED})startSharing()
        else if(code==81)notice(t("Nearby devices permission is needed to connect. You can enable it in app settings.","जुड़ने के लिए आस-पास के डिवाइस की अनुमति चाहिए। ऐप सेटिंग्स में दें।"))
    }
    @SuppressLint("MissingPermission") private fun choosePeer() {
        if(!hasPermission() || peers==null){notice(t("Start Bluetooth sharing first on both phones.","दोनों फ़ोन पर पहले साझाकरण शुरू करें।"));return}
        try {
            val devices=getSystemService(BluetoothManager::class.java).adapter.bondedDevices.toList()
            if(devices.isEmpty()){notice(t("No paired phones. Pair them in Android settings first.","पेयर किए फ़ोन नहीं हैं। पहले एंड्रॉइड सेटिंग्स में पेयर करें।"));return}
            AlertDialog.Builder(this).setTitle(t("Choose a trusted paired phone","भरोसेमंद पेयर किया फ़ोन चुनें"))
                .setItems(devices.map{"${it.name?:"Phone"}\n${it.address}"}.toTypedArray()){_,index->
                    AlertDialog.Builder(this).setMessage(t("Share all group reports with this phone? Both apps must be open and listening. The receiving phone must approve too.","इस फ़ोन से समूह रिपोर्ट साझा करें? दोनों ऐप खुले और साझाकरण चालू हों। दूसरा फ़ोन भी अनुमति देगा।"))
                        .setPositiveButton(t("Connect and share","जुड़ें और साझा करें")){_,_->runCatching{peers?.connect(devices[index])}.onFailure{notice(it.message?:"Connection failed")}}
                        .setNegativeButton(t("Cancel","रद्द"),null).show()
                }.show()
        }catch(e:Exception){notice(e.message?:"Bluetooth unavailable")}
    }
    private fun field(parent:LinearLayout,hint:String,max:Int):EditText=EditText(this).also {
        it.hint=hint;it.inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        it.filters=arrayOf(android.text.InputFilter.LengthFilter(max));parent.addView(it)
    }
    private fun reportDialog() {
        val body=column();val text=field(body,t("What happened? English / Hindi / Hinglish","क्या हुआ? अंग्रेज़ी / हिंदी / हिंग्लिश"),500)
        val location=field(body,t("Location / landmark (manual, unverified)","स्थान / पहचान (खुद लिखा, अप्रमाणित)"),256)
        val urgency=Spinner(this);val levels=arrayOf("LOW","MEDIUM","HIGH","CRITICAL")
        urgency.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,levels);urgency.setSelection(2);body.addView(urgency)
        val previewLabel=label(body,"",12f)
        button(body,t("Preview semantic understanding","ऑफ़लाइन समझ की समीक्षा")){
            val raw=text.text.toString()
            if(raw.isNotBlank()){
                try {
                    val analysis=NativeCore.analyze(raw,filesDir)
                    val claims=analysis.optJSONArray("extracted_claims")?:org.json.JSONArray()
                    val req=analysis.optBoolean("requires_human_confirmation",false)
                    val lang=analysis.optString("language","en")
                    val items=(0 until claims.length()).joinToString(", "){
                        val c=claims.getJSONObject(it)
                        "${c.getString("tag")} (${c.getString("negation_status")})"
                    }
                    previewLabel.text=t("Parsed ($lang): ","पहचाना गया ($lang): ")+(items.ifBlank{t("No specific claim recognized","कोई विशिष्ट दावा नहीं")})+(if(req) t(" ⚠️ Human confirmation recommended"," ⚠️ मानव पुष्टि अनुशंसित") else "")
                }catch(e:Exception){previewLabel.text=e.message?:""}
            }
        }
        label(body,t("You select urgency. The app does not diagnose or verify the emergency. Approved connected group members receive the report.","गंभीरता आप चुनते हैं। ऐप निदान या घटना की पुष्टि नहीं करता। अनुमति दिए समूह को रिपोर्ट मिलेगी।"),14f)
        AlertDialog.Builder(this).setTitle(t("Report a need","मदद की रिपोर्ट" )).setView(body)
            .setPositiveButton(t("Save and share","सहेजें और साझा करें")){_,_->
                val raw=text.text.toString();val place=location.text.toString();val level=levels[urgency.selectedItemPosition]
                action {require(raw.isNotBlank());NativeCore.analyze(raw,filesDir);session!!.publish("REPORT",text=raw,detail=place,level=level)}
            }.setNegativeButton(t("Cancel","रद्द"),null).show()
    }
    private fun prompt(title:String,hint:String,max:Int=256,submit:(String)->Unit) {
        val body=column();val field=field(body,hint,max)
        AlertDialog.Builder(this).setTitle(title).setView(body)
            .setPositiveButton(t("Confirm","पुष्टि")){_,_->val value=field.text.toString();action{require(value.isNotBlank());submit(value)}}
            .setNegativeButton(t("Cancel","रद्द"),null).show()
    }
    private fun render() {
        val s=session?:return
        list.removeAllViews()

        val peerList = peers?.peersList() ?: emptyList()
        if (peerList.isNotEmpty()) {
            val connectedCount = peerList.count { it.state == PeerLinkState.CONNECTED }
            label(list, t("Direct Bluetooth Peers ($connectedCount/4 connected):", "सीधे जुड़े ब्लूटूथ फ़ोन ($connectedCount/4 जुड़े):"), 18f)
            peerList.forEach { p ->
                val pCard = column()
                pCard.setBackgroundColor(getColor(R.color.card_background))
                list.addView(pCard)
                val stateStr = when(p.state) {
                    PeerLinkState.CONNECTED -> t("CONNECTED", "जुड़ा हुआ")
                    PeerLinkState.CONNECTING -> t("CONNECTING…", "जुड़ रहा है…")
                    PeerLinkState.RECONNECTING -> t("RECONNECTING (backoff ${p.nextRetrySec}s, try ${p.reconnectAttempt}/5)", "पुनः प्रयास (${p.nextRetrySec}s, प्रयास ${p.reconnectAttempt}/5)")
                    PeerLinkState.DISCONNECTED -> t("DISCONNECTED", "अलग हुआ")
                }
                label(pCard, "${p.name} · ${p.address} — $stateStr", 16f)
                if (p.actor != null) label(pCard, t("Device key: ", "डिवाइस कुंजी: ") + p.actor.take(16) + "…", 12f)
                label(pCard, t("Frames: sent ${p.framesSent} | received ${p.framesReceived}", "फ़्रेम: भेजा ${p.framesSent} | मिला ${p.framesReceived}"), 12f)
            }
        }

        if(s.views().isEmpty())label(list,t("No shared reports yet. Create one, then connect another phone.","अभी साझा रिपोर्ट नहीं है। रिपोर्ट बनाएँ, फिर दूसरा फ़ोन जोड़ें।"))
        s.views().reversed().forEach {view->
            val card=column();card.setBackgroundColor(getColor(R.color.card_background));list.addView(card)
            label(card,"${view.report.level} · ${view.report.text}",20f)
            label(card,t("Location (unverified): ","स्थान (अप्रमाणित): ")+view.report.detail.ifBlank{t("Unknown","अज्ञात")})
            label(card,view.status)
            label(card,t("Delivery status: ","वितरण स्थिति: ")+view.deliveryStatus(),13f)
            label(card,t("Why / evidence: ","क्यों / प्रमाण: ")+view.explanation(),14f)
            label(card,t("Reported by device ","रिपोर्ट करने वाली डिवाइस ")+view.report.actor.take(12)+" · "+view.report.id.take(8),12f)
            button(card,t("Explain parsing and show signed history","पार्सिंग समझें और हस्ताक्षर इतिहास देखें")){details(view)}
            button(card,t("Assess hazards for a proposed path","प्रस्तावित रास्ते के खतरों का आकलन")){startActivity(Intent(this,HazardActivity::class.java).putExtra("incident",view.report.id))}
            val mine=s.signer.actor==view.report.actor
            if(!mine && view.assignments.isEmpty() && view.unsafe.isEmpty() && view.volunteers.none{it.actor==s.signer.actor}) {
                button(card,t("Volunteer — state capability and reason","स्वयंसेवा — क्षमता और कारण बताएँ")){
                    val body=column();val skills=field(body,t("Available capability / equipment (self-declared)","उपलब्ध क्षमता / उपकरण (खुद का दावा)"),500)
                    val reason=field(body,t("Why can you help now? Limits / physical ability?","अभी मदद कैसे करेंगे? सीमाएँ / शारीरिक क्षमता?"),256)
                    label(body,t("Volunteering is not assignment. Credentials, route and emergency are unverified. Wait for the reporter to select you before moving.","स्वयंसेवा नियुक्ति नहीं है। योग्यता, रास्ता और घटना अप्रमाणित हैं। चलने से पहले रिपोर्टर के चयन का इंतज़ार करें।"),14f)
                    AlertDialog.Builder(this).setTitle(t("Explicit volunteer consent","स्वयंसेवा की स्पष्ट सहमति")).setView(body)
                        .setPositiveButton(t("I volunteer","मैं स्वयंसेवा करता हूँ")){_,_->val a=skills.text.toString();val b=reason.text.toString();action{s.volunteer(view.report.id,a,b)}}
                        .setNegativeButton(t("Cancel","रद्द"),null).show()
                }
            }
            if(mine && view.assignments.isEmpty() && view.unsafe.isEmpty())view.volunteers.forEach {offer->
                button(card,t("Select volunteer ","स्वयंसेवक चुनें ")+offer.actor.take(12)){
                    AlertDialog.Builder(this).setMessage("${offer.text}\n${offer.detail}\n"+t("These are unverified claims. Have you checked suitability and discussed the risk? Selecting sends an assignment to the group.","ये अप्रमाणित दावे हैं। उपयुक्तता और जोखिम पर बात की? चयन की सूचना समूह को मिलेगी।"))
                        .setPositiveButton(t("Assign this volunteer","इन्हें नियुक्त करें")){_,_->action{s.assign(view.report.id,offer.id)}}.setNegativeButton(t("Cancel","रद्द"),null).show()
                }
            }
            if(mine && view.assignment!=null && view.confirmations.isEmpty())label(card,t("Private arrival code: ","निजी आगमन कोड: ")+s.arrivalCode(view.report.id)+t("\nShare in person when the assigned responder reaches you. Never post it in a report. Code exchange is not proof of GPS location.","\nनियुक्त व्यक्ति के सामने पहुँचने पर दें। रिपोर्ट में न डालें। यह GPS स्थान का प्रमाण नहीं है।"),14f)
            if(view.chosen?.actor==s.signer.actor && view.arrivals.isEmpty() && view.assignment!=null)
                button(card,t("At the location — enter reporter's code","स्थान पर पहुँचे — रिपोर्टर का कोड डालें")){prompt(t("Report arrival","आगमन बताएँ"),t("Code received from reporter in person","सामने मिले रिपोर्टर का कोड"),32){s.arrive(view.report.id,it)}}
            if(mine && view.arrivals.isNotEmpty() && view.confirmations.isEmpty() && view.assignments.size==1)
                button(card,t("I see the assigned responder — confirm arrival","नियुक्त व्यक्ति सामने हैं — आगमन की पुष्टि")){
                    AlertDialog.Builder(this).setMessage(t("Confirm only if you personally see the assigned responder. This records your statement, not a verified rescue outcome.","केवल सामने नियुक्त व्यक्ति को देखकर पुष्टि करें। यह आपका बयान है, बचाव पूरा होने का प्रमाण नहीं।"))
                        .setPositiveButton(t("Confirm I see them","हाँ, सामने देख रहा हूँ")){_,_->action{s.confirm(view.report.id)}}.setNegativeButton(t("Cancel","रद्द"),null).show()
                }
            if(!mine && view.witnesses.none{it.actor==s.signer.actor})button(card,t("Add firsthand observation (not proof)","अपना प्रत्यक्ष अवलोकन जोड़ें (प्रमाण नहीं)")){
                prompt(t("What did you personally observe?","आपने खुद क्या देखा?"),t("Observation and uncertainty","अवलोकन और अनिश्चितता")){s.publish("WITNESS",view.report.id,view.report.id,it)}
            }
            if(view.chosen?.actor==s.signer.actor && view.confirmations.isNotEmpty() && view.care.isEmpty())
                button(card,t("I have started helping — record statement","मैंने मदद शुरू की — बयान दर्ज करें")){
                    AlertDialog.Builder(this).setMessage(t("Record only assistance you actually started. This does not certify treatment or a successful rescue.","केवल वास्तव में शुरू की मदद दर्ज करें। यह उपचार या सफल बचाव का प्रमाण नहीं है।"))
                        .setPositiveButton(t("Record help started","मदद शुरू दर्ज करें")){_,_->action{s.startCare(view.report.id)}}.setNegativeButton(t("Cancel","रद्द"),null).show()
                }
            if(mine && view.care.isNotEmpty() && view.outcomes.isEmpty())
                button(card,t("Need resolved — record reporter outcome","ज़रूरत पूरी — रिपोर्टर का परिणाम दर्ज करें")){
                    prompt(t("What need was resolved?","कौन सी ज़रूरत पूरी हुई?"),t("Your observed outcome; no medical diagnosis","आपने देखा परिणाम; चिकित्सा निदान नहीं")){s.resolve(view.report.id,it)}
                }
            button(card,t("Flag hazard / suspicious report","खतरा / संदिग्ध रिपोर्ट बताएँ")){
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
            val explanation=view.explanation()+(if(reqConfirm) "\n⚠️ "+t("Human confirmation recommended: unmodeled phrases or uncertainty detected.","मानव पुष्टि अनुशंसित: अप्रमाणित वाक्यांश या अनिश्चितता पाई गई।") else "")
            val history=view.events.joinToString("\n"){"${it.kind} · device ${it.actor.take(12)} · event ${it.id.take(8)}\n${it.text} ${it.detail}"}
            runOnUiThread {if(!isDestroyed)AlertDialog.Builder(this).setTitle(t("Evidence and explanation","प्रमाण और व्याख्या"))
                .setMessage(explanation+"\n\n"+t("Rule-based parsing; no medical diagnosis. Negated claims are not capabilities. No recognized word means unknown, not safe.","नियम आधारित पार्सिंग; चिकित्सा निदान नहीं। नकारा दावा क्षमता नहीं है। शब्द न मिलना अज्ञात है, सुरक्षित नहीं।")+"\n(Detected language: $lang)\n\n"+parsed.ifBlank{"No known claims found / कोई ज्ञात दावा नहीं"}+"\n\nSigned device history (not verified human identities):\n"+history)
                .setPositiveButton("OK",null)
                .setNeutralButton(t("Submit human clarification","मानव सुधार / स्पष्टीकरण")){_,_->
                    prompt(t("Human clarification / correction","मानव स्पष्टीकरण / सुधार"),t("Clarify actual need or role (recorded as signed witness)","वास्तविक ज़रूरत या सुधार स्पष्ट करें (साक्षी के रूप में दर्ज)")){
                        session?.publish("WITNESS",view.report.id,view.report.id,it)
                    }
                }.show()}
        }
    }
    override fun onDestroy(){HazardBridge.detach(session);peers?.close();peers=null;session?.changed=null;session?.outgoing=null;session?.meshOutgoing=null;worker.shutdown();super.onDestroy()}
}
