package org.emergencynetwork.app

import org.emergencynetwork.app.data.IncidentPersistence
import org.emergencynetwork.app.data.IncidentRepository
import org.emergencynetwork.app.model.Incident
import org.emergencynetwork.app.model.IncidentStatus
import org.emergencynetwork.app.model.UrgencyLevel
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class IncidentRepositoryTest {
    private fun sample(text: String = "Need assistance") = Incident(rawText = text,
        locationDescription = "Unknown", urgency = UrgencyLevel.HIGH)
    @Before fun setup() = IncidentRepository.resetForTesting()

    @Test fun startsEmptyWithoutInventedEmergencies() { assertTrue(IncidentRepository.getAllIncidents().isEmpty()) }
    @Test fun localReportHasNoInventedRadioReceipt() {
        val item = sample(); IncidentRepository.addIncident(item)
        assertFalse(IncidentRepository.getAllIncidents().single().deliveryAckReceived)
        assertFalse(IncidentRepository.getAllIncidents().single().humanConfirmedConsent)
    }
    @Test fun explicitAcceptanceRecordsLocalResponder() {
        val item = sample(); IncidentRepository.addIncident(item); IncidentRepository.acceptIncident(item.id)
        val changed = IncidentRepository.getAllIncidents().single()
        assertTrue(changed.humanConfirmedConsent); assertEquals(IncidentStatus.ACCEPTED, changed.status)
        assertFalse(changed.deliveryAckReceived)
    }
    @Test fun declineDoesNotCloseIncident() {
        val item = sample(); IncidentRepository.addIncident(item); IncidentRepository.declineIncident(item.id)
        val changed = IncidentRepository.getAllIncidents().single()
        assertEquals(IncidentStatus.REPORTED, changed.status); assertTrue(changed.declinedLocally)
        assertFalse(changed.humanConfirmedConsent)
    }
    @Test fun declinedIncidentCanBeExplicitlyAcceptedLater() {
        val item = sample(); IncidentRepository.addIncident(item); IncidentRepository.declineIncident(item.id)
        IncidentRepository.acceptIncident(item.id)
        assertFalse(IncidentRepository.getAllIncidents().single().declinedLocally)
    }
    @Test(expected = IllegalArgumentException::class) fun arrivalBeforeAcceptanceFails() {
        val item = sample(); IncidentRepository.addIncident(item); IncidentRepository.reportArrived(item.id)
    }
    @Test fun arrivalAfterAcceptanceIsProtected() {
        val item = sample(); IncidentRepository.addIncident(item); IncidentRepository.acceptIncident(item.id)
        IncidentRepository.reportArrived(item.id)
        assertTrue(IncidentRepository.getAllIncidents().single().arrivalProtected)
    }
    @Test(expected = IllegalArgumentException::class) fun declineCannotEraseAnArrival() {
        val item = sample(); IncidentRepository.addIncident(item); IncidentRepository.acceptIncident(item.id)
        IncidentRepository.reportArrived(item.id); IncidentRepository.declineIncident(item.id)
    }
    @Test(expected = IllegalArgumentException::class) fun acceptanceCannotDowngradeAnArrival() {
        val item = sample(); IncidentRepository.addIncident(item); IncidentRepository.acceptIncident(item.id)
        IncidentRepository.reportArrived(item.id); IncidentRepository.acceptIncident(item.id)
    }
    @Test fun rawUnicodeAndWhitespaceArePreserved() {
        val text = "  मदद चाहिए, boat nahi hai।  "
        IncidentRepository.addIncident(sample(text))
        assertEquals(text, IncidentRepository.getAllIncidents().single().rawText)
    }
    @Test(expected = IllegalArgumentException::class) fun oversizedInputFails() { IncidentRepository.addIncident(sample("x".repeat(501))) }
    @Test(expected = IllegalArgumentException::class) fun duplicateIdFails() {
        val item = sample(); IncidentRepository.addIncident(item); IncidentRepository.addIncident(item)
    }
    @Test fun persistenceFailureDoesNotChangeVisibleState() {
        IncidentRepository.initialize(object : IncidentPersistence {
            override fun load() = emptyList<Incident>()
            override fun save(incidents: List<Incident>) { error("simulated disk failure") }
        }, "test-local-responder")
        try { IncidentRepository.addIncident(sample()); fail("expected storage error") } catch (_: IllegalStateException) { }
        assertTrue(IncidentRepository.getAllIncidents().isEmpty())
    }
    @Test fun reopeningRestoresAcceptedState() {
        var disk = emptyList<Incident>()
        val storage = object : IncidentPersistence {
            override fun load() = disk
            override fun save(incidents: List<Incident>) { disk = incidents.toList() }
        }
        IncidentRepository.initialize(storage, "persistent-local-id")
        val item = sample(); IncidentRepository.addIncident(item); IncidentRepository.acceptIncident(item.id)
        IncidentRepository.resetForTesting(); IncidentRepository.initialize(storage, "persistent-local-id")
        IncidentRepository.reportArrived(item.id)
        assertEquals(IncidentStatus.ARRIVED, IncidentRepository.getAllIncidents().single().status)
    }
    @Test(expected = IllegalArgumentException::class) fun capacityIsBounded() {
        repeat(IncidentRepository.MAX_INCIDENTS + 1) { IncidentRepository.addIncident(sample()) }
    }
}
