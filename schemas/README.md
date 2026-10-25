# Emergency Network Schemas

This directory contains canonical machine-readable JSON schemas for the Emergency Network protocol.

## Version: `0.1.0`

### Purpose and Scope
- `events.schema.json`: Formal JSON Schema (Draft-07) defining the bounded `EventEnvelope` and all 16 concrete event payload schemas.
- **Development & Review Format**: JSON is used as an explicit, human-readable, cross-platform review and test-fixture interchange format. It does not commit the system to final radio over-the-air wire encoding (which may use CBOR, Postcard, or Protobuf in Phase 4).

### Key Enforced Properties
1. **Strict Bounds**:
   - `protocol_version`: max 8 characters.
   - `raw_text`: 1 to 256 unicode characters.
   - `causal_parents`: 0 to 8 UUIDs.
   - `ttl_hops`: 0 to 7 hops.
   - Text fields bounded at 64, 128, or 256 characters.
2. **Explicit Verification & Provenance**:
   - `human_confirmation_flag`: Must be `true` for `accept` events.
   - `arrived`: Requires explicit `verification_level` enum (`SELF_REPORTED`, `WITNESS_CORROBORATED`, `DIRECT_BEACON_ENCOUNTER`).
3. **Hex Identity & Signature Constraints**:
   - `sender_pubkey`: Exactly 64 lowercase hexadecimal characters (32-byte Ed25519).
   - `signature`: Exactly 128 lowercase hexadecimal characters (64-byte Ed25519).
4. **No Unexpected Properties**:
   - `additionalProperties: false` is enforced at root, envelope, and payload levels to prevent schema pollution or buffer attacks.

### Running Validation
Use the automated test-vectors runner:
```powershell
python test-vectors/runner.py
```
