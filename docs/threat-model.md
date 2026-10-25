# Emergency Network Threat Model & Adversarial Analysis

Status: PROPOSED / IMPLEMENTED (Phase 1 Domain Contract)  
Workstream: Domain (`team/domain`)  
Owner: Contributor  
Reviewed by: Codex (Platform Integration)

---

## 1. Security Context & Attacker Model

In an off-grid humanitarian emergency or natural disaster, adversary motivations range from active malice (looting, sabotage, terror, state censorship) to selfish opportunism (hoarding scarce medical supplies/evacuation resources) and accidental misinformation (distressed civilians forwarding rumors, malfunctioning sensors).

We consider three attacker tiers:
1. **Passive Observers**: Eavesdroppers sniffing BLE radio packets to locate vulnerable victims, track responder movements, or map community density.
2. **Untrusted / Malicious Relays**: Intermediate mesh nodes that drop packets, delay propagation, reorder causal chains, alter plaintext headers, or duplicate expired traffic.
3. **Compromised / Malicious Endpoints**: Nodes possessing valid cryptographic key pairs that actively inject forged incident requests, fabricate high-level medical credentials, report false hazards, claim false arrivals, or exhaust network and device resources.

---

## 2. Threat Analysis Matrix

The threat model follows the strict schema:
`Threat` ➔ `Affected Fact` ➔ `Mitigation Proposal` ➔ `Limit` ➔ `Concrete Scenario`

---

### T1: Malicious Relay Dropping or Fabricating Human Consent
- **Threat**: A rogue relay node captures an `offer` from a responder and broadcasts a synthetic or replayed message claiming the responder accepted the task, or drops the legitimate response.
- **Affected Fact**: Whether a qualified human responder actually read the request, weighed the risk, and agreed to respond (`Human Acceptance`).
- **Mitigation Proposal**:
  - The protocol requires every `accept` event to contain an explicit `human_confirmation_flag = true` and to be signed directly with the responder's private key (`Ed25519`).
  - Transport-layer ACKs and relay forwarding receipts are strictly isolated from application-layer consent.
- **Limit**: Cryptography proves key possession, not physical human consciousness (e.g., if a responder's unlocked phone is stolen, an attacker with the unlocked device can sign an `accept`).
- **Concrete Scenario**: Relay R wants to redirect responder Alice away from an apartment so R's associates can loot it. R cannot forge Alice's cryptographic `accept` or `decline` signature, preventing R from committing Alice to fake calls without her private key.

---

### T2: False Arrival Claim to Suppress Genuine Dispatch
- **Threat**: An attacker generates an `arrived` event for an urgent medical incident they have not attended, aiming to trick dispatchers into believing the emergency is resolved.
- **Affected Fact**: Physical presence of assistance at the victim's location (`Physical Arrival`).
- **Mitigation Proposal**:
  - `arrived` events are explicitly tagged with `verification_level`:
    1. `SELF_REPORTED`: Uncorroborated responder assertion.
    2. `WITNESS_CORROBORATED`: Signed by independent witness on-scene.
    3. `DIRECT_BEACON_ENCOUNTER`: Direct short-range RSSI/BLE exchange between victim device and responder device.
  - A self-reported arrival does not automatically mark an incident as `RESOLVED`.
  - Originator (victim) retains independent authority to report status or dispute arrival.
- **Limit**: In pure peer-to-peer radio without a cellular network or trusted third party, if victim device is battery-dead, a fraudulent `arrived` report cannot be immediately refuted over radio until someone physically visits the site.
- **Concrete Scenario**: Attacker Mallory wants to prevent insulin from reaching a victim in a flood zone. Mallory broadcasts `arrived` for the incident. The domain reducer updates state to `ARRIVED (SELF_REPORTED by Mallory)`. However, when Alice (genuine responder) also arrives or victim's node beacons, the system preserves both records. If Mallory fails to issue `resolved` with victim acknowledgment, the incident triggers an `UNVERIFIED_ARRIVAL` alert rather than silent closure.

---

### T3: Silent Remote Cancellation of On-Site Responder
- **Threat**: Two radio partitions form. On Island Alpha, Responder Alice receives dispatch and arrives at the victim's house. On Island Beta, the victim's panicked relative emits a `canceled` request (e.g. thinking they can walk out). When islands merge, the cancellation message propagates.
- **Affected Fact**: Responder Alice's on-site engagement and victim safety.
- **Mitigation Proposal**:
  - **Arrival Protection Invariant (`INV-03`)**: A node whose local state is `ARRIVED` or `ENGAGED` rejects direct remote `canceled` events.
  - The reducer transitions to `DISPUTED_CANCELLATION` and requires an interactive `stand_down_req` and explicit, signed `stand_down_ack` from the arrived responder before terminating the mission.
- **Limit**: If the responder's phone runs out of battery, the stand-down cannot be electronically acknowledged, requiring local physical verbal handover.
- **Concrete Scenario**: Flooding hits a valley. Alice wades through waist-deep water to reach an elderly resident. Meanwhile, remote island transmits `canceled`. Alice's device receives the packet upon mesh reconnection. The app does NOT dismiss the mission; it displays: *"Remote cancellation received, but you are marked ARRIVED. Confirm stand-down or continue care?"* Alice taps *"Decline stand-down; resident still stranded"*.

---

### T4: Sybil Attack Creating Illusion of Consensus or Scarcity
- **Threat**: An attacker spins up 50 virtual nodes with distinct Ed25519 key pairs on a laptop with a Bluetooth dongle, broadcasting 50 `offer`s or 50 hazard confirmations.
- **Affected Fact**: Community density, consensus on hazard safety, and responder availability.
- **Mitigation Proposal**:
  - The domain layer explicitly treats: **40 cryptographic keys ≠ 40 humans**.
  - Triage and matching policies enforce correlation caps per radio neighbor / MAC address cluster.
  - Reputation is tied to physical direct-encounter history (`Encounter Web`), not sheer key count.
  - Ingress traffic budget strictly limits how many new key registrations are processed per minute.
- **Limit**: A distributed attacker with multiple physical radios spread over an area can still generate multiple radio identities; the protocol cannot guarantee absolute Sybil resistance without centralized identity.
- **Concrete Scenario**: Attacker broadcasts 50 different offers for a boat rescue to flood the matching engine and prevent real boats from being dispatched. The domain matching policy caps offers from unverified stranger keys and surfaces only verified encounter keys or warns dispatcher of an anomalous single-hop burst of 50 new keys.

---

### T5: Poisoned Hazard Reports (Fake Clear over Submerged Roads)
- **Threat**: An attacker broadcasts a `hazard_update` event declaring a submerged, collapsed bridge "SAFE_AND_CLEAR", or reports a safe evacuation route "IMPASSABLE_FLOOD".
- **Affected Fact**: Traversability of physical roads and bridges (`Route Safety`).
- **Mitigation Proposal**:
  - Asymmetric safety policy: It is easy to close a route, hard to open it.
  - A hazard report requires only 1 observation to raise a warning/caution on an edge.
  - An "all-clear" report **cannot** erase a hazard observation unless corroborated by multiple distinct physical encounter keys or the original reporting key.
  - All hazard reports carry `source`, `age`, and `uncertainty_radius_m`.
- **Limit**: If physical ground truth changed (water receded), routing will remain conservative (holding or detouring) until sufficient corroborated reports arrive.
- **Concrete Scenario**: Road to clinic is flooded. Attacker sends "Road Dry". Alice's route planner notes the existing flood observation and refuses to clear the hazard flag because the "all-clear" comes from an unverified single key with no prior encounter trust.

---

### T6: Forged Medical Credentials & Specialization Claims
- **Threat**: A responder claims to be a "Board-Certified Trauma Surgeon" or to carry "Portable Dialysis Equipment" to be assigned critical tasks.
- **Affected Fact**: Responder clinical qualification and specialized equipment availability.
- **Mitigation Proposal**:
  - The protocol explicitly separates: **Self-Claimed Capability ≠ Verified Professional Credential**.
  - Capability tags carry an evidence level: `SELF_CLAIMED`, `PEER_WITNESSED`, `CRYPTOGRAPHIC_CREDENTIAL`.
  - In the absence of an offline cryptographic verifiable credential issued by a known authority, matching algorithms treat capabilities as self-assertions and show prominent UI disclaimers.
  - Urgent triage algorithms match on proximity and general first-aid availability, never assuming hospital-level interventions.
- **Limit**: Off-grid mesh cannot query online medical licensing registries.
- **Concrete Scenario**: Attacker claims "Neurosurgeon" to receive medical dispatch. Dispatch matching flags the claim as `UNVERIFIED_SELF_CLAIM` and displays: *"Responder has claimed specialized medical skill. No offline cryptographic credential presented. Verify credentials in person before procedure."*

---

### T7: Replay of Expired Incidents or Resolved Requests
- **Threat**: Attacker captures old `incident_report` events from yesterday's storm and rebroadcasts them today to divert rescue boats to empty locations.
- **Affected Fact**: Freshness and validity of an active distress call.
- **Mitigation Proposal**:
  - Every event envelope includes `time_record` (approximate epoch + uncertainty), `session_id`, and `sequence_num`.
  - Incidents have an explicit time-to-live (`incident_ttl_ms`).
  - Nodes maintain a persistent tombstone set of resolved/expired `incident_id`s. An incoming event for a known resolved incident is dropped or archived without re-opening.
- **Limit**: After node cold reboot without real-time clock, node depends on monotonic boot delta and peer consensus windows.
- **Concrete Scenario**: Attacker replays `incident_report` for Incident #42 (resolved 12 hours ago). Nodes consult local tombstone storage, recognize `incident_id = 42` is `RESOLVED`, and suppress notification to responders.

---

### T8: Battery & Storage Exhaustion via Flood Lure
- **Threat**: Attacker sends a storm of 1,000 malformed or maximum-size packets per minute over BLE, forcing victim and responder devices to stay awake, decode JSON, compute Ed25519 signatures, and run out of battery.
- **Affected Fact**: Device operational lifetime during an off-grid crisis.
- **Mitigation Proposal**:
  - **Bounded Ingress Token Bucket**: Max 2 events per second per radio MAC; max 500 active events in memory.
  - **Fail-Fast Structural Validation**: Fast length checks and schema checks *before* expensive signature verification.
  - Small fixed size limits: Max envelope 1024 bytes, max payload 512 bytes.
  - Bounded unknown-sender SOS allowance: Rate-limit unverified keys to prevent buffer blowup.
- **Limit**: Radio hardware must still wake up at Layer 1/2 to receive the BLE preamble. Complete RF jamming is an inherent physics limitation of radio.
- **Concrete Scenario**: Attacker blasts 500 KB of garbage JSON. The node's parser immediately rejects packets exceeding 1024 bytes at byte 1025 without parsing, preserving CPU and battery.

---

### T9: Passive Eavesdropping & Location Tracking
- **Threat**: Looters monitor BLE broadcasts to see where vulnerable victims live and which houses have evacuated.
- **Affected Fact**: Privacy and physical safety of victims.
- **Mitigation Proposal**:
  - Disclosure classes: `PUBLIC`, `COMMUNITY`, `RESTRICTED`.
  - Coarse location in public discovery: Initial beacon exposes only coarse neighborhood grid, not exact apartment numbers or precise GPS.
  - End-to-end encrypted payload for `RESTRICTED` events: Precise location and sensitive medical details (e.g. "insulin", "elderly female alone") are encrypted using the confirmed responder's public key once an offer is accepted.
- **Limit**: Coarse location still narrows down search area to neighborhood.
- **Concrete Scenario**: Victim requests help. Public broadcast says: "Medical request, Grid Cell NW-4". Once Responder Alice is confirmed, Alice and Victim perform an encrypted Diffie-Hellman exchange, revealing exact address "Flat 3B, 14 Elm St" only to Alice.

---

### T10: Corrupted or Stripped Signatures by Malicious Relays
- **Threat**: Relay modifies 1 byte in payload or replaces signature with random bytes to invalidate messages.
- **Affected Fact**: Message integrity and authenticity.
- **Mitigation Proposal**:
  - Signatures cover the canonical binary/JSON representation of the envelope minus the `signature` field itself.
  - If a signature fails, the packet is immediately dropped with reason `SIGNATURE_VERIFICATION_FAILED`.
  - Relays are forbidden from altering envelopes; relays only decrement `ttl_hops` in an outer hop container or transport framing, leaving the signed inner envelope untouched.
- **Limit**: Dropped packets reduce delivery reliability; mesh requires multi-path forwarding to route around bad relays.
- **Concrete Scenario**: Relay changes `urgency_claim` from `LOW` to `CRITICAL`. Signature check at receiving node detects digest mismatch and rejects packet immediately.
