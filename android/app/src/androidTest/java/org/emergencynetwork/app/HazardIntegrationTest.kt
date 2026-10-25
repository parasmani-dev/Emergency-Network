package org.emergencynetwork.app

import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.*
import androidx.test.espresso.matcher.ViewMatchers.*
import org.emergencynetwork.app.hazards.*
import org.emergencynetwork.app.peer.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.KeyStore
import java.util.UUID

class HazardIntegrationTest {
    @org.junit.Before fun setUpProfile(){UiProfileFixture.ensure()}
    private fun context(name:String):Context {
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val folder=File(base.cacheDir,name).apply{mkdirs()}
        return object:ContextWrapper(base) {
            override fun getFilesDir()=folder
            override fun getSharedPreferences(n:String,mode:Int)=base.getSharedPreferences("$name-$n",mode)
        }
    }
    @Test fun signedHazardsAndUpdatesSyncAndClearanceNeverReopensAcrossAndroidStores() {
        val suffix=UUID.randomUUID().toString();val ca=context("hazard-a-$suffix");val cb=context("hazard-b-$suffix")
        val ka="hazard-test-a-$suffix";val kb="hazard-test-b-$suffix"
        try {
            val a=PeerSession(ca,ka);val b=PeerSession(cb,kb)
            a.outgoing={b.receive(PeerEvent.decode(it.encode()))};b.outgoing={a.receive(PeerEvent.decode(it.encode()))}
            val now=System.currentTimeMillis()
            val p=GeoEstimate(0.0,0.005,20.0,now,FixSource.MANUAL)
            val hazard=HazardObservation(p,50.0,HazardKind.FLOOD,Restriction.BLOCK,now)
            a.publish("HAZARD",text="TEST hazard across stores",detail=hazard.detail(),level=hazard.level())
            val root=HazardHistory.groups(b.snapshot()).single().root
            b.publish("HAZARD_CLEAR",root.incident,root.id,"Unverified all clear")
            val update=hazard.copy(location=p.copy(latitude=0.03))
            a.publish("HAZARD_UPDATE",root.incident,root.id,"Updated coordinates do not erase original",update.detail(),update.level())
            val route=RouteCandidate("Candidate",listOf(GeoEstimate(0.0,0.0,5.0,now,FixSource.GPS),GeoEstimate(0.0,0.01,5.0,now,FixSource.GPS)))
            for(session in listOf(a,b,PeerSession(cb,kb))) {
                val groups=HazardHistory.groups(session.snapshot());assertEquals(1,groups.size)
                assertEquals(2,groups.single().observations.size);assertEquals(1,groups.single().clearClaims.size)
                assertEquals(AssessmentStatus.HOLD_REPORTED_HAZARD,HazardRouteAssessment.assess(route,groups,now).status)
            }
        } finally {
            val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)};store.deleteEntry(ka);store.deleteEntry(kb)
            ca.filesDir.listFiles()?.forEach{it.delete()};ca.filesDir.delete();cb.filesDir.listFiles()?.forEach{it.delete()};cb.filesDir.delete()
        }
    }
    @Test fun actualHazardScreenSharesObservationAndAssessesWithoutGPSPermission() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        fun all(v:View):List<View> = listOf(v)+(if(v is ViewGroup)(0 until v.childCount).flatMap{all(v.getChildAt(it))} else emptyList())
        val monitor=instrumentation.addMonitor(HazardActivity::class.java.name,null,false)
        var hazard:HazardActivity?=null
        try {
            ActivityScenario.launch(PeerActivity::class.java).use { scenario ->
                val deadline=SystemClock.elapsedRealtime()+20_000;var ready=false
                while(!ready && SystemClock.elapsedRealtime()<deadline) {
                    scenario.onActivity { a->ready=all(a.window.decorView).filterIsInstance<TextView>().any{it.text.toString().startsWith("This device key")}}
                    if(!ready)SystemClock.sleep(100)
                }
                assertTrue(ready)
                scenario.onActivity{a->all(a.window.decorView).filterIsInstance<Button>().first{it.text.toString()=="Hazards"}.performClick()}
                hazard=instrumentation.waitForMonitorWithTimeout(monitor,10_000) as HazardActivity?
                assertNotNull("Real hazard screen did not open",hazard)
                onView(withText("Report a hazard to the group")).perform(click())
                val marker="HAZARD UI TEST ${UUID.randomUUID()}"
                onView(withHint("What did you observe? Landmark and uncertainty")).perform(replaceText(marker))
                onView(withHint("Latitude (optional) / अक्षांश (वैकल्पिक)")).perform(scrollTo(),replaceText("0"))
                onView(withHint("Longitude (optional) / देशांतर (वैकल्पिक)")).perform(scrollTo(),replaceText("0.005"))
                onView(withHint("Uncertainty metres, or ? / अनिश्चितता मीटर या ?")).perform(scrollTo(),replaceText("20"))
                onView(withHint("Hazard observed minutes ago (0 = now, ? = unknown)")).perform(scrollTo(),replaceText("0"),closeSoftKeyboard())
                onView(withText("Save and share observation")).perform(click())
                val saved=SystemClock.elapsedRealtime()+20_000;var stored=false
                while(!stored && SystemClock.elapsedRealtime()<saved) {
                    stored=runCatching{HazardBridge.withSession{it.snapshot().any{e->e.kind=="HAZARD" && e.text==marker}}}.getOrDefault(false)
                    if(!stored)SystemClock.sleep(100)
                }
                assertTrue("UI observation was not persisted",stored)
                onView(withText("+  Assess a proposed path")).perform(scrollTo(),click())
                onView(withHint("Path A: lat,lon,uncertainty — one point per line")).perform(scrollTo(),replaceText("0,0,5\n0,0.01,5"),closeSoftKeyboard())
                onView(withText("Assess / compare paths")).perform(scrollTo(),click())
                val assessed=SystemClock.elapsedRealtime()+20_000;var held=false
                while(!held && SystemClock.elapsedRealtime()<assessed) {
                    instrumentation.runOnMainSync{held=all(hazard!!.window.decorView).filterIsInstance<TextView>().any{it.text.toString().contains("HOLD REPORTED HAZARD")}}
                    if(!held)SystemClock.sleep(100)
                }
                assertTrue("Manual path assessment did not explain the reported block",held)
                instrumentation.runOnMainSync{hazard!!.finish()};hazard=null
            }
        } finally {
            hazard?.let{a->instrumentation.runOnMainSync{a.finish()}}
            instrumentation.removeMonitor(monitor)
        }
    }
}
