//! Deterministic multilingual & code-mixed claim parser with negation awareness.

use crate::claims::types::*;

struct KeywordMapping {
    token: &'static str,
    tag: &'static str,
}

const KEYWORD_MAP: &[KeywordMapping] = &[
    KeywordMapping { token: "boat", tag: "BOAT_TRANSPORT" },
    KeywordMapping { token: "kashti", tag: "BOAT_TRANSPORT" },
    KeywordMapping { token: "nao", tag: "BOAT_TRANSPORT" },
    KeywordMapping { token: "flood", tag: "FLOOD_WATER" },
    KeywordMapping { token: "flooded", tag: "FLOOD_WATER" },
    KeywordMapping { token: "flooding", tag: "FLOOD_WATER" },
    KeywordMapping { token: "water", tag: "FLOOD_WATER" },
    KeywordMapping { token: "paani", tag: "FLOOD_WATER" },
    KeywordMapping { token: "insulin", tag: "MEDICATION" },
    KeywordMapping { token: "medicine", tag: "MEDICATION" },
    KeywordMapping { token: "dawaii", tag: "MEDICATION" },
    KeywordMapping { token: "dawa", tag: "MEDICATION" },
    KeywordMapping { token: "dialysis", tag: "DIALYSIS_PROCEDURE" },
    KeywordMapping { token: "oxygen", tag: "OXYGEN_SUPPLY" },
    KeywordMapping { token: "saans", tag: "OXYGEN_SUPPLY" },
    KeywordMapping { token: "doctor", tag: "MEDICAL_DOCTOR" },
    KeywordMapping { token: "fire", tag: "STRUCTURE_FIRE" },
    KeywordMapping { token: "aag", tag: "STRUCTURE_FIRE" },
];

const PRE_NEGATIONS: &[&str] = &["no", "not", "without", "bina", "lack", "neither"];
const POST_NEGATIONS: &[&str] = &["nahi", "nahin", "mat"];

/// Parses raw text deterministically, tracking negation, confidence, and provenance span.
pub fn interpret_claim_text(raw_text: &str) -> ClaimInterpretation {
    let lower_text = raw_text.to_lowercase();
    let words: Vec<&str> = lower_text.split_whitespace().collect();
    let mut extracted_claims = Vec::new();

    for (w_idx, word) in words.iter().enumerate() {
        // Strip punctuation
        let clean_word = word.trim_matches(|c: char| !c.is_alphanumeric());

        for km in KEYWORD_MAP {
            if clean_word == km.token {
                // Check for negation in surrounding context (2 words before, 2 words after)
                let mut is_negated = false;

                // Preceding negations
                if w_idx > 0 {
                    let prev_clean = words[w_idx - 1].trim_matches(|c: char| !c.is_alphanumeric());
                    if PRE_NEGATIONS.contains(&prev_clean) {
                        is_negated = true;
                    }
                }
                if w_idx > 1 && !is_negated {
                    let prev2_clean = words[w_idx - 2].trim_matches(|c: char| !c.is_alphanumeric());
                    if PRE_NEGATIONS.contains(&prev2_clean) {
                        is_negated = true;
                    }
                }

                // Following negations (e.g. "boat nahi hai")
                if w_idx + 1 < words.len() && !is_negated {
                    let next_clean = words[w_idx + 1].trim_matches(|c: char| !c.is_alphanumeric());
                    if POST_NEGATIONS.contains(&next_clean) {
                        is_negated = true;
                    }
                }
                if w_idx + 2 < words.len() && !is_negated {
                    let next2_clean = words[w_idx + 2].trim_matches(|c: char| !c.is_alphanumeric());
                    if POST_NEGATIONS.contains(&next2_clean) {
                        is_negated = true;
                    }
                }

                // Calculate approximate character span in raw_text
                let start_idx = raw_text.to_lowercase().find(clean_word).unwrap_or(0);
                let end_idx = start_idx + clean_word.len();

                let status = if is_negated {
                    NegationStatus::Negated
                } else {
                    NegationStatus::Affirmed
                };

                let confidence = if is_negated { 0.95 } else { 0.90 };

                extracted_claims.push(ParsedClaim {
                    tag: km.tag.into(),
                    negation_status: status,
                    confidence,
                    matched_fragment: clean_word.into(),
                    char_span: [start_idx, end_idx],
                });
            }
        }
    }

    // Determine if human confirmation is required:
    // Required if no claims were found, or claims include specialized procedures like dialysis, or raw text is short/ambiguous
    let requires_human_confirmation = extracted_claims.is_empty()
        || extracted_claims.iter().any(|c| c.tag == "DIALYSIS_PROCEDURE")
        || raw_text.contains("something")
        || raw_text.contains("leak");

    ClaimInterpretation {
        raw_text: raw_text.into(),
        extracted_claims,
        requires_human_confirmation,
    }
}
