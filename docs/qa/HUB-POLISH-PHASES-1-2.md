# Hub polish — phases 1 and 2 only

Upstream checked: `216d2b9` (full SHA in JSON evidence). Local Antigravity UI/integration commit `438254c3b164fb806a3eca1df9b5a64192025132` was merged into a separate worktree at `.local/hub-polish`. The original Antigravity working folder and its uncommitted edits were preserved. No GitHub writes.

## Architecture reviewed

Android uses Kotlin Activities with native programmatic LinearLayouts/ScrollViews, MaterialButton and BottomSheetDialog, plus XML/view binding for Local Only. Shared styling/navigation lives in NetworkUi; PeerActivity presents the Hub; TriagePanel presents native census results. MeshRuntime/MeshSharingService own the existing background Bluetooth session, WifiConnections owns Wi-Fi UI, and report policy/parsing remain existing Kotlin/Rust functionality. Navigation continues to use the existing four Activities and intent flags.

## Implemented

The supplied red/amber/beige palette, 18dp cards, a compact header without a fabricated network badge, readable platform typography, icon-and-label navigation, 48dp minimum shared actions, live transport status, collapsed Network & devices, existing official handoff access, a navigation-only Offer help shortcut, and named native casualty counters with adaptive rows. No dependencies or bundled fonts/bitmaps were added. Counters remain reported tags rather than verified people; Black remains provisional. Offer help opens the existing requests; volunteering still requires choosing a request and explicit consent.

A missing Typeface import and final class brace in the committed local integration were repaired in the isolated copy; these correspond to the uncommitted fixes already present in Antigravity's folder. Upstream cleanup had removed MainActivity; integrating the existing UI branch restores the existing Local Only screen required by the brief. No rewrite of that screen was performed in this round.

## Deferred for owner review

Phase 3 Local Only/Hazards/report-card redesign and Phase 4 Command/secondary-screen redesign have not been started. They retain the integrated branch implementation and inherit shared tokens/navigation only. No transport, permission, security, parser, domain, persistence or native source changes were made in this round.

## Evidence

See hub-polish-review.json for exact revisions, build/test results, artifact size/hash and remaining limits. Debug preview installs separately as org.emergencynetwork.app.preview. No performance or universal accessibility guarantee; no new physical-radio or low-end-device benchmark.

During final checks, upstream advanced to `d366c190cde3a32f9f929b827c175ec65eec730e`. Its clause-first display, original-message disclosure, demo sentences, explicit local advisory activation, and simplified hazard screen were integrated while retaining local Hub/navigation presentation. These secondary changes originate upstream, not a new Phase 3/4 redesign. No Rust parser/domain changes were made. The existing direct peer summary was removed upstream; connection/approval controls remain under Network & devices.

Final visual adjustment: the named casualty statistic cards and existing assessment controls live inside a collapsed Casualty tracking section, so Shared Reports stays ahead of specialist details. The expansion state of nested clinical details is retained across render updates. Phone tests explicitly open the section and verify counters and wizard access.

## Owner follow-up: compact screens (0.24.0)

The owner subsequently authorized report typography, smaller controls, two-column casualty cards, a compact Local Only urgency dropdown and Hazards presentation. These requested changes extend beyond the initial Phase 1/2 scope. Existing urgency enum mapping/default HIGH, storage, consent, transport, hazard publication and uncertainty semantics remain. The new local-only UI test verifies that selecting Critical persists Critical without appending to the mesh journal. No fabricated live counts, states or incidents are seeded by production code. Existing upstream demo inputs and isolated synthetic test fixtures remain.

Final verification: build, 116 JVM tests, zero lint errors (84 warnings), APK signature and 16-KiB alignment passed. Initial combined phone run had 10/12 passes; hazard test passed with direct invocation of its existing visible button and casualty test passed after making its explicit training-checkbox test action deterministic. All twelve selected cases passed across runs. This does not establish physical-radio or low-end performance.
