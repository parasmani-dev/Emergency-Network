# Command & Relief 0.8.0 checkpoint

Base: main `66285ffef2288e6218b678ec48882dc525b70844`. The owner assigned Command/Authority implementation, clause interpretation, explicit responder withdrawal/reopening, resolved-feed hiding and an installable tested APK. The owner confirmed offline in-person authority key approval and supplied the exact Hinglish tank/boat/medical sentence. Work was reserved in issue #3 comment 6402244317 and remained isolated from Antigravity's active folder.

## Delivered

- Fourth native Command destination reuses the Hub's one shared journal and mesh. Local authority keys can be approved/revoked; configured phone credentials confirm approval. No self-declared profile role, remote packet or storage receipt grants authority trust.
- Signed `OFFICIAL_DISPATCH` and `OFFICIAL_ADVISORY` fields, durable per-sender A1 sequence reservation, claimed clock/urgency, same-key equivocation quarantine, unverified-claim fallback, dashboard filters and citizen response/advisory reflection.
- Source report and volunteer/arrival evidence are append-only. Authority commitments do not silently displace volunteers or prove arrival/rescue. The user-facing workflow requests coordination before additional volunteers move.
- CAP-shaped offline ZIP export through Android's destination picker: source signed bytes, test-status XML alerts, local trust provenance, explicit timezone and escaping/normalization. XML is parsed in JVM checks. Full formal CAP conformance and actual NDMA endpoint ingestion are not certified.
- Every nonempty clause retains original source text/span, including unfamiliar text. Clause-scoped negation/roles, `nhi`/`nai` variants, medical-assistance phrases, storage-tank observation context, implicit subject transition and unknown-meaning clarification are implemented. Per-clause evidence remains separate while global summaries deduplicate repeated claims.
- The assigned helper can explicitly withdraw their own commitment, including after an entered arrival code. The request reopens for replacement. The old arrival remains recorded but cannot establish the replacement's arrival. Third-party withdrawals do not cancel responders.
- Resolved requests leave the default active feed and remain in a selectable history with eligible reviews. No journal data is deleted to hide a card.
- Version code 8; `EN-LINK-3` intentionally requires every participating phone to update. Existing keys/profile data/signatures remain readable.

## Executed evidence

| Command/check | Result |
| --- | --- |
| `python scripts/check_all.py --cargo <installed-cargo> --offline` | **106 Rust tests** and **60 Python checks** pass |
| Rust `authority_contract` | 4 structural contract tests pass; this is not credential verification |
| Rust `clause_contract` | 3 tests pass, including the owner's exact example and Hindi/English equivalents |
| JSON Schema validation of actual `docs/qa/owner-clause-analysis.json` | Pass against `schemas/claim-analysis.schema.json` |
| `python scripts/build_native.py --cargo <installed-cargo> --offline` | Corrected clause engine built for ARM64 and x86_64 |
| `android/gradlew.bat -p android --offline --no-daemon testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug` | APK/test APK build pass; **92 JVM tests**, zero failures/errors/skips; lint **0 errors / 63 warnings** |
| `python scripts/run_device_checks.py --serial emulator-5556 --adb <installed-adb> --grant-notifications --output docs/qa/command-v08-emulator-checks.json` | **21 Android tests pass**, **110.16 seconds**, on the final installed APK |
| `python scripts/verify_apk.py <apk>` | Both native architectures and ELF 16-KiB alignment pass |
| `zipalign -c -P 16 4 <apk>` / `apksigner verify <apk>` | Pass |

Java/SDK/NDK: Android Studio1 JBR, installed Android SDK, pinned NDK r28c. Rust toolchain +1.96.0 GNU and installed offline Cargo/Rustup cache. Direct ADB instrumentation was used; Gradle UTP execution is not claimed.

New Android tests exercise real JNI interpretation/presentation of the exact sentence, three independent Android stores through withdrawal/code replacement/restart/outcome, actual active/history visibility, and actual navigation to Command with empty-input validation and a signed response reflected on Hub. JVM tests cover third-party spoofed stand-downs, reordered withdrawals/replacements, local-trust versus signature-only claims, sequence equivocation, unchanged volunteer assignments, advisory framing and source-preserving XML export.

Initial failures were corrected openly: an existing negation regression caught a pronoun-continuation issue during clause splitting; the first Command UI test incorrectly cleared its prerequisite Hub task; a subsequent emulator reset removed the notification permission needed by the existing sound/redaction test. The final run follows real tab navigation and explicitly grants notification permission on the selected disposable test emulator. No physical phone data was cleared and no test failures are relabeled as passes.

## Artifact

- Stable local file: `emergency-network-integration/artifacts/EmergencyNetwork-command-relief-0.8.0-debug.apk`.
- Debug application ID: `org.emergencynetwork.app.integrated`.
- Version: **0.8.0-command-relief**, code **8**.
- Size: **10,421,629 bytes**.
- SHA-256: `52c5f557dd9938ad12fd6ac5ae9cd9581b92df2727b919c00c1bfb9396001b5b`.
- Upgrade all phones over the existing app; do not uninstall/clear user data. Both ABI builds are packaged. Physical radio testing remains separate.

Machine-readable [verification](command-v08-verification.json), [actual Android output](command-v08-emulator-checks.json), [owner clause result](owner-clause-analysis.json), [language development-corpus results](language-evaluation-report.json), and [setup/phone guide](../COMMAND-AND-RELIEF.md).

## Limits

Local key approval is not government accreditation, and the parser is a finite clause/context engine, not universal or zero-shot semantic understanding. The repository language regression corpus has macro-F1 around 0.95 and zero false affirmative capabilities on its 30 safety examples; it is not an independent held-out certification. Unknown clauses are retained and require human clarification. Confirmation flags intentionally become more conservative when an unrecognized clause is present.

Three-phone physical radio delivery, phone PIN/biometric success, audible speaker behavior, sustained battery/memory budgets, formal CAP validation and actual NDMA ingestion remain unverified. The existing bounded journal retains resolved events and can still reach capacity. Protected backgrounding intentionally stops sharing. No complete security or zero-bug guarantee is claimed.
