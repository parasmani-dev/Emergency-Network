# Local profiles, phone authentication, reviews and alerts

Version 0.6.0 / code 6 extends the Android research peer protocol. All participating phones must run the compatible updated app. Older stored events remain valid; older app versions do not understand PROFILE/REVIEW events. Do not downgrade or delete app data to work around compatibility or signing errors. Antigravity's corrected group/language branch must preserve this work during integration; it is not implicitly approved by this feature.

## First use

1. Configure a PIN, pattern or password in Android screen-lock settings if not already configured.
2. Open the app and choose your display name and general role (offer help, request help, or both). The app remembers this profile. The role is not a medical credential or a verified capability.
3. Leave **Require this phone's screen lock** enabled to protect local access. Android 11+ uses its system biometric/device-credential prompt; Android 8–10 use the system credential confirmation screen. No app password, OTP, server or external authentication account is created.
4. Choose whether to enable alerts. On Android 13+, grant notification permission when Android asks.

The profile is signed by the existing Android Keystore device key and shared through approved Bluetooth connections, along with signed history. A name is self-declared, not a verified legal identity. No cryptographic identity changes when a name is edited. Names are limited to 2–40 letters, numbers, combining marks, spaces, apostrophes, dots and hyphens; control and invisible formatting characters are rejected. Short key suffixes distinguish names in normal UI; compare the full key in person for identity checks, not a short suffix alone.

Hub shows your saved name, report authors and selected helpers. Volunteer selection, profile feedback, history and hazard attribution use signed profile names when available. A missing or conflicting profile stays **Unknown profile** with a short key suffix; the app never adopts a relayed author's identity as the direct Bluetooth peer's identity. Profile updates eventually propagate when devices synchronize; partitioned devices can show stale names until then.

Open **Profile, identity & alerts → My profile** to change the name or access setting. Enabling or disabling protection when previously protected requires system authentication. If Android has no screen lock, the form explicitly reports authentication as unavailable; setting a display name alone never counts as authentication. The name/history still belong to the same device key. There is one local profile per app/device key, not multiple independent accounts on one phone.

Protected activity content is hidden while locked, screenshots/recents capture is restricted, and the access session expires after the app moves to the background. Protected sharing closes when that happens; unlock and restart sharing to reconnect. Switching among the app's screens preserves the active local session. Android's own failed-attempt/lockout behavior applies. This is local UI access protection, not a new at-rest encryption system or key-attested authentication for remote people. Removing app data or losing the signing key loses this identity; no recovery authority exists.

## Shared reviews

The reporter and selected helper can review each other **after a valid recorded reporter outcome**. Other devices, unselected volunteers and self-reviews are not eligible. A review has a 1–5 rating and a short signed comment; it references the outcome, target device and incident. Profile details show the feedback and its interaction context. Read a volunteer's profile before selecting them.

Only one review per reviewer/target/incident is eligible. Conflicting signed duplicates count as ambiguous and are excluded. The summary counts one contribution per reviewing device across repeated encounters, so repeated reviews by one device cannot inflate the displayed reviewer count. Raw eligible encounter reviews remain visible. The deterministic representative is the lexicographically smallest review event ID for each reviewer, not a claimed trustworthy timestamp.

**Ratings are reports from device keys, not verified independent people.** Colluding people or Sybil keys can manufacture apparent interactions. The app does not label a person trusted, certify qualifications, change hazard clearance, or automatically dispatch based on stars. Feedback is append-only shared data; the form warns that it cannot be silently edited/deleted and asks users to omit private medical details.

## Alerts and sound

Open **Profile, identity & alerts → Alerts & sounds**. Enable alerts, send an explicitly labeled test notification, or open Android's notification sound settings. The test creates no incident and sends nothing to other phones.

| Event | Notification meaning |
| --- | --- |
| New report | A report was received/saved, not verified as true |
| Volunteer | An offer exists; no assignment yet |
| Assignment / conflict | Selection or conflicting assignments require human coordination |
| Arrival | The helper reports arrival; this is not GPS verification |
| Confirmation | The reporter recorded seeing the helper |
| Help started / outcome | A participant's statement, not certified medical treatment/rescue |
| Witness / review | New signed statement or eligible interaction feedback |
| Hazard / update / clearance claim | Hazard evidence changed; clearance never certifies a safe path |
| Link count change | A direct Bluetooth link count changed, not proof of message delivery |
| Storage receipt | Quiet status notification; storage is not consent or rescue |

Lifecycle/hazard channels use Android's notification sound. Receipt notifications are quiet. Default sound, volume, notification permission, channel settings and Do Not Disturb are controlled by Android; the app does not override them or use a full-screen emergency alarm. The app limits automatic bursts to one sound per five seconds, coalesces receipts per incident, and retains at most 32 stage notifications plus the current link notification. Duplicate packets do not replay alerts, and loading the existing local journal does not announce its history. Previously unknown history received from another phone can still generate newly learned stage notifications; there are no trusted timestamps proving freshness.

Notification bodies omit report text, names, locations and arrival codes. Lock-screen public versions are generic; link notifications are secret. Tapping a normal stage notification opens the protected Hub. Notification failures do not roll back committed history or suppress the storage receipt. Alerts depend on a running receiving process and permitted Bluetooth sharing; this does not add an always-on background mesh service. Audible output must still be checked on real phones.

## Protocol extension

The signed `EN-PEER-1` byte framing and all existing event signatures remain unchanged. This version adds recognized event kinds:

* `PROFILE`: first event uses `incident=id`, empty `ref`, name in `text`, general role in `detail`, empty `level`. Renames use the original profile's incident ID and previous profile event ID as `ref`. Only the same signer can advance its profile chain. Multiple roots or branching heads are ambiguous; arrival order cannot select a preferred name.
* `REVIEW`: incident report ID, outcome event ID in `ref`, comment in `text`, target key fingerprint in `detail`, rating string `1`–`5` in `level`. Structural signature validation is distinct from semantic review eligibility; the latter checks completed bilateral participation and conflict state.

Existing history/event/per-actor limits still apply. The current eight-events-per-actor/incident/kind budget also bounds profile revisions. No internet permission or additional third-party runtime was added. Integration requires all peers to update together; capability-negotiated mixed-version transport is future work, not supplied here.

System-authentication API reference: [Android BiometricPrompt.Builder](https://developer.android.com/reference/android/hardware/biometrics/BiometricPrompt.Builder).

## Phone acceptance checks after combined integration

1. On two updated phones, set different names. Connect and share a fictional report. Each phone should show the other name and matching short key suffix. Rename one profile and reconnect; the name should update without changing its identity or losing history.
2. Put two phones into the report → volunteer → selection → code → reporter confirmation → help started → outcome flow. Check alerts at each step, with at least five seconds between steps if you want to hear each sound separately. Check Android permission, sound/channel and DND settings if silent.
3. Review the completed interaction. The other phone should see the signed feedback. Attempting an early, outsider, self or duplicate review must fail or be excluded.
4. Enable the phone-lock setting, leave the app, and return. The content must remain hidden until Android authenticates. Cancel/wrong credentials must not unlock. Switching between Hub and Hazards should not create a new identity. Sharing must restart after background locking.
5. Lock the phone and inspect alerts: no health text, names, location or arrival code should be visible. Disconnect/reconnect and replay known history: no repeated alerts for duplicates.

Use fictional data. Real multi-phone transport, actual audible output, OEM-specific biometric behavior and mixed-version compatibility need separate physical acceptance; an emulator pass is not evidence for those gates.
