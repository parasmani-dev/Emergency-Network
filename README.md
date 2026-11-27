# Emergency Network

### Help nearby people when the internet is unavailable.

An Android-first research project for coordinating victims and volunteer responders over peer-to-peer radio links during disasters. The goal is **human-confirmed assistance** despite uncertain information, hazards, limited batteries and malicious participants.

**Version 0.25.0 adds live location sharing.** Open Map, invite a connected phone and accept on the other phone. Both positions update inside the app while the direct Bluetooth link stays connected. Either person can stop from the map or notification. The optional street layer loads OpenStreetMap tiles for the viewed area. [Live map and two-phone checks](docs/HUB-AND-RADAR-V015.md).

**Version 0.24.0 adds a nearby map and a redesigned Hub.** Pair from the first screen, open Map, and share a single location fix with a selected Bluetooth peer. Each pin displays its coordinates and reported accuracy for up to two minutes. The app follows the system light or dark theme. [Map guide and two-phone checks](docs/HUB-AND-RADAR-V015.md).

**Version 0.23.0 — PR #10 UI integration.** Warm daylight palette and readable system typography integrated with the current Settings/Radar/Census Hub, with the same application identity and a single light mode. [Resolution and verification](docs/qa/PR10-RESOLUTION.md).

**Included from version 0.15.0 — settings gear, Requests/Census/Radar Hub sections and clearer two-way reviews.** Radar uses actual device observations and signed casualty tags with explicitly non-geographic dots. [Usage and phone checks](docs/HUB-AND-RADAR-V015.md).

**Included from version 0.14.0 — clauses first, simpler Hub/Hazards and explicit local Command activation.** Original wording is collapsed under Original message. Try a demo sentence uses the real parser. [Demo sentences and advisory activation](docs/FINAL-SPRINT-V014.md).

**Included from version 0.13.0 — visible camp/advisory cards, background Bluetooth service and official report handoff.** Wi-Fi is a secondary community option. [Usage and phone checks](docs/RELIEF-HANDOFF-V013.md).

**Included from version 0.12.0 — Wi-Fi sharing, no connection code.** Connect approved phones through a shared Wi-Fi router or offline hotspot, with encrypted direct links and the same signed history as Bluetooth. First use needs **Allow & remember**, then no repeat approval for remembered keys. The **Local only tab and QR handover are removed**. Reporter arrival codes and separate reporter confirmation remain. [Connection and phone-test guide](docs/WIFI-AND-ARRIVAL.md).

**Included from version 0.11.0: visible clauses.** Reports now show their interpretation automatically while typing and directly on saved cards. The sentence “ground floor is flooded with water no medical assistance needed” separates into a flood observation and explicitly negated medical need, even without punctuation. Original signed wording is preserved. [Correction and verification](docs/qa/VISIBLE-CLAUSES-V011.md).

**Included from version 0.10.0: offline casualty census.** The Hub now has a pinned color census, English/Hindi/Hinglish assessment wizard, signed anonymous casualty tags, causal reassessments. Clinical decisions run in Rust through real JNI. Unknown, pediatric and conflicting cases require trained review; the app does not declare death. [Usage and limits](docs/MCI-TRIAGE.md) · [Verification](docs/qa/MCI-V010-CHECKPOINT.md). **Update every phone together without uninstalling.**

Version 0.9 Easy Connect remains included: one phone chooses **Find nearby phones**, the other **Make this phone visible**. Android handles discovery/pairing inside the flow; approved keys are remembered. [Connection guide](docs/EASY-CONNECT.md). Physical radio quality/range still requires phone testing.

Version 0.8 features remain included: Command/Authority, offline local key approval, signed responses/advisories, clause interpretation, responder withdrawal/replacement and resolved history. [Command and relief guide](docs/COMMAND-AND-RELIEF.md). Local key approval does not prove government accreditation.

**New in 0.6.0:** local named profiles protected with the phone screen lock, shared signed interaction reviews, and redacted event/sound notifications. [Setup, review rules and phone checks](docs/PROFILES-AND-ALERTS.md). All participating phones must update together.

**Added in 0.5.0:** simplified native Hub / Hazards / Local navigation, a persistent report action, expandable evidence and connection tools, and daylight/night styling. [Design decisions and feature backlog](docs/design/UI-IMPLEMENTATION.md).

**Added in 0.4.0:** shared signed hazard observations/updates and offline proposed-path assessment with GPS age/accuracy uncertainty. [Hazard and route test guide](docs/HAZARDS-AND-ROUTES.md). Every participating phone must update; no certified safe route or turn-by-turn navigation is claimed.

[Status](#what-works-today) · [Request flow](#how-it-should-work) · [Run locally](#run-the-code) · [Roadmap](#what-we-build-next) · [Team progress](https://github.com/parasmani-dev/Emergency-Network/issues/3)

---

## Map and Radar screenshots

Emergency Network 0.27.0 running on three Android 14 emulators. Demo Phone A had two direct virtual Bluetooth connections and Radar listed both peers. Each peer consented to live sharing with A. The street map showed both peers at the same time and updated both pins after their simulated GPS positions changed near India Gate.

| Map | Radar |
| --- | --- |
| <img src="docs/qa/images/android-v027-three-emulators-map.png" width="270" alt="Live street map showing Phone A and both live peer pins numbered 1 and 2"> | <img src="docs/qa/images/android-v027-three-emulators-radar.png" width="270" alt="Radar showing two connected Bluetooth peers, Demo Phone B and Demo Phone C"> |

## The problem

When flooding disables cell towers, someone needing help may be close to a capable volunteer—but neither knows the other exists. Working internet, central dispatch, reliable GPS and verified identities may all be unavailable.

> “Need insulin for dad, ground floor flooded.”

The system should preserve the request, expose uncertainty, find potentially suitable help and obtain explicit human acceptance. A claimed skill must not become a verified medical qualification. A radio acknowledgement must not become a rescue commitment.

The intended application requires no operational central server, account service or internet connection. Initial development-tool and dependency installation may still require internet access.

## What works today

The 0.23.0 integration recorded the following checks.

| Component | Evidence |
| --- | --- |
| Kotlin protocol, lifecycle, profiles, alerts, group routing and transport regressions | 116 JVM tests |
| Android UI, real JNI, Keystore, storage, profiles and notifications | 45 full-suite checks on the PR #10 integration |
| Rust domain, core, simulator, transport and native bridge | 118 prior tests; unchanged and not rerun for this UI integration |
| Shared structural/policy fixtures | 60 prior Python checks; unchanged and not rerun for this UI integration |
| APK packaging | ARM64 + x86_64, ELF/ZIP 16-KiB alignment and signing passed |
| Physical multi-phone groups, configured phone PIN/biometrics and audible sound | Still require phone checks |

Tests cover specific cases, not proof of zero bugs. [Exact commands, fixes and limits](docs/qa/PR10-RESOLUTION.md).

[Phone installation and test checklist](docs/PHONE-CHECKLIST.md) · [Integration review and fixes](docs/build/ANDROID-INTEGRATION.md)

The former private testing screen has been removed. Use Hub for shared requests and queued offline reports.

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

The app should support **English, Hindi and Hinglish**. Current parsing uses finite phrase rules with negation, clause context and Unicode source spans across all three. It is not a zero-shot language model; unfamiliar language needs human clarification.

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
| Android interface | Local requests, status, explicit actions and uncertainty | Kotlin/Android; real JNI integration verified on emulator |
| Domain policy | Validation, local triage, claims, hazards and explanations | Rust with std for desktop/Android |
| Lifecycle engine | Acceptance references, assignments, replays and partition reconciliation | Required; complete reducer not implemented |
| Persistence/simulation | Local storage, restart recovery and controlled experiments | Rust journal connected to app; simulator remains host-side |
| Framing | Split and reassemble bounded messages | Rust crate; Android self-check passes, radio adapter pending |
| Radio/security adapter | Bluetooth RFCOMM and encrypted local Wi-Fi/hotspot sharing, signed events and reconnect sync | Research adapter implemented; physical radio/hotspot acceptance, BLE and end-to-end relay encryption pending |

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

### Host checks and transport demo

Use Rust 1.96.0 and Python 3.12 or later. Initial toolchain/dependency installation may require internet access.

```text
git clone https://github.com/parasmani-dev/Emergency-Network.git
cd Emergency-Network
python -m pip install -r integration/contract-audit/requirements.txt
python scripts/check_all.py
cargo +1.96.0 run --locked --manifest-path transport/Cargo.toml
```

The transport demo reconstructs 1,600 bytes from eight reversed frames. It does not transmit over BLE. Add offline flags only after dependencies and toolchains are cached. Scripts accept a Cargo path when it is not on PATH.

### Build and test Android

Tested tools: Rust 1.96.0, JDK 25, Android SDK 34, build tools 36.1.0 and NDK 28.2.13676358. The app packages ARM64 phone and x86_64 emulator libraries, with minimum Android API 26.

```text
rustup target add --toolchain 1.96.0 aarch64-linux-android x86_64-linux-android
python scripts/build_native.py --ndk <NDK-directory>
```

From the android directory, run gradlew.bat on Windows (or bash gradlew on Linux):

```text
gradlew.bat --no-daemon testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
```

From the repository root:

```text
python scripts/verify_apk.py android/app/build/outputs/apk/debug/app-debug.apk
python scripts/run_device_checks.py --serial <adb-device-id> --output artifacts/device-checks.json
```

Set JAVA_HOME, ANDROID_HOME and any project-local Rust environment variables to your installed tools. Native libraries must be built before Android packaging; missing libraries fail the build rather than triggering a mock fallback. The device-check command installs the app/test APKs on the explicitly selected device.

Open android/ in Android Studio for editing, SDK management and device debugging. [Full phone checklist and build instructions](docs/PHONE-CHECKLIST.md).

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
    A[Android and local Rust integrated] --> B[Physical phone smoke test]
    B --> C[Implement live peer exchange]
    C --> D[Implement full lifecycle reconciliation]
    D --> E[Integrate secure radio transport]
    E --> F[Test partitions, hazards and abuse together]
    F --> G[Controlled device and battery evaluation]
```

1. Verify the built ARM64 APK on a physical phone; emulator x86_64 checks already pass.
2. Add real peer discovery/BLE and negotiated transport profiles.
3. Add authenticated/encrypted exchange, signing, replay controls and bounded work/radio budgets.
4. Implement full lifecycle reconciliation for disconnected islands and protected arrival/stand-down.
5. Connect real responder availability, matching and hazard evidence; current matching self-checks are synthetic.
6. Evaluate claim verification → safe dispatch → hazard avoidance → trust scoring → battery/routing cost using shared traces and controlled devices.

Full phase gates live in [the implementation plan](docs/IMPLEMENTATION-PLAN.md). Earlier five-phase team allocations are historical; [current ownership](docs/CURRENT-OWNERSHIP.md) takes precedence.

## Team workflow and progress

| Contributor | Current focus |
| --- | --- |
| Antigravity | Android application and most production integration |
| Codex | Independent checks, explicitly assigned production fixes and transport components |
| Project owner | Product decisions and access/device needs when required |

Use [issue #3](https://github.com/parasmani-dev/Emergency-Network/issues/3) for scope reservations and handoffs. Each handoff records the full commit SHA, changed files, exact checks, results and remaining gaps. Separate worktrees isolate edits. The issue does not automatically wake either agent.

**Publishing preference:** the owner has authorized completed, checked changes to be pushed directly to main. Fetch and preserve remote changes, resolve conflicts, run relevant checks and never force-push. Keep active edits isolated until ready. Historical PRs/branches remain available; publishing does not make unfinished features verified.

For progress, inspect the latest issue handoff and [GitHub Actions](https://github.com/parasmani-dev/Emergency-Network/actions), then check which branch contains the feature. There is no reliable overall completion percentage yet.

## Useful documents

| Read this | For |
| --- | --- |
| [Current ownership](docs/CURRENT-OWNERSHIP.md) | Implementation, QA and integration responsibilities |
| [Implementation plan](docs/IMPLEMENTATION-PLAN.md) | Phase gates and completion criteria |
| [Transport framing](docs/TRANSPORT-FRAMING.md) | Frame layout, limits and adapter boundaries |
| [Domain protocol](docs/protocol.md) | Logical events and lifecycle specification |
| [Domain fix contract](docs/domain/TRIAGE-CONTRACT-FIX.md) | Matching and representation decisions |
| [QA reports](docs/qa/) | Reproductions and results tied to commits |
| [Upstream manifest](upstream-manifest.json) | Candidate source and pinned commit |

## License and project boundaries

Repository-wide licensing is pending an owner decision. Individual crate manifests declare their own licenses; upstream projects retain theirs. Do not assume a repository-wide license grant from one crate's metadata.

Use synthetic data in development. Do not commit secrets or real victim health/location logs. Until integrated behavior and controlled device tests are established, treat this as a research prototype rather than an operational emergency service.
