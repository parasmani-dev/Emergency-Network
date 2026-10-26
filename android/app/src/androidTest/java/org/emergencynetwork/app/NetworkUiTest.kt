package org.emergencynetwork.app

import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.emergencynetwork.app.hazards.HazardActivity
import org.emergencynetwork.app.hazards.HazardBridge
import org.emergencynetwork.app.peer.PeerActivity
import org.emergencynetwork.app.ui.NetworkUi
import com.google.android.material.button.MaterialButton
import org.junit.Assert.*
import org.junit.Test

class NetworkUiTest {
    @org.junit.Before fun profile(){UiProfileFixture.ensure()}
    private fun all(v:View):List<View> = listOf(v)+(if(v is ViewGroup)(0 until v.childCount).flatMap{all(v.getChildAt(it))} else emptyList())
    private fun ready(){val end=SystemClock.elapsedRealtime()+20000;while(SystemClock.elapsedRealtime()<end){if(runCatching{HazardBridge.withSession{it.signer.actor.isNotBlank()}}.getOrDefault(false))return;SystemClock.sleep(100)};fail("Session did not load")}
    @Test fun hubKeepsAdvancedToolsCollapsedAndRealActionsAccessible(){
        ActivityScenario.launch(PeerActivity::class.java).use { scenario ->
            ready()
            scenario.onActivity { a ->
                val buttons=all(a.window.decorView).filterIsInstance<Button>()
                assertTrue(buttons.single{it.text.toString()=="Report a need"}.isShown)
                assertTrue(buttons.single{it.text.toString()=="Offer help"}.isShown)
                val bluetooth=buttons.single{it.text.toString()=="Bluetooth sharing"}
                assertFalse(bluetooth.isShown)
                buttons.single{it.text.toString().contains("Network & devices")}.performClick()
                assertTrue(bluetooth.isShown)
                assertTrue(buttons.single{it.text.toString()=="Wi-Fi sharing"}.isShown)
                assertTrue(buttons.single{it.text.toString()=="Share reports with relief officials"}.isShown)
                val red=buttons.first{it.contentDescription?.toString()?.startsWith("RED · Immediate:")==true}
                assertFalse(red.isShown)
                buttons.single{it.text.toString().contains("Casualty tracking")}.performClick()
                assertTrue(red.isShown)
                for(label in listOf("Hub","Hazards","Local only","Command")){
                    val nav=buttons.single{it.text.toString()==label} as MaterialButton
                    assertNotNull(nav.icon)
                    assertTrue(nav.height>=NetworkUi.dp(a,48))
                    assertEquals(label=="Hub",nav.isSelected)
                }
                assertFalse(all(a.window.decorView).filterIsInstance<TextView>().any{it.text.toString()=="● OFFLINE"})
            }
        }
    }
    @Test fun navigationRetainsSessionAndReachesHazards(){
        val inst=InstrumentationRegistry.getInstrumentation()
        val monitor=inst.addMonitor(HazardActivity::class.java.name,null,false)
        var hazard:HazardActivity?=null
        try {ActivityScenario.launch(PeerActivity::class.java).use { scenario ->
            ready();val actor=HazardBridge.withSession{it.signer.actor}
            scenario.onActivity{a->all(a.window.decorView).filterIsInstance<Button>().single{it.text.toString()=="Hazards"}.performClick()}
            hazard=inst.waitForMonitorWithTimeout(monitor,10000) as HazardActivity?
            assertNotNull(hazard)
            assertEquals(actor,HazardBridge.withSession{it.signer.actor})
            inst.runOnMainSync{assertTrue(all(hazard!!.window.decorView).filterIsInstance<Button>().single{it.text.toString()=="Hazards"}.isSelected);hazard!!.finish()};hazard=null
        }} finally {hazard?.let{a->inst.runOnMainSync{a.finish()}};inst.removeMonitor(monitor)}
    }
}
