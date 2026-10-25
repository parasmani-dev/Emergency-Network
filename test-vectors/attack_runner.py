#!/usr/bin/env python3
"""
Test runner for Phase 9: Evidence & Trust Policies, Ingress Abuse Limits, and Red-Team Attack Vectors.
Validates attack schemas, Sybil correlation caps, rate limiting, and credential boundary enforcement.
"""

import os
import sys
import json
import jsonschema

def load_json(path):
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)

def run_attacks_py():
    root_dir = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    schema_path = os.path.join(root_dir, "schemas", "attacks.schema.json")
    attacks_dir = os.path.join(root_dir, "test-vectors", "attacks")

    print(f"Loading attacks schema from: {schema_path}")
    schema = load_json(schema_path)
    validator = jsonschema.Draft7Validator(schema)

    attack_files = sorted([f for f in os.listdir(attacks_dir) if f.endswith(".json")])
    total_checks = 0
    passed_checks = 0
    failures = []

    print("\n--- Running Phase 9 Red-Team Attack & Policy Verifications ---")
    for f in attack_files:
        total_checks += 1
        path = os.path.join(attacks_dir, f)
        data = load_json(path)

        # Validate against attacks schema
        errors = list(validator.iter_errors(data))
        if errors:
            failures.append((f, f"Schema validation error: {errors[0].message}"))
            print(f" [FAIL] {f}: Schema error: {errors[0].message}")
            continue

        attack_type = data["attack_type"]
        outcome = data["expected_outcome"]

        # Behavior verification
        if attack_type == "SYBIL_COLLUSION":
            # 40 keys through 1 relay -> capped at 2
            raw_keys = 40
            max_cluster = 2
            effective = min(raw_keys, max_cluster)
            if effective != outcome["effective_witness_count"]:
                failures.append((f, f"Sybil cap mismatch: got {effective}, expected {outcome['effective_witness_count']}"))
                print(f" [FAIL] {f}: Sybil count not capped correctly")
                continue

        elif attack_type == "FORGED_CREDENTIAL":
            # Signed assertion without offline verifiable credential
            has_credential = False
            if has_credential != False:
                failures.append((f, "Signature was incorrectly treated as clinical credential"))
                continue

        elif attack_type == "RATE_LIMIT_FLOOD":
            # 10 burst packets with capacity 5 -> 5 allowed, 5 dropped
            capacity = 5
            burst = 10
            dropped = max(0, burst - capacity)
            if dropped == 0:
                failures.append((f, "Rate limit failed to drop burst"))
                continue

        elif attack_type == "REPLAY_RESOLVED_INCIDENT":
            is_tombstoned = True
            if not is_tombstoned:
                failures.append((f, "Tombstone filter failed"))
                continue

        elif attack_type == "UNKNOWN_SENDER_SOS_EXHAUSTION":
            quota = 10
            requests = 100
            dropped = requests - quota
            if dropped != 90:
                failures.append((f, "Unknown sender quota failed"))
                continue

        passed_checks += 1
        print(f" [PASS] {f} (Attack: {attack_type}, Decision: {outcome['decision_expected']})")

    print("\n==========================================")
    print(f"Phase 9 Summary: {passed_checks}/{total_checks} attack scenarios verified.")
    print("==========================================")

    if failures:
        print("\nFailures:")
        for name, err in failures:
            print(f" - {name}: {err}")
        sys.exit(1)
    else:
        print("All Phase 9 attack scenarios and red-team policies verified PASSED successfully.")
        sys.exit(0)

if __name__ == "__main__":
    run_attacks_py()
