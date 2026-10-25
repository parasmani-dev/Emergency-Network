# Visible clause correction — 0.11.0

Base commit: `cc8a64c8b05a2f313e20d1996a2eae5028821b8c`.

## Reproduction and correction

Owner input: `ground floor is flooded with water no medical assistance needed`.

Previously the outer clause splitter required punctuation or an explicit conjunction, and the report composer required a separate preview action. The report card then showed the original message while the interpretation was hidden in advanced evidence.

The corrected Rust output preserves exact source spans and separates:

1. `ground floor is flooded with water` → affirmed flood/water **observation**.
2. `no medical assistance needed` → medical assistance **explicitly negated / not needed**.

It does not infer a boat request, a medical offer, urgency, verified flooding or a safe route. The original signed report text remains unchanged.

The composer now interprets automatically after a 300-ms typing pause, with cancellation and stale-result protection. Normal report cards show a compact interpretation without opening advanced details. The full original clauses remain visible in the composer and evidence screen.

Equivalent implicit Hindi/Hinglish boundaries are covered. `ground floor par` remains a location phrase rather than splitting `par` as “but.” `I have no boat` stays a single negated clause. A negated medical availability statement without a need cue is no longer mislabeled “not needed.”

The parser remains a bounded deterministic phrase/grammar engine. This is not arbitrary-language zero-shot understanding; unknown clauses retain their source text and request clarification. Version 0.10.0 MCI features and Bluetooth sharing remain included. Wi-Fi transport is not implemented; Local only remains the separate, nonshared test screen. QR handover still uses an external offline QR reader followed by explicit signed-tag import.

## Verification

Final executed totals and APK hash are recorded in `visible-clauses-v011-verification.json` and `visible-clauses-v011-emulator-checks.json` after the final run. Commands:

```powershell
python scripts/build_native.py --cargo <local cargo.exe> --offline
python scripts/check_all.py --cargo <local cargo.exe> --offline
android/gradlew.bat -p android --offline --no-daemon testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug
python scripts/run_device_checks.py --serial emulator-5556 --adb <Android SDK adb.exe> --grant-notifications --output docs/qa/visible-clauses-v011-emulator-checks.json
python scripts/verify_apk.py android/app/build/outputs/apk/debug/app-debug.apk
```

The Android regression uses the actual report composer, types the exact owner sentence, checks automatic interpretation without pressing a preview button, saves it, and checks the normal report-card interpretation and original signature. JNI assertions also cover the matching Hindi/Hinglish sentences and medical-availability distinction.

Physical Bluetooth, camera optics, clinical validation and Wi-Fi transport are not established by these checks.

## Final result

118 Rust tests, 60 Python checks, 109 Android JVM tests and all 29 actual emulator checks passed (300.752 seconds). Android lint: 0 errors, 71 warnings. Both native ABIs, ELF/ZIP 16-KiB alignment and APK v2 signature passed. Physical radio was not retested.

APK: `artifacts/EmergencyNetwork-visible-clauses-0.11.0-debug.apk`, 9,504,564 bytes. SHA-256: `4645eff1f33801e10645b6a476fdf2c53c41787a194239ddd513a04e8bc9cada`. Update existing installations without uninstalling.
