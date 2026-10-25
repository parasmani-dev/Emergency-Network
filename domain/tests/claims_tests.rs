use emergency_network_domain::*;

#[test]
fn test_negation_parsing_no_boat() {
    let text = "Ground floor flooded, urgent help, no boat available.";
    let res = interpret_claim_text(text);

    // Flood should be affirmed
    let flood_claim = res.extracted_claims.iter().find(|c| c.tag == "FLOOD_WATER");
    assert!(flood_claim.is_some());
    assert_eq!(flood_claim.unwrap().negation_status, NegationStatus::Affirmed);

    // Boat should be NEGATED!
    let boat_claim = res.extracted_claims.iter().find(|c| c.tag == "BOAT_TRANSPORT");
    assert!(boat_claim.is_some());
    assert_eq!(boat_claim.unwrap().negation_status, NegationStatus::Negated);
}

#[test]
fn test_code_mixed_hinglish_negation() {
    let text = "Dad diabetic hai, paani bahut hai par boat nahi hai.";
    let res = interpret_claim_text(text);

    // Water/flood affirmed
    let water_claim = res.extracted_claims.iter().find(|c| c.tag == "FLOOD_WATER");
    assert!(water_claim.is_some());
    assert_eq!(water_claim.unwrap().negation_status, NegationStatus::Affirmed);

    // Boat negated due to "nahi"
    let boat_claim = res.extracted_claims.iter().find(|c| c.tag == "BOAT_TRANSPORT");
    assert!(boat_claim.is_some());
    assert_eq!(boat_claim.unwrap().negation_status, NegationStatus::Negated);
}

#[test]
fn test_procedure_claim_triggers_human_confirmation() {
    let text = "Volunteer claims can do emergency dialysis here.";
    let res = interpret_claim_text(text);

    let dialysis = res.extracted_claims.iter().find(|c| c.tag == "DIALYSIS_PROCEDURE");
    assert!(dialysis.is_some());
    // Invariant: procedure claim cannot automatically certify credential; requires human confirmation!
    assert!(res.requires_human_confirmation);
}

#[test]
fn test_ambiguous_phrase_requires_confirmation() {
    let text = "Something is leaking and making strange noise upstairs.";
    let res = interpret_claim_text(text);
    assert!(res.requires_human_confirmation);
}

#[test]
fn test_grounded_explanation_generation() {
    let incident = IncidentSnapshot {
        incident_id: "12345678-aaaa-4123-8123-123456789abc".into(),
        raw_text: "Need oxygen tank for patient".into(),
        urgency_claim: UrgencyClaim::High,
        required_capabilities: vec!["OXYGEN_SUPPLY".into()],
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

    let candidate = CandidateProposal {
        responder_pubkey: "1111111111111111111111111111111111111111111111111111111111111111".into(),
        rank: 1,
        suitability_score: 95.0,
        match_reasons: vec!["Self-claimed capability 'OXYGEN_SUPPLY'".into(), "Estimated distance: 150m".into()],
        evidence_level: CapabilityEvidenceLevel::SelfClaimed,
        opportunity_cost_notes: None,
        disclaimers: vec!["LOCAL_RANKING: Based on local observations.".into()],
    };

    let explanation = generate_grounded_explanation(&candidate, &incident, None);

    assert!(explanation.decline_option_explicit);
    assert!(explanation.one_line_summary.contains("HIGH"));
    assert!(explanation.one_line_summary.contains("Accept or Decline"));
    assert!(explanation.known_limitations.iter().any(|lim| lim.contains("Self-claimed")));
}
