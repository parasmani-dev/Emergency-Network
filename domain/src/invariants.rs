//! Formal implementation of protocol invariant enforcement helpers.

use crate::types::*;

/// Result of evaluating a cancellation request against an incident's current state.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum CancellationDecision {
    /// Cancellation is permitted directly because no responder has arrived on-site.
    PermittedDirectly,
    /// Direct cancellation is rejected because a responder has reported ARRIVED or ENGAGED.
    /// Invariant INV-03 requires explicit stand-down negotiation.
    RejectedArrivalProtected,
}

/// Evaluation of radio silence from a peer node.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum SilenceInterpretation {
    /// Silence strictly means unknown. The protocol must never infer safety, rescue, or death.
    StatusUnknown,
}

/// Recommendation when two incidents are spatially or textually similar.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum DuplicateResolution {
    /// Incidents must remain distinct; they may only be linked non-destructively for review.
    LinkAsSuspectedDuplicate,
}

/// Evaluates whether an incoming remote cancellation can abort active response.
/// Enforces INV-03: Arrival Protects Against Silent Remote Cancellation.
pub fn evaluate_cancellation_permission(current_event_type: EventType) -> CancellationDecision {
    match current_event_type {
        EventType::Arrived | EventType::Engaged => CancellationDecision::RejectedArrivalProtected,
        _ => CancellationDecision::PermittedDirectly,
    }
}

/// Enforces INV-04: Silence Means UNKNOWN.
/// Never returns `Resolved`, `Safe`, or `Deceased`.
pub fn interpret_peer_silence(_unresponsive_ms: u64) -> SilenceInterpretation {
    SilenceInterpretation::StatusUnknown
}

/// Enforces INV-06: No Automatic Merging of Similar Incidents.
/// Always recommends distinct tracking with advisory linking.
pub fn evaluate_duplicate_handling(
    _loc_a: &LocationEstimate,
    _loc_b: &LocationEstimate,
    _text_similarity_score: f64,
) -> DuplicateResolution {
    DuplicateResolution::LinkAsSuspectedDuplicate
}

/// Enforces INV-01: Explicit Human Acceptance Required.
pub fn verify_human_consent(accept_payload: &AcceptPayload) -> bool {
    accept_payload.human_confirmation_flag
}
