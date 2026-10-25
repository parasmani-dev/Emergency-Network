//! Phase 5: Availability, Triage, and Scarcity-Aware Matching Module.

pub mod engine;
pub mod scarcity;
pub mod types;

pub use engine::rank_candidates;
pub use scarcity::{capability_scarcity, compute_capability_counts, urgency_numeric_weight};
pub use types::*;
