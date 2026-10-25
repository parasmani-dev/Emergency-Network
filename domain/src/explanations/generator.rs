//! Deterministic template-based factual explanation generator.

extern crate alloc;
use alloc::format;
use alloc::string::String;
use alloc::vec::Vec;

use crate::explanations::types::*;
use crate::hazards::types::RouteDecision;
use crate::matching::types::{CandidateProposal, CapabilityEvidenceLevel, IncidentSnapshot};

/// Generates an honest, grounded one-line explanation drawn exclusively from evidence and limitations.
pub fn generate_grounded_explanation(
    candidate: &CandidateProposal,
    incident: &IncidentSnapshot,
    route_decision: Option<&RouteDecision>,
) -> GroundedExplanation {
    let mut facts_cited = Vec::new();
    let mut known_limitations = Vec::new();

    // 1. Facts from candidate match
    for reason in &candidate.match_reasons {
        facts_cited.push(reason.clone());
    }

    // 2. Limitations from candidate disclaimers
    for disclaimer in &candidate.disclaimers {
        known_limitations.push(disclaimer.clone());
    }

    if candidate.evidence_level == CapabilityEvidenceLevel::SelfClaimed {
        known_limitations.push("Self-claimed skill; no formal credential presented".into());
    }

    // 3. Route facts & warnings
    let mut route_summary = String::new();
    if let Some(route) = route_decision {
        for warning in &route.warnings {
            known_limitations.push(warning.clone());
        }
        if let Some(dist) = route.estimated_distance_m {
            facts_cited.push(format!("Planned route distance: {:.0} meters", dist));
            route_summary = format!("Route: {:.0}m. ", dist);
        }
    }

    let match_highlight = if !facts_cited.is_empty() {
        facts_cited[0].clone()
    } else {
        "Eligible responder".into()
    };

    let limitation_highlight = if !known_limitations.is_empty() {
        known_limitations[0].clone()
    } else {
        "Local heuristic match".into()
    };

    let urgency_str = format!("{:?}", incident.urgency_claim).to_uppercase();
    let one_line_summary = format!(
        "Incident {}: {} urgency (reported). {}{}. Limitation: {}. Action: Accept or Decline.",
        incident.incident_id,
        urgency_str,
        route_summary,
        match_highlight,
        limitation_highlight
    );

    GroundedExplanation {
        one_line_summary,
        facts_cited,
        known_limitations,
        decline_option_explicit: true,
    }
}
