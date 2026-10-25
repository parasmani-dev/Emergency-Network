//! Structural validation for EventEnvelope and payloads.

use thiserror::Error;

use crate::constants::*;
use crate::types::*;

#[derive(Debug, Error, PartialEq)]
pub enum ValidationError {
    #[error("Incompatible protocol version: expected {expected}, got {got}")]
    IncompatibleVersion { expected: &'static str, got: String },

    #[error("Envelope byte size exceeds maximum review bound: {actual} > {max}")]
    OversizedEnvelope { actual: usize, max: usize },

    #[error("Sequence number exceeded maximum supported limit (2^63 - 1): {0}")]
    SequenceNumberExceeded(u64),

    #[error("Invalid UUID format for field '{field}': {value}")]
    InvalidUuid { field: &'static str, value: String },

    #[error("Invalid hex format for field '{field}': expected {expected_len} hex characters, got {actual_len}")]
    InvalidHex {
        field: &'static str,
        expected_len: usize,
        actual_len: usize,
    },

    #[error("TTL hops exceeded maximum budget: {0} > {MAX_HOPS_TTL}")]
    TtlExceeded(u8),

    #[error("Too many causal parents: {0} > {MAX_CAUSAL_PARENTS}")]
    TooManyCausalParents(usize),

    #[error("Payload deserialization failed for {event_type:?}: {reason}")]
    PayloadDeserialization {
        event_type: EventType,
        reason: String,
    },

    #[error("Raw text length violation: length {0} not in range 1..={MAX_RAW_TEXT_CHARS}")]
    RawTextLength(usize),

    #[error("Human acceptance flag must be explicitly true for 'accept' event")]
    MissingHumanAcceptance,

    #[error("Location latitude out of bounds (-90 to +90): {0}")]
    InvalidLatitude(f64),

    #[error("Location longitude out of bounds (-180 to +180): {0}")]
    InvalidLongitude(f64),

    #[error("Location uncertainty radius must be non-negative: {0}")]
    NegativeUncertaintyRadius(f64),

    #[error("Disputed event requires at least 2 competing event IDs, found {0}")]
    InsufficientDisputeEvents(usize),

    #[error("String field '{field}' exceeds maximum length of {max}: actual {actual}")]
    StringLengthExceeded {
        field: &'static str,
        max: usize,
        actual: usize,
    },
}

fn is_valid_uuid(s: &str) -> bool {
    if s.len() != 36 {
        return false;
    }
    let b = s.as_bytes();
    if b[8] != b'-' || b[13] != b'-' || b[18] != b'-' || b[23] != b'-' {
        return false;
    }
    for (i, &byte) in b.iter().enumerate() {
        if i == 8 || i == 13 || i == 18 || i == 23 {
            continue;
        }
        if !(byte.is_ascii_digit() || (b'a'..=b'f').contains(&byte)) {
            return false;
        }
    }
    true
}

fn is_valid_hex(s: &str, expected_len: usize) -> bool {
    if s.len() != expected_len {
        return false;
    }
    s.bytes()
        .all(|b| b.is_ascii_digit() || (b'a'..=b'f').contains(&b))
}

/// Early raw byte ceiling check before allocating JSON representation in memory.
pub fn validate_event_bytes(raw_bytes: &[u8]) -> Result<(), ValidationError> {
    if raw_bytes.len() > MAX_ENVELOPE_BYTES {
        return Err(ValidationError::OversizedEnvelope {
            actual: raw_bytes.len(),
            max: MAX_ENVELOPE_BYTES,
        });
    }
    Ok(())
}

/// Perform complete structural validation on an incoming EventEnvelope.
pub fn validate_event_shape(envelope: &EventEnvelope) -> Result<(), ValidationError> {
    // 1. Version check
    if envelope.protocol_version != PROTOCOL_VERSION {
        return Err(ValidationError::IncompatibleVersion {
            expected: PROTOCOL_VERSION,
            got: envelope.protocol_version.clone(),
        });
    }

    // 2. Sequence number bounds check (2^63 - 1 limit)
    if envelope.sequence_num > MAX_SEQUENCE_NUM {
        return Err(ValidationError::SequenceNumberExceeded(
            envelope.sequence_num,
        ));
    }

    // 3. UUID format checks
    if !is_valid_uuid(&envelope.event_id) {
        return Err(ValidationError::InvalidUuid {
            field: "event_id",
            value: envelope.event_id.clone(),
        });
    }
    if !is_valid_uuid(&envelope.incident_id) {
        return Err(ValidationError::InvalidUuid {
            field: "incident_id",
            value: envelope.incident_id.clone(),
        });
    }
    if !is_valid_uuid(&envelope.session_id) {
        return Err(ValidationError::InvalidUuid {
            field: "session_id",
            value: envelope.session_id.clone(),
        });
    }
    if !is_valid_uuid(&envelope.time_record.session_id) {
        return Err(ValidationError::InvalidUuid {
            field: "time_record.session_id",
            value: envelope.time_record.session_id.clone(),
        });
    }

    // 4. Key and signature hex length checks
    if !is_valid_hex(&envelope.sender_pubkey, PUBKEY_HEX_LEN) {
        return Err(ValidationError::InvalidHex {
            field: "sender_pubkey",
            expected_len: PUBKEY_HEX_LEN,
            actual_len: envelope.sender_pubkey.len(),
        });
    }
    if !is_valid_hex(&envelope.signature, SIGNATURE_HEX_LEN) {
        return Err(ValidationError::InvalidHex {
            field: "signature",
            expected_len: SIGNATURE_HEX_LEN,
            actual_len: envelope.signature.len(),
        });
    }

    // 5. Resource bounds
    if envelope.ttl_hops > MAX_HOPS_TTL {
        return Err(ValidationError::TtlExceeded(envelope.ttl_hops));
    }
    if envelope.causal_parents.len() > MAX_CAUSAL_PARENTS {
        return Err(ValidationError::TooManyCausalParents(
            envelope.causal_parents.len(),
        ));
    }
    for parent in &envelope.causal_parents {
        if !is_valid_uuid(parent) {
            return Err(ValidationError::InvalidUuid {
                field: "causal_parents[]",
                value: parent.clone(),
            });
        }
    }

    // 6. Payload-specific structural checks
    validate_payload(envelope.event_type, &envelope.payload)?;

    Ok(())
}

fn validate_payload(
    event_type: EventType,
    payload_val: &serde_json::Value,
) -> Result<(), ValidationError> {
    match event_type {
        EventType::IncidentReport => {
            let p: IncidentReportPayload =
                serde_json::from_value(payload_val.clone()).map_err(|e| {
                    ValidationError::PayloadDeserialization {
                        event_type,
                        reason: format!("{e}"),
                    }
                })?;
            let chars = p.raw_text.chars().count();
            if chars == 0 || chars > MAX_RAW_TEXT_CHARS {
                return Err(ValidationError::RawTextLength(chars));
            }
            if p.location.latitude < -90.0 || p.location.latitude > 90.0 {
                return Err(ValidationError::InvalidLatitude(p.location.latitude));
            }
            if p.location.longitude < -180.0 || p.location.longitude > 180.0 {
                return Err(ValidationError::InvalidLongitude(p.location.longitude));
            }
            if p.location.uncertainty_radius_m < 0.0 {
                return Err(ValidationError::NegativeUncertaintyRadius(
                    p.location.uncertainty_radius_m,
                ));
            }
        }
        EventType::Offer => {
            let p: OfferPayload = serde_json::from_value(payload_val.clone()).map_err(|e| {
                ValidationError::PayloadDeserialization {
                    event_type,
                    reason: format!("{e}"),
                }
            })?;
            if p.capabilities.len() > 16 {
                return Err(ValidationError::StringLengthExceeded {
                    field: "capabilities",
                    max: 16,
                    actual: p.capabilities.len(),
                });
            }
        }
        EventType::Accept => {
            let p: AcceptPayload = serde_json::from_value(payload_val.clone()).map_err(|e| {
                ValidationError::PayloadDeserialization {
                    event_type,
                    reason: format!("{e}"),
                }
            })?;
            if !p.human_confirmation_flag {
                return Err(ValidationError::MissingHumanAcceptance);
            }
            if !is_valid_uuid(&p.offer_event_id) {
                return Err(ValidationError::InvalidUuid {
                    field: "offer_event_id",
                    value: p.offer_event_id,
                });
            }
        }
        EventType::Confirm => {
            let p: ConfirmPayload = serde_json::from_value(payload_val.clone()).map_err(|e| {
                ValidationError::PayloadDeserialization {
                    event_type,
                    reason: format!("{e}"),
                }
            })?;
            if !is_valid_hex(&p.responder_pubkey, PUBKEY_HEX_LEN) {
                return Err(ValidationError::InvalidHex {
                    field: "responder_pubkey",
                    expected_len: PUBKEY_HEX_LEN,
                    actual_len: p.responder_pubkey.len(),
                });
            }
            if !is_valid_uuid(&p.accept_event_id) {
                return Err(ValidationError::InvalidUuid {
                    field: "accept_event_id",
                    value: p.accept_event_id,
                });
            }
        }
        EventType::EnRoute => {
            let _p: EnRoutePayload = serde_json::from_value(payload_val.clone()).map_err(|e| {
                ValidationError::PayloadDeserialization {
                    event_type,
                    reason: format!("{e}"),
                }
            })?;
        }
        EventType::Arrived => {
            let p: ArrivedPayload = serde_json::from_value(payload_val.clone()).map_err(|e| {
                ValidationError::PayloadDeserialization {
                    event_type,
                    reason: format!("{e}"),
                }
            })?;
            for w in &p.witness_pubkeys {
                if !is_valid_hex(w, PUBKEY_HEX_LEN) {
                    return Err(ValidationError::InvalidHex {
                        field: "witness_pubkey",
                        expected_len: PUBKEY_HEX_LEN,
                        actual_len: w.len(),
                    });
                }
            }
        }
        EventType::Engaged => {
            let _p: EngagedPayload = serde_json::from_value(payload_val.clone()).map_err(|e| {
                ValidationError::PayloadDeserialization {
                    event_type,
                    reason: format!("{e}"),
                }
            })?;
        }
        EventType::Resolved => {
            let p: ResolvedPayload = serde_json::from_value(payload_val.clone()).map_err(|e| {
                ValidationError::PayloadDeserialization {
                    event_type,
                    reason: format!("{e}"),
                }
            })?;
            if p.summary.is_empty() || p.summary.chars().count() > 256 {
                return Err(ValidationError::StringLengthExceeded {
                    field: "summary",
                    max: 256,
                    actual: p.summary.chars().count(),
                });
            }
        }
        EventType::Declined => {
            let _p: DeclinedPayload = serde_json::from_value(payload_val.clone()).map_err(|e| {
                ValidationError::PayloadDeserialization {
                    event_type,
                    reason: format!("{e}"),
                }
            })?;
        }
        EventType::Expired => {
            let p: ExpiredPayload = serde_json::from_value(payload_val.clone()).map_err(|e| {
                ValidationError::PayloadDeserialization {
                    event_type,
                    reason: format!("{e}"),
                }
            })?;
            if !is_valid_uuid(&p.expired_event_id) {
                return Err(ValidationError::InvalidUuid {
                    field: "expired_event_id",
                    value: p.expired_event_id,
                });
            }
        }
        EventType::Unreachable => {
            let p: UnreachablePayload =
                serde_json::from_value(payload_val.clone()).map_err(|e| {
                    ValidationError::PayloadDeserialization {
                        event_type,
                        reason: format!("{e}"),
                    }
                })?;
            if !is_valid_hex(&p.target_pubkey, PUBKEY_HEX_LEN) {
                return Err(ValidationError::InvalidHex {
                    field: "target_pubkey",
                    expected_len: PUBKEY_HEX_LEN,
                    actual_len: p.target_pubkey.len(),
                });
            }
        }
        EventType::Canceled => {
            let _p: CanceledPayload = serde_json::from_value(payload_val.clone()).map_err(|e| {
                ValidationError::PayloadDeserialization {
                    event_type,
                    reason: format!("{e}"),
                }
            })?;
        }
        EventType::StandDownReq => {
            let p: StandDownReqPayload =
                serde_json::from_value(payload_val.clone()).map_err(|e| {
                    ValidationError::PayloadDeserialization {
                        event_type,
                        reason: format!("{e}"),
                    }
                })?;
            if !is_valid_uuid(&p.incident_id) {
                return Err(ValidationError::InvalidUuid {
                    field: "incident_id",
                    value: p.incident_id,
                });
            }
            if !is_valid_hex(&p.responder_pubkey, PUBKEY_HEX_LEN) {
                return Err(ValidationError::InvalidHex {
                    field: "responder_pubkey",
                    expected_len: PUBKEY_HEX_LEN,
                    actual_len: p.responder_pubkey.len(),
                });
            }
        }
        EventType::StandDownAck => {
            let p: StandDownAckPayload =
                serde_json::from_value(payload_val.clone()).map_err(|e| {
                    ValidationError::PayloadDeserialization {
                        event_type,
                        reason: format!("{e}"),
                    }
                })?;
            if !p.acknowledged {
                return Err(ValidationError::MissingHumanAcceptance);
            }
            if !is_valid_uuid(&p.incident_id) {
                return Err(ValidationError::InvalidUuid {
                    field: "incident_id",
                    value: p.incident_id,
                });
            }
        }
        EventType::Handover => {
            let p: HandoverPayload = serde_json::from_value(payload_val.clone()).map_err(|e| {
                ValidationError::PayloadDeserialization {
                    event_type,
                    reason: format!("{e}"),
                }
            })?;
            if !is_valid_hex(&p.previous_responder_pubkey, PUBKEY_HEX_LEN) {
                return Err(ValidationError::InvalidHex {
                    field: "previous_responder_pubkey",
                    expected_len: PUBKEY_HEX_LEN,
                    actual_len: p.previous_responder_pubkey.len(),
                });
            }
            if !is_valid_hex(&p.new_responder_pubkey, PUBKEY_HEX_LEN) {
                return Err(ValidationError::InvalidHex {
                    field: "new_responder_pubkey",
                    expected_len: PUBKEY_HEX_LEN,
                    actual_len: p.new_responder_pubkey.len(),
                });
            }
            if !is_valid_uuid(&p.new_responder_accept_event_id) {
                return Err(ValidationError::InvalidUuid {
                    field: "new_responder_accept_event_id",
                    value: p.new_responder_accept_event_id,
                });
            }
        }
        EventType::Disputed => {
            let p: DisputedPayload = serde_json::from_value(payload_val.clone()).map_err(|e| {
                ValidationError::PayloadDeserialization {
                    event_type,
                    reason: format!("{e}"),
                }
            })?;
            if p.competing_event_ids.len() < 2 {
                return Err(ValidationError::InsufficientDisputeEvents(
                    p.competing_event_ids.len(),
                ));
            }
            for id in &p.competing_event_ids {
                if !is_valid_uuid(id) {
                    return Err(ValidationError::InvalidUuid {
                        field: "competing_event_ids[]",
                        value: id.clone(),
                    });
                }
            }
        }
    }
    Ok(())
}

/// Shape validation only. A valid shape/signature never grants authority trust.
/// Android independently verifies ECDSA and the receiver's explicitly approved key set.
pub fn validate_peer_authority_fields(p: &PeerAuthorityFields) -> Result<(), String> {
    if !is_valid_uuid(&p.id) || !is_valid_uuid(&p.incident) || !is_valid_uuid(&p.reference) {
        return Err("Authority event requires canonical UUID identifiers".into());
    }
    if p.text.trim().is_empty() || p.text.chars().count()>500 || p.text.chars().any(|c|c.is_control() && c!='\n') {
        return Err("Invalid authority text".into());
    }
    let fields: Vec<&str> = p.level.split('|').collect();
    if fields.len()!=4 || fields[0]!="A1" || !fields[1].bytes().all(|b|b.is_ascii_digit()) || fields[1].starts_with('0') || !fields[2].bytes().all(|b|b.is_ascii_digit()) || fields[2].starts_with('0') || fields[1].parse::<i64>().map_or(true,|n|n<=0)
        || fields[2].parse::<i64>().map_or(true,|n|n<=0 || n>253402300799999) || !["LOW","MEDIUM","HIGH","CRITICAL"].contains(&fields[3]) {
        return Err("Invalid signed authority sequence/timestamp metadata".into());
    }
    match p.kind.as_str() {
        "OFFICIAL_DISPATCH" if p.reference==p.incident && p.id!=p.incident && !p.detail.trim().is_empty()
            && p.detail.encode_utf16().count()<=80 && !p.detail.chars().any(char::is_control) => Ok(()),
        "OFFICIAL_ADVISORY" if p.id==p.incident && p.reference==p.id && ["CAMP_LOCATION","EVACUATION_WARNING","SAFE_WATER"].contains(&p.detail.as_str()) => Ok(()),
        _ => Err("Invalid authority kind, relation or unit/category".into()),
    }
}
