package org.emergencynetwork.app.alerts

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import org.emergencynetwork.app.R
import org.emergencynetwork.app.peer.*

/** Redacted lock-screen notifications. Channel/user/DND sound preferences always win. */
class StageNotifications(context:Context) {
    companion object {private val alertLock=Any()}
    private val c=context.applicationContext
    private val prefs=c.getSharedPreferences("stage_alerts",Context.MODE_PRIVATE)
    private val manager=c.getSystemService(NotificationManager::class.java)
    init {channels()}
    fun enabled()=prefs.getBoolean("enabled",false)
    fun setEnabled(value:Boolean){check(prefs.edit().putBoolean("enabled",value).commit());if(!value)manager.cancelAll()}
    fun permitted()=Build.VERSION.SDK_INT<33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED
    fun test():Boolean {
        if(!enabled() || !permitted() || !manager.areNotificationsEnabled())return false
        manager.notify("test-alert",0,NotificationCompat.Builder(c,"emergency_stages_v1")
            .setSmallIcon(R.drawable.ic_notification).setContentTitle("Test alert — no incident")
            .setContentText("Notification sound test. Nothing is sent to other phones.")
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setAutoCancel(true).build())
        return true
    }
    fun linkCountChanged(count:Int) {
        synchronized(alertLock) {
        val previous=prefs.getInt("connections",0)
        prefs.edit().putInt("connections",count).apply()
        if(count==previous || !enabled() || !permitted() || !manager.areNotificationsEnabled())return
        val now=SystemClock.elapsedRealtime();val last=prefs.getLong("last_sound_elapsed",-10_000)
        val audible=now<last || now-last>=5_000
        val hi=c.resources.configuration.locales[0].language=="hi"
        val open=PendingIntent.getActivity(c,0,Intent(c,PeerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify("bluetooth-links",0,NotificationCompat.Builder(c,"emergency_stages_v1")
            .setSmallIcon(R.drawable.ic_notification).setContentTitle(if(hi)"ब्लूटूथ कनेक्शन बदला" else "Bluetooth connection changed")
            .setContentText(if(hi)"सीधा जुड़ाव: $count फ़ोन। प्राप्ति या बचाव की पुष्टि नहीं।" else "$count direct phone link(s). This does not confirm delivery or rescue.")
            .setContentIntent(open).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_SECRET).setSilent(!audible).build())
        if(audible)prefs.edit().putLong("last_sound_elapsed",now).apply()
        }
    }
    fun channels() {
        fun channel(id:String,name:String,importance:Int,sound:Boolean) {
            val value=NotificationChannel(id,name,importance).apply {
                lockscreenVisibility=Notification.VISIBILITY_PRIVATE
                if(sound)setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()) else setSound(null,null)
                enableVibration(sound)
            };manager.createNotificationChannel(value)
        }
        channel("emergency_stages_v1","Help request and lifecycle updates",NotificationManager.IMPORTANCE_DEFAULT,true)
        channel("emergency_hazards_v1","Hazards and urgent requests",NotificationManager.IMPORTANCE_HIGH,true)
        channel("emergency_receipts_v1","Storage receipts",NotificationManager.IMPORTANCE_LOW,false)
    }
    fun committed(before:List<PeerEvent>,beforeViews:List<IncidentView>,after:List<PeerEvent>,afterViews:List<IncidentView>) {
        synchronized(alertLock) {
        if(!enabled() || !permitted() || !manager.areNotificationsEnabled())return
        val changes=StagePolicy.changes(before,beforeViews,after,afterViews)
        if(changes.isEmpty())return
        val sent=prefs.getStringSet("delivered",emptySet()).orEmpty().toMutableSet()
        val fresh=changes.filter{it.id !in sent};if(fresh.isEmpty())return
        // Persist before posting: a restart must not replay an audible batch.
        sent.addAll(fresh.map{it.id});check(prefs.edit().putStringSet("delivered",sent.takeLastBounded(512).toSet()).commit())
        val hi=c.resources.configuration.locales[0].language=="hi"
        val now=SystemClock.elapsedRealtime();val last=prefs.getLong("last_sound_elapsed",-10_000)
        val audible=now<last || now-last>=5_000
        val soundIndex=fresh.indexOfFirst{it.urgent}.takeIf{it>=0}?:fresh.indexOfFirst{it.kind!="RECEIPT"}
        val shown=prefs.getStringSet("shown",emptySet()).orEmpty().toMutableSet()
        fresh.forEachIndexed { index,a ->
            val channel=if(a.urgent) "emergency_hazards_v1" else if(a.kind=="RECEIPT") "emergency_receipts_v1" else "emergency_stages_v1"
            val intent=Intent(c,PeerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val open=PendingIntent.getActivity(c,0,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val generic=if(hi)"विवरण के लिए ऐप अनलॉक करें। बयान और प्राप्ति बचाव का प्रमाण नहीं हैं।" else "Unlock the app for details. Statements and receipts do not prove rescue."
            val public=NotificationCompat.Builder(c,channel).setSmallIcon(R.drawable.ic_notification).setContentTitle("Emergency Network").setContentText(if(hi)"नया समूह अपडेट" else "New group update").build()
            val notification=NotificationCompat.Builder(c,channel).setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(StagePolicy.title(a.kind,hi)).setContentText(generic).setContentIntent(open)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public).setAutoCancel(true)
                .setGroup("emergency-network-events").setOnlyAlertOnce(true)
                .setSilent(!audible || index!=soundIndex || a.kind=="RECEIPT").build()
            manager.notify(a.id,0,notification);shown.add(a.id)
            while(shown.size>32){val oldest=shown.first();shown.remove(oldest);manager.cancel(oldest,0)}
        }
        prefs.edit().putStringSet("shown",shown).apply()
        if(audible && fresh.any{it.kind!="RECEIPT"})prefs.edit().putLong("last_sound_elapsed",now).apply()
        }
    }
    private fun <T> Set<T>.takeLastBounded(n:Int)=toList().takeLast(n)
}
