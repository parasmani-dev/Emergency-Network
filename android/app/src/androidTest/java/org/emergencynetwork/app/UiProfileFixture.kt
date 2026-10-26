package org.emergencynetwork.app

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import org.emergencynetwork.app.peer.PeerSession
import org.emergencynetwork.app.profile.LocalAccess
import org.emergencynetwork.app.alerts.StageNotifications

/** Instrumentation-only fixture, never part of the installed production code. */
object UiProfileFixture {
    fun ensure() {
        val c=InstrumentationRegistry.getInstrumentation().targetContext
        LocalAccess.configure(c,false)
        StageNotifications(c).setEnabled(false)
        val s=org.emergencynetwork.app.peer.MeshRuntime.session(c)
        if(s.profile()==null)s.saveProfile("TEST User","BOTH")
    }
}
