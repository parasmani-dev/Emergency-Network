use emergency_network_domain::*;

fn packet(key: String, time: u64) -> PacketMetadata {
    PacketMetadata { sender_pubkey: key, payload_bytes: 100, is_unknown_sender: true,
        is_sos_request: false, arrival_monotonic_ms: time, is_tombstoned_incident: false }
}

#[test]
fn rotating_keys_have_a_fixed_storage_bound_and_idle_recovery() {
    let mut tracker = IngressBudgetTracker::default();
    let mut accepted = 0;
    for i in 0..4096 {
        if evaluate_ingress(&packet(format!("key-{i}"), 100), &mut tracker) == IngressDecision::Allow {
            accepted += 1;
        }
    }
    assert_eq!(accepted, abuse::policy::MAX_TRACKED_SENDERS);
    assert_eq!(tracker.buckets.len(), abuse::policy::MAX_TRACKED_SENDERS);
    assert_eq!(evaluate_ingress(&packet("legitimate-later".into(), 60_100), &mut tracker), IngressDecision::Allow);
    assert_eq!(tracker.buckets.len(), 1);
}

#[test]
fn retained_key_bytes_are_bounded() {
    let mut tracker = IngressBudgetTracker::default();
    assert!(matches!(evaluate_ingress(&packet("x".repeat(4096), 100), &mut tracker), IngressDecision::Drop(_)));
    assert!(tracker.buckets.is_empty());
}

#[test]
fn clock_rollback_does_not_mint_refill_tokens() {
    let mut tracker = IngressBudgetTracker::default();
    for _ in 0..5 { assert_eq!(evaluate_ingress(&packet("one".into(), 1000), &mut tracker), IngressDecision::Allow); }
    assert!(matches!(evaluate_ingress(&packet("one".into(), 0), &mut tracker), IngressDecision::Drop(_)));
    assert!(matches!(evaluate_ingress(&packet("one".into(), 1000), &mut tracker), IngressDecision::Drop(_)));
}

#[test]
fn repeat_keywords_keep_original_byte_spans() {
    let input = "Boat available but boat nahi hai";
    let parsed = interpret_claim_text(input);
    let boats: Vec<_> = parsed.extracted_claims.iter().filter(|c| c.tag == "BOAT_TRANSPORT").collect();
    assert_eq!(boats.len(), 2);
    assert_ne!(boats[0].char_span, boats[1].char_span);
    assert_eq!(&input[boats[1].char_span[0]..boats[1].char_span[1]], "boat");
}
