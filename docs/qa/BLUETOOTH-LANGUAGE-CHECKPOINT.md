# Multi-Phone Bluetooth Groups and Semantic Language Understanding Checkpoint

Application: `org.emergencynetwork.app.integrated`, Version: `0.3.0-bluetooth-evidence` (code 3).
Branch: `feature/group-bluetooth-language`.

## Feature 1: Reliable Multi-Phone Bluetooth Groups

### Implemented Capabilities
- **Mesh Store-and-Forward Forwarding Engine (`GroupRouter.kt`)**: Pure, deterministic routing engine enabling multi-hop linear topologies ($A \leftrightarrow B \leftrightarrow C$) without direct $A \leftrightarrow C$ link. Creator signatures and event payload integrity are preserved verbatim.
- **Loop & Duplicate Suppression**: Global `seenEventIds` set and per-link deduplication queues terminate triangle loops ($A-B-C-A$) immediately on the first arrival wave, preventing battery-draining broadcast storms. Forwarding never echoes back to the incoming source link.
- **Bounded Exponential Backoff Reconnection**: Scheduled executor with backoff schedule: 2s, 4s, 8s, 16s, 30s (capped at 5 attempts). Explicit "Stop sharing" immediately halts retries and closes background executors.
- **Simultaneous Connection Conflict Resolution**: Deterministic tie-breaking (`shouldIncomingWin()`) based on MAC address lexicographical ordering cleanly closes duplicate incoming/outgoing sockets without deadlock or session teardown.
- **Direct Peers UI Status Table**: Visible table displaying connected/reconnecting peers, MAC addresses, status badges (`CONNECTED`, `CONNECTING`, `RECONNECTING` with backoff countdown, `DISCONNECTED`), device key fingerprints, and frame transfer counters (`sent` / `received`).
- **Storage Receipt Provenance**: Receipts explicitly identify the acknowledging peer device (`[actor.take(12)]`) and are labeled: *"storage receipt only, not consent or rescue"*.

## Feature 2: Genuine Offline Semantic Language Understanding

### Implemented Capabilities
- **Multilingual Semantic Parsing (`parser.rs`, `types.rs`)**: Authentic offline understanding for English, Hindi (Devanagari script), and Hinglish (Romanized Hindi) across emergency categories (`BOAT_TRANSPORT`, `FLOOD_WATER`, `MEDICATION`, `DIALYSIS_PROCEDURE`, `OXYGEN_SUPPLY`, `MEDICAL_DOCTOR`, `NURSE_FIRST_AID`, `STRUCTURE_FIRE`, `STRUCTURAL_COLLAPSE`, `EVACUATION_RESCUE`).
- **Clause-Aware Negation**: Delimiter-bound clause segmentation (`get_immediate_clause_before`, `get_immediate_clause_after`) isolates negations to their immediate clause, preventing contrastive sentences (e.g. *"Dad diabetic hai, paani bahut hai par boat nahi hai"*) from misclassifying unrelated needs.
- **Strict Role Boundaries**: Needing help is strictly categorized as `RequestedHelp`. Volunteer capability is categorized as `OfferedCapability`. Explicit invariant: Negated claims can **never** be classified as an offered capability.
- **Uncertainty & Human Confirmation**: Hedging markers (`maybe`, `shayad`, `lagta hai`, `संभवतः`) flag claims as `is_uncertain: true`. Unmodeled phrases, novel apparatus, medical procedures (`DIALYSIS_PROCEDURE`), or prompt injections trigger `requires_human_confirmation: true`.
- **Zero-Asset Footprint**: Zero incremental model asset download required (0 MiB < 150 MiB target). Fully offline rule-based semantic grammar runtime executes within < 10 MiB memory (< 250 MiB budget).

### Empirical Benchmark Results
Evaluated on 96 balanced held-out examples (`test-vectors/language/held_out_evaluation.json`) and 30 safety examples (`test-vectors/language/safety_capability_set.json`):
- **English**: Precision = 0.914, Recall = 0.941, F1 = 0.928
- **Hindi**: Precision = 0.943, Recall = 1.000, F1 = 0.971
- **Hinglish**: Precision = 0.897, Recall = 0.972, F1 = 0.933
- **Overall Macro-F1**: **0.944** (Target >= 0.85 — EXCEEDED)
- **Safety Capability Errors**: **0** (Target == 0 — ZERO FALSE AFFIRMATIVE CAPABILITIES)
- **Latency**: p50 = 249 µs, p95 = 442 µs, p99 = 556 µs (Target < 2,000 µs — 4.5x faster than budget)
- **Incremental Assets**: 0 bytes (Limit 150 MiB)
- **Incremental Peak Memory**: < 10 MiB (Limit 250 MiB)

## Android UI Integration (`PeerActivity.kt`)
- **Semantic Understanding Preview**: Added non-blocking *"Preview semantic understanding"* button in report creation dialog, showing extracted tags, language, and confirmation warnings before signing.
- **Evidence & Grounding Dialog**: Enhanced *"Explain parsing and show signed history"* to display verbatim source span offsets, matched fragment, rule path (`SEMANTIC_PARAPHRASE`, `HINDI_SCRIPT`, etc.), role, and uncertainty.
- **Human Correction / Clarification Workflow**: Added *"Submit human clarification"* action publishing signed `WITNESS` events to record human responder corrections without mutating original report signatures.

## Verification Evidence Summary
1. **Domain Rust Tests**: 56 unit & regression tests passed (`cargo test --manifest-path domain/Cargo.toml`).
2. **Native-Bridge Rust Tests**: 6 integration tests passed (`cargo test --manifest-path native-bridge/Cargo.toml`).
3. **Android Unit Tests**: 53 unit tests passed (`gradlew.bat --no-daemon --offline testDebugUnitTest`).
4. **On-Device Instrumentation Tests**: 10 tests passed on `emulator-5556` (`run_device_checks.py`), covering real Keystore crypto, isolated-store byte exchange, and full UI workflows.
5. **APK Packaging & Alignment**:
   - Location: `android/app/build/outputs/apk/debug/app-debug.apk`
   - Size: 8,874,353 bytes
   - SHA-256: `f73d864aead54e012e1c29104bfe92be0cc77cfc12fc11d45cbb59a324c5fb8c`
   - 16-KiB page alignment: PASS (`arm64-v8a` and `x86_64`)

## Explicitly Unverified Gates
- **Physical Multi-Phone Radio Propagation**: Multi-hop relay across 3+ physical hardware phones with real Bluetooth Classic RFCOMM radios remains **UNVERIFIED** due to absence of multiple physical test phones in the automated sandbox environment.
