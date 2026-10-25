# Experimental bounded framing v1

Implemented in the standalone transport/ Rust crate. This fills the bounded fragmentation/reassembly primitive; it does not implement BLE, encryption, signing or lifecycle consent. It is an experimental transport profile, not a finalized protocol/wire standard or evidence of Android compatibility.

## Bytes

All integers are big endian. Each frame contains:

| Offset | Bytes | Meaning |
| --- | --- | --- |
| 0 | 2 | Magic ASCII EN |
| 2 | 1 | Framing version 1 |
| 3 | 1 | Reserved flags, must be zero |
| 4 | 16 | Caller-supplied transfer ID |
| 20 | 4 | Total message bytes, 1–2048 |
| 24 | 2 | Zero-based fragment index |
| 26 | 1–224 | Fragment payload |

Maximum frame length is 250 bytes; total fragment count is ceil(total/224), at most ten. Every non-final fragment must have exactly 224 payload bytes; the final fragment must have exactly the remaining bytes. Index, size, header and framing version are checked before any transfer allocation. Empty messages are rejected. This format is unrelated to the core crate's older private ENST persistence/test framing.

The adapter must establish a usable radio application payload of at least 250 bytes for this profile. BLE's minimum/default ATT payload does not satisfy that requirement. Do not treat 250 bytes as universal BLE support: negotiate a suitable link or add a separately versioned smaller-frame profile before using this transport on that link. No physical MTU was measured here.

## Receiver policy

Default incomplete-transfer limits: 16 transfers total, two per local peer label, 16,384 reserved payload bytes and 30-second deadlines. Configured limits are validated, with absolute ceilings of 64 transfers and 131,072 payload bytes. Payload buffers reserve the full declared message size before admitting a transfer; map/allocator overhead is additional but bounded by the transfer limit. Returned completed buffers belong to the caller and are outside the incomplete-buffer counter; consumers must bound their completed queues too.

Transfer keys combine a receiver-owned peer label with the transfer ID. Do not trust packet-claimed identities for that label. Changing peer labels cannot bypass the global byte/transfer limits. Transfer IDs must be unique per source/session; this module does not generate IDs or prove identity. Fragments from separate peer labels are isolated rather than merged across relay paths.

Identical duplicate fragments return Duplicate and do not extend deadlines. Conflicting contents or conflicting declared lengths discard the incomplete transfer and release its reservation. Complete is emitted only when all expected fragments are present, then releases receiver state. Neither Complete nor Duplicate is human acceptance, credential proof, route safety or even authenticated delivery.

Call expire() on a receiver-local monotonic timer even when no packets arrive. ingest() also expires old state. Clock rollback is clamped within the process; construct a new receiver after process restart. Deadlines anchor at first admission and cannot be kept alive by duplicate traffic.

## Integration boundaries

Antigravity's adapter should use fragment(message, unique_id), transmit frames only after a compatible link profile is negotiated, pass local peer labels and local monotonic time to ingest(), and feed completed bytes into bounded event parsing plus actual authentication/decryption/replay checks. The exact sign/encrypt/fragment ordering needs the final crypto framing design; these unauthenticated headers cannot establish trusted signed metadata.

Completed-transfer replay suppression, retransmission/ACK policy, per-link/global CPU or radio budgets, fairness, sensitive-data retention/zeroization, source authentication, encryption and cross-relay forwarding are not implemented. An attacker can occupy a bounded receiver and cause legitimate admission to fail; memory bounds alone are not a delivery guarantee. Replaying an already completed transfer can produce Complete again: suppress it at the authenticated event/replay layer. No core/domain/Android integration was modified.

## Verification

Rust 1.96.0 GNU Windows:

```text
cargo test --locked --offline --manifest-path transport/Cargo.toml
cargo fmt --manifest-path transport/Cargo.toml --check
cargo clippy --locked --offline --manifest-path transport/Cargo.toml --all-targets -- -D warnings
cargo run --locked --offline --manifest-path transport/Cargo.toml
```

Fourteen tests pass: boundary-size/out-of-order round trips, duplicate/conflict handling, per-peer/global/byte limits, expiry/rollback/recovery, peer isolation, missing chunks and malformed input without state allocation. Lint passes. The runnable demo reassembles 1,600 bytes from eight reversed frames and retains zero incomplete bytes afterward. These are synthetic host results; no BLE delivery, Android linking, physical safety or battery measurements are established.
