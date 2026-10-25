# Antigravity handoff: multi-phone Bluetooth + semantic language understanding

## Owner instruction and baseline

Implement these TWO features together on a review branch. Codex will independently review the exact commit, request fixes when necessary, and publish to main only after the applicable gates pass. **No pull request. Do not push feature implementation directly to main before Codex approves it.** This specific review gate supersedes the general permission to push completed work directly to main for this workstream.

Repository: https://github.com/parasmani-dev/Emergency-Network
Baseline main: `12f96dae26ed0c51187c83f4c8240c6beb0a32f8`, Android version `0.3.0-bluetooth-evidence`, application ID `org.emergencynetwork.app.integrated`.

The owner reports that the complete basic workflow succeeded on two physical phones. This is user-reported evidence; device models, Android versions, logs, range and battery measurements were not supplied. Do not claim a measured multi-hop or larger-group pass from this report.

Read AGENTS.md, docs/CURRENT-OWNERSHIP.md, docs/BLUETOOTH-TEST.md, docs/qa/BLUETOOTH-CHECKPOINT.md, the canonical protocol/invariants and the existing peer implementation first. Current Bluetooth is paired **Classic RFCOMM**, not BLE. Current language parsing is a finite English/Romanized-Hindi keyword baseline through Rust JNI. Preserve English, Hindi-script and Hinglish inputs.

## Working arrangement

1. Preserve all current local work. Fetch main in your own checkout; merge it safely before creating `feature/group-bluetooth-language`. Never reset or switch Codex's checkout. No force-push or destructive cleanup.
2. Antigravity owns implementation in android/, domain/, necessary schemas/test vectors, build dependencies/assets and feature docs. Codex owns independent adversarial/acceptance checks in qa/, docs/qa/ and integration/contract-audit/. Reserve additional shared contracts and discuss/version changes in issue #3 before applying them. Keep old persisted data readable or provide an explicit safe migration.
3. Publish small commits on the feature branch. Keep Bluetooth and language changes in separate coherent commits, then an integration commit. Both features must work in the same APK. Do not create a PR.
4. Use https://github.com/parasmani-dev/Emergency-Network/issues/3 for scope, questions, blockers and READY FOR CHECK. A comment is not proof another agent read it. There is no automatic chat bridge or wake-up. Keep the owner out of routine coordination; request user help only for unavailable physical hardware, unresolved product choices or genuine blockers.

## Feature A — reliable multi-phone Bluetooth groups

Extend the working implementation; do not replace it with a mock or claim the existing two-phone feature is newly built.

Required behavior:

- Clear Connect/Peers screen: permission/Bluetooth state, listening/connecting/connected/disconnected, peer device identity, approved group membership and useful failure/retry guidance. Do not present a device key as a verified person. Keep sharing approval explicit before any history exchange.
- Three-or-more-phone connected graphs, including A ↔ B ↔ C with no A ↔ C connection. Signed reports and response events must propagate through the relay, remain idempotent and preserve creator signatures. No permanent central dispatcher is allowed.
- Keep mutable routing metadata separate from immutable signed content. Apply bounded forwarding/deduplication, queues, storage, traffic and retry budgets; a triangle must not loop indefinitely or drain battery with repeated history broadcasts. Explain any compatibility/version changes.
- Handle simultaneous connection attempts without duplicate healthy sessions or permanent failure. Reconnect previously approved peers with bounded backoff when possible; explicit Stop must stop listening/retries and close resources. Handle permission denial/revocation, Bluetooth off/on, process restart and unreachable peers honestly.
- Show queued/pending versus device-stored receipt, and identify which device acknowledged which event. A successful write is not a receipt. A receipt is never acceptance, arrival or rescue. If action-level receipts are not implemented, the UI must explicitly distinguish report receipts from later-action delivery uncertainty.
- Survive partitions, merge histories and expose assignment/capacity conflicts. Never erase an arrived responder or silently claim an orphaned incident is resolved. Existing bilateral consent and arrival protection must remain intact.
- Background continuation, if added, must use appropriate Android lifecycle/foreground-service notification and a visible Stop control. Otherwise label foreground-only behavior; never promise background delivery based on foreground tests.
- Be honest about privacy: approved relays currently see plaintext. Do not label this end-to-end encrypted or solve privacy merely by adding signatures. Do not silently share the legacy local journal.

Acceptance evidence:

- Automated regression coverage for reordered/duplicate/tampered packets, simultaneous connect, disconnect/rejoin, wrong receipt author/reference, resource saturation and preserved arrival/conflict records. Test the production transport boundary, not just a separate simulated algorithm.
- Three physical phones: A-B-C relay; create on A, volunteer on C, select on A, confirm arrival using the existing workflow; verify all received histories converge. Repeat after B disconnects/reconnects. A four-phone split/rejoin and triangle topology should be tested when hardware is available; otherwise mark those gates UNVERIFIED.
- Record phone models/Android versions, exact APK hash, topology, event counts, delays and failures. Measure a documented small burst (at least 20 reports/events within configured limits), reconnect delay, memory and traffic over at least 30 minutes. Separate observations from assumptions; do not invent battery-life estimates. If capacity must increase, keep it bounded and justify it with measurements.

## Feature B — on-device understanding beyond keyword lookup

Implement actual semantic generalization, not just a longer synonym dictionary or a hosted API disguised as offline intelligence.

Start with a measured Android compatibility experiment before adding a model/router runtime to the app. Select the smallest viable offline approach based on evidence, not guessed compatibility. Record model/runtime names and versions, redistribution license, asset SHA256, size, supported ABIs, initialization time, peak memory and warm/cold latency on an identified physical ARM64 phone. Make dependency/model setup reproducible, then demonstrate operation with internet unavailable. No operational server, account, API key or remote inference dependency.

Initial engineering targets: incremental model assets at most 150 MiB, incremental peak memory at most 250 MiB and warm p95 interpretation at most 2 seconds on the documented test phone. These are target budgets, not fabricated measurements. If an approach cannot meet them, report the measured tradeoff in issue #3 before expanding scope or budgets. Missing assets/runtime failure must produce a labeled limited fallback or abstention, never pretend semantic inference succeeded.

Required output and safeguards:

- Preserve raw text exactly. Distinguish requested help, offered capability, negated capability, uncertainty, who the claim concerns and explicitly stated availability/quantity. Unknown fields stay unknown.
- Handle paraphrases and unfamiliar expressions in English, Hindi and Hinglish: e.g. a description of a floating rescue craft without the literal word boat. Evaluate genuinely held-out wording, not only examples hardcoded into the implementation.
- Preserve negation and role boundaries: needing a nurse does not make the sender a nurse; no boat/boat nahi hai/नाव नहीं है cannot become an available boat. A medical skill claim is never a verified credential.
- Each extracted claim must cite the original text span, name the rule/model path used, mark uncertainty and offer a human correction/confirmation path. Define offsets explicitly and test Unicode. An uncalibrated model score must not be presented as the probability a person or emergency is genuine.
- Treat input as untrusted data. Embedded instructions cannot change consent, urgency, routing or security policy. Impose input, model-output, execution and storage limits. Do not generate diagnoses, medication instructions, qualifications, exact GPS or safe routes from ambiguous prose.
- Interpretations are proposals. No semantic output may silently choose a responder, change reporter-selected urgency or bypass reporter assignment/arrival confirmation. Corrections must preserve provenance rather than rewriting someone else's signed event.
- Put a useful plain-language explanation in the actual shared-report/volunteer UI: what was understood, the source phrase, what remains uncertain and why human confirmation is needed. Integrate it with the real signed Bluetooth workflow; no standalone demo-only screen.

Acceptance evidence:

- Establish and report the current keyword baseline on the same evaluation protocol before comparing the new approach.
- At least 90 held-out examples, balanced across English/Hindi/Hinglish, with paraphrases, spelling variation, negation, wrong-subject statements, ambiguous quantities, novel needs/capabilities and malicious instruction text. Keep a separate development set; do not tune on test failures and continue calling that set held-out. Record dataset provenance and use fictional data.
- Report per-language precision/recall/F1 for the defined claim/role/negation tasks, abstentions and false affirmative capabilities. Target macro-F1 at least 0.85 on those defined tasks and improvement over baseline on held-out paraphrases. A separate safety set must have zero affirmative capability errors for its explicit negation/wrong-subject cases; this is a test-set result, not a universal guarantee.
- Show examples of success AND failures/abstentions. Supply a reproducible evaluator and raw sanitized predictions. No claim of general zero-shot disaster understanding or calibrated confidence from a few cherry-picked examples.
- Physical ARM64 offline inference plus a report passing between real phones with its explanation. Desktop inference and emulator compilation do not satisfy the physical compatibility gate.

## Existing guarantees that must not regress

Keep signed history, Android Keystore identity, sync/read-back before storage receipts, separate volunteer/assignment/arrival/confirmation/care/outcome statements, arrival protection, capacity-conflict visibility, original Unicode and bounded input/storage. Preserve old local and peer journals, backup exclusions and the existing APK application ID/signing continuity. Record whether CI and local debug signers differ; do not tell the owner to delete app data to bypass update conflicts.

Run the applicable Rust/Python suites and Android unit/lint/APK/instrumentation checks. Keep these distinctions explicit: schema check, simulation, host compilation, actual Android runtime, model inference and physical radio evidence. Do not suppress failures or call warnings zero warnings.

## READY FOR CHECK — mandatory handoff

Post in issue #3:

- Feature branch and FULL final commit SHA; clean/dirty status and any unpushed changes.
- What changed, protocol/data migrations and remaining limitations.
- Exact build/test/evaluation commands and actual results, including failed checks.
- APK location, version/code, SHA256 and signing/update information.
- Physical device/topology evidence and model/runtime measurements; UNVERIFIED gates plainly listed.
- Model/license/asset manifest and benchmark outputs.
- A short two-feature acceptance checklist for Codex and the owner.

Stop changing the submitted SHA during review. Fixes go into a new commit and require a new exact-SHA check. Codex will return PASS / NEEDS FIX / UNVERIFIED with evidence. Missing required physical/model gates cannot be silently approved as production-ready. After PASS, Codex fetches main, preserves intervening changes, integrates the approved commits, reruns integration checks as needed and pushes non-force to main. No PR. Any conflict-resolution change that affects behavior must be reviewed/retested too.
