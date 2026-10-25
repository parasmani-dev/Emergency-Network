# Contract Alignment & Platform Integration Decisions (Domain Workstream)

Status: ALIGNED / PROPOSED SPECIFICATION  
Workstream: Domain (`team/domain`)  
Owner: Contributor  
Reviewed with: Codex (`team/platform`) Checkpoint Review (`ca17759`)

---

## 1. Wire Serialization & Envelope Byte Ceiling

- **Review Interchange (Phase 1/5)**: JSON serialization with `MAX_ENVELOPE_BYTES = 2048` and `MAX_PAYLOAD_BYTES = 1024` is used for review, fixtures, and schema contracts. This accommodates JSON schema syntax, multi-field payloads, and 64-character hex keys/signatures without truncation.
- **Wire Codec & Fragmentation (Phase 4 Platform Gate)**: Logical events are not forced to compress below 250 bytes just to fit unfragmented BLE frames. The platform transport layer in Phase 4 will implement bounded transport packet fragmentation.

---

## 2. Cryptographic Signing Coverage & Hop Budget Separation

- **Canonical Signing**: Rather than ad-hoc JSON key sorting, a versioned `SignableEvent` canonical binary representation will cover strictly the originator's immutable source data: `protocol_version`, `event_id`, `incident_id`, `event_type`, `sender_pubkey`, `session_id`, `sequence_num`, `time_record`, `causal_parents`, `disclosure_class`, and `payload`.
- **Mutable Hop Count (`ttl_hops`)**: The forwarding hop budget is mutable transport framing decremented by mesh relays across hops. Decrementing `ttl_hops` does NOT alter or invalidate the originator's Ed25519 signature.

---

## 3. Handover Provenance & Bilateral Consent (INV-13)

- **Consensus**: A responder cannot unilaterally assign an emergency responsibility to another peer without evidence of consent.
- **Implementation**: `HandoverPayload` includes `new_responder_accept_event_id` referencing the new responder's independently signed `accept` event. The platform reducer will verify that the referenced event is a valid human-confirmed acceptance before transitioning the active responder.

---

## 4. Clock Uncertainty & Reboot Handling

- **Clock Bounds**: `TimeRecord.uncertainty_ms` is an explicit input estimate or marked `UNKNOWN`. Elapsed monotonic time alone does not establish absolute wall-clock certainty.
- **Session Reset**: A fresh `session_id` generated on reboot allows sequence numbers to reset without being rejected by replay filters, while monotonic ordering is strictly enforced within each session.

---

## 5. Domain Crate Runtime Contract

- **Target Runtime**: `domain/Cargo.toml` targets standard library (`std`) support for desktop, Android JNI, and UniFFI integration, resolving `thiserror` compilation blockers while maintaining zero operating-system, network, or filesystem dependencies. All 31 library and integration tests pass cleanly offline.
