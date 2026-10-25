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
fn test_valid_handover_shape_with_accept_ref() {
    let raw_json = include_str!("../../test-vectors/valid/valid_handover.json");
    let envelope: EventEnvelope = serde_json::from_str(raw_json).expect("Deserialization failed");
    let result = validate_event_shape(&envelope);
    assert!(result.is_ok(), "Validation should succeed for valid handover: {:?}", result);
}

#[test]
fn test_reject_version_9_9_9() {
    let raw_json = include_str!("../../test-vectors/invalid/invalid_version_9_9_9.json");
    let envelope: EventEnvelope = serde_json::from_str(raw_json).expect("Deserialization failed");
    let result = validate_event_shape(&envelope);
    assert!(
        matches!(result, Err(ValidationError::IncompatibleVersion { ref got, .. }) if got == "9.9.9"),
        "Should reject version 9.9.9: {:?}",
        result
    );
}

#[test]
fn test_reject_sequence_num_exceeded() {
    let raw_json = include_str!("../../test-vectors/invalid/invalid_sequence_num_exceeded.json");
    let envelope: EventEnvelope = serde_json::from_str(raw_json).expect("Deserialization failed");
    let result = validate_event_shape(&envelope);
    assert!(
        matches!(result, Err(ValidationError::SequenceNumberExceeded(9223372036854775808))),
        "Should reject sequence_num 2^63: {:?}",
        result
    );
}

#[test]
fn test_reject_handover_missing_accept_ref() {
    let raw_json = include_str!("../../test-vectors/invalid/invalid_handover_missing_accept_ref.json");
    let envelope: Result<EventEnvelope, _> = serde_json::from_str(raw_json);
    if let Ok(env) = envelope {
        let result = validate_event_shape(&env);
        assert!(result.is_err(), "Should reject handover missing accept reference");
    } else {
        // Deserialization error because new_responder_accept_event_id is required
        assert!(envelope.is_err(), "Missing new_responder_accept_event_id rejected during deserialization");
    }
}

#[test]
fn test_byte_ceiling_validation() {
    // 1. Below ceiling (1024 bytes) -> OK
    let bytes_small = vec![b'a'; 1024];
    assert!(validate_event_bytes(&bytes_small).is_ok());

    // 2. Exactly at ceiling (MAX_ENVELOPE_BYTES = 2048) -> OK
    let bytes_limit = vec![b'b'; MAX_ENVELOPE_BYTES];
    assert!(validate_event_bytes(&bytes_limit).is_ok());

    // 3. One byte over ceiling (2049) -> Rejected
    let bytes_oversized = vec![b'c'; MAX_ENVELOPE_BYTES + 1];
    let err = validate_event_bytes(&bytes_oversized);
    assert_eq!(
        err,
        Err(ValidationError::OversizedEnvelope {
            actual: 2049,
            max: MAX_ENVELOPE_BYTES,
        })
    );
}

#[test]
fn test_multilingual_bytes_hindi_text() {
    let hindi_text = "मदद चाहिए, बाढ़ का पानी घर में आ गया है और नाव नहीं है।";
    assert!(hindi_text.chars().count() <= MAX_RAW_TEXT_CHARS);
    let hindi_bytes = hindi_text.as_bytes();
    assert!(hindi_bytes.len() > hindi_text.chars().count()); // Multi-byte UTF-8
    assert!(hindi_bytes.len() < MAX_PAYLOAD_BYTES);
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
