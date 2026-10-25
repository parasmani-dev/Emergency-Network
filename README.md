# Emergency Network

Android-first research prototype for decentralized emergency coordination over peer-to-peer radio links.

**Current status:** collaboration scaffold only. No application or combined upstream build has been verified. This is not an operational emergency service.

## Goal

Exchange bounded emergency requests without a required server or internet; track tentative capability/availability; obtain human acceptance; handle uncertain locations/hazards and partitions; evaluate adversarial behavior.

Cryptographic key control does not prove medical qualifications. Partitioned islands cannot promise globally exclusive dispatch. These limits must remain explicit.

## Parallel work

| Owner | Branch | Scope |
|---|---|---|
| Senior / Codex | `build/phase-0` | Reproduce foundation builds, inspect dependencies and toolchains |
| Protocol contributor | `protocol/phase-1` | Specify events, state transitions, threats, invariants and test vectors |

Read [team workflow](docs/TEAM-WORKFLOW.md), [friend handoff](docs/PHASE-1-HANDOFF.md), [coordination contract](docs/COORDINATION-CONTRACT.md), and [phase plan](docs/IMPLEMENTATION-PLAN.md).

## Proposed stack

Rust core + Kotlin Android shell. DisasterMesh is a candidate foundation, not yet accepted. Khoj is an algorithm reference. Model inference and embedded routing need separate experiments. Do not merge four upstream builds.

No runtime/build dependencies have been committed yet. Upstream code should be fetched using the pinned manifest, not copied into the root. Source licensing for new project code is pending an owner decision; upstream licenses remain unchanged.

## Evidence vocabulary

PROPOSED = design; IMPLEMENTED = code; COMPILED = successful recorded build; TESTED = identified test passed; DEVICE-VERIFIED = specified physical test passed; UNVERIFIED/BLOCKED = missing evidence or observed blocker.
