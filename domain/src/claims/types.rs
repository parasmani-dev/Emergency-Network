//! Claim interpretation and extraction types.

extern crate alloc;
use alloc::string::String;
use alloc::vec::Vec;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum NegationStatus {
    Affirmed,
    Negated,
    Ambiguous,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ParsedClaim {
    pub tag: String,
    pub negation_status: NegationStatus,
    pub confidence: f64,
    pub matched_fragment: String,
    pub char_span: [usize; 2],
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ClaimInterpretation {
    pub raw_text: String,
    pub extracted_claims: Vec<ParsedClaim>,
    pub requires_human_confirmation: bool,
}
