# Hub, radar and reciprocal reviews (0.15)

Update every phone without uninstalling or clearing data.

## Map and Radar (0.27)

Open **Map → Show streets** to browse OpenStreetMap. **Locate this phone** requests a GPS or network fix. Shared devices appear with numbered markers and accuracy circles. If the street layer cannot load, the offline map retains the available pins.

Open **Radar** to see every directly connected Emergency Network device, including Bluetooth and local Wi-Fi links. A phone using both transports appears once. Bluetooth scan discoveries appear in a separate section. The radar diagram shows connections. Its dot positions are schematic.

## Live Bluetooth map

On both phones open Hub → Map. Pair the phones, then choose **Invite to live sharing** on one. On the other, choose **Review invitation** and **Agree and share**. Each phone needs Android location permission and an enabled location provider. An unanswered invitation expires after one minute.

Both positions update on the in-app map as the phones obtain fixes, typically requested every four seconds. The circles show each provider's reported horizontal accuracy. Live fixes older than 30 seconds disappear. **Show streets** enables an optional interactive street layer that requests map tiles for the viewed area. The offline map exchanges coordinates directly, including with mobile data and Wi-Fi off.

Live sharing continues with the screen off under a location foreground service. **Stop live sharing** on either phone or **Stop** in its notification ends the round and clears its positions. Losing the Bluetooth link ends the round. Reconnecting or restarting the app requires fresh consent. Each directly connected Bluetooth phone can agree separately and appear on the same live map. Stopping on one peer’s card removes that peer. **Stop all** in the notification ends every local session.

For a two-phone check, walk with both maps open, compare both numbered markers, then turn off one screen and check the other phone still updates. Stop from the notification, reconnect Bluetooth, and verify neither phone resumes sharing automatically. Repeat with an invitation declined and with internet disabled.

The signed Bluetooth hello advertises live-map support in an eight-byte nonce prefix with 24 fresh random bytes. Readiness and journal framing remain compatible with earlier phones. Only mutually capable links exchange invite, accept, stop, and fix frames (−2 through −5) with a fresh 128-bit round identifier. An active round and matching identifier are required for every live fix. No coordinates are added to the journal or forwarded. Version 0.24 phones can still exchange one-time pins.

## Hub and one-time pins (0.24)

The Hub opens on Requests. **Pair a nearby phone** opens the Bluetooth connection controls. Open Census for casualty assessments. Open Map for geographic pins, or expand **Device scan & casualty radar** there for discovery hints and the schematic tag display.

To try the map on two phones:

1. Open the Hub on both devices. In the pairing controls, choose **Make this phone visible** on one and **Find nearby phones** on the other. Complete Android pairing, compare the device keys and approve group sharing.
2. Open **Map**. A connected phone appears by name even before it shares a position. **Locate this phone** requests a foreground fix and plots it locally.
3. On one phone, choose **Share my pin once** on the intended recipient's card. Review the coordinates and accuracy, then confirm. On the other phone check the numbered pin, coordinate pair, age and uncertainty. Deny location permission or cancel confirmation to exercise the no-share path.
4. Pins age out after two minutes from the fix, or disappear when the direct connection closes. In the current app use **Show streets** for the in-app street layer. The built-in north-up coordinate map works offline.

The Bluetooth readiness byte is 0 for decline, 1 for approval and 2 for approval with map-pin support. Existing Boolean readers accept 2 as approval. Only two map-capable endpoints use the optional direct frame (signed 32-bit size marker −1, three big-endian doubles for latitude, longitude and horizontal accuracy in metres, then a 32-bit fix age in milliseconds). Pins bypass journal storage, Wi-Fi and mesh forwarding. A receiver attributes the fix to the approved socket and ages it using its own monotonic clock. It cannot establish the truth of the phone's claimed location.

The following sections describe the earlier 0.15 interface.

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
