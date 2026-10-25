package org.emergencynetwork.app.triage

import org.emergencynetwork.app.nativecore.NativeCore
import org.emergencynetwork.app.peer.PeerEvent
import org.json.*
import java.io.File

object TriageNative {
    fun evaluate(wire:String,dir:File):JSONObject {
        val p=TriageWire.parts(wire)
        val input=JSONObject().put("age_group",p[1]).put("trained_assessor",p[9]=="Y")
        listOf("can_walk","spontaneous_breathing","breathing_after_airway","respiratory_rate_over_30","radial_pulse_present","obeys_commands").forEachIndexed{i,k->input.put(k,when(p[i+2]){"Y"->true;"N"->false;else->JSONObject.NULL})}
        return NativeCore.call(JSONObject().put("op","triage_evaluate").put("assessment",input),dir).getJSONObject("assessment")
    }
    fun census(events:List<PeerEvent>,dir:File):JSONObject {
        val records=JSONArray()
        events.filter{it.kind in TriageWire.kinds}.forEach{e->
            records.put(JSONObject().put("id",e.id).put("casualty_id",e.incident).put("parent",e.ref).put("actor",e.actor).put("wire",e.text).put("level",e.level))
        }
        return NativeCore.call(JSONObject().put("op","triage_census").put("records",records),dir).getJSONObject("census")
    }
}
