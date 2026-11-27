package org.emergencynetwork.app.radar

import android.Manifest
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.FrameLayout
import android.view.View
import org.emergencynetwork.app.peer.LivePhase
import org.emergencynetwork.app.peer.LiveLocationService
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
    private val mapHost = FrameLayout(activity)
    private var streets: StreetMapView? = null
    private val preferences = activity.getSharedPreferences("map_display", android.content.Context.MODE_PRIVATE)
    private var streetEnabled = preferences.getBoolean("streets", false)
    private lateinit var layers: android.widget.Button
    private var liveIntent: MapPeer? = null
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
    private val fixLabels = mutableMapOf<String, Pair<android.widget.TextView, android.widget.TextView>>()
    private var ownLabel: android.widget.TextView? = null
    private fun active() = visible && !activity.isFinishing && !activity.isDestroyed &&
        (!LocalAccess.required(activity) || LocalAccess.unlocked)
    private val permission = activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val live = liveIntent
        liveIntent = null
        if (active() && permitted() && live != null) beginLive(live)
        else if (active() && pending && permitted()) getFix()
        else { pending = false; recipient = null; status.text = t("Allow location access to share your position.", "अपना स्थान साझा करने के लिए अनुमति दें।") }
    }
    private val tick = object : Runnable {
        override fun run() {
            if (!visible) return
            if (active()) refresh()
            main.postDelayed(this, 1000)
        }
    }

    init {
        NetworkUi.sectionHeader(activity, view, t("Live map", "लाइव नक्शा"))
        NetworkUi.bodyText(activity, view, t("Invite a connected phone to see both positions as you move. Circles show reported accuracy.",
            "चलते समय दोनों के स्थान देखने के लिए जुड़े फ़ोन को आमंत्रित करें। घेरा बताई गई सटीकता दिखाता है।"))
        mapHost.addView(chart)
        view.addView(mapHost, android.widget.LinearLayout.LayoutParams(-1, NetworkUi.dp(activity, 270)))
        layers = NetworkUi.button(activity, view, t("Show streets", "सड़कें दिखाएँ")) {
            if (streetEnabled) setStreets(false)
            else chooseLayers()
        }
        NetworkUi.button(activity, view, t("Locate this phone", "इस फ़ोन का स्थान देखें")) { request(null) }
        view.addView(status)
        view.addView(rows)
    }

    private var layerPrompt: AlertDialog? = null

    private fun chooseLayers() {
        if (!active() || layerPrompt?.isShowing == true) return
        layerPrompt = AlertDialog.Builder(activity)
            .setTitle(t("Show the street map?", "सड़क का नक्शा दिखाएँ?"))
            .setMessage(t("Browse streets and landmarks, with every available shared phone location marked. OpenStreetMap receives tile requests for the area you view. You can change layers at any time.",
                "सड़कें, प्रमुख स्थान और साझा किए गए फ़ोन के स्थान देखें। दिख रहे क्षेत्र की टाइलें OpenStreetMap से आएँगी। नक्शे का प्रकार कभी भी बदल सकते हैं।"))
            .setPositiveButton(t("Show streets", "सड़कें दिखाएँ")) { _, _ -> if (active()) setStreets(true) }
            .setNegativeButton(t("Use offline map", "ऑफलाइन नक्शा देखें")) { _, _ -> if (active()) setStreets(false) }
            .setOnDismissListener { layerPrompt = null }
            .show()
    }

    fun setVisible(show: Boolean) {
        visible = show
        main.removeCallbacks(tick)
        if (show) {
            if (streetEnabled) setStreets(true)
            else if (!preferences.contains("streets")) chooseLayers()
            rendered = null
            tick.run()
        } else {
            layerPrompt?.dismiss()
            releaseStreets(); liveIntent = null
            location.cancel(); confirm?.dismiss(); confirm = null; pending = false; recipient = null
            own = null; rendered = null; fixLabels.clear(); ownLabel = null; chart.markers = emptyList(); rows.removeAllViews(); status.text = ""
        }
    }

    private fun permitted() = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { activity.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun request(peer: MapPeer?) {
        if (!active() || pending || liveIntent != null) return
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

    private fun releaseStreets() {
        streets?.let { mapHost.removeView(it); it.stopLoading(); it.destroy() }
        streets = null
        chart.visibility = View.VISIBLE
    }

    private fun setStreets(enable: Boolean) {
        streetEnabled = enable
        if (!preferences.contains("streets") || preferences.getBoolean("streets", false) != enable) preferences.edit().putBoolean("streets", enable).apply()
        layers.text = if (enable) t("Use offline map", "ऑफलाइन नक्शा देखें") else t("Show streets", "सड़कें दिखाएँ")
        if (!enable) { releaseStreets(); return }
        if (streets == null) {
            chart.visibility = View.GONE
            streets = StreetMapView(activity).also { mapHost.addView(it); it.update(chart.markers) }
        }
    }

    private fun askLive(peer: MapPeer) {
        if (!active() || pending || liveIntent != null) return
        val accept = peer.live?.phase == LivePhase.INCOMING
        confirm = AlertDialog.Builder(activity).setTitle(name(peer.actor))
            .setMessage(t("Once you both agree, your phones exchange locations as you move, including with the screen off. Either person can stop. Disconnecting ends this session.",
                "दोनों की सहमति के बाद चलते समय स्थान साझा होंगे, स्क्रीन बंद होने पर भी। कोई भी बंद कर सकता है। कनेक्शन टूटने पर साझाकरण समाप्त होगा।"))
            .setNegativeButton(t("Cancel","रद्द"),null)
            .setPositiveButton(if (accept) t("Agree and share","सहमत और साझा करें") else t("Send invitation","आमंत्रण भेजें")) { _, _ ->
                if (active() && permitted()) beginLive(peer)
                else if (active()) {
                    liveIntent = peer
                    permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }
            }.show()
    }

    private fun beginLive(peer: MapPeer) {
        val current = MeshRuntime.bluetooth?.mapPeers()?.firstOrNull { it.sessionId == peer.sessionId }
        if (current?.live == null || current.live.phase != peer.live?.phase || current.live.round != peer.live.round) {
            status.text = t("The invitation or connection changed. Try again.", "आमंत्रण या कनेक्शन बदल गया। फिर प्रयास करें।")
            return
        }
        runCatching { LiveLocationService.agree(activity, current) }.onFailure {
            status.text = t("Could not start sharing. Check Android location settings.", "साझाकरण शुरू नहीं हुआ। एंड्रॉइड स्थान सेटिंग देखें।")
        }
    }

    private fun ageText(pin: MapPin, now: Long): String {
        val seconds = ((now - pin.fixedAtMs) / 1000).coerceAtLeast(0)
        return t("Shared fix · ${seconds}s ago", "साझा स्थान · ${seconds} सेकंड पहले")
    }

    private fun refresh() {
        val now = SystemClock.elapsedRealtime()
        val peers = MeshRuntime.bluetooth?.mapPeers().orEmpty()
        val local = peers.firstNotNullOfOrNull { it.live?.own } ?: own?.takeIf { it.fresh(now) }
        if (own != null && local == null) {
            own = null
            if (!pending) status.text = t("Your pin expired.", "आपके पिन का समय समाप्त हो गया।")
        }
        val names = peers.map { name(it.actor) }
        val pins = peers.map { if (it.live?.phase == LivePhase.ACTIVE) it.live.remote else it.pin }
        val markers = buildList {
            if (local != null) add(MapMarker("•", local, true))
            pins.forEachIndexed { index, pin -> if (pin != null) add(MapMarker((index + 1).toString(), pin, false, names[index])) }
        }
        if (chart.markers != markers) { chart.markers = markers; streets?.update(markers) }
        val state = listOf(local != null, peers.map { it.copy(pin = null, live = it.live?.copy(own = null, remote = null)) },
            names, pins.map { it != null })
        if (state == rendered) {
            if (local != null) ownLabel?.text = t("You · ", "आप · ") + details(local)
            peers.forEachIndexed { i, peer ->
                val pin = pins[i]
                if (pin != null) fixLabels[peer.sessionId]?.let { (coords, age) ->
                    coords.text = details(pin); age.text = ageText(pin, now)
                }
            }
            return
        }
        fixLabels.clear()
        rendered = state
        rows.removeAllViews()
        ownLabel = local?.let { NetworkUi.metaText(activity, rows, t("You · ", "आप · ") + details(it)) }
        NetworkUi.sectionHeader(activity, rows, t("Connected phones", "जुड़े हुए फ़ोन") + " · ${peers.size}")
        if (peers.isEmpty()) {
            NetworkUi.bodyText(activity, rows, t("Pair a phone to invite them to live sharing.", "फ़ोन पेयर करें और उनसे पिन साझा करने को कहें।"))
            NetworkUi.button(activity, rows, t("Pair a phone", "फ़ोन पेयर करें"), true, connect)
        }
        peers.forEachIndexed { index, peer ->
            val card = NetworkUi.card(activity, rows)
            val live = peer.live
            val pin = pins[index]
            NetworkUi.cardTitle(activity, card, "${index + 1}   ${names[index]}")
            if (pin != null) {
                fixLabels[peer.sessionId] = NetworkUi.bodyText(activity, card, details(pin)) to
                    NetworkUi.metaText(activity, card, ageText(pin, now))

            } else if (live == null) NetworkUi.metaText(activity, card, if (peer.supportsPins) t("Awaiting a shared pin", "साझा पिन की प्रतीक्षा है")
                else t("Update the other phone to share map pins.", "पिन साझा करने के लिए दूसरे फ़ोन पर ऐप अपडेट करें।"))
            if (live != null) {
                val occupied = peers.any { it.sessionId != peer.sessionId && it.live?.phase in listOf(LivePhase.WAITING, LivePhase.ACTIVE) }
                when (live.phase) {
                    LivePhase.IDLE -> if (!occupied) NetworkUi.button(activity, card, t("Invite to live sharing","लाइव साझाकरण का आमंत्रण दें"), true) { askLive(peer) }
                    LivePhase.INCOMING -> {
                        NetworkUi.bodyText(activity, card, t("Wants to share live locations", "लाइव स्थान साझा करना चाहते हैं"))
                        if (!occupied) NetworkUi.button(activity, card, t("Review invitation","आमंत्रण देखें"), true) { askLive(peer) }
                    }
                    LivePhase.WAITING -> NetworkUi.bodyText(activity, card, t("Waiting for their agreement…","उनकी सहमति की प्रतीक्षा…"))
                    LivePhase.ACTIVE -> NetworkUi.bodyText(activity, card, if (live.remote == null) t("Live · awaiting a fresh location","लाइव · नए स्थान की प्रतीक्षा")
                        else t("Live sharing is on","लाइव साझाकरण चालू है"))
                }
                if (live.round != null) {
                    val stop = when (live.phase) {
                        LivePhase.INCOMING -> t("Decline","अस्वीकार करें")
                        LivePhase.WAITING -> t("Cancel invitation","आमंत्रण रद्द करें")
                        else -> t("Stop live sharing","लाइव साझाकरण बंद करें")
                    }
                    NetworkUi.button(activity, card, stop) { MeshRuntime.bluetooth?.stopLive(peer.sessionId, live.round); refresh() }
                }
            }
            if (peer.supportsPins && (live == null || live.phase == LivePhase.IDLE)) NetworkUi.button(activity, card, t("Share my pin once", "मेरा पिन एक बार साझा करें")) { request(peer) }
        }

    }
}
