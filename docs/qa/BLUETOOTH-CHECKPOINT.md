# Bluetooth and explainable incident workflow checkpoint

Version 0.3.0-bluetooth-evidence (code 3), application ID `org.emergencynetwork.app.integrated`. Implemented under the owner's explicit assignment in a separate checkout. Antigravity's active folder was not changed. The previous local journal is retained separately and is never automatically shared.

## Implemented

- Foreground paired Bluetooth Classic RFCOMM listener/client, explicit sharing approval on each phone, up to four direct links, bounded queues/threads/frames and connection/stall deadlines. No Internet, GPS, scan or insecure socket fallback.
- Versioned, P-256-signed `EN-PEER-1` binary research events, Android Keystore signing identity, bounded atomic history with sync and exact read-back before forwarding or acknowledging storage.
- Store-and-forward event union, idempotent replay, reconnect synchronization and dependencies evaluated independently of reception order.
- Reporter-selected urgency; explicit self-declared volunteer capability/availability/reason; reporter-only selection referencing the volunteer's signed offer.
- Private arrival challenge, selected-responder code response and separate reporter-only visual-confirmation statement. Code exchange can happen remotely; this is not independent GPS/physical-presence proof.
- Distinct signed help-started and reporter-observed outcome statements. Arrival does not automatically become care or rescue.
- Literal Rust parser phrase/negation explanations, signed history, uncertainty, witness statements, receipts and hazard concerns visible in the interface.
- Single-incident assignment conflicts and cross-incident capacity conflicts remain explicit after reconnect. Arrivals are preserved; no silent cancellation. Known double-booking is refused locally.

## Verification scope

Final local result: **28 Android unit tests and eight Android emulator instrumentation tests passed**. Gradle APK/unit/lint/test-APK build succeeded; lint has zero errors and 34 advisory warnings. APK signature, ZIP alignment and both native ELF architectures/16-KiB load alignment passed. Exact APK SHA256 is in the machine summary.

The committed machine summary and emulator result record exact results for this APK. Host protocol tests cover forged/tampered fields, wrong arrival code, unauthorized selection/confirmation, replay, reversed dependencies, partition conflicts, cross-incident capacity conflict and resource limits. Android instrumentation covers real Keystore identities, signed serialized exchange between isolated file stores, offline offer/reconnect, selection/arrival/confirmation/care/outcome, reopening, real UI/native parsing and storage failure with no publication/receipt.

The isolated-store exchange executes actual Android crypto/files/serialized protocol code. It **does not** use physical Bluetooth radios. No claim of physical radio delivery, range, battery life or production security validation is made. The inherited five JNI/local-interface checks remain included in the instrumentation suite. Existing Rust/fixture sources are unchanged; CI runs those checks again.

Build/check commands:

```text
cd android
gradlew.bat --offline --no-daemon testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
cd ..
python scripts/run_device_checks.py --serial emulator-5556 --adb <SDK-adb> --output docs/qa/bluetooth-emulator-checks.json
python scripts/verify_apk.py android/app/build/outputs/apk/debug/app-debug.apk
```

The SDK's `zipalign -c -P 16 4` and `apksigner verify` also run on the local final APK. Advisory lint warnings are recorded rather than hidden. GitHub CI status must be checked on the published commit separately.

[Machine summary](bluetooth-summary.json) · [Emulator results](bluetooth-emulator-checks.json) · [Connection screen](images/bluetooth-home.png) · [Timeline screen](images/bluetooth-timeline.png) · [Multi-phone instructions and full limits](../BLUETOOTH-TEST.md).

## Required next evidence / remaining limits

Two physical Android phones must establish paired RFCOMM and perform the complete guide. Emulators cannot establish this radio acceptance gate. This is not BLE, a verified medical model, trusted GPS routing, end-to-end encrypted relay transport, Sybil-resistant identity, credential verification or full canonical domain protocol integration. Approved relays and local files can expose plaintext. No automatic hazard clearance, complete handover/stand-down negotiation, continuous background service, trusted freshness/availability measurement or archive/compaction flow is implemented. New shared storage is limited to 32 reports/512 events; a signing device has a 128-event budget. All connected approved group members receive the group history; disconnected members may lag. Receipts acknowledge the report, not every later action.
