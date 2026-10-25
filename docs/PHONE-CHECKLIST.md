# Previous local integration checks

For the current version 0.3.0 Bluetooth workflow, use [the Bluetooth multi-phone guide](BLUETOOTH-TEST.md). The checks below describe version 0.2.0 and its separate local-only screen, retained inside the new app.

# Test the integrated app on your Android phone

## What this build is

This is a real Android interface connected to a real local Rust JNI library. It can save local reports, preserve English/Hindi/Hinglish text, record your acceptance/decline/arrival and restore saved state after restart. Local parsing uses the Rust domain library; startup checks also execute real event validation, matching, storage and fragmentation/reassembly. Matching startup tests are synthetic, not discovery of real responders.

It does **not** yet transmit reports to another phone, summon help, prove medical credentials, encrypt radio traffic or reconcile disconnected dispatches. “Saved” means saved on your phone. No successful radio acknowledgement is invented.

## Install

- Use a 64-bit ARM Android phone running Android 8.0/API 26 or later. ARM64 and x86_64 are packaged; 32-bit-only phones are unsupported in this build.
- Copy the integrated debug APK from `android/app/build/outputs/apk/debug/app-debug.apk` or the prepared `artifacts/EmergencyNetwork-integrated-debug.apk` to your phone and open it. Android may ask you to allow installation from that source.
- The application ID is `org.emergencynetwork.app.integrated`; version is `0.2.0-local-integration` (code 2).
- Open **Emergency Network Local**. Its separate app ID allows the earlier milestone build to remain installed.
- Install only the main app APK, not the separate androidTest APK.
- If Android reports a signature mismatch, stop and report it. Do not uninstall an existing build containing data merely to bypass the error: uninstalling clears its private data. CI and local debug builds may use different debug signing keys.

The local artifact path is ignored by Git. CI also produces a debug APK artifact; the source remains reproducibly buildable using the instructions below.

## Ten checks to perform

Use fictional test reports, not actual emergencies or private patient data.

| Step | Try this | Expected result |
| --- | --- | --- |
| 1 | Open the app | Input form and local incident list appear; local engine becomes ready |
| 2 | Leave the report empty and save | It refuses empty input |
| 3 | Enter `TEST: Need a boat near Gate 2` and leave location empty | Saves locally without inventing coordinates or distance; location is shown as unknown |
| 4 | Enter a Hindi or Hinglish report | Original text is preserved |
| 5 | Inspect delivery/acceptance labels | No radio receipt and no acceptance are claimed automatically |
| 6 | Tap Accept and cancel the confirmation dialog | Incident remains unaccepted |
| 7 | Confirm Accept, then Report Arrived | Local acceptance and protected arrival are recorded in order |
| 8 | Decline a different open incident | It remains open and is marked declined on this phone |
| 9 | Rotate, close/force-stop, and reopen the app | Saved reports and accepted/arrived state remain |
| 10 | Try Hindi system/app locale, dark mode and a larger font | Labels remain understandable; incident input stays readable |

Report your phone model, Android version, failing step, exact message and a screenshot with any private information removed. No real movement or hazardous exercise is required.

## Current limits

- At most 50 local incidents; this build does not yet have archive/delete/export screens.
- Reports are stored in app-private local files, with cloud backup and device transfer excluded. Storage is not yet encrypted at rest. Rooted/compromised devices remain outside any privacy guarantee.
- No location permission is requested because location is manual text, not measured GPS.
- No live BLE, encrypted mesh, automatic responder dispatch, full lifecycle reconciliation or actual battery/route measurement.
- Hindi interface resources exist; the capability parser remains a finite English/Romanized-Hindi baseline. It is not a general medical-language model.
- If the native engine or saved snapshot fails validation, the app blocks new actions rather than silently resetting your reports. Corrupt data is not treated as an empty incident list.

## Build from source

Required tested setup: Rust 1.96.0, Python, JDK 25, Android SDK platform 34, build tools 36.1.0, NDK 28.2.13676358 (r28c). Native code targets Android API 26. Install the NDK through Android Studio's SDK Manager or provide its directory to the native build script.

```text
rustup target add --toolchain 1.96.0 aarch64-linux-android x86_64-linux-android
python scripts/build_native.py --ndk <NDK-directory>
```

Then, from the android directory, use `gradlew.bat` on Windows or `bash gradlew` on Linux:

```text
gradlew.bat --no-daemon testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
```

From the repository root:

```text
python scripts/verify_apk.py android/app/build/outputs/apk/debug/app-debug.apk
python scripts/check_all.py
python scripts/run_device_checks.py --serial <adb-device-id> --output artifacts/device-checks.json
```

Use the Cargo/ADB path options when those tools are outside PATH. Set JAVA_HOME, ANDROID_HOME and, if applicable, CARGO_HOME/RUSTUP_HOME to your installed tools. Add offline flags only after dependencies are cached. The native build must run before Android packaging; missing ARM64/x86_64 libraries are a hard build failure, not a mock fallback.

The explicit-device test command installs both APKs and runs real Android instrumentation, so use an emulator or a device you intend to test. Host Rust tests alone do not prove Android JNI loading.
