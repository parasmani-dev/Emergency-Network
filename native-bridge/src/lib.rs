//! Bounded local Android JNI boundary. No radio, credentials or remote consensus.
use emergency_network_domain as domain;
use emergency_network_transport as transport;
use emergency_platform_core::{DurableStore, Limits, MessageStore};
use jni::{
    objects::{JClass, JString},
    sys::jstring,
    JNIEnv,
};
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use std::io::Read;
use std::path::Path;

const MAX_STATE_BYTES: usize = 131_072;
const MAX_INCIDENTS: usize = 50;

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
struct LocalIncident {
    id: String,
    raw_text: String,
    location_description: String,
    urgency: String,
    status: String,
    delivery_ack_received: bool,
    human_confirmed_consent: bool,
    arrival_protected: bool,
    assigned_responder_key: Option<String>,
    created_at_epoch_ms: i64,
    #[serde(default)]
    declined_locally: bool,
}

fn validate_state(value: &Value) -> Result<Vec<LocalIncident>, String> {
    let incidents: Vec<LocalIncident> =
        serde_json::from_value(value.clone()).map_err(|_| "Invalid local state format")?;
    if incidents.len() > MAX_INCIDENTS {
        return Err("Local incident capacity reached (50)".into());
    }
    let mut ids = std::collections::BTreeSet::new();
    for incident in &incidents {
        let valid_id = incident.id.len() == 36
            && incident.id.bytes().enumerate().all(|(i, b)| {
                if [8, 13, 18, 23].contains(&i) {
                    b == b'-'
                } else {
                    b.is_ascii_digit() || (b'a'..=b'f').contains(&b)
                }
            });
        if !valid_id
            || !ids.insert(&incident.id)
            || incident.raw_text.trim().is_empty()
            || incident.raw_text.chars().count() > 500
            || incident.location_description.chars().count() > 256
            || !["LOW", "MEDIUM", "HIGH", "CRITICAL"].contains(&incident.urgency.as_str())
        {
            return Err("Invalid or duplicate incident".into());
        }
        if incident.delivery_ack_received {
            return Err("Radio receipts are not supported by this local build".into());
        }
        if incident
            .assigned_responder_key
            .as_deref()
            .is_some_and(|k| k.trim().is_empty() || k.len() > 128)
        {
            return Err("Invalid responder label".into());
        }
        let assigned = incident
            .assigned_responder_key
            .as_deref()
            .is_some_and(|k| !k.is_empty() && k.len() <= 128);
        let valid = match incident.status.as_str() {
            "REPORTED" | "OFFERED" => {
                !incident.human_confirmed_consent && !assigned && !incident.arrival_protected
            }
            "ACCEPTED" | "EN_ROUTE" => {
                incident.human_confirmed_consent && assigned && !incident.arrival_protected
            }
            "ARRIVED" => incident.human_confirmed_consent && assigned && incident.arrival_protected,
            _ => false,
        };
        if !valid {
            return Err("Invalid local consent/arrival state".into());
        }
    }
    Ok(incidents)
}

fn limits() -> Limits {
    Limits {
        max_messages: 1,
        max_payload_bytes: MAX_STATE_BYTES,
        max_total_payload_bytes: MAX_STATE_BYTES,
    }
}

fn run(request: &str, directory: &Path) -> Result<Value, String> {
    if request.len() > MAX_STATE_BYTES {
        return Err("Native request exceeds byte budget".into());
    }
    let request: Value =
        serde_json::from_str(request).map_err(|_| "Invalid native request JSON")?;
    match request["op"].as_str() {
        Some("triage_evaluate") => {
            let input: domain::claims::triage::StartAssessmentInput = serde_json::from_value(request["assessment"].clone()).map_err(|_| "Invalid assessment")?;
            Ok(json!({"assessment":input.evaluate()}))
        }
        Some("triage_census") => {
            let records: Vec<domain::claims::triage::TriageRecord> = serde_json::from_value(request["records"].clone()).map_err(|_| "Invalid triage records")?;
            let census=domain::claims::triage::compute_census(&records)?;
            Ok(json!({"census":census}))
        }

        Some("analyze") => {
            let text = request["text"].as_str().ok_or("Missing incident text")?;
            if text.trim().is_empty() || text.chars().count() > 500 {
                return Err("Incident text must contain 1–500 characters".into());
            }
            Ok(json!({"analysis":domain::interpret_claim_text(text), "radioConnected":false}))
        }
        Some("load") => {
            let path = directory.join("incidents.journal");
            if !path.exists() {
                return Ok(json!({"incidents":[]}));
            }
            // Do not repair/truncate a corrupt snapshot into an apparently empty list.
            // Read a bounded copy and validate the core journal record without mutation.
            let mut bytes = Vec::new();
            std::fs::File::open(&path)
                .map_err(|_| "Cannot open local snapshot")?
                .take((MAX_STATE_BYTES + 30) as u64)
                .read_to_end(&mut bytes)
                .map_err(|_| "Cannot read local snapshot")?;
            if bytes.len() < 4
                || bytes.len() > MAX_STATE_BYTES + 29
                || u32::from_le_bytes(
                    bytes[..4]
                        .try_into()
                        .map_err(|_| "Invalid snapshot header")?,
                ) as usize
                    != bytes.len() - 4
            {
                return Err("Corrupt or oversized local snapshot; existing file preserved".into());
            }
            let (id, body) =
                emergency_platform_core::decode_test_frame(&bytes[4..], MAX_STATE_BYTES)
                    .map_err(|_| "Corrupt local snapshot; existing file preserved")?;
            if id != 0 {
                return Err("Unexpected snapshot record".into());
            }
            let value: Value =
                serde_json::from_slice(body).map_err(|_| "Corrupt local snapshot")?;
            validate_state(&value)?;
            Ok(json!({"incidents":value}))
        }
        Some("save") => {
            let incidents = validate_state(&request["incidents"])?;
            let body = serde_json::to_vec(&incidents).map_err(|_| "Cannot encode snapshot")?;
            if body.len() > MAX_STATE_BYTES {
                return Err("Snapshot exceeds byte budget".into());
            }
            // One-record replacement keeps storage bounded instead of accumulating
            // an unlimited history of sensitive snapshots. Same-directory rename
            // replaces the old file only after the complete new record is synced.
            let pending = directory.join("incidents.pending");
            if pending.exists() {
                std::fs::remove_file(&pending).map_err(|_| "Cannot recover pending snapshot")?;
            }
            {
                let mut store = DurableStore::open(&pending, limits())
                    .map_err(|e| format!("Cannot create snapshot: {e}"))?;
                store
                    .append(0, &body)
                    .map_err(|e| format!("Cannot persist snapshot: {e}"))?;
            }
            std::fs::rename(&pending, directory.join("incidents.journal"))
                .map_err(|_| "Cannot replace local snapshot")?;
            Ok(json!({"saved":true}))
        }
        Some("self_test") => {
            let bytes = include_bytes!("../../test-vectors/valid/valid_incident_report.json");
            let event: domain::EventEnvelope =
                serde_json::from_slice(bytes).map_err(|_| "Fixture decode failed")?;
            domain::validate_event_shape(&event).map_err(|_| "Domain self-check failed")?;
            let payload = serde_json::to_vec(&event).map_err(|_| "Fixture encoding failed")?;
            domain::validate_event_bytes(&payload).map_err(|_| "Event byte check failed")?;
            let frames = transport::fragment(&payload, [9; 16]).map_err(|_| "Framing failed")?;
            let mut receiver = transport::Reassembler::new(transport::Limits::default())
                .map_err(|_| "Receiver failed")?;
            let mut assembled = None;
            for frame in frames.iter().rev() {
                if let transport::Outcome::Complete(body) = receiver
                    .ingest(1, frame, 0)
                    .map_err(|_| "Reassembly failed")?
                {
                    assembled = Some(body);
                }
            }
            if assembled.as_deref() != Some(payload.as_slice()) {
                return Err("Transport mismatch".into());
            }
            let mut store = MessageStore::new(limits()).map_err(|_| "Storage init failed")?;
            store
                .insert(1, &payload)
                .map_err(|_| "Storage roundtrip failed")?;
            let fixture: Value = serde_json::from_str(include_str!(
                "../../test-vectors/matching/local_ranking_disclaimer.json"
            ))
            .map_err(|_| "Matching fixture failed")?;
            let incident = serde_json::from_value(fixture["target_incident"].clone())
                .map_err(|_| "Matching incident failed")?;
            let responders: Vec<domain::ResponderSnapshot> =
                serde_json::from_value(fixture["responders"].clone())
                    .map_err(|_| "Matching responders failed")?;
            let context = domain::LocalContext {
                evaluation_monotonic_ms: fixture["context"]["evaluation_monotonic_ms"]
                    .as_u64()
                    .ok_or("Matching clock missing")?,
                heartbeat_timeout_ms: fixture["context"]["heartbeat_timeout_ms"]
                    .as_u64()
                    .ok_or("Matching timeout missing")?,
                visible_competing_incidents: vec![],
            };
            let result = domain::rank_candidates(&incident, &responders, &context);
            if result.ranked_candidates.is_empty() {
                return Err("Matching self-check failed".into());
            }
            Ok(
                json!({"domain":true,"matching":true,"transport":true,"storage":store.get(1)==Some(payload.as_slice()),"radioConnected":false}),
            )
        }
        _ => Err("Unknown native operation".into()),
    }
}

pub fn dispatch(request: &str, directory: &Path) -> String {
    match std::panic::catch_unwind(|| run(request, directory)) {
        Ok(Ok(value)) => json!({"ok":true,"data":value}).to_string(),
        Ok(Err(error)) => json!({"ok":false,"error":error}).to_string(),
        Err(_) => json!({"ok":false,"error":"Native operation failed"}).to_string(),
    }
}

#[no_mangle]
pub extern "system" fn Java_org_emergencynetwork_app_nativecore_NativeCore_invoke(
    mut env: JNIEnv,
    _class: JClass,
    request: JString,
    directory: JString,
) -> jstring {
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let request: String = env.get_string(&request).map_err(|_| ())?.into();
        let directory: String = env.get_string(&directory).map_err(|_| ())?.into();
        let output = dispatch(&request, Path::new(&directory));
        env.new_string(output).map(|s| s.into_raw()).map_err(|_| ())
    }));
    match result {
        Ok(Ok(value)) => value,
        _ => {
            let _ = env.throw_new("java/lang/IllegalStateException", "Native bridge failed");
            std::ptr::null_mut()
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn triage_jni_dispatch_runs_domain_and_rejects_bad_input() {
        let input=json!({"age_group":"ADULT","can_walk":false,"spontaneous_breathing":false,"breathing_after_airway":null,"respiratory_rate_over_30":null,"radial_pulse_present":null,"obeys_commands":null,"trained_assessor":true});
        let result=ok(&json!({"op":"triage_evaluate","assessment":input}).to_string(),Path::new("."));
        assert_eq!(result["data"]["assessment"]["level"],"UNASSESSED");
        assert_eq!(ok(r#"{"op":"triage_census","records":[]}"#,Path::new("."))["data"]["census"]["total_casualties"],0);
        assert_eq!(ok(r#"{"op":"triage_evaluate","assessment":{"can_walk":true}}"#,Path::new("."))["ok"],false);
    }
    #[test]
    fn triage_census_native_boundary_deduplicates_signed_record_projection() {
        let record=json!({"id":"00000000-0000-0000-0000-000000000001","casualty_id":"00000000-0000-0000-0000-000000000001","parent":"","actor":"a".repeat(64),"wire":"T1|ADULT|Y|U|U|U|U|U|N|Y|1|1","level":"GREEN"});
        let result=ok(&json!({"op":"triage_census","records":[record.clone(),record]}).to_string(),Path::new("."));
        assert_eq!(result["data"]["census"]["total_casualties"],1);
        assert_eq!(result["data"]["census"]["green_minor"],1);
    }
    fn ok(request: &str, path: &Path) -> Value {
        serde_json::from_str(&dispatch(request, path)).unwrap()
    }
    #[test]
    fn integration_self_check_runs_real_components() {
        assert_eq!(ok(r#"{"op":"self_test"}"#, Path::new("."))["ok"], true);
    }
    #[test]
    fn empty_and_oversized_requests_are_rejected() {
        assert_eq!(
            ok(r#"{"op":"analyze","text":" "}"#, Path::new("."))["ok"],
            false
        );
        assert_eq!(
            ok(&"x".repeat(MAX_STATE_BYTES + 1), Path::new("."))["ok"],
            false
        );
    }
    #[test]
    fn hindi_and_hinglish_survive_native_boundary() {
        let response = ok(
            &json!({"op":"analyze","text":"मदद चाहिए, boat nahi hai"}).to_string(),
            Path::new("."),
        );
        assert_eq!(response["ok"], true);
        assert_eq!(
            response["data"]["analysis"]["raw_text"],
            "मदद चाहिए, boat nahi hai"
        );
    }
    #[test]
    fn unsafe_arrival_state_is_rejected() {
        let response = ok(
            r#"{"op":"save","incidents":[{"id":"12345678-1234-1234-1234-123456789abc","rawText":"help","locationDescription":"unknown","urgency":"HIGH","status":"ARRIVED","deliveryAckReceived":false,"humanConfirmedConsent":false,"arrivalProtected":true,"assignedResponderKey":null,"createdAtEpochMs":1}]}"#,
            Path::new("."),
        );
        assert_eq!(response["ok"], false);
    }
    #[test]
    fn snapshot_replacement_and_reopen_are_bounded() {
        let root = std::env::temp_dir().join(format!("emergency-native-{}", std::process::id()));
        std::fs::create_dir_all(&root).unwrap();
        for _ in 0..3 {
            assert_eq!(ok(r#"{"op":"save","incidents":[]}"#, &root)["ok"], true);
        }
        assert_eq!(
            ok(r#"{"op":"load"}"#, &root)["data"]["incidents"],
            json!([])
        );
        assert!(root.join("incidents.journal").metadata().unwrap().len() < 100);
        std::fs::remove_file(root.join("incidents.journal")).unwrap();
        std::fs::remove_dir(root).unwrap();
    }
    #[test]
    fn corrupt_snapshot_is_rejected_without_truncating_original() {
        let root = std::env::temp_dir().join(format!("emergency-corrupt-{}", std::process::id()));
        std::fs::create_dir_all(&root).unwrap();
        let path = root.join("incidents.journal");
        std::fs::write(&path, [1, 2, 3]).unwrap();
        assert_eq!(ok(r#"{"op":"load"}"#, &root)["ok"], false);
        assert_eq!(std::fs::read(&path).unwrap(), [1, 2, 3]);
        std::fs::remove_file(path).unwrap();
        std::fs::remove_dir(root).unwrap();
    }
}
