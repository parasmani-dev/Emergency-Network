package org.emergencynetwork.app.triage

import org.emergencynetwork.app.peer.PeerEvent
import java.util.UUID
import java.util.Base64

/** Additive EN-PEER-1 payload. All original fields remain covered by the existing signature. */
object TriageWire {
    val kinds=setOf("CASUALTY_TRIAGE","TRIAGE_UPDATE")
    val levels=listOf("RED","YELLOW","GREEN","BLACK","UNASSESSED")
    val ages=listOf("ADULT","CHILD","INFANT","UNKNOWN")
    fun parts(wire:String):List<String> {
        val p=wire.split('|')
        require(p.size==12 && p[0]=="T1" && p[1] in ages)
        require((2..7).all{p[it] in setOf("U","Y","N")})
        require(p[8] in setOf("Y","N") && p[9] in setOf("Y","N") && p[10]=="1")
        val time=p[11].toLongOrNull();require(time!=null && time in 1..253402300799999L && time.toString()==p[11])
        return p
    }
    fun validate(e:PeerEvent) {
        require(e.kind in kinds && e.detail.isEmpty() && e.level in levels)
        parts(e.text)
        if(e.kind=="CASUALTY_TRIAGE")require(e.id==e.incident && e.ref.isEmpty())
        else require(e.id!=e.incident && e.ref==UUID.fromString(e.ref).toString() && e.ref!=e.id)
    }
    private const val PREFIX="EMERGENCY_NET:TRIAGE:v1:"
    fun qr(e:PeerEvent):String {validate(e);require(e.verified());return PREFIX+Base64.getEncoder().encodeToString(e.encode())}
    fun decodeQr(text:String):PeerEvent {
        require(text.length<=6000 && text.startsWith(PREFIX))
        return PeerEvent.decode(Base64.getDecoder().decode(text.removePrefix(PREFIX))).also{validate(it)}
    }
}
