# Easy Connect 0.9.0 checkpoint

Base: main `372e341a510a83dc51aefdf4ccbca8716158d3d0`. The owner reported poor connectivity and requested a substantially simpler setup. Codex reserved Bluetooth/UI paths in issue #3 comment 6402618620 and worked only in the isolated integration checkout.

## Concrete changes

- Replaced the mandatory settings → pair → start → choose → second confirmation sequence with **Find nearby phones**, **Make this phone visible**, and **Start / reconnect approved phones** in one native sheet. Android's system companion-device picker performs initial discovery; Android handles pairing codes. Paired devices remain directly selectable. Settings are a fallback under More options.
- Android 12+ Nearby devices permissions cover connection, canceling discovery and visibility. No GPS permission is requested for pairing. The platform picker can still require Android Location services and may not exist on every Android build; these are documented limitations, not silently bypassed requirements.
- Local app lock remains enforced. Pending setup resumes after permission/pairing results and local unlock. Late bond callbacks cannot restart canceled/timed-out work. No background-service or credential bypass was introduced.
- Sharing approval is saved only after fresh signing-key proof, app consent and the mutual readiness barrier. At most 32 exact Bluetooth-address/key pairs are kept in private preferences. Keys cannot silently change, names do not grant trust, and network approval does not grant a Command authority role. Forget closes/removes pending candidates and local pins; already shared reports cannot be recalled.
- Approved paired phones reconnect when sharing starts. Recent authenticated devices are prioritized, with at most four direct peer addresses. Explicit selection can displace an unreachable saved-phone dial attempt, not a live link. New-phone discovery does not race automatic saved-peer dialing; discovering on the new phone avoids scanning on an established group link.
- RFCOMM dialing explicitly cancels discovery as recommended by Android. Listener failures and Bluetooth off/on no longer leave the UI holding a stale transport. A stable connection resets the consecutive retry budget; retries, candidate counts and traffic remain bounded.
- Fixed a real protocol timing problem: the old initiating side could enter synchronization or hit a short proof deadline while the receiving side was still asking the human for approval. `EN-LINK-4` first completes fresh cryptographic proof, then `EN-READY-1` exchanges session-bound acceptance. No journal bytes are sent until both sides are ready. A decline/approval timeout sends rejection and stops retrying that request. Configured budgets are 30 seconds dialing, 15 seconds cryptographic proof, 45 seconds human decision, and 75 seconds readiness, inside a bounded 120-second candidate lifetime.
- Ordinary connection failures are not inferred to mean a changed key merely because a remembered device was unpaired at startup. Only an actual key-mismatch validation failure gets that recovery instruction.

## Verification

Commands:

```text
android/gradlew.bat -p android --offline --no-daemon testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug
python scripts/run_device_checks.py --serial emulator-5556 --adb <installed-adb> --grant-notifications --output docs/qa/easy-connect-v09-emulator-checks.json
python scripts/verify_apk.py android/app/build/outputs/apk/debug/app-debug.apk
zipalign -c -P 16 4 <apk>
apksigner verify <apk>
```

The JVM suite contains 101 checks: 92 inherited checks plus 9 new key-pin/consent regressions. The new tests cover immutable key bindings, forgetting/reapproval, malformed/bounded storage, stale session readiness, old markers, local/remote rejection, and a real loopback-stream scenario where the sender cannot finish or send a report while the receiver deliberately withholds approval. These are production protocol functions over streams, not physical Bluetooth evidence.

The Android suite contains 23 checks: 21 existing integration checks plus connection-sheet visibility/optional-settings and persistent sharing-pin/isolation checks. The first new persistence check used an incorrectly isolated application context; that fixture was corrected. Its failure is not represented as a production JSON parsing failure. Existing profiles, authority flows, clauses, withdrawal/replacement, active/resolved UI, notifications and Android Keystore/persistence are included in the full suite.

The complete 23-test Android run passed in 198.116 seconds. After the final narrow error-classification correction, the connection-sheet and persistent-pin checks are rerun on the final installed APK; their [separate output](easy-connect-v09-final-targeted-checks.json) preserves that distinction. The final JVM run passes 101 tests, with zero failures/errors/skips, and lint reports zero errors / 65 warnings.

Exact pass totals, lint count, final APK hash and emulator execution are recorded in [verification JSON](easy-connect-v09-verification.json) and [Android output](easy-connect-v09-emulator-checks.json). Rust/domain/native source is unchanged from the 0.8 checkpoint; its prior 106 Rust / 60 fixture results are inherited evidence, not a new execution claim for this task. Both packaged native ABIs, 16-KiB alignment and signing are checked again.

Environment: installed Android Studio1 JBR/SDK; Gradle offline cache; real Android emulator `emulator-5556`. Notification permission is explicitly granted only to the selected test app/device for the sound/redaction test. Direct ADB instrumentation is reported, not Gradle UTP execution.

## Artifact and remaining gate

Stable local APK: `emergency-network-integration/artifacts/EmergencyNetwork-easy-connect-0.9.0-debug.apk`; code **9**, debug app ID `org.emergencynetwork.app.integrated`. All phones must update together; this intentionally changes the link handshake from EN-LINK-3 to EN-LINK-4 while preserving signed journal/profile data.

Final APK size: **9,142,300 bytes**. SHA-256: `24f5e867bb19cbf8ba2a370cc42783ac429e8a5a1e577972eff65bf63fb08fde`.

**Physical discovery, system pairing on OEM phones, delayed real-phone approval, Bluetooth off/on recovery, multi-phone RF stability, range and battery improvement remain unverified.** The emulator cannot prove those results. Use the [short phone guide](../EASY-CONNECT.md). No claim is made that software increases Bluetooth range or removes Android security prompts.
