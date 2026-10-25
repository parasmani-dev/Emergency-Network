//! Route safety evaluation under location and hazard uncertainty.

extern crate alloc;
use alloc::format;
use alloc::string::String;
use alloc::vec;
use alloc::vec::Vec;

use crate::hazards::types::*;
use crate::types::LocationEstimate;

pub const SAFETY_DISCLAIMER: &str =
    "SYNTHETIC_ROUTE_ESTIMATE_ONLY: Synthetic graph routing does not guarantee physical flood or route safety. Responders must observe on-scene physical conditions.";

fn approx_distance_m(loc1: &LocationEstimate, loc2: &LocationEstimate) -> f64 {
    let d_lat = (loc1.latitude - loc2.latitude) * 111_139.0;
    let avg_lat = ((loc1.latitude + loc2.latitude) / 2.0).to_radians();
    let cos_factor = (1.0 - (avg_lat * avg_lat / 2.0)).max(0.1);
    let d_lon = (loc1.longitude - loc2.longitude) * 111_139.0 * cos_factor;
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

/// Checks if an all-clear observation has sufficient corroboration to lift a hazard.
pub fn is_all_clear_corroborated(
    all_clear_obs: &HazardObservation,
    original_obs: &HazardObservation,
) -> bool {
    // Rule 1: Original reporter is authorized to clear their own report
    if all_clear_obs.reporter_pubkey == original_obs.reporter_pubkey {
        return true;
    }
    // Rule 2: Independent witnesses must number at least 2
    all_clear_obs.corroborations.len() >= 2
}

/// Evaluates whether an edge is traversable given active hazard observations and responder capabilities.
pub fn evaluate_edge_safety(
    edge: &GraphEdge,
    graph: &SyntheticGraph,
    hazards: &[HazardObservation],
    responder_capabilities: &[String],
) -> Result<Vec<String>, RouteDecision> {
    let from_node = graph.nodes.iter().find(|n| n.id == edge.from_node);
    let to_node = graph.nodes.iter().find(|n| n.id == edge.to_node);

    if from_node.is_none() || to_node.is_none() {
        return Err(RouteDecision {
            decision_type: RouteDecisionType::NoSafeRouteKnown,
            edge_path: None,
            estimated_distance_m: None,
            blocking_hazard_id: None,
            required_capability_for_bypass: None,
            warnings: vec!["Invalid graph topology: edge connects missing nodes".into()],
            recommendation: None,
        });
    }

    let n1 = from_node.unwrap();
    let n2 = to_node.unwrap();

    let midpoint = LocationEstimate {
        latitude: (n1.location.latitude + n2.location.latitude) / 2.0,
        longitude: (n1.location.longitude + n2.location.longitude) / 2.0,
        uncertainty_radius_m: n1.location.uncertainty_radius_m.max(n2.location.uncertainty_radius_m),
        elevation_m: None,
        source: n1.location.source,
    };

    let mut warnings = Vec::new();

    for h in hazards {
        let dist = approx_distance_m(&midpoint, &h.center_location);
        let effective_radius = h.radius_meters + midpoint.uncertainty_radius_m + h.center_location.uncertainty_radius_m;

        if dist <= effective_radius {
            // Check all-clear reports
            if h.is_all_clear {
                // An uncorroborated all-clear cannot clear automatically
                if h.corroborations.len() < 2 {
                    return Err(RouteDecision {
                        decision_type: RouteDecisionType::UncertainPassability,
                        edge_path: None,
                        estimated_distance_m: None,
                        blocking_hazard_id: Some(h.hazard_id.clone()),
                        required_capability_for_bypass: None,
                        warnings: vec![format!(
                            "Uncorroborated all-clear received for hazard {}; passability uncertain",
                            h.hazard_id
                        )],
                        recommendation: Some("Hold assignment or send physical reconnaissance before entry".into()),
                    });
                }
                // If properly corroborated, hazard is cleared
                continue;
            }

            match h.severity {
                HazardSeverity::Caution => {
                    warnings.push(format!("Caution: hazard {} active near edge {}", h.hazard_id, edge.id));
                }
                HazardSeverity::ImpassableOnFoot => {
                    // Check if responder possesses water rescue / boat capability
                    if responder_capabilities.iter().any(|c| c == "BOAT_TRANSPORT") {
                        warnings.push(format!(
                            "Edge {} submerged by hazard {}; navigable with BOAT_TRANSPORT",
                            edge.id, h.hazard_id
                        ));
                    } else {
                        return Err(RouteDecision {
                            decision_type: RouteDecisionType::HoldHazardBlocked,
                            edge_path: None,
                            estimated_distance_m: None,
                            blocking_hazard_id: Some(h.hazard_id.clone()),
                            required_capability_for_bypass: Some("BOAT_TRANSPORT".into()),
                            warnings: vec![format!("Edge blocked by flood hazard {}", h.hazard_id)],
                            recommendation: Some("Hold until water recedes or dispatch watercraft".into()),
                        });
                    }
                }
                HazardSeverity::ImpassableAllVehicles | HazardSeverity::TotalDestruction => {
                    return Err(RouteDecision {
                        decision_type: RouteDecisionType::HoldHazardBlocked,
                        edge_path: None,
                        estimated_distance_m: None,
                        blocking_hazard_id: Some(h.hazard_id.clone()),
                        required_capability_for_bypass: None,
                        warnings: vec![format!("Edge impassable due to severe hazard {}", h.hazard_id)],
                        recommendation: Some("Edge strictly forbidden to all ground personnel".into()),
                    });
                }
            }
        }
    }

    Ok(warnings)
}

/// Evaluates route options on a synthetic graph from start to goal under hazard constraints.
pub fn evaluate_route(
    evaluation_id: &str,
    start_node_id: &str,
    goal_node_id: &str,
    graph: &SyntheticGraph,
    hazards: &[HazardObservation],
    responder_capabilities: &[String],
) -> RouteEvaluationResult {
    let start_node = graph.nodes.iter().find(|n| n.id == start_node_id);
    let goal_node = graph.nodes.iter().find(|n| n.id == goal_node_id);

    if start_node.is_none() || goal_node.is_none() {
        return RouteEvaluationResult {
            evaluation_id: evaluation_id.into(),
            origin_location: LocationEstimate {
                latitude: 0.0,
                longitude: 0.0,
                uncertainty_radius_m: 0.0,
                elevation_m: None,
                source: crate::types::LocationSource::Estimated,
            },
            target_location: LocationEstimate {
                latitude: 0.0,
                longitude: 0.0,
                uncertainty_radius_m: 0.0,
                elevation_m: None,
                source: crate::types::LocationSource::Estimated,
            },
            decision: RouteDecision {
                decision_type: RouteDecisionType::NoSafeRouteKnown,
                edge_path: None,
                estimated_distance_m: None,
                blocking_hazard_id: None,
                required_capability_for_bypass: None,
                warnings: vec!["Start or goal node not found in local graph".into()],
                recommendation: None,
            },
            safety_disclaimer: SAFETY_DISCLAIMER.into(),
        };
    }

    let origin = start_node.unwrap().location.clone();
    let target = goal_node.unwrap().location.clone();

    // Check direct or 2-hop edges
    let mut candidate_paths: Vec<Vec<&GraphEdge>> = Vec::new();

    // Direct edges
    for e in &graph.edges {
        if e.from_node == start_node_id && e.to_node == goal_node_id {
            candidate_paths.push(vec![e]);
        }
    }

    // 2-hop detour paths
    for e1 in &graph.edges {
        if e1.from_node == start_node_id {
            for e2 in &graph.edges {
                if e2.from_node == e1.to_node && e2.to_node == goal_node_id {
                    candidate_paths.push(vec![e1, e2]);
                }
            }
        }
    }

    if candidate_paths.is_empty() {
        return RouteEvaluationResult {
            evaluation_id: evaluation_id.into(),
            origin_location: origin,
            target_location: target,
            decision: RouteDecision {
                decision_type: RouteDecisionType::NoSafeRouteKnown,
                edge_path: None,
                estimated_distance_m: None,
                blocking_hazard_id: None,
                required_capability_for_bypass: None,
                warnings: vec!["No connected path between nodes in synthetic graph".into()],
                recommendation: Some("Request regional dispatcher for alternative map or reconnaissance".into()),
            },
            safety_disclaimer: SAFETY_DISCLAIMER.into(),
        };
    }

    let mut best_decision: Option<RouteDecision> = None;
    let mut first_blockage: Option<RouteDecision> = None;
    let mut uncertain_outcome: Option<RouteDecision> = None;

    for path in candidate_paths {
        let mut path_safe = true;
        let mut path_warnings = Vec::new();
        let mut total_distance = 0.0;
        let mut edge_ids = Vec::new();

        for edge in &path {
            total_distance += edge.distance_m;
            edge_ids.push(edge.id.clone());

            match evaluate_edge_safety(edge, graph, hazards, responder_capabilities) {
                Ok(mut w) => {
                    path_warnings.append(&mut w);
                }
                Err(dec) => {
                    path_safe = false;
                    if dec.decision_type == RouteDecisionType::UncertainPassability {
                        uncertain_outcome = Some(dec);
                    } else if first_blockage.is_none() {
                        first_blockage = Some(dec);
                    }
                    break;
                }
            }
        }

        if path_safe {
            let candidate_dec = RouteDecision {
                decision_type: RouteDecisionType::SafeToProceed,
                edge_path: Some(edge_ids),
                estimated_distance_m: Some(total_distance),
                blocking_hazard_id: None,
                required_capability_for_bypass: None,
                warnings: path_warnings,
                recommendation: None,
            };
            if best_decision.is_none()
                || candidate_dec.estimated_distance_m < best_decision.as_ref().unwrap().estimated_distance_m
            {
                best_decision = Some(candidate_dec);
            }
        }
    }

    let final_decision = if let Some(safe_dec) = best_decision {
        safe_dec
    } else if let Some(uncert) = uncertain_outcome {
        uncert
    } else if let Some(blocked) = first_blockage {
        blocked
    } else {
        RouteDecision {
            decision_type: RouteDecisionType::NoSafeRouteKnown,
            edge_path: None,
            estimated_distance_m: None,
            blocking_hazard_id: None,
            required_capability_for_bypass: None,
            warnings: vec!["All known candidate routes are impassable".into()],
            recommendation: Some("Hold assignment at base until route clears".into()),
        }
    };

    RouteEvaluationResult {
        evaluation_id: evaluation_id.into(),
        origin_location: origin,
        target_location: target,
        decision: final_decision,
        safety_disclaimer: SAFETY_DISCLAIMER.into(),
    }
}
