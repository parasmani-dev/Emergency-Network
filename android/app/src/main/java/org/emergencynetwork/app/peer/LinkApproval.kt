package org.emergencynetwork.app.peer

import java.io.DataInputStream
import java.io.DataOutputStream

class SharingDeclined:Exception("Group sharing was declined. Ask the other phone to allow it, then tap Reconnect.")

/** Fresh per-socket consent barrier. No journal bytes are written until both peers are ready. */
object LinkApproval {
    fun exchange(input:DataInputStream,output:DataOutputStream,sessionId:String,allowed:Boolean) {
        require(sessionId.matches(Regex("[0-9a-f]{64}")))
        output.writeUTF("EN-READY-1");output.writeUTF(sessionId);output.writeBoolean(allowed);output.flush()
        if(!allowed)throw SharingDeclined()
        require(input.readUTF()=="EN-READY-1" && input.readUTF()==sessionId){"Connection readiness belongs to another session or app version"}
        if(!input.readBoolean())throw SharingDeclined()
    }
}
