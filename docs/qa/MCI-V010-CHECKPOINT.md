# Offline casualty census 0.10.0 checkpoint

Implementation base: `2366c1ff92a518c1900f034011b31ec83a79ba71`. The published implementation commit containing this checkpoint is identified in the issue #3 completion handoff. Work was isolated in `emergency-network-integration`; Antigravity's active checkout was not edited.

## Delivered

- Rust adult START evaluator with explicit unknown answers, training acknowledgement, airway reassessment and pediatric/unknown-age exclusion.
- Deterministic causal census: duplicates, out-of-order updates, orphan dependencies, foreign-source updates and same-source forks.
- Additive signed peer events, retained original event bytes, bounded storage and version-gated links.
- Native Android assessment wizard with progressive questions, color-and-text categories, reason text and explicit signing confirmation. English, Hindi and Hinglish selection persists locally.
- Pinned Hub census, casualty category filtering, anonymous tag cards, source evidence and reassessment.
- Offline optical QR encoding of the complete signed frame, explicit copy and verified import through the durable journal. External offline QR reader required; no built-in camera scanner.
- Redacted observation/update notifications and a corrected save message that does not imply a per-tag radio receipt.
- Bundled Apache-licensed ZXing Core 3.5.3, with license included in the repository and APK assets. No runtime download or Internet permission.

See [policy, protocol and phone guide](../MCI-TRIAGE.md) for safety decisions and detailed limitations.

## Executed checks

Environment: Windows, Rust `1.96.0` GNU, Android Studio JBR 25, compile/target SDK 34, NDK `28.2.13676358`, emulator `emulator-5556`. Physical phones were not available for this run.

| Check | Result |
| --- | --- |
| `python scripts/check_all.py --cargo <local cargo.exe> --offline` | 115 Rust tests and 60 Python fixture checks passed |
| `python scripts/build_native.py --cargo <local cargo.exe> --offline` | ARM64 and x86_64 native libraries built |
| `android/gradlew.bat -p android --offline --no-daemon testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug` | 109 JVM tests, 0 failures/errors/skips; build passed; lint 0 errors, 68 warnings |
| First full `scripts/run_device_checks.py` | 26/26 passed in 214.672 seconds, before final badge styling/wording and added screen-to-sign test |
| Final full emulator run | 27/27 passed in 229.264 seconds on the final APK, including the complete wizard signing flow |
| `scripts/verify_apk.py`, Android `zipalign -c -P 16 4`, `apksigner verify --verbose` | Both ABIs/ELF/ZIP 16-KiB alignment and APK v2 signature passed |

The first restricted native test invocation failed its temporary-directory snapshot replacement check. The complete host suite was then run with normal permitted temporary-directory access and passed, including that check. OneDrive generated hard-link cache fallback warnings; these were not test failures.

The final instrumentation command is:

```powershell
python scripts/run_device_checks.py --serial emulator-5556 `
  --adb C:\Users\paras\AppData\Local\Android\Sdk\platform-tools\adb.exe `
  --grant-notifications --output docs/qa/mci-v010-final-emulator-checks.json
```

The explicitly selected emulator notification permission grant is also included in the existing CI emulator command, so the pre-existing notification test can run on a fresh emulator. It does not grant any physical phone permissions.

New tests cover adult clinical branches, unknown/pediatric gates, airway reassessment, constrained payloads, wrong claimed classifications, signature tampering, complete signed QR frame round-trips, duplicate delivery, causal updates and forks. Actual Android checks invoke the native library, use Keystore/AtomicFile, decode the rendered QR pixels, reorder updates across separate Android stores, and exercise the assessment screen through signing and saving.

## APK

- Version: `0.10.0-mci-triage`, code `10`.
- Application ID: `org.emergencynetwork.app.integrated` (existing debug identity preserved).
- Stable file: `artifacts/EmergencyNetwork-mci-triage-0.10.0-debug.apk` (ignored build artifact).
- Bytes: `10836756`.
- SHA-256: `aad2da0bc83cef6cfd2247483d76f4367cc7e3efd4b3672a2d5bb9ad3ad069b6`.

## Unverified and intentionally limited

This is not clinical validation, a death certification workflow, professional credential verification or a production MCI registry. Pediatric JumpSTART, physical-person duplicate reconciliation, cross-device reassessment delegation and fork-merge authoring are not implemented. Count is one anonymous person per tag; there are no free-text patient notes or PII fields. Source device signatures are still visible to approved group members.

Actual phone Bluetooth links, physical QR optics/scanning latency, real-world clinical usability, configured phone credential success and audible sound still need hardware checks. Existing foreground-only sharing, journal/per-device limits and absent end-to-end relay encryption remain. No physical radio, one-second scanning or zero-bugs claim is made.

## Visual check

Actual final emulator Hub after the passing wizard test; the displayed profile and single green casualty are synthetic test fixtures. The pinned census remains readable above the scrolling content.

<img src="images/mci-v010-hub.png" alt="Final emulator Hub with a pinned census showing one synthetic green casualty" width="320">
