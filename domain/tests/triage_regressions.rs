use emergency_network_domain::*;

fn location() -> LocationEstimate {
    LocationEstimate {
        latitude: 28.6,
        longitude: 77.2,
        uncertainty_radius_m: 10.0,
        elevation_m: None,
        source: LocationSource::GpsRaw,
    }
}

fn incident(id: &str, urgency: UrgencyClaim, requirements: &[&str]) -> IncidentSnapshot {
    IncidentSnapshot {
        incident_id: id.into(),
        raw_text: "synthetic QA incident".into(),
        urgency_claim: urgency,
        required_capabilities: requirements.iter().map(|s| (*s).into()).collect(),
        required_equipment: vec![],
        location: location(),
        reported_monotonic_ms: 9900,
        previously_declined_responders: vec![],
    }
}

fn medic() -> ResponderSnapshot {
    ResponderSnapshot {
        responder_pubkey: "medic-one".into(),
        availability_status: AvailabilityStatus::Available,
        last_heartbeat_monotonic_ms: 9900,
        capabilities: vec![ResponderCapability {
            tag: "MEDICAL".into(),
            evidence_level: CapabilityEvidenceLevel::PeerWitnessed,
            credential_issuer: None,
        }],
        equipment: vec![],
        location: location(),
    }
}

fn context() -> LocalContext {
    LocalContext {
        evaluation_monotonic_ms: 10_000,
        heartbeat_timeout_ms: 1000,
        visible_competing_incidents: vec![incident(
            "critical",
            UrgencyClaim::Critical,
            &["MEDICAL"],
        )],
    }
}

fn assert_reserved(result: MatchingResult) {
    assert!(
        !result
            .ranked_candidates
            .iter()
            .any(|c| c.responder_pubkey == "medic-one"),
        "sole fresh medic was proposed for low urgency despite a critical competing incident"
    );
    assert!(result
        .excluded_candidates
        .iter()
        .any(|c| c.responder_pubkey == "medic-one"
            && c.exclusion_reason == ExclusionReason::ReservedForHigherUrgency));
}

#[test]
fn control_sole_medic_is_reserved() {
    assert_reserved(rank_candidates(
        &incident("minor", UrgencyClaim::Low, &[]),
        &[medic()],
        &context(),
    ));
}

#[test]
fn stale_other_medics_do_not_remove_scarcity_protection() {
    let mut pool = vec![medic()];
    for i in 0..2 {
        let mut stale = medic();
        stale.responder_pubkey = format!("stale-{i}");
        stale.last_heartbeat_monotonic_ms = 0;
        pool.push(stale);
    }
    assert_reserved(rank_candidates(
        &incident("minor", UrgencyClaim::Low, &[]),
        &pool,
        &context(),
    ));
}

#[test]
fn repeated_capability_tags_do_not_create_extra_medics() {
    let mut one = medic();
    one.capabilities = vec![one.capabilities[0].clone(); 3];
    assert_reserved(rank_candidates(
        &incident("minor", UrgencyClaim::Low, &[]),
        &[one],
        &context(),
    ));
}

#[test]
fn duplicate_snapshots_do_not_create_extra_medics() {
    assert_reserved(rank_candidates(
        &incident("minor", UrgencyClaim::Low, &[]),
        &vec![medic(); 3],
        &context(),
    ));
}

#[test]
fn duplicate_evidence_does_not_increase_candidate_score() {
    let mut local = context();
    local.visible_competing_incidents.clear();
    let target = incident("medical", UrgencyClaim::High, &["MEDICAL"]);
    let one = medic();
    let mut duplicated = one.clone();
    duplicated.capabilities = vec![one.capabilities[0].clone(); 20];
    let original = rank_candidates(&target, &[one], &local);
    let repeated = rank_candidates(&target, &[duplicated], &local);
    assert_eq!(
        original.ranked_candidates[0].suitability_score,
        repeated.ranked_candidates[0].suitability_score
    );
}

#[test]
fn one_identity_is_proposed_once() {
    let mut local = context();
    local.visible_competing_incidents.clear();
    let output = rank_candidates(
        &incident("medical", UrgencyClaim::High, &["MEDICAL"]),
        &vec![medic(); 3],
        &local,
    );
    assert_eq!(
        output.ranked_candidates.len(),
        1,
        "replayed snapshots yielded repeated proposals"
    );
}

#[test]
fn control_stale_responder_is_excluded() {
    let mut stale = medic();
    stale.last_heartbeat_monotonic_ms = 0;
    let mut local = context();
    local.visible_competing_incidents.clear();
    let output = rank_candidates(
        &incident("medical", UrgencyClaim::High, &["MEDICAL"]),
        &[stale],
        &local,
    );
    assert!(output.ranked_candidates.is_empty());
    assert_eq!(
        output.excluded_candidates[0].exclusion_reason,
        ExclusionReason::StaleAvailability
    );
}

#[test]
fn conflicting_same_time_snapshots_fail_closed_in_both_orders() {
    let one = medic();
    let mut conflicting = one.clone();
    conflicting.availability_status = AvailabilityStatus::Busy;
    let mut local = context();
    local.visible_competing_incidents.clear();
    for pool in [
        vec![one.clone(), conflicting.clone()],
        vec![conflicting, one],
    ] {
        let output = rank_candidates(&incident("minor", UrgencyClaim::Low, &[]), &pool, &local);
        assert!(output.ranked_candidates.is_empty());
        assert_eq!(output.excluded_candidates.len(), 1);
        assert_eq!(
            output.excluded_candidates[0].exclusion_reason,
            ExclusionReason::StatusUnknown
        );
    }
}

#[test]
fn newer_local_snapshot_wins_independent_of_input_order() {
    let old = medic();
    let mut new = old.clone();
    new.last_heartbeat_monotonic_ms = 9950;
    new.availability_status = AvailabilityStatus::Busy;
    for pool in [vec![old.clone(), new.clone()], vec![new, old]] {
        let output = rank_candidates(
            &incident("minor", UrgencyClaim::Low, &[]),
            &pool,
            &context(),
        );
        assert!(output.ranked_candidates.is_empty());
        assert_eq!(
            output.excluded_candidates[0].exclusion_reason,
            ExclusionReason::StatusBusy
        );
    }
}
