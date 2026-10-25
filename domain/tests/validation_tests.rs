use emergency_network_domain::*;

#[test]
fn test_valid_incident_report_shape() {
    let raw_json = include_str!("../../test-vectors/valid/valid_incident_report.json");
    let envelope: EventEnvelope = serde_json::from_str(raw_json).expect("Deserialization failed");
    let result = validate_event_shape(&envelope);
    assert!(result.is_ok(), "Validation should succeed for valid incident report: {:?}", result);
}

#[test]
fn test_valid_accept_shape_with_human_flag() {
    let raw_json = include_str!("../../test-vectors/valid/valid_accept.json");
    let envelope: EventEnvelope = serde_json::from_str(raw_json).expect("Deserialization failed");
    let result = validate_event_shape(&envelope);
    assert!(result.is_ok(), "Validation should succeed for valid accept: {:?}", result);
}

#[test]
fn test_reject_accept_missing_human_flag() {
    let raw_json = include_str!("../../test-vectors/invalid/invalid_accept_missing_human_flag.json");
    let envelope: EventEnvelope = serde_json::from_str(raw_json).expect("Deserialization failed");
    let result = validate_event_shape(&envelope);
    assert_eq!(result, Err(ValidationError::MissingHumanAcceptance));
}

#[test]
fn test_reject_oversized_raw_text() {
    let raw_json = include_str!("../../test-vectors/invalid/invalid_oversized_raw_text.json");
    let envelope: EventEnvelope = serde_json::from_str(raw_json).expect("Deserialization failed");
    let result = validate_event_shape(&envelope);
    assert!(matches!(result, Err(ValidationError::RawTextLength(_))));
}

#[test]
fn test_reject_ttl_exceeded() {
    let raw_json = include_str!("../../test-vectors/invalid/invalid_ttl_exceeds_max.json");
    let envelope: EventEnvelope = serde_json::from_str(raw_json).expect("Deserialization failed");
    let result = validate_event_shape(&envelope);
    assert_eq!(result, Err(ValidationError::TtlExceeded(8)));
}

#[test]
fn test_arrival_protection_invariant() {
    assert_eq!(
        evaluate_cancellation_permission(EventType::Arrived),
        CancellationDecision::RejectedArrivalProtected
    );
    assert_eq!(
        evaluate_cancellation_permission(EventType::Engaged),
        CancellationDecision::RejectedArrivalProtected
    );
    assert_eq!(
        evaluate_cancellation_permission(EventType::EnRoute),
        CancellationDecision::PermittedDirectly
    );
}

#[test]
fn test_silence_means_unknown_invariant() {
    assert_eq!(
        interpret_peer_silence(3600000),
        SilenceInterpretation::StatusUnknown
    );
}

#[test]
fn test_no_auto_merging_invariant() {
    let loc_a = LocationEstimate {
        latitude: 28.6139,
        longitude: 77.2090,
        uncertainty_radius_m: 10.0,
        elevation_m: None,
        source: LocationSource::GpsRaw,
    };
    let loc_b = LocationEstimate {
        latitude: 28.6139,
        longitude: 77.2090,
        uncertainty_radius_m: 10.0,
        elevation_m: None,
        source: LocationSource::GpsRaw,
    };
    assert_eq!(
        evaluate_duplicate_handling(&loc_a, &loc_b, 0.99),
        DuplicateResolution::LinkAsSuspectedDuplicate
    );
}
