//! Data types for hazard observations, synthetic graphs, and conservative route decisions.

extern crate alloc;
use alloc::string::String;
use alloc::vec::Vec;
use serde::{Deserialize, Serialize};

use crate::types::LocationEstimate;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum HazardType {
    FloodWater,
    DebrisCollapse,
    FireSmoke,
    DownedPowerLine,
    RoadSubmerged,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum HazardSeverity {
    Caution,
    ImpassableOnFoot,
    ImpassableAllVehicles,
    TotalDestruction,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct HazardObservation {
    pub hazard_id: String,
    pub hazard_type: HazardType,
    pub severity: HazardSeverity,
    pub center_location: LocationEstimate,
    pub radius_meters: f64,
    pub reported_monotonic_ms: u64,
    pub reporter_pubkey: String,
    #[serde(default)]
    pub corroborations: Vec<String>,
    pub is_all_clear: bool,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct GraphNode {
    pub id: String,
    pub location: LocationEstimate,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct GraphEdge {
    pub id: String,
    pub from_node: String,
    pub to_node: String,
    pub distance_m: f64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct SyntheticGraph {
    pub nodes: Vec<GraphNode>,
    pub edges: Vec<GraphEdge>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum RouteDecisionType {
    SafeToProceed,
    HoldHazardBlocked,
    NoSafeRouteKnown,
    UncertainPassability,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct RouteDecision {
    pub decision_type: RouteDecisionType,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub edge_path: Option<Vec<String>>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub estimated_distance_m: Option<f64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub blocking_hazard_id: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub required_capability_for_bypass: Option<String>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub warnings: Vec<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub recommendation: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct RouteEvaluationResult {
    pub evaluation_id: String,
    pub origin_location: LocationEstimate,
    pub target_location: LocationEstimate,
    pub decision: RouteDecision,
    pub safety_disclaimer: String,
}
