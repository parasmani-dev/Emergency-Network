# Phase 1 handoff — protocol contributor

## Message from the senior

We are building an Android-first research prototype that helps victims and responders coordinate over peer-to-peer radio when internet/cellular service is unavailable. Messages, GPS, capability claims and relay devices may be untrustworthy. Nodes can split into islands and later reconnect.

Your task is **to specify the protocol**, not implement Bluetooth, build an app or integrate four repositories. I am handling Phase 0: the actual build/toolchain/foundation investigation. Your work can proceed independently because you own separate documents, schemas and synthetic examples.

Use branch `protocol/phase-1`. Read README.md, AGENTS.md, docs/TEAM-WORKFLOW.md and docs/COORDINATION-CONTRACT.md first.

## System context

Example: "Need insulin for dad, ground floor flooded" arrives in fragments, with uncertain GPS and a low battery claim.

We need to represent what was reported, what is unknown, who accepted an assignment and what evidence supports its status. We must not invent a diagnosis, certify a nurse from a signature, assume delivery means acceptance, or declare a route safe from stale GPS.

Tentative foundation:
- DisasterMesh: candidate Rust/Kotlin BLE/DTN source, pending Phase 0 verification.
- Khoj: reference for heartbeat, auction and evidence algorithms; not a central runtime.
- Sentence Transformers and GraphHopper: later experiments, not Phase 1 dependencies.
- No model-generated schema/medical rule is accepted just because it looks plausible.

## Your deliverables and order

### P1-01 — Actors and lifecycle (do first)

Create docs/protocol.md with:
- actors: requester/victim-side device, responder, relay and optional local witness;
- incident identity vs event identity vs actor key identity;
- event list and transition table;
- who can issue each event, required previous facts, and rejection/recovery behavior;
- request -> offer -> accept -> confirm -> en_route -> arrived -> engaged -> resolved;
- declined/expired/unreachable/canceled/disputed and handover paths.

Do not assume the victim can always answer. If confirmation is unavailable, show an explicit unconfirmed/override path requiring human choice. A relay cannot create consent.

Send this draft for senior review **before** building the full schema. This is a review point, not a reason to stop all independent threat/scenario work.

Acceptance: a reader can identify the authorized actor and required evidence for every transition; a radio ACK cannot advance human acceptance.

### P1-02 — Threat model

Create docs/threat-model.md:
- assets, assumptions and attacker capabilities;
- malicious relays, compromised endpoints, Sybils, location spoofing, decoy calls, forged capabilities/credentials, replay and resource drain;
- what encryption hides, what relays/radio observers still see, and what a malicious recipient can read;
- limits under partitions, collusion, missing identity roots and untrusted clocks.

For each threat use: attack -> affected fact/decision -> proposed mitigation -> limitation -> test scenario.

Acceptance: no unconditional Sybil/credential/location guarantee; distinguish security claims from proposed mitigations.

### P1-03 — Invariants

Create docs/invariants.md. Give each property a stable ID, rationale and counterexample/test.

At minimum:
- delivery is not consent;
- no unauthorized actor can create acceptance or resolution;
- duplicate/reordered events cannot fabricate transitions;
- source uncertainty survives normalization;
- silence means unknown, not available or safe/resolved;
- concurrent assignments remain visible;
- remote cancellation cannot silently erase a locally recorded arrival/engagement;
- self-reported arrival cannot automatically suppress all aid;
- physical handover requires explicit acknowledgment;
- bad input cannot demand unbounded memory/storage/work;
- no global optimality/exclusive-dispatch promise during arbitrary partitions.

Acceptance: each property is testable or explicitly marked dependent on a human/external assumption.

### P1-04 — Logical event schema

After the lifecycle draft review, add schemas/events.schema.json using JSON Schema Draft 2020-12 and schemas/README.md.

Specify logical fields and bounded types for the reviewed events. Separate public discovery from sensitive payloads. Include incident/event IDs, actor key reference, version, sequence/session, causal references and age/expiry treatment as appropriate.

Important:
- Schema validation does not authorize an event; explain reducer/crypto checks separately.
- Do not place private health/location details in public relay headers.
- Do not use self-reported wall time as authoritative global order.
- Propose numeric bounds with rationale, label them provisional and await transport feedback.
- JSON is a review format, not the final BLE wire encoding.
- Do not invent a cryptographic algorithm or choose a clinical urgency policy.

Acceptance: schema parses; examples can be checked; event field semantics are documented.

### P1-05 — Synthetic scenario and vector pack

Add test-vectors/README.md and subfolders:
- valid/: structurally valid logical events;
- invalid/: schema-invalid examples;
- scenarios/: event sequences, actor assumptions and expected allowed/disputed/rejected state.

For each invalid example record the expected failure. A structurally valid but unauthorized event belongs in a scenario, not the schema-invalid folder.

Required scenarios:
1. Normal accepted/confirmed/arrived dispatch.
2. Responder declines; victim stays unresolved.
3. Missing confirmation and lost transport ACK.
4. Duplicate and reordered delivery.
5. Responder availability expires.
6. Two islands dispatch independently, then reconnect.
7. One responder already arrived when a cancellation appears.
8. Forged remote arrival attempts to suppress response.
9. Node restart with uncertain clock/age.
10. Spoofed location, decoy evidence and contradictory claims.
11. Low-battery sender disappears; incident is not automatically resolved.
12. Fragmented/code-mixed message preserves uncertainty and negation.
13. Two nearby households with similar text are not silently merged.
14. Malicious relay substitutes or replays an event.

Describe semantics, not an invented passing runtime result.

Acceptance: every scenario names the invariant(s) it tests, input ordering, expected facts and unresolved uncertainty.

### P1-06 — Handoff and PR

Create:
- docs/phase-1/OPEN-QUESTIONS.md
- docs/phase-1/REVIEW-CHECKLIST.md
- docs/phase-1/STATUS.md

STATUS lists what you wrote, what you checked, actual commands/results, and what remains proposed. If you cannot run a validator, mark schema validation unverified. Do not write "all tests pass" without tests.

Open a draft PR to main. Include:
- lifecycle summary;
- assumptions requiring senior review;
- validation performed;
- unresolved choices;
- files changed and any requested ownership expansion.

## What you must not change

README.md, AGENTS.md, root config, .github, scripts, upstream-manifest.json, build files/lockfiles, docs/build, core, android or simulator.

Do not copy upstream source, add cloud services, choose model/runtime dependencies, create a second dispatcher architecture or change toolchain versions. Raise questions in your notes.

## First check-in to send the senior

"Draft lifecycle and event list ready: [PR/link]. I distinguish delivery, acceptance, confirmation and arrival. Open decisions: [list]. I have started threat-model/scenario work independently."

## Definition of done

The PR contains all six deliverables, stays in assigned paths, uses synthetic data, makes no unsupported security/medical guarantees, and clearly separates schema checks from authorization checks. Final contract approval and Phase 2 implementation are the senior's responsibility.
