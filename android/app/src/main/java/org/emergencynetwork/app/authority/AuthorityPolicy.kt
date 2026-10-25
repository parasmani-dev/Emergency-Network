package org.emergencynetwork.app.authority

import org.emergencynetwork.app.peer.*

/** Authority is local explicit key approval, not self-declared role or government accreditation. */
object AuthorityPolicy {
    val categories=setOf("CAMP_LOCATION","EVACUATION_WARNING","SAFE_WATER")
    private val keyPattern=Regex("[0-9a-f]{64}")
    data class Stamp(val sequence:Long,val epochMs:Long,val urgency:String)
    fun stamp(level:String):Stamp {
        require(level.matches(Regex("A1\\|[1-9][0-9]{0,18}\\|[1-9][0-9]{0,18}\\|(LOW|MEDIUM|HIGH|CRITICAL)")))
        val p=level.split('|');require(p.size==4 && p[0]=="A1")
        val seq=p[1].toLongOrNull();val ms=p[2].toLongOrNull()
        require(seq!=null && seq>0 && ms!=null && ms in 1..253402300799999L && p[3] in setOf("LOW","MEDIUM","HIGH","CRITICAL"))
        return Stamp(seq,ms,p[3])
    }
    fun validate(e:PeerEvent) {
        require(e.text.isNotBlank() && e.text.codePointCount(0,e.text.length)<=500)
        require(e.text.none{it.isISOControl() && it!='\n'})
        stamp(e.level)
        when(e.kind) {
            "OFFICIAL_DISPATCH" -> require(e.incident==e.ref && e.id!=e.incident && e.detail.isNotBlank() && e.detail.length<=80 && e.detail.none{it.isISOControl()})
            "OFFICIAL_ADVISORY" -> require(e.id==e.incident && e.ref==e.id && e.detail in categories)
            else -> error("Not an authority event")
        }
    }
    fun validKey(actor:String)=keyPattern.matches(actor)
    fun verified(e:PeerEvent,events:List<PeerEvent>,trusted:Set<String>):Boolean {
        if(e.actor !in trusted || !e.verified())return false
        val stamp=runCatching{stamp(e.level)}.getOrNull()?:return false
        // Equivocating sequence numbers are quarantined; packet arrival order cannot choose a winner.
        return events.filter{it.kind in setOf("OFFICIAL_DISPATCH","OFFICIAL_ADVISORY") && it.actor==e.actor}
            .none{it.id!=e.id && runCatching{stamp(it.level).sequence==stamp.sequence}.getOrDefault(false)}
    }
    fun dispatches(view:IncidentView,events:List<PeerEvent>,trusted:Set<String>)=view.officialClaims.filter{verified(it,events,trusted)}
}
