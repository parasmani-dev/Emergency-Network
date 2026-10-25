# Platform status

Date: 25 October 2026 (Asia/Calcutta)
Owner: Codex
Local branch: platform/phase-2-bootstrap; published workstream: team/platform
Current milestone: Phase 2 opaque-storage/byte-network foundation; Phase 0 upstream build investigation continues.

## Evidence

- COMPILED / TESTED: Rust 1.96.0 GNU Windows toolchain installed in ignored local cache; exact compiler reported 1.96.0 (ac68faa20 2026-05-25).
- TESTED: core crate: 10 passed, 0 failed.
- TESTED: simulator crate: 9 passed, 0 failed.
- TESTED: both crates pass Clippy with warnings denied and rustfmt checks.
- TESTED: demo reports node 3 missing the message before rejoin and receiving it after rejoin. Synthetic metrics: 94 transmissions, 18 link drops, 2 new receipts, 95 duplicate receipts, 6,016 wire bytes; these are not energy/radio measurements.
- CHECKED: monitoring script compiles as Python and reads published branch/status evidence.
- ISOLATED: platform files moved to their own worktree after concurrent domain files and a branch switch were observed in the original checkout. Contributor files were not changed or staged.

## Limits and pending work

- No domain schema is integrated. Core messages remain opaque bytes.
- No signature/encryption, real BLE, APK, human acceptance/state reducer, credential verification, route safety, device range or battery results are established.
- Journal checksum is noncryptographic corruption detection, not peer authentication.
- Phase 0 is NOT complete: pinned upstream host build was attempted and failed with exit 101 in native Windows import-library tooling; Android APK baseline remains unverified.
- GitHub Linux CI was independently observed successful for code commit 2482ec03c8e102e61e7d2b1484a526b5d819a47d: formatting, core/simulator tests, Clippy and demo all passed. Run: https://github.com/parasmani-dev/Emergency-Network/actions/runs/40174980740 . Later changes must be checked against their own run.
- Contributor's local draft exists, but its schema scenario checks do not establish dispatch semantics. Initial review is in DOMAIN-REVIEW.md; no full contract approval is implied.

## Next independent work

1. Complete/diagnose the pinned upstream host build and Android toolchain gaps.
2. Review/agree the domain contract and introduce an explicit platform adapter.
3. Implement actor-authorized dispatch state and its reordering/consent tests.
4. Continue Android/BLE only after reproducible build gates; physical tests remain separately labeled.

User role: see OWNER-TASKS.md for device inventory, fictional stories and demo choices. Published progress can be read with scripts/team_status.py; unpushed work is not inferred from remote branch inactivity.

Draft review: https://github.com/parasmani-dev/Emergency-Network/pull/2 . Not merged; not a Phase 0/2 completion claim.

## Domain checkpoint ca17759

Reviewed in an isolated detached checkout. Existing schema runner: 31/31 shape checks pass; the three documented event examples pass the schema. Actual domain Rust build: exit 101, E0433 at validation.rs:11 from the no_std/error-derive mismatch. Two schema-valid compact JSON fixtures exceed the declared 1,024-byte review ceiling; schema also accepts a sequence beyond u64. Integration is not approved. Detailed findings and next slices are in reviews/ca17759.md; contributor Phase 5 can proceed independently.
