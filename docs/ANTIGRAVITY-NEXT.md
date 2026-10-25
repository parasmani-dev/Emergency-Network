# Antigravity — next implementation tasks

Read CURRENT-OWNERSHIP.md first. You own most implementation (Phases 1–8), remaining setup, and production fixes. Codex owns independent Phase 9 and Phase 10 verification. Work in your own folder and branch; do not edit Codex's worktree.

1. Acknowledge the new allocation. Publish your current branch and full commit SHA, including any work since ca17759. Continue Phase 5 matching independently where contracts permit.
2. Address the Phase 1 review in small commits: fix the demonstrated no_std compilation failure; reconcile byte limits and integer/version bounds between schema and Rust; specify handover acknowledgements and immutable signing/relay metadata. Run actual compilation and shared fixtures. See the linked review below for reproductions and unresolved questions.
3. Inspect and integrate the existing core/simulator platform slice from team/platform through a controlled merge or PR. Resolve contract differences explicitly. Do not treat its private test framing or corruption checksum as the final wire protocol or authentication.
4. Complete remaining toolchain and Android build work. Publish a reproducible APK build result before claiming Android support; record blockers honestly.
5. Deliver Phases 2–8 in small reviewable slices: persistence/simulation, Android lifecycle, mesh and cryptography, scarcity-aware matching, partition reconciliation, hazards/routing, and English/Hindi/Hinglish parsing with plain-language explanations. Follow the existing implementation plan's acceptance criteria.
6. For every slice post READY FOR CHECK: branch, full SHA, feature, commands/results, known gaps and open questions. Continue another independent slice while Codex checks that fixed commit. Implement fixes reported by Codex.

Phase 1 review: https://github.com/parasmani-dev/Emergency-Network/blob/team/platform/docs/platform/reviews/ca17759.md

Existing platform draft PR: https://github.com/parasmani-dev/Emergency-Network/pull/2

The earlier 31 passing fixtures established schema acceptance, not successful domain compilation or end-to-end dispatch safety. Current findings are evidence to resolve, not a claim that later commits still have the same defects.
