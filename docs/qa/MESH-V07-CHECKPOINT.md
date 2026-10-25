# Integrated mesh 0.7.0 verification

Combines main `ddb19bb` (including profiles/auth/reviews/alerts from `c2b3b68`) with contributor SHA `2ad3d8872ea5060a798636f3725c595104e45d93`, followed by the fixes below. User explicitly assigned implementation to Codex; work was reserved in issue #3 comment 6400069466. Antigravity's active worktree was not edited.

## Fixed defects

- Removed the invalid WITNESS identity event that threw before synchronization. Dedicated `EN-LINK-2` framing exchanges fresh 32-byte nonces, public keys and ECDSA proofs over a direction-bound transcript before any journal is shared. Replayed proofs fail; this proves key possession, not human identity or credentials.
- Duplicate simultaneous connections use authenticated device-key ordering, never hidden MAC parity. Both endpoints prefer the same physical direction. Candidate approval/handshake work is bounded and does not block the listener. Replacement closes only the old socket and cannot remove the replacement's state.
- Every new authenticated socket sends the complete bounded journal. A queue insertion is never counted as a write or delivery; actual frame counters increment only after a successful flush. Per-socket dedup is reset on reconnect. Storage receipts remain the only displayed storage evidence.
- Removed duplicate outgoing callbacks that would have bypassed source exclusion after merging profile changes.
- Repeated reports repair missing receipts when a process stopped after the report commit but before receipt creation. Android instrumentation reconstructs this exact persisted state and verifies one receipt after replay.
- Added handshake resource limits: 4 direct peer addresses, 8 concurrent candidates, 32 attempts per minute globally / 8 per address, 32 approved remembered devices per sharing session, finite retry budget and bounded handshake timeouts. Rejected fresh identities cannot grow rate-budget state without bound.
- Floating life jackets/wood no longer become boats. Adding Hindi no longer permits English partial-word matches (`boatload`, `craftsmanship`). An unavailable-object continuation cannot remain an offered boat. Negated overlapping claims cannot be replaced by longer affirmative matches. Unicode source spans remain intact.
- Profiles, device-lock gate, eligible interaction reviews, stage sounds, hazard sharing and UI disclosures remain integrated. Version code increases from 6 to 7; local event format and signing identity remain unchanged.
- Removed invented baseline/memory evidence from the language report. Synthetic repository examples are development regressions, not an independently sealed holdout. Rule scores are not calibrated probabilities or evidence of qualifications.

## Executed checks

| Check | Result |
| --- | --- |
| `python scripts/check_all.py --cargo <installed-cargo> --offline` | 99 Rust tests (10 core, 9 simulator, 60 domain, 14 transport, 6 native); 60 Python checks pass |
| `python scripts/build_native.py --cargo <installed-cargo> --offline` | ARM64 and x86_64 release JNI rebuilt from corrected source |
| `android/gradlew.bat -p android --offline --no-daemon testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug` | Build pass; 82 JVM tests pass; lint 0 errors / 58 warnings |
| `python scripts/run_device_checks.py --serial emulator-5556 --adb <installed-adb> --output docs/qa/mesh-v07-emulator-checks.json` | 17 real Android instrumentation tests pass, 55.256 seconds |
| `python scripts/verify_apk.py android/app/build/outputs/apk/debug/app-debug.apk` | Both expected ABI architectures and ELF 16-KiB alignment pass |
| `zipalign -c -P 16 -v 4 <apk>` / `apksigner verify <apk>` | Pass |

Environment: Java from Android Studio1 `jbr`; Android SDK at the user's AppData/Local/Android/Sdk; Rust +1.96.0 GNU with installed offline Cargo/Rustup homes; pinned NDK r28c. Initial Gradle invocation lacked ANDROID_HOME; corrected before verification. Two new language regressions first failed, then passed after fixes. Direct ADB instrumentation is reported, not Gradle's unavailable offline UTP runner.

New transport tests execute the same production handshake over bounded loopback streams, including replay rejection, both authenticated identities, fresh session transcripts, malformed versions and complementary duplicate direction selection. Production event writer tests cover failed writes, reconnect replay, duplicate suppression, real counters and unchanged signed profile frames. These tests do not emulate physical Bluetooth.

Machine-readable results: [summary](mesh-v07-verification.json), [Android execution](mesh-v07-emulator-checks.json), [language regression report](language-evaluation-report.json). Original failed review artifacts remain historical under `qa/review-2ad3d88/`.

## Installable artifact

- Version: `0.7.0-integrated-mesh`, code **7**; debug application ID `org.emergencynetwork.app.integrated`.
- Stable local copy: `emergency-network-integration/artifacts/EmergencyNetwork-integrated-mesh-0.7.0-debug.apk`.
- Size: **9,018,685 bytes**.
- SHA-256: `4dd5434ba04b5b3acac7380716c9225068407e9e70e80a02f99e2d1575ce92b7`.
- Update every phone together. The new link handshake intentionally rejects old versions before history sharing. Existing profiles, keys and journal data are preserved; do not uninstall or clear storage to upgrade.

## Remaining verification and scope

Physical A-B-C groups, triangle collisions, actual OEM Bluetooth reconnect behavior, configured phone PIN/biometric success and audible speaker behavior need phone checks. The older user-reported successful two-phone test does not verify this new transport. No physical radio, battery drain, peak-memory or zero-shot language acceptance claim is made.

The language engine remains finite phrase/context rules, not a general semantic model. End-to-end encryption through untrusted relays, production Sybil resistance, verified credentials, certified safe routing and a persistent background service remain outside this research build. Local lock intentionally stops sharing in the background. Lint warnings include tool/dependency updates, localization/style suggestions and existing lifecycle diagnostics; no blanket zero-bug claim is made.
