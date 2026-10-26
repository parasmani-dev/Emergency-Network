# Wi-Fi sharing and in-person verification (0.12.0)

Current 0.13 lifecycle, optional community Wi-Fi and official handoff updates: [RELIEF-HANDOFF-V013.md](RELIEF-HANDOFF-V013.md). Background Bluetooth now uses a foreground service; the older foreground-only Bluetooth limitation below is superseded. Wi-Fi still stops when Hub is destroyed.

The main navigation is now **Hub / Hazards / Command**. The Local only activity/tab and all QR generation/import code, UI and QR dependency are removed. Existing signed shared history, identities, profiles and casualty tags are retained. Old private prototype journal data is left untouched on disk; its testing screen is no longer available.

## Two different confirmations

- **Connecting phones:** no connection code or QR. On first use, each phone explicitly chooses **Allow & remember** to share its group's history. Previously approved device keys are remembered. A device key is not proof of a person or medical qualifications; compare full fingerprints in person if identity matters. First-use trust is explicit local approval (TOFU).
- **Verifying helper arrival:** the existing reporter's private arrival code remains. A selected helper must enter it at the location, and the reporter then confirms seeing the helper. Neither network approval nor a storage receipt establishes arrival, care or resolution.

## Wi-Fi transport

Wi-Fi sharing uses local TCP on the same Wi-Fi network, or a phone hotspot. No internet access, cloud server or remote API is required. This is shared-network/hotspot operation, not Wi-Fi Direct or an ad-hoc IP mesh. A hotspot can form the shared network when no router is available.

**Connect over Wi-Fi** provides:

- Start sharing and discover other app phones with Android NSD.
- Create an Android **local-only hotspot** and display its OS-generated SSID/password locally. The network password is normal Android Wi-Fi access, not an app connection or verification code.
- Open Android Wi-Fi settings to join the same network.
- Manual local IPv4/port fallback when a vendor/router blocks discovery.
- Connected device names/fingerprints and actual per-link sent/received counters.
- Disconnect, stop sharing/hotspot and forget Wi-Fi approvals while retaining history.

NSD advertisements are untrusted discovery hints. TLS uses dedicated Android Keystore transport keys on both ends. The existing report-signing identity remains unchanged; its fresh signed link proof includes both ordered TLS certificate keys as channel binding, and the existing session-bound readiness exchange must complete before any journal frames are written. Unknown devices require the explicit approvals above. Trusted device keys are remembered only after readiness.

Wi-Fi records are encrypted per direct TLS connection. This is **not end-to-end encryption across relays**: approved relay/group devices can read reports. Self-signed transport certificates are bound to locally approved report-signing identities, not publicly certified identities. No code comparison or government/medical accreditation is implied.

Only local/private/link-local destination addresses are accepted; manual input cannot become a website or public internet endpoint. The Android `INTERNET` permission is needed for local sockets, not evidence of a cloud dependency. NSD exposes service presence and a source-key prefix, not patient records or hotspot credentials.

Limits: 4 direct Wi-Fi peers, 4 simultaneous candidates, 64 queued frames/link, 4,096 bytes/event, 640 inbound frames/minute/link, 32 handshake attempts/minute/session and 8 per source address. The TLS key permits prehashed ECDSA signing required by Android Conscrypt; the report key retains its original digest restrictions. TLS/key proof reads time out; approval waits at most 60 seconds; socket work has a total deadline; stalled links close. A new socket receives the bounded durable snapshot, so reconnect does not rely on a previous socket's send cache. Transports can bridge at the existing signed journal; duplicate events remain idempotent.

## Test on two phones

1. Install the provided **0.12.0** APK on both as an update. Do not uninstall or clear storage. Keep both apps open. For this test, turn Bluetooth off so it cannot hide a Wi-Fi delivery failure; turn mobile data off too.
2. Connect both phones to the same Wi-Fi router, even if it has no internet. Alternatively, on A use **Connect over Wi-Fi → Create offline hotspot**. On B join the displayed network through Android Wi-Fi settings using its Wi-Fi password, then return to the app. If Android says “no internet,” choose to stay connected.
3. On both phones choose **Connect over Wi-Fi → Start Wi-Fi sharing / find phones**. On one phone tap the other discovered phone. Choose **Allow & remember** on each first-use prompt. There is no app connection code.
4. If discovery shows nothing, on A expand **Host address & more options** and read its local Wi-Fi IPv4 address and port. On B choose **Connect by host address** and enter those values. Router AP/client isolation, guest Wi-Fi separation or VPNs can prevent direct communication.
5. On A create a fictional Hub report. Confirm B shows the same text and report ID, and A later shows B's signed storage receipt. Also send a second report from B to A. A successful connect indicator alone is insufficient evidence of delivery.
6. On B volunteer with a fictional capability and reason. On A select that volunteer. A's assignment shows its private arrival code. On B try a wrong code: arrival must be rejected. Enter A's correct code in person: B claims arrival, and A must separately confirm seeing B. The code is shared by the reporter, not obtained from a QR.
7. Record helping on B, then reporter outcome on A. The request should leave the active feed and remain in resolved history on both. Alternatively B can withdraw and reopen the need before resolution.
8. Disconnect Wi-Fi. Save another fictional Hub report, reconnect the phones and tap the discovered peer again. Previously approved keys should reconnect without a code or repeat approval. Confirm the queued report arrives once. Use **Forget approved Wi-Fi devices** to test that first-use approval is required again.
9. Optional third phone: connect A–B and B–C; confirm A's report reaches C once and its receipt returns. A mixed Bluetooth/Wi-Fi relay is a separate physical test. The emulator evidence alone does not establish physical multi-phone radio behavior.

The app-created hotspot may require Nearby Wi-Fi permission on Android 13+, or location permission/services on older Android. If a vendor rejects hotspot creation, use an existing router or Android's system hotspot. Protected app backgrounding stops sharing; after returning from system settings, unlock and restart sharing. No persistent foreground radio service or guaranteed background operation is provided.

Official API references: [Android NSD](https://developer.android.com/develop/connectivity/wifi/use-nsd) and [local-only hotspots](https://developer.android.com/develop/connectivity/wifi/localonlyhotspot). Physical hotspot/discovery, range and OEM compatibility must be checked on the target phones. No hardware success or zero-bugs claim is implied by compilation or loopback TLS tests.

Android TLS key compatibility reference: [Conscrypt delegated ECDSA signing uses NONEwithECDSA](https://android.googlesource.com/platform/prebuilts/fullsdk/sources/+/refs/heads/androidx-constraintlayout-release/android-35/com/android/org/conscrypt/CryptoUpcalls.java). Existing report keys are not regenerated or broadened.
