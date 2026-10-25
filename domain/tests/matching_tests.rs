use emergency_network_domain::*;

#[test]
fn test_sole_medic_reserved_for_critical_incident() {
    let incident_minor = IncidentSnapshot {
        incident_id: "11111111-aaaa-4111-8111-111111111111".into(),
        raw_text: "Minor cut on hand".into(),
        urgency_claim: UrgencyClaim::Low,
        required_capabilities: vec!["FIRST_AID".into()],
        required_equipment: vec![],
        location: LocationEstimate {
            latitude: 28.6139,
            longitude: 77.2090,
            uncertainty_radius_m: 10.0,
            elevation_m: None,
            source: LocationSource::GpsRaw,
        },
        reported_monotonic_ms: 1000,
        previously_declined_responders: vec![],
    };

    let incident_critical = IncidentSnapshot {
        incident_id: "22222222-bbbb-4222-8222-222222222222".into(),
        raw_text: "Severe trauma from collapsed wall, heavy bleeding".into(),
        urgency_claim: UrgencyClaim::Critical,
        required_capabilities: vec!["MEDIC_ADVANCED".into()],
        required_equipment: vec![],
        location: LocationEstimate {
            latitude: 28.6145,
            longitude: 77.2095,
            uncertainty_radius_m: 15.0,
            elevation_m: None,
            source: LocationSource::GpsRaw,
        },
        reported_monotonic_ms: 1200,
        previously_declined_responders: vec![],
    };

    let alice_medic = ResponderSnapshot {
        responder_pubkey: "1111111111111111111111111111111111111111111111111111111111111111".into(),
        availability_status: AvailabilityStatus::Available,
        last_heartbeat_monotonic_ms: 95000,
        capabilities: vec![
            ResponderCapability {
                tag: "FIRST_AID".into(),
                evidence_level: CapabilityEvidenceLevel::CryptographicCredential,
                credential_issuer: Some("NationalRedCross".into()),
            },
            ResponderCapability {
                tag: "MEDIC_ADVANCED".into(),
                evidence_level: CapabilityEvidenceLevel::CryptographicCredential,
                credential_issuer: Some("TraumaBoard".into()),
            },
        ],
        equipment: vec!["TRAUMA_KIT".into()],
        location: LocationEstimate {
            latitude: 28.6140,
            longitude: 77.2091,
            uncertainty_radius_m: 5.0,
            elevation_m: None,
            source: LocationSource::GpsRaw,
        },
    };

    let bob_volunteer = ResponderSnapshot {
        responder_pubkey: "2222222222222222222222222222222222222222222222222222222222222222".into(),
        availability_status: AvailabilityStatus::Available,
        last_heartbeat_monotonic_ms: 96000,
        capabilities: vec![
            ResponderCapability {
                tag: "FIRST_AID".into(),
                evidence_level: CapabilityEvidenceLevel::PeerWitnessed,
                credential_issuer: None,
            },
        ],
        equipment: vec![],
        location: LocationEstimate {
            latitude: 28.6138,
            longitude: 77.2089,
            uncertainty_radius_m: 10.0,
            elevation_m: None,
            source: LocationSource::GpsRaw,
        },
    };

    let context = LocalContext {
        evaluation_monotonic_ms: 100000,
        heartbeat_timeout_ms: 120000,
        visible_competing_incidents: vec![incident_critical.clone()],
    };

    // When evaluating minor incident: Alice should be reserved for the critical incident!
    let minor_result = rank_candidates(&incident_minor, &[alice_medic.clone(), bob_volunteer.clone()], &context);
    assert_eq!(minor_result.ranked_candidates.len(), 1);
    assert_eq!(minor_result.ranked_candidates[0].responder_pubkey, bob_volunteer.responder_pubkey);
    assert!(minor_result.excluded_candidates.iter().any(|ex| {
        ex.responder_pubkey == alice_medic.responder_pubkey
            && ex.exclusion_reason == ExclusionReason::ReservedForHigherUrgency
    }));

    // When evaluating critical incident: Alice should be candidate #1!
    let crit_context = LocalContext {
        evaluation_monotonic_ms: 100000,
        heartbeat_timeout_ms: 120000,
        visible_competing_incidents: vec![incident_minor.clone()],
    };
    let crit_result = rank_candidates(&incident_critical, &[alice_medic.clone(), bob_volunteer.clone()], &crit_context);
    assert_eq!(crit_result.ranked_candidates.len(), 1);
    assert_eq!(crit_result.ranked_candidates[0].responder_pubkey, alice_medic.responder_pubkey);
    assert_eq!(crit_result.ranked_candidates[0].rank, 1);
}

#[test]
fn test_stale_availability_excluded() {
    let incident = IncidentSnapshot {
        incident_id: "33333333-cccc-4333-8333-333333333333".into(),
        raw_text: "Need evacuation".into(),
        urgency_claim: UrgencyClaim::Medium,
        required_capabilities: vec!["FIRST_AID".into()],
        required_equipment: vec![],
        location: LocationEstimate {
            latitude: 28.6139,
            longitude: 77.2090,
            uncertainty_radius_m: 10.0,
            elevation_m: None,
            source: LocationSource::GpsRaw,
        },
        reported_monotonic_ms: 1000,
        previously_declined_responders: vec![],
    };

    let stale_responder = ResponderSnapshot {
        responder_pubkey: "3333333333333333333333333333333333333333333333333333333333333333".into(),
        availability_status: AvailabilityStatus::Available,
        last_heartbeat_monotonic_ms: 10000, // 900 seconds ago!
        capabilities: vec![
            ResponderCapability {
                tag: "FIRST_AID".into(),
                evidence_level: CapabilityEvidenceLevel::PeerWitnessed,
                credential_issuer: None,
            },
        ],
        equipment: vec![],
        location: LocationEstimate {
            latitude: 28.6139,
            longitude: 77.2090,
            uncertainty_radius_m: 10.0,
            elevation_m: None,
            source: LocationSource::GpsRaw,
        },
    };

    let context = LocalContext {
        evaluation_monotonic_ms: 910000,
        heartbeat_timeout_ms: 120000, // 2 min timeout
        visible_competing_incidents: vec![],
    };

    let result = rank_candidates(&incident, &[stale_responder.clone()], &context);
    assert_eq!(result.ranked_candidates.len(), 0);
    assert_eq!(result.excluded_candidates.len(), 1);
    assert_eq!(result.excluded_candidates[0].exclusion_reason, ExclusionReason::StaleAvailability);
}

#[test]
fn test_previously_declined_reoffer_flow() {
    let incident = IncidentSnapshot {
        incident_id: "44444444-dddd-4444-8444-444444444444".into(),
        raw_text: "Rescue needed".into(),
        urgency_claim: UrgencyClaim::High,
        required_capabilities: vec!["FIRST_AID".into()],
        required_equipment: vec![],
        location: LocationEstimate {
            latitude: 28.6139,
            longitude: 77.2090,
            uncertainty_radius_m: 10.0,
            elevation_m: None,
            source: LocationSource::GpsRaw,
        },
        reported_monotonic_ms: 1000,
        previously_declined_responders: vec![
            "1111111111111111111111111111111111111111111111111111111111111111".into()
        ],
    };

    let declined_responder = ResponderSnapshot {
        responder_pubkey: "1111111111111111111111111111111111111111111111111111111111111111".into(),
        availability_status: AvailabilityStatus::Available,
        last_heartbeat_monotonic_ms: 95000,
        capabilities: vec![
            ResponderCapability {
                tag: "FIRST_AID".into(),
                evidence_level: CapabilityEvidenceLevel::PeerWitnessed,
                credential_issuer: None,
            },
        ],
        equipment: vec![],
        location: LocationEstimate {
            latitude: 28.6139,
            longitude: 77.2090,
            uncertainty_radius_m: 10.0,
            elevation_m: None,
            source: LocationSource::GpsRaw,
        },
    };

    let next_responder = ResponderSnapshot {
        responder_pubkey: "2222222222222222222222222222222222222222222222222222222222222222".into(),
        availability_status: AvailabilityStatus::Available,
        last_heartbeat_monotonic_ms: 96000,
        capabilities: vec![
            ResponderCapability {
                tag: "FIRST_AID".into(),
                evidence_level: CapabilityEvidenceLevel::PeerWitnessed,
                credential_issuer: None,
            },
        ],
        equipment: vec![],
        location: LocationEstimate {
            latitude: 28.6140,
            longitude: 77.2091,
            uncertainty_radius_m: 10.0,
            elevation_m: None,
            source: LocationSource::GpsRaw,
        },
    };

    let context = LocalContext {
        evaluation_monotonic_ms: 100000,
        heartbeat_timeout_ms: 120000,
        visible_competing_incidents: vec![],
    };

    let result = rank_candidates(&incident, &[declined_responder.clone(), next_responder.clone()], &context);
    assert_eq!(result.ranked_candidates.len(), 1);
    assert_eq!(result.ranked_candidates[0].responder_pubkey, next_responder.responder_pubkey);
    assert!(result.excluded_candidates.iter().any(|ex| {
        ex.responder_pubkey == declined_responder.responder_pubkey
            && ex.exclusion_reason == ExclusionReason::PreviouslyDeclined
    }));
}
