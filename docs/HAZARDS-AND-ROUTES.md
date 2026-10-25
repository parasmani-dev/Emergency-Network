# Shared hazards and uncertain-location path assessment

Version **0.4.0-hazard-assessment**, build 4. Update **every participating phone** to this version before sharing new hazard events. Earlier versions do not recognize the signed hazard extension and may disconnect instead of forwarding it. The package/signing identity and old journals are retained; no old local report is automatically shared.

## What it does

Open **Shared hazards and proposed paths** from the Bluetooth screen, or **Assess hazards for a proposed path** on a report. Keep the original Bluetooth screen/session alive while using the hazard screen. Hazards use the same actual signed, persisted, Bluetooth-forwarded peer history. The hazard screen never opens a competing journal writer.

- Share a flood, fire/smoke, debris, power-line, road-damage or other observation as **BLOCK** or **CAUTION**, with text/landmark, optional coordinates, uncertainty and affected radius.
- Explicitly state how many minutes ago the hazard was observed, or leave it unknown. This is separate from the age of a GPS fix. Observation times and reported accuracy are claims, not independent evidence.
- The original device can add an update. Original and updated zones both remain relevant; moving/reducing a later zone does not erase earlier danger.
- Anyone can add a clearance claim with an explanation. It remains a claim, even from the original reporter or several keys. It does not reopen a route or delete history.
- Compare two proposed polylines offline. These are user-entered candidate corridors, not generated road routes. There is no street map, road database, ETA, turn-by-turn navigation or certified safe-route outcome.

## GPS and privacy

GPS is optional and requested only after tapping for a fresh fix. Android may grant approximate location instead; the screen shows the source, claimed accuracy, age and mock status when available. The one-fix request times out after 20 seconds and is cancelled when leaving the screen. Permission denial, disabled providers and unavailable fixes never produce invented coordinates. Network-derived fixes may be unavailable offline; manual coordinates remain supported.

A local device fix uses its monotonic elapsed time for freshness, so wall-clock changes cannot refresh it. Remote timestamps are untrusted. Origins older than two minutes, with unknown/poor accuracy, or manual/mock/future-dated origins remain uncertain. Restoring a form after recreation does not restore a GPS trust claim; request a new fix.

Candidate paths and a requested GPS origin stay in memory on this phone; they are not automatically broadcast or archived. A GPS fix included in an explicitly submitted hazard is shared with the approved group, including relay phones that can read plaintext. The current app-private history is not encrypted at rest. Use fictional data for these research tests. No background location, Bluetooth scan, Internet permission or operational server is added.

## Enter proposed paths

Each line: `latitude,longitude,uncertainty_metres`. Use `?` for unknown uncertainty. Supply 2–16 actual proposed waypoints, at most 5 km per segment and 20 km total. Add bends; a straight line through buildings or water is not a road. Two candidates must share start/destination within 5 metres to compare them. A fresh device fix can replace the first point of A; copy the same origin into B if comparing paths. Editing either path invalidates its previous result.

The engine checks the **whole short great-circle segment**, not only its midpoint. Each reported zone is expanded by its radius, location uncertainty, the larger endpoint uncertainty, a 30 m proposed corridor and a numeric/spherical-model margin (5 m plus 1% of segment length). This margin is an engineering policy, not a physical safety guarantee or a measured GPS accuracy. Spoofed coordinates/accuracy can still be wrong. Unknown geometry cannot be excluded from risk.

| Result | Meaning |
| --- | --- |
| HOLD REPORTED HAZARD | An expanded reported BLOCK zone intersects a proposed segment; do not treat it as permission to enter |
| CAUTION REPORTED HAZARD | A CAUTION zone intersects; it is not clearance |
| LOCATION UNCERTAIN | Origin, hazard position/uncertainty/time or coverage is insufficient to exclude risk |
| NO KNOWN INTERSECTION | This candidate misses the received expanded zones under the supplied assumptions; road existence/passability and safety are still unknown |
| NO ROUTE | Input is missing or outside supported geometry limits; no path is invented |

Results include the affected segment, signed event/device reference, approximate distance, expanded radius, uncertainty and reason. New shared observations trigger reassessment; time is checked at least every 30 seconds while visible and immediately on return to the screen. Equipment/medical claims never override a BLOCK. Arrival/assignment histories are not automatically cancelled or rewritten. This assessment does not issue movement instructions or automatically bind a route to a dispatch.

## Two-phone fictional check

Install build 4 on A and B and connect using the existing paired Bluetooth workflow. Do not travel anywhere for this test.

1. A reports `TEST: water on proposed path`, latitude `0`, longitude `0.005`, uncertainty `20`, radius `50`, observed `0` minutes ago, FLOOD/BLOCK. B should receive the same signed observation after sync.
2. On each phone, enter A: `0,0,10` then `0,0.01,10` on separate lines. Assessment should HOLD REPORTED HAZARD, naming the segment/observation. Manual origin uncertainty is still explained.
3. Optional B path: `0,0,10` → `0.003,0,10` → `0.003,0.01,10` → `0,0.01,10`, each on its own line. It geometrically detours around the test zone, but its manual origin means LOCATION UNCERTAIN, never safe.
4. B submits a clearance claim. Both phones retain the original zone and A still holds.
5. A adds a new observation at a different coordinate. Both retain the original footprint; A still holds for the old reported zone.
6. Disconnect, add a hazard, reconnect: it should synchronize once. Restart the app, restart sharing, and verify stored hazard history remains. New hazard messaging over physical radios is an acceptance test to perform, not an emulator claim.
7. Try NaN, invalid latitude, zero/negative uncertainty, missing coordinates, an oversized route and denied location permission. Invalid input is refused or uncertainty is explicit; no safe route is invented.

## Protocol and future work

Signed `EN-PEER-1` hazard extension: HAZARD root, original-author HAZARD_UPDATE referencing the root, and HAZARD_CLEAR claim referencing the root. `detail` is bounded H1 numeric/source data: version; latitude; longitude; uncertainty; affected radius; claimed fix timestamp; source; claimed hazard-observation timestamp. Unknowns use `?`. Geometry never interprets note text as control data. Existing 4096-byte/event, 512-event, per-device/kind budgets apply, with at most 24 hazard roots. Existing arrival protection is preserved.

The old Rust synthetic-graph evaluator remains an isolated baseline. Its midpoint test, unverified boat bypass and clearance assumptions are **not used by this Android assessment**. Full verified clearance, trusted map import/route generation, hazard extent prediction, end-to-end privacy, measured field GPS/radio performance and complete dispatch-route integration remain future work. Never confuse a test or a small reported uncertainty with proof of physical safety.
