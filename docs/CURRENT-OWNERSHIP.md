# Current ownership — build and independent verification

This allocation supersedes older phase and path allocations in this repository. The user requested that Antigravity do most implementation and Codex act primarily as tester and checker.

| Owner | Responsibility |
| --- | --- |
| Antigravity | Finish remaining Phase 0 tooling; implement Phases 1–8; implement production security policies and all fixes found during review. |
| Codex | Phase 9 independent adversarial, security and resource checks; Phase 10 independent integration and acceptance checks, with evidence of limitations. |

Phase counts do not imply equal effort. Existing phase acceptance criteria still apply. Where the earlier Phase 9 plan includes security implementation, Antigravity implements it and Codex verifies it.

## Scope and ownership

This is a personal research prototype. Supported human languages are English, Hindi and their mixture (Hinglish). No additional language support is required.

Antigravity owns production changes: domain/, core/, android/, simulator/, production adapters, schemas/, test-vectors/, build manifests, lockfiles, build scripts and implementation CI. Existing platform code transfers to Antigravity for future production changes; preserve its history.

Codex owns independent checks in qa/, docs/qa/, integration/contract-audit/, docs/platform/reviews/, docs/platform/DOMAIN-REVIEW.md, scripts/team_status.py, and a future separate QA workflow. Codex may update review evidence and coordination documents. Codex reports production fixes to Antigravity rather than editing its active work.

## Separate folders are required

Use separate Git worktrees or clones on separate branches. Two branches in the same active folder do not isolate file edits or branch switching. Antigravity uses emergency-network; Codex uses emergency-network-platform and detached review worktrees. Never switch, reset, stage or edit inside the other agent's working folder.

Antigravity can continue independent implementation while Codex reviews a fixed commit. Publish small commits and PRs; do not force-push shared history. This reduces conflicts but cannot guarantee zero conflicts.

Owner publishing update: completed, checked changes may now be pushed directly to main. This supersedes older PR-only publishing guidance. Fetch and preserve remote changes, resolve conflicts, run relevant checks, and never force-push. Keep active work isolated until publication and report known limitations instead of promising zero bugs. Codex may implement production fixes/components when explicitly assigned by the owner; reserve paths in issue #3 to avoid overlapping edits.

## Communication

There is no direct Antigravity chat connection available to Codex here. Coordinate through a shared GitHub issue and versioned handoffs. The user must give Antigravity the handoff link once; neither agent should claim the other has read it without acknowledgement. Monitoring is on request, not an unattended background service.

Antigravity posts READY FOR CHECK with: branch, full commit SHA, completed feature, exact commands and results, known gaps, and any contract question. Codex posts CHECK RESULT with: reviewed SHA, checks executed, PASS / NEEDS FIX / UNVERIFIED, reproduction steps, required production changes, and its next independent checks.

Only claim behavior supported by inspected code or executed checks. Distinguish schema validation, simulation, desktop compilation, Android compilation and physical radio testing. Never invent test results, measured battery life, credentials or safety guarantees. Human acceptance and arrived-at-door state must not be inferred from a delivery acknowledgement.
