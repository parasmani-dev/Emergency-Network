//! Protocol bounds, resource limits, and version constants.

pub const PROTOCOL_VERSION: &str = "0.1.0";

/// Maximum uncompressed bytes for an event envelope in review serialization.
/// Set to 2048 bytes to accommodate JSON schema review overhead, multi-field payloads,
/// and hex identity representations. Over-the-air binary framing in Phase 4 is bounded separately.
pub const MAX_ENVELOPE_BYTES: usize = 2048;

/// Maximum uncompressed bytes for an event payload.
pub const MAX_PAYLOAD_BYTES: usize = 1024;

/// Maximum unicode characters for raw emergency text description.
pub const MAX_RAW_TEXT_CHARS: usize = 256;

/// Maximum immediate causal parents in the event DAG.
pub const MAX_CAUSAL_PARENTS: usize = 8;

/// Maximum forwarding hops allowed for mesh propagation.
pub const MAX_HOPS_TTL: u8 = 7;

/// Maximum sequence number supported (2^63 - 1).
pub const MAX_SEQUENCE_NUM: u64 = 9_223_372_036_854_775_807;

/// Maximum active events maintained in local node fast memory.
pub const MAX_ACTIVE_EVENTS_NODE: usize = 500;

/// Length of hex-encoded 32-byte Ed25519 public key.
pub const PUBKEY_HEX_LEN: usize = 64;

/// Length of hex-encoded 64-byte Ed25519 signature.
pub const SIGNATURE_HEX_LEN: usize = 128;
