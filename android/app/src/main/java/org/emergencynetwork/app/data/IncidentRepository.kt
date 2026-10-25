package org.emergencynetwork.app.data

import org.emergencynetwork.app.model.Incident
import org.emergencynetwork.app.model.IncidentStatus
import java.util.UUID

interface IncidentPersistence {
    fun load(): List<Incident>
    fun save(incidents: List<Incident>)
}

/** Local-only state. Mutations persist successfully before becoming visible. */
object IncidentRepository {
    private var incidents = emptyList<Incident>()
    private var persistence: IncidentPersistence? = null
    private var localResponderKey = UUID.randomUUID().toString()
    const val MAX_INCIDENTS = 50

    @Synchronized fun initialize(storage: IncidentPersistence, responderKey: String) {
        val loaded = storage.load()
        require(loaded.size <= MAX_INCIDENTS && loaded.map { it.id }.distinct().size == loaded.size)
        incidents = loaded
        persistence = storage
        localResponderKey = responderKey
    }

    @Synchronized fun resetForTesting() {
        incidents = emptyList()
        persistence = null
        localResponderKey = "test-local-responder"
    }

    @Synchronized fun getAllIncidents(): List<Incident> = incidents.toList()

    private fun commit(next: List<Incident>) {
        persistence?.save(next)
        incidents = next
    }

    @Synchronized fun addIncident(incident: Incident) {
        require(incidents.size < MAX_INCIDENTS) { "Local incident capacity reached" }
        require(incident.rawText.isNotBlank() && incident.rawText.codePointCount(0, incident.rawText.length) <= 500)
        require(incident.locationDescription.codePointCount(0, incident.locationDescription.length) <= 256)
        require(incidents.none { it.id == incident.id }) { "Duplicate incident ID" }
        require(incident.status == IncidentStatus.REPORTED && !incident.humanConfirmedConsent &&
            !incident.arrivalProtected && !incident.deliveryAckReceived && incident.assignedResponderKey == null)
        commit(listOf(incident) + incidents)
    }

    @Synchronized fun acceptIncident(incidentId: String, responderKey: String = localResponderKey) {
        val current = incidents.firstOrNull { it.id == incidentId } ?: error("Incident missing")
        require(current.status == IncidentStatus.REPORTED || current.status == IncidentStatus.OFFERED)
        require(responderKey.isNotBlank() && responderKey.length <= 128)
        commit(incidents.map { if (it.id == incidentId) it.copy(status = IncidentStatus.ACCEPTED,
            humanConfirmedConsent = true, assignedResponderKey = responderKey, declinedLocally = false) else it })
    }

    @Synchronized fun declineIncident(incidentId: String) {
        val current = incidents.firstOrNull { it.id == incidentId } ?: error("Incident missing")
        require(current.status == IncidentStatus.REPORTED || current.status == IncidentStatus.OFFERED)
        // This responder declined. The incident stays open; no remote assignment is canceled.
        commit(incidents.map { if (it.id == incidentId) it.copy(declinedLocally = true) else it })
    }

    @Synchronized fun reportArrived(incidentId: String) {
        val current = incidents.firstOrNull { it.id == incidentId } ?: error("Incident missing")
        require(current.status == IncidentStatus.ACCEPTED || current.status == IncidentStatus.EN_ROUTE)
        require(current.humanConfirmedConsent && current.assignedResponderKey == localResponderKey)
        commit(incidents.map { if (it.id == incidentId) it.copy(status = IncidentStatus.ARRIVED,
            arrivalProtected = true) else it })
    }
}
