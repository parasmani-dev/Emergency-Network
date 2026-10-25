# Triage and review JSON contract fixes

User-authorized Codex production work based on merged domain 9dea846. Antigravity's Android checkout is untouched.

## Matching behavior

The matcher now derives scarcity from distinct AVAILABLE responders with fresh local observations. Stale observations do not count as alternate medics. Replayed snapshots are grouped by responder identity, the newest local observation wins, and conflicting equally recent snapshots produce one UNKNOWN exclusion. Selection is deterministic across input order. Observation times must already be translated into the receiver's local monotonic clock by ingestion; remote clocks are not comparable evidence of freshness. Future local observation timestamps are excluded.

Each identity contributes once per capability. Repeated capability entries are collapsed before evidence scoring, retaining the weaker evidence level when duplicates disagree. Repetition cannot increase a score or turn one medic into multiple providers. These rules do not detect an attacker using multiple identities; identity authentication and correlation remain integration responsibilities.

## Review JSON decisions

- Unknown fields are rejected in event envelopes, typed payloads and nested event types for protocol 0.1.0, matching additionalProperties=false. New fields require an explicit contract update.
- UUID and key/signature hex use lowercase, consistent with the schema. Do not silently normalize signed input.
- Optional approximate epoch and uncertainty may be absent or explicitly null to represent unknown. Serialization still omits None. Null does not establish a trustworthy clock estimate. This is a schema correction consistent with the Rust Option API, not a new confidence signal.
- JSON Schema integers include mathematically integral decimal/exponent notation. Sequence decoding accepts these with exact decimal arithmetic and rejects fractional/overflow values. serde_json arbitrary_precision preserves source number precision; do not route through f64. The existing maximum 2^63-1 is still enforced by shape validation. This decision concerns sequence decoding; it does not claim complete numeric parity for every field.

## Checks

The production suite now executes all 16 valid and 12 invalid event fixtures through Rust, and includes the seven published triage cases, deterministic conflicting/newer snapshot tests, nested unknown-field tests and exact sequence-decimal boundaries. Standalone host cargo check and the 55-test Rust suite pass with Rust 1.96.0 GNU Windows. All five Python runners still pass 60 checks. External fixed-SHA schema/Rust and triage reports are published separately after running.

These are fixes with regression evidence, not independent approval of Codex's own implementation. Input/work budgets, credential verification, full schema coverage, clinical correctness, lifecycle reconciliation, Android linkage, BLE, privacy and physical dispatch remain outside this patch. Do not label all project errors fixed.
