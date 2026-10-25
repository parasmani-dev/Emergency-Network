> Ownership update: [Current ownership](CURRENT-OWNERSHIP.md) supersedes the older phase/path assignments below. Technical acceptance criteria remain applicable.

# Team plan v2 — five phases each

This plan replaces the earlier arrangement in which the contributor only owned Phase 1. Phase 0 remains the foundation/build setup led by Codex; it is not counted among the ten product phases. Phases 1–10 are split five each. Equal phase count is not a promise of equal hours or complexity.

## Goal and current evidence

Build an Android-first research prototype for offline, decentralized victim/responder coordination using peer radio. Inputs, GPS, identity/capability claims and relays may be untrustworthy. Require explicit human acceptance and preserve concurrent dispatch evidence across partitions.

Current verified work: shared repository/scaffold, branch workflow, source pin inspection and initial environment checks. No successful host-core/APK build or integrated application is claimed. Phase 0 is incomplete.

## Allocation

| Owner | Phase | Concrete ownership |
|---|---|---|
| Codex / platform | 2 | Independent-node simulator, persistence and dispatch reducer |
| Codex / platform | 3 | Android interface, lifecycle and core bindings |
| Codex / platform | 4 | Encrypted BLE, bounded transfer and real relay integration |
| Codex / platform | 6 | Anti-entropy, concurrent dispatch reconciliation and handover |
| Codex / platform | 10 | Integrated evaluation, reproducible packaging and release dossier |
| Contributor / domain | 1 | Logical protocol, types, schemas, threats and invariants |
| Contributor / domain | 5 | Availability/capability matching, triage and scarcity policy |
| Contributor / domain | 7 | Location uncertainty, hazard policy and local route decisions |
| Contributor / domain | 8 | Code-mixed parsing experiments and grounded explanations |
| Contributor / domain | 9 | Trust/evidence policy, abuse limits and attacker scenarios |

Codex also owns Phase 0 provisioning/build reproduction and integration review. The contributor owns production policy code, not just documents. Hard runtime integration and physical tests are joint dependencies, with platform-owned adapters.

## File ownership

| Path | Owner |
|---|---|
| domain/** including domain/Cargo.toml and its lockfile if generated | Contributor |
| schemas/**, test-vectors/** | Contributor |
| docs/domain/**, docs/phase-1/**, docs/protocol.md, docs/threat-model.md, docs/invariants.md | Contributor |
| core/**, android/**, simulator/**, integration/** | Codex |
| scripts/**, .github/**, upstream-manifest.json, root build files/lockfiles | Codex |
| docs/build/**, docs/platform/**, docs/evaluation/** | Codex |
| Root README/AGENTS and shared team/contract/implementation documents | Codex maintains after discussion |

Contributor's initial Rust library is a standalone crate under domain/. No root Cargo workspace is assumed yet. Contributor may run cargo using --manifest-path domain/Cargo.toml. Codex later adds a platform-owned adapter and root workspace integration after checking that the domain crate remains testable. Python experiments may live under domain/experiments; Python is not automatically an Android runtime.

Neither person edits the other's files to fix an integration problem. Propose the change, let its owner implement it, or explicitly transfer ownership before editing.

## Initial module boundaries

These are logical operations to agree on, not existing implementations:
- validate_event_shape(event) -> structural result
- rank_candidates(incident, responder_snapshots, local_context) -> ranked proposals with evidence/reasons
- evaluate_route(graph, hazard_observations, location_uncertainty, capability) -> route/hold/unknown
- interpret_claim(raw_fragments, language_context) -> tentative claims + preserved source + uncertainty
- explain_proposal(proposal, evidence) -> factual one-line explanation
- evaluate_evidence(observations, local_history) -> separate bounded confidence/trust dimensions
- evaluate_ingress(metadata, local_budget) -> allow/defer/drop with reason

Codex owns signature/authorization enforcement, event persistence, state transitions, radio scheduling and UI. Contributor's outputs are proposals and policies; they cannot directly mark an assignment accepted, arrived or resolved.

Use explicit inputs for time, local knowledge and policy budgets. Domain code must not secretly access global state, network services, GPS, random global clocks or a central database.

## Versioned contract

Start with reviewed synthetic JSON fixtures and a small Rust-facing contract. JSON is a development/interchange format, not a commitment to radio wire encoding. Contributor drafts stable types early; Codex reviews transport/crypto compatibility.

- Use a version field and document compatibility.
- Preserve source text, unknowns, provenance and uncertainty.
- Do not equate a key with a person, a heartbeat with capability, or an ACK with consent.
- Field removal/meaning changes require a new contract version and shared review.
- Keep v0 fixtures intact while developing v1; do not silently rewrite shared expectations.
- Numeric resource bounds are provisional until measured.
- Protocol, policy and clinical judgments are distinct. Do not invent medical thresholds.

## Parallel schedule and fallback work

| Checkpoint | Codex works on | Contributor works on | Useful work if integration is blocked |
|---|---|---|---|
| A | Phase 0 toolchain/build probes; Phase 2 simulator skeleton | Phase 1 event list, actor/transition table, fixture draft | Both write/read interface examples; contributor also drafts threats and invariants |
| B | Phase 2 stores/reducer against a clearly marked fixture adapter | Phase 1 standalone types/validation; Phase 5 pure matching | Contributor tests matching with local fixtures; Codex tests loss/restart/dedup independently |
| C | Phase 3 Android shell and Phase 4 BLE | Phase 7 synthetic graph/hazards; Phase 8 parsing/explanations | Contributor runs local policy/model benchmarks without Android; Codex tests fake transport adapter |
| D | Phase 6 rejoin, duplicates and arrived protection | Phase 9 evidence/trust/abuse policies and attacker fixture pack | Contributor tests policy limits locally; Codex runs partition/reconciliation tests |
| E | Phase 10 integrated chain, device/energy measurements, packaging | Validate domain behavior, fix owned defects, review domain results | Both preserve explicit unverified hardware/results rather than inventing success |

Dependencies still exist. Independent fixtures/adapters prevent avoidable waiting, not all waiting. A simulated adapter must never be reported as a verified integrated or physical feature. If a build is blocked, choose the next independent task in the table and record the blocker.

## Definition of completion

A phase is complete only when its documented acceptance checks pass in the intended scope. Unit-tested policy alone does not finish hazard-safe Android routing or enforced radio abuse limits. Phase 7/8/9 integration is accepted after platform adapters and full-chain checks exist; contributor can move to independent work while those checks are pending.

Evidence labels: PROPOSED, IMPLEMENTED, COMPILED, TESTED, DEVICE-VERIFIED, UNVERIFIED/BLOCKED. Record exact commands/results. No 90% coverage or safety claim from a component checklist.

## Branch/PR workflow

- New long-lived workstreams: team/platform and team/domain.
- Old build/phase-0 and protocol/phase-1 are retained; they are superseded as ongoing workstreams, not deleted.
- One person owns each workstream. Do not push to the other person's branch.
- Use small commits and open draft PRs early. A draft may contain failing checks clearly marked.
- Phase 1 starts with a small lifecycle/types/fixtures PR; later domain phases should be independently reviewable.
- For clean subsequent phase PRs, create feature branches from updated main (for example domain/phase-5-matching or platform/phase-4-ble), keeping the same path ownership.
- Merge reviewed contracts and working slices frequently; do not postpone integration until five phases are finished.
- Refresh from main before starting each new slice. Never force-push shared branches.
- Root configuration/CI changes go through Codex.
- Repository branch protection has not been configured; these are workflow rules, not enforced permissions.

## Communication

Each update: what changed, files/contract version, command/results, blocker, next independent task. Share PR URLs or a commit reference.

Review gates concern shared contracts and safety semantics. They should not freeze unrelated work. Neither participant can promise globally optimal triage or exactly-once physical dispatch across disconnected islands.
