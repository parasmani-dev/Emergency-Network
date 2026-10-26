package org.emergencynetwork.app.peer

import android.content.Context
import org.emergencynetwork.app.profile.SharedProfiles
import org.emergencynetwork.app.alerts.StageNotifications
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.*
import java.security.*
import java.security.spec.ECGenParameterSpec

class PeerSession(private val context:Context, keyAlias:String="emergency-peer-v1") {
    private val file=AtomicFile(File(context.filesDir,"peer-events-v1.bin"))
    private val preferences=context.getSharedPreferences("arrival_codes",Context.MODE_PRIVATE)
    val signer:PeerSigner
    private val alerts=StageNotifications(context)
    private var ledger:PeerLedger
    var outgoing:((PeerEvent)->Unit)?=null
    var meshOutgoing:((PeerEvent, String?)->Unit)?=null
    var changed:(()->Unit)?=null
    init {
        val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        val alias=keyAlias
        if(!store.containsAlias(alias))KeyPairGenerator.getInstance("EC","AndroidKeyStore").apply {
            initialize(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1")).setDigests(KeyProperties.DIGEST_SHA256).build())
        }.generateKeyPair()
        signer=PeerSigner(KeyPair(store.getCertificate(alias).publicKey,store.getKey(alias,null) as PrivateKey))
        val loaded=mutableListOf<PeerEvent>()
        if(file.baseFile.exists() || File(file.baseFile.path+".bak").exists())file.openRead().use { stream ->
            require(stream.channel.size()<=512L*(PeerEvent.MAX_EVENT+4)+4){"History exceeds storage limit"}
            val input=DataInputStream(stream);val count=input.readInt();require(count in 0..512)
            repeat(count){val size=input.readInt();require(size in 1..PeerEvent.MAX_EVENT);val bytes=ByteArray(size);input.readFully(bytes);loaded+=PeerEvent.decode(bytes)}
            require(input.read()==-1){"Unexpected trailing history data"}
        }
        ledger=PeerLedger(loaded)
    }
    @Synchronized fun snapshot()=ledger.snapshot()
    @Synchronized fun views()=ledger.views()
    @Synchronized fun receive(event:PeerEvent, sourcePeer:String?=null) {
        val beforeEvents=ledger.snapshot();val beforeViews=ledger.views()
        val next=ledger.fork()
        if(!next.merge(event)) {
            acknowledgeReport(event) // recover if the process stopped after report commit but before its receipt
            return
        }
        val bytes=ByteArrayOutputStream().also { buffer ->
            DataOutputStream(buffer).use { output ->
                val all=next.snapshot();output.writeInt(all.size)
                all.forEach {val body=it.encode();output.writeInt(body.size);output.write(body)}
            }
        }.toByteArray()
        val stream=file.startWrite()
        try {
            stream.write(bytes);stream.flush();stream.fd.sync();file.finishWrite(stream)
        }catch(e:Exception){file.failWrite(stream);throw e}
        // AtomicFile logs some replacement failures rather than throwing. Never ACK
        // until a bounded read-back proves the exact committed snapshot is readable.
        file.openRead().use { require(it.readBytesBounded(bytes.size+1).contentEquals(bytes)){"Storage verification failed; no receipt sent"} }
        ledger=next
        // Optional UI/radio/notification failures cannot roll back a committed signed event or suppress its receipt.
        runCatching{outgoing?.invoke(event)};runCatching{meshOutgoing?.invoke(event,sourcePeer)};runCatching{changed?.invoke()}
        runCatching{alerts.committed(beforeEvents,beforeViews,ledger.snapshot(),ledger.views())}
        acknowledgeReport(event)
    }
    private fun acknowledgeReport(event:PeerEvent) {
        if(event.kind in setOf("REPORT","OFFICIAL_ADVISORY") && event.actor!=signer.actor && ledger.snapshot().none {it.kind=="RECEIPT" && it.actor==signer.actor && it.ref==event.id})
            publish("RECEIPT",event.incident,event.id)
    }
    private fun InputStream.readBytesBounded(limit:Int):ByteArray {
        val output=ByteArrayOutputStream();val block=ByteArray(8192);var remaining=limit
        while(remaining>0){val read=read(block,0,minOf(block.size,remaining));if(read<0)break;output.write(block,0,read);remaining-=read}
        return output.toByteArray()
    }
    @Synchronized fun publish(kind:String,incident:String?=null,ref:String="",text:String="",detail:String="",level:String="") {
        receive(signer.event(kind,incident,ref,text,detail,level), null)
    }
    @Synchronized fun profile(actor:String=signer.actor)=SharedProfiles.profile(snapshot(),actor)
    @Synchronized fun displayName(actor:String)=SharedProfiles.label(snapshot(),actor)
    @Synchronized fun saveProfile(name:String,role:String) {
        require(SharedProfiles.validName(name) && role in SharedProfiles.roles){"Use 2–40 letters/numbers/spaces; no control characters"}
        val current=profile()
        require(current!=null || snapshot().none{it.kind=="PROFILE" && it.actor==signer.actor}){"Conflicting profile history; do not replace the signing identity"}
        if(current?.name==name && current.role==role)return
        publish("PROFILE",current?.root,current?.head?:"",name,role)
    }
    @Synchronized fun review(id:String,target:String,rating:Int,note:String) {
        val view=views().first{it.report.id==id}
        require(SharedProfiles.mayReview(snapshot(),view,signer.actor,target)){"Only the reporter and assigned helper can review each other after a recorded outcome, once per incident"}
        require(rating in 1..5 && SharedProfiles.validReview(note))
        publish("REVIEW",id,view.outcomes.first().id,note,target,rating.toString())
    }
    @Synchronized fun volunteer(id:String,skills:String,reason:String) {
        val view=views().first{it.report.id==id}
        require(view.report.actor!=signer.actor && view.assignments.isEmpty() && view.unsafe.isEmpty()){"Already assigned or a hazard was reported; discuss before proceeding"}
        require(views().none{it.chosen?.actor==signer.actor && it.outcomes.isEmpty()}){"You already have an active assignment; do not promise the same capacity twice"}
        require(skills.isNotBlank() && reason.isNotBlank())
        require(view.volunteers.none{it.actor==signer.actor}){"You already volunteered"}
        publish("VOLUNTEER",id,id,skills,reason)
    }
    @Synchronized fun assign(id:String,offer:String) {
        val view=views().first{it.report.id==id}
        require(view.report.actor==signer.actor && view.assignments.isEmpty() && view.unsafe.isEmpty())
        val volunteer=view.volunteers.first{it.id==offer}
        require(views().none{it.chosen?.actor==volunteer.actor && it.outcomes.isEmpty()}){"This volunteer already has another known active assignment"}
        val alphabet="ABCDEFGHJKLMNPQRSTUVWXYZ23456789";val random=SecureRandom()
        val code=(1..10).map{alphabet[random.nextInt(alphabet.length)]}.joinToString("")
        require(preferences.edit().putString(id,code).commit())
        publish("ASSIGN",id,offer,fingerprint(code.toByteArray()))
    }
    fun arrivalCode(id:String):String?=preferences.getString(id,null)
    @Synchronized fun arrive(id:String,code:String) {
        val view=views().first{it.report.id==id}
        require(view.chosen?.actor==signer.actor && view.assignment!=null && view.arrivals.isEmpty())
        val normalized=code.trim().uppercase(java.util.Locale.ROOT)
        require(fingerprint(normalized.toByteArray())==view.assignment!!.text){"Arrival code does not match. Ask the reporter in person."}
        publish("ARRIVAL",id,view.assignment!!.id,normalized)
    }
    @Synchronized fun officialDispatch(id:String,unit:String,note:String) {
        val view=views().first{it.report.id==id};require(!view.resolved)
        val store=org.emergencynetwork.app.authority.AuthorityStore(context)
        require(org.emergencynetwork.app.authority.AuthorityPolicy.dispatches(view,snapshot(),store.keys()).none{it.actor==signer.actor}){"Your unit has already committed to this request"}
        publish("OFFICIAL_DISPATCH",id,id,note,unit,store.nextLevel(signer.actor,snapshot(),view.report.level))
    }
    @Synchronized fun officialAdvisory(category:String,title:String,directions:String,urgency:String) {
        require(title.isNotBlank() && directions.isNotBlank() && title.length<=80 && directions.length<=400)
        val store=org.emergencynetwork.app.authority.AuthorityStore(context)
        publish("OFFICIAL_ADVISORY",text=title+"\n"+directions,detail=category,level=store.nextLevel(signer.actor,snapshot(),urgency))
    }
    @Synchronized fun withdraw(id:String,reason:String) {
        val view=views().first{it.report.id==id}
        require(!view.resolved && reason.isNotBlank())
        val assignment=view.assignments.singleOrNull { a -> view.volunteers.any { it.id==a.ref && it.actor==signer.actor } }
        require(assignment!=null){"Only the assigned responder can withdraw their own commitment"}
        publish("WITHDRAW",id,assignment.id,reason)
    }
    @Synchronized fun confirm(id:String) {
        val view=views().first{it.report.id==id}
        require(view.report.actor==signer.actor && view.arrivals.isNotEmpty() && view.confirmations.isEmpty() && view.assignments.size==1)
        publish("CONFIRM",id,view.arrivals.first().id)
    }
    @Synchronized fun startCare(id:String) {
        val view=views().first{it.report.id==id}
        require(view.chosen?.actor==signer.actor && view.confirmations.isNotEmpty() && view.care.isEmpty())
        publish("CARE",id,view.confirmations.first().id)
    }
    @Synchronized fun resolve(id:String,outcome:String) {
        val view=views().first{it.report.id==id}
        require(view.report.actor==signer.actor && view.care.isNotEmpty() && view.outcomes.isEmpty() && outcome.isNotBlank())
        publish("OUTCOME",id,view.care.first().id,outcome)
    }
}
