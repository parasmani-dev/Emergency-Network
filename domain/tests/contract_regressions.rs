use emergency_network_domain::*;

fn accepts(raw: &str) -> bool {
    validate_event_bytes(raw.as_bytes()).is_ok()
        && serde_json::from_str::<EventEnvelope>(raw)
            .is_ok_and(|e| validate_event_shape(&e).is_ok())
}

#[test]
fn all_shared_event_fixtures_execute_in_rust() {
    for (category, expected) in [("valid", true), ("invalid", false)] {
        let path = std::path::Path::new(env!("CARGO_MANIFEST_DIR"))
            .join("../test-vectors")
            .join(category);
        for file in std::fs::read_dir(path).unwrap() {
            let file = file.unwrap().path();
            if file.extension().and_then(|e| e.to_str()) != Some("json") {
                continue;
            }
            let value: serde_json::Value =
                serde_json::from_str(&std::fs::read_to_string(&file).unwrap()).unwrap();
            let compact = serde_json::to_string(&value).unwrap();
            assert_eq!(accepts(&compact), expected, "fixture {}", file.display());
        }
    }
}

#[test]
fn sequence_decimal_conversion_is_exact() {
    let raw = include_str!("../../test-vectors/valid/valid_accept.json");
    let value: serde_json::Value = serde_json::from_str(raw).unwrap();
    for (lexeme, expected) in [
        ("1.0", true),
        ("1e0", true),
        ("10e-1", true),
        ("1.00000000000000000001", false),
        ("9223372036854775807.0", true),
        ("9223372036854775808.0", false),
        ("18446744073709551616", false),
    ] {
        let mut sample = value.clone();
        sample["sequence_num"] = "SEQUENCE_PROBE".into();
        let sample = serde_json::to_string(&sample)
            .unwrap()
            .replace("\"SEQUENCE_PROBE\"", lexeme);
        assert_eq!(accepts(&sample), expected, "sequence {lexeme}");
    }
}

#[test]
fn nested_unknown_fields_are_rejected() {
    let mut value: serde_json::Value = serde_json::from_str(include_str!(
        "../../test-vectors/valid/valid_incident_report.json"
    ))
    .unwrap();
    for field in ["time_record", "payload"] {
        let mut sample = value.clone();
        sample[field]["unexpected"] = true.into();
        assert!(!accepts(&serde_json::to_string(&sample).unwrap()));
    }
    value["time_record"]["uncertainty_ms"] = serde_json::Value::Null;
    value["time_record"]["approx_epoch_ms"] = serde_json::Value::Null;
    assert!(accepts(&serde_json::to_string(&value).unwrap()));
}
