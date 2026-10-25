use emergency_network_domain::{validate_event_bytes, validate_event_shape, EventEnvelope};
use std::io::{self, BufRead};

fn main() {
    for line in io::stdin().lock().lines() {
        let request: serde_json::Value = serde_json::from_str(&line.unwrap()).unwrap();
        let raw = request["raw"].as_str().unwrap();
        let result = validate_event_bytes(raw.as_bytes()).map_err(|e| format!("bytes: {e}"))
            .and_then(|_| serde_json::from_str::<EventEnvelope>(raw).map_err(|e| format!("decode: {e}")))
            .and_then(|event| validate_event_shape(&event).map_err(|e| format!("shape: {e}")));
        println!("{}", serde_json::json!({"name": request["name"], "accepted": result.is_ok(), "error": result.err()}));
    }
}
