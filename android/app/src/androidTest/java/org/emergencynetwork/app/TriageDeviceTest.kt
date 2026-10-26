package org.emergencynetwork.app

import android.content.*
import android.os.SystemClock
import android.view.*
import android.widget.*
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.emergencynetwork.app.peer.*
import org.emergencynetwork.app.triage.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class TriageDeviceTest {
    private val base get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun all(v:View):List<View> = listOf(v)+if(v is ViewGroup)(0 until v.childCount).flatMap{all(v.getChildAt(it))}else emptyList()
    private fun isolated():Context {val id="triage-${UUID.randomUUID()}";val dir=java.io.File(base.cacheDir,id).apply{mkdirs()};return object:ContextWrapper(base){override fun getApplicationContext():Context=this;override fun getFilesDir()=dir;override fun getSharedPreferences(n:String,m:Int)=base.getSharedPreferences("$id-$n",m)}}
    private val yellow="T1|ADULT|N|Y|U|N|Y|Y|N|Y|1|1"
    private fun select(position:Int)=object:androidx.test.espresso.ViewAction {
        override fun getConstraints()=androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom(Spinner::class.java)
        override fun getDescription()="Select a visible triage answer"
        override fun perform(controller:androidx.test.espresso.UiController,view:View){(view as Spinner).setSelection(position);controller.loopMainThreadUntilIdle()}
    }
    @Test fun explicitWizardAnswersSaveASignedGreenTagAndUpdateCensus() {
        UiProfileFixture.ensure();base.getSharedPreferences("triage_ui",Context.MODE_PRIVATE).edit().putInt("language",0).commit()
        val before=PeerSession(base).snapshot().map{it.id}.toSet()
        ActivityScenario.launch(PeerActivity::class.java).use{scenario->
            val deadline=SystemClock.elapsedRealtime()+15000;var ready=false
            while(!ready&&SystemClock.elapsedRealtime()<deadline){scenario.onActivity{ready=all(it.window.decorView).filterIsInstance<TextView>().any{v->v.text.toString().startsWith("Casualty tags:")}};if(!ready)SystemClock.sleep(100)}
            assertTrue(ready)
            scenario.onActivity{a->all(a.window.decorView).filterIsInstance<Button>().first{it.text.toString().contains("Casualty tracking")}.performClick();val controls=all(a.window.decorView).filterIsInstance<Button>();val newTag=controls.first{it.text.toString()=="New casualty assessment"};if(!newTag.isShown)controls.first{it.text.toString().contains("Casualty census & tags")}.performClick();newTag.performClick()}
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withContentDescription("Age bracket")).perform(select(1))
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("I am trained in adult START (self-declared)")).perform(androidx.test.espresso.action.ViewActions.scrollTo(),object:androidx.test.espresso.ViewAction {
                override fun getConstraints()=androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom(CheckBox::class.java)
                override fun getDescription()="Select explicit self-declared training checkbox"
                override fun perform(controller:androidx.test.espresso.UiController,view:View){view.performClick();controller.loopMainThreadUntilIdle()}
            })
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withContentDescription("1 · Can the person walk?")).perform(select(1))
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("GREEN · Minor")).check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()))
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Review tag")).perform(androidx.test.espresso.action.ViewActions.click())
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Sign and save")).perform(androidx.test.espresso.action.ViewActions.click())
            val savedDeadline=SystemClock.elapsedRealtime()+10000;var added:PeerEvent?=null
            while(added==null&&SystemClock.elapsedRealtime()<savedDeadline){added=PeerSession(base).snapshot().firstOrNull{it.id !in before&&it.kind=="CASUALTY_TRIAGE"};if(added==null)SystemClock.sleep(100)}
            assertNotNull(added);assertTrue(added!!.verified());assertEquals("GREEN",added!!.level);assertEquals("WALKING",TriageNative.evaluate(added!!.text,base.filesDir).getString("reason"))
            scenario.onActivity{a->assertTrue(all(a.window.decorView).filterIsInstance<TextView>().any{it.text.toString().startsWith("Casualty tags:")})}
        }
    }
    @Test fun realJniClinicalBranchesAndPediatricGate(){val examples=mapOf(yellow to "YELLOW","T1|ADULT|Y|U|U|U|U|U|N|Y|1|1" to "GREEN","T1|ADULT|N|N|U|U|U|U|N|Y|1|1" to "UNASSESSED","T1|ADULT|N|N|Y|U|U|U|N|Y|1|1" to "RED","T1|ADULT|N|N|N|U|U|U|N|Y|1|1" to "BLACK","T1|CHILD|Y|U|U|U|U|U|N|Y|1|1" to "UNASSESSED");examples.forEach{(wire,expected)->assertEquals(expected,TriageNative.evaluate(wire,base.filesDir).getString("level"))}}
    @Test fun durableSignedMeshCensusAndFrameRoundTrip(){val c=isolated();val s=PeerSession(c,"triage-test-${UUID.randomUUID()}");s.publish("CASUALTY_TRIAGE",text=yellow,level="YELLOW");val root=s.snapshot().single();s.receive(PeerEvent.decode(root.encode()));assertEquals(1,s.snapshot().size);s.publish("TRIAGE_UPDATE",root.id,root.id,"T1|ADULT|Y|U|U|U|U|U|Y|Y|1|2",level="GREEN");val census=TriageNative.census(PeerSession(c,"triage-test-unused").snapshot(),c.filesDir);assertEquals(1,census.getInt("total_casualties"));assertEquals(1,census.getInt("green_minor"));assertEquals(0,census.getInt("yellow_delayed"));assertEquals(1,census.getInt("trapped_count"));assertEquals(0,census.getInt("pending_or_rejected"));val receiver=PeerSession(isolated(),"triage-receiver-${UUID.randomUUID()}");val update=s.snapshot().last();receiver.receive(PeerEvent.decode(update.encode()));assertEquals(0,TriageNative.census(receiver.snapshot(),c.filesDir).getInt("total_casualties"));receiver.receive(PeerEvent.decode(root.encode()));receiver.receive(PeerEvent.decode(root.encode()));val synced=TriageNative.census(receiver.snapshot(),c.filesDir);assertEquals(1,synced.getInt("total_casualties"));assertEquals(1,synced.getInt("green_minor"));assertEquals(0,synced.getInt("pending_or_rejected"));assertEquals(census.toString(),synced.toString())}
    @Test fun hubShowsCensusAndWizardStartsWithoutInventingAnswers(){UiProfileFixture.ensure();ActivityScenario.launch(PeerActivity::class.java).use{scenario->val deadline=SystemClock.elapsedRealtime()+15000;var ready=false;while(!ready&&SystemClock.elapsedRealtime()<deadline){scenario.onActivity{ready=all(it.window.decorView).filterIsInstance<TextView>().any{v->v.text.toString().startsWith("Casualty tags:")}};if(!ready)SystemClock.sleep(100)};assertTrue(ready);scenario.onActivity{a->all(a.window.decorView).filterIsInstance<Button>().first{it.text.toString().contains("Casualty tracking")}.performClick();val panel=all(a.window.decorView).filterIsInstance<Button>().first{it.text.toString().contains("Casualty census & tags")};panel.performClick();all(a.window.decorView).filterIsInstance<Button>().first{it.text.toString()=="New casualty assessment"}.performClick()};androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("UNASSESSED · Trained review needed")).check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Cancel")).perform(androidx.test.espresso.action.ViewActions.click())}}
}
