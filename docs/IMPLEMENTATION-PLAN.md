> Ownership update: [Current ownership](CURRENT-OWNERSHIP.md) supersedes the older phase/path assignments below. Technical acceptance criteria remain applicable.

# Human-powered emergency network — implementation plan

> Team allocation update: Phase 0 remains Codex-led setup. Product Phases 1–10 are split five each as specified in TEAM-SPLIT.md. Codex owns 2,3,4,6,10; contributor owns 1,5,7,8,9. This allocation supersedes older single-owner/Phase-1-only wording below; phase acceptance gates still apply. Work may proceed in parallel using versioned fixtures and independent modules, with integration verified separately.

Status: proposed implementation plan, 25 October 2026. No emergency-network implementation has been built or compiled in this workspace.
Owner: the agent implements and verifies each phase; the user supplies product decisions and access to physical test devices when needed.

## 1. What is verified now

- This workspace contains emergency-network-research/report.md and research-audit.json.
- The research report inspected upstream source, not a combined implementation.
- The current shell resolves git, java, python and node commands.
- The current shell did not resolve rustc, cargo, javac or adb. This does not establish whether those tools are installed elsewhere.
- No Android SDK, working JDK, Rust/Android cross-compilation, emulator or physical phone has yet been verified.
- Existing breeth-analysis and rea directories are unrelated workspace projects. Create an isolated emergency-network directory and do not modify them.
- The previous 52.38% figure describes a partial-component research matrix. It is not completed work, integration readiness, test coverage or a safety probability.

## 2. Intended deliverables and boundaries

Build an Android-first research prototype in which nearby devices can exchange bounded emergency events without internet, track tentative capabilities, obtain explicit human acceptance, reconcile partitions and disclose uncertainty.

First milestone: three logical nodes, independent stores, simulated lossy links, an explicit human dispatch lifecycle, and repeatable partition/rejoin tests.
Next milestone: two real Android devices exchanging encrypted messages with internet disabled.
Next milestone: three real Android devices demonstrate A–B–C store/carry/forward and restart recovery.
Final research milestone: multi-node adversarial simulations plus controlled physical-device exercises with measured energy and disclosed limitations.

This is not a promise of field-ready emergency dispatch or truthful medical credentials. Real rescue deployment is outside the acceptance claim of the research prototype. Clinical judgments and operational risk thresholds require qualified review; the software must not fabricate such authority.

Defaults unless changed: Android first; BLE first; no required server/account/internet; English plus a user-selected second language for the initial language evaluation; synthetic victim/medical data; one device hosting both victim and responder roles as separate UI modes.
These are scope assumptions, not requirements newly added to the original fourteen items.

## 3. Architecture decision

Do not merge four repositories into one build.

Provisional application stack:
- Rust: bounded protocol types, event validation, per-node state reducer, persistence and simulator.
- Kotlin: Android UI, BLE/platform lifecycle and human consent.
- A narrow Rust/Kotlin interface; investigate reuse of DisasterMesh's existing interface before inventing another.
- Local model inference and geographical routing are optional adapters until their integration experiments pass.
- No Python or C++ runtime in the Android APK by default.
- No web/backend service in the operational data path.

Upstream treatment:
1. DisasterMesh: candidate transport/crypto foundation, conditional on reproducible builds, dependency review and hardware results.
2. Khoj: algorithm reference and source of small reusable components where compatible; do not ship its shared laptop simulator as an operational dispatcher.
3. Sentence Transformers: reference and offline evaluation tooling; do not assume its Python stack belongs on the phone. A deployed runtime/model must be separately selected, licensed and measured.
4. GraphHopper: routing candidate only after an embedded build and memory/storage experiment. Avoid making the initial app depend on it.
5. Automerge/Yjs: not initially required. A signed append-only event set plus deterministic reducer is simpler to specify for the first prototype. Reconsider a CRDT library only if measured synchronization needs justify it.

Fallback rule: if DisasterMesh fails a required build or interface experiment, record the exact failure and compare repair effort with a smaller transport adapter. Do not silently replace it or claim its existing score applies to new code.

## 4. Phase gates

### Phase 0 — reproduce the foundation and lock scope

Agent work:
- Create emergency-network with its own README, decision log and Git repository if appropriate.
- Inspect exact upstream commits, current dependency manifests, licenses and limitations; read applicable local instructions before editing cloned code.
- Verify tool versions, JDK compiler, Rust host targets, Android SDK/NDK, emulator and disk requirements.
- Install necessary project toolchains where authorized; ask only if system-level access, downloads or approval are actually blocked.
- Reproduce an upstream host-core build/test, then an Android debug build. Use separate minimal projects if needed to isolate failures.
- Pin versions and record exact successful commands. Do not combine an arbitrary latest Rust/JDK/Gradle/NDK set.
- Establish target devices, minimum Android version and initial radio/background assumptions from actual transport requirements.

Deliverables:
- docs/decisions/0001-foundation.md
- docs/build-baseline.md
- dependency/license inventory
- reproducible source pins and build scripts

Pass:
- A clean checkout produces the host core and an Android debug APK with the pinned toolchain.
- Failures/warnings and unavailable hardware checks are written down.
- The user can inspect the actual outputs, not just a statement that compilation should work.

If blocked:
- Proceed with independent specification/harness work, but do not mark the Android gate passed.

### Phase 1 — specify the protocol and safety properties

Agent work:
- Define the threat model and capabilities of attackers; separate compromised endpoints, malicious relays and passive observers.
- Define a bounded event envelope: version, random incident/event identifiers, actor key, sequence/session information, causal references, body type and expiry semantics.
- Define size, queue, fragment, retry, CPU and storage budgets as measurable provisional constants.
- Define availability as available/busy/resting/unknown with local freshness. Lack of heartbeat means unknown.
- Preserve source text, evidence status, uncertainty and contradictions.
- Specify request -> offer -> accept -> confirm -> en_route -> arrived -> engaged -> resolved.
- Define declined, expired, unreachable, disputed, canceled and handover events; identify who may issue each.
- State that a transport ACK cannot create human acceptance.
- Define incident-ID creation and suspected-duplicate linking. Do not auto-merge nearby households based solely on GPS/text similarity.
- Specify restart/reboot clock behavior: local monotonic age during a boot; conservative uncertain-age handling after a reboot.
- Separate transport authentication, incident claim truth, capability evidence and human identity.

Deliverables:
- docs/protocol.md, docs/threat-model.md, docs/invariants.md
- machine-readable event schema and canonical test vectors
- synthetic scenarios mapped to C1–C9/E1–E5

Pass:
- Every lifecycle transition has an actor, precondition, rejection case and recovery rule.
- Contradictory or missing evidence yields an explicit unknown/disputed state.

### Phase 2 — independent-node simulator and minimal dispatch

Agent work:
- Implement independent node state/stores; a simulator transports bytes only and models an environment.
- Deterministic seeds; disconnect/reconnect, loss, duplication, reordering, delayed fragments, node crashes and low-resource conditions.
- Implement bounded event decoding/validation, persistent event records, deduplication and deterministic reducer.
- Implement basic capability text, manual confirmation, availability expiry, offers and simulated human consent.
- Use a small deterministic matching policy initially. No model needed to establish protocol correctness.
- Build a command-line scenario runner and readable trace output.

Pass:
- Three nodes complete request/offer/accept/confirm/arrival in a controlled scenario.
- Lost/duplicate/out-of-order messages do not fabricate consent or lose events after restart.
- Simulated declines leave victims unresolved and discoverable.
- The harness never supplies a node with hidden global knowledge.

### Phase 3 — Android shell and narrow core integration

Agent work:
- Implement victim/responder modes and core event-store bindings.
- Show pending/unconfirmed/confirmed/arrived distinctly.
- Show message age, location uncertainty and last observed availability.
- Permit accept/decline/stand-down/handover actions explicitly.
- Wire app lifecycle/restart handling and minimal local diagnostics.
- Keep the core interface small and versioned; add integration checks around actual serialization and persistence.

Pass:
- APK compiles and launches on the verified emulator or device.
- Core-created events survive app restart and UI state matches reducer state.
- User actions are the only way to generate human consent events.

### Phase 4 — encrypted BLE and real multi-hop experiments

Agent work:
- Reuse an inspected cryptographic protocol/library rather than inventing encryption.
- Implement or reuse discovery, authenticated session setup, fragmentation, reassembly, bounded transfer and store/carry/forward.
- Define stranger key bootstrap: initial unknown contacts are unverified; in-person verification can upgrade an encounter.
- Protect targeted incident details end-to-end; explicitly distinguish public/coarse discovery from sensitive payloads.
- Identify exactly which metadata is visible to relays.
- Exercise Android permissions, foreground/background behavior and process death on real phones.
- Verify relay behavior with independent logs and a controlled A–B–C layout.

Pass:
- Two real Android devices exchange encrypted targeted payloads with cellular/Wi-Fi internet disabled.
- A third node relays a message while the endpoints lack direct radio contact, followed by controlled store/carry/forward.
- Relay diagnostics contain no plaintext sensitive payloads.
- Restart/replay tests do not corrupt state.
- Failed physical range/background tests remain failures; an emulator cannot replace them.

Hardware dependency:
- Two Android phones for direct transfer; three for multi-hop.
- The user or a local operator physically positions devices and performs consented test actions.
- The agent cannot claim range, link isolation or battery performance without measurements.

### Phase 5 — availability, triage and scarcity-aware matching

Agent work:
- Add resource/capability constraints, witness/evidence status, local freshness and human-confirmed ability.
- Reuse small auction ideas only after reproducing them in local tests.
- Add local scarcity/opportunity costs, travel uncertainty, responder risk constraints and capacity/busy status.
- Re-offer unresolved tasks after declines or lost availability without silently canceling responders.
- Explicitly distinguish local feasibility from global optimum.

Pass:
- In a known local scenario, the sole qualified medic is not allocated to a minor task while a higher-urgency compatible task is visible.
- Two peers do not interpret an offer as a confirmed assignment.
- A partitioned node makes no guarantee about unseen emergencies.

### Phase 6 — partition reconciliation and protected arrival

Agent work:
- Implement anti-entropy summaries, bounded missing-event exchange and application reconciliation.
- Preserve concurrent assignments and conflicting evidence.
- Protect locally recorded arrived/engaged states against an unrelated remote cancellation.
- Distinguish originator/responder authority, self-reported arrival and stronger local encounter evidence.
- Require acknowledged stand-down or handover; keep a responder active when such acknowledgment is missing.
- Add orphan detection without treating heartbeat loss as proof a victim is safe.

Pass:
- Two islands independently dispatch to the same incident; after rejoin, both histories survive and extra assignments are reconciled through explicit acknowledgment.
- A responder already at the door is not silently canceled.
- Forged remote arrival does not automatically suppress all further response.
- All relevant event-delivery permutations converge to the same view of known facts; unresolved human conflicts remain explicit.

### Phase 7 — hazard and location uncertainty

Agent work:
- Start with a synthetic local graph; add real preloaded map integration only after a standalone embedded-router experiment.
- Represent location as an estimate/region with source, age and uncertainty, not trusted coordinates.
- Add hazard observations with source, time, extent and uncertainty; model worsening conditions and conflicting reports.
- Enforce capability-specific forbidden edges, conservative margins and local rerouting.
- Do not produce an ostensibly safe route when no acceptable known path exists.
- Verify embedded routing build size, preparation/storage and target-phone cost before making it mandatory.

Pass:
- Growing flood areas invalidate affected offers/routes.
- Spoofed coordinates or uncorroborated all-clear reports do not erase uncertainty.
- The app can explicitly hold an assignment or request another plan.
- Synthetic success is not claimed as real flood-safety validation.

### Phase 8 — multilingual capability parsing and explanations

Agent work:
- Create a synthetic/consented test set with unseen vocabulary, code mixing, negation, fragmented messages and resource/equipment requirements.
- Benchmark deterministic baseline against local embedding models; select a runtime only after license, packaging, memory, latency and energy checks.
- Preload models; verify operation with internet disabled and no hidden download/API fallback.
- Keep extracted interpretations tentative and show the original text.
- Require human confirmation of risky capabilities.
- Generate one-line explanations from structured evidence using templates first; model-generated explanations only if they preserve facts and uncertainty.

Pass:
- “No boat” is not matched as “has a boat.”
- A claim to perform a procedure is not proof of qualification or equipment.
- Unknown phrases trigger abstention/confirmation rather than invented certainty.
- Explanations state relevant evidence, travel/risk uncertainty and a decline option.
- Report measured results; do not invent an accuracy target after seeing outcomes.

### Phase 9 — privacy, adversarial resilience and resource hardening

Agent work:
- Minimize public/coarse discovery data, retention and event dissemination.
- Add connection/byte/work budgets before expensive crypto or model calls; bounded unknown-sender SOS allowance.
- Inject Sybils, forged medical claims, replay, malicious reassembly, corrupt signatures, colluding corroboration, poisoned hazards and battery-drain traffic.
- Add trust as separate, local, evidence-backed dimensions with decay and correlation caps.
- Test endpoint compromise explicitly; encryption cannot hide plaintext from its legitimate malicious recipient.
- Measure privacy-versus-delivery-versus-energy tradeoffs.
- Keep full-anonymity and unconditional Sybil resistance outside claims unless actually established.

Pass:
- Attack traffic does not cause unbounded memory/storage/retry growth.
- Forty keys are not automatically treated as forty independent witnesses or nurses.
- An attacker cannot create human acceptance with a packet.
- Red-team report includes false accepts, false rejects and degradation of legitimate SOS delivery.
- Fixed limits are not represented as complete Sybil or flood-lure defenses.

### Phase 10 — end-to-end evaluation and research release

Agent work:
- Run the requested chain: Claim Verification -> Safe Dispatch -> Hazard Avoidance -> Trust Scoring -> Battery/Routing Cost.
- Measure each link and joint success under correlated failures; do not multiply marginal probabilities without an independence justification.
- Publish seeded scenario definitions, traces, reproducible commands, test results and known limitations.
- Conduct controlled physical exercises with no actual emergency/risky travel.
- Record APK hash/build pins, model/license inventory, device/OS matrix, restart behavior and energy methodology.
- Re-score each of the fourteen requirements against working evidence rather than previous upstream coverage.

Pass:
- Clean-checkout build and representative end-to-end scenarios are reproducible.
- No hidden operational server/internet dependency exists.
- Unavailable physical checks remain marked unverified.
- Critical failed invariants are not relabeled acceptable to reach a coverage percentage.
- Release is clearly labeled research prototype.

## 5. How the agent will execute

For each phase:
1. State the immediate deliverable and known uncertainty.
2. Implement only the dependencies needed for that gate.
3. Run meaningful checks appropriate to the actual change.
4. Record commands, versions, result and failures in docs/progress.md.
5. Produce concrete reviewable code/build/trace outputs.
6. Continue to the next authorized phase when its gate passes; ask only for genuinely missing decisions/access.

Evidence labels:
- PROPOSED: design only.
- IMPLEMENTED: source exists.
- COMPILED: exact build command succeeded.
- TESTED: identified automated test passed.
- DEVICE-VERIFIED: specified test passed on named physical hardware.
- UNVERIFIED/BLOCKED: missing evidence or an observed blocking condition.

Never imply one label establishes the others. No feature is “done” just because a README or upstream test says it exists.

Agent responsibilities: code, local build scripts, meaningful tests, simulator, Android integration where tools permit, documentation, issue diagnosis and reporting.
Human responsibilities when needed: real device access/positioning, physical exercise consent, product decisions affecting people, qualified review of medical/operational policies.
No repeated permission for routine authorized local implementation. New system privilege requirements or blocked downloads will be explained at the point they occur.

## 6. Suggested repository layout

emergency-network/
  core/                 protocol, reducer, validation and matching interfaces
  android/              Kotlin UI, platform transport and lifecycle
  simulator/            environment and byte-level virtual links
  scenarios/            deterministic partitions, hazards, attackers and human behavior
  test-vectors/         bounded encoding and lifecycle examples
  scripts/              reproducible build/test/benchmark commands
  docs/
    decisions/
    protocol.md
    threat-model.md
    invariants.md
    build-baseline.md
    progress.md
    evaluation.md

Final module names depend on the Phase 0 reuse decision; do not restructure upstream solely to match this diagram.

## 7. Scheduling and first action

Use gates, not promised dates. The earlier 48-hour/four-week plans were rough prototype targets, not validated delivery estimates. Estimate each phase after the build baseline and first real-radio experiment reveal actual constraints. Toolchain provisioning, device-specific BLE behavior, model portability and operational review are material uncertainties.

First execution action: Phase 0 build reproduction in the isolated emergency-network directory. The initial success claim is limited to reproducible host-core and Android debug builds. No four-project integration is promised.
