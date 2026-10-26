package org.emergencynetwork.app.peer

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import org.emergencynetwork.app.R

/** Explicitly started foreground sharing. No boot restart or implicit background approval. */
class MeshSharingService:Service() {
    companion object { const val STOP="org.emergencynetwork.app.STOP_SHARING"; const val ID=7001; @Volatile var running=false; private set }
    private var wake:android.os.PowerManager.WakeLock?=null
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        if(intent?.action==STOP){stopSelf();return START_NOT_STICKY}
        val manager=getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("mesh_sharing_v1","Background Bluetooth sharing",NotificationManager.IMPORTANCE_LOW))
        val open=PendingIntent.getActivity(this,0,Intent(this,PeerActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop=PendingIntent.getService(this,1,Intent(this,MeshSharingService::class.java).setAction(STOP),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification=NotificationCompat.Builder(this,"mesh_sharing_v1").setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Emergency Network · Bluetooth sharing")
            .setContentText("Approved phones can exchange reports while the app is closed. Tap Stop to disconnect.")
            .setContentIntent(open).addAction(0,"Stop sharing",stop).setOngoing(true).setVisibility(NotificationCompat.VISIBILITY_PUBLIC).build()
        try {
            if(Build.VERSION.SDK_INT>=29)startForeground(ID,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)else startForeground(ID,notification)
            if(wake==null)wake=getSystemService(android.os.PowerManager::class.java).newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK,"EmergencyNetwork:BluetoothRelay").apply{setReferenceCounted(false);acquire()}
            running=true
            MeshRuntime.start(applicationContext,intent?.getBooleanExtra("reconnect",true)?:true)
        }catch(_:Exception){MeshRuntime.stop();stopSelf()}
        return START_NOT_STICKY
    }
    override fun onDestroy(){wake?.let{if(it.isHeld)it.release()};wake=null;running=false;MeshRuntime.stop();stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy()}
}
