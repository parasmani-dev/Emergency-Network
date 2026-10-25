> Ownership update: [Current ownership](CURRENT-OWNERSHIP.md) supersedes the older phase/path assignments below. Technical acceptance criteria remain applicable.

# Contributor handoff — five-phase domain workstream

Read this first. It replaces the old Phase-1-only assignment.

## Context

We are building Emergency Network: an Android-first research prototype for victims and responders when internet/cell service fails. Peer radio carries fragmented/untrusted messages; GPS drifts, batteries run low, attackers make false claims, and islands disconnect/rejoin.

Example: "Need insulin for dad, ground floor flooded." We must preserve exactly what was reported and what remains unknown. Do not infer a diagnosis, dose, medical qualification or safe route.

Codex handles the platform workstream and integration review. You own five substantial phases: 1, 5, 7, 8, 9. You are implementing a testable domain library plus protocol documents and fixtures, not only writing a specification.

No combined app has been compiled yet. DisasterMesh is a pinned foundation candidate; Khoj is an algorithm reference. Language-model and routing runtimes remain experiments until verified. Do not copy four upstream projects into the app.

## Start

The repository may require signing into a permitted GitHub account. Ask the owner to invite your account if access is denied; an invitation must be accepted.

```powershell
git clone https://github.com/parasmani-dev/Emergency-Network.git
cd Emergency-Network
git fetch origin
git switch --track origin/team/domain
```

If already cloned, use git fetch origin then switch to team/domain. Commit/preserve existing work before switching. If this local branch already exists, do not recreate it.

Read README.md, AGENTS.md, docs/TEAM-SPLIT.md and docs/COORDINATION-CONTRACT.md. If links in this document cannot be opened, the same files are in the clone. Do not wait on browser links.

## Allowed files

You own:
- domain/**: standalone Rust library, module tests, local experiments and scripts
- schemas/** and test-vectors/**
- docs/domain/** and docs/phase-1/**
- docs/protocol.md, docs/threat-model.md and docs/invariants.md

Codex owns root configuration, upstream pins, scripts/, CI, core/, android/, simulator/, integration/ and platform/build/evaluation docs.

Your domain/Cargo.toml is yours. Root Cargo/Gradle files are not. Coordinate any new dependency; keep Android deployment in mind. Domain logic must be callable without BLE, Android, cloud services or a central database.

## Phase 1 — protocol and common types

Deliver:
1. docs/protocol.md: event list, actor permissions, state transitions, causal/expiry/replay semantics.
2. docs/threat-model.md: threat -> affected fact -> mitigation proposal -> limit -> scenario.
3. docs/invariants.md: stable IDs, examples and counterexamples.
4. schemas/events.schema.json plus README: bounded logical review format, not final wire encoding.
5. domain/ standalone crate: reviewed event types and structural validation. Authorization/state changes remain Codex-owned.
6. test-vectors/: valid shapes, invalid shapes and semantic scenarios.

Lifecycle: request -> offer -> accept -> confirm -> en_route -> arrived -> engaged -> resolved; explicit declined/expired/unreachable/canceled/disputed/handover behavior.

Separate radio ACK, human acceptance, confirmation and physical arrival. Silence means unknown. Preserve concurrent assignment facts. A self-reported arrival is not unquestionable proof.

First checkpoint: send a draft actor/transition table plus three example events early. While awaiting review, continue threat scenarios and invariant examples. Do not silently freeze or change shared types.

Tests: invalid schema, unauthorized actor scenarios, duplicate/out-of-order events, missing confirmation, restart/uncertain clock, two-island dispatch, cancellation after arrival, false arrival and two similar nearby households.

## Phase 5 — availability, matching and local triage

Suggested module: domain/src/matching/.

Inputs: incident claims, responder snapshots, equipment/resource constraints, availability age, explicit time and locally known competing incidents.
Outputs: ranked proposals, evidence/unknowns, exclusion reasons and scarcity/opportunity cost. Never a consent/assignment state mutation.

Implement:
- available/busy/resting/unknown and freshness handling;
- capability status (self-claimed/witnessed/evidence supplied), separate from actual qualification;
- eligibility and resource constraints;
- locally scarce-skill opportunity cost;
- re-offer proposal after decline/unavailability, without declaring a victim resolved.

Acceptance:
- sole known medic stays available for a visible compatible critical case rather than minor work;
- stale availability is not treated as confirmed availability;
- irrelevant/unsupported skill claims do not become verified eligibility;
- output says local ranking, not global optimality.

Use synthetic fixtures. Do not invent clinical urgency thresholds; make policy inputs explicit and document the need for qualified review.

## Phase 7 — uncertain location, hazards and routing policy

Suggested module: domain/src/hazards/ plus route-policy interface.

Start with a small synthetic graph. Model location region/source/age/uncertainty and hazard extent/source/age/uncertainty. Support conflicting observations, capability-specific no-go edges and hold/unknown/no-route outcomes.

A GraphHopper/other-router experiment is optional and must be isolated under domain/experiments. Codex owns Android/native integration. Do not add a server dependency or make a Java runtime mandatory before an embedded experiment succeeds.

Acceptance:
- worsening flood invalidates affected routes;
- uncorroborated all-clear cannot erase uncertainty automatically;
- spoofed point coordinates are not accepted as ground truth;
- no acceptable known route returns hold/no-route;
- stale/unknown hazards are explicit.

Synthetic graph tests are not proof of real flood safety.

## Phase 8 — capability interpretation and honest explanations

Suggested modules: domain/src/claims/ and domain/src/explanations/; experiments under domain/experiments/.

First implement deterministic baseline and factual templates. Build a synthetic/consented evaluation set with fragments, code mixing, negation, unseen vocabulary, conflicting claims and missing equipment.

Benchmark candidate local multilingual models separately. Report model source/license, offline loading, memory and latency; energy only if actually measured. Python tooling is allowed for experiments but is not automatically included in Android.

Outputs: tentative claims with raw-text provenance and uncertainty; one-line explanation drawn only from evidence and known limitations.

Acceptance:
- "no boat" is not "has boat";
- "can do dialysis" is not proof of credential/equipment availability;
- ambiguous text triggers unknown/confirmation;
- no cloud fallback or model download during offline evaluation;
- explanation does not fabricate distance, danger level or qualifications.

If model integration is blocked, finish baseline, fixtures, evaluation runner and explanation tests. Keep model results unverified until run.

## Phase 9 — evidence/trust, abuse policy and red-team pack

Suggested modules: domain/src/evidence/ and domain/src/abuse/; test-vectors/attacks/.

Implement pure policy functions with explicit local inputs:
- separate trust dimensions for claims, locations and forwarding;
- provenance/freshness/correlation caps; forty keys do not equal forty independent witnesses;
- ingress allow/defer/drop budgets with reason;
- bounded unknown-sender SOS allowance;
- attack scenario descriptions for forged credentials, decoys, Sybils, replay, corrupted signatures, poison hazards and resource drain.

Codex integrates actual signature checks, scheduling, queues and budget enforcement. Your unit-tested policy does not prove radio-level resilience until those adapters are exercised.

Acceptance:
- a key signature cannot certify someone as a nurse;
- colluding/repeated evidence is not counted as independent confirmation;
- bad traffic cannot request unbounded work through the policy;
- legitimate-call false rejects and attacker false accepts are recorded;
- no claim of complete Sybil/anonymity defense.

## Work order without unnecessary waiting

1. Draft event/transition contract and three examples.
2. Build Phase 1 types/fixtures and Phase 5 matching with explicit synthetic inputs.
3. Work on synthetic Phase 7 graphs and deterministic Phase 8 parsing/explanations while Codex builds Android/BLE.
4. Add Phase 9 policies and attack packs while Codex implements reconciliation.
5. Fix domain-owned integration defects and help validate domain outcomes during Phase 10.

Use adapters/fixtures when a platform interface is unavailable. Mark them clearly. Do not call an adapter a completed integrated feature. If a toolchain is missing, write fixtures/test specifications and local experiments that do not depend on it, and report the blocker.

## PR and validation

Use small independently reviewable PRs, starting with Phase 1 lifecycle/types/fixtures. Do not accumulate all five phases into one giant final PR.

For every PR:
- purpose and contract version;
- changed paths;
- exact checks run/results;
- what is still proposed or unverified;
- integration dependencies and open decisions.

Run the standalone Rust crate with:
```powershell
cargo test --manifest-path domain/Cargo.toml
```
This command is proposed until the crate/toolchain exist and the command succeeds. Do not claim tests passed without output.

Commit/push only your files:
```powershell
git status --short
# Stage only the existing files you changed within your assigned paths.
git diff --cached --stat
git commit -m "Add reviewed domain contract and fixtures"
git push -u origin team/domain
```

Open a draft PR to main and share its URL. Do not force-push, edit Codex-owned files or silently change the agreed contract. Later phase branches can start from reviewed main; keep the same ownership.

## First update to send Codex

"Phase 1 lifecycle draft and three events are ready at [PR/commit]. Open contract decisions: [...]. I am independently working on [threat fixtures/matching tests] next."

## Evidence rule

PROPOSED is not IMPLEMENTED; IMPLEMENTED is not COMPILED; COMPILED is not TESTED; TESTED is not DEVICE-VERIFIED. Preserve uncertainty and actual failure results.
