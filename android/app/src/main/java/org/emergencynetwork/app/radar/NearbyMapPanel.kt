package org.emergencynetwork.app.radar

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import org.emergencynetwork.app.hazards.FixSource
import org.emergencynetwork.app.hazards.ForegroundLocation
import org.emergencynetwork.app.peer.MapPeer
import org.emergencynetwork.app.peer.MapPin
import org.emergencynetwork.app.peer.MeshRuntime
import org.emergencynetwork.app.profile.LocalAccess
import org.emergencynetwork.app.profile.LocalAccessActivity
import org.emergencynetwork.app.ui.NetworkUi
import java.util.Locale

class NearbyMapPanel(private val activity: LocalAccessActivity, private val name: (String) -> String,
                     private val connect: () -> Unit) {
    private fun t(en: String, hi: String) = NetworkUi.words(activity, en, hi)
    val view = NetworkUi.column(activity)
    private val chart = CoordinateMap(activity)
    private val rows = NetworkUi.column(activity)
    private val status = NetworkUi.text(activity, "", 14f)
    private val location = ForegroundLocation(activity)
    private val main = Handler(Looper.getMainLooper())
    private var visible = false
    private var own: MapPin? = null
    private var recipient: MapPeer? = null
    private var pending = false
    private var confirm: AlertDialog? = null
    private var rendered: List<Any>? = null
    private val ageLabels = mutableMapOf<MapPin, MutableList<android.widget.TextView>>()
    private fun active() = visible && !activity.isFinishing && !activity.isDestroyed &&
        (!LocalAccess.required(activity) || LocalAccess.unlocked)
    private val permission = activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (active() && pending && permitted()) getFix()
        else { pending = false; recipient = null; status.text = t("Location access is needed to place your pin.", "अपना पिन लगाने के लिए स्थान की अनुमति दें।") }
    }
    private val tick = object : Runnable {
        override fun run() {
            if (!visible) return
            if (active()) refresh()
            main.postDelayed(this, 1000)
        }
    }

    init {
        NetworkUi.sectionHeader(activity, view, t("Nearby map", "आस-पास का नक्शा"))
        NetworkUi.bodyText(activity, view, t("Pins show one shared fix for up to two minutes. Shading shows the phone’s reported accuracy.",
            "पिन एक बार साझा किया स्थान दो मिनट तक दिखाते हैं। छायांकित घेरा फ़ोन की बताई सटीकता है।"))
        view.addView(chart, android.widget.LinearLayout.LayoutParams(-1, NetworkUi.dp(activity, 228)))
        NetworkUi.button(activity, view, t("Locate this phone", "इस फ़ोन का स्थान देखें")) { request(null) }
        view.addView(status)
        view.addView(rows)
    }

    fun setVisible(show: Boolean) {
        visible = show
        main.removeCallbacks(tick)
        if (show) { rendered = null; tick.run() } else {
            location.cancel(); confirm?.dismiss(); confirm = null; pending = false; recipient = null
            own = null; rendered = null; ageLabels.clear(); chart.markers = emptyList(); rows.removeAllViews(); status.text = ""
        }
    }

    private fun permitted() = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { activity.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun request(peer: MapPeer?) {
        if (!active() || pending) return
        recipient = peer
        pending = true
        if (permitted()) getFix() else permission.launch(arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    private fun getFix() {
        status.text = t("Getting a location fix…", "स्थान प्राप्त हो रहा है…")
        location.request { fix, _ ->
            pending = false
            val peer = recipient
            recipient = null
            if (!active()) return@request
            val pin = if (fix?.latitude != null && fix.longitude != null && fix.uncertaintyM != null &&
                fix.localElapsedMs != null && fix.source in setOf(FixSource.GPS, FixSource.NETWORK))
                MapPin(fix.latitude, fix.longitude, fix.uncertaintyM, fix.localElapsedMs) else null
            if (pin == null || !pin.fresh(SystemClock.elapsedRealtime())) {
                status.text = t("No fresh device location. Check Location in Android settings and try again.",
                    "नया स्थान नहीं मिला। एंड्रॉइड में स्थान चालू करके फिर कोशिश करें।")
                return@request
            }
            own = pin
            status.text = t("Your pin is visible on this phone.", "आपका पिन इस फ़ोन पर दिखाई दे रहा है।")
            refresh()
            if (peer != null) confirm = AlertDialog.Builder(activity)
                .setTitle(t("Share once with ", "एक बार साझा करें · ") + name(peer.actor))
                .setMessage(details(pin) + "\n\n" + t("Send these coordinates to this phone over Bluetooth?",
                    "ये निर्देशांक ब्लूटूथ से इस फ़ोन को भेजें?"))
                .setNegativeButton(t("Cancel","रद्द"), null)
                .setPositiveButton(t("Share pin","पिन साझा करें")) { _, _ ->
                    val queued = active() && MeshRuntime.bluetooth?.sharePin(peer.sessionId, pin) == true
                    status.text = if (queued) t("Pin queued for the selected phone.", "चुने गए फ़ोन के लिए पिन भेजने की कतार में है।")
                        else t("The link or pin expired. Reconnect and try again.", "कनेक्शन या पिन समाप्त हो गया। फिर प्रयास करें।")
                }.show()
        }
    }

    private fun details(pin: MapPin) = String.format(Locale.US, "%.5f, %.5f  ·  ±%.0f m", pin.latitude, pin.longitude, pin.accuracy)

    private fun openMap(pin: MapPin) {
        if (!active() || !pin.fresh(SystemClock.elapsedRealtime())) return
        val coords = "${pin.latitude},${pin.longitude}"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:$coords?q=$coords"))
        try { activity.startActivity(intent) }
        catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(activity, t("No map app installed.", "कोई नक्शा ऐप उपलब्ध नहीं है।"), Toast.LENGTH_LONG).show()
        }
    }

    private fun ageText(pin: MapPin, now: Long): String {
        val seconds = ((now - pin.fixedAtMs) / 1000).coerceAtLeast(0)
        return t("Shared fix · ${seconds}s ago", "साझा स्थान · ${seconds} सेकंड पहले")
    }

    private fun refresh() {
        val now = SystemClock.elapsedRealtime()
        val local = own?.takeIf { it.fresh(now) }
        if (own != null && local == null) {
            own = null
            if (!pending) status.text = t("Your pin expired.", "आपके पिन का समय समाप्त हो गया।")
        }
        val peers = MeshRuntime.bluetooth?.mapPeers().orEmpty()
        val names = peers.map { name(it.actor) }
        val state = listOf(local ?: false, peers, names)
        if (state == rendered) {
            for ((pin, labels) in ageLabels) labels.forEach { it.text = ageText(pin, now) }
            return
        }
        ageLabels.clear()
        rendered = state
        rows.removeAllViews()
        val markers = mutableListOf<MapMarker>()
        local?.let {
            markers += MapMarker("•", it, true)
            NetworkUi.metaText(activity, rows, t("You · ", "आप · ") + details(it))
        }
        NetworkUi.sectionHeader(activity, rows, t("Connected phones", "जुड़े हुए फ़ोन") + " · ${peers.size}")
        if (peers.isEmpty()) {
            NetworkUi.bodyText(activity, rows, t("Pair a phone, then ask them to share a pin.", "फ़ोन पेयर करें और उनसे पिन साझा करने को कहें।"))
            NetworkUi.button(activity, rows, t("Pair a phone", "फ़ोन पेयर करें"), true, connect)
        }
        peers.forEachIndexed { index, peer ->
            val card = NetworkUi.card(activity, rows)
            val pin = peer.pin
            NetworkUi.cardTitle(activity, card, "${index + 1}   ${names[index]}")
            if (pin != null) {
                markers += MapMarker((index + 1).toString(), pin, false)
                NetworkUi.bodyText(activity, card, details(pin))
                ageLabels.getOrPut(pin) { mutableListOf() }.add(NetworkUi.metaText(activity, card, ageText(pin, now)))
                NetworkUi.button(activity, card, t("Open pin in maps app", "नक्शा ऐप में पिन खोलें")) { openMap(pin) }
            } else NetworkUi.metaText(activity, card, if (peer.supportsPins) t("Awaiting a shared pin", "साझा पिन की प्रतीक्षा है")
                else t("Update the other phone to share map pins.", "पिन साझा करने के लिए दूसरे फ़ोन पर ऐप अपडेट करें।"))
            if (peer.supportsPins) NetworkUi.button(activity, card, t("Share my pin once", "मेरा पिन एक बार साझा करें")) { request(peer) }
        }
        chart.markers = markers
    }
}
