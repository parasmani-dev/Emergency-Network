//! Orthogonal trust dimensions and witness clustering types.

extern crate alloc;
use alloc::string::String;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct TrustDimensions {
    pub identity_control: f64,
    pub claim_truth: f64,
    pub hazard_reliability: f64,
    pub forwarding_fidelity: f64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct WitnessObservation {
    pub witness_pubkey: String,
    pub relay_hop_identifier: String,
    pub rssi_dbm: i32,
    pub observed_monotonic_ms: u64,
}
