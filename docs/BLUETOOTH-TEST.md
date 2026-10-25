Current hazard extension and version-4 upgrade requirements: [Hazards and routes](HAZARDS-AND-ROUTES.md). The baseline Bluetooth workflow below remains applicable.

# Bluetooth group test — version 0.3.0

Use two or more Android phones with fictional incidents. This build implements paired **Bluetooth Classic RFCOMM**, not BLE. No internet, accounts or operational server is used. Each phone can listen and initiate connections; no permanent dispatcher device is required. Keep the coordination screen open. This is a research workflow, not a verified emergency service.

## Connect phones

1. Install the same version-3 APK on every phone. Application ID remains `org.emergencynetwork.app.integrated`; existing local reports are preserved separately.
2. Open the app and tap **Pair phones in Bluetooth settings**. Turn Bluetooth on and pair the phones using Android's pairing confirmation. Return to the app on both phones.
3. Tap **Start / allow Bluetooth sharing** on both. On Android 12+, allow Nearby devices permission. The app only connects already-paired devices: no Bluetooth scan or Internet permission is requested; version 0.4 adds optional foreground location only when requested on the hazard screen.
4. On one phone only, tap **Connect a paired phone**, select the other phone, and confirm group sharing. On the receiving phone, approve the incoming sharing dialog within 30 seconds. Both directions then use the same socket; do not simultaneously initiate the same pair from both phones.
5. Compare the device-key fingerprints shown on each phone in person. Pairing and signatures do not verify a person's identity or qualifications. Only approve phones allowed to read all group reports and history.
6. With more phones, repeat connections to form a connected graph. Each phone supports at most four direct connections. Signed events are forwarded through approved connected peers; all these peers can read them. Partitions retain local history and resynchronize when reconnected.

## Visible decision flow

```mermaid
flowchart TD
    A[Reporter chooses urgency and submits report] --> B[Approved peers store signed report]
    B --> C[Storage receipt: not consent]
    B --> D[Volunteer states capability and availability]
    D --> E[Reporter reviews unverified claims and selects volunteer]
    E --> F[Responder enters reporter arrival code]
    F --> G[Arrival claimed: not independently located]
    G --> H[Reporter confirms seeing responder]
    H --> I[Responder records help started]
    I --> J[Reporter records observed resolved need]
    B --> K[Witness observations and hazard concerns remain visible]
```

Each phone shows its received history. Disconnected phones may lag. Report receipts cover storage of the report, not acknowledgement of every subsequent action. Reconnect and compare the signed timeline when unsure.

## Test one report through the whole flow

| Who | Action | Everyone's expected evidence/status |
| --- | --- | --- |
| Phone A, reporter | Create `TEST: Need a boat at Gate 2`; choose urgency | Report appears on connected phones; authenticity remains unverified |
| Phone B | Store received report automatically | A shows a signed device storage receipt; this is not consent or rescue |
| B, volunteer | State capability/equipment and why available; explicitly volunteer | Volunteer offer appears; no assignment yet |
| A | Review claims and risk, then select B | Reporter-signed assignment references B's signed offer; group sees who and why |
| A | Keep its private arrival code until B is physically present | Code is not included in the assignment broadcast; no GPS arrival is inferred |
| B | Enter the code A shares in person | Arrival claimed; reporter confirmation pending |
| A | Confirm only if A personally sees B | Two-party arrival statements; outcome still unknown |
| B | Record that helping has actually started | Help started according to responder, visible to group |
| A | Record the observed resolved need | Resolved according to reporter, with outcome statement; history retained |

Use **Explain parsing and show signed history** to inspect literal phrase matches, negation, uncertainty, actor key and event references. Urgency is selected by the reporter, not diagnosed by an AI. Capability descriptions and medical credentials are self-declared. Firsthand observations add witness statements, not proof; distinct keys need not be distinct people. Hazard/suspicion reports stay visible and block new local volunteer/selection actions; they do not silently cancel somebody already at the location.

## Failure and reconnection tests

- Disconnect Bluetooth, create a report or volunteer on the disconnected island, and reconnect. Events should sync once, not duplicate actions.
- Try a wrong arrival code: it must refuse the action.
- Try confirming arrival on an unrelated phone: that action must not be available or count as reporter confirmation.
- Force-stop/reopen: signed history must survive. Restart sharing and reconnect explicitly; there is no background radio service yet.
- Deny Nearby devices permission: local reports still work; connection guidance should explain the missing permission.
- On an emulator without classic Bluetooth support, expect an unsupported/disabled adapter message. An emulator cannot establish a physical radio pass.

## Trust and implementation limits

The code checks P-256 ECDSA signatures on an explicit, length-bounded binary `EN-PEER-1` research profile. This profile is separate from the domain JSON event envelope and is not a claimed canonical signing implementation of that protocol. IDs/references make replay idempotent; union reconciliation preserves history and shows conflicting reporter assignments rather than auto-canceling arrivals. Cross-incident selection of the same responder is flagged as a capacity conflict after histories merge, and new known double-booking is refused. Volunteer offers are historical self-reports, not fresh sensor proof of availability: discuss availability again before moving, and flag a concern if it changed. It does not autonomously negotiate handovers or choose which conflicting physical dispatch should stand down.

Budgets: 4096 bytes/event, 32 shared reports, 512 events/history, 128 events per signing device, eight events per actor/kind/incident, four connections, bounded 64-frame writer queues, bounded thread pool, connect/approval/write/read-stall deadlines, and per-link traffic limits. When a limit is reached, existing data remains; an archive/compaction workflow is still needed. Identity signatures are not Sybil resistance. This build does not verify credentials, independently establish an emergency's truth, measure GPS proximity, calculate safe routes or automatically dispatch medics. A code could be shared remotely; two-party arrival is recorded human evidence, not independently proven physical presence.

Transport uses Android's authenticated paired RFCOMM socket APIs with no insecure socket fallback. Relays see plaintext content, and local history is app-private plaintext with backups excluded. Android Keystore holds the signing key. End-to-end group encryption, key revocation, hostile-relay defenses and production red-team/resource validation remain work. Do not use real sensitive patient/location data in this test build.

Previous local-only reports are available through **Previous local-only reports (not shared)**. They are deliberately not broadcast automatically. New shared reports have a separate versioned signed journal; there is no silent conversion of local acceptance into a remote assignment.

## Evidence to report

Send phone models/Android versions, app version, pairing/permission result, connection status, which row above failed, and what each phone displayed. Remove private information. No dangerous travel or real emergency is needed.
