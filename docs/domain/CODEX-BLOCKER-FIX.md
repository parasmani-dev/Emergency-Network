# Codex blocker fix handoff

The user authorized this production fix despite the normal independent-QA ownership split. Base: 90728824caa6965bf3862e6409e84f716d096e09. Work is isolated on fix/domain-build; Antigravity's working folder is untouched. This is implementation plus regression testing by Codex, not a separate independent approval of Codex's own fixes.

## Changes

- Use thiserror 2 with default features disabled; it supports the existing no_std contract. Commit the resolved domain lockfile. Rust 1.96.0 host compilation now succeeds.
- Clone the shared sender String in the pre-existing burst test instead of moving it on each iteration.
- Reject exhausted unknown-SOS quota before sender allocation. Retain at most 256 sender buckets with keys at most 64 bytes, expiring buckets idle for 60 seconds. Full-table admission returns RateLimitExceeded. Existing buckets can still operate at capacity. Clock rollback cannot reset refill timestamps backwards.
- Deduplicate witness keys before applying the two-per-relay correlation cap. First observation determines a key's cluster. Relay identity still requires trustworthy local provenance; these heuristics do not prove human independence or credentials.
- Recognize flooded, handle separated English negation, preserve original UTF-8 byte offsets for repeated tokens, and normalize reported urgency labels in explanations.
- Add twelve regression checks and a locked Rust CI workflow. The eight previously independent QA checks are included unchanged as regressions.

## Executed locally

Rust 1.96.0, Windows GNU host:

`cargo +1.96.0 test --locked --offline --manifest-path domain/Cargo.toml --no-fail-fast`: **37 Rust tests passed** (original 25 plus 12 regressions).

The five Python fixture runners: **51 checks passed**. These remain parallel Python/schema checks, not shared Rust fixture parity.

Warnings remain for an existing unused matching import and ambiguous evaluator glob reexports. The no_std source compiles on the host; bare-metal and Android targets are not established by this result.

## Remaining limitations / next Antigravity work

The parser is still a finite English/Romanized-Hindi heuristic; Devanagari and novel-vocabulary handling are not complete. Bounds do not replace link/global work budgets: an attacker can occupy the sender table and deny admission until expiry; legitimate SOS degradation must be evaluated. Unknown-SOS active-count release remains a lifecycle integration responsibility. Witness evaluation still takes caller-provided observations and has quadratic deduplication work; bound those inputs upstream. No general Sybil resistance or verified offline credential implementation is claimed.

Wire serialization/signing, handover semantics, schema/Rust byte and field parity, privacy, Android, physical mesh and battery results remain outside this fix. Refer to the ca17759 and 9072882 review reports and CURRENT-OWNERSHIP.md on main. Do not label all review findings resolved.
