package org.emergencynetwork.app.radar

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.*
import android.os.*
import android.view.MotionEvent
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import org.emergencynetwork.app.R
import org.emergencynetwork.app.peer.*
import org.emergencynetwork.app.profile.*
import org.emergencynetwork.app.triage.TriageNative
import org.emergencynetwork.app.ui.NetworkUi
import java.io.Closeable

/** Discovery hints and signed census only. Polar positions deliberately have no geographic meaning. */
@SuppressLint("MissingPermission")
class RadarPanel(private val activity: LocalAccessActivity, private val session: () -> PeerSession?) : Closeable {
    val view = NetworkUi.column(activity)
    private val main = Handler(Looper.getMainLooper())
    private val found = linkedMapOf<String, String>()
    private var visible = false; private var closed = false; private var ownsScan = false; private var tags = false; private var showAll = false
    private var registered = false
    private var message = "Tap Scan nearby devices. No scan runs automatically."
    private val status = NetworkUi.text(activity, message, 14f)
    private val totals = NetworkUi.text(activity, "Shared census loading…", 13f)
    private val rows = NetworkUi.column(activity)
    private val chart = RadarChart(activity)
    private val adapter get() = activity.getSystemService(BluetoothManager::class.java)?.adapter
    private val permissions = activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.isNotEmpty() && grants.values.all { it }) scan()
        else say("Scan permission denied. Existing shared census remains available.")
    }
    private val enable = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (adapter?.isEnabled == true && visible) scan()
        else say("Bluetooth was not enabled; no scan performed.")
    }
    private val timeout = Runnable {
        stopScan()
        say("Scan finished. ${found.size} visible Bluetooth device(s) observed. Devices may have moved or switched off.")
    }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (!visible || closed) return
            when (i.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    @Suppress("DEPRECATION") val d = i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) ?: return
                    runCatching {
                        val address = d.address
                        if (found.size < 32 || address in found) {
                            found[address] = (d.name ?: "Unnamed Bluetooth device").filter { !it.isISOControl() }.take(48)
                        }
                    }
                    refresh()
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    if (ownsScan) {
                        ownsScan = false
                        chart.scanning = false
                        main.removeCallbacks(timeout)
                        say("Scan finished. ${found.size} device(s) observed; app identity is not yet verified.")
                    }
                }
            }
        }
    }

    init {
        NetworkUi.notice(activity, view, "Schematic dots: no distance or direction. Counts are shared tags, not nearby people.")
        val modes = LinearLayout(activity)
        val devices = NetworkUi.toggle(activity, "Devices", true)
        val casualties = NetworkUi.toggle(activity, "Casualty tags")
        val allToggle = NetworkUi.toggle(activity, "All in range")

        devices.setOnClickListener {
            tags = false; showAll = false
            devices.isChecked = true; casualties.isChecked = false; allToggle.isChecked = false
            refresh()
        }
        casualties.setOnClickListener {
            tags = true; showAll = false
            devices.isChecked = false; casualties.isChecked = true; allToggle.isChecked = false
            refresh()
        }
        allToggle.setOnClickListener {
            tags = false; showAll = true
            devices.isChecked = false; casualties.isChecked = false; allToggle.isChecked = true
            refresh()
        }

        modes.addView(devices, LinearLayout.LayoutParams(0, -2, 1f))
        modes.addView(casualties, LinearLayout.LayoutParams(0, -2, 1f))
        modes.addView(allToggle, LinearLayout.LayoutParams(0, -2, 1f))
        view.addView(modes)

        view.addView(totals)
        view.addView(chart, LinearLayout.LayoutParams(-1, NetworkUi.dp(activity, 250)))
        view.addView(status)

        chart.onDotSelected = { dot, index ->
            say("Dot #${index + 1}: ${dot.detail.ifBlank { dot.id.take(8) }}")
        }

        NetworkUi.button(activity, view, "Scan nearby devices") { scan() }
        NetworkUi.button(activity, view, "Stop scan") { stopScan(); say("Scan stopped. Saved history unchanged.") }
        val more = NetworkUi.disclosure(activity, view, "Devices / tag details")
        more.addView(NetworkUi.text(activity, "Device dots: green = authenticated connected Bluetooth link; amber = discovery hint. Tag colours: RED (pulsing) = immediate, YELLOW = delayed, GREEN = minor, BLACK = deceased. Discovery runs for up to 8 seconds.", 13f))
        more.addView(rows)
        registerDiscoveryReceiver()
        refresh()
    }

    private fun registerDiscoveryReceiver(): Boolean {
        if (registered) return true
        registered = runCatching {
            ContextCompat.registerReceiver(activity, receiver, IntentFilter(BluetoothDevice.ACTION_FOUND).apply {
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            }, ContextCompat.RECEIVER_EXPORTED)
            true
        }.getOrDefault(false)
        return registered
    }

    private fun say(text: String) { message = text; status.text = text }
    fun setVisible(value: Boolean) { visible = value; if (!value) stopScan(); if (value) refresh() }

    private fun scan() {
        if (!visible || closed || session()?.profile() == null || (LocalAccess.required(activity) && !LocalAccess.unlocked)) {
            say("Open and unlock Radar with a configured profile first.")
            return
        }
        val needed = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        if (needed.any { activity.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }) {
            permissions.launch(needed)
            return
        }
        if (!registerDiscoveryReceiver()) { say("Discovery permission unavailable. Check Nearby devices in Android settings."); return }
        val bluetooth = adapter ?: run { say("No Bluetooth adapter available."); return }
        if (!bluetooth.isEnabled) { enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)); return }
        if (bluetooth.isDiscovering) { say("Android already has a discovery running. Wait for it to finish, then retry."); return }
        found.clear()
        runCatching { ownsScan = bluetooth.startDiscovery(); check(ownsScan) }.onSuccess {
            chart.scanning = true
            say("Scanning for visible Bluetooth devices for up to 8 seconds…")
            main.removeCallbacks(timeout)
            main.postDelayed(timeout, 8000)
            refresh()
        }.onFailure {
            ownsScan = false
            chart.scanning = false
            say("Android could not start discovery. Check Nearby devices / Location services and make the other phone discoverable.")
        }
    }

    private fun stopScan() {
        if (ownsScan) say("Scan stopped. Observations are last seen, not guaranteed current.")
        main.removeCallbacks(timeout)
        if (ownsScan) runCatching { adapter?.cancelDiscovery() }
        ownsScan = false
        chart.scanning = false
    }

    fun refresh() {
        if (closed) return
        val s = session(); rows.removeAllViews()
        val census = s?.let { runCatching { TriageNative.census(it.snapshot(), activity.filesDir) }.getOrNull() }
        totals.text = if (census == null) "Shared casualty census unavailable"
        else "Shared tags: ${census.optInt("total_casualties")} · RED ${census.optInt("red_immediate")} · YELLOW ${census.optInt("yellow_delayed")} · GREEN ${census.optInt("green_minor")} · BLACK ${census.optInt("black_triage")} · UNASSESSED ${census.optInt("unassessed")}"

        val dots = mutableListOf<RadarDot>()

        if (tags || showAll) {
            val values = census?.optJSONArray("casualties")
            for (i in 0 until (values?.length() ?: 0)) {
                val item = values!!.getJSONObject(i)
                val id = item.getString("casualty_id")
                val level = item.getString("level")
                val (color, isPulsing) = when (level) {
                    "RED" -> Color.rgb(211, 47, 47) to true
                    "YELLOW" -> Color.rgb(245, 190, 70) to false
                    "GREEN" -> Color.rgb(46, 125, 50) to false
                    "BLACK" -> Color.DKGRAY to false
                    else -> Color.GRAY to false
                }
                dots += RadarDot(id, color, isPulsing, "$level: Tag ${id.take(8)} · ${item.optString("reason", "")}")
                rows.addView(NetworkUi.text(activity, "${dots.size}. $level · Tag ${id.take(8)} · ${item.getString("reason")}", 14f))
            }
        }

        if (!tags || showAll) {
            val allowed = Build.VERSION.SDK_INT < 31 || activity.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
            val connected = if (allowed) MeshRuntime.bluetooth?.peersList()?.filter { it.state == PeerLinkState.CONNECTED }.orEmpty() else emptyList()
            val addresses = (connected.map { it.address } + found.keys).distinct().take(36)
            addresses.forEach { address ->
                val p = connected.firstOrNull { it.address == address }
                val actor = p?.actor
                val isConn = actor != null
                val color = if (isConn) Color.rgb(46, 125, 50) else Color.rgb(230, 81, 0)
                val name = if (actor != null) s?.displayName(actor) ?: "Connected device" else found[address] ?: "Bluetooth device"
                val detail = "$name (${if (isConn) "connected peer" else "discovered hint"})"
                dots += RadarDot(address, color, false, detail)
                rows.addView(NetworkUi.text(activity, "${dots.size}. $detail · $address", 14f))
            }
        }

        chart.dots = dots
        chart.scanning = ownsScan && !tags
        chart.invalidate()
        chart.contentDescription = "Schematic ${if (tags) "casualty tag" else if (showAll) "unified mesh" else "device"} radar: ${dots.size} real record(s). Positions are arbitrary, not geographic."
        if (dots.isEmpty()) {
            rows.addView(NetworkUi.text(activity, if (tags) "No received casualty tags." else "No observed devices. Scan while the other phone is discoverable.", 14f))
        }
    }

    override fun close() {
        closed = true
        stopScan()
        if (registered) runCatching { activity.unregisterReceiver(receiver) }
        registered = false
        found.clear()
    }
}

data class RadarDot(
    val id: String,
    val colour: Int,
    val isPulsing: Boolean = false,
    val detail: String = ""
)

class RadarChart(c: Context) : View(c) {
    var dots: List<RadarDot> = emptyList()
    var scanning = false
        set(value) { field = value; invalidate() }

    var onDotSelected: ((RadarDot, Int) -> Unit)? = null

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.parseColor("#A52534")
    }

    private val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
        color = Color.parseColor("#A52534")
        alpha = 60
    }

    private val diskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#A52534")
        alpha = 14
    }

    private val blipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val pulsePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }

    private val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        color = Color.parseColor("#A52534")
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(width, height) * 0.43f

        // 1. Soft red circular radar disk
        canvas.drawCircle(cx, cy, radius, diskPaint)

        // 2. Concentric red range rings
        ringPaint.strokeWidth = 2.5f
        ringPaint.alpha = 110
        canvas.drawCircle(cx, cy, radius, ringPaint)

        ringPaint.strokeWidth = 1.5f
        ringPaint.alpha = 65
        canvas.drawCircle(cx, cy, radius * (2f / 3f), ringPaint)
        canvas.drawCircle(cx, cy, radius * (1f / 3f), ringPaint)

        // 3. Red crosshairs (axes)
        canvas.drawLine(cx - radius, cy, cx + radius, cy, crossPaint)
        canvas.drawLine(cx, cy - radius, cx, cy + radius, crossPaint)

        // 4. Sweeping radar beam with trailing fan gradient
        val period = if (scanning) 2600.0 else 4000.0
        val angleRad = (SystemClock.elapsedRealtime() % period.toLong()) / period * 2 * Math.PI
        val angleDeg = Math.toDegrees(angleRad).toFloat()

        val sweepShader = SweepGradient(
            cx, cy,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(0, 165, 37, 52),
                Color.argb(35, 165, 37, 52),
                Color.argb(125, 165, 37, 52)
            ),
            floatArrayOf(0.0f, 0.82f, 0.94f, 1.0f)
        )
        val matrix = Matrix().apply { setRotate(angleDeg, cx, cy) }
        sweepShader.setLocalMatrix(matrix)

        val sweepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = sweepShader
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, radius, sweepPaint)

        // Leading edge bright line
        beamPaint.alpha = if (scanning) 240 else 180
        val lineX = cx + (kotlin.math.cos(angleRad) * radius).toFloat()
        val lineY = cy + (kotlin.math.sin(angleRad) * radius).toFloat()
        canvas.drawLine(cx, cy, lineX, lineY, beamPaint)

        // 5. Center anchor node (User's phone)
        blipPaint.color = Color.parseColor("#A52534")
        blipPaint.alpha = 255
        canvas.drawCircle(cx, cy, NetworkUi.dp(context, 4).toFloat(), blipPaint)
        ringPaint.alpha = 140
        canvas.drawCircle(cx, cy, NetworkUi.dp(context, 8).toFloat(), ringPaint)

        // 6. Draw dots (people & casualties)
        dots.forEachIndexed { i, d ->
            val h = d.id.hashCode().toLong() and 0xffffffffL
            val angle = (h % 360) * Math.PI / 180
            val r = radius * (0.24f + ((h / 360) % 65) / 100f)
            val x = cx + (kotlin.math.cos(angle) * r).toFloat()
            val y = cy + (kotlin.math.sin(angle) * r).toFloat()

            // Pulsing halo for Critical Red casualties
            if (d.isPulsing) {
                val pulse = (SystemClock.elapsedRealtime() % 1000) / 1000f
                pulsePaint.color = d.colour
                pulsePaint.alpha = ((1f - pulse) * 180).toInt()
                canvas.drawCircle(x, y, NetworkUi.dp(context, 5).toFloat() + pulse * NetworkUi.dp(context, 7).toFloat(), pulsePaint)
            }

            blipPaint.style = Paint.Style.FILL
            blipPaint.alpha = 255
            blipPaint.color = d.colour
            canvas.drawCircle(x, y, NetworkUi.dp(context, 6).toFloat(), blipPaint)

            // Number tag
            textPaint.color = context.getColor(R.color.on_surface)
            textPaint.textSize = NetworkUi.dp(context, 10).toFloat()
            canvas.drawText("${i + 1}", x + 9, y - 5, textPaint)
        }

        // 7. Footer disclaimer
        textPaint.color = context.getColor(R.color.text_secondary)
        textPaint.textSize = NetworkUi.dp(context, 10).toFloat()
        canvas.drawText("SCHEMATIC · NO DISTANCE / DIRECTION", 12f, height - 10f, textPaint)

        // Schedule continuous smooth sweep animation when view is visible
        if (visibility == View.VISIBLE && isShown) {
            postInvalidateDelayed(33)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val cx = width / 2f
            val cy = height / 2f
            val radius = minOf(width, height) * 0.43f
            val touchSlop = NetworkUi.dp(context, 26).toFloat()
            dots.forEachIndexed { i, d ->
                val h = d.id.hashCode().toLong() and 0xffffffffL
                val angle = (h % 360) * Math.PI / 180
                val r = radius * (0.24f + ((h / 360) % 65) / 100f)
                val x = cx + (kotlin.math.cos(angle) * r).toFloat()
                val y = cy + (kotlin.math.sin(angle) * r).toFloat()
                val dx = event.x - x
                val dy = event.y - y
                if (kotlin.math.sqrt(dx * dx + dy * dy) <= touchSlop) {
                    onDotSelected?.invoke(d, i)
                    return true
                }
            }
        }
        return true
    }
}
