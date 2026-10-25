//! Factual grounded explanation data types.

extern crate alloc;
use alloc::string::String;
use alloc::vec::Vec;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct GroundedExplanation {
    pub one_line_summary: String,
    pub facts_cited: Vec<String>,
    pub known_limitations: Vec<String>,
    pub decline_option_explicit: bool,
}
