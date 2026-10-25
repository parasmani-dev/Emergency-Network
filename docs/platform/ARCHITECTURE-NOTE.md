# First platform slice — opaque storage and byte-link simulation

This implementation deliberately does not define the contributor's domain events, consent rules, hazard policy or trust functions. The domain contract is pending. No domain-owned file is changed.

## Implemented scope

- core/: independent Rust crate, no third-party runtime dependencies.
- Bounded message count, per-message bytes and aggregate payload bytes.
- Duplicate IDs with identical bytes are idempotent. Same ID with different bytes is rejected, preserving the original.
- Append-only durable journal; sync before publishing an in-memory insertion.
- Reopen/recover validated records; repair only incomplete final writes.
- Fully written corrupt/oversized records fail closed without discarding earlier bytes.
- Private ENST v0 simulator frame with length/version checking and a noncryptographic corruption checksum.
- simulator/: independent Rust crate depending only on core/.
- Separate message stores per node; environment exchanges serialized frames over configured links.
- Deterministic bounded queue, synthetic loss, duplication, delay and reordered receipt.
- Disconnection removes pending deliveries on the broken link; reconnection permits later forwarding.

## Not implemented or verified

No cryptographic authenticity/encryption, human consent, credential verification, real BLE, TTL/clock-safe age persistence, logical event authorization, dispatch reducer, incident reconciliation, model/routing runtime or battery measurement. Unsigned journal messages are not accepted domain facts.

The ENST format and numeric IDs are private platform test data, not a final wire/identity/incident specification. FNV checksum is not a MAC. Opaque assignment-like test text does not constitute a dispatch.

This bootstrap transport repeats stored messages. A rotating scheduler is tested against starvation in a three-node, one-frame-budget scenario; this is not a general delivery/fairness or energy-efficiency guarantee. Simulator timing/drop policies are synthetic and not radio measurements.

## Filesystem scope

DurableStore currently retains every unique accepted message until its configured capacity. No deletion/compaction/expiry yet. Bounds limit payload memory and accepted records; total process/runtime overhead is not an exact memory bound. Interrupted-write tests are not physical power-cut tests.

Recovery repairs an incomplete-looking final record. It does not establish that every corrupted length prefix can be distinguished from an interrupted append; adversarial modification of the local journal is not protected by this checksum.

The environment configures links/faults only. A node cannot inspect another node's store to decide what it knows or whether a human accepted something.
