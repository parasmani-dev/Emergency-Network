# Production fix results

Source: a1007a833c72ab231de8339e99c11d48e8cad8b7 on fix/triage-contract, PR #6 into team/domain. Codex implemented the fixes under the user's explicit authorization. Android files and Antigravity's active checkout were untouched.

- Fixed-SHA schema/Rust differential harness: **55/55 agreements**, zero fixture expectation failures; all nine divergences recorded at 9dea846 corrected in this corpus. Report: a1007a8-contract-parity.json.
- Fixed-SHA external triage suite: **7/7 pass**, including all five previously failing requirements. Report: a1007a8-triage-checks.json.
- Production Rust suite: **55 tests pass**, including shared valid/invalid fixture execution, exact decimal sequence boundaries, snapshot conflicts and newer observation ordering.
- Standalone locked/offline cargo check: PASS.
- Five Python runners: **60 checks pass**.

Rust 1.96.0 GNU Windows, existing cached dependencies. External triage cases overlap production regressions; counts are not additive unique coverage. Codex testing its own production patch is not independent approval. The finite corpus does not establish universal schema equivalence or absence of all project errors.

Behavior and contract decisions: fresh distinct providers determine scarcity; repeated tags score once; newest local snapshots win and equal-time conflicts become UNKNOWN; unknown event fields are rejected; identifiers remain lowercase; optional clock epoch/uncertainty permit explicit unknown null; exact decimal integral sequence decoding retains the 2^63-1 bound. See docs/domain/TRIAGE-CONTRACT-FIX.md on the fix branch.

No new Android, BLE, encryption, lifecycle reconciliation, model-language or physical-dispatch claims are made. Antigravity should integrate PR #6 before consuming domain matching/validation in Android, while continuing the independent APK milestone.
