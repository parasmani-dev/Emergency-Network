# Native UI and the supplied design reference

The owner supplied `emergency-network-ui.html`. A source-preserving copy and SHA-256 manifest are stored here. It is a design reference, not app code. Its mock connections, generated signatures and fixed GPS coordinates are not implementation evidence. The browser blocked local-file rendering; the source was inspected, and the resulting native Android screens are checked separately. The app does not load its remote web fonts or depend on a WebView/network connection.

## Implemented presentation

* Three persistent destinations: Hub, Hazards and Local only. Existing native activities and real actions are retained. Returning to Hub uses the existing activity rather than intentionally starting a new sharing session.
* Amber accents, rounded cards, readable system fonts, contrasting daylight/night palettes, worded status labels, density-independent spacing and buttons at least 48dp tall. Device text-size settings remain respected.
* Hub: compact sharing status, one connection-management dialog, expandable identity/privacy, report count, compact incident cards, always-visible report action. Urgency is explicitly reporter-selected. Storage receipts remain distinct from human acceptance and rescue.
* Incident cards: original report, location uncertainty, lifecycle status, receipts, active concerns and applicable role actions remain visible. Parsing, signed history, route assessment, witness statements and flags sit behind Explain & more actions. Open incident disclosures survive feed updates during the activity lifetime.
* Hazards: persistent report action, collapsed path tools, optional second path behind a separate disclosure, compact observation cards, details/clearance actions behind expansion. Actual assessment output remains visible; no safe-route label is invented.
* Local-only: shared navigation/visual identity, explicit on-this-phone subtitle, original persisted form and local simulation labels. It is not silently converted into shared dispatch.
* Scrollable report dialog and larger touch areas. No fixed-height phone mockup, seeded incident feed or made-up peer counts are copied into the app.

## Feature parity and backlog

| Reference idea | Actual status / next acceptance gate |
| --- | --- |
| Report, volunteer, reporter assignment, private arrival code, reporter confirmation, help started, reporter outcome | Existing signed native workflow retained. Arrival is a statement and code exchange, not proof of physical position. |
| Evidence, negation explanation, signed history, flags/witness statements | Existing main functionality retained and reorganized. Parsing remains rule-based on this approved baseline. |
| Shared hazard observations/updates and conservative uncertain-GPS corridor assessment | Existing native functionality retained. Missing position remains unknown; clearance claims do not remove active zones. |
| Three-phone multi-hop, per-peer counters, reconnect countdown and robust synchronization | Antigravity feature under correction; **not merged/approved**. Track blockers in `docs/qa/59baf28-group-language-review.md`. Do not show simulated slots or connection success. |
| Beyond-keyword language understanding, semantic preview and clarification UI | Pending corrected/reviewed Antigravity implementation. Do not add a fake semantic label or duplicate its active files. Human clarification must preserve original signed data. |
| One-tap 120-second discoverability | Not implemented on approved main. Pairing still uses actual Android Bluetooth settings. Future work must use Android's explicit discoverability approval. |
| Route map/drawn corridor schematic | Not implemented. Future offline schematic must show uncertainty and distinguish coordinate geometry from verified streets/navigation. Never substitute fixed sample GPS coordinates. |
| In-app daylight/night and large-type toggles | System day/night and font scaling supported. Separate in-app overrides deferred; test persistence, contrast and Hindi clipping before adding them. |
| Bottom sheets for all forms | Native dialogs retained, with scrolling where needed. Consistent accessible sheets can be a later presentation refinement; preserve validation and lifecycle consent. |
| Partial outcome such as still needs support | Do not map this to the current resolved event. Requires a contract/policy extension and tests preventing premature closure. |
| Device role switcher, seeded emergencies, simulated ACK/conflict/engine-failure controls | Design-only controls; intentionally absent from normal app screens. Any future judge demo must clearly identify synthetic data and avoid mutating real history. |
| Real end-to-end relay privacy, verified medical credentials, trustworthy physical arrival or autonomous safe navigation | Not supplied by the HTML or this UI work. Remain unimplemented research requirements; no decorative trust/safety indicators. |

## Integration discipline

UI work is based on approved main, not the rejected group/language candidate. `NetworkUi.kt` is presentation only; Bluetooth transport, event validation, parser, storage and hazard assessment algorithms are unchanged. Reservation was posted in issue #3. Antigravity should preserve the UI shell while integrating fixes, use the actual group peer model only after review, and choose a version newer than code 5 / `0.5.0-clear-hub`.

## Review screens

Open Hub → Connect phones / manage sharing for pairing/start/connect/stop. Expand Device identity & privacy to compare keys. Create a fictional report; expand Explain & more actions for evidence and secondary actions. Open Hazards and expand Assess a proposed path; a second route is optional. Local only remains explicitly unshared. Inspect all three with device dark mode, Hindi and large system text.

Phone radio and Antigravity's pending semantic acceptance gates remain separate from UI checks. Passing a layout test cannot establish dispatch safety or real multi-hop delivery.
