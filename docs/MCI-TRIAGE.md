> Version note: QR handover/import was removed in 0.12.0 at the owner’s request. The QR sections below document historical 0.10.0 behavior. Use [Wi-Fi/Bluetooth sharing and reporter arrival codes](WIFI-AND-ARRIVAL.md) in the current app.

# Offline casualty assessment and census (0.10.0)

This is a research/training feature, not a clinically validated medical device. Use fictional cases for this prototype. The app stores anonymous observations and source-device signatures; it does not certify an assessor, diagnose a patient, certify death, or automatically dispatch anyone.

## Use it

1. Update **all** group phones to 0.10.0 without uninstalling or clearing data. Existing identity, profile, reports, approvals and event bytes remain intact. The link handshake is now `EN-LINK-5`; older apps stop before journal sharing because they cannot understand the additional event kinds.
2. Open Hub. The pinned census strip shows red, yellow, green, black and unassessed counts, plus trapped count. Tap a category to filter casualty cards; tap again to show all. Ordinary help-request cards remain visible.
3. Expand **Casualty census & tags**, then **New casualty assessment**. Choose English, हिन्दी or Hinglish under **Language & QR import**. Language selection is local and persists.
4. Record one person per tag. Age and every clinical answer default to unknown. Adult classification requires an explicit, self-declared training acknowledgement. Children, infants and unknown ages stay unassessed and request trained evaluation; pediatric JumpSTART is not implemented.
5. Answer the visible questions, review the category and plain-language reason, then explicitly **Sign and save**. The existing Android Keystore identity signs the complete event. Approved Bluetooth links carry it through the existing durable journal and relay path.
6. Open an existing casualty card to **Reassess this person**. Only the original signing device can update that tag. The previous assessment is retained. A changed tag while the wizard is open requires reopening the assessment.
7. In **Tag evidence & handover**, display the original or update QR. An offline QR reader can extract the text; paste it into **Import scanned tag** on another app phone. No Bluetooth pairing is necessary for optical transfer. The prototype does not include a camera scanner; use a local/offline reader. Clipboard copy is explicit, never automatic.

## Adult decision policy

The implementation uses the adult START branches described by [HHS REMM](https://remm.hhs.gov/startalgotext.htm) and [HHS CHEMM](https://chemm.hhs.gov/incident-primer/triage/start-triage). The supplied implementation prompt omitted airway reassessment. That omission was corrected:

```mermaid
flowchart TD
    A[Trained adult assessment?] -->|No / age unknown / pediatric| U[UNASSESSED: trained review]
    A -->|Yes| W[Can walk?]
    W -->|Yes| G[GREEN: minor]
    W -->|Unknown| U
    W -->|No| B[Spontaneous breathing?]
    B -->|Unknown| U
    B -->|No| R[Breathing after trained airway repositioning?]
    R -->|Unknown / not performed| U
    R -->|Yes| RED[RED: immediate]
    R -->|No| BLACK[BLACK: no breathing reported after reassessment]
    B -->|Yes| RR[Over 30 breaths per minute?]
    RR -->|Unknown| U
    RR -->|Yes| RED
    RR -->|No| P[Radial pulse present?]
    P -->|Unknown| U
    P -->|No| RED
    P -->|Yes| M[Follows a simple command?]
    M -->|Unknown| U
    M -->|No| RED
    M -->|Yes| Y[YELLOW: delayed]
```

Black is a provisional triage observation, **not a death declaration**. The app does not instruct untrained users to perform airway procedures. Unknown data never silently becomes normal. The wizard hides irrelevant downstream questions and strips their answers from the submitted payload. The Rust domain owns the classifier; Kotlin calls the real JNI bridge and does not maintain a second clinical decision tree.

## Two-phone acceptance check (fictional cases)

1. Install the new APK on both phones as an update. Keep the app open, Bluetooth enabled, mobile data and Wi-Fi off. Connect through the existing **Connect phones** flow.
2. On A, create an **Adult** tag, acknowledge training only for this fictional simulation, and answer **Can walk: Yes**. Review should say **GREEN · Minor** and explain walking. Sign it. Both phones should eventually show the same single green tag and casualty ID. Per-tag storage receipts are not implemented; inspect B directly.
3. On A, reassess that same tag: walking **No**, spontaneous breathing **Yes**, rate over 30 **Yes**. Review should be **RED · Immediate**. After synchronization, both counts should show red +1 and green -1, with the total unchanged. Prior events remain under evidence.
4. Make a separate fictional child case. It must remain **UNASSESSED**, even with training checked. An adult with no breathing and no airway reassessment must also remain **UNASSESSED**.
5. Disconnect Bluetooth. Display the original tag QR on A, read it with an offline QR reader on B, and explicitly paste/import the signed text. Import each update too. Re-importing the same frame must not increase the total. A changed character in the signed frame must be rejected rather than becoming a valid observation. Receiving an update without its original must show it as pending, not create a second casualty.
6. Switch the triage language among English, हिन्दी and Hinglish. Check the questions and explanations, and reopen the app to confirm the selected language persists. Display the same tag on both devices and compare the full casualty ID before creating another tag for that fictional person.

These are manual acceptance steps, not a statement that physical two-phone testing has already passed.

## Signed event contract

The prompt's `org/axtrix/...`, `claims/events.rs`, and standalone `NativeBridge.kt` targets do not exist in this repository. Integration follows the actual `org.emergencynetwork.app`, `PeerEvent`, `PeerSession`, and `NativeCore.invoke` architecture instead.

- Additive `CASUALTY_TRIAGE`: `id == incident`, empty `ref`.
- Additive `TRIAGE_UPDATE`: same casualty `incident`, `ref` points to the preceding signed event. Reducer requires the original root actor throughout.
- Existing `EN-PEER-1` signed field order, encoding, ECDSA algorithm, frame limit, GroupRouter forwarding, consent and report lifecycle are preserved. The separate canonical Rust disaster-envelope schema is not relabeled as the Android wire format.
- `text` is the strictly constrained compact payload below; `detail` must be empty. No patient name, location, free-text notes, diagnosis or clinical history field exists. `level` is `RED`, `YELLOW`, `GREEN`, `BLACK` or `UNASSESSED`.

```text
T1|age|walk|breathing|after_airway|rate_over_30|radial_pulse|commands|trapped|trained|1|local_epoch_ms
```

Age is `ADULT`, `CHILD`, `INFANT`, `UNKNOWN`. Clinical answers are `Y`, `N`, `U`; trapped/trained are `Y`/`N`. Count is exactly `1`: multiple people need separate tags. Local time is positive and bounded, explicitly unverified, and never selects the latest assessment.

The native operations are `triage_evaluate` and `triage_census` inside the existing bounded JSON JNI dispatcher. Census input is a projection of the already signature-verified journal, not an independent source of signature trust. The domain recomputes classification and excludes claims that do not match their observations.

QR text is `EMERGENCY_NET:TRIAGE:v1:` plus Base64 of the **complete original signed event frame**, including its public key and signature. Signing only the prompt's color/timestamp subset would leave other clinical fields unauthenticated. Import verifies the original signature and field constraints and checks the claimed category against Rust. A QR update alone is pending until its ancestor chain arrives. Import the original and preceding updates too; repeated or reordered imports converge once dependencies exist.

## Census and limitations

- Same event ID delivered repeatedly counts once. One casualty root counts once across its authenticated update chain. Latest means causal leaf, not newest wall clock or last radio packet.
- Orphans and updates signed by another device cannot overwrite a root. Cycles disconnected from the root cannot become current. Distinct branches from the same source produce an explicit unassessed conflict, counted once, with conservative trapped aggregation. A conflict requires in-person review; this version does not provide a fork-merge authoring workflow.
- Distinct roots can describe the same physical person. Offline partitions cannot infer physical identity from anonymous data. The UI warns about possible duplicates and asks users to check for an existing tag. There is no automatic physical-person deduplication, cross-device authority delegation or deletion/eviction of existing evidence.
- Limits: 64 casualty roots, 128 total casualty events, plus existing 512-event journal, per-device and per-kind budgets. Full capacity fails explicitly and preserves history. This is a bounded prototype, not an unlimited MCI registry.
- Generic redacted observation/update alerts reuse existing notification throttles. An incoming claimed color does not create an urgent medical notification or automatic assignment.
- Approved group phones can read the anonymous clinical observations. End-to-end relay encryption is still a separate unfinished feature. Device signatures are identifying to the source device, not proof of medical credentials.
- Existing foreground-only Bluetooth operation and phone lock behavior remain. Physical radio quality, camera optics, trained clinical usability, real patient use and claimed one-second scanning are unverified. No clinical validation or formal certification is claimed.

## Offline QR dependency

ZXing Core **3.5.3** is bundled for deterministic offline builds; no runtime download is performed. Source: https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar . SHA-256: `8d8064c1636fdaef7189dd9055c7d59950a8940a12f2293956446ec3c109fd82`.

License: [Apache 2.0](../android/app/libs/ZXING-LICENSE.txt); upstream [ZXing 3.5.3](https://github.com/zxing/zxing/tree/zxing-3.5.3). No embedded Android scanner, camera permission, cloud API or analytics dependency was added.
