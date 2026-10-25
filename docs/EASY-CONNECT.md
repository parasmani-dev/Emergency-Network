# Easier phone connections — 0.9.0

Install the same 0.9.0 APK on all phones over the existing app. Existing profile, authority approval and report history remain intact. The revised `EN-LINK-4` readiness protocol requires all participating phones to update.

## First connection

1. Keep Emergency Network open on both phones. Finish each local profile.
2. Open **Connect phones / manage sharing** on each.
3. On B, tap **Make this phone visible** and allow Android's prompt.
4. On A, tap **Find nearby phones**, choose B in Android's device picker, and confirm the Android pairing code on both phones if asked. Selecting a phone authorizes sharing the saved group journal; choose a phone running this app, not a headset or an unrelated device.
5. B shows the connecting device's full signing-key fingerprint. Compare keys in person, then tap **Allow & remember phone**. Both devices must complete the readiness exchange before either sends its journal. Existing contacts with a matching remembered key do not prompt again.

There is no mandatory trip to Bluetooth settings. Android permission, discoverability, pairing and sharing approvals remain explicit. A cryptographic device key does not verify a person's identity or professional qualification.

## Next time

Tap **Start / reconnect approved phones**. Previously approved and still-paired phones are retried automatically, up to four direct neighbors. The most recently authenticated phones are prioritized. Retry slots and traffic are bounded. An explicit selected phone takes priority over an unreachable saved-phone connection attempt.

If the retry limit is reached, the same button or the saved phone's **Reconnect** button retries without repeating Android pairing. After a stable connection the consecutive retry budget resets. Switching Bluetooth off closes the stale transport; the next connection action recreates its listener. No automatic background sharing is added.

## Add a third phone

On the new phone C, use **Find nearby phones**. On an existing group phone B, use **Make this phone visible**, then approve C. Reports can relay over A–B–C. Discovery on a phone with an active data link is avoided; initiate discovery on the new phone instead. The system's Bluetooth dialogs and local-lock behavior may temporarily interrupt sharing; approved peers can reconnect afterward.

## Approved phones and forgetting

The connection sheet lists approved and Android-paired devices, with connect/reconnect actions. Pairing alone never creates saved application approval. The saved entry is written only after fresh key proof, consent, and mutual readiness.

Use **Forget this phone** to close its current direct link and delete the local sharing permission/key pin. In-flight candidates cannot reattach that forgotten socket. Reports already received cannot be recalled. This does not grant or revoke the separate Command authority role. A phone whose signing key changes must be forgotten, compared and explicitly approved again; an old name or Bluetooth address cannot silently replace the saved key.

## Android limitations

- Nearby devices permission is requested on Android 12+ for secure connection, stopping discovery and making the phone visible. It is not a medical/location permission.
- The [Android companion-device picker](https://developer.android.com/develop/connectivity/bluetooth/companion-device-pairing) scans on the app's behalf without requesting GPS permission, but Android may require its Location services setting to be enabled. Some Android builds lack this picker; **More options → Android Bluetooth settings** remains a fallback, and already-paired phones remain selectable in the app.
- [Android recommends stopping discovery before connecting](https://developer.android.com/develop/connectivity/bluetooth/find-bluetooth-devices), because discovery competes with existing transfers. The transport cancels discovery before RFCOMM dialing and does not repeatedly scan in the background.
- Local phone-lock protection is preserved. If Android's setup screen backgrounds and locks the app, unlock it to complete the pending selection. Pairing/visibility results resume the pending workflow; the credential gate is not bypassed.
- Keep the app open while sharing. Bluetooth range, interference, OEM connection limits and battery management remain physical constraints; no range or battery improvement has been measured here.

## Test the actual connectivity improvement

Try first-time pairing with no saved app approval, delayed approval, reject, reconnect after restarting, a changed device key, Bluetooth off/on, and adding C to an existing A–B group. Record phone models/Android versions, the last displayed setup stage and whether both phones use 0.9.0. Automated tests cover readiness and UI/store behavior; the emulator does not verify physical radio discovery, pairing or multi-phone range.
