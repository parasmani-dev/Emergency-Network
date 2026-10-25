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

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum ClaimRole {
    RequestedHelp,
    OfferedCapability,
    Observation,
    Unknown,
}

fn default_role() -> ClaimRole {
    ClaimRole::RequestedHelp
}

fn default_confidence() -> f64 {
    0.85
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ParsedClaim {
    pub tag: String,
    pub negation_status: NegationStatus,
    #[serde(default = "default_confidence")]
    pub confidence: f64,
    pub matched_fragment: String,
    pub char_span: [usize; 2],
    #[serde(default = "default_role")]
    pub role: ClaimRole,
    #[serde(default)]
    pub is_uncertain: bool,
    #[serde(default)]
    pub rule_path: String,
    #[serde(default)]
    pub explanation: String,
}

fn default_language() -> String {
    "unknown".into()
}

fn default_intent() -> String {
    "UNKNOWN".into()
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct InterpretedClause {
    pub text: String,
    pub char_span: [usize; 2],
    pub claims: Vec<ParsedClaim>,
    pub needs_clarification: bool,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ClaimInterpretation {
    pub raw_text: String,
    #[serde(default)]
    pub clauses: Vec<InterpretedClause>,
    pub extracted_claims: Vec<ParsedClaim>,
    pub requires_human_confirmation: bool,
    #[serde(default = "default_language")]
    pub language: String,
    #[serde(default = "default_intent")]
    pub detected_intent: String,
}
