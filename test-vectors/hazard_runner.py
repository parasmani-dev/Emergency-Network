#!/usr/bin/env python3
"""
Test runner for Phase 7: Uncertain Location, Hazards, and Routing Policy.
Validates hazard schemas, conservative routing decisions, and all-clear corroboration invariants.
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

def create_sample_graph():
    return {
        "nodes": {
            "node_A": {"latitude": 28.6139, "longitude": 77.2090, "uncertainty_radius_m": 5.0, "source": "GPS_RAW"},
            "node_B": {"latitude": 28.6180, "longitude": 77.2090, "uncertainty_radius_m": 5.0, "source": "GPS_RAW"},
            "node_C": {"latitude": 28.6160, "longitude": 77.2150, "uncertainty_radius_m": 5.0, "source": "GPS_RAW"}
        },
        "edges": [
            {"id": "edge_A_B", "from": "node_A", "to": "node_B", "distance_m": 450.0},
            {"id": "edge_A_C", "from": "node_A", "to": "node_C", "distance_m": 650.0},
            {"id": "edge_C_B", "from": "node_C", "to": "node_B", "distance_m": 650.0}
        ]
    }

def evaluate_route_py(evaluation_id, start_node_id, goal_node_id, hazards, responder_caps):
    graph = create_sample_graph()
    nodes = graph["nodes"]
    edges = graph["edges"]

    if start_node_id not in nodes or goal_node_id not in nodes:
        return {
            "evaluation_id": evaluation_id,
            "origin_location": {"latitude": 0.0, "longitude": 0.0, "uncertainty_radius_m": 0.0, "source": "ESTIMATED"},
            "target_location": {"latitude": 0.0, "longitude": 0.0, "uncertainty_radius_m": 0.0, "source": "ESTIMATED"},
            "decision": {
                "decision_type": "NO_SAFE_ROUTE_KNOWN",
                "warnings": ["Start or goal node not found in local graph"]
            },
            "safety_disclaimer": "SYNTHETIC_ROUTE_ESTIMATE_ONLY: Synthetic graph routing does not guarantee physical flood or route safety. Responders must observe on-scene physical conditions."
        }

    origin = nodes[start_node_id]
    target = nodes[goal_node_id]

    def evaluate_edge(edge):
        n1 = nodes[edge["from"]]
        n2 = nodes[edge["to"]]
        mid_lat = (n1["latitude"] + n2["latitude"]) / 2.0
        mid_lon = (n1["longitude"] + n2["longitude"]) / 2.0
        mid_uncert = max(n1["uncertainty_radius_m"], n2["uncertainty_radius_m"])

        edge_warnings = []
        for h in hazards:
            h_center = h["center_location"]
            dist = approx_distance_m(mid_lat, mid_lon, h_center["latitude"], h_center["longitude"])
            eff_radius = h["radius_meters"] + mid_uncert + h_center["uncertainty_radius_m"]

            if dist <= eff_radius:
                if h.get("is_all_clear"):
                    if len(h.get("corroborations", [])) < 2:
                        return False, {
                            "decision_type": "UNCERTAIN_PASSABILITY",
                            "blocking_hazard_id": h["hazard_id"],
                            "warnings": [f"Uncorroborated all-clear received for hazard {h['hazard_id']}; passability uncertain"],
                            "recommendation": "Hold assignment or send physical reconnaissance before entry"
                        }
                    continue

                sev = h["severity"]
                if sev == "CAUTION":
                    edge_warnings.append(f"Caution: hazard {h['hazard_id']} active near edge {edge['id']}")
                elif sev == "IMPASSABLE_ON_FOOT":
                    if "BOAT_TRANSPORT" in responder_caps:
                        edge_warnings.append(f"Edge {edge['id']} submerged by hazard {h['hazard_id']}; navigable with BOAT_TRANSPORT")
                    else:
                        return False, {
                            "decision_type": "HOLD_HAZARD_BLOCKED",
                            "blocking_hazard_id": h["hazard_id"],
                            "required_capability_for_bypass": "BOAT_TRANSPORT",
                            "warnings": [f"Edge blocked by flood hazard {h['hazard_id']}"],
                            "recommendation": "Hold until water recedes or dispatch watercraft"
                        }
                elif sev in ["IMPASSABLE_ALL_VEHICLES", "TOTAL_DESTRUCTION"]:
                    return False, {
                        "decision_type": "HOLD_HAZARD_BLOCKED",
                        "blocking_hazard_id": h["hazard_id"],
                        "warnings": [f"Edge impassable due to severe hazard {h['hazard_id']}"],
                        "recommendation": "Edge strictly forbidden to all ground personnel"
                    }
        return True, edge_warnings

    # Candidate paths
    candidate_paths = [
        [edges[0]],             # edge_A_B (450m)
        [edges[1], edges[2]]    # edge_A_C (650m) + edge_C_B (650m) = 1300m
    ]

    safe_paths = []
    uncertain_result = None
    first_blockage = None

    for path in candidate_paths:
        path_ok = True
        path_warnings = []
        tot_dist = 0.0
        edge_ids = []

        for e in path:
            tot_dist += e["distance_m"]
            edge_ids.append(e["id"])
            ok, res = evaluate_edge(e)
            if not ok:
                path_ok = False
                if res["decision_type"] == "UNCERTAIN_PASSABILITY":
                    uncertain_result = res
                elif not first_blockage:
                    first_blockage = res
                break
            else:
                path_warnings.extend(res)

        if path_ok:
            safe_paths.append({
                "decision_type": "SAFE_TO_PROCEED",
                "edge_path": edge_ids,
                "estimated_distance_m": tot_dist,
                "warnings": path_warnings
            })

    if safe_paths:
        safe_paths.sort(key=lambda p: p["estimated_distance_m"])
        chosen_decision = safe_paths[0]
    elif uncertain_result:
        chosen_decision = uncertain_result
    elif first_blockage:
        chosen_decision = first_blockage
    else:
        chosen_decision = {
            "decision_type": "NO_SAFE_ROUTE_KNOWN",
            "warnings": ["All known candidate routes are impassable"]
        }

    return {
        "evaluation_id": evaluation_id,
        "origin_location": origin,
        "target_location": target,
        "decision": chosen_decision,
        "safety_disclaimer": "SYNTHETIC_ROUTE_ESTIMATE_ONLY: Synthetic graph routing does not guarantee physical flood or route safety. Responders must observe on-scene physical conditions."
    }

def main():
    root_dir = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    schema_path = os.path.join(root_dir, "schemas", "hazards.schema.json")
    fixtures_dir = os.path.join(root_dir, "test-vectors", "hazards")

    print(f"Loading hazard schema from: {schema_path}")
    raw_schema = load_json(schema_path)

    # In-memory resolver for referenced events.schema.json
    events_schema = load_json(os.path.join(root_dir, "schemas", "events.schema.json"))
    resolver = jsonschema.RefResolver(
        base_uri=f"file:///{schema_path.replace(os.sep, '/')}",
        referrer=raw_schema,
        store={"events.schema.json": events_schema}
    )
    validator = jsonschema.Draft7Validator(raw_schema, resolver=resolver)

    fixture_files = sorted([f for f in os.listdir(fixtures_dir) if f.endswith(".json")])
    total_checks = 0
    passed_checks = 0
    failures = []

    print("\n--- Running Phase 7 Hazard & Route Fixture Verifications ---")
    for f in fixture_files:
        total_checks += 1
        path = os.path.join(fixtures_dir, f)
        data = load_json(path)
        expected = data["expected_result"]

        # Validate expected result against schema
        errors = list(validator.iter_errors(expected))
        if errors:
            failures.append((f, f"Expected output schema error: {errors[0].message}"))
            print(f" [FAIL] {f}: Expected schema error: {errors[0].message}")
            continue

        # Evaluate route
        computed = evaluate_route_py(
            expected["evaluation_id"],
            data["start_node_id"],
            data["goal_node_id"],
            data.get("hazards", []),
            data.get("responder_capabilities", [])
        )

        comp_errors = list(validator.iter_errors(computed))
        if comp_errors:
            failures.append((f, f"Computed output schema error: {comp_errors[0].message}"))
            print(f" [FAIL] {f}: Computed schema error: {comp_errors[0].message}")
            continue

        # Compare decisions
        if computed["decision"]["decision_type"] != expected["decision"]["decision_type"]:
            failures.append((f, f"Decision mismatch: got {computed['decision']['decision_type']}, expected {expected['decision']['decision_type']}"))
            print(f" [FAIL] {f}: Decision type mismatch")
            continue

        if computed["decision"].get("edge_path") != expected["decision"].get("edge_path"):
            failures.append((f, f"Path mismatch: got {computed['decision'].get('edge_path')}, expected {expected['decision'].get('edge_path')}"))
            print(f" [FAIL] {f}: Path mismatch")
            continue

        passed_checks += 1
        print(f" [PASS] {f} (Decision: {computed['decision']['decision_type']})")

    print("\n==========================================")
    print(f"Phase 7 Summary: {passed_checks}/{total_checks} fixtures verified.")
    print("==========================================")

    if failures:
        print("\nFailures:")
        for name, err in failures:
            print(f" - {name}: {err}")
        sys.exit(1)
    else:
        print("All Phase 7 hazard and route fixtures verified PASSED successfully.")
        sys.exit(0)

if __name__ == "__main__":
    main()
