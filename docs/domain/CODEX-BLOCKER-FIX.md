# Codex blocker fix handoff

The user authorized this production fix despite the normal independent-QA ownership split. Reconciled bases: Codex 28561f7aa1935024d31f561e079a1a4401c37aef and Antigravity e66410d966e01acc48dbe2ae00ab0e384d25d5c8. Work is isolated on fix/domain-build; Antigravity's working folder is untouched. This is implementation plus regression testing by Codex, not a separate independent approval of Codex's own fixes.

## Changes

- Preserve Antigravity's explicit std runtime for desktop/Android, serde/serde_json defaults and thiserror 1 with its lockfile. Both standalone cargo check and cargo test now succeed; no no_std claim is retained. Preserve the 2048-byte ceiling, numeric/version restrictions and bilateral handover accept reference from e66410d.
- Clone the shared sender String in the pre-existing burst test instead of moving it on each iteration.
- Reject exhausted unknown-SOS quota before sender allocation. Retain at most 256 sender buckets with keys at most 64 bytes, expiring buckets idle for 60 seconds. Full-table admission returns RateLimitExceeded. Existing buckets can still operate at capacity. Clock rollback cannot reset refill timestamps backwards.
- Deduplicate witness keys before applying the two-per-relay correlation cap. First observation determines a key's cluster. Relay identity still requires trustworthy local provenance; these heuristics do not prove human independence or credentials.
- Recognize flooded, handle separated English negation, preserve original UTF-8 byte offsets for repeated tokens, and normalize reported urgency labels in explanations.
- Add twelve regression checks and a locked Rust CI workflow. The eight previously independent QA checks are included unchanged as regressions.

## Executed locally

Rust 1.96.0, Windows GNU host:

`cargo +1.96.0 test --locked --offline --manifest-path domain/Cargo.toml --no-fail-fast`: **43 Rust tests passed** (Antigravity's 31 plus 12 regressions).

The five Python fixture runners: **60 checks passed**. These remain parallel Python/schema checks, not shared Rust fixture parity.

`cargo +1.96.0 check --locked --offline --manifest-path domain/Cargo.toml --lib`: **PASS**. No code warnings were emitted. The earlier no_std f64.round failure is superseded by the explicit std runtime contract. Android target compilation and device behavior remain unverified.

## Remaining limitations / next Antigravity work

The parser is still a finite English/Romanized-Hindi heuristic; Devanagari and novel-vocabulary handling are not complete. Bounds do not replace link/global work budgets: an attacker can occupy the sender table and deny admission until expiry; legitimate SOS degradation must be evaluated. Unknown-SOS active-count release remains a lifecycle integration responsibility. Witness evaluation still takes caller-provided observations and has quadratic deduplication work; bound those inputs upstream. No general Sybil resistance or verified offline credential implementation is claimed.

Wire serialization/signing, handover semantics, schema/Rust byte and field parity, privacy, Android, physical mesh and battery results remain outside this fix. Refer to the ca17759 and 9072882 review reports and CURRENT-OWNERSHIP.md on main. Do not label all review findings resolved.
