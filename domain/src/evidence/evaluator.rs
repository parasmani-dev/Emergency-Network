//! Evaluates independent witness counts and enforces credential boundaries.

extern crate alloc;
use alloc::string::String;
use alloc::vec::Vec;

use crate::evidence::types::*;

pub const MAX_WITNESSES_PER_RELAY_CLUSTER: usize = 2;

/// Calculates effective independent witness count by clustering observations by incoming radio relay.
/// Enforces that 40 keys emitted or forwarded by the same relay count as at most 2 effective witnesses.
pub fn calculate_effective_witnesses(witnesses: &[WitnessObservation]) -> usize {
    let mut clusters: Vec<(String, usize)> = Vec::new();

    // A key contributes at most once even if replayed through different relays.
    for (index, w) in witnesses.iter().enumerate() {
        if witnesses[..index].iter().any(|prior| prior.witness_pubkey == w.witness_pubkey) {
            continue;
        }
        if let Some((_, count)) = clusters.iter_mut().find(|(r, _)| r == &w.relay_hop_identifier) {
            *count += 1;
        } else {
            clusters.push((w.relay_hop_identifier.clone(), 1));
        }
    }

    let mut effective_total = 0;
    for (_, count) in clusters {
        effective_total += count.min(MAX_WITNESSES_PER_RELAY_CLUSTER);
    }
    effective_total
}

/// Evaluates whether a signature alone can prove professional qualification.
/// Invariant INV-07: Key control does NOT equal human medical credential.
pub fn verify_credential_claim(is_signed: bool, has_offline_credential: bool) -> (bool, &'static str) {
    if !is_signed {
        return (false, "Signature missing");
    }
    if !has_offline_credential {
        return (
            false,
            "Key signature proves key possession only; does not certify professional medical credential",
        );
    }
    (true, "Offline verifiable credential presented")
}
