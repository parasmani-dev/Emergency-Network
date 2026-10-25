//! Candidate ranking and local triage matching engine.

use crate::matching::scarcity::*;
use crate::matching::types::*;

const LOCAL_DISCLAIMER: &str =
    "LOCAL_RANKING_ONLY: Based strictly on local mesh observations. Does not guarantee global optimality or physical availability. Responders and dispatchers must confirm in person.";

/// Approximate Euclidean distance in meters using flat-Earth equirectangular projection.
fn approx_distance_meters(lat1: f64, lon1: f64, lat2: f64, lon2: f64) -> f64 {
    let d_lat = (lat1 - lat2) * 111_139.0;
    let avg_lat_rad = ((lat1 + lat2) / 2.0).to_radians();
    // In no_std, rough approximation for cos(lat) or polynomial approximation
    let cos_factor = 1.0 - (avg_lat_rad * avg_lat_rad / 2.0);
    let d_lon = (lon1 - lon2) * 111_139.0 * cos_factor.max(0.1);
    // Rough sqrt via Babylonian method or crate
    let d2 = d_lat * d_lat + d_lon * d_lon;
    approx_sqrt(d2)
}

fn approx_sqrt(val: f64) -> f64 {
    if val <= 0.0 {
        return 0.0;
    }
    let mut x = val / 2.0 + 1.0;
    for _ in 0..10 {
        x = 0.5 * (x + val / x);
    }
    x
}

// Snapshot replay is idempotent. Newest local observation wins; conflicting
// equally fresh snapshots fail closed to UNKNOWN rather than input-order choice.
fn normalize_responders(responders: &[ResponderSnapshot]) -> Vec<ResponderSnapshot> {
    let mut groups: std::collections::BTreeMap<&str, Vec<&ResponderSnapshot>> =
        std::collections::BTreeMap::new();
    for responder in responders {
        groups
            .entry(&responder.responder_pubkey)
            .or_default()
            .push(responder);
    }
    groups
        .into_values()
        .map(|group| {
            let newest = group
                .iter()
                .map(|r| r.last_heartbeat_monotonic_ms)
                .max()
                .unwrap();
            let mut latest: Vec<_> = group
                .into_iter()
                .filter(|r| r.last_heartbeat_monotonic_ms == newest)
                .collect();
            latest.sort_by_cached_key(|r| serde_json::to_string(r).unwrap_or_default());
            let mut selected = (*latest[0]).clone();
            let conflict = latest.iter().any(|r| **r != selected);
            let mut capabilities: std::collections::BTreeMap<String, ResponderCapability> =
                std::collections::BTreeMap::new();
            for capability in &selected.capabilities {
                capabilities
                    .entry(capability.tag.clone())
                    .and_modify(|existing| {
                        // Duplicating a tag cannot upgrade its evidence. Retain the weaker claim.
                        let weight = |e| match e {
                            CapabilityEvidenceLevel::SelfClaimed => 0,
                            CapabilityEvidenceLevel::PeerWitnessed => 1,
                            CapabilityEvidenceLevel::CryptographicCredential => 2,
                        };
                        if weight(capability.evidence_level) < weight(existing.evidence_level) {
                            *existing = capability.clone();
                        }
                    })
                    .or_insert_with(|| capability.clone());
            }
            selected.capabilities = capabilities.into_values().collect();
            if conflict {
                selected.availability_status = AvailabilityStatus::Unknown;
            }
            selected
        })
        .collect()
}

/// Evaluates responders against an incident and produces ranked proposals with explicit exclusion reasons.
pub fn rank_candidates(
    incident: &IncidentSnapshot,
    responders: &[ResponderSnapshot],
    context: &LocalContext,
) -> MatchingResult {
    let mut ranked_candidates: Vec<CandidateProposal> = Vec::new();
    let mut excluded_candidates: Vec<ExcludedCandidate> = Vec::new();

    // 1. Calculate capability scarcity across the local pool
    let normalized = normalize_responders(responders);
    let fresh_available: Vec<_> = normalized
        .iter()
        .filter(|r| {
            r.availability_status == AvailabilityStatus::Available
                && r.last_heartbeat_monotonic_ms <= context.evaluation_monotonic_ms
                && context.evaluation_monotonic_ms - r.last_heartbeat_monotonic_ms
                    <= context.heartbeat_timeout_ms
        })
        .cloned()
        .collect();
    let capability_counts = compute_capability_counts(&fresh_available);

    for responder in &normalized {
        // Check 1: Previously declined
        if incident
            .previously_declined_responders
            .contains(&responder.responder_pubkey)
        {
            excluded_candidates.push(ExcludedCandidate {
                responder_pubkey: responder.responder_pubkey.clone(),
                exclusion_reason: ExclusionReason::PreviouslyDeclined,
                details: format!(
                    "Responder previously declined incident {}",
                    incident.incident_id
                ),
            });
            continue;
        }

        // Check 2: Availability status
        match responder.availability_status {
            AvailabilityStatus::Busy => {
                excluded_candidates.push(ExcludedCandidate {
                    responder_pubkey: responder.responder_pubkey.clone(),
                    exclusion_reason: ExclusionReason::StatusBusy,
                    details: "Responder is currently assigned to another mission".into(),
                });
                continue;
            }
            AvailabilityStatus::Resting => {
                excluded_candidates.push(ExcludedCandidate {
                    responder_pubkey: responder.responder_pubkey.clone(),
                    exclusion_reason: ExclusionReason::StatusResting,
                    details: "Responder is in mandatory rest/fatigue cycle".into(),
                });
                continue;
            }
            AvailabilityStatus::Unknown => {
                excluded_candidates.push(ExcludedCandidate {
                    responder_pubkey: responder.responder_pubkey.clone(),
                    exclusion_reason: ExclusionReason::StatusUnknown,
                    details: "Responder radio status is unknown".into(),
                });
                continue;
            }
            AvailabilityStatus::Available => {}
        }

        // Check 3: Freshness / Heartbeat timeout
        let age_ms = context
            .evaluation_monotonic_ms
            .saturating_sub(responder.last_heartbeat_monotonic_ms);
        if responder.last_heartbeat_monotonic_ms > context.evaluation_monotonic_ms
            || age_ms > context.heartbeat_timeout_ms
        {
            excluded_candidates.push(ExcludedCandidate {
                responder_pubkey: responder.responder_pubkey.clone(),
                exclusion_reason: ExclusionReason::StaleAvailability,
                details: format!(
                    "Last heartbeat was {} ms ago (timeout limit: {} ms)",
                    age_ms, context.heartbeat_timeout_ms
                ),
            });
            continue;
        }

        // Check 4: Required capabilities
        let mut missing_caps = Vec::new();
        for req in &incident.required_capabilities {
            if !responder.capabilities.iter().any(|c| &c.tag == req) {
                missing_caps.push(req.clone());
            }
        }
        if !missing_caps.is_empty() {
            excluded_candidates.push(ExcludedCandidate {
                responder_pubkey: responder.responder_pubkey.clone(),
                exclusion_reason: ExclusionReason::CapabilityMismatch,
                details: format!("Missing required capabilities: {:?}", missing_caps),
            });
            continue;
        }

        // Check 5: Required equipment
        let mut missing_equip = Vec::new();
        for req in &incident.required_equipment {
            if !responder.equipment.contains(req) {
                missing_equip.push(req.clone());
            }
        }
        if !missing_equip.is_empty() {
            excluded_candidates.push(ExcludedCandidate {
                responder_pubkey: responder.responder_pubkey.clone(),
                exclusion_reason: ExclusionReason::EquipmentMissing,
                details: format!("Missing required equipment: {:?}", missing_equip),
            });
            continue;
        }

        // Check 6: Opportunity cost reservation for higher-urgency visible cases
        if let Some((comp_id, reason)) = check_opportunity_cost_reservation(
            responder,
            incident,
            &context.visible_competing_incidents,
            &capability_counts,
        ) {
            excluded_candidates.push(ExcludedCandidate {
                responder_pubkey: responder.responder_pubkey.clone(),
                exclusion_reason: ExclusionReason::ReservedForHigherUrgency,
                details: format!(
                    "Reserved for higher-urgency incident {}: {}",
                    comp_id, reason
                ),
            });
            continue;
        }

        // --- Candidate is Eligible: Calculate Suitability Score ---
        let mut score = 100.0;
        let mut match_reasons = Vec::new();
        let mut disclaimers = Vec::new();

        // Capabilities evidence scoring
        let mut highest_evidence = CapabilityEvidenceLevel::SelfClaimed;
        for cap in &responder.capabilities {
            if incident.required_capabilities.contains(&cap.tag) {
                match cap.evidence_level {
                    CapabilityEvidenceLevel::CryptographicCredential => {
                        score += 20.0;
                        highest_evidence = CapabilityEvidenceLevel::CryptographicCredential;
                        match_reasons.push(format!(
                            "Verified cryptographic credential for '{}'",
                            cap.tag
                        ));
                    }
                    CapabilityEvidenceLevel::PeerWitnessed => {
                        score += 10.0;
                        if highest_evidence != CapabilityEvidenceLevel::CryptographicCredential {
                            highest_evidence = CapabilityEvidenceLevel::PeerWitnessed;
                        }
                        match_reasons.push(format!("Peer-witnessed capability '{}'", cap.tag));
                    }
                    CapabilityEvidenceLevel::SelfClaimed => {
                        match_reasons.push(format!("Self-claimed capability '{}'", cap.tag));
                    }
                }
            }
        }

        if highest_evidence == CapabilityEvidenceLevel::SelfClaimed {
            disclaimers.push(
                "UNVERIFIED_SELF_CLAIM: Capability is self-claimed without corroboration".into(),
            );
        }

        // Distance penalty
        let dist_m = approx_distance_meters(
            responder.location.latitude,
            responder.location.longitude,
            incident.location.latitude,
            incident.location.longitude,
        );
        let dist_penalty = (dist_m / 100.0).min(40.0);
        score -= dist_penalty;
        match_reasons.push(format!("Estimated distance: {:.0} meters", dist_m));

        // Location uncertainty penalty
        let total_uncertainty =
            responder.location.uncertainty_radius_m + incident.location.uncertainty_radius_m;
        let uncertainty_penalty = (total_uncertainty / 20.0).min(20.0);
        score -= uncertainty_penalty;

        disclaimers.push(
            "LOCAL_RANKING: Based on local observations. Does not guarantee global optimality."
                .into(),
        );

        ranked_candidates.push(CandidateProposal {
            responder_pubkey: responder.responder_pubkey.clone(),
            rank: 0, // Assigned after sorting
            suitability_score: score,
            match_reasons,
            evidence_level: highest_evidence,
            opportunity_cost_notes: None,
            disclaimers,
        });
    }

    // Sort ranked candidates in descending order of suitability score
    ranked_candidates.sort_by(|a, b| {
        b.suitability_score
            .partial_cmp(&a.suitability_score)
            .unwrap_or(core::cmp::Ordering::Equal)
    });

    // Assign 1-based ranks
    for (idx, candidate) in ranked_candidates.iter_mut().enumerate() {
        candidate.rank = (idx + 1) as u32;
    }

    MatchingResult {
        incident_id: incident.incident_id.clone(),
        ranked_candidates,
        excluded_candidates,
        local_knowledge_disclaimer: LOCAL_DISCLAIMER.into(),
    }
}
