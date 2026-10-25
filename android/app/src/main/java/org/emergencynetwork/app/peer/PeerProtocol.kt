package org.emergencynetwork.app.peer

import java.io.*
import java.security.*
import java.security.spec.X509EncodedKeySpec
import java.util.UUID
import org.emergencynetwork.app.hazards.HazardHistory

/** Explicit research profile, separate from the future canonical disaster envelope. */
data class PeerEvent(val id: String, val kind: String, val incident: String, val ref: String,
    val text: String, val detail: String, val level: String, val publicKey: ByteArray, val signature: ByteArray) {
    val actor: String get() = fingerprint(publicKey)
    fun body(): ByteArray = ByteArrayOutputStream().also { bytes -> DataOutputStream(bytes).use { out ->
        out.writeUTF("EN-PEER-1")
        listOf(id, kind, incident, ref, text, detail, level).forEach(out::writeUTF)
        out.writeInt(publicKey.size); out.write(publicKey)
    }}.toByteArray()
    fun encode(): ByteArray = ByteArrayOutputStream().also { bytes -> DataOutputStream(bytes).use {
        val body = body(); it.writeInt(body.size); it.write(body); it.writeInt(signature.size); it.write(signature)
    }}.toByteArray().also { require(it.size <= MAX_EVENT) }
    fun verified(): Boolean = runCatching {
        require(id == UUID.fromString(id).toString() && incident == UUID.fromString(incident).toString())
        require(kind in KINDS && ref.length <= 36 && text.codePointCount(0,text.length) <= 500 && detail.codePointCount(0,detail.length) <= 256 && level.length <= 128)
        if(kind in setOf("CASUALTY_TRIAGE","TRIAGE_UPDATE")) {
            org.emergencynetwork.app.triage.TriageWire.validate(this)
        } else if(kind in setOf("OFFICIAL_DISPATCH","OFFICIAL_ADVISORY")) {
            require(ref==UUID.fromString(ref).toString())
            org.emergencynetwork.app.authority.AuthorityPolicy.validate(this)
        } else if(kind in setOf("PROFILE","REVIEW")) {
            org.emergencynetwork.app.profile.SharedProfiles.validate(this)
        } else if(kind in setOf("HAZARD","HAZARD_UPDATE","HAZARD_CLEAR")) {
            HazardHistory.validateEventFields(kind,id,ref,text,detail,level)
        } else if(kind=="REPORT") {
            require(id==incident && ref.isEmpty() && text.isNotBlank() && level in setOf("LOW","MEDIUM","HIGH","CRITICAL"))
        } else {
            require(ref==UUID.fromString(ref).toString() && level.isEmpty())
            when(kind) {
                "VOLUNTEER" -> require(text.isNotBlank() && detail.isNotBlank())
                "ASSIGN" -> require(text.matches(Regex("[0-9a-f]{64}")) && detail.isEmpty())
                "ARRIVAL" -> require(text.matches(Regex("[A-Z0-9]{1,32}")) && detail.isEmpty())
                "CONFIRM", "CARE", "RECEIPT" -> require(text.isEmpty() && detail.isEmpty())
                else -> require(text.isNotBlank() && detail.isEmpty())
            }
        }
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(publicKey))
        require(key is java.security.interfaces.ECPublicKey && key.params.curve.field.fieldSize == 256)
        Signature.getInstance("SHA256withECDSA").run { initVerify(key); update(body()); verify(signature) }
    }.getOrDefault(false)
    companion object {
        const val MAX_EVENT = 4096
        val KINDS = setOf("CASUALTY_TRIAGE", "TRIAGE_UPDATE", "REPORT", "VOLUNTEER", "ASSIGN", "ARRIVAL", "CONFIRM", "CARE", "OUTCOME", "WITNESS", "RECEIPT", "UNSAFE", "HAZARD", "HAZARD_UPDATE", "HAZARD_CLEAR", "PROFILE", "REVIEW", "WITHDRAW", "OFFICIAL_DISPATCH", "OFFICIAL_ADVISORY")
        fun decode(bytes: ByteArray): PeerEvent {
            require(bytes.size <= MAX_EVENT)
            return DataInputStream(ByteArrayInputStream(bytes)).use { input ->
                val size=input.readInt(); require(size in 1..MAX_EVENT && size <= input.available()-8)
                val body=ByteArray(size);input.readFully(body)
                val sigSize=input.readInt();require(sigSize in 1..128 && sigSize==input.available())
                val sig=ByteArray(sigSize);input.readFully(sig)
                DataInputStream(ByteArrayInputStream(body)).use { b ->
                    require(b.readUTF()=="EN-PEER-1")
                    val f=List(7){b.readUTF()};val n=b.readInt();require(n in 1..256 && n==b.available())
                    val key=ByteArray(n);b.readFully(key)
                    PeerEvent(f[0],f[1],f[2],f[3],f[4],f[5],f[6],key,sig).also { require(it.verified()) }
                }
            }
        }
    }
}

fun fingerprint(key: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(key).joinToString("") { "%02x".format(it) }

class PeerSigner(private val key: KeyPair) {
    val actor = fingerprint(key.public.encoded)
    val publicKey: ByteArray get() = key.public.encoded
    fun signTransport(bytes: ByteArray): ByteArray = Signature.getInstance("SHA256withECDSA").run { initSign(key.private); update(bytes); sign() }
    fun event(kind:String, incident:String?=null, ref:String="", text:String="", detail:String="", level:String=""): PeerEvent {
        val id=UUID.randomUUID().toString()
        val unsigned=PeerEvent(id,kind,incident?:id,if(kind=="OFFICIAL_ADVISORY" && ref.isEmpty())id else ref,text,detail,level,key.public.encoded,byteArrayOf())
        val sig=Signature.getInstance("SHA256withECDSA").run { initSign(key.private);update(unsigned.body());sign() }
        return unsigned.copy(signature=sig).also { require(it.verified());it.encode() }
    }
}

data class IncidentView(val report:PeerEvent, val events:List<PeerEvent>,val capacityConflict:Boolean=false) {
    private val allVolunteers get() = events.filter { it.kind=="VOLUNTEER" && it.ref==report.id && it.actor!=report.actor }
    val allAssignments get() = events.filter { e -> e.kind=="ASSIGN" && e.actor==report.actor && allVolunteers.any { it.id==e.ref } }
    val withdrawals get() = events.filter { e -> e.kind=="WITHDRAW" && allAssignments.any { a -> a.id==e.ref && allVolunteers.any { it.id==a.ref && it.actor==e.actor } } }
    val volunteers get() = allVolunteers.filter { offer -> allAssignments.none { a -> a.ref==offer.id && withdrawals.any { it.ref==a.id } } }
    val assignments get() = allAssignments.filter { a -> withdrawals.none { it.ref==a.id } }
    val assignment get() = assignments.singleOrNull()
    val chosen get() = volunteers.firstOrNull { it.id==assignment?.ref }
    val recordedArrivals get() = events.filter { arrival -> arrival.kind=="ARRIVAL" && allAssignments.any { assigned ->
        assigned.id==arrival.ref && allVolunteers.any { it.id==assigned.ref && it.actor==arrival.actor } && fingerprint(arrival.text.toByteArray())==assigned.text
    } }
    val arrivals get() = recordedArrivals.filter { e -> assignments.any { it.id==e.ref } }
    val confirmations get() = events.filter { e -> e.kind=="CONFIRM" && e.actor==report.actor && arrivals.any { it.id==e.ref } }
    val care get() = events.filter { e -> e.kind=="CARE" && e.actor==chosen?.actor && confirmations.any { it.id==e.ref } }
    val outcomes get() = events.filter { e -> e.kind=="OUTCOME" && e.actor==report.actor && e.text.isNotBlank() && care.any { it.id==e.ref } }
    val resolved get() = outcomes.isNotEmpty() && assignments.size==1 && !capacityConflict
    val officialClaims get() = events.filter { it.kind=="OFFICIAL_DISPATCH" && it.ref==report.id }
    val unsafe get() = events.filter { it.kind=="UNSAFE" }
    val witnesses get() = events.filter { it.kind=="WITNESS" && it.ref==report.id && it.actor!=report.actor }.distinctBy { it.actor }
    val receipts get() = events.filter { it.kind=="RECEIPT" && it.ref==report.id && it.actor!=report.actor }.distinctBy { it.actor }
    val receiptActors: List<String> get() = receipts.map { it.actor.take(12) }
    fun deliveryStatus(): String = if (receipts.isEmpty()) {
        "Draft / pending radio transport — awaiting peer storage receipt; 0 peer device(s) acknowledged storage"
    } else {
        "Storage acknowledged by ${receipts.size} peer device(s) [${receiptActors.joinToString(", ")}]; storage receipt only, not consent or rescue"
    }
    val status: String get() = when {
        assignments.size>1 -> "CONFLICT — multiple assignments; ${arrivals.size} arrival record(s) protected. Contact reporter; do not remotely cancel."
        capacityConflict -> "CAPACITY CONFLICT — this device is assigned to another unresolved report. Contact reporters; preserve recorded arrivals."
        outcomes.isNotEmpty() -> "RESOLVED ACCORDING TO REPORTER — ${outcomes.first().text}"
        care.isNotEmpty() -> "HELP STARTED ACCORDING TO RESPONDER — outcome unknown"
        confirmations.isNotEmpty() -> "ARRIVAL CONFIRMED BY REPORTER — outcome still unknown"
        arrivals.isNotEmpty() -> "ARRIVAL CLAIMED — reporter confirmation pending"
        assignment!=null -> "ASSIGNED — volunteer and reporter agreed"
        withdrawals.isNotEmpty() -> "NEEDS HELP AGAIN — responder withdrew; ${volunteers.size} available offer(s). Previous arrival history retained."
        volunteers.isNotEmpty() -> "VOLUNTEER OFFER — reporter must choose"
        else -> "OPEN — no responder assigned"
    }
    fun explanation():String = (if(withdrawals.isNotEmpty()) "${withdrawals.size} explicit responder withdrawal(s); arrival records are retained. Assistance is still needed until a new outcome. " else "") + "Urgency: ${report.level}, selected by the reporter, not a medical diagnosis. " +
        "Report authenticity: unverified; ${witnesses.size} distinct device witness claim(s), not verified people. " +
        "${receipts.size} peer device(s) acknowledged storage; receipt is not rescue. " +
        (chosen?.let { "Reporter selected device ${it.actor.take(12)} with self-declared capabilities ‘${it.text}’, because ‘${it.detail}’. Credentials are unverified. " } ?: "No assignment without a volunteer offer and reporter selection. ") +
        if (unsafe.isNotEmpty()) "HAZARD / CONCERN: ${unsafe.last().text}. No safe route has been established." else "No route safety or GPS proximity has been verified."
}

/** Append-only union: duplicates are idempotent; reordered dependencies are reevaluated. */
class PeerLedger(initial: List<PeerEvent> = emptyList()) {
    private val events=linkedMapOf<String,PeerEvent>()
    init { initial.forEach { merge(it) } }
    @Synchronized fun snapshot()=events.values.toList()
    @Synchronized fun fork()=PeerLedger().also { it.events.putAll(events) }
    @Synchronized fun merge(event:PeerEvent):Boolean {
        require(event.verified())
        val previous=events[event.id]
        if(previous!=null) { require(previous.encode().contentEquals(event.encode()));return false }
        require(event.kind !in org.emergencynetwork.app.triage.TriageWire.kinds || events.values.count { it.kind in org.emergencynetwork.app.triage.TriageWire.kinds }<128) { "Casualty history capacity reached (128); existing tags retained" }
        require(event.kind!="CASUALTY_TRIAGE" || events.values.count { it.kind=="CASUALTY_TRIAGE" }<64) { "Casualty tag capacity reached (64)" }
        require(events.size<512) { "Event capacity reached; existing history preserved" }
        require(event.kind!="REPORT" || events.values.count { it.kind=="REPORT" }<32) { "Shared report capacity reached (32); existing history preserved" }
        require(event.kind!="HAZARD" || events.values.count{it.kind=="HAZARD"}<24) { "Shared hazard capacity reached (24); existing history preserved" }
        require(events.values.count { it.actor==event.actor }<128) { "Per-device history budget reached" }
        require(events.values.count { it.actor==event.actor && it.incident==event.incident && it.kind==event.kind }<8) { "Per-device event limit" }
        events[event.id]=event;return true
    }
    @Synchronized fun views():List<IncidentView> {
        val views=events.values.filter { it.kind=="REPORT" && it.id==it.incident && it.ref.isEmpty() && it.text.isNotBlank() && it.level in setOf("LOW","MEDIUM","HIGH","CRITICAL") }
            .map { r -> IncidentView(r,events.values.filter { it.incident==r.id }) }
        return views.map { view -> view.copy(capacityConflict=view.outcomes.isEmpty() && view.chosen!=null && views.count { it.chosen?.actor==view.chosen?.actor && it.outcomes.isEmpty() }>1) }
    }
}
