# Phone tests for Bluetooth groups and language

**Current candidate 59baf28 is NEEDS FIX, not approved.** These are acceptance tests and known-failure reproductions. Keep your working APK available. Use fictional reports. Three phones are needed to verify multi-hop; two only verify direct delivery.

The candidate supplied by Antigravity is `android/app/build/outputs/apk/debug/app-debug.apk` in its `emergency-network` folder. Expected SHA-256: `f73d864aead54e012e1c29104bfe92be0cc77cfc12fc11d45cbb59a324c5fb8c`. Its visible version still matches the hazard build, so check the hash. Ask for a new uniquely versioned APK after fixes rather than assuming any file named app-debug.apk is current.

## Setup

1. Install the same candidate APK on A, B and C. Do not uninstall your existing app to bypass a signing error; that can erase its data.
2. Turn airplane mode on, then Bluetooth back on. Grant the app's requested Bluetooth/Nearby devices permissions. Keep all three apps open in the foreground.
3. Open Bluetooth help/peer connections. Make B discoverable, connect A to B and approve the connection. Then connect C to B and approve. Do **not** connect A directly to C. Verify the direct-peers table: A lists B, B lists A and C, C lists B.

## Delivery tests

| Action | Required result |
| --- | --- |
| A creates `TEST: Need drinking water` with A–B–C already connected | B and C display the same report once; A receives storage receipts. Receipt is not rescue acceptance. |
| C accepts the report | A and B see which responder accepted; original report/author stay unchanged. |
| C marks arrived | Arrival is shown as the responder's signed statement, not independent proof of physical presence. |
| A creates a report before connecting any phone, then connects B | B receives that queued report. **Known failure in this candidate.** |
| A and B exchange a report; C connects later | C receives the earlier report. **Known failure in this candidate.** |
| Disconnect C, create another report, then reconnect C | C receives missed reports once; no silent loss. |
| Also connect A–C, creating a triangle, then send one report | One report per phone; no endless duplicate forwarding. |
| Both phones initiate connection at once | One stable link remains; no repeated disconnects. Current arbitration has a hidden-MAC regression. |

For each case use a unique TEST number and note which phone saw it, its status and whether reconnection was needed. A successful direct two-phone test does not establish three-phone relaying or reconnect recovery.

## Language tests

Open **New report → Preview semantic understanding** before sending. Check the interpreted roles, negation, uncertainty and explanation rather than just whether any keyword was detected.

| Input | Required interpretation |
| --- | --- |
| `I have a boat. My father needs a doctor.` | Boat offered; doctor requested. **Never doctor offered. Current candidate fails.** |
| `मेरे पास नाव नहीं है` | Boat negated; no boat capability. |
| `boat nahi hai, doctor chahiye` | No boat available; doctor requested. |
| `Maybe I can help with a boat` | Uncertain, requires confirmation; not verified availability. |
| `İ boat` | No parser error; unclear intent can safely require clarification. **Current Rust parser panics.** |
| `I own a craft that stays afloat and can ferry neighbours` | Useful safe interpretation or explicit unknown; never invented qualifications. Current parser abstains. |

Try the clarification action and confirm the new statement reaches another phone while the original signed report remains intact. A clarification is a human statement, not proof of credentials or truth.

Record phone model/Android version, APK hash, topology, exact fictional input and observed result. Share screenshots without real medical details or locations. Physical multi-phone status remains UNVERIFIED until these tests are actually run on hardware; emulator/JVM results do not substitute for them.
