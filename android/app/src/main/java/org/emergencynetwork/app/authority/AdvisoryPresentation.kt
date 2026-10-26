package org.emergencynetwork.app.authority
import org.emergencynetwork.app.peer.PeerEvent
object AdvisoryPresentation {
    fun category(value:String)=when(value){"CAMP_LOCATION"->"Relief camp / shelter";"EVACUATION_WARNING"->"Evacuation warning";"SAFE_WATER"->"Drinking-water advisory";else->"Public advisory"}
    fun delivery(event:PeerEvent,events:List<PeerEvent>,own:String):String {
        val count=receipts(event,events).size
        return if(event.actor!=own)"Received and saved on this phone · $count other device receipt(s) in shared history"
        else if(count==0)"Delivery not confirmed · waiting for another device to store this advisory"
        else "Stored by $count other device(s) · not confirmation that a camp is operating"
    }
    fun receipts(event:PeerEvent,events:List<PeerEvent>)=events.filter{it.kind=="RECEIPT" && it.incident==event.incident && it.ref==event.id && it.actor!=event.actor}.distinctBy{it.actor}
}
