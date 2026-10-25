#!/usr/bin/env python3
"""
Test runner for Phase 5: Availability, Scarcity-Aware Matching, and Triage.
Validates matching schemas, opportunity costs, freshness limits, and local ranking invariants.
"""

import os
import sys
import json
import math
import jsonschema

def load_json(path):
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)

def approx_distance_m(lat1, lon1, lat2, lon2):
    d_lat = (lat1 - lat2) * 111139.0
    avg_lat = math.radians((lat1 + lat2) / 2.0)
    cos_factor = max(0.1, 1.0 - (avg_lat * avg_lat / 2.0))
    d_lon = (lon1 - lon2) * 111139.0 * cos_factor
    return math.sqrt(d_lat * d_lat + d_lon * d_lon)

def rank_candidates_py(incident, responders, context):
    URGENCY_WEIGHTS = {"LOW": 1.0, "MEDIUM": 2.0, "HIGH": 4.0, "CRITICAL": 8.0}
    eval_ms = context["evaluation_monotonic_ms"]
    hb_timeout = context["heartbeat_timeout_ms"]
    competing = context.get("visible_competing_incidents", [])

    # 1. Compute capability counts
    counts = {}
    for r in responders:
        if r.get("availability_status") == "AVAILABLE":
            for cap in r.get("capabilities", []):
                counts[cap["tag"]] = counts.get(cap["tag"], 0) + 1

    ranked = []
    excluded = []

    target_weight = URGENCY_WEIGHTS.get(incident["urgency_claim"], 1.0)

    for r in responders:
        pubkey = r["responder_pubkey"]

        # 1. Declined
        if pubkey in incident.get("previously_declined_responders", []):
            excluded.append({
                "responder_pubkey": pubkey,
                "exclusion_reason": "PREVIOUSLY_DECLINED",
                "details": f"Responder previously declined incident {incident['incident_id']}"
            })
            continue

        # 2. Status
        status = r.get("availability_status", "UNKNOWN")
        if status == "BUSY":
            excluded.append({"responder_pubkey": pubkey, "exclusion_reason": "STATUS_BUSY", "details": "Responder is busy"})
            continue
        elif status == "RESTING":
            excluded.append({"responder_pubkey": pubkey, "exclusion_reason": "STATUS_RESTING", "details": "Responder is resting"})
            continue
        elif status == "UNKNOWN":
            excluded.append({"responder_pubkey": pubkey, "exclusion_reason": "STATUS_UNKNOWN", "details": "Responder status is unknown"})
            continue

        # 3. Staleness
        age_ms = eval_ms - r.get("last_heartbeat_monotonic_ms", 0)
        if age_ms > hb_timeout:
            excluded.append({
                "responder_pubkey": pubkey,
                "exclusion_reason": "STALE_AVAILABILITY",
                "details": f"Last heartbeat was {age_ms} ms ago (timeout limit: {hb_timeout} ms)"
            })
            continue

        # 4. Capabilities
        r_caps = {c["tag"]: c.get("evidence_level", "SELF_CLAIMED") for c in r.get("capabilities", [])}
        missing_caps = [req for req in incident.get("required_capabilities", []) if req not in r_caps]
        if missing_caps:
            excluded.append({
                "responder_pubkey": pubkey,
                "exclusion_reason": "CAPABILITY_MISMATCH",
                "details": f"Missing required capabilities: {missing_caps}"
            })
            continue

        # 5. Equipment
        r_equip = set(r.get("equipment", []))
        missing_equip = [req for req in incident.get("required_equipment", []) if req not in r_equip]
        if missing_equip:
            excluded.append({
                "responder_pubkey": pubkey,
                "exclusion_reason": "EQUIPMENT_MISSING",
                "details": f"Missing required equipment: {missing_equip}"
            })
            continue

        # 6. Opportunity cost reservation
        reserved = False
        for comp in competing:
            if comp["incident_id"] == incident["incident_id"]:
                continue
            comp_weight = URGENCY_WEIGHTS.get(comp["urgency_claim"], 1.0)
            if comp_weight >= target_weight + 2.0:
                for req in comp.get("required_capabilities", []):
                    c_count = counts.get(req, 0)
                    scarcity = 1.0 / max(1, c_count)
                    if scarcity >= 0.5 and req in r_caps:
                        reserved = True
                        reason = f"Reserved for higher-urgency incident {comp['incident_id']}: Candidate possesses scarce skill '{req}' (local pool: {c_count} providers) required by higher-urgency incident {comp['incident_id']}"
                        excluded.append({
                            "responder_pubkey": pubkey,
                            "exclusion_reason": "RESERVED_FOR_HIGHER_URGENCY",
                            "details": reason
                        })
                        break
            if reserved:
                break
        if reserved:
            continue

        # Score eligible candidate
        score = 100.0
        reasons = []
        disclaimers = []

        highest_ev = "SELF_CLAIMED"
        for req in incident.get("required_capabilities", []):
            ev = r_caps[req]
            if ev == "CRYPTOGRAPHIC_CREDENTIAL":
                score += 20.0
                highest_ev = "CRYPTOGRAPHIC_CREDENTIAL"
                reasons.append(f"Verified cryptographic credential for '{req}'")
            elif ev == "PEER_WITNESSED":
                score += 10.0
                if highest_ev != "CRYPTOGRAPHIC_CREDENTIAL":
                    highest_ev = "PEER_WITNESSED"
                reasons.append(f"Peer-witnessed capability '{req}'")
            else:
                reasons.append(f"Self-claimed capability '{req}'")

        if highest_ev == "SELF_CLAIMED":
            disclaimers.append("UNVERIFIED_SELF_CLAIM: Capability is self-claimed without corroboration")

        dist = approx_distance_m(
            r["location"]["latitude"], r["location"]["longitude"],
            incident["location"]["latitude"], incident["location"]["longitude"]
        )
        dist_pen = min(40.0, dist / 100.0)
        score -= dist_pen
        reasons.append(f"Estimated distance: {dist:.0f} meters")

        uncert_pen = min(20.0, (r["location"]["uncertainty_radius_m"] + incident["location"]["uncertainty_radius_m"]) / 20.0)
        score -= uncert_pen

        disclaimers.append("LOCAL_RANKING: Based on local observations. Does not guarantee global optimality.")

        ranked.append({
            "responder_pubkey": pubkey,
            "rank": 0,
            "suitability_score": round(score, 1),
            "match_reasons": reasons,
            "evidence_level": highest_ev,
            "disclaimers": disclaimers
        })

    ranked.sort(key=lambda x: x["suitability_score"], reverse=True)
    for idx, c in enumerate(ranked):
        c["rank"] = idx + 1

    return {
        "incident_id": incident["incident_id"],
        "ranked_candidates": ranked,
        "excluded_candidates": excluded,
        "local_knowledge_disclaimer": "LOCAL_RANKING_ONLY: Based strictly on local mesh observations. Does not guarantee global optimality or physical availability. Responders and dispatchers must confirm in person."
    }

def main():
    root_dir = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    schema_path = os.path.join(root_dir, "schemas", "matching.schema.json")
    fixtures_dir = os.path.join(root_dir, "test-vectors", "matching")

    print(f"Loading matching schema from: {schema_path}")
    schema = load_json(schema_path)
    validator = jsonschema.Draft7Validator(schema)

    fixture_files = sorted([f for f in os.listdir(fixtures_dir) if f.endswith(".json")])
    total_checks = 0
    passed_checks = 0
    failures = []

    print("\n--- Running Phase 5 Matching Fixture Verifications ---")
    for f in fixture_files:
        total_checks += 1
        path = os.path.join(fixtures_dir, f)
        data = load_json(path)
        expected = data["expected_result"]

        # Check 1: Validate expected result against matching schema
        errors = list(validator.iter_errors(expected))
        if errors:
            failures.append((f, f"Schema error: {errors[0].message}"))
            print(f" [FAIL] {f}: Schema validation failed: {errors[0].message}")
            continue

        # Check 2: Run matching algorithm and compare with expected behavior
        computed = rank_candidates_py(data["target_incident"], data["responders"], {
            "evaluation_monotonic_ms": data["context"]["evaluation_monotonic_ms"],
            "heartbeat_timeout_ms": data["context"]["heartbeat_timeout_ms"],
            "visible_competing_incidents": data.get("competing_incidents", [])
        })

        # Validate computed against schema
        comp_errors = list(validator.iter_errors(computed))
        if comp_errors:
            failures.append((f, f"Computed schema error: {comp_errors[0].message}"))
            print(f" [FAIL] {f}: Computed output violated schema: {comp_errors[0].message}")
            continue

        # Check candidate counts and exclusion reasons
        if len(computed["ranked_candidates"]) != len(expected["ranked_candidates"]):
            failures.append((f, f"Ranked candidates count mismatch: got {len(computed['ranked_candidates'])}, expected {len(expected['ranked_candidates'])}"))
            print(f" [FAIL] {f}: Ranked candidates count mismatch")
            continue

        if len(computed["excluded_candidates"]) != len(expected["excluded_candidates"]):
            failures.append((f, f"Excluded candidates count mismatch: got {len(computed['excluded_candidates'])}, expected {len(expected['excluded_candidates'])}"))
            print(f" [FAIL] {f}: Excluded candidates count mismatch")
            continue

        for idx, exp_c in enumerate(expected["ranked_candidates"]):
            got_c = computed["ranked_candidates"][idx]
            if got_c["responder_pubkey"] != exp_c["responder_pubkey"]:
                failures.append((f, f"Rank {idx+1} mismatch: got {got_c['responder_pubkey']}, expected {exp_c['responder_pubkey']}"))
                break

        for idx, exp_ex in enumerate(expected["excluded_candidates"]):
            got_ex = computed["excluded_candidates"][idx]
            if got_ex["exclusion_reason"] != exp_ex["exclusion_reason"]:
                failures.append((f, f"Exclusion reason mismatch: got {got_ex['exclusion_reason']}, expected {exp_ex['exclusion_reason']}"))
                break

        if f not in [name for name, _ in failures]:
            passed_checks += 1
            print(f" [PASS] {f} (Ranked: {len(computed['ranked_candidates'])}, Excluded: {len(computed['excluded_candidates'])})")

    print("\n==========================================")
    print(f"Phase 5 Summary: {passed_checks}/{total_checks} fixtures verified.")
    print("==========================================")

    if failures:
        print("\nFailures:")
        for name, err in failures:
            print(f" - {name}: {err}")
        sys.exit(1)
    else:
        print("All Phase 5 matching fixtures and invariants verified PASSED successfully.")
        sys.exit(0)

if __name__ == "__main__":
    main()
