# Simplified native UI checkpoint

Version code 5 / `0.5.0-clear-hub`, debug application `org.emergencynetwork.app.integrated`. Based on approved main `9207efc`; the rejected Antigravity group/language candidate was not merged. Source design and missing-feature tracking: [UI implementation](../design/UI-IMPLEMENTATION.md).

## Executed verification

* `android/gradlew.bat -p android --offline --no-daemon testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug`: successful; 48 JVM tests passed, no failures. Lint: 0 errors, 51 warnings, including dependency/API advisories and style/localization warnings. This is not a claim of a warning-free build.
* Installed both final APKs using `adb -s emulator-5556 install -r ...`, then ran `adb -s emulator-5556 shell am instrument -w org.emergencynetwork.app.integrated.test/androidx.test.runner.AndroidJUnitRunner`: **OK (11 tests)**, 40.903 seconds. Includes real JNI/storage, report creation, hazard reporting/assessment, Hindi resources, night contrast, activity recreation and new navigation/disclosure/session preservation coverage.
* The initial instrumentation run had one failure because an older test required the exact previous night background hex. The test now requires actual night configuration and the same foreground/background contrast minimum of 4.5; final run passes. The threshold was not lowered.
* Gradle `connectedDebugAndroidTest` could not resolve its uncached offline UTP output plugin. The Android test APK built successfully; the full suite was executed directly with AndroidJUnitRunner over ADB instead. Do not report the Gradle connected task as passing.
* `python scripts/verify_apk.py android/app/build/outputs/apk/debug/app-debug.apk`: arm64-v8a and x86_64 ELF architecture and 16-KiB load alignment passed. SDK `zipalign -c -P 16 4` and `apksigner verify` succeeded.
* Inspected the loaded native Hub screenshot for layout and visible primary action. The supplied HTML was source-inspected; browser rendering of its local URL was blocked, and no browser render verification is claimed.

Final local APK: `artifacts/EmergencyNetwork-clear-hub-0.5.0-debug.apk` in the Codex integration checkout; 8,796,613 bytes; SHA-256 `8ee1fe65daa9cc0c39a4402b68e997b9f97436b50a2ec9e6292012a05cb2fa30`. Binary build output is ignored by Git; source/tests/docs are published. Antigravity's active folder and its APK were not overwritten.

## Limits

These checks establish the UI and tested Android behavior, not physical multi-phone radio delivery. There was no new physical-phone group, battery, parser-generalization or route-safety verification. The existing research limits and the separate group/language blockers remain. Larger-system-text/complete TalkBack navigation are further manual acceptance checks, not claimed passes. New primary navigation retains the Hub activity/session while switching to the existing Hazards/Local activities; foreground sharing still requires the app to remain open.
