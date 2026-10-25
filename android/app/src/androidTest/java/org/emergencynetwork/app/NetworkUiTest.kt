package org.emergencynetwork.app

import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.emergencynetwork.app.hazards.HazardActivity
import org.emergencynetwork.app.hazards.HazardBridge
import org.emergencynetwork.app.peer.PeerActivity
import org.junit.Assert.*
import org.junit.Test

class NetworkUiTest {
    @org.junit.Before fun setUpProfile(){UiProfileFixture.ensure()}
    private fun all(v:View):List<View> = listOf(v)+(if(v is ViewGroup)(0 until v.childCount).flatMap{all(v.getChildAt(it))} else emptyList())
    @Test fun primaryActionIsVisibleAndHazardTabPreservesTheSharingSession() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val monitor=instrumentation.addMonitor(HazardActivity::class.java.name,null,false)
        var hazard:HazardActivity?=null
        try {
            ActivityScenario.launch(PeerActivity::class.java).use { scenario ->
                val deadline=SystemClock.elapsedRealtime()+20_000;var ready=false
                while(!ready && SystemClock.elapsedRealtime()<deadline) {
                    scenario.onActivity{a->ready=all(a.window.decorView).filterIsInstance<TextView>().any{it.text.startsWith("This device key")}}
                    if(!ready)SystemClock.sleep(100)
                }
                assertTrue("Native identity did not load",ready)
                val identity=HazardBridge.withSession{it.signer.actor}
                scenario.onActivity { a ->
                    val views=all(a.window.decorView)
                    assertTrue(views.filterIsInstance<Button>().single{it.text=="New report for the connected group"}.isShown)
                    assertFalse("Private device key should start collapsed",views.filterIsInstance<TextView>().first{it.text.startsWith("This device key")}.isShown)
                    views.filterIsInstance<Button>().single{it.text=="Hazards"}.performClick()
                }
                hazard=instrumentation.waitForMonitorWithTimeout(monitor,10_000) as HazardActivity?
                assertNotNull(hazard)
                instrumentation.runOnMainSync {
                    val views=all(hazard!!.window.decorView)
                    assertTrue(views.filterIsInstance<Button>().single{it.text=="Report a hazard to the group"}.isShown)
                    val path=views.filterIsInstance<EditText>().first{it.hint.toString().startsWith("Path A:")}
                    assertFalse("Advanced coordinate input should start collapsed",path.isShown)
                    views.filterIsInstance<Button>().single{it.text=="+  Assess a proposed path"}.performClick()
                    assertTrue("Path tools must be reachable",path.isShown)
                }
                assertEquals("Tab navigation must preserve the original session identity",identity,HazardBridge.withSession{it.signer.actor})
                instrumentation.runOnMainSync{hazard!!.finish()};hazard=null
            }
        } finally {
            hazard?.let{a->instrumentation.runOnMainSync{a.finish()}}
            instrumentation.removeMonitor(monitor)
        }
    }
}
