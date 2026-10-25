package org.emergencynetwork.app.alerts

import org.emergencynetwork.app.peer.*
import org.emergencynetwork.app.hazards.HazardHistory
import org.emergencynetwork.app.profile.SharedProfiles

data class StageAlert(val id:String,val incident:String,val kind:String,val urgent:Boolean=false)

/** Project validated lifecycle dependencies first. An arbitrary signed status packet is not a transition. */
object StagePolicy {
    private fun eligible(events:List<PeerEvent>,views:List<IncidentView>):List<StageAlert> {
        val out=mutableListOf<StageAlert>()
        views.forEach { v ->
            fun add(es:List<PeerEvent>) {es.forEach{out+=StageAlert(it.id,v.report.id,it.kind,it.kind in setOf("UNSAFE","WITHDRAW") || (it.kind=="REPORT" && v.report.level=="CRITICAL"))}}
            add(listOf(v.report));add(v.volunteers);add(v.assignments);add(v.arrivals);add(v.confirmations);add(v.care);add(v.outcomes)
            add(v.witnesses);add(v.unsafe);add(v.withdrawals)
            if(v.assignments.size>1 || v.capacityConflict)out+=StageAlert("conflict:${v.report.id}:${v.assignments.map{it.id}.sorted().joinToString("|")}",v.report.id,"CONFLICT",true)
            // A receipt storm is one storage-stage alert, not one sound for each relay.
            if(v.receipts.isNotEmpty())out+=StageAlert("receipt:${v.report.id}",v.report.id,"RECEIPT")
        }
        HazardHistory.groups(events).forEach { g ->
            (g.observations+g.clearClaims).forEach{out+=StageAlert(it.id,it.incident,it.kind,it.kind!="HAZARD_CLEAR")}
        }
        events.filter{it.kind in setOf("OFFICIAL_DISPATCH","OFFICIAL_ADVISORY")}.forEach{out+=StageAlert(it.id,it.incident,it.kind,true)}
        events.filter{it.kind=="REVIEW"}.map{it.detail}.distinct().forEach { target ->
            SharedProfiles.reviews(events,views,target).forEach{out+=StageAlert(it.id,it.incident,"REVIEW")}
        }
        events.filter{it.kind in setOf("CASUALTY_TRIAGE","TRIAGE_UPDATE")}.forEach{out+=StageAlert(it.id,it.incident,it.kind)}
        return out
    }
    fun changes(before:List<PeerEvent>,beforeViews:List<IncidentView>,after:List<PeerEvent>,afterViews:List<IncidentView>):List<StageAlert> {
        val known=eligible(before,beforeViews).map{it.id}.toSet()
        return eligible(after,afterViews).filter{it.id !in known}
    }
    fun title(kind:String,hi:Boolean=false):String {
        val pair=when(kind) {
            "CONFLICT" -> "Conflicting assignments — coordinate before moving" to "नियुक्ति में टकराव — चलने से पहले बात करें"
            "CASUALTY_TRIAGE" -> "New casualty observation received" to "घायल का नया अवलोकन मिला"
            "TRIAGE_UPDATE" -> "Casualty reassessment received" to "घायल की पुनः जाँच मिली"
            "REPORT" -> "New help request" to "मदद की नई रिपोर्ट"
            "VOLUNTEER" -> "Someone volunteered" to "स्वयंसेवा का प्रस्ताव मिला"
            "ASSIGN" -> "A helper was selected" to "सहायक का चयन हुआ"
            "ARRIVAL" -> "Helper reports arrival" to "सहायक ने पहुँचने का दावा किया"
            "CONFIRM" -> "Reporter confirmed arrival" to "रिपोर्टर ने आगमन की पुष्टि की"
            "CARE" -> "Helper reports assistance started" to "सहायक ने मदद शुरू बताई"
            "WITHDRAW" -> "Helper withdrew — assistance needed again" to "सहायक हटे — फिर मदद की ज़रूरत"
            "OFFICIAL_DISPATCH" -> "Authority response claim received" to "अधिकारी की सहायता का दावा मिला"
            "OFFICIAL_ADVISORY" -> "Public advisory received" to "सार्वजनिक सलाह मिली"
            "OUTCOME" -> "Reporter recorded an outcome" to "रिपोर्टर ने परिणाम दर्ज किया"
            "WITNESS" -> "New firsthand statement" to "नया प्रत्यक्ष अवलोकन"
            "RECEIPT" -> "A peer stored the report" to "दूसरे फ़ोन ने रिपोर्ट सहेजी"
            "UNSAFE" -> "A safety concern was raised" to "सुरक्षा की चिंता दर्ज हुई"
            "HAZARD" -> "New hazard observation" to "खतरे का नया अवलोकन"
            "HAZARD_UPDATE" -> "Hazard observation updated" to "खतरे का अवलोकन बदला"
            "HAZARD_CLEAR" -> "Clearance claimed — zone remains active" to "खतरा हटने का दावा — क्षेत्र आकलन में रहेगा"
            "REVIEW" -> "New interaction review" to "सहयोग की नई समीक्षा"
            else -> "Network update" to "नेटवर्क अपडेट"
        }
        return if(hi)pair.second else pair.first
    }
}
