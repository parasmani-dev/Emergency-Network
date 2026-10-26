# 0.13 relief handoff checkpoint

Base: `72004ecbd784bacdecda959e26cd98fc76d97bb2`. Final source commit is identified in the publishing commit and issue #3 handoff, not recursively embedded in this document. Version: `0.13.0-relief-handoff`, code 13; application ID `org.emergencynetwork.app.integrated`.

## Verified

- `android/gradlew.bat -p android --offline --no-daemon testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug`: PASS. 116 JVM tests, zero failures/errors/skips; lint zero errors, 97 warnings. Existing compatibility/resource warnings remain; foreground sharing intentionally holds a wake lock until Stop, and the shared journal singleton uses application context, not activity context.
- `python scripts/run_device_checks.py --serial emulator-5556 --adb <SDK>/platform-tools/adb.exe --grant-notifications --output docs/qa/relief-v013-emulator-checks.json`: actual Android full suite **39/39 PASS**, 240.763 seconds. BLUETOOTH_CONNECT/SCAN/ADVERTISE were explicitly granted on this emulator before running the new service test; the emulator adapter was enabled. No physical peer was present.
- Final added visible-camp/secondary-Wi-Fi UI regression: `python scripts/run_device_checks.py --serial emulator-5556 --adb <SDK>/platform-tools/adb.exe --grant-notifications --test-class org.emergencynetwork.app.ReliefHandoffDeviceTest,org.emergencynetwork.app.WifiTransportDeviceTest --output docs/qa/relief-v013-targeted-checks.json`: **12/12 PASS**, 58.27 seconds. 40 distinct Android tests across the full and focused runs; do not sum overlaps as 51 unique tests. Application APK bytes/hash are identical across both runs; only the test APK gained the final regression.
- Actual Android Bluetooth adapter RFCOMM listener plus connectedDevice foreground service stayed running after ActivityScenario closed Hub, retained the same radio after reopening, and stopped via the notification's STOP action path. This is service/listener lifecycle evidence, **not a physical Bluetooth radio connection** or screen-off throughput measurement.
- Four independent Keystore identities, isolated durable journals and actual TLS loopback transports formed A–B–C–D. Reports and advisories reached D with unchanged source bytes; three distinct advisory receipts returned to A. D generated the readable official summary. This is real socket/JNI/Android integration on one emulator, **not four physical phones**.
- Received camp card visible without expanding a disclosure; unapproved source remains UNVERIFIED. Community Wi-Fi connect button hidden under optional disclosure. FileProvider served ZIP containing readable REPORTS.txt, signed ledger.json and README.txt.
- `python scripts/verify_apk.py android/app/build/outputs/apk/debug/app-debug.apk`: ARM64 and x86_64 ELF architecture / 16 KiB alignment PASS. SDK `zipalign -c -P 16 4` PASS. SDK `apksigner verify --verbose` PASS, v2 signature.
- `git diff --check`: PASS. No Rust/native source changes: previous 118 Rust/60 Python checks are inherited, not claimed rerun.

## Deliverable

`artifacts/EmergencyNetwork-relief-handoff-0.13.0-debug.apk` (local ignored artifact, not a committed binary). **9,381,324 bytes**, SHA-256 `6fe3a97bf1bc5d5f310d2e931174c48b98bb98e6ccd53822a8da56e6fbc80fa4`. Update all phones without uninstalling or clearing data.

## Limits

See [phone checks and implementation scope](../RELIEF-HANDOFF-V013.md). No claim of physical multi-phone radio reliability, OEM background survival, measured power use, actual hotspot creation across hardware, official recipient receipt, or operational camp verification. Wi-Fi remains shared router/hotspot operation, not Wi-Fi Direct or long-range ad-hoc mesh; it stops when Hub is destroyed. Bluetooth intentionally continues approved sharing through the foreground service until stopped, but Android force-stop/reboot/Bluetooth-off/process termination can end it. No government upload endpoint or automatic dispatch is introduced. User-approved Android sharing is a handoff, not acknowledgement.
