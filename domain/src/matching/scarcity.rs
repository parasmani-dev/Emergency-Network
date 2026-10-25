//! Capability scarcity and opportunity cost evaluation.

extern crate alloc;
use alloc::format;
use alloc::string::String;
use alloc::vec::Vec;

use crate::matching::types::*;
use crate::types::UrgencyClaim;

pub fn urgency_numeric_weight(claim: UrgencyClaim) -> f64 {
    match claim {
        UrgencyClaim::Low => 1.0,
        UrgencyClaim::Medium => 2.0,
        UrgencyClaim::High => 4.0,
        UrgencyClaim::Critical => 8.0,
    }
}

/// Compute the count of active, non-busy responders possessing each capability tag.
pub fn compute_capability_counts(responders: &[ResponderSnapshot]) -> Vec<(String, usize)> {
    let mut counts: Vec<(String, usize)> = Vec::new();
    for r in responders {
        if r.availability_status != AvailabilityStatus::Available {
            continue;
        }
        for cap in &r.capabilities {
            if let Some((_, count)) = counts.iter_mut().find(|(tag, _)| tag == &cap.tag) {
                *count += 1;
            } else {
                counts.push((cap.tag.clone(), 1));
            }
        }
    }
    counts
}

/// Get the scarcity score S in (0.0, 1.0] for a given capability.
/// S = 1.0 indicates a unique/sole responder in the local mesh.
pub fn capability_scarcity(tag: &str, counts: &[(String, usize)]) -> f64 {
    let count = counts
        .iter()
        .find(|(t, _)| t == tag)
        .map(|(_, c)| *c)
        .unwrap_or(0);
    if count == 0 {
        1.0
    } else {
        1.0 / (count as f64)
    }
}

/// Checks whether a responder should be reserved for a competing higher-urgency incident.
/// Returns Some((competing_incident_id, reason)) if reservation applies.
pub fn check_opportunity_cost_reservation(
    candidate: &ResponderSnapshot,
    target_incident: &IncidentSnapshot,
    competing_incidents: &[IncidentSnapshot],
    counts: &[(String, usize)],
) -> Option<(String, String)> {
    let target_weight = urgency_numeric_weight(target_incident.urgency_claim);

    for comp in competing_incidents {
        if comp.incident_id == target_incident.incident_id {
            continue;
        }
        let comp_weight = urgency_numeric_weight(comp.urgency_claim);

        // Check if competing incident has substantially higher urgency
        if comp_weight >= target_weight + 2.0 {
            // Check if competing incident requires any scarce capability possessed by candidate
            for req in &comp.required_capabilities {
                let scarcity = capability_scarcity(req, counts);
                // If capability is scarce (<= 2 providers, S >= 0.5) and candidate provides it
                if scarcity >= 0.5 && candidate.capabilities.iter().any(|c| &c.tag == req) {
                    let reason = format!(
                        "Candidate possesses scarce skill '{}' (local pool: {} providers) required by higher-urgency incident {}",
                        req,
                        (1.0 / scarcity).round() as usize,
                        comp.incident_id
                    );
                    return Some((comp.incident_id.clone(), reason));
                }
            }
        }
    }
    None
}
