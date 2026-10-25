//! Emergency Network Domain Crate
//!
//! Pure domain logic, event types, structural validation, protocol invariants,
//! scarcity-aware matching, hazard-aware routing, claim parsing, grounded explanations,
//! trust evaluation, and abuse prevention policies for off-grid peer-to-peer emergency coordination.

pub mod abuse;
pub mod claims;
pub mod constants;
pub mod evidence;
pub mod explanations;
pub mod hazards;
pub mod invariants;
pub mod matching;
pub mod types;
pub mod validation;

pub use abuse::{evaluate_ingress, DropReason, IngressBudgetTracker, IngressDecision, PacketMetadata, TokenBucket};
pub use claims::{interpret_claim_text, ClaimInterpretation, ClaimRole, NegationStatus, ParsedClaim};
pub use constants::*;
pub use evidence::{calculate_effective_witnesses, verify_credential_claim, TrustDimensions, WitnessObservation, MAX_WITNESSES_PER_RELAY_CLUSTER};
pub use explanations::{generate_grounded_explanation, GroundedExplanation};
pub use hazards::{evaluate_edge_safety, evaluate_route, is_all_clear_corroborated, GraphEdge, GraphNode, HazardObservation, HazardSeverity, HazardType, RouteDecision, RouteDecisionType, RouteEvaluationResult, SyntheticGraph, SAFETY_DISCLAIMER};
pub use invariants::*;
pub use matching::{capability_scarcity, compute_capability_counts, rank_candidates, urgency_numeric_weight, AvailabilityStatus, CandidateProposal, CapabilityEvidenceLevel, ExcludedCandidate, ExclusionReason, IncidentSnapshot, LocalContext, MatchingResult, ResponderCapability, ResponderSnapshot};
pub use types::*;
pub use validation::{validate_event_bytes, validate_event_shape, ValidationError};
