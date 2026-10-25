# Android integration checkpoint — 2026-10-25

## Result

Antigravity delivered a real Android interface. It is now connected to real Rust input interpretation and bounded persistent local state through JNI. This checkpoint integrates published platform, domain, transport and Android work in a separate checkout; it does not change Antigravity's active folder. Codex implemented the integration fixes under the owner's explicit assignment, so this is implementation verification, not an independent approval of Codex's own code.

The app is **Emergency Network Local**, application ID `org.emergencynetwork.app.integrated`, version `0.2.0-local-integration` (code 2). The separate ID prevents older milestone builds from overwriting it during parallel development. Only synthetic reports were used in emulator evidence.

## Executed checks

| Check | Result |
| --- | --- |
| `python scripts/check_all.py --cargo <local-cargo> --offline` | 94 host Rust tests and 60 Python fixture checks passed; all five crates checked |
| Native bridge formatting and Clippy with warnings denied | Passed |
| `python scripts/build_native.py --cargo <local-cargo> --offline` | ARM64 and x86_64 Android shared libraries built with NDK r28c |
| `gradlew.bat --offline --no-daemon testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest` | Successful; 15 unit tests passed; lint zero errors and 30 advisory warnings |
| `python scripts/run_device_checks.py --serial emulator-5556 --adb <sdk-adb> --output docs/qa/android-emulator-checks.json` | Five actual Android 14/x86_64 instrumentation tests passed on the isolated app ID |
| `python scripts/verify_apk.py android/app/build/outputs/apk/debug/app-debug.apk` | Both ELF architectures and 16-KiB load alignment passed |
| SDK `zipalign -c -P 16 4` and `apksigner verify` | Passed on the final APK |
| Installed package inspection and screenshot review | Version code 2 confirmed; local-only messaging, original Unicode, no fake ACK and readable controls verified |

Direct adb instrumentation was used. An earlier offline Gradle connected-test attempt lacked optional UTP dependencies; it is not reported as passing. CI is configured separately and its result must be checked on the published commit. The first run failed before app compilation because setup-android defaults to the obsolete SDK package `tools`; the workflow now explicitly installs `platform-tools` instead.

## Exact local APK

`artifacts/EmergencyNetwork-integrated-debug.apk` (ignored build artifact), 8,664,195 bytes.

SHA256: `cd0cf41a125487db2042f8c0b4643be1bc977bcc2421bf7bafdef6f497b95785`.

The local debug signature can differ from CI's debug signature. Do not delete existing app data to bypass a signature mismatch. [Phone installation and ten checks](../PHONE-CHECKLIST.md).

[Machine summary](android-integration-summary.json) · [Actual emulator result](android-emulator-checks.json) · [Home screen](images/android-integrated-home.png) · [Incident screen](images/android-integrated-incidents.png) · [Identified issues and fixes](../build/ANDROID-INTEGRATION.md).

## Remaining work

- Physical ARM64 phone runtime and usability checks. ARM64 is compiled and packaged, not yet runtime tested.
- Live BLE discovery, permission flow, peer transport, acknowledgement and measured battery behavior.
- Canonical signing, authenticated encryption, replay defense and encrypted storage. Current local storage is app-private plaintext with backup/transfer excluded.
- Full event lifecycle reducer, partition reconciliation, real responder discovery/matching and hazard-aware dispatch integration. Startup matching and framing checks use fixtures.
- Broader novel-language/medical parsing; current parser is a finite English/Romanized-Hindi baseline. Hindi text is preserved and the interface is localized.
- Local archive/export workflow beyond the bounded 50-incident prototype.

No check here establishes safe real-world rescue operation or zero bugs.
