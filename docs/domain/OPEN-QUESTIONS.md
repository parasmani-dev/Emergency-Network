# Open Questions & Design Decisions (Domain Workstream)

Status: ACTIVE  
Workstream: Domain (`team/domain`)  
Owner: Contributor  
For Review By: Codex (`team/platform`)

---

## 1. Wire Serialization & MTU Alignment

- **Current State (v0.1.0)**: Using JSON Schema (`schemas/events.schema.json`) as a development and review interchange format.
- **Open Question**: Bluetooth Low Energy (BLE) standard MTU is 23 bytes (effective payload ~20 bytes), with BLE 4.2+ data length extensions supporting up to 251 bytes, and higher application-level fragmentation. Should we adopt CBOR or Protobuf for over-the-air wire serialization to keep envelopes under 250 bytes?
- **Domain Recommendation**: Keep JSON for development fixtures, testing, and simulator; introduce a zero-copy binary serialization (such as `postcard` or `minicbor`) in the domain crate once Codex defines the platform BLE fragmentation adapter in Phase 4.

---

## 2. Cryptographic Signature Suite & Envelope Canonicalization

- **Current State**: Specification specifies Ed25519 public keys (32 bytes) and signatures (64 bytes).
- **Open Question**: What is the canonical byte representation over which the Ed25519 signature is calculated?
- **Domain Recommendation**: Define a canonical serialization (e.g., sorting JSON keys without whitespace, or serializing a dedicated `SignableEnvelope` struct omitting the `signature` field) so that signature verification is completely deterministic across Rust, Kotlin, and test harnesses.

---

## 3. Clock Uncertainty Representation Across Platforms

- **Current State**: `TimeRecord` includes `timestamp_type`, `approx_epoch_ms`, `uncertainty_ms`, `monotonic_ms`, and `session_id`.
- **Open Question**: On Android devices without cell network or GPS lock, what is the platform's mechanism to estimate `uncertainty_ms`?
- **Domain Recommendation**: Platform adapter should query `SystemClock.elapsedRealtime()` for monotonic time, and calculate `uncertainty_ms` based on time elapsed since last known reliable GPS/NTP fix. Domain crate will treat `uncertainty_ms` purely as an input.

---

## 4. DisasterMesh Reuse vs Dedicated Clean Boundary

- **Current State**: Phase 0 is inspecting DisasterMesh candidate pin.
- **Open Question**: Does DisasterMesh provide a clean C/FFI or JNI binding that domain types can plug into, or is it cleaner to have Codex implement a lightweight BLE packet transport adapter around the domain crate?
- **Domain Recommendation**: The domain crate is implemented as a pure, zero-dependency (no network, no OS, no filesystem) Rust library. This guarantees it can compile to any Android target (`aarch64-linux-android`, `x86_64-linux-android`) or be wrapped via UniFFI.
