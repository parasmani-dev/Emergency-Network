# Shared hazards and uncertain-location path assessment checkpoint

Android version `0.4.0-hazard-assessment`, code 4; package `org.emergencynetwork.app.integrated`. Codex implemented this owner-assigned work in the separate integration checkout. Antigravity's active folder was untouched; implementation/review handoff remains in issue #3.

## Result and limits

The actual peer interface now opens a shared hazard board and offline candidate-path comparison. Signed HAZARD observations, original-author HAZARD_UPDATE events and non-clearing HAZARD_CLEAR claims persist and synchronize through the existing peer transport. The extension uses the existing event size/storage/rate limits plus a 24-hazard-root bound. All participating phones must upgrade before sending these kinds; older strict decoders may disconnect. Existing journals remain readable in version 4.

Assessment checks full short great-circle segments with radius/uncertainty/corridor/model margins, handles endpoint proximity and dateline geometry, and has no safe-route outcome. Unknown, stale, spoofable or missing information remains explicit. Clearance claims never delete prior zones; an updated smaller/moved zone cannot erase its original. Self-declared boats never bypass BLOCK. This is geometry assessment of user-proposed paths, not road-map generation, navigation or permission to move.

Optional one-fix foreground location has a 20-second timeout, cancellation on leaving/dismissal, granted-accuracy/provider checks, mock/source/accuracy labels and monotonic age for local fixes. Hazard observation time and location-fix time are separate. Candidate coordinates remain in memory; explicitly published hazard coordinates are shared plaintext with approved relays. Source/accuracy/timestamps remain claims. Physical GPS behavior, actual accuracy, device/radio/battery field results and trustworthy hazard clearance remain unverified.

The old domain synthetic graph evaluator remains unchanged and isolated. Inspection identified midpoint-only intersection, unverified boat bypass and weak clearance assumptions in that baseline. They are not called by the new Android engine, and no endorsement of those baseline policies is implied.

## Actual local verification

- Gradle `testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest --offline --no-daemon`: successful. **48 Android unit tests, zero failures/errors**, including **20 hazard tests**. Lint error gate passes with **38 advisory warnings**, not zero warnings.
- `python scripts/run_device_checks.py --serial emulator-5556 --adb <SDK-adb> --output docs/qa/hazard-emulator-checks.json`: **10 real Android instrumentation tests passed** on Android 14/x86_64. New tests open the actual screen, submit/persist a manual observation, assess a crossing corridor and show HOLD; separate Android Keystore/file stores exchange signed hazard/update/clearance bytes and retain the old block after reopening. Eight prior integration tests also pass.
- Unit coverage includes endpoint/midpoint distinctions, uncertainty-induced intersections, no-report and unknown-position cases, stale/future/mock origin, separate hazard/fix time, monotonic clock skew, stale zone retention, false/multiple all-clears, unauthorized/moving updates, malformed/non-finite coordinates, route limits, dateline/high latitudes, alternate paths, replay/capacity bounds and preserved arrivals.
- APK verification: both ARM64 and x86_64 ELF architectures/16-KiB alignment pass; SDK zipalign 16-KiB ZIP alignment and apksigner verification pass. Local artifact: `artifacts/EmergencyNetwork-hazards-debug.apk`; APK bytes and SHA256 are in the machine summary. CI debug signing can differ from local signing; do not delete user data to bypass update conflicts.
- Actual emulator screenshots were captured and visually reviewed using fictional coordinates. No synthetic geometry check is counted as a physical route/GPS test. No isolated-store exchange is counted as a Bluetooth-radio test. Prior user-reported two-phone Bluetooth success applies to the older basic workflow, not this new extension.

[Machine summary](hazard-summary.json) · [Actual emulator output](hazard-emulator-checks.json) · [Hazard screen](images/hazard-home.png) · [HOLD explanation](images/hazard-assessment.png) · [Phone test guide](../HAZARDS-AND-ROUTES.md).

GitHub CI must be checked on the published commit separately. Existing Rust/fixture sources are unchanged; the integration workflow reruns host suites on the clean checkout.

## Next acceptance gates

Install version 4 on both physical phones and perform the fictional test guide: shared hazard arrival, hold result, non-clearing all-clear, preserved original after update, and reconnect/reopen. Test optional GPS grant/deny/approximate/provider-off/timeout/cancellation on real hardware; no hazardous travel or real patient data is needed. Verified clearance, real map/road routing, continuous navigation, end-to-end privacy and full route-aware dispatch remain separate unfinished work.

Official API references used for foreground permission scope and fix age: [Android location permissions](https://developer.android.com/develop/sensors-and-location/location/permissions), [Location elapsed realtime](https://developer.android.com/reference/android/location/Location#getElapsedRealtimeNanos()).
