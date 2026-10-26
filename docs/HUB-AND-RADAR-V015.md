# Hub, radar and reciprocal reviews (0.15)

Update every phone without uninstalling or clearing data.

## Clean Hub

- The top **Connection settings** gear toggles the connection panel. Bluetooth pairing/sharing, optional camp Wi-Fi, stop/forget controls, profile/identity and alerts are inside it. Settings is an accessible 48dp button; app navigation is retained.
- **New casualty assessment** is a separate action above the Hub toggles. It opens the existing clinical wizard; it does not create a generic distress report. Clinical classification and unknown/pediatric protection remain in Rust.
- **Requests / Census / Radar** are mutually exclusive Hub sections. Requests is the default. Census owns the colour counts, filtering and anonymous casualty-tag details. Report tools, export, resolved history and reviews are grouped in a disclosure. The New report action is pinned only on Requests, freeing screen space on Census/Radar.

## Honest radar

Radar has **Devices / Casualty tags** modes. Dots have stable schematic positions; they do not encode GPS, direction, distance, proximity or safe travel. No sample/fake dots or casualty records are seeded. Empty data produces an empty radar.

**Devices:** Scan nearby devices starts Android Classic Bluetooth discovery after necessary runtime permissions and Bluetooth enable confirmation. Make the other phone discoverable (Settings → Bluetooth sharing → Make this phone visible). Discovery is user-initiated, limited to eight seconds and 32 discovered hints; navigating away, backgrounding or destroying Hub cancels a scan started by this panel. A scan can briefly slow ongoing Bluetooth sharing. Another app's pre-existing scan is not cancelled. Green dots represent authenticated connected Bluetooth links; amber dots are unverified Bluetooth discovery hints, which can include non-app devices such as headphones. Discovery never approves a peer, shares a journal or grants an authority role.

**Casualty tags:** dots represent actual accepted records from the signed shared journal/Rust census, coloured RED/YELLOW/GREEN/BLACK/UNASSESSED. BLACK is provisional clinical triage, not a death determination. Counts cover received shared history, including distant relays; they are not a count of physically nearby patients. Census conflict/orphan/deduplication policies remain unchanged. One physical person may be tagged independently by disconnected devices and require human reconciliation.

Expand Devices / tag details for per-record labels. An authenticated connected assessor's count is explicitly attributed to its signed records, not to patients at that device's physical position. A newly discovered device has **unknown** casualty information; it is never assigned zero casualties or medical credentials just because no data has been shared. Nothing in radar dispatches help automatically. Actual discovery/delivery range and RF accuracy require multiple physical phones.

## Two-way reviews

Both directions already have signed eligibility enforcement; this update makes them visible and tests both directions. After selected helper arrival, reporter confirmation, care and reporter resolution, the requester can **Review helper**, and the selected helper can **Review requester**. Open Requests → Report tools & resolved history → Reviews to give & my score to find pending eligible reviews without locating an archived report. My received reviews opens the full profile feedback.

Named profiles and received average/count appear on the Hub profile, reporter cards and selected-helper label. These are **interaction feedback scores**, not verified trust/identity, qualification or route-safety scores. They do not control eligibility for emergency help. One contribution per reviewing device across repeated interactions is counted; unrelated/self/premature/duplicate/forked reviews remain ineligible. Device keys are not independent verified people and coordinated manipulation remains possible. Reviews do not establish government or medical accreditation.

## Phone checks

1. Open Hub: Requests selected; connection controls hidden. Tap the gear, connect phones, close the panel. Background Bluetooth service behaviour remains as in 0.13.
2. Tap New casualty assessment, enter a fictional trained-adult assessment and sign. Open Census and verify the category/count. Reassess and check the count changes without duplicating the same tag.
3. Open Radar → Devices, make the other phone discoverable and tap Scan nearby devices. A visible radio device should appear as a hint, not a verified helper. Connect/approve it through Settings. Check the connected dot and details. Leave Radar mid-scan: scanning should stop. Some Android builds require system Location services for discovery. A scan does not guarantee detection of every nearby device.
4. Open Radar → Casualty tags. Counts/dots should reflect received records; updates from a connected phone should refresh them. Do not interpret dot positions as casualty locations.
5. Complete a fictional reporter/helper assistance flow. Each participant opens Reviews to give & my score, rates the other and syncs. Check both profile scores. A second review for the same interaction and a review before confirmed completion must be rejected.
