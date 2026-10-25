//! Core protocol domain types and payload definitions.

extern crate alloc;
use alloc::string::String;
use alloc::vec::Vec;
use serde::{Deserialize, Serialize};

/// Privacy and mesh dissemination scope.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum DisclosureClass {
    Public,
    Community,
    Restricted,
}

/// Timestamp category distinguishing monotonic boot time from uncertain wall-clock time.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum TimestampType {
    ApproxWallClock,
    LocalMonotonicOnly,
    RebootUncertain,
}

/// Hybrid monotonic and bounded uncertainty time record.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct TimeRecord {
    pub timestamp_type: TimestampType,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub approx_epoch_ms: Option<i64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub uncertainty_ms: Option<u64>,
    pub monotonic_ms: u64,
    pub session_id: String,
}

/// Sensor or estimate location record.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct LocationEstimate {
    pub latitude: f64,
    pub longitude: f64,
    pub uncertainty_radius_m: f64,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub elevation_m: Option<f64>,
    pub source: LocationSource,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum LocationSource {
    GpsRaw,
    UserManual,
    CellApprox,
    Estimated,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ExtractedClaim {
    pub tag: String,
    pub confidence: f64,
    pub evidence_provenance: String,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum UrgencyClaim {
    Low,
    Medium,
    High,
    Critical,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum ReporterRole {
    VictimSelf,
    Witness,
    RelaySubmitted,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct IncidentReportPayload {
    pub raw_text: String,
    pub extracted_claims: Vec<ExtractedClaim>,
    pub urgency_claim: UrgencyClaim,
    pub location: LocationEstimate,
    pub reporter_role: ReporterRole,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum CapabilityEvidence {
    SelfClaimed,
    PeerWitnessed,
    CredentialPresented,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct OfferPayload {
    pub capabilities: Vec<String>,
    pub capability_evidence: CapabilityEvidence,
    pub eta_range_seconds: [u64; 2],
    pub offer_expires_ms: u64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct AcceptPayload {
    pub offer_event_id: String,
    pub human_confirmation_flag: bool,
    pub acknowledged_risks: Vec<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub estimated_departure_monotonic_ms: Option<u64>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ConfirmPayload {
    pub responder_pubkey: String,
    pub accept_event_id: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub instructions: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct EnRoutePayload {
    pub estimated_arrival_ms: u64,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub last_known_location: Option<LocationEstimate>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum ArrivalVerificationLevel {
    SelfReported,
    WitnessCorroborated,
    DirectBeaconEncounter,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ArrivedPayload {
    pub verification_level: ArrivalVerificationLevel,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub witness_pubkeys: Vec<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub notes: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum OnSceneSeverity {
    Stable,
    Moderate,
    Critical,
    ResolvedOnScene,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct EngagedPayload {
    pub resources_deployed: Vec<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub on_scene_severity: Option<OnSceneSeverity>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum ResolutionType {
    AssistanceCompleted,
    PatientTransferred,
    SelfResolved,
    FalseAlarm,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ResolvedPayload {
    pub resolution_type: ResolutionType,
    pub summary: String,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum DeclineReason {
    CapabilityMismatch,
    HazardBlocked,
    Exhaustion,
    Reassigned,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct DeclinedPayload {
    pub decline_reason: DeclineReason,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum ExpirationReason {
    OfferTimedOut,
    ConfirmationTimedOut,
    IncidentTtlReached,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ExpiredPayload {
    pub expired_event_id: String,
    pub reason: ExpirationReason,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct UnreachablePayload {
    pub target_pubkey: String,
    pub observation_window_ms: u64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct CanceledPayload {
    pub cancellation_reason: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct StandDownReqPayload {
    pub incident_id: String,
    pub responder_pubkey: String,
    pub stand_down_reason: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct StandDownAckPayload {
    pub incident_id: String,
    pub acknowledged: bool,
    pub responder_safe: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct HandoverPayload {
    pub previous_responder_pubkey: String,
    pub new_responder_pubkey: String,
    pub new_responder_accept_event_id: String,
    pub handover_reason: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub patient_status_summary: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum DisputeType {
    ConcurrentConfirmation,
    ConcurrentCancellationArrival,
    ConflictingHazard,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct DisputedPayload {
    pub competing_event_ids: Vec<String>,
    pub dispute_type: DisputeType,
}

/// Enumeration of all event types.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum EventType {
    IncidentReport,
    Offer,
    Accept,
    Confirm,
    EnRoute,
    Arrived,
    Engaged,
    Resolved,
    Declined,
    Expired,
    Unreachable,
    Canceled,
    StandDownReq,
    StandDownAck,
    Handover,
    Disputed,
}

/// Canonical Event Envelope encapsulating all protocol messages.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct EventEnvelope {
    pub protocol_version: String,
    pub event_id: String,
    pub incident_id: String,
    pub event_type: EventType,
    pub sender_pubkey: String,
    pub session_id: String,
    pub sequence_num: u64,
    pub time_record: TimeRecord,
    pub causal_parents: Vec<String>,
    pub ttl_hops: u8,
    pub disclosure_class: DisclosureClass,
    pub payload: serde_json::Value,
    pub signature: String,
}
