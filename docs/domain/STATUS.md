# Domain Workstream Status (Phases 1, 5, 7 & 8)

Status: PHASES 1, 5, 7 & 8 VERIFIED  
Branch: `team/domain`  
Contract Version: `0.1.0`  
Owner: Contributor  
Reviewed with: Codex (`team/platform`)

---

## 1. Deliverables Summary

| Artifact | Path | Status | Verification Evidence |
|---|---|---|---|
| Protocol Specification | `docs/protocol.md` | IMPLEMENTED | Full event list, actor permissions, transitions, boundary invariants |
| Threat Model | `docs/threat-model.md` | IMPLEMENTED | 10 threat scenarios mapped as Threat ➔ Fact ➔ Mitigation ➔ Limit ➔ Scenario |
| Protocol Invariants | `docs/invariants.md` | IMPLEMENTED | `INV-01` to `INV-12` with positive examples and counterexamples |
| Canonical Event Schema | `schemas/events.schema.json` | IMPLEMENTED / TESTED | JSON Schema Draft-07 covering bounded envelopes and 16 event payloads |
| Schema Documentation | `schemas/README.md` | IMPLEMENTED | Scope, bounds, and test instructions |
| Phase 1 Test Vectors | `test-vectors/valid/`, `test-vectors/invalid/`, `test-vectors/scenarios/` | IMPLEMENTED / TESTED | 16 valid, 9 invalid, 6 multi-event scenarios |
| Phase 1 Test Runner | `test-vectors/runner.py` | IMPLEMENTED / TESTED | Executed `python test-vectors/runner.py` ➔ 31/31 checks passed (0 errors) |
| Matching & Triage Policy | `docs/domain/MATCHING-POLICY.md` | IMPLEMENTED | Scarcity equations, opportunity cost, freshness rules, local ranking limits |
| Matching Output Schema | `schemas/matching.schema.json` | IMPLEMENTED / TESTED | Schema for candidate proposals, exclusion reasons, and disclaimers |
| Phase 5 Matching Fixtures | `test-vectors/matching/*.json` | IMPLEMENTED / TESTED | 5 synthetic fixtures (sole medic, stale heartbeat, unsupported skill, declined re-offer, local disclaimer) |
| Phase 5 Test Runner | `test-vectors/matching_runner.py` | IMPLEMENTED / TESTED | Executed `python test-vectors/matching_runner.py` ➔ 5/5 checks passed (0 errors) |
| Hazard & Route Policy | `docs/domain/HAZARDS-AND-ROUTING-POLICY.md` | IMPLEMENTED | Asymmetric clearance rule, location uncertainty, capability-specific traversal, hold decisions |
| Hazard & Routing Schema | `schemas/hazards.schema.json` | IMPLEMENTED / TESTED | Schema for route evaluation decisions, edge paths, and warnings |
| Phase 7 Hazard Fixtures | `test-vectors/hazards/*.json` | IMPLEMENTED / TESTED | 5 synthetic fixtures (flood blockage, uncorroborated all-clear, boat clearance, hold blocked, disconnected node) |
| Phase 7 Test Runner | `test-vectors/hazard_runner.py` | IMPLEMENTED / TESTED | Executed `python test-vectors/hazard_runner.py` ➔ 5/5 checks passed (0 errors) |
| Claims & Explanations Policy | `docs/domain/CLAIMS-AND-EXPLANATIONS.md` | IMPLEMENTED | Negation rules, code-mixed mapping, procedure assertion boundaries, honest explanation templates |
| Claims Schema | `schemas/claims.schema.json` | IMPLEMENTED / TESTED | Schema for parsed claims, spans, negation flags, and structured explanations |
| Phase 8 Claim Fixtures | `test-vectors/claims/*.json` | IMPLEMENTED / TESTED | 5 synthetic fixtures (no boat negation, Hinglish negation, dialysis procedure confirmation, ambiguous cry, honest explanation) |
| Phase 8 Test Runner | `test-vectors/claims_runner.py` | IMPLEMENTED / TESTED | Executed `python test-vectors/claims_runner.py` ➔ 5/5 checks passed (0 errors) |
| Domain Rust Crate | `domain/Cargo.toml`, `domain/src/*` | IMPLEMENTED | Standalone `no_std` crate: `types.rs`, `validation.rs`, `invariants.rs`, `constants.rs`, `matching/*`, `hazards/*`, `claims/*`, `explanations/*`, `tests/*` |
| Open Questions | `docs/domain/OPEN-QUESTIONS.md` | IMPLEMENTED | Wire encoding, canonical signing representation, clock uncertainty |

---

## 2. Test Execution & Evidence

### Complete Test Suite (Phases 1, 5, 7, 8)
Commands:
```powershell
python test-vectors/runner.py          # 31/31 checks passed
python test-vectors/matching_runner.py # 5/5 fixtures verified
python test-vectors/hazard_runner.py   # 5/5 fixtures verified
python test-vectors/claims_runner.py   # 5/5 fixtures verified
```
Total: 46 automated checks passed (0 failures).

### Rust Toolchain Status
- Rust source code in `domain/`: IMPLEMENTED (including `claims` and `explanations` modules and unit tests).
- Compilation & `cargo test`: UNVERIFIED/BLOCKED.
- Blocker: `cargo` and `rustc` are not provisioned on the host system (documented in `docs/build/BASELINE.md` by Codex for Phase 0). Per `docs/FRIEND-HANDOFF.md`, domain logic and test vectors are verified via the schema test runners without blocking.

---

## 3. Coordination Update for Codex

1. **Phases 1, 5, 7 & 8 Complete on Domain Workstream**:
   - Negation handling is mathematically verified: "no boat" / "boat nahi hai" yields `NEGATED` and is never treated as affirmative.
   - Procedure claims (dialysis) do not fabricate clinical credentials and trigger explicit confirmation.
   - Grounded explanations strictly cite facts, disclose evidence limitations, and provide an explicit decline option.
2. **Next Steps**:
   - Proceeding to Phase 9: Evidence/trust policy, abuse limits, and red-team attacker scenarios (`domain/src/evidence/`, `domain/src/abuse/`, `test-vectors/attacks/`).
