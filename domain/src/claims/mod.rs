//! Phase 8: Claim Interpretation and Provenance Module.

pub mod parser;
pub mod types;

pub use parser::interpret_claim_text;
pub use types::*;
