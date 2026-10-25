use emergency_network_domain::*;

#[test]
fn repeated_identity_is_not_two_independent_witnesses() {
    let witness = WitnessObservation {
        witness_pubkey: "same-key".into(), relay_hop_identifier: "local-link-1".into(),
        rssi_dbm: -60, observed_monotonic_ms: 100,
    };
    assert_eq!(calculate_effective_witnesses(&vec![witness; 40]), 1);
}

#[test]
fn forty_unique_keys_on_one_link_are_capped() {
    let witnesses: Vec<_> = (0..40).map(|i| WitnessObservation {
        witness_pubkey: format!("key-{i}"), relay_hop_identifier: "local-link-1".into(),
        rssi_dbm: -60, observed_monotonic_ms: 100,
    }).collect();
    assert!(calculate_effective_witnesses(&witnesses) <= 2);
}

#[test]
fn quota_rejected_fresh_keys_do_not_allocate_sender_state() {
    let mut tracker = IngressBudgetTracker::default();
    tracker.active_unknown_sender_sos_count = tracker.max_unknown_sender_sos_quota;
    let before = tracker.buckets.len();
    for i in 0..4096 {
        let decision = evaluate_ingress(&PacketMetadata {
            sender_pubkey: format!("fresh-attacker-{i}"), payload_bytes: 100,
            is_unknown_sender: true, is_sos_request: true,
            arrival_monotonic_ms: 100, is_tombstoned_incident: false,
        }, &mut tracker);
        assert!(matches!(decision, IngressDecision::Drop(_)));
    }
    assert_eq!(tracker.buckets.len(), before, "rejected fresh keys retained sender state");
}

#[test]
fn medical_signature_alone_is_not_a_qualification() {
    assert!(!verify_credential_claim(true, false).0);
}

#[test]
fn separated_english_negation_does_not_offer_a_boat() {
    let result = interpret_claim_text("I do not have a boat");
    assert!(!result.extracted_claims.iter().any(|c|
        c.tag == "BOAT_TRANSPORT" && c.negation_status == NegationStatus::Affirmed));
}

#[test]
fn hinglish_negation_does_not_offer_a_boat() {
    let result = interpret_claim_text("boat nahi hai");
    assert!(result.extracted_claims.iter().any(|c|
        c.tag == "BOAT_TRANSPORT" && c.negation_status == NegationStatus::Negated));
}

#[test]
fn unknown_capability_requires_confirmation() {
    assert!(interpret_claim_text("I can operate a novel rescue apparatus").requires_human_confirmation);
}

#[test]
fn arrival_and_engagement_resist_remote_cancellation() {
    for state in [EventType::Arrived, EventType::Engaged] {
        assert_eq!(evaluate_cancellation_permission(state), CancellationDecision::RejectedArrivalProtected);
    }
}
