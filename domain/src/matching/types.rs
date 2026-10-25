//! Data structures for local matching, availability tracking, and triage.

extern crate alloc;
use alloc::string::String;
use alloc::vec::Vec;
use serde::{Deserialize, Serialize};

use crate::types::{LocationEstimate, UrgencyClaim};

/// Real-time operational availability status of a responder.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum AvailabilityStatus {
    Available,
    Busy,
    Resting,
    Unknown,
}

/// Evidentiary foundation for a claimed capability.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum CapabilityEvidenceLevel {
    SelfClaimed,
    PeerWitnessed,
    CryptographicCredential,
}

/// A specific capability claimed or verified for a responder.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ResponderCapability {
    pub tag: String,
    pub evidence_level: CapabilityEvidenceLevel,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub credential_issuer: Option<String>,
}

/// Point-in-time local snapshot of a responder node.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ResponderSnapshot {
    pub responder_pubkey: String,
    pub availability_status: AvailabilityStatus,
    pub last_heartbeat_monotonic_ms: u64,
    pub capabilities: Vec<ResponderCapability>,
    pub equipment: Vec<String>,
    pub location: LocationEstimate,
}

/// Point-in-time snapshot of an incident requiring dispatch.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct IncidentSnapshot {
    pub incident_id: String,
    pub raw_text: String,
    pub urgency_claim: UrgencyClaim,
    pub required_capabilities: Vec<String>,
    pub required_equipment: Vec<String>,
    pub location: LocationEstimate,
    pub reported_monotonic_ms: u64,
    #[serde(default)]
    pub previously_declined_responders: Vec<String>,
}

/// Local node context providing time, policy limits, and visible competing incidents.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct LocalContext {
    pub evaluation_monotonic_ms: u64,
    pub heartbeat_timeout_ms: u64,
    pub visible_competing_incidents: Vec<IncidentSnapshot>,
}

/// Reason why a responder was disqualified from an incident.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum ExclusionReason {
    StatusBusy,
    StatusResting,
    StatusUnknown,
    StaleAvailability,
    CapabilityMismatch,
    EquipmentMissing,
    ReservedForHigherUrgency,
    PreviouslyDeclined,
}

/// Record of an excluded candidate with explanatory detail.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct ExcludedCandidate {
    pub responder_pubkey: String,
    pub exclusion_reason: ExclusionReason,
    pub details: String,
}

/// A ranked candidate proposal generated for human review.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct CandidateProposal {
    pub responder_pubkey: String,
    pub rank: u32,
    pub suitability_score: f64,
    pub match_reasons: Vec<String>,
    pub evidence_level: CapabilityEvidenceLevel,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub opportunity_cost_notes: Option<String>,
    pub disclaimers: Vec<String>,
}

/// Pure functional output of the candidate ranking algorithm.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct MatchingResult {
    pub incident_id: String,
    pub ranked_candidates: Vec<CandidateProposal>,
    pub excluded_candidates: Vec<ExcludedCandidate>,
    pub local_knowledge_disclaimer: String,
}
