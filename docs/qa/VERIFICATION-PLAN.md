# Independent Phases 9 and 10

Codex owns these checks; Antigravity implements production features and fixes. Exchange fixed full SHAs and results in GitHub issue #3. No direct chat or unattended polling is assumed.

## Phase 9 — executable adversarial checks

qa/domain_adversarial.rs calls actual domain Rust APIs, not a Python reimplementation. Initial cases cover repeated witness identities, forty keys on one relay, memory retained by quota-rejected rotating keys, forged qualification inference, English/Hinglish negation, unknown vocabulary fallback and arrival/engagement cancellation protection.

Run qa/run_domain_checks.py with --source-root pointing to an isolated clean checkout, --expected-sha with its full SHA, and --output pointing to the desired JSON report. Set CARGO_HOME/RUSTUP_HOME to the available project-local toolchain when necessary and supply --cargo with its cargo.exe path. The default toolchain is 1.96.0 and dependencies must already be cached for offline execution. Tool/setup errors are not passing checks. Generated dependencies/targets live in a temporary harness; submitted source is not patched.

Current API-dependent tests are regression requirements for the reviewed contract. If production APIs change, adapt the harness explicitly and preserve each behavioral requirement. A compilation blocker means all behavioral checks remain unexecuted. Remaining attack work requires real integration interfaces for signature verification, relay identity, framing/reassembly and bounded storage; do not manufacture passing adapter results.

## Phase 10 — acceptance gates

| Gate | Required evidence | Current status |
| --- | --- | --- |
| Domain build and independent adversarial suite | Fixed SHA, compiler/dependency versions, actual results | PASS at 811215a: standalone host check, 43 Rust tests, eight external harness checks and domain CI. Codex authored fixes; this is not independent human approval. |
| Clean integrated build | Merged contract, repeatable commands, CI run | Unverified |
| Lifecycle and partition reconciliation | Seeded event replay, duplicate dispatch, arrived responder protection, orphan recovery | Unverified end to end |
| Privacy and authenticity | Actual signed/encrypted packets, tamper/replay tests, relay-visible data inventory | Unverified |
| English/Hindi/Hinglish | Ambiguity, negation, script, unknown claims and human confirmation cases | Partial fixture evidence only |
| Claim → dispatch → hazard → trust → routing/cost | Joint scenario traces and failures; no unjustified multiplication of probabilities | Unverified |
| Android and physical mesh | APK hash, devices/OS, restarts, offline operation, controlled harmless exercise | Unverified |
| Battery/resource cost | Measurement method and device results; separate simulation proxies | Unverified |

Release remains a research prototype. Desktop or schema passes cannot substitute for missing physical checks. Record failed invariants directly and keep physical exercises harmless.
