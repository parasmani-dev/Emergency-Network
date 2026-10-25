#!/usr/bin/env python3
"""
Test vector validation runner for Emergency Network protocol (v0.1.0).
Validates schema compliance, rejection rules, and scenario invariants.
"""

import sys
import os
import json
import jsonschema

def load_json(path):
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)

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

    # 1. Check valid test vectors
    print("\n--- Valid Test Vectors ---")
    valid_files = sorted([f for f in os.listdir(valid_dir) if f.endswith(".json")])
    for f in valid_files:
        total_checks += 1
        path = os.path.join(valid_dir, f)
        data = load_json(path)
        errors = list(validator.iter_errors(data))
        if not errors:
            passed_checks += 1
            print(f" [PASS] valid/{f}")
        else:
            failures.append((f"valid/{f}", [e.message for e in errors]))
            print(f" [FAIL] valid/{f}: {[e.message for e in errors]}")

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

    # 3. Check scenario files
    print("\n--- Scenario Test Vectors ---")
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
            print(f" [PASS] scenarios/{f} ({len(events)} events valid)")
        else:
            failures.append((f"scenarios/{f}", scenario_errors))
            print(f" [FAIL] scenarios/{f}: {scenario_errors}")

    print("\n==========================================")
    print(f"Summary: {passed_checks}/{total_checks} checks passed.")
    print("==========================================")

    if failures:
        print("\nFailures:")
        for name, err in failures:
            print(f" - {name}: {err}")
        sys.exit(1)
    else:
        print("All schema and test-vector checks PASSED successfully.")
        sys.exit(0)

if __name__ == "__main__":
    run_tests()
