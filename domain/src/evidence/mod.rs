//! Phase 9: Evidence & Trust Evaluation Module.

pub mod evaluator;
pub mod types;

pub use evaluator::{calculate_effective_witnesses, verify_credential_claim, MAX_WITNESSES_PER_RELAY_CLUSTER};
pub use types::*;
