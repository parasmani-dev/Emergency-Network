# Integrated Android build and verification

This integration combines the published platform, domain and Android milestone branches with main's transport crate in a separate checkout. Antigravity's working folder is untouched. The owner authorized Codex to implement fixes, integrate components, verify the APK and publish checked changes directly to main.

## Findings in the submitted Android shell

Antigravity built a real Kotlin interface: incident input/list, urgency selection, confirmation dialogs, acceptance and arrival controls, English/Hindi resources. The original debug APK exists: 5,903,279 bytes, SHA256 e1b2f5a00fcf0200f7507e8b4a7a02194b09cf6004b2bb121772319b713a0adb, matching its report. Its original unit-test XML records five passing tests. That evidence establishes an app shell, not working mesh integration.

Issues identified and fixed:

1. Local input falsely claimed a successful mesh broadcast and radio ACK. New reports now say local-only, have no invented receipt and are labeled saved rather than transmitted.
2. Missing location fabricated an approximate 100 m vicinity. Location is explicitly unknown instead.
3. Production startup injected three sample emergencies. The integrated app starts empty; tests supply synthetic records separately.
4. Incident state existed only in memory. State now persists through the Rust storage crate using bounded synced snapshot replacement. Load validates a bounded record without mutating/truncating a corrupt original.
5. Repository actions could overwrite arrival/acceptance state without valid transitions. Acceptance, arrival and local decline now enforce state/ownership checks; failed persistence does not update visible in-memory state.
6. Decline made the incident terminal. Decline is now local metadata while the incident stays open.
7. Raw input was trimmed despite a preservation requirement. Original Unicode and whitespace are retained, with separate bounded validation.
8. Input/count/state were unbounded. The local UI/native boundary enforces 500 text code points, 256 location code points, 50 incidents and a 131,072-byte request/snapshot budget.
9. JNI/backend integration did not exist. A real Rust JNI library now loads on Android, parses user input, persists records and runs domain/matching/storage/framing integration checks without a mock fallback.
10. Unused location permissions and enabled backup exposed unnecessary surface. Location permissions are removed; backup and device-transfer exclusions are explicit. This is not encryption at rest.
11. Messages/statuses were partly hardcoded and adapter refresh was broad. User feedback is localized, statuses use resources and list updates use DiffUtil.
12. Fixed light card colors conflicted with the DayNight theme. Night resources and explicit surface/text colors now maintain input contrast; a real Android regression check covers this.

## Architecture and boundaries

`MainActivity → IncidentRepository → NativeIncidentPersistence → JNI native-bridge → core journal` handles durable local state. Actual input interpretation invokes the domain parser through JNI. Startup self-checks call domain shape validation and matching, then round-trip an event through transport and opaque storage. Matching self-check inputs are fixtures: no real responder discovery or live safe dispatch is claimed.

The simulator remains a host-side experiment. BLE, authenticated/encrypted packets, canonical signing, remote lifecycle reconciliation and real battery/route tests remain unfinished. The standalone framing profile also requires a negotiated payload of at least 250 bytes. New local app records are not silently represented as authenticated protocol events.

## Reproduction and evidence

See [the phone checklist](../PHONE-CHECKLIST.md) for build commands and installation steps. Machine emulator results are in docs/qa/android-emulator-checks.json; actual screenshots are in docs/qa/images/. A final checkpoint report records exact APK hash, tests and remaining limitations.

Native bridge builds are pinned to Rust 1.96.0 and NDK r28c for ARM64 phones and x86_64 emulators. The Gradle 9.4.1 distribution pin and wrapper JAR were checked against official checksums. A dedicated integration workflow builds/tests the combined source and uploads debug APK/report artifacts; no secret or release signing key is committed.

The first offline connectedDebugAndroidTest attempt failed because the optional Gradle UTP host plugin was not cached. Real tests are run directly with adb instrumentation using scripts/run_device_checks.py, which checks the instrumentation result rather than trusting adb's exit code alone. This is not a claimed Gradle UTP pass.

Lint passes its error gate, but advisory warnings remain for pinned older dependencies/target API and some style suggestions. These are documented, not hidden or treated as zero warnings. The app is a research debug build; physical ARM64 runtime and multi-phone behavior still need verification.
