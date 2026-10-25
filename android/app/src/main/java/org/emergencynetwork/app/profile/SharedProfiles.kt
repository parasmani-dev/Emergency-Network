package org.emergencynetwork.app.profile

import org.emergencynetwork.app.peer.*

/** Names and feedback are signed claims by device keys, not verified human identities. */
object SharedProfiles {
    val roles=setOf("HELPER","REQUESTER","BOTH")
    private fun unsafe(c:Char)=Character.isISOControl(c) || Character.getType(c)==Character.FORMAT.toInt()
    fun validName(name:String):Boolean = name==name.trim() && name.codePointCount(0,name.length) in 2..40 &&
        name.none(::unsafe) && name.any{it.isLetterOrDigit()} && name.all{it.isLetterOrDigit() || Character.getType(it) in setOf(Character.NON_SPACING_MARK.toInt(),Character.COMBINING_SPACING_MARK.toInt()) || it in " .'-"}
    fun validReview(note:String)=note.isNotBlank() && note.codePointCount(0,note.length)<=240 && note.none(::unsafe)
    fun validate(e:PeerEvent) {
        require(e.level.isEmpty() || e.kind=="REVIEW")
        if(e.kind=="PROFILE") {
            require(validName(e.text) && e.detail in roles && e.level.isEmpty())
            require(if(e.ref.isEmpty())e.id==e.incident else e.ref==java.util.UUID.fromString(e.ref).toString() && e.id!=e.incident)
        } else {
            require(e.kind=="REVIEW" && e.ref==java.util.UUID.fromString(e.ref).toString())
            require(e.detail.matches(Regex("[0-9a-f]{64}")) && e.detail!=e.actor && e.level in setOf("1","2","3","4","5") && validReview(e.text))
        }
    }
    data class Profile(val actor:String,val name:String,val role:String,val root:String,val head:String)
    fun profile(events:List<PeerEvent>,actor:String):Profile? {
        val own=events.filter{it.kind=="PROFILE" && it.actor==actor}
        val roots=own.filter{it.ref.isEmpty() && it.incident==it.id}
        if(roots.size!=1)return null
        val root=roots.single();var head=root;val visited=mutableSetOf(head.id)
        while(true) {
            val children=own.filter{it.incident==root.id && it.ref==head.id}
            if(children.isEmpty())break
            // Conflicting signed renames remain ambiguous; arrival order never picks a name.
            if(children.size!=1)return null
            head=children.single();if(!visited.add(head.id))return null
        }
        return Profile(actor,head.text,head.detail,root.id,head.id)
    }
    fun label(events:List<PeerEvent>,actor:String):String = (profile(events,actor)?.name ?: "Unknown profile")+" · "+actor.take(6)
    fun reviews(events:List<PeerEvent>,views:List<IncidentView>,target:String):List<PeerEvent> = events.filter { e ->
        if(e.kind!="REVIEW" || e.detail!=target)return@filter false
        val view=views.firstOrNull{it.report.id==e.incident}?:return@filter false
        val helper=view.chosen?.actor?:return@filter false
        val participants=setOf(view.report.actor,helper)
        view.assignments.size==1 && !view.capacityConflict && e.actor in participants && target in participants && e.actor!=target &&
            view.outcomes.any{it.id==e.ref} && events.count{it.kind=="REVIEW" && it.actor==e.actor && it.incident==e.incident && it.detail==target}==1
    }
    // One contribution per reviewing device across all encounters: repeat interactions do not inflate counts.
    fun countedReviews(events:List<PeerEvent>,views:List<IncidentView>,target:String):List<PeerEvent> = reviews(events,views,target)
        .groupBy{it.actor}.values.map{it.minBy{e->e.id}}
    fun mayReview(events:List<PeerEvent>,view:IncidentView,actor:String,target:String):Boolean =
        view.assignments.size==1 && !view.capacityConflict && view.outcomes.isNotEmpty() && actor!=target &&
        setOf(view.report.actor,view.chosen?.actor).containsAll(listOf(actor,target)) &&
        events.none{it.kind=="REVIEW" && it.actor==actor && it.detail==target && it.incident==view.report.id}
}
