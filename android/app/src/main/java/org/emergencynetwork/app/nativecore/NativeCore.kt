package org.emergencynetwork.app.nativecore

import org.json.JSONArray
import org.json.JSONObject
import org.emergencynetwork.app.data.IncidentPersistence
import org.emergencynetwork.app.model.Incident
import org.emergencynetwork.app.model.IncidentStatus
import org.emergencynetwork.app.model.UrgencyLevel
import java.io.File

/** Real JNI integration. No mock fallback when the native library fails. */
object NativeCore {
    init { System.loadLibrary("emergency_native") }
    @JvmStatic private external fun invoke(request: String, directory: String): String

    @Synchronized fun call(request: JSONObject, directory: File): JSONObject {
        val raw = request.toString()
        require(raw.toByteArray(Charsets.UTF_8).size <= 131072)
        val response = JSONObject(invoke(raw, directory.absolutePath))
        check(response.getBoolean("ok")) { response.optString("error", "Native operation failed") }
        return response.getJSONObject("data")
    }

    fun analyze(text: String, directory: File): JSONObject =
        call(JSONObject().put("op", "analyze").put("text", text), directory).getJSONObject("analysis")

    fun selfTest(directory: File) = call(JSONObject().put("op", "self_test"), directory)
}

class NativeIncidentPersistence(private val directory: File) : IncidentPersistence {
    override fun load(): List<Incident> {
        val values = NativeCore.call(JSONObject().put("op", "load"), directory).getJSONArray("incidents")
        return (0 until values.length()).map { index ->
            val item = values.getJSONObject(index)
            Incident(id = item.getString("id"), rawText = item.getString("rawText"),
                locationDescription = item.getString("locationDescription"),
                urgency = UrgencyLevel.valueOf(item.getString("urgency")),
                status = IncidentStatus.valueOf(item.getString("status")),
                deliveryAckReceived = item.getBoolean("deliveryAckReceived"),
                humanConfirmedConsent = item.getBoolean("humanConfirmedConsent"),
                arrivalProtected = item.getBoolean("arrivalProtected"),
                assignedResponderKey = if (item.isNull("assignedResponderKey")) null else item.getString("assignedResponderKey"),
                createdAtEpochMs = item.getLong("createdAtEpochMs"),
                declinedLocally = item.optBoolean("declinedLocally", false))
        }
    }

    override fun save(incidents: List<Incident>) {
        val values = JSONArray()
        incidents.forEach { item ->
            values.put(JSONObject().put("id", item.id).put("rawText", item.rawText)
                .put("locationDescription", item.locationDescription).put("urgency", item.urgency.name)
                .put("status", item.status.name).put("deliveryAckReceived", item.deliveryAckReceived)
                .put("humanConfirmedConsent", item.humanConfirmedConsent).put("arrivalProtected", item.arrivalProtected)
                .put("assignedResponderKey", item.assignedResponderKey ?: JSONObject.NULL)
                .put("createdAtEpochMs", item.createdAtEpochMs).put("declinedLocally", item.declinedLocally))
        }
        NativeCore.call(JSONObject().put("op", "save").put("incidents", values), directory)
    }
}
