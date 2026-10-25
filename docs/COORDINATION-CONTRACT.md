# Coordination contract v0 — agreement for parallel work

Status: provisional boundary, not a final wire protocol.

## Fixed assumptions for Phase 0 and Phase 1

1. Android first; Rust core and Kotlin shell are provisional pending reproducible builds.
2. BLE first; no operational server, account or internet requirement.
3. Every peer stores its own local facts. Simulator environment is not a shared application database.
4. Signatures prove key control, not person uniqueness, credentials or truth.
5. Delivery ACK, human acceptance, assignment confirmation and physical arrival are separate facts.
6. Partitions can create concurrent assignments. Rejoin must preserve evidence and require explicit stand-down/handover.
7. Raw source claims and uncertainty survive parsing. Unknown is a valid state.
8. No real medical/victim data in initial examples.

## Interface boundary

Phase 1 proposes platform-neutral **logical events**. Phase 0 investigates the transport/crypto/build constraints. Neither assumes those events fit into a single radio packet.

The proposal should distinguish:
- incident identifier vs event identifier;
- actor key identifier vs a human identity or role;
- sequence/session/replay information;
- causal references;
- event type, bounded body, version and age/expiry semantics;
- public/coarse discovery fields vs end-to-end sensitive fields;
- self-reported evidence vs witnessed evidence vs unverified claims.

JSON Schema and JSON examples are for review/test vectors. They are not a commitment to transmit JSON over BLE. Final binary encoding, cryptographic suites, fragmentation limits, exact numeric budgets and model/runtime choices require joint review.

## Handshake points

A. Contributor sends the draft actor/transition table and event list early.
B. Senior reports actual upstream envelope/key/size/clock constraints.
C. Together resolve representation and capability mismatches before schema freeze.
D. Phase 2 implements only the reviewed contract.

Phase 1 places unresolved questions in docs/phase-1/OPEN-QUESTIONS.md. Do not invent medical thresholds or assume that witness keys are independent humans. If a field or guarantee depends on missing evidence, mark it PROPOSED or UNVERIFIED.
