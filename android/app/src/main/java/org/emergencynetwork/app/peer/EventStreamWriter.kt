package org.emergencynetwork.app.peer

import java.io.DataOutputStream

/** One instance per physical socket. Failed writes never consume retry eligibility. */
class EventStreamWriter(private val output: DataOutputStream, private val written: () -> Unit = {}) {
    private val sent = HashSet<String>()
    fun send(event: PeerEvent?) {
        if (event != null && event.id in sent) return
        if (event != null) check(sent.size < 512) { "Per-link event budget exceeded" }
        val bytes = event?.encode() ?: byteArrayOf()
        output.writeInt(bytes.size); output.write(bytes); output.flush()
        if (event != null) {
            sent.add(event.id)
            written()
        }
    }
}
