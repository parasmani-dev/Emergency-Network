//! Ingress rate limiting and resource abuse prevention policy.

use crate::abuse::types::*;
use crate::constants::MAX_ENVELOPE_BYTES;

const BUCKET_CAPACITY: f64 = 5.0;
const REFILL_RATE_PER_MS: f64 = 0.002; // 2.0 tokens per second
pub const MAX_TRACKED_SENDERS: usize = 256;
const IDLE_BUCKET_TTL_MS: u64 = 60_000;

/// Pure policy evaluating ingress packet admission before expensive parsing or crypto.
pub fn evaluate_ingress(
    metadata: &PacketMetadata,
    tracker: &mut IngressBudgetTracker,
) -> IngressDecision {
    // 1. Oversized packet check
    if metadata.payload_bytes > MAX_ENVELOPE_BYTES {
        return IngressDecision::Drop(DropReason::OversizedPayload);
    }

    // 2. Replay of tombstoned/resolved incident
    if metadata.is_tombstoned_incident {
        return IngressDecision::Drop(DropReason::ReplayDetected);
    }

    // Reject exhausted SOS admission before allocating any sender state.
    if metadata.is_unknown_sender && metadata.is_sos_request
        && tracker.active_unknown_sender_sos_count >= tracker.max_unknown_sender_sos_quota
    {
        return IngressDecision::Drop(DropReason::UnknownSenderSosBudgetExhausted);
    }
    // Bound retained keys as well as entry count. Upstream still validates key syntax.
    if metadata.sender_pubkey.len() > crate::constants::PUBKEY_HEX_LEN {
        return IngressDecision::Drop(DropReason::RateLimitExceeded);
    }
    tracker.buckets.retain(|(_, bucket)|
        metadata.arrival_monotonic_ms.saturating_sub(bucket.last_update_ms) < IDLE_BUCKET_TTL_MS);
    let known_sender = tracker.buckets.iter().any(|(key, _)| key == &metadata.sender_pubkey);
    if !known_sender && tracker.buckets.len() >= MAX_TRACKED_SENDERS {
        return IngressDecision::Drop(DropReason::RateLimitExceeded);
    }

    // 3. Token bucket rate limit per sender key
    let bucket = if let Some((_, b)) = tracker
        .buckets
        .iter_mut()
        .find(|(k, _)| k == &metadata.sender_pubkey)
    {
        b
    } else {
        tracker.buckets.push((
            metadata.sender_pubkey.clone(),
            TokenBucket {
                tokens: BUCKET_CAPACITY,
                last_update_ms: metadata.arrival_monotonic_ms,
            },
        ));
        let last_idx = tracker.buckets.len() - 1;
        &mut tracker.buckets[last_idx].1
    };

    // Refill tokens
    let elapsed_ms = metadata
        .arrival_monotonic_ms
        .saturating_sub(bucket.last_update_ms);
    bucket.tokens = (bucket.tokens + (elapsed_ms as f64 * REFILL_RATE_PER_MS)).min(BUCKET_CAPACITY);
    bucket.last_update_ms = bucket.last_update_ms.max(metadata.arrival_monotonic_ms);

    if bucket.tokens < 1.0 {
        return IngressDecision::Drop(DropReason::RateLimitExceeded);
    }
    bucket.tokens -= 1.0;

    // 4. Bounded unknown-sender SOS budget
    if metadata.is_unknown_sender && metadata.is_sos_request {
        if tracker.active_unknown_sender_sos_count >= tracker.max_unknown_sender_sos_quota {
            return IngressDecision::Drop(DropReason::UnknownSenderSosBudgetExhausted);
        }
        tracker.active_unknown_sender_sos_count += 1;
    }

    IngressDecision::Allow
}
