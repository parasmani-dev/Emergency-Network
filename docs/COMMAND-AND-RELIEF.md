# Command, clauses and reopened requests — 0.8.0

Update every phone to the same 0.8.0 APK over the existing installation. Keep the application open while sharing. Existing device keys, profiles and history are preserved. Link framing is now `EN-LINK-3`, intentionally rejecting older apps before journal exchange because older decoders cannot read the added event kinds.

## Clause interpretation

In Hub → New report, enter your statement and tap **Preview language interpretation**. The app also analyzes the statement on save. In a saved card use **Explain & more actions → Explain parsing and show signed history** to see all clauses and original signed evidence.

The owner's example is covered by executed Rust and Android JNI tests:

> paani ki tanki bhar gayi hai mujhe boat chahiye and medical assistance nhi chahiye

| Original clause | Interpretation |
| --- | --- |
| paani ki tanki bhar gayi hai | Water storage observation; not automatically floodwater |
| mujhe boat chahiye | Boat assistance requested |
| medical assistance nhi chahiye | Medical assistance explicitly negated |

All nonempty clauses retain their original Unicode character spans. Unknown phrases are retained and marked for human clarification. Known phrases use finite rules and clause context; this is not a general zero-shot model or a guarantee of understanding every statement. Rule confidence is not a calibrated medical probability. A parser result never proves equipment availability or credentials.

## Helper cannot continue after arrival

The assigned helper uses **Cannot continue — withdraw and reopen request**, then enters the reason. This appends a signed `WITHDRAW` referencing that helper's assignment. It does not erase arrival, consent or assistance history. Other phones receiving the event show **NEEDS HELP AGAIN**; the reporter can select another offer or a new helper can volunteer.

A reporter or unrelated phone cannot withdraw on the helper's behalf. A replacement gets a new assignment and a fresh arrival code; the previous code/arrival cannot establish the replacement's arrival. Reordered packets converge by references rather than arrival order. During a partition another island learns of the withdrawal only after synchronization. Disputed or unresolved assignments remain visible.

## Resolved feed

A reporter-recorded outcome after confirmed arrival and care removes the request from the default **Active requests** feed. **Active / resolved history** opens archived outcomes and reviews. Signed events are retained and still synchronize. Hiding resolved cards does not remove the prototype's bounded journal/storage limits or invent successful outcomes.

## Authority setup, fully offline

1. Open **Hub** first to load the one shared journal, then open **Command**. The fourth tab reuses that session and Bluetooth mesh; it never creates a competing writer.
2. On the authority device, copy the full 64-character device-key fingerprint. In **Authority keys & export → Approve a key in person**, enter that full key and a unit label after comparing it in person. A configured phone screen lock is requested before approval.
3. To publish from that device, approve its own key and enable **Authority broadcast mode**. An ordinary device with no approved key cannot use the publishing API successfully.
4. On each receiving citizen phone, separately compare and approve the authority key. Trust is local; it is never granted by a remote profile, claimed unit name, relayed packet or broadcast flag. No government roots/delegations are bundled. **Locally approved** means exactly that, not NDRF/SDRF accreditation.
5. The Command queue filters **Unassigned needs**, **Under official response**, and **Community resolved**. Reporter-selected urgency sorts first, followed by recognized affirmative priority needs. It is not a medical diagnosis.
6. **Respond as authority** records the unit and instructions. The citizen card shows an official-response banner only for locally approved, non-equivocating signing keys. Unapproved signed claims are retained but labeled **UNVERIFIED AUTHORITY CLAIM**. Existing volunteers and arrival records stay intact; coordinate before sending a second team. A response commitment does not prove arrival or rescue.
7. **New official advisory** broadcasts a category, title, landmark directions and claimed urgency. Categories are camp location, evacuation warning and safe water. These are source statements; they do not certify route/water safety or clear hazard zones.
8. **Review / revoke approved keys** removes local authority status immediately and disables that key's local broadcast setting. Original history remains. Returning to Hub refreshes the trust labels.

## Protocol extension

`OFFICIAL_DISPATCH` uses `incident=ref=report UUID`, a distinct event ID, unit `detail`, and action `text`. `OFFICIAL_ADVISORY` uses `incident=ref=id`, a known category in `detail`, and title/directions in `text`.

Both carry signed `level` metadata `A1|positive-sequence|claimed-epoch-ms|urgency`. The sender reserves sequence numbers durably before publication; gaps after failures are allowed. Duplicate event IDs are idempotent. Same-key sequence equivocation quarantines both claims regardless of packet order. Lower sequence events may legitimately arrive after higher ones during rejoin; they are not discarded on that basis. Device clocks remain unverified.

The pasted task described monotonic sequence/timestamps as existing EN-PEER-1 invariants, but the baseline Android envelope did not contain them. A1 adds them specifically to authority events without rewriting existing signatures. The canonical Rust JSON `EventEnvelope` remains a separate contract. Rust `validate_peer_authority_fields` and `schemas/authority-peer.schema.json` validate the Android extension's fields; shape validation grants no authority role. `schemas/claim-analysis.schema.json` describes JNI clause output separately from the older explanation-fixture schema.

## Export

**Authority keys & export → Export CAP-compatible ledger** asks for confirmation and an Android document destination. The ZIP contains original signed frame bytes in `ledger.json` plus one CAP-shaped XML alert per report/authority event. It uses CAP 1.2 namespace, explicit timezone, `Test` status, restricted scope, unknown severity/urgency/certainty, and local trust provenance. Forbidden XML characters are normalized only in the presentation export; original signed bytes remain intact.

This follows the [OASIS CAP 1.2 specification](https://docs.oasis-open.org/emergency/cap/v1.2/CAP-v1.2.html). Export XML parsing, escaping and required test/provenance fields are checked; complete formal CAP conformance and NDMA endpoint ingestion are not certified. There is no automatic uplink or cloud dependency. Export includes sensitive report/location data: choose the intended recipient and destination explicitly. If the phone locks during the document picker, unlock and repeat the export.

## Phone acceptance checks

- A reports the exact Hinglish example; verify three clauses, affirmative boat, negated medical help.
- B volunteers, A assigns, B enters the in-person code, then B withdraws with a reason. A sees the request reopen; C can volunteer, receive a new code and finish the flow.
- After A records the replacement's outcome, the card leaves the active feed on synchronized phones and remains in resolved history.
- Approve authority A's key locally on A and B; leave C unapproved. A signs a response. B shows local key approval; C shows an unverified claim. An ordinary device cannot publish through Command until locally provisioned and enabled.
- Broadcast an advisory, revoke the authority key on B, and verify its trust label changes without deleting the signed message.
- Export a synthetic ledger to a chosen destination and inspect the ZIP. Continue the [Bluetooth group checks](MESH-V07-PHONE-TEST.md), using 0.8.0 on all phones.
