package org.emergencynetwork.app.model

import java.util.UUID

enum class UrgencyLevel {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL
}

enum class IncidentStatus {
    REPORTED,
    OFFERED,
    ACCEPTED,
    DECLINED,
    EN_ROUTE,
    ARRIVED,
    RESOLVED
}

/**
 * Local Incident data model.
 *
 * Distinguishes radio transport packet reception (deliveryAckReceived)
 * from explicit local human acceptance (humanConfirmedConsent). Neither is a verified remote dispatch.
 */
data class Incident(
    val id: String = UUID.randomUUID().toString(),
    val rawText: String,
    val locationDescription: String,
    val urgency: UrgencyLevel,
    val status: IncidentStatus = IncidentStatus.REPORTED,
    val deliveryAckReceived: Boolean = false,
    val humanConfirmedConsent: Boolean = false,
    val arrivalProtected: Boolean = false,
    val assignedResponderKey: String? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val declinedLocally: Boolean = false
)
