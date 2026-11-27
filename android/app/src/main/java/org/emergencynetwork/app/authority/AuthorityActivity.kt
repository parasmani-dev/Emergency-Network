package org.emergencynetwork.app.authority

import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import android.text.InputFilter
import android.widget.*
import androidx.appcompat.app.AlertDialog
import org.emergencynetwork.app.ui.ReadableDialogBuilder
import org.emergencynetwork.app.profile.*
import org.emergencynetwork.app.peer.*
import org.emergencynetwork.app.hazards.HazardBridge
import org.emergencynetwork.app.R
import org.emergencynetwork.app.nativecore.NativeCore
import org.emergencynetwork.app.ui.NetworkUi
import java.util.concurrent.Executors

class AuthorityActivity:LocalAccessActivity() {
    private lateinit var board:LinearLayout
    private lateinit var header:LinearLayout
    private lateinit var store:AuthorityStore
    private val worker=Executors.newSingleThreadExecutor()
    private var filter=0
    private var refreshing=false
    private var refreshAgain=false
    private val observer:()->Unit={refresh()}
    private fun t(en:String,hi:String)=NetworkUi.words(this,en,hi)
    private fun label(p:LinearLayout,s:String,size:Float=15f)=NetworkUi.text(this,s,size).also{p.addView(it);it.setTextIsSelectable(true)}
    private fun field(p:LinearLayout,hint:String,max:Int)=NetworkUi.field(this,p,hint,max,if(max>80)6 else 1)
    private fun button(p:LinearLayout,s:String,action:()->Unit)=NetworkUi.button(this,p,s,action=action)
    private fun notice(s:String){if(!isDestroyed)Toast.makeText(this,s,Toast.LENGTH_LONG).show()}
    override fun onCreate(state:Bundle?) {
        super.onCreate(state);store=AuthorityStore(this)
        val root=NetworkUi.column(this).apply{setPadding(NetworkUi.dp(this@AuthorityActivity,16),NetworkUi.dp(this@AuthorityActivity,8),NetworkUi.dp(this@AuthorityActivity,16),NetworkUi.dp(this@AuthorityActivity,8))}
        val scroll=ScrollView(this).apply{addView(root)}
        NetworkUi.shell(this,t("Command","कमांड"),"",3,scroll)
        header=NetworkUi.card(this,root)
        val settings=NetworkUi.disclosure(this,root,t("Authority settings & export","अधिकारी सेटिंग और निर्यात"))
        NetworkUi.notice(this,settings,t("A trusted key identifies your locally approved device, not verified government accreditation. Arrival and outcome still require separate human evidence.","विश्वसनीय कुंजी स्थानीय अनुमति वाली डिवाइस बताती है, सरकारी मान्यता नहीं। आगमन और परिणाम के लिए अलग मानवीय प्रमाण चाहिए।"))
        button(settings,t("Enable this device for prototype advisories","इस फ़ोन पर परीक्षण सलाह चालू करें")){activateOwn()}
        label(settings,t("Publishes to connected app phones only. No website or government upload is configured.","केवल जुड़े ऐप फ़ोन पर प्रकाशित होता है। वेबसाइट पर अपलोड नहीं होता।"),13f)

        button(settings,t("Approve a key in person","सामने मिलकर कुंजी की अनुमति दें")){approveDialog()}
        button(settings,t("Review / revoke approved keys","अनुमत कुंजियाँ देखें / हटाएँ")){revokeDialog()}
        button(settings,t("Export CAP-compatible ledger","CAP अनुरूप रिकॉर्ड निर्यात करें")){exportDialog()}
        val advisory=NetworkUi.disclosure(this,root,t("Broadcast public advisory","सार्वजनिक सलाह प्रसारित करें"))
        button(advisory,t("New official advisory","नई आधिकारिक सलाह")){advisoryDialog()}
        val filters=Spinner(this).apply{adapter=NetworkUi.spinnerAdapter(this@AuthorityActivity,arrayOf(t("Unassigned needs","बिना नियुक्ति की ज़रूरतें"),t("Under official response","अधिकारी सहायता में"),t("Community resolved","समुदाय द्वारा पूरे")))}
        root.addView(filters);filters.onItemSelectedListener=object:AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p:AdapterView<*>?,v:android.view.View?,position:Int,id:Long){filter=position;refresh()}
            override fun onNothingSelected(p:AdapterView<*>?){}
        }
        board=NetworkUi.column(this);root.addView(board)
        HazardBridge.observe(observer);refresh()
    }
    override fun onResume(){super.onResume();if(::store.isInitialized)refresh()}
    private fun runAction(block:(PeerSession)->Unit) {
        if(LocalAccess.required(this) && !LocalAccess.unlocked){notice(t("Unlock first","पहले अनलॉक करें"));return}
        worker.execute {try{HazardBridge.withSession(block);runOnUiThread{refresh();notice("Saved to this app. Delivery appears after connected phones acknowledge; no website upload.")}}catch(e:Exception){runOnUiThread{notice(e.message?:"Action failed")}}}
    }
    private fun refresh() {
        if(!::board.isInitialized || isDestroyed)return
        if(refreshing){refreshAgain=true;return};refreshing=true
        worker.execute {
            try {
                val events=HazardBridge.withSession{it.snapshot()};val views=PeerLedger(events).views();val own=HazardBridge.withSession{it.signer.actor};val keys=store.keys()
                val rows=views.map { view ->
                    val parsed=NativeCore.analyze(view.report.text,filesDir).optJSONArray("extracted_claims")
                    val tags=(0 until (parsed?.length()?:0)).map{parsed!!.getJSONObject(it)}.filter{it.optString("negation_status")=="AFFIRMED" && it.optString("role")!="OFFERED_CAPABILITY"}.map{it.optString("tag")}.toSet()
                    val high=tags.any{it in setOf("BOAT_TRANSPORT","STRUCTURAL_COLLAPSE","MEDICAL_ASSISTANCE","MEDICAL_DOCTOR","OXYGEN_SUPPLY","DIALYSIS_PROCEDURE")}
                    Triple(view,high,AuthorityPolicy.dispatches(view,events,keys))
                }.filter { (v,_,official)->when(filter){1->official.isNotEmpty() && !v.resolved;2->v.resolved;else->!v.resolved && v.assignments.isEmpty() && official.isEmpty()} }
                    .sortedWith(compareByDescending<Triple<IncidentView,Boolean,List<PeerEvent>>>{listOf("LOW","MEDIUM","HIGH","CRITICAL").indexOf(it.first.report.level)}.thenByDescending{it.second}.thenBy{it.first.report.id})
                runOnUiThread {
                    if(!isDestroyed){
                        header.removeAllViews();NetworkUi.badge(this,header,if(own in keys)t("LOCALLY APPROVED AUTHORITY KEY","स्थानीय अनुमति वाली अधिकारी कुंजी") else t("CIVILIAN / UNAPPROVED KEY","नागरिक / बिना अनुमति की कुंजी"))
                        val credentials = NetworkUi.disclosure(this,header,t("This device key","इस डिवाइस की कुंजी"))
                        label(credentials,"${store.unit(own).orEmpty()}\n$own",12f)
                        val toggle=Switch(this).apply{text=t("Authority broadcast mode","अधिकारी प्रसारण मोड");typeface=NetworkUi.readableTypeface(android.graphics.Typeface.NORMAL);textSize=14f;setTextColor(getColor(R.color.on_surface));isChecked=store.active(own);isEnabled=own in keys}
                        header.addView(toggle);toggle.setOnCheckedChangeListener{_,on->store.setActive(own,on)}
                        board.removeAllViews();NetworkUi.sectionHeader(this,board,t("${rows.size} requests in this filter","इस फ़िल्टर में ${rows.size} अनुरोध"))
                        rows.forEach { (v,high,official)->
                            val card=NetworkUi.card(this,board);NetworkUi.badge(this,card,"${v.report.level}"+(if(high)t(" · recognized priority need"," · पहचानी प्राथमिक ज़रूरत") else ""))
                            NetworkUi.cardTitle(this,card,org.emergencynetwork.app.nativecore.ClausePresentation.summary(NativeCore.analyze(v.report.text,filesDir),resources.configuration.locales[0].language=="hi"));NetworkUi.metaText(this,card,SharedProfiles.label(events,v.report.actor));NetworkUi.bodyText(this,card,v.status)
                            official.forEach{label(card,"${it.detail}: ${it.text}")}
                            if(!v.resolved)button(card,t("Respond as authority","अधिकारी की सहायता दर्ज करें")){dispatchDialog(v.report.id)}
                            NetworkUi.applyReadableFont(card)
                        }
                        val advisories=events.filter{it.kind=="OFFICIAL_ADVISORY"}
                        if (advisories.isNotEmpty()) NetworkUi.sectionHeader(this, board, t("Public advisories", "सार्वजनिक सलाह"))
                        advisories.forEach { e ->
                            val card = NetworkUi.card(this, board)
                            NetworkUi.badge(this, card, if (AuthorityPolicy.verified(e, events, keys)) t("Locally approved authority advisory", "स्थानीय अनुमति वाले अधिकारी की सलाह") else t("UNVERIFIED AUTHORITY CLAIM", "अप्रमाणित अधिकारी दावा"))
                            NetworkUi.cardTitle(this, card, AdvisoryPresentation.category(e.detail))
                            NetworkUi.bodyText(this, card, e.text)
                            NetworkUi.metaText(this, card, "Stored by ${AdvisoryPresentation.receipts(e, events).size} other device(s); not confirmation of an operating camp")
                            NetworkUi.applyReadableFont(card)
                        }
                    }
                    refreshing=false;if(refreshAgain){refreshAgain=false;refresh()}
                }
            } catch(e:Exception) {runOnUiThread {if(!isDestroyed){header.removeAllViews();label(header,t("Open Hub first to load the shared journal. No competing journal writer is started.","साझा रिकॉर्ड लोड करने के लिए पहले समूह खोलें।"));board.removeAllViews()};refreshing=false}}
        }
    }
    private fun activateOwn(){
        if(LocalAccess.required(this)&&!LocalAccess.unlocked){notice("Unlock first");return}
        val own=runCatching{HazardBridge.withSession{it.signer.actor}}.getOrElse{notice("Open Hub first, then return to Command");return}
        val body=NetworkUi.column(this)
        label(body,"This explicitly approves this device's own key locally and enables prototype broadcasts. It does not prove government accreditation. Other phones must approve this full key separately for a verified badge.\n$own")
        val unit=field(body,"Unit / camp name",80).apply{setText(store.unit(own).orEmpty())}
        val d=AlertDialog.Builder(this).setTitle("Enable local authority mode?").setView(body).setNegativeButton("Cancel",null).setPositiveButton("Approve locally & enable",null).create()
        d.setOnShowListener{d.getButton(-1).setOnClickListener{
            val name=unit.text.toString().trim()
            if(name.isBlank()){unit.error="Enter your unit or camp name";return@setOnClickListener}
            val save={runCatching{store.approve(own,name);store.setActive(own,true)}.onSuccess{d.dismiss();refresh();notice("Enabled. Create an advisory; connect phones for delivery.")}.onFailure{notice(it.message?:"Could not enable")};Unit}
            if(getSystemService(KeyguardManager::class.java).isDeviceSecure)authenticate{ok->if(ok)save()}else save()
        }};d.show()
    }
    private fun approveDialog() {
        val body=NetworkUi.column(this);val key=field(body,t("Full 64-character device fingerprint","डिवाइस की पूरी 64 अक्षर कुंजी"),64);val unit=field(body,t("Unit label (locally recorded)","यूनिट नाम (स्थानीय रिकॉर्ड)"),80)
        label(body,t("Compare the full key face to face. Approving here affects this phone only and does not prove government accreditation. To emit, approve this phone's own key as well.","पूरी कुंजी सामने मिलाएँ। अनुमति केवल इस फ़ोन पर लागू है, सरकारी मान्यता नहीं है। प्रसारण के लिए इस फ़ोन की कुंजी की अनुमति भी दें।"))
        val dialog=ReadableDialogBuilder(this).setTitle(t("Approve authority key","अधिकारी कुंजी की अनुमति")).setView(body).setPositiveButton(t("Approve compared key","मिलाई कुंजी की अनुमति"),null).setNegativeButton(t("Cancel","रद्द"),null).create()
        dialog.setOnShowListener{dialog.getButton(-1).setOnClickListener {
            val actor=key.text.toString().trim();val name=unit.text.toString().trim()
            if(!AuthorityPolicy.validKey(actor) || name.isBlank()){key.error=t("Enter full key and unit","पूरी कुंजी और यूनिट लिखें");return@setOnClickListener}
            val save={runCatching{store.approve(actor,name)}.onSuccess{dialog.dismiss();refresh()}.onFailure{notice(it.message?:"Invalid key")};Unit}
            if(getSystemService(KeyguardManager::class.java).isDeviceSecure)authenticate{ok->if(ok)save()} else save()
        }};dialog.show()
    }
    private fun revokeDialog() {
        val keys=store.keys().sorted();if(keys.isEmpty()){notice(t("No approved authority keys","कोई अनुमत अधिकारी कुंजी नहीं"));return}
        AlertDialog.Builder(this).setTitle(t("Revoke local approval","स्थानीय अनुमति हटाएँ")).setItems(keys.map{"${store.unit(it)} · $it"}.toTypedArray()){_,i->
            AlertDialog.Builder(this).setMessage(t("Remove this key's authority status on this phone? Signed history stays intact.","इस फ़ोन पर कुंजी की अधिकारी अनुमति हटाएँ? इतिहास सुरक्षित रहेगा।")).setPositiveButton(t("Revoke","हटाएँ")){_,_->store.revoke(keys[i]);refresh()}.setNegativeButton("Cancel",null).show()
        }.show()
    }
    private fun dispatchDialog(id:String) {
        val body=NetworkUi.column(this);val unit=field(body,t("Responder unit / boat ID","सहायक यूनिट / नाव ID"),80);val note=field(body,t("Action and instructions; ETA is a claim","कार्रवाई और निर्देश; समय अनुमान है"),500)
        runCatching{unit.setText(store.unit(HazardBridge.withSession{it.signer.actor}).orEmpty())}
        label(body,t("Confirm your unit is responding. Existing volunteers and arrival records are preserved; coordinate before sending another team.","पुष्टि करें कि यूनिट मदद कर रही है। पुराने स्वयंसेवक और आगमन रिकॉर्ड सुरक्षित रहेंगे; दूसरी टीम से पहले समन्वय करें।"))
        val d=AlertDialog.Builder(this).setTitle(t("Official response commitment","अधिकारी सहायता की सहमति")).setView(body).setPositiveButton(t("Sign response","हस्ताक्षर करके दर्ज करें"),null).setNegativeButton("Cancel",null).create()
        d.setOnShowListener{d.getButton(-1).setOnClickListener{if(unit.text.isBlank() || note.text.isBlank()){note.error=t("Unit and action are required","यूनिट और कार्रवाई आवश्यक");return@setOnClickListener};val u=unit.text.toString();val n=note.text.toString();d.dismiss();runAction{it.officialDispatch(id,u,n)}}};d.show()
    }
    private fun advisoryDialog() {
        val own=runCatching{HazardBridge.withSession{it.signer.actor}}.getOrNull()
        if(own==null || !store.active(own)){notice("Enable this device for prototype advisories first");activateOwn();return}
        val body=NetworkUi.column(this);val category=Spinner(this).apply{adapter=ArrayAdapter(this@AuthorityActivity,android.R.layout.simple_spinner_dropdown_item,AuthorityPolicy.categories.toTypedArray())};body.addView(category)
        val title=field(body,t("Advisory title","सलाह शीर्षक"),80);val landmark=field(body,t("Landmark directions / instructions","स्थान के संकेत / निर्देश"),400)
        val urgency=Spinner(this).apply{adapter=ArrayAdapter(this@AuthorityActivity,android.R.layout.simple_spinner_dropdown_item,arrayOf("LOW","MEDIUM","HIGH","CRITICAL"))};body.addView(urgency)
        val d=AlertDialog.Builder(this).setTitle(t("Broadcast official advisory","आधिकारिक सलाह प्रसारित करें")).setView(body).setPositiveButton(t("Sign advisory","सलाह हस्ताक्षर करें"),null).setNegativeButton("Cancel",null).create()
        d.setOnShowListener{d.getButton(-1).setOnClickListener{if(title.text.isBlank() || landmark.text.isBlank()){landmark.error=t("Title and directions required","शीर्षक और निर्देश आवश्यक");return@setOnClickListener};val c=category.selectedItem.toString();val a=title.text.toString();val b=landmark.text.toString();val u=urgency.selectedItem.toString();d.dismiss();runAction{it.officialAdvisory(c,a,b,u)}}};d.show()
    }
    private fun exportDialog() {
        AlertDialog.Builder(this).setMessage(t("Export contains health/location reports and signed device history. Choose a private destination and share only with an intended recipient. CAP status is Test; no automatic NDMA upload.","निर्यात में स्वास्थ्य/स्थान रिपोर्ट और हस्ताक्षर इतिहास हैं। निजी स्थान चुनें। CAP स्थिति Test है; NDMA पर अपने आप नहीं भेजा जाएगा।"))
            .setPositiveButton(t("Choose export destination","निर्यात स्थान चुनें")){_,_->startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip").putExtra(Intent.EXTRA_TITLE,"emergency-relief-export.zip"),108)}.setNegativeButton("Cancel",null).show()
    }
    @Deprecated("Platform result API retained for offline minSdk compatibility")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==108 && resultCode==RESULT_OK && data?.data!=null){val uri=data.data!!;runAction{s->val output=contentResolver.openOutputStream(uri,"w")?:error("No output stream");ReliefExport.write(output,s.snapshot(),store.keys(),System.currentTimeMillis());runOnUiThread{notice(t("Export saved","निर्यात सहेजा"))}}}
    }
    override fun onDestroy(){HazardBridge.remove(observer);worker.shutdown();super.onDestroy()}
}
