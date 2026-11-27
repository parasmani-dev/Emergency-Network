package org.emergencynetwork.app.peer

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.os.Handler
import android.os.Looper
import org.emergencynetwork.app.hazards.HazardBridge
import org.emergencynetwork.app.alerts.StageNotifications

/** One journal writer and service-owned radio. UI lock protects viewing, not explicitly started relaying. */
object MeshRuntime {
    private val main=Handler(Looper.getMainLooper())
    @Volatile private var active:PeerSession?=null
    @Volatile var bluetooth:BluetoothPeers?=null
        private set
    @Volatile var status="Bluetooth sharing stopped."
        private set
    var uiOwner:Any?=null
    var observer:(()->Unit)?=null
    var onMapPin: ((String) -> Unit)? = null
    var approval:((BluetoothDevice,String,(Boolean)->Unit)->Unit)?=null
    var extraOutgoing:((PeerEvent,String?)->Unit)?=null
    @Synchronized fun session(context:Context):PeerSession {
        active?.let{return it}
        return PeerSession(context.applicationContext).also { s ->
            active=s
            s.changed={HazardBridge.changed();main.post{observer?.invoke()}}
            s.meshOutgoing={e,source->bluetooth?.broadcast(e,source);extraOutgoing?.invoke(e,source)}
            HazardBridge.attach(s)
        }
    }
    @SuppressLint("MissingPermission") @Synchronized fun start(context:Context,auto:Boolean) {
        if(bluetooth?.isRunning()==true){if(auto)bluetooth?.reconnectApproved();return}
        bluetooth?.close();bluetooth=null
        val s=session(context);require(s.profile()!=null){"Set up your profile first"}
        val adapter=checkNotNull(context.getSystemService(BluetoothManager::class.java)?.adapter)
        require(adapter.isEnabled){"Enable Bluetooth first"}
        val remembered=RememberedPhones(context.applicationContext)
        val radio=BluetoothPeers(adapter,{s.snapshot()},{e,source->s.receive(e,source)},
            {message->status=message;main.post{observer?.invoke()};runCatching{StageNotifications(context).linkCountChanged(bluetooth?.count()?:0)}},
            {device,actor,reply->main.post{val ui=approval;if(ui==null)reply(false)else ui(device,actor,reply)}},
            signer=s.signer,remembered=remembered.snapshot(),authenticated={remembered.remember(it)},
            pinAvailable={id -> main.post { onMapPin?.invoke(id) }})
        bluetooth=radio
        try{radio.start(auto)}catch(e:Exception){radio.close();bluetooth=null;throw e}
    }
    @Synchronized fun stop(){bluetooth?.close();bluetooth=null;status="Bluetooth sharing stopped. Saved history retained.";main.post{observer?.invoke()}}
}
