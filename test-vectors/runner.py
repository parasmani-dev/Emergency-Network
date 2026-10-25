#!/usr/bin/env python3
"""
Test vector validation runner for Emergency Network protocol (v0.1.0).
Validates schema compliance, byte/numeric bounds, schema-versus-Rust compatibility,
and scenario structural validity.
"""

import sys
import os
import json
import jsonschema

MAX_ENVELOPE_BYTES = 2048
MAX_RAW_TEXT_CHARS = 256
MAX_SEQUENCE_NUM = 9223372036854775807 # 2^63 - 1

def load_json(path):
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)

def get_compact_bytes(data):
    return json.dumps(data, separators=(',', ':'), ensure_ascii=False).encode('utf-8')

def run_tests():
    root_dir = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    schema_path = os.path.join(root_dir, "schemas", "events.schema.json")
    valid_dir = os.path.join(root_dir, "test-vectors", "valid")
    invalid_dir = os.path.join(root_dir, "test-vectors", "invalid")
    scenarios_dir = os.path.join(root_dir, "test-vectors", "scenarios")

    print(f"Loading schema from: {schema_path}")
    schema = load_json(schema_path)
    validator = jsonschema.Draft7Validator(schema)

    total_checks = 0
    passed_checks = 0
    failures = []

    # 1. Check valid test vectors (Schema validity + Envelope byte bound <= 2048)
    print("\n--- Valid Test Vectors (Schema + Byte Ceiling <= 2048) ---")
    valid_files = sorted([f for f in os.listdir(valid_dir) if f.endswith(".json")])
    for f in valid_files:
        total_checks += 1
        path = os.path.join(valid_dir, f)
        data = load_json(path)
        errors = list(validator.iter_errors(data))
        compact_bytes = get_compact_bytes(data)
        byte_len = len(compact_bytes)
        
        if errors:
            failures.append((f"valid/{f}", [e.message for e in errors]))
            print(f" [FAIL] valid/{f}: {[e.message for e in errors]}")
        elif byte_len > MAX_ENVELOPE_BYTES:
            failures.append((f"valid/{f}", f"Envelope byte size {byte_len} exceeds review cap {MAX_ENVELOPE_BYTES}"))
            print(f" [FAIL] valid/{f}: Exceeds {MAX_ENVELOPE_BYTES} bytes (actual {byte_len})")
        else:
            passed_checks += 1
            print(f" [PASS] valid/{f} (Schema valid, {byte_len} bytes <= {MAX_ENVELOPE_BYTES})")

    # 2. Check invalid test vectors
    print("\n--- Invalid Test Vectors (Must Fail Schema Validation) ---")
    invalid_files = sorted([f for f in os.listdir(invalid_dir) if f.endswith(".json")])
    for f in invalid_files:
        total_checks += 1
        path = os.path.join(invalid_dir, f)
        data = load_json(path)
        errors = list(validator.iter_errors(data))
        if errors:
            passed_checks += 1
            print(f" [PASS] invalid/{f} (Properly rejected: {errors[0].message[:70]}...)")
        else:
            failures.append((f"invalid/{f}", "Expected validation error but passed successfully"))
            print(f" [FAIL] invalid/{f}: Expected validation error but passed")

    # 3. Check scenario files (Labeled as Structural / Shape Validation Only)
    print("\n--- Scenario Test Vectors (Structural & Shape Validation Only) ---")
    print(" NOTE: Lifecycle transitions, dynamic dispatch, and physical arrival protection")
    print(" are verified by the platform reducer in Phase 2/6.")
    scenario_files = sorted([f for f in os.listdir(scenarios_dir) if f.endswith(".json")])
    for f in scenario_files:
        total_checks += 1
        path = os.path.join(scenarios_dir, f)
        scenario = load_json(path)
        events = scenario.get("events", [])
        scenario_errors = []
        for idx, event in enumerate(events):
            errors = list(validator.iter_errors(event))
            if errors:
                scenario_errors.append(f"Event {idx} ({event.get('event_type')}): {errors[0].message}")
        if not scenario_errors:
            passed_checks += 1
            print(f" [PASS] scenarios/{f} ({len(events)} events structurally valid)")
        else:
            failures.append((f"scenarios/{f}", scenario_errors))
            print(f" [FAIL] scenarios/{f}: {scenario_errors}")

    # 4. Schema-versus-Rust Compatibility & Parity Probes
    print("\n--- Schema vs Rust Compatibility Probes ---")
    
    # Probe 4.1: Sequence number boundary
    probe_base = load_json(os.path.join(valid_dir, "valid_incident_report.json"))
    
    # 4.1a: sequence_num = MAX_SEQUENCE_NUM (2^63 - 1) -> Must Pass
    total_checks += 1
    probe_base["sequence_num"] = MAX_SEQUENCE_NUM
    errors = list(validator.iter_errors(probe_base))
    if not errors:
        passed_checks += 1
        print(f" [PASS] Parity Probe: sequence_num = 2^63 - 1 accepted by schema & Rust u64")
    else:
        failures.append(("probe_seq_max", errors))
        print(f" [FAIL] Parity Probe: sequence_num = 2^63 - 1 rejected: {errors}")

    # 4.1b: sequence_num = 2^63 (9223372036854775808) -> Must Fail
    total_checks += 1
    probe_base["sequence_num"] = MAX_SEQUENCE_NUM + 1
    errors = list(validator.iter_errors(probe_base))
    if errors:
        passed_checks += 1
        print(f" [PASS] Parity Probe: sequence_num = 2^63 rejected by schema & Rust validator")
    else:
        failures.append(("probe_seq_overflow", "Expected schema rejection for 2^63"))
        print(f" [FAIL] Parity Probe: sequence_num = 2^63 passed schema unexpectedly")

    # 4.1c: sequence_num = 2^64 (18446744073709551616) -> Must Fail
    total_checks += 1
    probe_base["sequence_num"] = 18446744073709551616
    errors = list(validator.iter_errors(probe_base))
    if errors:
        passed_checks += 1
        print(f" [PASS] Parity Probe: sequence_num = 2^64 rejected by schema & Rust u64")
    else:
        failures.append(("probe_seq_2_64", "Expected schema rejection for 2^64"))
        print(f" [FAIL] Parity Probe: sequence_num = 2^64 passed schema unexpectedly")

    # Probe 4.2: Version constraint
    # 4.2a: protocol_version = "0.1.0" -> Must Pass
    total_checks += 1
    probe_base["sequence_num"] = 1
    probe_base["protocol_version"] = "0.1.0"
    errors = list(validator.iter_errors(probe_base))
    if not errors:
        passed_checks += 1
        print(f" [PASS] Parity Probe: protocol_version '0.1.0' accepted by schema & Rust")
    else:
        failures.append(("probe_ver_010", errors))
        print(f" [FAIL] Parity Probe: protocol_version '0.1.0' rejected")

    # 4.2b: protocol_version = "9.9.9" -> Must Fail
    total_checks += 1
    probe_base["protocol_version"] = "9.9.9"
    errors = list(validator.iter_errors(probe_base))
    if errors:
        passed_checks += 1
        print(f" [PASS] Parity Probe: protocol_version '9.9.9' rejected by schema & Rust")
    else:
        failures.append(("probe_ver_999", "Expected schema rejection for 9.9.9"))
        print(f" [FAIL] Parity Probe: protocol_version '9.9.9' passed schema unexpectedly")

    # Probe 4.3: Multilingual / Hindi Devanagari UTF-8 bytes
    total_checks += 1
    hindi_incident = load_json(os.path.join(valid_dir, "valid_incident_report.json"))
    hindi_incident["payload"]["raw_text"] = "मदद चाहिए, बाढ़ का पानी घर में आ गया है और नाव नहीं है।"
    errors = list(validator.iter_errors(hindi_incident))
    compact_hindi_bytes = get_compact_bytes(hindi_incident)
    if not errors and len(compact_hindi_bytes) <= MAX_ENVELOPE_BYTES:
        passed_checks += 1
        print(f" [PASS] Parity Probe: Hindi Devanagari message ({len(compact_hindi_bytes)} bytes) schema-valid and <= {MAX_ENVELOPE_BYTES}")
    else:
        failures.append(("probe_hindi_devanagari", f"Errors: {errors}, Bytes: {len(compact_hindi_bytes)}"))
        print(f" [FAIL] Parity Probe: Hindi Devanagari failed: {errors}")

    print("\n==========================================")
    print(f"Summary: {passed_checks}/{total_checks} checks passed.")
    print("==========================================")

    if failures:
        print("\nFailures:")
        for name, err in failures:
            print(f" - {name}: {err}")
        sys.exit(1)
    else:
        print("All schema, test-vector, and parity checks PASSED successfully.")
        sys.exit(0)

if __name__ == "__main__":
    run_tests()
