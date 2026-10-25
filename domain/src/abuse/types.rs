//! Data structures for ingress traffic filtering and rate limits.

extern crate alloc;
use alloc::string::String;
use alloc::vec::Vec;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum DropReason {
    RateLimitExceeded,
    UnknownSenderSosBudgetExhausted,
    OversizedPayload,
    ReplayDetected,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum IngressDecision {
    Allow,
    Defer,
    Drop(DropReason),
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct PacketMetadata {
    pub sender_pubkey: String,
    pub payload_bytes: usize,
    pub is_unknown_sender: bool,
    pub is_sos_request: bool,
    pub arrival_monotonic_ms: u64,
    pub is_tombstoned_incident: bool,
}

#[derive(Debug, Clone, PartialEq)]
pub struct TokenBucket {
    pub tokens: f64,
    pub last_update_ms: u64,
}

#[derive(Debug, Clone, PartialEq)]
pub struct IngressBudgetTracker {
    pub buckets: Vec<(String, TokenBucket)>,
    pub active_unknown_sender_sos_count: usize,
    pub max_unknown_sender_sos_quota: usize,
}

impl Default for IngressBudgetTracker {
    fn default() -> Self {
        Self {
            buckets: Vec::new(),
            active_unknown_sender_sos_count: 0,
            max_unknown_sender_sos_quota: 10,
        }
    }
}
