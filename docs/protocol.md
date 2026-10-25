> Implementation scope: reducer behavior below is a required specification. The current core/simulator slice does not implement the complete lifecycle reducer or partition reconciliation.

> Review JSON clarifications: event structures reject unknown fields; hex identifiers remain lowercase. Optional approximate epoch and uncertainty may be absent or null (unknown). Sequence numbers accept exact integral decimal/exponent notation and retain the 2^63-1 bound. See docs/domain/TRIAGE-CONTRACT-FIX.md for representation and validation details; this is not a signing canonicalization definition.

# Emergency Network Protocol Specification (v0.1.0)

Status: PROPOSED / IMPLEMENTED (Phase 1 Domain Contract)  
Workstream: Domain (`team/domain`)  
Owner: Contributor  
Review status: specification with limited Codex checks; full platform integration is not approved

---

## 1. Overview & Core Philosophy

Emergency Network is an Android-first decentralized research prototype for emergency coordination when internet, cellular infrastructure, and electrical grid fail. Devices communicate over peer-to-peer radio (e.g., Bluetooth Low Energy).

### 1.1 Operating Environment & Zero-Trust Assumptions
1. **Unreliable Peer-to-Peer Radio**: Packets may be dropped, delayed, duplicated, fragmented, or received out of order. Partitions and radio network islands are normal operating conditions.
2. **Untrusted Relays & Observers**: Any relay node may observe traffic patterns, drop packets, attempt replay attacks, or modify unauthenticated bits. Relays cannot be assumed honest.
3. **Unverified Claims & Signatures**: A cryptographic signature proves possession of a private key. It **never** proves:
   - Physical human identity or uniqueness.
   - Professional qualification (e.g., being a certified doctor, paramedic, or rescue technician).
   - Truth of reported physical distress or medical needs.
   - Accuracy of reported GPS coordinates or hazard observations.
4. **No Central Authority or Global Clock**: Nodes do not have access to NTP servers or synchronized wall clocks. Monotonic boot time and uncertain time windows must be modeled explicitly.
5. **No Cloud or Central Database**: State is maintained locally on independent node stores. Synchronization is achieved via bounded peer-to-peer causal event gossip.

---

## 2. Fundamental Boundary Invariants

The protocol enforces four non-negotiable boundaries:

```
[ Radio ACK ]  ≠  [ Human Acceptance ]  ≠  [ Confirmation ]  ≠  [ Physical Arrival ]
   (Layer 2)           (Responder Consent)     (Dispatcher Binding)    (Physical Scene)
```

1. **Radio ACK ≠ Human Acceptance**:
   A radio acknowledgment confirms only that a packet was received by a peer's radio hardware. It does **not** imply that a human read the message, understood it, or accepted an assignment. Human acceptance requires an explicit, cryptographically signed `accept` event initiated by responder user action.
2. **Human Acceptance ≠ Confirmation**:
   A responder's willingness to help (`accept`) does not guarantee they are the sole or selected responder. An assignment is binding only when confirmed (`confirm`) by the originator or dispatch coordinator.
3. **Confirmation ≠ Physical Arrival**:
   A confirmed dispatch is an intention to travel. It does not mean the responder is on-site. Physical arrival (`arrived`) must be reported separately.
4. **Self-Reported Arrival ≠ Absolute Proof**:
   Self-reported arrival is an assertion by the responder's device. The protocol distinguishes `SELF_REPORTED` from `WITNESS_CORROBORATED` and `DIRECT_BEACON_ENCOUNTER`.
5. **Silence Means UNKNOWN**:
   Loss of radio heartbeat or unresponsiveness means status is **unknown**. The protocol must never infer that a victim is safe, rescued, or deceased, or that a responder has abandoned their post, solely from silence.
6. **Arrival Protects Against Silent Remote Cancellation**:
   Once a responder has reported `arrived` or `engaged` at an incident scene, an incoming remote `canceled` event from an originator or partitioned coordinator **must not silently abort** their local dispatch. Cancellation of an arrived responder requires explicit stand-down negotiation (`stand_down_req` and signed `stand_down_ack`) or formal `handover`.

---

## 3. Clock, Time & Sequence Model

In off-grid scenarios, wall-clock time is frequently inaccurate, desynchronized, or manipulated. The protocol uses a hybrid monotonic and bounded-uncertainty time model:

### 3.1 Monotonic Age Within a Boot Session
- Each node maintains a local monotonic counter: `monotonic_ms_since_boot`.
- An event includes `session_id` (a fresh random 128-bit UUID generated at node boot) and `sequence_num` (a 64-bit strictly increasing integer per session).
- Within the same `session_id`, events from a sender are strictly ordered by `sequence_num`.

### 3.2 Uncertain Wall-Clock Representation
When estimating wall-clock time (for human display and TTL expiration), the protocol requires explicit disclosure of uncertainty:
```json
{
  "timestamp_type": "APPROX_WALL_CLOCK",
  "approx_epoch_ms": 1792998000000,
  "uncertainty_ms": 300000,
  "monotonic_ms": 421500,
  "session_id": "a1b2c3d4-e5f6-7a8b-9c0d-1e2f3a4b5c6d"
}
```
- If GPS or cell lock was recently lost, `uncertainty_ms` expands accordingly.
- After node reboot, `session_id` changes. Replay filters must not reject valid post-reboot events solely due to lower sequence numbers across different sessions.

---

## 4. Bounded Event Envelope

Every protocol message is encapsulated in a canonical `EventEnvelope`. To ensure operability over low-bandwidth BLE and fragmented packet buffers, all fields are strictly bounded.

### 4.1 Envelope Fields

| Field | Type | Bounds / Format | Description |
|---|---|---|---|
| `protocol_version` | String | Semver, max 8 chars (`0.1.0`) | Wire/schema compatibility version |
| `event_id` | String | UUIDv4 (36 chars) or SHA-256 hex | Unique, deterministic event identifier |
| `incident_id` | String | UUIDv4 (36 chars) | Unique identifier of the emergency incident |
| `event_type` | Enum | Max 32 chars | Type discriminator for the payload |
| `sender_pubkey` | String | Hex string (64 hex chars = 32 bytes) | Ed25519 public key of the event creator |
| `session_id` | String | UUIDv4 (36 chars) | Boot session of the sender |
| `sequence_num` | Integer | `0 <= seq <= 2^63 - 1` | Monotonic per-session sequence counter |
| `time_record` | Object | Valid TimeRecord structure | Hybrid monotonic and uncertain time |
| `causal_parents` | Array[String] | 0 to 8 UUIDv4 strings | Immediate predecessor event IDs in the causal graph |
| `ttl_hops` | Integer | `0 <= ttl <= 7` | Remaining forwarding hop budget (transport framing; see Section 4.3) |
| `disclosure_class` | Enum | `PUBLIC`, `COMMUNITY`, `RESTRICTED` | Privacy & distribution boundary |
| `payload` | Object | Specific to `event_type`, max 1024 bytes | Typed event payload |
| `signature` | String | Hex string (128 hex chars = 64 bytes) | Ed25519 signature over canonical immutable envelope content |

### 4.2 Numeric Resource Budgets (Constants)

```
MAX_ENVELOPE_BYTES      = 2048 bytes (uncompressed JSON review format; accommodates JSON schema overhead and hex signatures)
MAX_PAYLOAD_BYTES       = 1024 bytes
MAX_RAW_TEXT_CHARS      = 256 unicode characters
MAX_CAUSAL_PARENTS      = 8 parent references
MAX_HOPS_TTL            = 7 hops
MAX_SEQUENCE_NUM        = 9223372036854775807 (2^63 - 1)
MAX_ACTIVE_EVENTS_NODE  = 500 events (FIFO prune of expired resolved events)
MAX_INGRESS_RATE_SENDER = 2 events / second (burst up to 5)
```

### 4.3 Signing Coverage and Hop Budget Separation
- **Immutable Source Envelope**: The originator signs the canonical source representation (version, event_id, incident_id, event_type, sender_pubkey, session_id, sequence_num, time_record, causal_parents, disclosure_class, and payload).
- **Mutable Transport Framing**: Forwarding relays decrement `ttl_hops` as packet transport framing across BLE/Wi-Fi Direct hops. The mutable `ttl_hops` counter is managed in transport framing so that mesh relays can decrement the hop budget without invalidating the originator's Ed25519 cryptographic signature.
- **Wire Codec vs Review Interchange**: JSON serialization with `MAX_ENVELOPE_BYTES = 2048` is used for review, debugging, and schema contract interchange. Binary over-the-air packet fragmentation is handled at the platform transport layer in Phase 4.

---

## 5. Event Types & Lifecycle Specification

```
                [ incident_report ]
                        │
                        ▼
                     [ offer ]
                        │
                        ▼
                    [ accept ] (Explicit Human Consent)
                        │
                        ▼
                    [ confirm ] (Originator/Coordinator Binding)
                        │
                        ▼
                    [ en_route ]
                        │
                        ▼
                    [ arrived ] (Protected Arrival)
                        │
                        ▼
                    [ engaged ]
                        │
                        ▼
                    [ resolved ]

     Branching & Exception Transitions:
     - offer / accept  ──> [ declined ] (Incident remains open)
     - any unconfirmed ──> [ expired ] (Timeout reached)
     - en_route        ──> [ canceled ] (Originator cancel allowed before arrival)
     - arrived/engaged ──> [ stand_down_req ] ──> [ stand_down_ack ] (Negotiated cancel)
     - any state       ──> [ handover ] (Transfer to another responder)
     - concurrent split──> [ disputed ] (Conflicting assignments preserved)
```

### 5.1 Event Type Definitions

#### 1. `incident_report`
- **Issuer**: Originator (Victim) or Witness.
- **Preconditions**: Fresh incident initiation.
- **Payload**:
  - `raw_text`: Preserved verbatim user text (e.g., `"Need insulin for dad, ground floor flooded"`).
  - `extracted_claims`: Machine/heuristic tags (`tag`, `confidence`, `evidence_provenance`).
  - `urgency_claim`: `LOW`, `MEDIUM`, `HIGH`, `CRITICAL` (self-reported, not medical diagnosis).
  - `location`: Estimate containing `latitude`, `longitude`, `uncertainty_radius_m`, `elevation_m`, `source` (`GPS_RAW`, `USER_MANUAL`, `CELL_APPROX`, `ESTIMATED`).
  - `reporter_role`: `VICTIM_SELF`, `WITNESS`, `RELAY_SUBMITTED`.

#### 2. `offer`
- **Issuer**: Responder.
- **Preconditions**: Incident is in `REPORTED` state; responder has evaluated matching feasibility.
- **Payload**:
  - `capabilities`: Array of capability tags (e.g. `["FIRST_AID", "BOAT"]`).
  - `capability_evidence`: `SELF_CLAIMED`, `PEER_WITNESSED`, `CREDENTIAL_PRESENTED`.
  - `eta_range_seconds`: `[min_eta, max_eta]`.
  - `offer_expires_ms`: Wall-clock/monotonic expiry time.

#### 3. `accept`
- **Issuer**: Responder.
- **Preconditions**: Responder human clicked "Accept Assignment" in Android UI.
- **Payload**:
  - `offer_event_id`: Reference to preceding `offer` event.
  - `human_confirmation_flag`: `true` (strictly required).
  - `acknowledged_risks`: Array of risk strings acknowledged by human responder.

#### 4. `confirm`
- **Issuer**: Originator or Designated Coordinator.
- **Preconditions**: Received valid `accept` event from responder; no conflicting prior confirmation on this island.
- **Payload**:
  - `responder_pubkey`: Public key of the confirmed responder.
  - `accept_event_id`: Reference to the `accept` event.
  - `instructions`: Optional short instruction (max 128 chars).

#### 5. `en_route`
- **Issuer**: Confirmed Responder.
- **Preconditions**: Incident is `CONFIRMED` for this responder.
- **Payload**:
  - `estimated_arrival_ms`: Estimated arrival timestamp.
  - `last_known_location`: Responder's coarse location estimate.

#### 6. `arrived` (Protected Arrival State)
- **Issuer**: Confirmed Responder or Witness.
- **Preconditions**: Responder is physically at the incident location.
- **Payload**:
  - `verification_level`: `SELF_REPORTED`, `WITNESS_CORROBORATED`, `DIRECT_BEACON_ENCOUNTER`.
  - `witness_pubkeys`: Optional array of witness keys present at scene.
  - `notes`: Short arrival status notes.

#### 7. `engaged`
- **Issuer**: Arrived Responder.
- **Preconditions**: Incident is in `ARRIVED` state. Responder is delivering care/action.
- **Payload**:
  - `resources_deployed`: Array of resource tags.
  - `on_scene_severity`: Updated situational assessment.

#### 8. `resolved`
- **Issuer**: Originator or Arrived Responder.
- **Preconditions**: Incident is in `ENGAGED` or `ARRIVED` state.
- **Payload**:
  - `resolution_type`: `ASSISTANCE_COMPLETED`, `PATIENT_TRANSFERRED`, `SELF_RESOLVED`, `FALSE_ALARM`.
  - `summary`: Short factual summary of resolution.

#### 9. `declined`
- **Issuer**: Responder.
- **Preconditions**: Responder cannot or chooses not to proceed.
- **Payload**:
  - `decline_reason`: `CAPABILITY_MISMATCH`, `HAZARD_BLOCKED`, `EXHAUSTION`, `REASSIGNED`.
  - **Invariant**: A decline leaves the victim incident open and available for re-matching!

#### 10. `expired`
- **Issuer**: Local node reducer.
- **Preconditions**: Monotonic or wall-clock TTL elapsed without required response.
- **Payload**:
  - `expired_event_id`: Target event that expired.
  - `reason`: `OFFER_TIMED_OUT`, `CONFIRMATION_TIMED_OUT`, `INCIDENT_TTL_REACHED`.

#### 11. `unreachable`
- **Issuer**: Local node observing silence.
- **Payload**:
  - `target_pubkey`: Node that is unreachable over radio.
  - `observation_window_ms`: Duration of silence.
  - **Invariant**: Pure observation. Does **not** mutate incident state to closed or abandoned.

#### 12. `canceled`
- **Issuer**: Originator.
- **Preconditions**: Originator wishes to cancel request.
- **Restricted Transition**: Allowed freely if state is `REPORTED`, `OFFERED`, `ACCEPTED`, or `CONFIRMED` (before departure). If state is `EN_ROUTE`, marks assignment cancellation. If state is `ARRIVED` or `ENGAGED`, direct `canceled` is **rejected** by reducer; reducer transitions to `DISPUTED_CANCELLATION` until responder issues `stand_down_ack`.

#### 13. `stand_down_req` & `stand_down_ack`
- **Issuer**: `stand_down_req` from Originator/Coordinator; `stand_down_ack` from Responder.
- **Preconditions**: Negotiated release of an arrived or en-route responder.
- **Payload**:
  - `incident_id`: Target incident.
  - `responder_pubkey`: Target responder.
  - `stand_down_reason`: Reason for request/acknowledgment.

#### 14. `handover`
- **Issuer**: Currently assigned Responder.
- **Preconditions**: Current responder must transfer duties to another responder (e.g., triage escalation, battery failure). Requires explicit causal acceptance reference from the new responder to prevent unilateral assignment fabrication.
- **Payload**:
  - `previous_responder_pubkey`: Handing over responder.
  - `new_responder_pubkey`: Receiving responder.
  - `new_responder_accept_event_id`: UUIDv4 referencing the new responder's independently signed `accept` event (establishes bilateral consent).
  - `handover_reason`: Reason for transfer.
  - `patient_status_summary`: Condition at handover.

#### 15. `disputed`
- **Issuer**: Any node detecting conflicting concurrent causal branches (e.g. partition rejoin with dual confirmation).
- **Payload**:
  - `competing_event_ids`: Array of conflicting event IDs.
  - `dispute_type`: `CONCURRENT_CONFIRMATION`, `CONCURRENT_CANCELLATION_ARRIVAL`, `CONFLICTING_HAZARD`.

---

## 6. Duplicate Detection & Island Rejoin Semantics

### 6.1 Duplicate Request Linking (No Auto-Merging)
During a disaster, multiple calls may arrive from the same apartment building or neighborhood:
- Example: "Apt 201 elderly woman diabetic" vs "Apt 204 flood water rising".
- **Rule**: The protocol **never** automatically merges incidents based solely on spatial proximity or text similarity. Auto-merging risks stranding real victims.
- Instead, the protocol generates a `duplicate_suspected` link containing confidence, shared radius, and rationale, requiring human dispatcher or responder confirmation to merge.

### 6.2 Partition Rejoin (Island Split-Brain)
When two radio islands form during a flood:
1. Island Alpha assigns Responder A to Incident 101; Responder A accepts, confirms, and reports `en_route`.
2. Island Beta assigns Responder B to Incident 101; Responder B accepts, confirms, and reports `arrived`.
3. The flood recedes, and Island Alpha and Beta establish radio contact.
- **Reconciliation Rule**:
  - Both event DAGs are merged without data loss.
  - The reducer preserves **both** assignments.
  - Because Responder B has `arrived`, Responder B's physical presence is recognized.
  - Responder A's device alerts: `"Incident already attended by Responder B on-site. Stand down or coordinate backup?"`.
  - Responder A can issue `stand_down_ack` or transition to `backup_responder`. Neither history is silently erased.

---

## 7. Actor Permissions Matrix

| Event Type | Victim / Originator | Responder | Witness | Coordinator | Relay |
|---|---|---|---|---|---|
| `incident_report` | Authoritative | Propose | Authoritative | Authoritative | Forward Only |
| `offer` | Reject | Authoritative | Reject | Propose | Forward Only |
| `accept` | Reject | **Authoritative (Human only)** | Reject | Reject | Forward Only |
| `confirm` | **Authoritative** | Reject | Reject | Authorized | Forward Only |
| `en_route` | Reject | Authoritative | Reject | Reject | Forward Only |
| `arrived` | Reject | Authoritative (Self) | Corroborate | Reject | Forward Only |
| `engaged` | Reject | Authoritative | Reject | Reject | Forward Only |
| `resolved` | Authoritative | Authoritative (if arrived) | Reject | Authorized | Forward Only |
| `declined` | Reject | Authoritative | Reject | Reject | Forward Only |
| `canceled` | **Authoritative (Pre-arrival)** | Reject | Reject | Authorized | Forward Only |
| `stand_down_ack` | Reject | **Authoritative (Human only)** | Reject | Reject | Forward Only |
| `handover` | Reject | Authoritative (Assigned) | Reject | Authorized | Forward Only |

---

## 8. State Transition Preconditions & Rejection Table

| Current State | Incoming Event | Condition | New State | Action on Violation / Rejection |
|---|---|---|---|---|
| `NONE` | `incident_report` | Valid schema, signed | `REPORTED` | Drop event, log schema error |
| `REPORTED` | `offer` | Signed by responder | `OFFERED` | Drop if sender pubkey invalid |
| `OFFERED` | `accept` | Signed by offering responder, human flag = true | `ACCEPTED` | Reject if human flag false or key mismatch |
| `ACCEPTED` | `confirm` | Signed by originator/coordinator | `CONFIRMED` | Reject if signer is neither originator nor coordinator |
| `CONFIRMED` | `en_route` | Signed by confirmed responder | `EN_ROUTE` | Reject if sender is not confirmed responder |
| `EN_ROUTE` | `arrived` | Signed by confirmed responder | `ARRIVED` | Reject if not assigned responder |
| `ARRIVED` | `engaged` | Signed by arrived responder | `ENGAGED` | Reject if responder has not arrived |
| `ENGAGED` | `resolved` | Signed by originator or arrived responder | `RESOLVED` | Reject if signer lacks incident authority |
| `EN_ROUTE` | `canceled` | Signed by originator | `CANCELED` | Accept cancellation; notify responder |
| `ARRIVED` | `canceled` | Signed by originator | **REJECTED / DISPUTED** | **Cannot cancel arrived responder directly! Emits `stand_down_req`** |
| `ARRIVED` | `stand_down_ack` | Signed by arrived responder | `CANCELED` | Stand-down acknowledged by responder |
| Any | `declined` | Signed by candidate responder | Previous State | Unlocks responder; leaves incident open |
| Any | `handover` | Signed by active responder referencing new responder's signed accept | `CONFIRMED` (New) | Reject if accept event reference missing or invalid |

---

## 9. Checkpoint A: Three Canonical Event Examples

### Example 1: `incident_report` (Originator Request)
```json
{
  "protocol_version": "0.1.0",
  "event_id": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
  "incident_id": "4a2c1f88-7f9e-4a6c-829d-bb5c64319801",
  "event_type": "incident_report",
  "sender_pubkey": "3d4f2bf07dc1be38b20cd6eab500a59ec6ae7a4515256542970737a008e63075",
  "session_id": "e8a93e32-2d93-4a16-9281-7917865c1921",
  "sequence_num": 1,
  "time_record": {
    "timestamp_type": "APPROX_WALL_CLOCK",
    "approx_epoch_ms": 1792998000000,
    "uncertainty_ms": 60000,
    "monotonic_ms": 12450,
    "session_id": "e8a93e32-2d93-4a16-9281-7917865c1921"
  },
  "causal_parents": [],
  "ttl_hops": 7,
  "disclosure_class": "COMMUNITY",
  "payload": {
    "raw_text": "Need insulin for dad, ground floor flooded, water rising.",
    "extracted_claims": [
      {
        "tag": "MEDICATION_INSULIN",
        "confidence": 0.95,
        "evidence_provenance": "RAW_TEXT_KEYWORD"
      },
      {
        "tag": "FLOOD_GROUND_FLOOR",
        "confidence": 0.90,
        "evidence_provenance": "RAW_TEXT_KEYWORD"
      }
    ],
    "urgency_claim": "HIGH",
    "location": {
      "latitude": 28.6139,
      "longitude": 77.2090,
      "uncertainty_radius_m": 25.0,
      "elevation_m": 215.0,
      "source": "GPS_RAW"
    },
    "reporter_role": "VICTIM_SELF"
  },
  "signature": "e4d2a1b9c8d7e6f5a4b3c2d1e0f9a8b7c6d5e4f3a2b1c0d9e8f7a6b5c4d3e2f1a0b9c8d7e6f5a4b3c2d1e0f9a8b7c6d5e4f3a2b1c0d9e8f7a6b5c4d3e2f1a0b9"
}
```

### Example 2: `accept` (Explicit Human Acceptance by Responder)
```json
{
  "protocol_version": "0.1.0",
  "event_id": "c1f72d4e-8a9b-4c5d-9e0f-1a2b3c4d5e6f",
  "incident_id": "4a2c1f88-7f9e-4a6c-829d-bb5c64319801",
  "event_type": "accept",
  "sender_pubkey": "7f8b9c0d1e2f3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b3c4d5e6f7a8b",
  "session_id": "3f4e5d6c-7b8a-9c0d-1e2f-3a4b5c6d7e8f",
  "sequence_num": 4,
  "time_record": {
    "timestamp_type": "APPROX_WALL_CLOCK",
    "approx_epoch_ms": 1792998120000,
    "uncertainty_ms": 45000,
    "monotonic_ms": 48200,
    "session_id": "3f4e5d6c-7b8a-9c0d-1e2f-3a4b5c6d7e8f"
  },
  "causal_parents": [
    "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d"
  ],
  "ttl_hops": 6,
  "disclosure_class": "COMMUNITY",
  "payload": {
    "offer_event_id": "8a7b6c5d-4e3f-2a1b-0c9d-8e7f6a5b4c3d",
    "human_confirmation_flag": true,
    "acknowledged_risks": [
      "DEEP_WATER_HAZARD",
      "OFF_GRID_COMMUNICATION"
    ],
    "estimated_departure_monotonic_ms": 50000
  },
  "signature": "1a2b3c4d5e6f7a8b9c0d1e2f3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b3c4d5e6f7a8b9c0d1e2f3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b3c4d"
}
```

### Example 3: `arrived` (Protected Arrival Assertion)
```json
{
  "protocol_version": "0.1.0",
  "event_id": "e5d4c3b2-a109-8765-4321-fedcba987654",
  "incident_id": "4a2c1f88-7f9e-4a6c-829d-bb5c64319801",
  "event_type": "arrived",
  "sender_pubkey": "7f8b9c0d1e2f3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b3c4d5e6f7a8b",
  "session_id": "3f4e5d6c-7b8a-9c0d-1e2f-3a4b5c6d7e8f",
  "sequence_num": 7,
  "time_record": {
    "timestamp_type": "APPROX_WALL_CLOCK",
    "approx_epoch_ms": 1792998900000,
    "uncertainty_ms": 30000,
    "monotonic_ms": 828000,
    "session_id": "3f4e5d6c-7b8a-9c0d-1e2f-3a4b5c6d7e8f"
  },
  "causal_parents": [
    "c1f72d4e-8a9b-4c5d-9e0f-1a2b3c4d5e6f"
  ],
  "ttl_hops": 5,
  "disclosure_class": "COMMUNITY",
  "payload": {
    "verification_level": "SELF_REPORTED",
    "witness_pubkeys": [],
    "notes": "On scene at ground floor. Floodwater 0.5m. Contact established with family."
  },
  "signature": "9f8e7d6c5b4a3928170e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3d4e"
}
```
