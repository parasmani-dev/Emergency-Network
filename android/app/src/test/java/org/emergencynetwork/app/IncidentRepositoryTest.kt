package org.emergencynetwork.app

import org.emergencynetwork.app.data.IncidentRepository
import org.emergencynetwork.app.model.Incident
import org.emergencynetwork.app.model.IncidentStatus
import org.emergencynetwork.app.model.UrgencyLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class IncidentRepositoryTest {

    @Before
    fun setUp() {
        IncidentRepository.resetForTesting()
    }

    @Test
    fun testInitialSeedIncidentsLoaded() {
        val incidents = IncidentRepository.getAllIncidents()
        assertTrue("Seed incidents should not be empty", incidents.isNotEmpty())
        
        val first = incidents.first()
        assertTrue("Initial radio delivery should be simulated received", first.deliveryAckReceived)
        assertFalse("Initial human volunteer consent must be false before conscious accept (INV-01)", first.humanConfirmedConsent)
    }

    @Test
    fun testExplicitHumanAcceptanceInvariant_INV01() {
        val testIncident = Incident(
            rawText = "Elderly person needs oxygen",
            locationDescription = "Sector 4",
            urgency = UrgencyLevel.HIGH,
            status = IncidentStatus.OFFERED,
            deliveryAckReceived = true,
            humanConfirmedConsent = false
        )
        IncidentRepository.addIncident(testIncident)

        // Human volunteer explicitly taps accept
        IncidentRepository.acceptIncident(testIncident.id, "volunteer_key_test_123")

        val updated = IncidentRepository.getAllIncidents().first { it.id == testIncident.id }
        assertEquals(IncidentStatus.ACCEPTED, updated.status)
        assertTrue("Human consent must be true after conscious acceptance", updated.humanConfirmedConsent)
        assertEquals("volunteer_key_test_123", updated.assignedResponderKey)
    }

    @Test
    fun testDeclineLeavesIncidentOpen() {
        val testIncident = Incident(
            rawText = "Need rescue boat",
            locationDescription = "Riverbank",
            urgency = UrgencyLevel.CRITICAL,
            status = IncidentStatus.OFFERED,
            deliveryAckReceived = true,
            humanConfirmedConsent = false
        )
        IncidentRepository.addIncident(testIncident)

        IncidentRepository.declineIncident(testIncident.id)

        val updated = IncidentRepository.getAllIncidents().first { it.id == testIncident.id }
        assertEquals(IncidentStatus.DECLINED, updated.status)
        assertFalse("Declined incident must not have active human consent", updated.humanConfirmedConsent)
        assertEquals(null, updated.assignedResponderKey)
    }

    @Test
    fun testProtectedArrivalInvariant_INV03() {
        val testIncident = Incident(
            rawText = "Fire reported in kitchen",
            locationDescription = "Block C",
            urgency = UrgencyLevel.HIGH,
            status = IncidentStatus.ACCEPTED,
            deliveryAckReceived = true,
            humanConfirmedConsent = true
        )
        IncidentRepository.addIncident(testIncident)

        // Responder physically arrives on-site
        IncidentRepository.reportArrived(testIncident.id)

        val updated = IncidentRepository.getAllIncidents().first { it.id == testIncident.id }
        assertEquals(IncidentStatus.ARRIVED, updated.status)
        assertTrue("Arrival protection (INV-03) must be active once arrived on-site", updated.arrivalProtected)
    }

    @Test
    fun testMultilingualMessagePreservation() {
        val hindiMsg = "मदद चाहिए, बाढ़ का पानी घर में आ गया है और नाव नहीं है।"
        val hinglishMsg = "Dad diabetic hai, paani bohot hai par boat nahi hai."

        val incidentHindi = Incident(
            rawText = hindiMsg,
            locationDescription = "वार्ड ५",
            urgency = UrgencyLevel.HIGH
        )
        val incidentHinglish = Incident(
            rawText = hinglishMsg,
            locationDescription = "Near metro pillar 42",
            urgency = UrgencyLevel.HIGH
        )

        IncidentRepository.addIncident(incidentHindi)
        IncidentRepository.addIncident(incidentHinglish)

        val foundHindi = IncidentRepository.getAllIncidents().first { it.id == incidentHindi.id }
        val foundHinglish = IncidentRepository.getAllIncidents().first { it.id == incidentHinglish.id }

        assertEquals(hindiMsg, foundHindi.rawText)
        assertEquals(hinglishMsg, foundHinglish.rawText)
    }
}
