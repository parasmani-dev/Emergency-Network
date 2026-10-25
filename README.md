# Emergency Network

### Help nearby people when the internet is unavailable.

An Android-first research project for coordinating victims and volunteer responders over peer-to-peer radio links during disasters. The goal is **human-confirmed assistance** despite uncertain information, hazards, limited batteries and malicious participants.

**Current stage: tested Rust components; Android development and end-to-end integration are still in progress.** This is not yet a verified emergency-response application.

[Status](#what-works-today) · [Request flow](#how-it-should-work) · [Run locally](#run-the-code) · [Roadmap](#what-we-build-next) · [Team progress](https://github.com/parasmani-dev/Emergency-Network/issues/3)

---

## The problem

When flooding disables cell towers, someone needing help may be close to a capable volunteer—but neither knows the other exists. Working internet, central dispatch, reliable GPS and verified identities may all be unavailable.

> “Need insulin for dad, ground floor flooded.”

The system should preserve the request, expose uncertainty, find potentially suitable help and obtain explicit human acceptance. A claimed skill must not become a verified medical qualification. A radio acknowledgement must not become a rescue commitment.

The intended application requires no operational central server, account service or internet connection. Initial development-tool and dependency installation may still require internet access.

## What works today

**A component on a branch is not automatically present on main.** This table records the verified checkpoint used for this README; check newer commits and CI for subsequent progress.

| Component | Implemented behavior | Evidence | Location |
| --- | --- | --- | --- |
| Packet framing | Bounded fragmentation/reassembly, reordered chunks, duplicates, conflicts and expiry | 14 Rust tests, demo and CI pass | main: [transport/](transport/) |
| Domain policies | Event validation, matching, hazards, claim/explanation baselines, trust and ingress policies | Latest fix: 55 Rust tests and 60 Python checks pass | [team/domain](https://github.com/parasmani-dev/Emergency-Network/tree/team/domain), including merged [PR #6](https://github.com/parasmani-dev/Emergency-Network/pull/6) |
| Storage and simulator | Bounded opaque-message storage, restart journal and deterministic message-link simulation | 10 core + 9 simulator tests; CI passes | [team/platform](https://github.com/parasmani-dev/Emergency-Network/tree/team/platform), [PR #2](https://github.com/parasmani-dev/Emergency-Network/pull/2) |
| Adversarial QA | Executed Rust regressions and schema-versus-Rust differential checks | Fixed corpus: 55/55 validation agreements; seven triage cases pass | [QA evidence](https://github.com/parasmani-dev/Emergency-Network/tree/team/platform/docs/qa) |
| Android app | Separate implementation workstream | No independently verified APK/launch result recorded here | [Progress thread](https://github.com/parasmani-dev/Emergency-Network/issues/3) |
| Complete workflow | Protocol specification and acceptance criteria | Full lifecycle reconciliation and physical dispatch remain unverified | [Implementation plan](docs/IMPLEMENTATION-PLAN.md) |

Test counts overlap: external checks may also run inside the production suite. Do not add them as unique coverage. Historical reports describe their named commits, including bugs later fixed; consult the latest applicable fix evidence.

## How it should work

**This is the intended integrated workflow. Some stages currently exist only as standalone components or specifications.**

```mermaid
flowchart TD
    A[Person reports a need] --> B[Preserve original text and uncertainty]
    B --> C[Apply size and resource limits]
    C --> D[Validate event and available evidence]
    D --> E[Interpret needs and possible capabilities]
    E --> F{Enough information?}
    F -->|No| G[Ask for human clarification]
    G --> E
    F -->|Yes| H[Evaluate availability, urgency and hazards]
    H --> I[Propose a responder and explain limitations]
    I --> J{Responder explicitly accepts?}
    J -->|Declines or no answer| K[Keep request unresolved; consider alternatives]
    K --> H
    J -->|Accepts| L[Record acceptance and confirm assignment]
    L --> M[Track movement and changing hazards]
    M --> N[Record arrival, engagement and outcome evidence]
```

The app should support **English, Hindi and Hinglish**. Current parsing is a finite English/Romanized-Hindi keyword baseline; broad Hindi-script and novel open-vocabulary understanding are not complete.

## Intended architecture

Each phone should keep local state and exchange constrained messages with nearby peers. No device is a permanent central authority.

```mermaid
flowchart LR
    subgraph P1[Phone A]
        A1[Android interface] --> A2[Local event and policy engine]
        A2 --> A3[Storage and transport adapter]
    end
    subgraph P2[Phone B]
        B1[Android interface] --> B2[Local event and policy engine]
        B2 --> B3[Storage and transport adapter]
    end
    subgraph P3[Phone C]
        C1[Android interface] --> C2[Local event and policy engine]
        C2 --> C3[Storage and transport adapter]
    end
    A3 <-->|Peer radio| B3
    B3 <-->|Peer radio| C3
```

| Layer | Responsibility | Implementation direction |
| --- | --- | --- |
| Android interface | Requests, local status, explicit accept/decline actions and uncertainty | Kotlin/Android; integration underway |
| Domain policy | Validation, local triage, claims, hazards and explanations | Rust with std for desktop/Android |
| Lifecycle engine | Acceptance references, assignments, replays and partition reconciliation | Required; complete reducer not implemented |
| Persistence/simulation | Local storage, restart recovery and controlled experiments | Standalone Rust core and simulator |
| Framing | Split and reassemble bounded messages | Standalone Rust transport crate |
| Radio/security adapter | BLE, authentication, encryption, retransmission and replay controls | Required integration work |

The upstream candidate is pinned in [upstream-manifest.json](upstream-manifest.json). It remains a candidate until its build and device gates pass; it is not an integrated dependency or completed product.

## What the transport component does

```mermaid
flowchart LR
    A[Message: up to 2048 bytes] --> B[Split into bounded frames]
    B --> C[Radio adapter: integration pending]
    C --> D[Receive chunks in any order]
    D --> E[Check structure and budgets]
    E --> F{All chunks present?}
    F -->|No| G[Retain within limits; expire on deadline]
    G --> D
    F -->|Yes| H[Return bytes; release transfer state]
    H --> I[Event validation and security checks]
```

- Maximum frame: **250 bytes**. Maximum message: **2,048 bytes**.
- Default limits: **16 incomplete transfers**, **two per peer**, **16 KiB reserved payload buffers**, **30-second expiry**.
- Identical duplicates cannot extend deadlines. Conflicting fragments discard the incomplete transfer.
- Demo: **1,600 bytes reconstructed from eight reversed frames**, with zero incomplete bytes retained afterward.

This experimental profile needs a negotiated application payload of at least 250 bytes. The minimum/default BLE ATT payload is too small. Encryption, authentication, completed-event replay suppression and fairness are separate responsibilities. Assembly does not prove trustworthy content or human consent.

See [the framing contract and integration notes](docs/TRANSPORT-FRAMING.md).

## Run the code

### Clone and run the component on main

Use **Rust 1.96.0**, the version used in recorded checks. These commands assume Cargo and the toolchain are installed. Initial setup may need internet access.

```text
git clone https://github.com/parasmani-dev/Emergency-Network.git
cd Emergency-Network
cargo +1.96.0 test --locked --manifest-path transport/Cargo.toml
cargo +1.96.0 run --locked --manifest-path transport/Cargo.toml
```

The demo runs on the host and does not transmit over BLE. Expected result: a 1,600-byte message reconstructed from eight reversed frames, with zero retained incomplete bytes.

Optional development checks:

```text
cargo +1.96.0 fmt --manifest-path transport/Cargo.toml --check
cargo +1.96.0 clippy --locked --manifest-path transport/Cargo.toml --all-targets -- -D warnings
```

Add --offline to test/run/lint commands only when the toolchain and dependencies are already available locally.

### Inspect domain and platform components separately

Until their integration into main is complete, create separate worktrees from the clone root. Never switch branches inside another agent's active folder.

```text
git fetch origin
git worktree add --detach ../Emergency-Network-domain origin/team/domain
git worktree add --detach ../Emergency-Network-platform origin/team/platform
```

Domain build and tests:

```text
cargo +1.96.0 check --locked --manifest-path ../Emergency-Network-domain/domain/Cargo.toml --lib
cargo +1.96.0 test --locked --manifest-path ../Emergency-Network-domain/domain/Cargo.toml
```

Platform tests and synthetic message-link demo:

```text
cargo +1.96.0 test --locked --manifest-path ../Emergency-Network-platform/core/Cargo.toml
cargo +1.96.0 test --locked --manifest-path ../Emergency-Network-platform/simulator/Cargo.toml
cargo +1.96.0 run --locked --manifest-path ../Emergency-Network-platform/simulator/Cargo.toml
```

Domain fixture runners require Python and jsonschema. The pinned QA dependency is in the platform worktree's integration/contract-audit/requirements.txt; exact-commit reports and reproduction instructions are in [the QA directory](https://github.com/parasmani-dev/Emergency-Network/tree/team/platform/docs/qa).

No Android launch command is presented as working until an APK build and launch have been verified. Android Studio supports project setup, SDK inspection and emulator/device debugging; terminal Gradle builds are also valid build evidence.

## Rules the integrated system must preserve

| Situation | Required behavior |
| --- | --- |
| A radio packet is acknowledged | Record delivery only; do not create human acceptance |
| Someone claims to be a medic | Keep the claim separate from verified qualifications |
| A peer becomes silent | Mark status unknown; do not infer rescue, safety or death |
| The only available medic is needed by a critical case | Account for scarcity before proposing a minor task |
| GPS or a hazard report is uncertain | Expose uncertainty; do not invent a safe route |
| A responder has arrived or engaged | Require explicit stand-down handling; do not silently cancel remotely |
| Disconnected islands assign different responders | Preserve evidence and reconcile without silently erasing commitments |
| Relays carry health/location data | Apply the eventual disclosure/encryption policy; privacy is not yet established |

These are acceptance requirements. Helpers and fixtures alone do not prove that the complete app enforces them.

## What we build next

```mermaid
flowchart LR
    A[Tested Rust components] --> B[Build and launch Android APK]
    B --> C[Connect Android to Rust]
    C --> D[Implement lifecycle and restart recovery]
    D --> E[Integrate secure radio transport]
    E --> F[Test partitions, hazards and abuse together]
    F --> G[Controlled device and battery evaluation]
```

1. Produce a reproducible APK and record launch evidence.
2. Demonstrate an actual Android-to-Rust validation/matching round trip.
3. Integrate domain, storage, framing and the complete lifecycle reducer.
4. Add authenticated/encrypted radio exchange, replay controls and bounded work budgets.
5. Evaluate **claim verification → safe dispatch → hazard avoidance → trust scoring → battery/routing cost** using shared scenario traces.
6. Record device, privacy and energy results; keep unavailable checks marked unverified.

Full phase gates live in [the implementation plan](docs/IMPLEMENTATION-PLAN.md). Earlier five-phase team allocations are historical; [current ownership](docs/CURRENT-OWNERSHIP.md) takes precedence.

## Team workflow and progress

| Contributor | Current focus |
| --- | --- |
| Antigravity | Android application and most production integration |
| Codex | Independent checks, explicitly assigned production fixes and transport components |
| Project owner | Product decisions and access/device needs when required |

Use [issue #3](https://github.com/parasmani-dev/Emergency-Network/issues/3) for scope reservations and handoffs. Each handoff records the full commit SHA, changed files, exact checks, results and remaining gaps. Separate worktrees isolate edits. The issue does not automatically wake either agent.

**Publishing preference:** the owner has authorized completed, checked changes to be pushed directly to main. Fetch and preserve remote changes, resolve conflicts, run relevant checks and never force-push. Keep active edits isolated until ready. Existing PRs/branches remain visible until integrated; publishing does not make unfinished features verified.

For progress, inspect the latest issue handoff and [GitHub Actions](https://github.com/parasmani-dev/Emergency-Network/actions), then check which branch contains the feature. There is no reliable overall completion percentage yet.

## Useful documents

| Read this | For |
| --- | --- |
| [Current ownership](docs/CURRENT-OWNERSHIP.md) | Implementation, QA and integration responsibilities |
| [Implementation plan](docs/IMPLEMENTATION-PLAN.md) | Phase gates and completion criteria |
| [Transport framing](docs/TRANSPORT-FRAMING.md) | Frame layout, limits and adapter boundaries |
| [Domain protocol](https://github.com/parasmani-dev/Emergency-Network/blob/team/domain/docs/protocol.md) | Logical events and lifecycle specification |
| [Domain fix contract](https://github.com/parasmani-dev/Emergency-Network/blob/team/domain/docs/domain/TRIAGE-CONTRACT-FIX.md) | Matching and representation decisions |
| [QA reports](https://github.com/parasmani-dev/Emergency-Network/tree/team/platform/docs/qa) | Reproductions and results tied to commits |
| [Upstream manifest](upstream-manifest.json) | Candidate source and pinned commit |

## License and project boundaries

Repository-wide licensing is pending an owner decision. Individual crate manifests declare their own licenses; upstream projects retain theirs. Do not assume a repository-wide license grant from one crate's metadata.

Use synthetic data in development. Do not commit secrets or real victim health/location logs. Until integrated behavior and controlled device tests are established, treat this as a research prototype rather than an operational emergency service.
