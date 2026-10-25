# Domain Workstream Status (Phase 1)

Status: PHASE 1 SPECIFICATION, SCHEMAS & TEST VECTORS VERIFIED  
Branch: `team/domain`  
Contract Version: `0.1.0`  
Owner: Contributor  
Reviewed with: Codex (`team/platform`)

---

## 1. Phase 1 Deliverables Summary

| Artifact | Path | Status | Verification Evidence |
|---|---|---|---|
| Protocol Specification | `docs/protocol.md` | IMPLEMENTED | Full event list, actor permissions, transitions, boundary invariants |
| Threat Model | `docs/threat-model.md` | IMPLEMENTED | 10 threat scenarios mapped as Threat ➔ Fact ➔ Mitigation ➔ Limit ➔ Scenario |
| Protocol Invariants | `docs/invariants.md` | IMPLEMENTED | `INV-01` to `INV-12` with positive examples and counterexamples |
| Canonical Event Schema | `schemas/events.schema.json` | IMPLEMENTED / TESTED | JSON Schema Draft-07 covering bounded envelopes and 16 event payloads |
| Schema Documentation | `schemas/README.md` | IMPLEMENTED | Scope, bounds, and test instructions |
| Valid Test Vectors | `test-vectors/valid/*.json` | IMPLEMENTED / TESTED | 16 valid test vectors for all event types verified against schema |
| Invalid Test Vectors | `test-vectors/invalid/*.json` | IMPLEMENTED / TESTED | 9 negative vectors verified to fail schema validation with expected errors |
| Scenario Test Vectors | `test-vectors/scenarios/*.json` | IMPLEMENTED / TESTED | 6 multi-event scenarios (happy path, partition rejoin, arrival protection, nearby households, false arrival, reboot clock uncertainty) |
| Test Runner | `test-vectors/runner.py` | IMPLEMENTED / TESTED | Executed `python test-vectors/runner.py` ➔ 31/31 checks passed (0 errors) |
| Domain Rust Crate | `domain/Cargo.toml`, `domain/src/*` | IMPLEMENTED | Standalone `no_std` crate with types, structural validation, and invariant checks |
| Open Questions | `docs/domain/OPEN-QUESTIONS.md` | IMPLEMENTED | Wire encoding, canonical signing representation, clock uncertainty |

---

## 2. Test Execution & Evidence

### Schema and Test Vectors Verification
Command:
```powershell
python test-vectors/runner.py
```
Output:
```
Loading schema from: schemas/events.schema.json

--- Valid Test Vectors ---
 [PASS] valid/valid_accept.json
 [PASS] valid/valid_arrived.json
 [PASS] valid/valid_canceled.json
 [PASS] valid/valid_confirm.json
 [PASS] valid/valid_declined.json
 [PASS] valid/valid_disputed.json
 [PASS] valid/valid_en_route.json
 [PASS] valid/valid_engaged.json
 [PASS] valid/valid_expired.json
 [PASS] valid/valid_handover.json
 [PASS] valid/valid_incident_report.json
 [PASS] valid/valid_offer.json
 [PASS] valid/valid_resolved.json
 [PASS] valid/valid_stand_down_ack.json
 [PASS] valid/valid_stand_down_req.json
 [PASS] valid/valid_unreachable.json

--- Invalid Test Vectors (Must Fail Schema Validation) ---
 [PASS] invalid/invalid_accept_missing_human_flag.json (Properly rejected: False is not one of [True]...)
 [PASS] invalid/invalid_additional_property.json (Properly rejected: Additional properties are not allowed ('exploit_field' was unexpected)...)
 [PASS] invalid/invalid_malformed_pubkey.json (Properly rejected: '111111111111111111111111111111111111111111111111111111111111111' does...)
 [PASS] invalid/invalid_missing_signature.json (Properly rejected: 'signature' is a required property...)
 [PASS] invalid/invalid_negative_ttl.json (Properly rejected: -1 is less than the minimum of 0...)
 [PASS] invalid/invalid_oversized_raw_text.json (Properly rejected: 'This emergency message is deliberately made excessively long to excee...)
 [PASS] invalid/invalid_too_many_causal_parents.json (Properly rejected: ['00000000-0000-4000-8000-000000000001', '00000000-0000-4000-8000-0000...)
 [PASS] invalid/invalid_ttl_exceeds_max.json (Properly rejected: 8 is greater than the maximum of 7...)
 [PASS] invalid/invalid_unknown_event_type.json (Properly rejected: 'teleport_responder' is not one of ['incident_report', 'offer', 'accep...)

--- Scenario Test Vectors ---
 [PASS] scenarios/scenario_false_arrival.json (3 events valid)
 [PASS] scenarios/scenario_nearby_households.json (2 events valid)
 [PASS] scenarios/scenario_normal_lifecycle.json (8 events valid)
 [PASS] scenarios/scenario_partition_rejoin.json (6 events valid)
 [PASS] scenarios/scenario_protected_arrival.json (4 events valid)
 [PASS] scenarios/scenario_reboot_clock_uncertainty.json (2 events valid)

==========================================
Summary: 31/31 checks passed.
==========================================
All schema and test-vector checks PASSED successfully.
```

### Rust Toolchain Status
- Rust source code in `domain/`: IMPLEMENTED.
- Compilation & `cargo test`: UNVERIFIED/BLOCKED.
- Blocker: `cargo` and `rustc` are not provisioned on the host system (documented in `docs/build/BASELINE.md` by Codex for Phase 0). Per `docs/FRIEND-HANDOFF.md`, domain logic and test vectors are verified via the schema test runner without blocking.

---

## 3. Checkpoint A Coordination Update for Codex

1. **Protocol & Types Ready**:
   - Event envelope schema version `0.1.0`.
   - Draft actor/transition table in `docs/protocol.md`.
   - Canonical 3 event examples (`incident_report`, `accept`, `arrived`) available in `docs/protocol.md` §9 and `test-vectors/valid/`.
2. **Next Steps**:
   - Ready for Codex review of wire bounds and transport framing.
   - Contributor proceeds independently to Phase 5 matching specification and pure policy logic.
