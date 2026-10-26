# PR #10 integration and conflict resolution

Original PR head: `e451f7e257b9307506b20c4835daad1e5a10b56a`; main base: `3bae9cefc1a735009568b20f4a6913cccead3f36`. Resolution commit is recorded on PR #10 and in the coordination handoff. This updates the existing PR branch; merging the PR into main is a separate step.

## Resolution decisions

- Retained the PR's warm daylight palette, red primary CTA, card/badge/spacing improvements, explicit system font fallback, readable form/spinner helpers and clinical census button styling. Touch targets stay at least 48dp. No font downloads, model runtimes or new dependencies introduced.
- Preserved the current Settings gear, Requests/Census/Radar sections, dedicated casualty action, device/casualty radar, reciprocal reviews, background Bluetooth service, advisory receipts/export, and clause-first report/Command presentation. Radio/security/domain behaviour is unchanged.
- Removed the PR's reintroduced Local-only activity and navigation because the owner explicitly removed that feature. Retained the current absence of QR and proposed-path screens. Old unreachable notebook layouts/data remain untouched from main. Final APK DEX confirms MainActivity is absent.
- Kept `org.emergencynetwork.app.integrated`, rather than the PR's `.preview` suffix, so the checked APK upgrades the existing application and retains its profiles, key and history. Version code 23 / name 0.23.0-ui-integration; future releases must use a higher version code. No migration from a separately installed `.preview` application is claimed.
- Single light mode as requested: Light theme parents, identical day/night palette and light system bars, including when the device requests dark mode. Instrumentation asserts the actual light colours and status-bar flags under forced dark mode. Android's API-29 force-dark setting lives in `values-v29`; base resources support minSdk 26 without suppressing lint.
- The old full PeerActivity rewrite and notebook/composer redesign are not blindly reinstated: current owner-requested workflows take precedence. Reusable PR primitives remain available without changing consent/state-transition semantics.

## Executed checks

`android/gradlew.bat -p android --offline --no-daemon testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug`: PASS, **116 JVM tests**, zero failures/errors/skips. Lint **0 errors / 106 warnings**. First lint run caught an API-29 theme attribute in base resources; corrected using API-qualified resources and reran the complete build.

`python scripts/run_device_checks.py --serial emulator-5556 --adb <SDK>/platform-tools/adb.exe --grant-notifications --output docs/qa/pr10-emulator-checks.json`: **45/45 PASS**, 219.684 seconds. Synthetic data was reset only on this explicitly named emulator; no physical phone data was cleared. Tests run against the integrated application ID, not an old installed preview. Covers actual Android/JNI/Keystore/UI/persistence, discovery API, background listener lifecycle, reciprocal reviews and TLS loopback relaying. No physical multi-phone range/reliability or OEM-specific font rendering proof.

`python scripts/verify_apk.py android/app/build/outputs/apk/debug/app-debug.apk`: ARM64/x86_64 ELF architecture and 16 KiB alignment. SDK zipalign 16 KiB and apksigner v2 verification performed on delivered APK. No Rust/native/Python source changes; prior Rust/Python baseline not claimed rerun. No zero-bug/performance certification or government/medical accreditation claim.

Initial emulator run passed 44/45, with the remaining failure caused by the PR changing disclosure text from the current plus/minus convention. Restored that convention (also used by custom report toggles), then reran the complete suite. Failed evidence is retained in `pr10-initial-emulator-checks.json`.

## Local build artifact

`artifacts/EmergencyNetwork-pr10-ui-integration-0.23.0-debug.apk`, **10330203 bytes**, SHA-256 `1b10c98dd67ae5ac2c8fdcae79b8961a295e8ee467679c5c59f60338ee7e1b08`. This is an ignored local artifact, not a committed APK. Update existing integrated app without uninstalling/clearing data. The original PR's APK size/109-test/physical-device statements are superseded by the independent evidence here for the resolved version.
