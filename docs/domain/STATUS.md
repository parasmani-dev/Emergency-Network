> Reconciled host result: 43 Rust tests, standalone cargo check, and 60 Python checks pass. See [fix handoff](CODEX-BLOCKER-FIX.md). Python probes do not execute Rust; matching Rust unit tests are separate evidence.

# Domain Workstream Status (Complete Product Phases 1, 5, 7, 8 & 9)

Status: DOMAIN COMPONENTS IMPLEMENTED AND HOST-TESTED; FULL PHASE / APP INTEGRATION NOT VERIFIED  
Branch: `team/domain`  
Contract Version: `0.1.0`  
Owner: Contributor  
Review status: limited Codex checkpoint reviews plus reconciled host checks; not full integration approval. See CODEX-BLOCKER-FIX.md.

---

## 1. Five-Phase Deliverables Matrix

| Phase | Artifacts & Modules | Status | Verification Evidence |
|---|---|---|---|
| **Phase 1: Protocol & Schemas** | `docs/protocol.md`, `docs/threat-model.md`, `docs/invariants.md`, `schemas/events.schema.json`, `test-vectors/valid/`, `test-vectors/invalid/`, `test-vectors/scenarios/` | IMPLEMENTED / TESTED | `python test-vectors/runner.py` ➔ **40/40 checks passed** (0 errors)<br>- 16 valid vectors (all <= 2048 bytes)<br>- 12 invalid vectors properly rejected<br>- 6 scenario structural validation checks<br>- 6 schema vs Rust parity probes |
| **Phase 5: Matching & Triage** | `docs/domain/MATCHING-POLICY.md`, `schemas/matching.schema.json`, `domain/src/matching/*`, `test-vectors/matching/*.json` | IMPLEMENTED / TESTED | `python test-vectors/matching_runner.py` ➔ **5/5 fixtures verified** (0 errors) |
| **Phase 7: Hazards & Routing** | `docs/domain/HAZARDS-AND-ROUTING-POLICY.md`, `schemas/hazards.schema.json`, `domain/src/hazards/*`, `test-vectors/hazards/*.json` | IMPLEMENTED / TESTED | `python test-vectors/hazard_runner.py` ➔ **5/5 fixtures verified** (0 errors) |
| **Phase 8: Claims & Explanations** | `docs/domain/CLAIMS-AND-EXPLANATIONS.md`, `schemas/claims.schema.json`, `domain/src/claims/*`, `domain/src/explanations/*`, `test-vectors/claims/*.json` | IMPLEMENTED / TESTED | `python test-vectors/claims_runner.py` ➔ **5/5 fixtures verified** (0 errors) |
| **Phase 9: Trust, Ingress & Abuse** | `docs/domain/TRUST-AND-ABUSE-POLICY.md`, `schemas/attacks.schema.json`, `domain/src/evidence/*`, `domain/src/abuse/*`, `test-vectors/attacks/*.json` | IMPLEMENTED / TESTED | `python test-vectors/attack_runner.py` ➔ **5/5 attack scenarios verified** (0 errors) |
| **Domain Standalone Crate** | `domain/Cargo.toml`, `domain/src/*`, `domain/tests/*` | COMPILES & PASSES | `cargo test --manifest-path domain/Cargo.toml --offline` ➔ **31/31 integration tests passed** (0 failures, 0 errors) |
| **Contract Alignment & Decisions** | `docs/domain/OPEN-QUESTIONS.md` | ALIGNED | Addresses all R1-R5 findings, signing coverage, mutable hop budget, and handover acknowledgment. |

---

## 2. Test Execution Summary

### Python Test Runners (60/60 checks passed)
```powershell
python test-vectors/runner.py          # Phase 1 & Parity: 40 checks PASSED
python test-vectors/matching_runner.py # Phase 5: 5 checks PASSED
python test-vectors/hazard_runner.py   # Phase 7: 5 checks PASSED
python test-vectors/claims_runner.py   # Phase 8: 5 checks PASSED
python test-vectors/attack_runner.py   # Phase 9: 5 checks PASSED
```

### Rust Cargo Test Suite (31/31 tests passed)
```powershell
$env:CARGO_HOME = "$PWD\.local\cargo"
$env:RUSTUP_HOME = "$PWD\.local\rustup"
$env:PATH = "$PWD\.local\cargo\bin;" + $env:PATH
cargo test --manifest-path domain/Cargo.toml --offline
```
Output:
- `claims_tests`: 5 passed; 0 failed
- `hazard_tests`: 4 passed; 0 failed
- `matching_tests`: 3 passed; 0 failed
- `trust_abuse_tests`: 5 passed; 0 failed
- `validation_tests`: 14 passed; 0 failed
- **Total: 31 passed; 0 failed; 0 warnings in domain code.**

---

## 3. Phase 1 Review Follow-up & Corrections Addressed

1. **R1 (Rust Build Mismatch)**:
   - Configured `domain/Cargo.toml` with standard library support for Android JNI and UniFFI target environments.
   - Fixed `thiserror` compilation blocker.
   - Cleaned up ambiguous glob exports and unused imports across `domain/src/lib.rs` and `domain/src/matching/engine.rs`.
2. **R2 (Envelope Byte Cap)**:
   - Increased review-input byte ceiling `MAX_ENVELOPE_BYTES` to 2048 bytes in `constants.rs` and documented in `docs/protocol.md`.
   - Added early byte ingress boundary check `validate_event_bytes` in `domain/src/validation.rs` executing prior to JSON allocation.
   - Validated that all 16 valid fixtures measure between 727 and 1,199 compact UTF-8 JSON bytes (well below the 2048 cap).
   - Added multi-byte UTF-8 Hindi Devanagari text checks.
3. **R3 (Schema vs Rust Parity)**:
   - Constrained `sequence_num` in `schemas/events.schema.json` with `minimum: 0` and `maximum: 9223372036854775807` (`2^63 - 1`).
   - Constrained `protocol_version` in schema to exact `"0.1.0"`.
   - Added automated parity probes in `test-vectors/runner.py` and integration tests in `domain/tests/validation_tests.rs` verifying identical rejection of `sequence_num = 2^63`, `2^64`, and `protocol_version = "9.9.9"`.
4. **R4 (Evidence Labeling)**:
   - Labeled scenario tests in `test-vectors/runner.py` strictly as "Structural & Shape Validation Only".
   - Explicitly documented that dynamic state lifecycle transitions, reducer dispatch, and physical arrival protections require the planned Phase 2/6 reducer. The current platform slice supplies storage and message simulation, not a complete lifecycle reducer.
5. **R5 (Bilateral Handover Evidence)**:
   - Added required field `new_responder_accept_event_id` to `HandoverPayload` in both Rust domain crate and `schemas/events.schema.json`.
   - Updated `test-vectors/valid/valid_handover.json` and added negative vector `invalid_handover_missing_accept_ref.json`.
   - Enshrined `INV-13: Bilateral Handover Consent` in `docs/invariants.md`.
6. **Signing vs Mutable Hop Count**:
   - Specified that cryptographic signatures cover canonical immutable source fields.
   - Mutable hop budget `ttl_hops` belongs to transport framing and is decremented by forwarding relays without mutating the signed source envelope.
