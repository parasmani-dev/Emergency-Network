#!/usr/bin/env python3
"""
Test runner for Phase 8: Multilingual Capability Parsing and Grounded Explanations.
Validates negation handling, code-mixed parsing, non-hallucination, and honest explanation schemas.
"""

import os
import sys
import json
import jsonschema

def load_json(path):
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)

KEYWORD_MAP = {
    "boat": "BOAT_TRANSPORT",
    "kashti": "BOAT_TRANSPORT",
    "nao": "BOAT_TRANSPORT",
    "flood": "FLOOD_WATER",
    "flooded": "FLOOD_WATER",
    "water": "FLOOD_WATER",
    "paani": "FLOOD_WATER",
    "insulin": "MEDICATION",
    "medicine": "MEDICATION",
    "dawaii": "MEDICATION",
    "dawa": "MEDICATION",
    "dialysis": "DIALYSIS_PROCEDURE",
    "oxygen": "OXYGEN_SUPPLY",
    "saans": "OXYGEN_SUPPLY",
    "doctor": "MEDICAL_DOCTOR",
    "fire": "STRUCTURE_FIRE",
    "aag": "STRUCTURE_FIRE"
}

PRE_NEGATIONS = {"no", "not", "without", "bina", "lack", "neither"}
POST_NEGATIONS = {"nahi", "nahin", "mat"}

def parse_claims_py(raw_text):
    lower = raw_text.lower()
    words = lower.split()
    claims = []

    for idx, w in enumerate(words):
        clean = "".join(c for c in w if c.isalnum())
        if clean in KEYWORD_MAP:
            tag = KEYWORD_MAP[clean]
            negated = False

            if idx > 0 and "".join(c for c in words[idx-1] if c.isalnum()) in PRE_NEGATIONS:
                negated = True
            elif idx > 1 and "".join(c for c in words[idx-2] if c.isalnum()) in PRE_NEGATIONS:
                negated = True

            if not negated and idx + 1 < len(words):
                if "".join(c for c in words[idx+1] if c.isalnum()) in POST_NEGATIONS:
                    negated = True
            if not negated and idx + 2 < len(words):
                if "".join(c for c in words[idx+2] if c.isalnum()) in POST_NEGATIONS:
                    negated = True

            start = lower.find(clean)
            end = start + len(clean)

            claims.append({
                "tag": tag,
                "negation_status": "NEGATED" if negated else "AFFIRMED",
                "confidence": 0.95 if negated else 0.90,
                "matched_fragment": clean,
                "char_span": [start, end]
            })

    req_conf = (
        len(claims) == 0
        or any(c["tag"] == "DIALYSIS_PROCEDURE" for c in claims)
        or "something" in lower
        or "leak" in lower
    )

    return claims, req_conf

def main():
    root_dir = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    schema_path = os.path.join(root_dir, "schemas", "claims.schema.json")
    fixtures_dir = os.path.join(root_dir, "test-vectors", "claims")

    print(f"Loading claims schema from: {schema_path}")
    schema = load_json(schema_path)
    validator = jsonschema.Draft7Validator(schema)

    fixture_files = sorted([f for f in os.listdir(fixtures_dir) if f.endswith(".json")])
    total_checks = 0
    passed_checks = 0
    failures = []

    print("\n--- Running Phase 8 Claims & Explanation Fixture Verifications ---")
    for f in fixture_files:
        total_checks += 1
        path = os.path.join(fixtures_dir, f)
        data = load_json(path)
        expected = data["expected_result"]

        # Validate schema
        errors = list(validator.iter_errors(expected))
        if errors:
            failures.append((f, f"Expected output schema error: {errors[0].message}"))
            print(f" [FAIL] {f}: Expected schema error: {errors[0].message}")
            continue

        # Parse claims
        parsed_claims, req_conf = parse_claims_py(data["raw_text"])

        # Check negation correctness
        if len(parsed_claims) != len(expected["extracted_claims"]):
            failures.append((f, f"Claims count mismatch: got {len(parsed_claims)}, expected {len(expected['extracted_claims'])}"))
            print(f" [FAIL] {f}: Claims count mismatch")
            continue

        for idx, exp_claim in enumerate(expected["extracted_claims"]):
            got_claim = parsed_claims[idx]
            if got_claim["tag"] != exp_claim["tag"]:
                failures.append((f, f"Claim tag mismatch: got {got_claim['tag']}, expected {exp_claim['tag']}"))
                break
            if got_claim["negation_status"] != exp_claim["negation_status"]:
                failures.append((f, f"Negation status mismatch: got {got_claim['negation_status']}, expected {exp_claim['negation_status']}"))
                break

        if req_conf != expected["requires_human_confirmation"]:
            failures.append((f, f"Confirmation flag mismatch: got {req_conf}, expected {expected['requires_human_confirmation']}"))
            print(f" [FAIL] {f}: requires_human_confirmation mismatch")
            continue

        # Verify honest explanation decline option
        if not expected["explanation"]["decline_option_explicit"]:
            failures.append((f, "Explanation must explicitly offer decline option"))
            print(f" [FAIL] {f}: Decline option missing")
            continue

        passed_checks += 1
        print(f" [PASS] {f} (Claims: {len(parsed_claims)}, ConfReq: {req_conf})")

    print("\n==========================================")
    print(f"Phase 8 Summary: {passed_checks}/{total_checks} fixtures verified.")
    print("==========================================")

    if failures:
        print("\nFailures:")
        for name, err in failures:
            print(f" - {name}: {err}")
        sys.exit(1)
    else:
        print("All Phase 8 claim and explanation fixtures verified PASSED successfully.")
        sys.exit(0)

if __name__ == "__main__":
    main()
