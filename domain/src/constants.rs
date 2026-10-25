//! Protocol bounds, resource limits, and version constants.

pub const PROTOCOL_VERSION: &str = "0.1.0";

/// Maximum uncompressed bytes for an event envelope in review serialization.
pub const MAX_ENVELOPE_BYTES: usize = 1024;

/// Maximum uncompressed bytes for an event payload.
pub const MAX_PAYLOAD_BYTES: usize = 512;

/// Maximum unicode characters for raw emergency text description.
pub const MAX_RAW_TEXT_CHARS: usize = 256;

/// Maximum immediate causal parents in the event DAG.
pub const MAX_CAUSAL_PARENTS: usize = 8;

/// Maximum forwarding hops allowed for mesh propagation.
pub const MAX_HOPS_TTL: u8 = 7;

/// Maximum active events maintained in local node fast memory.
pub const MAX_ACTIVE_EVENTS_NODE: usize = 500;

/// Length of hex-encoded 32-byte Ed25519 public key.
pub const PUBKEY_HEX_LEN: usize = 64;

/// Length of hex-encoded 64-byte Ed25519 signature.
pub const SIGNATURE_HEX_LEN: usize = 128;
