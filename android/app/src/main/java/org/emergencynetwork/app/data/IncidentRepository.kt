package org.emergencynetwork.app.data

import org.emergencynetwork.app.model.Incident
import org.emergencynetwork.app.model.IncidentStatus
import org.emergencynetwork.app.model.UrgencyLevel
import java.util.Collections

object IncidentRepository {

    private val incidents = Collections.synchronizedList(mutableListOf<Incident>())

    init {
        resetForTesting()
    }

    fun resetForTesting() {
        incidents.clear()
        incidents.add(
            Incident(
                rawText = "Water rising, dad needs insulin urgently. Ground floor flooded.",
                locationDescription = "Flat 204, Block B, Riverside Apts (~150m)",
                urgency = UrgencyLevel.HIGH,
                status = IncidentStatus.REPORTED,
                deliveryAckReceived = true,
                humanConfirmedConsent = false
            )
        )
        incidents.add(
            Incident(
                rawText = "बाढ़ का पानी घर में आ गया है, छत पर ३ लोग फंसे हैं, नाव चाहिए।",
                locationDescription = "मकान नं. १२, नया टोला (~400m)",
                urgency = UrgencyLevel.CRITICAL,
                status = IncidentStatus.OFFERED,
                deliveryAckReceived = true,
                humanConfirmedConsent = false
            )
        )
        incidents.add(
            Incident(
                rawText = "Elderly uncle fainting, dehydration hai, first aid kit needed.",
                locationDescription = "Community Center Hall (~250m)",
                urgency = UrgencyLevel.MEDIUM,
                status = IncidentStatus.REPORTED,
                deliveryAckReceived = true,
                humanConfirmedConsent = false
            )
        )
    }

    fun getAllIncidents(): List<Incident> {
        return incidents.toList()
    }

    fun addIncident(incident: Incident) {
        incidents.add(0, incident)
    }

    fun acceptIncident(incidentId: String, responderKey: String = "local_volunteer_key_7f8b") {
        val index = incidents.indexOfFirst { it.id == incidentId }
        if (index != -1) {
            val current = incidents[index]
            // INV-01: Explicit human conscious acceptance flag set to true
            incidents[index] = current.copy(
                status = IncidentStatus.ACCEPTED,
                humanConfirmedConsent = true,
                assignedResponderKey = responderKey
            )
        }
    }

    fun declineIncident(incidentId: String) {
        val index = incidents.indexOfFirst { it.id == incidentId }
        if (index != -1) {
            val current = incidents[index]
            // Invariant: Decline leaves incident open for other responders in mesh
            incidents[index] = current.copy(
                status = IncidentStatus.DECLINED,
                humanConfirmedConsent = false,
                assignedResponderKey = null
            )
        }
    }

    fun reportArrived(incidentId: String) {
        val index = incidents.indexOfFirst { it.id == incidentId }
        if (index != -1) {
            val current = incidents[index]
            // INV-03: Protected arrival prevents silent remote cancellation
            incidents[index] = current.copy(
                status = IncidentStatus.ARRIVED,
                arrivalProtected = true
            )
        }
    }
}
