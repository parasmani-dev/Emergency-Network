> Ownership update: [Current ownership](CURRENT-OWNERSHIP.md) supersedes the older phase/path assignments below. Technical acceptance criteria remain applicable.

# Coordination contract v0 — platform/domain boundary

Status: provisional logical boundary. TEAM-SPLIT.md supersedes earlier ownership. Contributor owns Phases 1,5,7,8,9; Codex owns Phases 2,3,4,6,10 plus Phase 0.

## Fixed assumptions

- Android first, provisional Rust/Kotlin stack; BLE first.
- No operational server/account/internet requirement.
- Independent node stores; simulator environment is not a shared application database.
- Signatures prove key control, not person uniqueness, professional qualification or claim truth.
- ACK, human acceptance, confirmation and physical arrival are separate.
- Partitions can produce concurrent assignments; rejoin preserves evidence and explicit handovers.
- Preserve raw claims, source, uncertainty and unknowns. Use synthetic data initially.

## Boundary

Contributor develops the standalone domain/ crate: logical event types/structural validation, matching proposals, route/hazard policy, claim interpretation/explanation, trust/evidence and abuse-policy decisions.

Codex owns core/, android/, simulator/ and integration/: actual authentication/authorization, persistent reducer, BLE/crypto integration, queues, UI, rejoin and whole-chain evaluation.

All domain operations take explicit local input and return data/reasons. They do not secretly call a server, mutate the platform event store or mark a human accepted/arrived/resolved.

## Versioned examples first

Agree on a draft lifecycle and three synthetic event examples early. Distinguish incident/event/actor IDs, session/sequence, causal references, event type/version, bounded body, freshness and disclosure class.

JSON Schema/examples are for review and testing, not final radio encoding. Do not assume a logical event fits one packet. Binary encoding, cryptographic suite, numeric budgets and on-phone model/router choices need source/measurement evidence.

Use v0 fixtures as an initial boundary. Breaking changes introduce a new version; keep previous fixtures stable until adapters migrate. Each side may use explicitly marked test adapters while integration is pending.

## Review without idle time

Contributor shares transition/types drafts; Codex returns actual transport/key/size/build constraints. While a shared choice is pending, work on independent invariants/scenarios, matching tests, synthetic graphs, baseline parsing or simulator loss/restart tests.

Open issues live in docs/domain/OPEN-QUESTIONS.md. Do not invent clinical thresholds or claim globally optimal/exclusive dispatch. Complete integration gates remain mandatory even when standalone work can proceed.
