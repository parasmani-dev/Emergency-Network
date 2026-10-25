use emergency_network_domain::*;

#[test]
fn test_sybil_forty_keys_cluster_cap() {
    let mut witnesses = Vec::new();
    for i in 0..40 {
        witnesses.push(WitnessObservation {
            witness_pubkey: format!("key_{:02}", i),
            relay_hop_identifier: "malicious_relay_cluster_1".into(),
            rssi_dbm: -65,
            observed_monotonic_ms: 50000,
        });
    }

    // Invariant: 40 keys emitted via single relay cannot count as 40 witnesses!
    let effective = calculate_effective_witnesses(&witnesses);
    assert_eq!(effective, MAX_WITNESSES_PER_RELAY_CLUSTER);
    assert_eq!(effective, 2);
}

#[test]
fn test_signature_does_not_prove_nurse_credential() {
    let (verified, reason) = verify_credential_claim(true, false);
    assert!(!verified);
    assert!(reason.contains("does not certify professional medical credential"));
}

#[test]
fn test_token_bucket_drops_excess_burst() {
    let mut tracker = IngressBudgetTracker::default();
    let sender_key = String::from("1111111111111111111111111111111111111111111111111111111111111111");

    let mut allowed_count = 0;
    let mut dropped_count = 0;

    for _ in 0..10 {
        let meta = PacketMetadata {
            sender_pubkey: sender_key.clone(),
            payload_bytes: 256,
            is_unknown_sender: false,
            is_sos_request: false,
            arrival_monotonic_ms: 1000, // all arriving simultaneously
            is_tombstoned_incident: false,
        };
        match evaluate_ingress(&meta, &mut tracker) {
            IngressDecision::Allow => allowed_count += 1,
            IngressDecision::Drop(DropReason::RateLimitExceeded) => dropped_count += 1,
            other => panic!("Unexpected decision: {:?}", other),
        }
    }

    assert_eq!(allowed_count, 5); // Bucket capacity is 5
    assert_eq!(dropped_count, 5);
}

#[test]
fn test_replayed_tombstoned_incident_dropped() {
    let mut tracker = IngressBudgetTracker::default();
    let meta = PacketMetadata {
        sender_pubkey: "2222222222222222222222222222222222222222222222222222222222222222".into(),
        payload_bytes: 256,
        is_unknown_sender: false,
        is_sos_request: false,
        arrival_monotonic_ms: 1000,
        is_tombstoned_incident: true, // Known resolved incident
    };

    let decision = evaluate_ingress(&meta, &mut tracker);
    assert_eq!(decision, IngressDecision::Drop(DropReason::ReplayDetected));
}

#[test]
fn test_unknown_sender_sos_quota_limit() {
    let mut tracker = IngressBudgetTracker {
        buckets: Vec::new(),
        active_unknown_sender_sos_count: 0,
        max_unknown_sender_sos_quota: 2, // Low test quota
    };

    let meta1 = PacketMetadata {
        sender_pubkey: "unknown_1".into(),
        payload_bytes: 200,
        is_unknown_sender: true,
        is_sos_request: true,
        arrival_monotonic_ms: 1000,
        is_tombstoned_incident: false,
    };
    let meta2 = PacketMetadata {
        sender_pubkey: "unknown_2".into(),
        payload_bytes: 200,
        is_unknown_sender: true,
        is_sos_request: true,
        arrival_monotonic_ms: 1000,
        is_tombstoned_incident: false,
    };
    let meta3 = PacketMetadata {
        sender_pubkey: "unknown_3".into(),
        payload_bytes: 200,
        is_unknown_sender: true,
        is_sos_request: true,
        arrival_monotonic_ms: 1000,
        is_tombstoned_incident: false,
    };

    assert_eq!(evaluate_ingress(&meta1, &mut tracker), IngressDecision::Allow);
    assert_eq!(evaluate_ingress(&meta2, &mut tracker), IngressDecision::Allow);
    assert_eq!(
        evaluate_ingress(&meta3, &mut tracker),
        IngressDecision::Drop(DropReason::UnknownSenderSosBudgetExhausted)
    );
}
