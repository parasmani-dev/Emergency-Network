# Profiles, local authentication, reviews and alerts checkpoint

Android version code 6 / `0.6.0-profiles-alerts`; based on approved main UI commit `cbcde0f`. Antigravity's group/language candidate is not merged or approved by this work. Setup, peer event extension, review policy and physical phone steps: [Profiles and alerts](../PROFILES-AND-ALERTS.md).

## Executed evidence

| Check | Result |
| --- | --- |
| `testDebugUnitTest` | **60 passed, 0 failed**: 48 existing plus 12 new profile/review/lifecycle-alert checks |
| `assembleDebug`, `assembleDebugAndroidTest` | Successful |
| `lintDebug` | Successful: 0 errors, 56 warnings; no lint baseline or suppression of missing permissions introduced |
| ADB AndroidJUnitRunner on emulator-5556 | **OK (16 tests)**, 85.892 seconds |
| APK architecture and ELF 16-KiB alignment | ARM64 and x86_64 passed |
| SDK zipalign 16-KiB ZIP alignment and apksigner verification | Passed |

Build command: `android/gradlew.bat -p android --offline --no-daemon testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug`, using the installed Android Studio JBR and SDK. Existing native binaries/algorithms were unchanged.

Android commands: install the final app and test APKs with `adb -s emulator-5556 install -r`, grant this test app `android.permission.POST_NOTIFICATIONS`, then `adb -s emulator-5556 shell am instrument -w org.emergencynetwork.app.integrated.test/androidx.test.runner.AndroidJUnitRunner`. Direct runner execution avoids the previously uncached Gradle UTP dependency. Do not claim a passing Gradle connected task.

New JVM checks cover safe Hindi/English names, tamper rejection, two keys with identical names, out-of-order renames, conflicting profile forks, foreign-key rename attempts, completed-interaction/target/participant review constraints, duplicate/conflicting reviews, one-summary-contribution-per-reviewer, lifecycle alert stages, forged/wrong-code status suppression, out-of-order dependencies, receipt coalescing and quiet profile changes.

New emulator checks cover the actual first-use form (empty name rejection and Hindi name persistence without a new key), native Keystore/file-backed signed profile and rename synchronization across independent Android stores, premature/duplicate review rejection and completed-review persistence, visible Hub names across recreation, and actual posted notification content/visibility/public redaction with duplicate suppression. A no-device-credential lock test verifies content stays invisible, access remains locked and FLAG_SECURE is applied. The current unsecured emulator ran those conditional tests; successful configured PIN/biometric authentication was not entered or verified.

One earlier notification test incorrectly expected the system-controlled channel visibility override to equal PRIVATE. Android returned its no-override sentinel. The final test checks the actual posted notification's PRIVATE visibility and exact generic private/public text instead. An earlier lint run caught the missing USE_BIOMETRIC declaration; it was added and final lint passes. These earlier failed runs are not reported as passes.

## Final artifact

Local ignored build artifact: `artifacts/EmergencyNetwork-profiles-alerts-0.6.0-debug.apk` in the Codex integration checkout.

* Size: 8,927,976 bytes.
* SHA-256: `5a8821bfba6c78c7e68765ac049fa9418efec5f5db8f6eeb27c4f35c7c64c459`.
* Package: `org.emergencynetwork.app.integrated`.
* Sources/tests/docs go to Git; the local APK binary is ignored. Antigravity's active folder/APK are not overwritten.

## Remaining physical acceptance

Correct/wrong/cancelled PIN and enrolled biometric success on configured devices, OEM lifecycle behavior, actual audible output, notifications under user channel/DND settings, and real multi-phone radio propagation remain **UNVERIFIED**. The emulator proves channel sound configuration and notification payload behavior, not that a physical speaker was heard. Protected sharing pauses when the app locks in the background; this work does not add an always-on background mesh service.

Profile names and feedback are signed device claims, not verified people/credentials. Colluding/Sybil devices can manufacture apparent interactions; ratings do not establish safety or alter matching/hazard policies. All participating phones must update for new PROFILE/REVIEW event kinds; older stored events remain readable, but mixed-version compatibility is not provided.

For combined integration, preserve the native UI and new profile/session hooks, reconcile Antigravity's PeerProtocol/PeerSession/PeerActivity changes explicitly, and use a versionCode greater than 6. Re-run the full Android suite and physical group/semantic gates before approving the combined build.
