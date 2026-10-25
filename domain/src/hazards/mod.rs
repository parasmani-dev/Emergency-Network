//! Phase 7: Uncertain Location, Hazards, and Routing Policy Module.

pub mod evaluator;
pub mod types;

pub use evaluator::{evaluate_edge_safety, evaluate_route, is_all_clear_corroborated, SAFETY_DISCLAIMER};
pub use types::*;
