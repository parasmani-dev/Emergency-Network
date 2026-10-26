package org.emergencynetwork.app.peer

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import com.google.android.material.button.MaterialButton
import org.emergencynetwork.app.profile.LocalAccessActivity
import org.emergencynetwork.app.R
import org.emergencynetwork.app.ui.NetworkUi
import org.emergencynetwork.app.ui.ReadableDialogBuilder
import org.emergencynetwork.app.profile.*
import org.emergencynetwork.app.nativecore.NativeCore
import org.emergencynetwork.app.hazards.HazardActivity
import org.emergencynetwork.app.hazards.HazardBridge
import java.util.concurrent.Executors

/** Foreground, user-approved sharing. Device evidence never implies a verified person. */
class PeerActivity : LocalAccessActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private var session: PeerSession? = null
    private var peers: BluetoothPeers? = null
    private var wifi: org.emergencynetwork.app.wifi.WifiPeers? = null
    private lateinit var wifiConnections: org.emergencynetwork.app.wifi.WifiConnections
    private lateinit var wifiStatus: TextView
    private lateinit var phoneConnections: PhoneConnections
    private lateinit var rememberedPhones: RememberedPhones
    private lateinit var list: LinearLayout
    private lateinit var connection: TextView
    private lateinit var identity: TextView
    private var working = false
    private val clauseSummaries = linkedMapOf<String, String>()
    private var showingProfile = false
    private lateinit var triage: org.emergencynetwork.app.triage.TriagePanel
    private var showResolved = false
    private lateinit var myName: TextView
    private lateinit var historyToggle: Button
    private val locked: () -> Unit = {
        if (LocalAccess.required(this)) {
            peers?.close()
            peers = null
            if (::wifiConnections.isInitialized) wifiConnections.stop()
            if (::connection.isInitialized) connection.text =
                t("App locked. Unlock and restart sharing to reconnect.", "ऐप लॉक है। अनलॉक करके साझाकरण फिर शुरू करें।")
        }
    }
    private lateinit var summary: TextView
    private lateinit var peersContainer: LinearLayout
    private val expandedReports = mutableSetOf<String>()
    private val renderHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var renderQueued = false
    private val renderPending = Runnable {
        renderQueued = false
        if (!isDestroyed) render()
    }

    private fun scheduleRender() {
        runOnUiThread {
            if (!isDestroyed && !renderQueued) {
                renderQueued = true
                renderHandler.postDelayed(renderPending, 80)
            }
        }
    }

    private fun t(en: String, hi: String) = if (resources.configuration.locales[0].language == "hi") hi else en
    private fun column() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(NetworkUi.dp(this@PeerActivity, 16), NetworkUi.dp(this@PeerActivity, 6), NetworkUi.dp(this@PeerActivity, 16), NetworkUi.dp(this@PeerActivity, 6))
    }
    private fun label(parent: LinearLayout, text: String, size: Float = 15f) = NetworkUi.text(this, text, size).also {
        it.setTextIsSelectable(true)
        parent.addView(it)
    }
    private fun button(parent: LinearLayout, text: String, action: () -> Unit) = NetworkUi.button(this, parent, text, action = action)
    private fun notice(message: String) { if (!isDestroyed) Toast.makeText(this, message, Toast.LENGTH_LONG).show() }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        wifiConnections = org.emergencynetwork.app.wifi.WifiConnections(this, { session }, { wifi }, { wifi = it }) {
            if (::wifiStatus.isInitialized) wifiStatus.text = wifiConnections.summary()
            if (session != null) runCatching {
                org.emergencynetwork.app.alerts.StageNotifications(this).linkCountChanged((peers?.count() ?: 0) + (wifi?.count() ?: 0))
            }
        }
        rememberedPhones = RememberedPhones(this)
        phoneConnections = PhoneConnections(
            this,
            { session?.profile() != null },
            { auto -> startSharing(auto) },
            { peers },
            {
                peers?.close()
                peers = null
                connection.text = t("Bluetooth sharing stopped. Reports are queued locally.", "ब्लूटूथ साझाकरण बंद। रिपोर्ट इस फ़ोन पर सुरक्षित हैं।")
            },
            { message -> if (::connection.isInitialized) connection.text = message },
            rememberedPhones
        )

        val scroll = ScrollView(this)
        val root = column()
        scroll.addView(root)

        LocalAccess.lockListeners.add(locked)

        // --- Connection / Mesh Card ---
        val networkCard = NetworkUi.card(this, root)
        val meshHeaderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, NetworkUi.dp(this@PeerActivity, 4))
        }
        val meshTitle = NetworkUi.text(this, t("Mesh Network Sharing", "मेश साझाकरण"), 16.5f).apply {
            typeface = NetworkUi.readableTypeface(android.graphics.Typeface.BOLD)
        }
        meshHeaderRow.addView(meshTitle, LinearLayout.LayoutParams(0, -2, 1f))
        NetworkUi.badge(this, meshHeaderRow, t("BLUETOOTH + WI-FI", "ब्लूटूथ + वाई-फ़ाई"))
        networkCard.addView(meshHeaderRow)

        connection = label(networkCard, t("Bluetooth: Stopped · Reports queued locally", "ब्लूटूथ: बंद · रिपोर्ट इस फ़ोन पर सहेजी जाएँगी"), 13f)
        wifiStatus = label(networkCard, t("Wi-Fi: Stopped", "वाई-फ़ाई: बंद"), 13f)

        // Dual Connection Buttons in a Row
        val connBtnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, NetworkUi.dp(this@PeerActivity, 4), 0, NetworkUi.dp(this@PeerActivity, 4))
        }
        val btBtn = NetworkUi.button(this, connBtnRow, t("Bluetooth sharing", "ब्लूटूथ जोड़ें")) { connectionDialog() }
        btBtn.layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = NetworkUi.dp(this@PeerActivity, 4) }
        val wifiBtn = NetworkUi.button(this, connBtnRow, t("Wi-Fi sharing", "वाई-फ़ाई जोड़ें")) { wifiConnections.show() }
        wifiBtn.layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = NetworkUi.dp(this@PeerActivity, 4) }
        networkCard.addView(connBtnRow)

        val peersDisclosure = NetworkUi.disclosure(this, networkCard, t("Direct peer connections", "सीधे जुड़े फ़ोन"), false)
        peersContainer = NetworkUi.column(this)
        peersDisclosure.addView(peersContainer)

        val identityPanel = NetworkUi.disclosure(this, networkCard, t("Profile & device identity", "प्रोफ़ाइल और डिवाइस पहचान"))
        myName = label(identityPanel, t("Loading profile…", "प्रोफ़ाइल लोड हो रही है…"), 15f)
        button(identityPanel, t("Edit my profile", "मेरी प्रोफ़ाइल बदलें")) { editProfile() }
        button(identityPanel, t("Alerts & sounds", "अलर्ट और आवाज़")) { ProfileDialogs.alerts(this) }
        identity = label(identityPanel, t("Loading device key…", "डिवाइस कुंजी लोड हो रही है…"), 11.5f)
        label(identityPanel, t("Compare keys in person. Keys identify devices, not verified people or credentials.", "कुंजी सामने मिलाएँ। कुंजी डिवाइस की है, सत्यापित व्यक्ति या योग्यता की नहीं।"), 12f)

        // Casualty Triage Panel
        triage = org.emergencynetwork.app.triage.TriagePanel(this) { block ->
            action(success = t("Observation saved locally. Radio delivery is pending peer sync.", "अवलोकन स्थानीय रूप से सहेजा गया। दूसरे फ़ोन तक पहुँचना लंबित है।"), block = block)
        }
        root.addView(triage.cards)

        // --- Shared Reports Section Header ---
        val reportsHeaderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, NetworkUi.dp(this@PeerActivity, 10), 0, NetworkUi.dp(this@PeerActivity, 6))
        }
        val reportsTitle = NetworkUi.text(this, t("Shared Reports", "साझा रिपोर्ट"), 17f).apply {
            typeface = NetworkUi.readableTypeface(android.graphics.Typeface.BOLD)
        }
        reportsHeaderRow.addView(reportsTitle, LinearLayout.LayoutParams(0, -2, 1f))

        historyToggle = NetworkUi.button(this, reportsHeaderRow, t("History", "इतिहास")) {
            showResolved = !showResolved
            render()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(-2, -2)
        }
        root.addView(reportsHeaderRow)

        summary = label(root, t("Loading saved reports…", "सहेजी रिपोर्ट लोड हो रही हैं…"), 12.5f)
        list = NetworkUi.column(this)
        root.addView(list)

        NetworkUi.shell(
            this,
            t("Nearby Help", "पास में मदद"),
            t("Offline mesh • Human decisions • Verified arrival", "ऑफलाइन मेश • मानवीय निर्णय • सत्यापित आगमन"),
            0,
            scroll,
            t("Report a need", "मदद की रिपोर्ट") to { reportDialog() },
            status = triage.banner
        )

        worker.execute {
            try {
                NativeCore.selfTest(filesDir)
                val loaded = PeerSession(applicationContext)
                loaded.changed = {
                    HazardBridge.changed()
                    scheduleRender()
                }
                loaded.meshOutgoing = { event, source ->
                    peers?.broadcast(event, source)
                    wifi?.broadcast(event, source)
                }
                runOnUiThread {
                    if (!isDestroyed) {
                        session = loaded
                        HazardBridge.attach(loaded)
                        identity.text = t("Device key fingerprint:\n", "डिवाइस कुंजी:\n") + loaded.signer.actor
                        render()
                        ensureProfile()
                        phoneConnections.resume()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    connection.text = t("History/identity could not load: ", "इतिहास/पहचान लोड नहीं हुई: ") + e.message
                }
            } catch (_: LinkageError) {
                runOnUiThread {
                    connection.text = t("Native engine library unavailable. Actions disabled.", "नेटिव इंजन अनुपलब्ध। कार्रवाई बंद है।")
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ensureProfile()
        if (session != null) render()
        if (::phoneConnections.isInitialized) phoneConnections.resume()
    }

    override fun onLocalUnlock() {
        ensureProfile()
        if (::phoneConnections.isInitialized) phoneConnections.resume()
    }

    private fun ensureProfile() {
        if (session != null && session!!.profile() == null && !showingProfile && (!LocalAccess.required(this) || LocalAccess.unlocked)) {
            editProfile()
        }
    }

    private fun editProfile() {
        val s = session ?: return
        if (showingProfile || (LocalAccess.required(this) && !LocalAccess.unlocked)) return
        showingProfile = true
        ProfileDialogs.edit(this, s, s.profile() == null) { name, role, protect, done ->
            worker.execute {
                val result = runCatching { s.saveProfile(name, role) }
                runOnUiThread {
                    if (!isDestroyed) {
                        result.onSuccess {
                            getSharedPreferences("local_access", MODE_PRIVATE).edit().putString("display_name", name).apply()
                            LocalAccess.configure(this, protect)
                            LocalAccess.unlocked = true
                            updatePrivacy()
                            showingProfile = false
                            done()
                            render()
                            phoneConnections.resume()
                        }.onFailure { notice(it.message ?: "Profile could not be saved") }
                    }
                }
            }
        }.setOnDismissListener { showingProfile = false }
    }

    private fun named(actor: String) = session?.displayName(actor) ?: t("Unknown device", "अज्ञात डिवाइस")

    private fun profileDetails(actor: String) {
        val s = session ?: return
        val events = s.snapshot()
        val views = s.views()
        val counted = SharedProfiles.countedReviews(events, views, actor)
        val body = column()
        label(body, named(actor), 20f)
        val key = NetworkUi.disclosure(this, body, t("Full device key (compare in person)", "पूरी डिवाइस कुंजी (सामने मिलाएँ)"))
        label(key, actor, 12f)
        label(body, t("Self-declared profile. Device keys do not verify people, credentials or the truth of an emergency.", "खुद का प्रोफ़ाइल दावा। डिवाइस कुंजी व्यक्ति या योग्यता साबित नहीं करती।"), 13f)
        label(body, if (counted.isEmpty()) t("No eligible interaction reviews yet", "अभी सहयोग समीक्षा नहीं") else
            t("${"%.1f".format(counted.map { it.level.toInt() }.average())}/5 · ${counted.size} reviewing device(s)", "${"%.1f".format(counted.map { it.level.toInt() }.average())}/5 · ${counted.size} समीक्षा फ़ोन"), 17f)
        SharedProfiles.reviews(events, views, actor).takeLast(24).forEach { e ->
            label(body, "${e.level}/5 · ${named(e.actor)}\n${e.text}\n" + t("Completed interaction ", "पूरा सहयोग ") + e.incident.take(8), 13.5f)
        }
        ReadableDialogBuilder(this).setTitle(t("Profile & feedback", "प्रोफ़ाइल और समीक्षा"))
            .setView(ScrollView(this).apply { addView(body) })
            .setPositiveButton("OK", null)
            .show()
    }

    private fun reviewDialog(view: IncidentView, target: String) {
        val body = column()
        label(body, t("Review your interaction with: ", "सहयोग की समीक्षा करें: ") + named(target), 15f)
        val rating = Spinner(this)
        rating.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, (1..5).map { "$it / 5" })
        rating.setSelection(4)
        body.addView(rating)
        val note = field(body, t("What went well or needs improvement?", "क्या अच्छा हुआ या सुधार चाहिए?"), 240)
        ReadableDialogBuilder(this).setTitle(t("Review this interaction", "इस सहयोग की समीक्षा"))
            .setView(ScrollView(this).apply { addView(body) })
            .setPositiveButton(t("Share review", "समीक्षा साझा करें")) { _, _ ->
                val text = note.text.toString()
                action { session!!.review(view.report.id, target, rating.selectedItemPosition + 1, text) }
            }.setNegativeButton(t("Cancel", "रद्द"), null).show()
    }

    private fun connectionDialog() { phoneConnections.show() }

    private fun action(announce: Boolean = true, success: String? = null, block: () -> Unit) {
        if (session == null || working || session!!.profile() == null || (LocalAccess.required(this) && !LocalAccess.unlocked)) {
            notice(t("Wait for the current action to finish.", "वर्तमान कार्रवाई पूरी होने दें।"))
            return
        }
        working = true
        worker.execute {
            val error = runCatching { block() }.exceptionOrNull()
            runOnUiThread {
                if (!isDestroyed) {
                    working = false
                    render()
                    if (error != null) notice(error.message ?: "Action failed")
                    else if (announce) notice(success ?: t("Saved. Peer receipt stays pending until synced.", "सहेजा गया। दूसरे फ़ोन तक पहुँचना शेष है।"))
                }
            }
        }
    }

    private fun hasPermission() = Build.VERSION.SDK_INT < 31 || listOf(
        Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.BLUETOOTH_ADVERTISE
    ).all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    @SuppressLint("MissingPermission")
    private fun startSharing(autoReconnect: Boolean = true): Boolean {
        if (session == null || session!!.profile() == null || (LocalAccess.required(this) && !LocalAccess.unlocked)) {
            notice(t("Unlock and set up your profile first.", "पहले अनलॉक करके प्रोफ़ाइल बनाएँ।"))
            return false
        }
        if (!hasPermission()) {
            notice(t("Allow Nearby devices permission first.", "आस-पास की डिवाइस की अनुमति दें।"))
            return false
        }
        if (peers != null && !peers!!.isRunning()) {
            peers?.close()
            peers = null
        }
        if (peers != null) {
            if (autoReconnect) peers!!.reconnectApproved()
            return true
        }
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null) {
            notice(t("This device has no Bluetooth adapter.", "इस डिवाइस में ब्लूटूथ नहीं है।"))
            return false
        }
        if (!adapter.isEnabled) {
            notice(t("Enable Bluetooth first.", "ब्लूटूथ चालू करें।"))
            return false
        }
        try {
            val network = BluetoothPeers(
                adapter,
                { session!!.snapshot() },
                { event, source -> session!!.receive(event, source) },
                { message ->
                    runOnUiThread {
                        if (!isDestroyed) {
                            connection.text = message
                            renderPeers()
                            phoneConnections.refresh()
                            runCatching {
                                org.emergencynetwork.app.alerts.StageNotifications(this).linkCountChanged((peers?.count() ?: 0) + (wifi?.count() ?: 0))
                            }
                        }
                    }
                },
                { device, actor, reply ->
                    runOnUiThread {
                        if (isDestroyed || peers == null || (LocalAccess.required(this) && !LocalAccess.unlocked)) reply(false)
                        else ReadableDialogBuilder(this)
                            .setTitle(t("Allow this phone to connect?", "इस फ़ोन को अनुमति दें?"))
                            .setMessage("${device.name ?: "Paired phone"}\n${device.address}\nDevice key:\n$actor\n\n" +
                                t("All group reports and history will be shared. After key verification this phone is remembered for reconnects. Pairing does not prove identity or qualifications.", "समूह की सभी रिपोर्ट और इतिहास साझा होंगे। डिवाइस कुंजियाँ सामने मिलाएँ। पेयरिंग पहचान का प्रमाण नहीं है।"))
                            .setPositiveButton(t("Allow & remember", "अनुमति दें")) { _, _ -> reply(true) }
                            .setNegativeButton(t("Reject", "अस्वीकार")) { _, _ -> reply(false) }
                            .setOnCancelListener { reply(false) }
                            .show()
                    }
                },
                signer = session!!.signer,
                remembered = rememberedPhones.snapshot(),
                authenticated = { phone -> rememberedPhones.remember(phone) }
            )
            peers = network
            network.start(autoReconnect)
            return true
        } catch (e: Exception) {
            peers?.close()
            peers = null
            notice(e.message ?: "Bluetooth failed")
            return false
        }
    }

    private fun field(parent: LinearLayout, hint: String, max: Int): EditText =
        NetworkUi.field(this, parent, hint, max, maxLines = 4).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }

    /** Modern Material 3 Bottom Sheet for Reporting a Need */
    private fun reportDialog() {
        val body = column()

        // Quick Category Chips (Smooth Horizontal Scrolling)
        val chipsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val chipsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, NetworkUi.dp(this@PeerActivity, 8))
        }
        chipsScroll.addView(chipsRow)
        val categories = listOf(
            t("🏥 Medical", "🏥 चिकित्सा") to "[Medical] ",
            t("💧 Water & Food", "💧 भोजन/पानी") to "[Supplies] ",
            t("🧗 Rescue", "🧗 बचाव") to "[Rescue] ",
            t("⚡ Shelter", "⚡ आश्रय") to "[Shelter] "
        )

        val text = field(body, t("What happened? English / Hindi / Hinglish", "क्या हुआ? अंग्रेज़ी / हिंदी / हिंग्लिश"), 500)
        text.minLines = 3

        categories.forEach { (label, prefix) ->
            val chip = MaterialButton(this).apply {
                this.text = label
                isAllCaps = false
                textSize = 12f
                minHeight = NetworkUi.dp(this@PeerActivity, 38)
                minimumWidth = 0
                minWidth = 0
                cornerRadius = NetworkUi.dp(this@PeerActivity, 16)
                insetTop = 0
                insetBottom = 0
                setPadding(NetworkUi.dp(this@PeerActivity, 12), 0, NetworkUi.dp(this@PeerActivity, 12), 0)
                backgroundTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.info_surface))
                setTextColor(getColor(R.color.on_surface))
                strokeColor = android.content.res.ColorStateList.valueOf(getColor(R.color.outline))
                strokeWidth = NetworkUi.dp(this@PeerActivity, 1)
                setOnClickListener {
                    val current = text.text.toString()
                    if (!current.startsWith(prefix)) {
                        text.setText(prefix + current)
                        text.setSelection(text.text.length)
                    }
                }
            }
            chipsRow.addView(chip, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = NetworkUi.dp(this@PeerActivity, 6) })
        }
        body.addView(chipsScroll, 0)

        val location = field(body, t("Location / landmark (manual estimate)", "स्थान / पहचान (अनुमानित)"), 256)

        // Urgency Level Selector
        val urgencyLabel = NetworkUi.text(this, t("Urgency level (reporter selected):", "गंभीरता (रिपोर्टर द्वारा चुनी):"), 13.5f, true)
        body.addView(urgencyLabel)
        val urgency = Spinner(this)
        val levels = arrayOf("LOW", "MEDIUM", "HIGH", "CRITICAL")
        urgency.adapter = NetworkUi.spinnerAdapter(this, levels)
        urgency.setSelection(2) // Default HIGH
        body.addView(urgency)

        val previewContainer = NetworkUi.card(this, body)
        val previewHeading = NetworkUi.text(this, t("Live semantic clause analysis:", "लाइव अर्थ विश्लेषण:"), 12f, true)
        previewContainer.addView(previewHeading)
        val previewLabel = NetworkUi.text(this, t("Type above to see detected needs…", "ज़रूरत का पता लगाने के लिए ऊपर लिखें…"), 13f)
        previewContainer.addView(previewLabel)

        val cancelPreview = org.emergencynetwork.app.nativecore.ClausePreview.bind(
            text,
            previewLabel,
            worker,
            filesDir,
            resources.configuration.locales[0].language == "hi"
        )

        val reportSheet = NetworkUi.bottomSheet(
            this,
            t("Report a Need to Group", "समूह को ज़रूरत बताएँ"),
            body,
            positiveText = t("Save and Share", "सहेजें और साझा करें"),
            positiveAction = {
                val raw = text.text.toString()
                val place = location.text.toString()
                val level = levels[urgency.selectedItemPosition]
                cancelPreview()
                action {
                    require(raw.isNotBlank())
                    NativeCore.analyze(raw, filesDir)
                    session!!.publish("REPORT", text = raw, detail = place, level = level)
                }
            },
            negativeText = t("Cancel", "रद्द"),
            negativeAction = { cancelPreview() }
        )
        NetworkUi.applyReadableFont(body)
        reportSheet.show()
    }

    private fun prompt(title: String, hint: String, max: Int = 256, submit: (String) -> Unit) {
        val body = column()
        val field = field(body, hint, max)
        ReadableDialogBuilder(this).setTitle(title).setView(body)
            .setPositiveButton(t("Confirm", "पुष्टि")) { _, _ ->
                val value = field.text.toString()
                action {
                    require(value.isNotBlank())
                    submit(value)
                }
            }
            .setNegativeButton(t("Cancel", "रद्द"), null).show()
    }

    private fun renderPeers() {
        if (::peersContainer.isInitialized) {
            peersContainer.removeAllViews()
            val peerList = peers?.peersList() ?: emptyList()
            if (peerList.isEmpty()) {
                label(peersContainer, t("No active direct peer connections. Stored history retained.", "कोई सीधा कनेक्शन नहीं। सहेजा इतिहास सुरक्षित।"), 13f)
            } else {
                peerList.forEach { p ->
                    val statusText = when (p.state) {
                        PeerLinkState.CONNECTED -> t("CONNECTED", "सक्रिय")
                        PeerLinkState.CONNECTING -> t("CONNECTING…", "जुड़ रहा है…")
                        PeerLinkState.RECONNECTING -> t("RETRY ${p.nextRetrySec}s (${p.reconnectAttempt}/5)", "पुनः प्रयास ${p.nextRetrySec}s (${p.reconnectAttempt}/5)")
                        PeerLinkState.DISCONNECTED -> t("DISCONNECTED", "विच्छेदित")
                    }
                    val keyInfo = p.actor?.let { " · ${named(it)}" } ?: ""
                    label(peersContainer, "• ${p.name.ifBlank { p.address }} · $statusText$keyInfo (↑${p.framesSent} ↓${p.framesReceived})", 12.5f)
                }
            }
        }
    }

    private fun render() {
        val s = session ?: return
        renderPeers()
        triage.render(s)
        val allViews = s.views()
        val views = allViews.filter { if (showResolved) it.resolved else !it.resolved }

        myName.text = s.profile()?.let { named(s.signer.actor) } ?: t("Set up your local profile", "स्थानीय प्रोफ़ाइल बनाएँ")
        summary.text = (if (showResolved) t("Resolved history", "पूरे अनुरोध") else t("Active requests", "सक्रिय अनुरोध")) + " · ${views.size}"
        historyToggle.text = if (showResolved) t("Active requests", "सक्रिय अनुरोध") else t("History", "इतिहास")

        list.removeAllViews()
        val trust = org.emergencynetwork.app.authority.AuthorityStore(this).keys()
        val events = s.snapshot()
        val advisories = events.filter { it.kind == "OFFICIAL_ADVISORY" }

        if (advisories.isNotEmpty()) {
            val panel = NetworkUi.disclosure(this, list, t("Public Advisories (${advisories.size})", "सार्वजनिक सलाह (${advisories.size})"))
            advisories.forEach { e ->
                val c = NetworkUi.card(this, panel)
                label(c, if (org.emergencynetwork.app.authority.AuthorityPolicy.verified(e, events, trust))
                    t("AUTHORITY ADVISORY · verified key", "अधिकारी की सलाह · प्रमाणित कुंजी")
                else t("UNVERIFIED CLAIM", "अप्रमाणित दावा"), 12f)
                label(c, "${e.detail}\n${e.text}")
            }
        }

        if (views.isEmpty()) {
            val empty = NetworkUi.card(this, list)
            label(empty, if (showResolved) t("No resolved requests yet", "कोई पूरा अनुरोध नहीं") else t("No active requests", "कोई सक्रिय अनुरोध नहीं"), 19f)
            label(empty, t("Connect a trusted phone to sync or report a test need. You decide when to volunteer; dispatch is never automatic.", "फ़ोन जोड़ें या नई ज़रूरत दर्ज करें। स्वयंसेवा का निर्णय आपका है; ऐप अपने आप नियुक्त नहीं करता।"), 14f)
        }

        views.reversed().forEach { view ->
            val card = NetworkUi.card(this, list)

            // Top Status & Urgency Row
            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, NetworkUi.dp(this@PeerActivity, 4))
            }

            when (view.report.level) {
                "CRITICAL", "HIGH" -> NetworkUi.badge(this, topRow, view.report.level, true)
                "MEDIUM", "WARNING" -> NetworkUi.warningBadge(this, topRow, view.report.level)
                else -> NetworkUi.badge(this, topRow, view.report.level, false)
            }

            val statusText = when {
                view.resolved -> t("RESOLVED", "सुलझा")
                view.care.isNotEmpty() -> t("HELP IN PROGRESS", "मदद जारी")
                view.confirmations.isNotEmpty() -> t("RESPONDER ARRIVED", "पहुँच गए")
                view.assignment != null -> t("ASSIGNED", "नियुक्त")
                view.volunteers.isNotEmpty() -> t("VOLUNTEERED", "सहमति")
                else -> t("REPORTED", "प्रतीक्षारत")
            }
            val statusBadge = NetworkUi.text(this, statusText, 11f).apply {
                typeface = NetworkUi.readableTypeface(android.graphics.Typeface.BOLD)
                setPadding(NetworkUi.dp(this@PeerActivity, 8), NetworkUi.dp(this@PeerActivity, 4), NetworkUi.dp(this@PeerActivity, 8), NetworkUi.dp(this@PeerActivity, 4))
                background = NetworkUi.shape(this@PeerActivity, if (view.resolved) R.color.info_surface else R.color.card_background, 8, true)
                setTextColor(getColor(if (view.resolved) R.color.text_secondary else R.color.on_surface))
            }
            topRow.addView(statusBadge, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = NetworkUi.dp(this@PeerActivity, 6) })
            card.addView(topRow)

            // Reporter Info
            label(card, t("From: ", "प्रेषक: ") + named(view.report.actor), 12.5f)

            // Main Report Message (Prominent)
            val reportMsg = NetworkUi.cardTitle(this, card, view.report.text)

            // Location Chip
            val locationStr = view.report.detail.ifBlank { t("Location not specified", "स्थान नहीं दिया गया") }
            val locRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, NetworkUi.dp(this@PeerActivity, 4), 0, NetworkUi.dp(this@PeerActivity, 4))
            }
            val locText = NetworkUi.text(this, "📍 $locationStr", 13.5f, true)
            locRow.addView(locText)
            card.addView(locRow)

            // Interpretation Notice
            val interpretation = clauseSummaries[view.report.id] ?: runCatching {
                org.emergencynetwork.app.nativecore.ClausePresentation.summary(
                    NativeCore.analyze(view.report.text, filesDir),
                    resources.configuration.locales[0].language == "hi"
                )
            }.getOrNull()?.also {
                if (clauseSummaries.size >= 32) clauseSummaries.remove(clauseSummaries.keys.first())
                clauseSummaries[view.report.id] = it
            }
            if (interpretation != null) {
                NetworkUi.notice(this, card, t("Parsed: ", "समझा अर्थ: ") + interpretation)
            }

            val official = org.emergencynetwork.app.authority.AuthorityPolicy.dispatches(view, events, trust)
            view.officialClaims.forEach { e ->
                NetworkUi.badge(this, card, if (e in official) t("OFFICIAL RESPONSE", "अधिकारी सहायता") else t("UNVERIFIED CLAIM", "अप्रमाणित दावा"))
                label(card, "${e.detail}: ${e.text}", 13.5f)
            }
            if (official.isNotEmpty()) {
                NetworkUi.notice(this, card, t("Official responding unit assigned. Coordinate before moving.", "अधिकारी सहायता नियुक्त है। समन्वय करें।"))
            }

            view.chosen?.let { label(card, t("Assigned helper: ", "नियुक्त सहायक: ") + named(it.actor), 14f) }
            label(card, t("Delivery status: ", "वितरण: ") + view.deliveryStatus(), 12.5f)
            if (view.unsafe.isNotEmpty()) {
                NetworkUi.notice(this, card, t("Concern raised: ", "चिंता: ") + view.unsafe.last().text)
            }

            // Contextual Action Buttons
            val mine = s.signer.actor == view.report.actor
            if (!view.resolved && !mine && view.assignments.isEmpty() && view.unsafe.isEmpty() && view.volunteers.none { it.actor == s.signer.actor }) {
                button(card, t("Volunteer to help", "मदद के लिए स्वयंसेवा")) {
                    val body = column()
                    val skills = field(body, t("Available equipment / capability", "उपलब्ध उपकरण / क्षमता"), 500)
                    val reason = field(body, t("Why can you help? Limits / physical ability?", "मदद कैसे करेंगे? सीमाएँ?"), 256)
                    ReadableDialogBuilder(this).setTitle(t("Volunteer Consent", "स्वयंसेवा सहमति"))
                        .setView(body)
                        .setPositiveButton(t("I volunteer", "मैं तैयार हूँ")) { _, _ ->
                            val a = skills.text.toString()
                            val b = reason.text.toString()
                            action { s.volunteer(view.report.id, a, b) }
                        }
                        .setNegativeButton(t("Cancel", "रद्द"), null)
                        .show()
                }
            }

            if (!view.resolved && mine && view.assignments.isEmpty() && view.unsafe.isEmpty()) {
                view.volunteers.forEach { offer ->
                    button(card, t("Select volunteer: ", "सहायक चुनें: ") + named(offer.actor)) {
                        ReadableDialogBuilder(this)
                            .setMessage("${offer.text}\n${offer.detail}\n\n" + t("Assign this volunteer? Notification will be sent to the group.", "क्या इन्हें नियुक्त करें?"))
                            .setPositiveButton(t("Assign volunteer", "नियुक्त करें")) { _, _ ->
                                action { s.assign(view.report.id, offer.id) }
                            }.setNegativeButton(t("Cancel", "रद्द"), null).show()
                    }
                }
            }

            if (mine && view.assignment != null && view.confirmations.isEmpty()) {
                label(card, t("Private arrival code: ", "निजी आगमन कोड: ") + s.arrivalCode(view.report.id) +
                    t("\nShare in person when the helper reaches you.", "\nसामने पहुँचने पर सहायक को दें।"), 13.5f)
            }

            if (view.chosen?.actor == s.signer.actor && view.arrivals.isEmpty() && view.assignment != null) {
                button(card, t("At the location — enter reporter's code", "स्थान पर पहुँचे — कोड दर्ज करें")) {
                    prompt(t("Report arrival", "आगमन दर्ज करें"), t("Code given by reporter in person", "रिपोर्टर से मिला कोड"), 32) {
                        s.arrive(view.report.id, it)
                    }
                }
            }

            if (mine && view.arrivals.isNotEmpty() && view.confirmations.isEmpty() && view.assignments.size == 1) {
                button(card, t("Confirm helper arrived in person", "सामने देखा — आगमन की पुष्टि")) {
                    ReadableDialogBuilder(this)
                        .setMessage(t("Confirm only if you personally see the assigned responder.", "केवल सामने देखकर पुष्टि करें।"))
                        .setPositiveButton(t("Confirm I see them", "हाँ, सामने हैं")) { _, _ ->
                            action { s.confirm(view.report.id) }
                        }.setNegativeButton(t("Cancel", "रद्द"), null).show()
                }
            }

            if (view.chosen?.actor == s.signer.actor && view.confirmations.isNotEmpty() && view.care.isEmpty()) {
                button(card, t("Record help started", "मदद शुरू की — दर्ज करें")) {
                    ReadableDialogBuilder(this)
                        .setMessage(t("Record only assistance you actually started.", "केवल वास्तव में शुरू की मदद दर्ज करें।"))
                        .setPositiveButton(t("Record help started", "मदद शुरू दर्ज करें")) { _, _ ->
                            action { s.startCare(view.report.id) }
                        }.setNegativeButton(t("Cancel", "रद्द"), null).show()
                }
            }

            if (!view.resolved && view.assignments.any { a -> view.volunteers.any { it.id == a.ref && it.actor == s.signer.actor } }) {
                button(card, t("Withdraw and reopen request", "मदद वापस लें — अनुरोध फिर खोलें")) {
                    prompt(t("Withdraw commitment", "मदद वापस लें"), t("Reason for withdrawal", "कारण")) {
                        s.withdraw(view.report.id, it)
                    }
                }
            }

            if (mine && view.care.isNotEmpty() && view.outcomes.isEmpty()) {
                button(card, t("Mark need resolved", "ज़रूरत पूरी — परिणाम दर्ज करें")) {
                    prompt(t("What need was resolved?", "कौन सी ज़रूरत पूरी हुई?"), t("Observed outcome", "परिणाम")) {
                        s.resolve(view.report.id, it)
                    }
                }
            }

            // Expandable "Explain & more actions"
            val more = NetworkUi.disclosure(this, card, t("Explain & more actions", "समझें और अन्य विकल्प"), view.report.id in expandedReports)
            label(more, view.explanation().let { raw ->
                view.events.map { it.actor }.distinct().fold(raw) { v, actor -> v.replace("device ${actor.take(12)}", named(actor)) }
            }, 13.5f)
            label(more, t("Reported by device ", "रिपोर्ट डिवाइस ") + named(view.report.actor) + " · " + view.report.id.take(8), 12f)
            button(more, t("Explain parsing & show signed history", "पार्सिंग और हस्ताक्षर इतिहास देखें")) { details(view) }
            button(more, t("Assess hazards for proposed path", "प्रस्तावित रास्ते के खतरे देखें")) {
                startActivity(Intent(this, HazardActivity::class.java).putExtra("incident", view.report.id))
            }
            button(more, t("Reporter profile & reviews", "रिपोर्टर की प्रोफ़ाइल और समीक्षा")) { profileDetails(view.report.actor) }
            view.chosen?.let { helper ->
                button(more, t("Selected helper: ", "चुना सहायक: ") + named(helper.actor)) { profileDetails(helper.actor) }
            }
            val other = if (s.signer.actor == view.report.actor) view.chosen?.actor else view.report.actor
            if (other != null && SharedProfiles.mayReview(s.snapshot(), view, s.signer.actor, other)) {
                button(more, t("Review completed interaction", "सहयोग की समीक्षा करें")) { reviewDialog(view, other) }
            }
            button(more, t("Flag a concern", "खतरा / संदिग्ध रिपोर्ट बताएँ")) {
                prompt(t("State the concern", "चिंता बताएँ"), t("What is unsafe or uncertain?", "क्या असुरक्षित है?")) {
                    s.publish("UNSAFE", view.report.id, view.report.id, it)
                }
            }
        }
        NetworkUi.applyReadableFont(list)
    }

    private fun details(view: IncidentView) {
        val s = session ?: return
        worker.execute {
            val analysis = NativeCore.analyze(view.report.text, filesDir)
            val claims = analysis.optJSONArray("extracted_claims") ?: org.json.JSONArray()
            val parsed = (0 until claims.length()).joinToString("\n") {
                val c = claims.getJSONObject(it)
                val role = c.optString("role", "Unknown")
                val rule = c.optString("rule_path", "pattern")
                val isUncertain = c.optBoolean("is_uncertain", false)
                val span = c.optJSONArray("char_span")?.let { sp -> "[${sp.optInt(0)}..${sp.optInt(1)}]" } ?: ""
                "• ${c.optString("tag")}: ${c.optString("negation_status")} (Role: $role${if (isUncertain) ", UNCERTAIN" else ""})\n  Matched $span: ‘${c.optString("matched_fragment")}’\n  Rule: $rule"
            }
            val reqConfirm = analysis.optBoolean("requires_human_confirmation", false)
            val lang = analysis.optString("detected_language", "unknown")
            val clauseText = org.emergencynetwork.app.nativecore.ClausePresentation.format(analysis, resources.configuration.locales[0].language == "hi")
            val explanation = clauseText + "\n\n" + view.explanation() + (if (reqConfirm) "\n⚠️ " + t("Human confirmation recommended: unmodeled phrases or uncertainty detected.", "मानव पुष्टि अनुशंसित: अप्रमाणित वाक्यांश या अनिश्चितता पाई गई।") else "")
            val history = view.events.joinToString("\n") { "${it.kind} · ${named(it.actor)} · ${it.id.take(8)}\n${it.text} ${it.detail}" }

            runOnUiThread {
                if (!isDestroyed) {
                    val body = column()
                    label(body, explanation, 14f)
                    if (parsed.isNotBlank()) {
                        val parsedDisclosure = NetworkUi.disclosure(this, body, t("Extracted semantic claims", "निकाले गए दावे"))
                        label(parsedDisclosure, parsed, 12f)
                    }
                    val historyDisclosure = NetworkUi.disclosure(this, body, t("Signed ledger history", "हस्ताक्षरित इतिहास"))
                    label(historyDisclosure, history, 12f)
                    ReadableDialogBuilder(this)
                        .setTitle(t("Evidence & Semantic Analysis", "प्रमाण और अर्थ विश्लेषण"))
                        .setView(ScrollView(this).apply { addView(body) })
                        .setPositiveButton("OK", null)
                        .setNeutralButton(t("Submit clarification", "स्पष्टीकरण दें")) { _, _ ->
                            prompt(t("Clarify this need", "स्पष्टीकरण दें"), t("Provide additional plain-language details", "अतिरिक्त विवरण दें")) {
                                session?.publish("WITNESS", view.report.id, view.report.id, it)
                            }
                        }.show()
                }
            }
        }
    }

    override fun onDestroy() {
        renderHandler.removeCallbacks(renderPending)
        LocalAccess.lockListeners.remove(locked)
        if (::phoneConnections.isInitialized) phoneConnections.close()
        HazardBridge.detach(session)
        peers?.close()
        peers = null
        session?.changed = null
        session?.outgoing = null
        session?.meshOutgoing = null
        worker.shutdown()
        super.onDestroy()
    }
}
