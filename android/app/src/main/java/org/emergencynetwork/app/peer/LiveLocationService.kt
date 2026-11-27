package org.emergencynetwork.app.peer

import android.Manifest
import android.annotation.SuppressLint
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.*
import android.os.*
import androidx.core.app.NotificationCompat
import org.emergencynetwork.app.R
import org.emergencynetwork.app.ui.NetworkUi
import java.util.UUID

/** Started only by a local tap while the activity is visible. Losing the approved socket ends the share. */
class LiveLocationService : Service(), LocationListener {
    private val main = Handler(Looper.getMainLooper())
    private var session: String? = null
    private var listening = false
    private var sentAt: Long? = null
    private var liveNotification = false
    private val manager get() = getSystemService(LocationManager::class.java)
    private val tick = object : Runnable {
        override fun run() {
            val state = current()
            when (state?.phase) {
                LivePhase.WAITING -> Unit
                LivePhase.ACTIVE -> {
                    if (!liveNotification) {
                        getSystemService(NotificationManager::class.java).notify(ID, notification(true))
                        liveNotification = true
                    }
                    if (!listening && !listen()) {
                        android.widget.Toast.makeText(this@LiveLocationService, NetworkUi.words(this@LiveLocationService,
                            "Live sharing stopped. Enable Android location and try again.",
                            "लाइव साझाकरण बंद है। एंड्रॉइड स्थान चालू करके फिर प्रयास करें।"), android.widget.Toast.LENGTH_LONG).show()
                        end(); return
                    }
                }
                else -> { end(); return }
            }
            main.postDelayed(this, 1000)
        }
    }

    private fun current() = MeshRuntime.bluetooth?.mapPeers()?.firstOrNull { it.sessionId == session }?.live

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { end(); return START_NOT_STICKY }
        val id = intent?.getStringExtra(SESSION)
        val round = intent?.getStringExtra(ROUND)?.let(UUID::fromString)
        val old = current()
        if (old?.phase == LivePhase.WAITING || old?.phase == LivePhase.ACTIVE) return START_NOT_STICKY
        clear()
        try {
            val note = notification(false)
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            else startForeground(ID, note)
            if (id == null || MeshRuntime.bluetooth?.agreeLive(id, round) != true) { end(); return START_NOT_STICKY }
            session = id
            tick.run()
        } catch (_: RuntimeException) { end() }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun listen(): Boolean {
        val fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return try {
            val provider = when {
                fine && manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                (coarse || fine) && manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> return false
            }
            manager.requestLocationUpdates(provider, 4000L, 0f, this, Looper.getMainLooper())
            listening = true
            true
        } catch (_: RuntimeException) { false }
    }

    override fun onLocationChanged(location: Location) {
        val id = session ?: return
        val now = SystemClock.elapsedRealtime()
        if (sentAt?.let { now - it < 3000 } == true || !location.hasAccuracy()) return
        @Suppress("DEPRECATION") val mock = if (Build.VERSION.SDK_INT >= 31) location.isMock else location.isFromMockProvider
        if (mock) return
        val fix = runCatching { MapPin(location.latitude, location.longitude, location.accuracy.toDouble(),
            location.elapsedRealtimeNanos / 1_000_000) }.getOrNull() ?: return
        if (MeshRuntime.bluetooth?.offerLive(id, fix) == true) sentAt = now
    }

    override fun onProviderDisabled(provider: String) {
        if (!listening) return
        runCatching { manager.removeUpdates(this) }
        listening = false
        if (!listen()) end()
    }
    override fun onProviderEnabled(provider: String) {}
    @Deprecated("Legacy provider callback") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    private fun notification(active: Boolean): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = "live_bluetooth_location"
        manager.createNotificationChannel(NotificationChannel(channel, NetworkUi.words(this,"Live location","लाइव स्थान"), NotificationManager.IMPORTANCE_LOW))
        val immutable = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(this, ID, Intent(this, PeerActivity::class.java)
            .setAction(OPEN_MAP).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), immutable)
        val stop = PendingIntent.getService(this, ID, Intent(this, LiveLocationService::class.java).setAction(STOP), immutable)
        return NotificationCompat.Builder(this, channel).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (active) NetworkUi.words(this,"Sharing live location","लाइव स्थान साझा हो रहा है") else NetworkUi.words(this,"Waiting for live sharing","लाइव साझाकरण की प्रतीक्षा"))
            .setContentText(NetworkUi.words(this,"Tap to open the Bluetooth map.","ब्लूटूथ नक्शा खोलने के लिए टैप करें।"))
            .setOngoing(true).setContentIntent(open).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(0, NetworkUi.words(this,"Stop","बंद करें"), stop).build()
    }

    private fun clear() {
        main.removeCallbacks(tick)
        if (listening) runCatching { manager.removeUpdates(this) }
        listening = false
        sentAt = null
        liveNotification = false
        val id = session
        val s = current()
        if (id != null && s != null && s.phase in listOf(LivePhase.WAITING, LivePhase.ACTIVE)) MeshRuntime.bluetooth?.stopLive(id, s.round)
        session = null
    }
    private fun end() { clear(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
    override fun onDestroy() { clear(); super.onDestroy() }

    companion object {
        private const val ID = 7003
        private const val STOP = "org.emergencynetwork.app.STOP_LIVE_MAP"
        const val OPEN_MAP = "org.emergencynetwork.app.OPEN_LIVE_MAP"
        private const val SESSION = "session"
        private const val ROUND = "round"
        fun agree(c: Context, peer: MapPeer) {
            c.startForegroundService(Intent(c, LiveLocationService::class.java)
                .putExtra(SESSION, peer.sessionId).putExtra(ROUND, peer.live?.round?.toString()))
        }
    }
}
