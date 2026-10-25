> Implementation scope: reducer behavior below is a required specification. The current core/simulator slice does not implement the complete lifecycle reducer or partition reconciliation.

# Emergency Network Protocol Invariants

Status: PROPOSED / IMPLEMENTED (Phase 1 Domain Contract)  
Workstream: Domain (`team/domain`)  
Owner: Contributor  
Review status: specification with limited Codex checks; full platform integration is not approved

---

## 1. Overview

Protocol invariants are immutable safety and correctness rules that must hold across all node states, network partitions, event ordering permutations, and adversarial conditions.

Every invariant is assigned a stable ID (`INV-01` through `INV-12`), followed by its formal statement, rationale, valid positive example, and concrete violation counterexample.

---

## 2. Invariant Catalog

### INV-01: Explicit Human Acceptance Required for Assignment
- **Statement**: An incident assignment is legally and operationally binding on a responder if and only if an `accept` event signed by that responder's private key with `human_confirmation_flag = true` is received.
- **Rationale**: Transport-layer receipts, automated routing algorithms, and opportunistic mesh hops cannot consent on behalf of a human being. A volunteer cannot be deployed without their explicit conscious agreement.
- **Positive Example**: Responder Bob receives an `offer` prompt on his Android device. Bob reads the details, taps "Accept", and signs an `accept` event containing `human_confirmation_flag: true`.
- **Violation Counterexample**: A simulator or automatic dispatch daemon detects Bob's device is within 100 meters of a victim and automatically emits an `accept` event without Bob touching the screen. **Violation: Automated consent.**

---

### INV-02: Transport ACK Does Not Imply Consent or Delivery to Human
- **Statement**: A radio-level acknowledgment (e.g., BLE ATT ACK, 802.15.4 MAC ACK) proves only that physical packet frames arrived at a radio chip buffer. It must never be interpreted as human awareness, agreement, or intent to respond.
- **Rationale**: An unattended phone in a pocket, a phone with a locked screen, or a dead battery during message transfer can acknowledge radio frames without the human ever seeing the screen.
- **Positive Example**: Device A transmits an incident to Device B. Device B's radio ACKs the BLE packet. Device A records status as `FORWARDED_TO_PEER_RADIO`, leaving incident state as `REPORTED (UNACCEPTED)`.
- **Violation Counterexample**: Device A marks the assignment as `ACCEPTED_BY_RESPONDER_B` immediately upon receiving the BLE MAC ACK from Device B. Responder B never wakes up. **Violation: Transport conflated with human consent.**

---

### INV-03: Protected Physical Arrival
- **Statement**: Once a responder's state is recorded as `ARRIVED` or `ENGAGED` for an incident, an incoming remote `canceled` event from an originator or partitioned coordinator must NOT automatically abort the local response. Cancellation of an arrived responder requires an explicit `stand_down_req` and a signed `stand_down_ack` from the responder.
- **Rationale**: If a responder has physically arrived at a disaster scene (e.g., knee-deep in water at an apartment), canceling them remotely due to a delayed network packet, false report, or panicked relative could leave a victim unattended or endanger the responder.
- **Positive Example**: Responder Carol is `ARRIVED` at Victim V's home. A remote island sends `canceled`. Carol's phone flags the conflict: `DISPUTED_CANCELLATION`, sounds an alert, and prompts Carol: *"Remote cancellation received. Stand down?"* Carol inspects the scene, confirms victim is still in danger, and taps *"Decline Stand-Down"*.
- **Violation Counterexample**: Carol arrives at a burning building. A rogue packet `canceled` arrives from a partitioned node. The app automatically clears Carol's screen and sets the status to `IDLE`, causing Carol to leave before verifying safety. **Violation: Silent remote cancellation.**

---

### INV-04: Silence Means UNKNOWN
- **Statement**: The absence of periodic beacons, heartbeats, or event confirmations from a node means its status is strictly `UNKNOWN`. The protocol must never infer that a victim is rescued, safe, or deceased, or that a responder has safely returned, solely from radio silence.
- **Rationale**: In disasters, radio links drop due to distance, building collapse, flood waters, or dead batteries. Inferring safety or death from radio silence leads to premature cessation of rescue efforts.
- **Positive Example**: Victim node V stops transmitting beacons for 4 hours. The domain reducer updates V's connection status to `UNREACHABLE (LAST_SEEN 4h ago)` and retains the incident status as `ACTIVE_DISTRESS (STATUS_UNKNOWN)`.
- **Violation Counterexample**: A timeout fires after 30 minutes of no heartbeat from Victim V. The system marks Incident V as `RESOLVED_AUTO_CLOSED`. **Violation: Inferring resolution from silence.**

---

### INV-05: Preserved Raw Text and Provenance
- **Statement**: The verbatim user text (`raw_text`) and sensor coordinates originally entered by the reporting party must be preserved without loss, truncation, or substitution throughout the entire event lifecycle and across all forwarding hops.
- **Rationale**: Natural language processing models, heuristic keyword extractors, and coordinate projections can make catastrophic errors (e.g., misclassifying "no boat available" as "boat available", or mistranslating a dialect). First responders must always be able to inspect the ground-truth raw words.
- **Positive Example**: User submits `"Need insulin for dad, ground floor flooded"`. Extracted tags: `[MEDICATION, FLOOD]`. In all subsequent `offer`, `accept`, and `en_route` views, the exact string `"Need insulin for dad, ground floor flooded"` is transmitted and displayed verbatim alongside tags.
- **Violation Counterexample**: An intermediary node parses the text with a local model, extracts `{tag: "MEDICAL"}`, deletes the `raw_text` to save 50 bytes of BLE payload, and forwards only the tag. **Violation: Loss of raw provenance.**

---

### INV-06: No Automatic Merging of Similar Incidents
- **Statement**: Incidents occurring at similar geographic coordinates or with similar text descriptions must never be automatically merged into a single incident ID. They may only be linked via a non-destructive `duplicate_suspected` reference.
- **Rationale**: In multi-story buildings, dense urban areas, or refugee camps, multiple distinct households facing distinct crises may be located within 10 meters of each other. Auto-merging them cancels or hides valid distress calls.
- **Positive Example**: Incident A is reported at (28.6139, 77.2090) - "Floor 1 water rising". Incident B is reported at (28.6139, 77.2090) - "Floor 2 infant needs baby formula". The system creates two distinct incident IDs and displays an advisory link: *"Possible co-located incident: Incident B"*.
- **Violation Counterexample**: The dispatch system runs a spatial clustering algorithm, observes distance < 25m, merges Incident B into Incident A, and drops Incident B. Responders only bring sandbags, leaving the infant without formula. **Violation: Automatic incident merging.**

---

### INV-07: Key Possession Does Not Equal Human Identity or Professional Credential
- **Statement**: Successful verification of an Ed25519 signature verifies only that the event author possesses the private key. It must never be presented to users as proof of verified human identity, legal authority, or clinical medical qualification.
- **Rationale**: Any actor can generate an arbitrary number of Ed25519 key pairs. A signature cannot attest to medical licensure, police authorization, or physical uniqueness.
- **Positive Example**: An incoming `offer` signed by Key `0x7f8b...` claims `capability: "SURGEON"`. The UI displays: *"Offer received from unverified contact (Key: 7f8b...). Self-claimed skill: Surgeon. Warning: No verified medical credential."*
- **Violation Counterexample**: The app verifies the signature of Key `0x7f8b...` and displays a green badge: *"Verified Medical Professional"*. **Violation: Conflating cryptographic key control with human credential.**

---

### INV-08: Partition Rejoin Preserves Concurrent History
- **Statement**: When two previously partitioned network islands rejoin, all non-duplicate events from both islands must be merged into the local append-only event graph. If concurrent conflicting assignments occurred, both assignments must remain visible, and the system must flag a `DISPUTED` or `CONCURRENT_DISPATCH` condition rather than silently discarding one branch.
- **Rationale**: If Island 1 dispatched Responder Alice and Island 2 dispatched Responder Bob to the same incident, discarding either history causes one responder to lose track of their mission, leading to duplicated or abandoned tasks.
- **Positive Example**: Island 1 confirms Alice; Island 2 confirms Bob. On rejoin, both `confirm` events are added to the causal graph. The reducer sets incident assignment to `CONCURRENT_ASSIGNMENT [Alice, Bob]`. Both responders are alerted to coordinate in person.
- **Violation Counterexample**: Upon rejoin, the node compares timestamps, picks Bob because his clock was 1 second ahead, and deletes Alice's confirmation event from the database. Alice continues walking without knowing she was dropped. **Violation: Silent deletion of concurrent history.**

---

### INV-09: Monotonic Sequence Ordering and Reboot Uncertainty
- **Statement**: Within a single `session_id`, events from a sender must have strictly increasing `sequence_num`. Across different `session_id`s (indicating a device reboot or application restart), sequence numbers may reset, and time comparisons must explicitly account for uncertain wall-clock windows.
- **Rationale**: Devices in an emergency may reboot due to battery swap or thermal crash. If a protocol enforces a global monotonic counter across reboots without persistent atomic storage, a rebooted device will be permanently locked out by replay filters.
- **Positive Example**: Device boots with `session_id = S1`, sends events with sequences 1, 2, 3. Device crashes and reboots with `session_id = S2`. It sends an event with `session_id = S2, sequence_num = 1`. Peers accept the event because `session_id` is fresh, while rejecting any new events for `S1` with sequence <= 3.
- **Violation Counterexample**: Peer rejects the event from `S2` because sequence 1 is less than sequence 3 previously seen from that public key. **Violation: Rejection of valid post-reboot event.**

---

### INV-10: Stand-Down Requires Explicit Responder Acknowledgment
- **Statement**: A transition of an active responder from `EN_ROUTE`, `ARRIVED`, or `ENGAGED` back to `STAND_DOWN` or `CANCELED` requires receipt of a `stand_down_ack` event signed by that responder.
- **Rationale**: Responders in the field cannot have their physical tasks halted by external entities without confirming they received the order and can safely withdraw.
- **Positive Example**: Dispatch coordinator issues `stand_down_req` because another team arrived first. Responder Dan receives the request, ensures he is not in immediate danger, taps "Acknowledge Stand-Down", and transmits `stand_down_ack`.
- **Violation Counterexample**: Dispatcher issues `stand_down_req`. The system immediately clears Dan's route navigation without waiting for Dan's device to receive or acknowledge the request. **Violation: Unacknowledged stand-down.**

---

### INV-11: Bounded Resource Budgets
- **Statement**: All event payloads, string fields, causal parent lists, and in-memory event queues must have fixed, compile-time upper bounds. Any incoming event exceeding any limit must be rejected at the earliest parsing stage before allocation or cryptographic verification.
- **Rationale**: Battery-constrained Android devices will crash or run out of memory (OOM) if an attacker or malfunctioning node floods the radio with megabyte-sized JSON payloads or millions of causal references.
- **Positive Example**: A received packet has `payload_length = 1500 bytes`. The byte parser checks `MAX_PAYLOAD_BYTES (1024)` / `MAX_ENVELOPE_BYTES (2048)`, rejects the packet immediately, and does not parse JSON or allocate memory.
- **Violation Counterexample**: Node parses an incoming 50 MB JSON payload into memory, causing an Android out-of-memory exception and crashing the emergency app during a hurricane. **Violation: Unbounded resource consumption.**

---

### INV-12: Independent Trust Dimensions
- **Statement**: Trust scores for an entity must be separated into independent orthogonal dimensions: (1) Identity / Key Control, (2) Claim Factual Truth, (3) Hazard Report Corroboration, and (4) Mesh Forwarding Reliability. A high score in one dimension must never inflate another.
- **Rationale**: A node that faithfully forwards 1,000 radio packets (high routing reliability) may still report false medical claims or fake flood observations (zero claim truth).
- **Positive Example**: Node X has forwarded 500 BLE messages without packet drops (`ForwardingTrust = 0.98`). Node X submits an uncorroborated report that a main bridge is collapsed. The system treats the report as `UNVERIFIED_HAZARD` (`ClaimTrust = 0.20`), not trusting the claim just because the node is a good router.
- **Violation Counterexample**: The system maintains a single 1-to-5 star rating for each node. Node X gets 5 stars for routing, so its unverified hazard report is automatically published as ground truth to all rescue teams. **Violation: Collapsing orthogonal trust dimensions.**

---

### INV-13: Bilateral Handover Consent
- **Statement**: Transferring an active emergency assignment via `handover` requires an explicit causal reference (`new_responder_accept_event_id`) to the receiving responder's independently signed `accept` event.
- **Rationale**: An assigned responder cannot unilaterally transfer responsibility to another peer or fabricate their consent without the receiving responder's conscious, signed acceptance.
- **Positive Example**: Responder Alice is on-site but battery is depleted. Responder Bob arrives and signs an `accept` event. Alice emits a `handover` event referencing Bob's `accept` event ID. The system transitions Bob to active responder with bilateral provenance.
- **Violation Counterexample**: Responder Alice wants to leave, emits a `handover` naming Bob's public key without Bob having accepted or consented. Bob is unaware, and the patient is abandoned. **Violation: Unilateral handover fabrication.**
