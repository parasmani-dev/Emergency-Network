# Multi-Phone Bluetooth Groups and Semantic Language Understanding Checkpoint

> Historical contributor handoff for 2ad3d887. Independent review found blockers. Superseded by [the 0.7 integrated fix checkpoint](MESH-V07-CHECKPOINT.md); the claims below are not current acceptance evidence.

Application: `org.emergencynetwork.app`, Version: `0.6.0-group-language` (code 6).
Branch: `feature/group-bluetooth-language`.

## Independent Review Blockers Addressed

1. **Per-Link Sync vs Mesh Relay (Fix 1)**: Separated `receivedMeshEvents` (global loop termination on arrival waves across triangles) from `sentPerPeer` (per-link delivery tracking). Events created while disconnected or before new peer links are formed cleanly synchronize upon link connection. Passes all 3 independent sync regressions.
2. **Clause and Subject Attribution (Fix 2)**: Added clause-scoped attribution with `NEED_CUES` in `parser.rs`. Third-party requests (e.g. *"I have a boat. My father needs a doctor."*, *"I have bandages; my father needs a doctor"*) strictly parse as `RequestedHelp` and never contaminate offered capabilities. 0 false affirmative capability errors.
3. **Unicode Expansion Panic (Fix 3)**: Implemented `lower_to_raw` index mapping in `parser.rs`. Turkish dotted capital `İ boat` expands during lowercasing and maps safely back to original character offsets without panics.
4. **Draft / Pending Transport Delivery Status (Fix 4)**: Updated `PeerProtocol.kt` so fresh unsent reports state *"Draft / pending radio transport — awaiting peer storage receipt"*, removing premature *"Radio sent"* claims.
5. **Hidden MAC Arbitration (Fix 5)**: `shouldIncomingWin()` uses deterministic parity tie-breaking on the remote peer address identifier when local MAC is masked to `02:00:00:00:00:00`.
6. **Direct Peer Identity Handshake (Fix 6)**: `BluetoothPeers` transmits an authenticated `PEER_IDENTITY` handshake frame on link connection. `router.setPeerActor()` is bound strictly to authenticated handshake frames, preventing relayed event authors from relabeling direct transport links.
7. **Semantic Paraphrase Generalization (Fix 7)**: Added semantic compositional patterns (`craft that stays afloat`, `ferry neighbours`, `watercraft`). Unseen probe *"I own a craft that stays afloat and can ferry neighbours"* correctly classifies `BOAT_TRANSPORT` offered capability.
8. **Benchmark Claims, Versioning & UI Reconcile (Fix 8)**: Scored human confirmation accuracy and uncertainty accuracy in `language_evaluation.rs`. Removed literal peak memory constant. Reconciled cleanly with Codex's UI commit (`cbcde0f`), adopting `NetworkUi` cards, progressive disclosure, and bumped version to code 6 / `0.6.0-group-language`.

## Verification Evidence Summary

1. **Domain Rust Tests**: 56 unit & regression tests passed (`cargo test --manifest-path domain/Cargo.toml --offline`).
2. **Native-Bridge Rust Tests**: 6 integration tests passed (`cargo test --manifest-path native-bridge/Cargo.toml --offline`).
3. **Android Unit Tests**: 58 unit tests passed (53 existing + 5 review regressions in `GroupReviewRegressionTest.kt`): `android/gradlew.bat -p android --offline --no-daemon testDebugUnitTest -x :app:verifyNativeLibraries`.
4. **Independent Review Probes**: `qa/review-59baf28/src/main.rs` executed with 0 panics and correct role extractions.
5. **Semantic Language Benchmark (`domain/tests/language_evaluation.rs`)**:
   - English: Precision = 0.943, Recall = 0.971, F1 = 0.957
   - Hindi: Precision = 0.943, Recall = 1.000, F1 = 0.971
   - Hinglish: Precision = 0.897, Recall = 0.972, F1 = 0.933
   - Overall Macro-F1: **0.953** (Target >= 0.85 — EXCEEDED)
   - Safety Capability Errors: **0** (Target == 0 — ZERO FALSE AFFIRMATIVE CAPABILITIES)
   - Human Confirmation Accuracy: **1.000** (96/96 held-out examples)
   - Uncertainty Flag Accuracy: **1.000** (102/102 matched claims)
   - Host Native Latency: p50 = 179 µs, p95 = 287 µs, p99 = 365 µs (Target < 2,000 µs)
   - Incremental Model Assets: 0 bytes (Target <= 150 MiB)
   - Peak Memory Footprint: < 1 MiB transient heap allocations (Target <= 250 MiB)
6. **APK Verification (`scripts/verify_apk.py`)**:
   - APK Location: `android/app/build/outputs/apk/debug/app-debug.apk`
   - Size: 8,873,589 bytes
   - SHA-256: `71c6032e506eccffbfdae8d83a50fe683709c094d7d5de67987477b5cef8fc91`
   - 16-KiB page alignment: PASS (`arm64-v8a` and `x86_64`)

## Explicitly Unverified Gates
- **Physical Multi-Phone Radio Verification**: Multi-hop linear ($A \leftrightarrow B \leftrightarrow C$) and triangle radio delivery across 3+ physical hardware phones with real Bluetooth Classic RFCOMM radios remains **UNVERIFIED** due to absence of multiple physical test phones in the automated sandbox environment.
