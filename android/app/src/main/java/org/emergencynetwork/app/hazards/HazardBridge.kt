package org.emergencynetwork.app.hazards

import android.os.Handler
import android.os.Looper
import org.emergencynetwork.app.peer.PeerSession
import java.util.concurrent.CopyOnWriteArraySet

/** Uses the exact live peer session. Never opens a competing journal writer. */
object HazardBridge {
    private var active:PeerSession?=null
    private val observers=CopyOnWriteArraySet<()->Unit>()
    private val main=Handler(Looper.getMainLooper())
    @Synchronized fun attach(session:PeerSession){active=session;changed()}
    @Synchronized fun detach(session:PeerSession?){if(active===session){active=null;changed()}}
    @Synchronized fun <T> withSession(block:(PeerSession)->T):T=block(checkNotNull(active){"Peer session closed. Return to the Bluetooth screen before sharing hazards."})
    fun observe(observer:()->Unit){observers+=observer}
    fun remove(observer:()->Unit){observers-=observer}
    fun changed(){observers.forEach { observer->main.post{if(observers.contains(observer))observer()} }}
}
