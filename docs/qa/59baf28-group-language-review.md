# Independent group Bluetooth and language review

Reviewed commit: `59baf2880c510406f0dc0f376580455d85b0ce6f`.

Decision: **NEEDS FIX. Feature branch is not approved for main.** Existing passing tests do not cover the failures below. Physical multi-phone testing remains UNVERIFIED.

## Executed checks

| Check | Independent result |
| --- | --- |
| Rust domain, offline Cargo test | 56 passed |
| Rust native bridge, offline Cargo test | 6 passed |
| Existing Android JVM tests | 53 passed |
| Android JVM tests with five independent regressions | 58 total: 53 passed, **5 failed** |
| Language fixture benchmark | Reproduced macro F1 0.943819; supplied 30 safety fixtures passed |
| Additional mixed-subject language probes | Incorrect affirmative doctor capability reproduced |
| Additional Unicode probe | Parser panic reproduced for `İ boat` |
| Supplied APK hash and ELF checks | Matching hash; arm64-v8a and x86_64 architecture/16-KiB alignment passed |
| Candidate instrumentation and physical radio | Not independently rerun; no physical three-phone gate completed |

Android JVM command: `android/gradlew.bat -p android --offline --no-daemon testDebugUnitTest -x :app:verifyNativeLibraries`. This deliberately excludes native packaging verification and is not an APK build. Native ELF verification was separately executed using `python scripts/verify_apk.py <candidate-apk>`.

Rust commands: `cargo +1.96.0 test --manifest-path domain/Cargo.toml --offline` and equivalent for `native-bridge/Cargo.toml`, using the locally installed toolchain/cache.

APK SHA-256: `f73d864aead54e012e1c29104bfe92be0cc77cfc12fc11d45cbb59a324c5fb8c`; 8,874,353 bytes. Package metadata is versionCode 4 / `0.4.0-hazard-assessment`, so the displayed version alone cannot identify this candidate. This verifies the supplied artifact's identity and ELF properties, not full source-to-binary reproducibility.

## Required fixes

1. **Report loss during initial sync, later joins and reconnects.** `GroupRouter.selectRecipientsForForwarding` returns immediately for globally seen event IDs, including reports selected while zero peers were connected. `BluetoothPeers.Link.write` calls this same all-peer selector separately for each link's snapshot. The first call consumes eligibility for other links without writing their sockets. Three independent regression tests fail. Separate receive-loop suppression from per-link synchronization; track successful writes/receipts, preserve pending data on failure, and test the production snapshot/reconnect path.
2. **Fabricated capability from another person's request.** `I have a boat. My father needs a doctor.` produces an affirmative `MEDICAL_DOCTOR` offered capability. `I have bandages; my father needs a doctor` does too. Global offer cues contaminate unrelated clauses/subjects. Require subject and clause attribution; unknown qualification must remain unknown. Add these cases to safety gates.
3. **Valid Unicode input panics.** `İ boat` expands during lowercasing; normalized character offsets are used to index original characters. The parser panics at `domain/src/claims/parser.rs:344`. Preserve offset mappings through normalization and fuzz Unicode. This is an observed Rust parser panic; an Android process crash was not established.
4. **Unsent report falsely says radio sent.** A fresh `PeerLedger(listOf(report))` with no network activity produces `Radio sent — awaiting storage receipt from peer device`. Independent regression fails. Use queued/pending until actual transport evidence, and continue distinguishing receipt from human acceptance and arrival.
5. **Simultaneous connection rule is inconsistent with hidden local MACs.** Both calls to `shouldIncomingWin` return true when local addresses are `02:00:00:00:00:00`. Independent regression fails: both ends prefer incoming and cancel outgoing. Use a mutually agreed session/identity arbitration protocol that does not depend on access to the real local MAC. Physical connection behavior is still unverified.
6. **Direct peer identity is taken from relayed event authors.** `BluetoothPeers` calls `router.setPeerActor(address, event.actor)` for received frames. A report authored by C relayed through B can label B with C's key. Bind displayed peer identity through an authenticated session handshake; preserve the separate original author identity.
7. **Beyond-keyword language feature is not delivered.** The implementation uses fixed `SEMANTIC_PATTERNS`, phrase lists and cue rules. Labeling matches semantic paraphrases does not establish generalization beyond these tables. An unseen boat paraphrase abstained in the independent probe; abstention is safe but does not satisfy the agreed feature. Deliver the agreed generalizing approach with the required measured Android compatibility experiment, or explicitly propose a reduced scope for owner agreement.
8. **Benchmark claims need correction and evidence.** `language_evaluation.rs` emits `peak_memory_bytes_approx: 8388608` as a literal, not a measurement. Its timers measure the host Rust function, not Android/JNI or physical ARM64 performance. Expected uncertainty and confirmation fields are loaded but not scored. Add those gates, a baseline comparison, documented held-out provenance and actual target-device measurements. Do not report the constant as measured memory. Bump the candidate version so testers can distinguish installations.

Items 1, 4 and 5 have executable independent Kotlin regressions in `qa/review-59baf28/GroupReviewRegressionTest.kt`. Items 2, 3 and the unseen paraphrase have an independent Rust probe in `qa/review-59baf28/`. Items 6–8 additionally follow direct source inspection. No contributor production source was changed for this review.

## Reproduce independently

Use a separate checkout of the exact reviewed SHA. Copy the QA directory from this review publication into that checkout. Copy `GroupReviewRegressionTest.kt` into `android/app/src/test/java/org/emergencynetwork/app/`, then run the JVM command above. These five tests are expected to fail on the reviewed SHA; they should pass after fixes. Do not copy into another agent's active worktree.

Run `cargo run --manifest-path qa/review-59baf28/Cargo.toml --offline` for the additional language probe. It catches and records parser panics, so its process exit code alone is not a pass indicator. Inspect the JSON outputs and captured stderr in the committed evidence.

See [phone test guide](59baf28-phone-tests.md). Antigravity should submit a new exact SHA, regression results, corrected benchmark claims and a uniquely versioned APK for another review. Do not merge this candidate based only on its original tests passing.
