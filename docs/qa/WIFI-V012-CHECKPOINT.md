# Wi-Fi without connection codes — version 0.12.0

Base: `64dbc3a51b82a00c7c9b4ccd1c193c198472c4b9`. Work isolated in Codex's integration checkout. The exact published commit is recorded in the issue #3 completion handoff.

## Delivered

- Local only activity and navigation entry removed. Hub/Hazards/Command remain; old private prototype data is not erased or broadcast.
- QR generation/import, QR renderer and ZXing dependency/license assets removed. Original signed casualty events remain readable over the normal mesh.
- Offline shared-Wi-Fi/local-hotspot TLS transport with Android NSD discovery and manual local-IP/port fallback.
- Owner clarification honored: **no connection code**. First-use **Allow & remember** on both devices, then remembered-key reconnects. First-use physical identity remains unverified unless fingerprints are compared in person.
- Same immutable signed event stream and durable history across Bluetooth and Wi-Fi. Reconnect sends the bounded snapshot; per-socket deduplication and signed storage receipts retain their previous meaning.
- Existing reporter arrival code, helper entry and separate reporter confirmation remain. Wrong codes are rejected; network approval never asserts physical arrival or successful assistance.
- Per-link TLS encryption, fresh application-key proof bound to the ordered TLS certificate keys, mutual readiness before records, bounded sockets/queues/traffic and stalled-link closure. Wi-Fi approvals do not grant authority accreditation.
- Local-only hotspot creation uses Android-generated network credentials; these are ordinary OS Wi-Fi credentials, not an app verification code. The app still operates without internet or a cloud server.

[Phone setup, exact steps and limitations](../WIFI-AND-ARRIVAL.md).

## Verification executed

| Check | Evidence |
| --- | --- |
| Offline Android `testDebugUnitTest` | **114 passed**, 0 failures/errors/skips |
| APK and Android-test APK assembly | Passed |
| Android lint | 0 errors, 95 warnings (including unused legacy UI resources and compatibility deprecations) |
| Final complete actual Android instrumentation, `emulator-5556` | **34/34 passed**, 261.771 seconds |
| Targeted Wi-Fi instrumentation | 6/6 passed in 31.37 seconds before the final full run |
| `verify_apk.py`, `zipalign -c -P 16 4`, `apksigner verify --verbose` | ARM64 + x86_64 ELF/ZIP 16-KiB alignment and APK v2 signature passed |
| Final APK DEX inspection | Removed MainActivity, TriageQrDialog and QRCodeWriter descriptors absent |
| Rust/Python | Unchanged source from base; prior 118 Rust/60 Python checks inherited, not rerun for this Android-only change. Actual JNI remains exercised in final Android tests. |

New checks execute actual Android Keystore keys and mutually encrypted loopback TCP sockets, not a mocked transport. They cover withheld approval with zero journal delivery, explicit rejection, remembered reconnect and replay, three-node relay preserving IDs/signatures and signed receipts, wrong/correct arrival codes plus reporter confirmation, Android NSD registration/unregistration, and rejection of a valid application proof that lacks the TLS channel binding. JVM tests cover local-only address policy and matching/mismatched/missing channel bindings. UI checks confirm the three tabs and Wi-Fi controls.

### Failure found and fixed

The first live TLS tests failed before sharing approval. Android Conscrypt signs a prehashed ECDSA digest using `NONEwithECDSA`, while existing report keys authorize SHA-256 only. Existing keys were **not regenerated or broadened**. Dedicated TLS keys with the required digest authorization were added and cryptographically bound to the original application's fresh signed proof. Both ordered TLS public keys are included in the signed transcript. Original Bluetooth proof bytes remain unchanged when no TLS channel binding is supplied. The corrected live tests and complete suite passed.

One automatic permission-review attempt timed out during a diagnostic launch; the permitted retry succeeded. This was a tooling timeout, not a safety rejection or a test result.

### Commands

```powershell
android/gradlew.bat -p android --offline --no-daemon testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug
python scripts/run_device_checks.py --serial emulator-5556 --adb <Android SDK adb.exe> --grant-notifications --output docs/qa/wifi-v012-emulator-checks.json
python scripts/verify_apk.py android/app/build/outputs/apk/debug/app-debug.apk
zipalign -c -P 16 4 android/app/build/outputs/apk/debug/app-debug.apk
apksigner verify --verbose android/app/build/outputs/apk/debug/app-debug.apk
```

## Deliverable

- Version: `0.12.0-wifi-codes`, code `12` (the name refers to retained arrival codes; connections use no code).
- Application ID: `org.emergencynetwork.app.integrated`.
- Stable local APK: `artifacts/EmergencyNetwork-wifi-no-code-0.12.0-debug.apk`.
- Bytes: `9375715`.
- SHA-256: `4cf607fdac0faf353000d14896ebd32b981186b07564de2eb0b0ed8182e860c6`.
- Detailed machine evidence: `wifi-v012-verification.json`, `wifi-v012-emulator-checks.json`.

## Physical gate still open

The tests establish real Android TLS/protocol/storage/UI behavior and NSD API registration on one emulator. They do **not** establish wireless discovery between physical phones, OEM hotspot support, range/battery measurements or real multi-radio relay behavior. Wi-Fi Direct, automatic background networking and end-to-end relay encryption are not implemented. Use the phone guide to check the actual devices. No physical-radio or zero-bugs guarantee is made.
