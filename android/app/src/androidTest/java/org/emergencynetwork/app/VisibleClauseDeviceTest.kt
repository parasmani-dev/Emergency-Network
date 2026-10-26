package org.emergencynetwork.app

import android.os.SystemClock
import android.view.*
import android.widget.*
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.espresso.action.ViewActions.*
import org.emergencynetwork.app.peer.*
import org.emergencynetwork.app.hazards.HazardBridge
import org.emergencynetwork.app.nativecore.*
import org.junit.Assert.*
import org.junit.Test

class VisibleClauseDeviceTest {
    private val raw="ground floor is flooded with water no medical assistance needed"
    private val base get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun all(v:View):List<View> = listOf(v)+if(v is ViewGroup)(0 until v.childCount).flatMap{all(v.getChildAt(it))}else emptyList()
    private fun waitFor(check:()->Boolean){val end=SystemClock.elapsedRealtime()+15000;while(!check()&&SystemClock.elapsedRealtime()<end)SystemClock.sleep(100);assertTrue(check())}
    @Test fun exactSentenceGetsSeparateFloodObservationAndNegatedMedicalNeedThroughJni(){
        val p=NativeCore.analyze(raw,base.filesDir);assertEquals(2,p.getJSONArray("clauses").length())
        val summary=ClausePresentation.summary(p,false);assertTrue(summary.contains("observation"));assertTrue(summary.contains("Medical assistance: not needed"));assertFalse(summary.contains(raw))
        assertFalse(ClausePresentation.format(p,false).contains("ground floor is flooded with water"))
        for(text in listOf("ground floor par paani bhar gaya hai medical assistance nahi chahiye","भूतल पर पानी भर गया है चिकित्सा सहायता नहीं चाहिए")){val analysis=NativeCore.analyze(text,base.filesDir);assertEquals(2,analysis.getJSONArray("clauses").length());assertTrue(ClausePresentation.summary(analysis,true).contains("नहीं चाहिए"))}
        val unavailable=ClausePresentation.summary(NativeCore.analyze("I have no medical assistance",base.filesDir),false);assertFalse(unavailable.contains("not needed"))
    }
    @Test fun interpretationAppearsAutomaticallyWhileTypingAndOnSavedReportCard(){
        UiProfileFixture.ensure()
        ActivityScenario.launch(PeerActivity::class.java).use{scenario->
            waitFor{runCatching{HazardBridge.withSession{it.signer.actor.isNotBlank()}}.getOrDefault(false)}
            scenario.onActivity{a->all(a.window.decorView).filterIsInstance<Button>().single{it.text.toString()=="New report for the connected group"}.performClick()}
            onView(withHint("What happened? English / Hindi / Hinglish")).perform(replaceText(raw),closeSoftKeyboard())
            // Do not press any preview button. The debounce must update the actual dialog.
            waitFor{runCatching{onView(withSubstring("Medical assistance: not needed")).check{view,error->if(error!=null)throw error;assertTrue((view as TextView).text.contains("observation"))};true}.getOrDefault(false)}
            onView(withText("Save and share")).perform(click())
            waitFor{runCatching{HazardBridge.withSession{s->s.views().any{it.report.text==raw}}}.getOrDefault(false)}
            waitFor{var visible=false;scenario.onActivity{a->visible=all(a.window.decorView).filterIsInstance<TextView>().any{it.text.toString().startsWith("Understood clauses — confirm with reporter:")&&it.text.contains("Medical assistance: not needed")}};visible}
            scenario.onActivity{a->
                val texts=all(a.window.decorView).filterIsInstance<TextView>()
                assertFalse("Original wording must stay collapsed",texts.any{it.text.toString()==raw&&it.isShown})
                assertFalse(texts.any{it.text.toString().contains("Direct peer connections")})
            }
            val report=HazardBridge.withSession{s->s.views().first{it.report.text==raw}.report};assertEquals(raw,report.text);assertTrue(report.verified())
        }
    }

    @Test fun allBundledDemoInputsUseRealJniAndKeepNegationWithoutRepeatingSource(){
        for((i,text) in DemoSentences.examples.withIndex()){
            val a=NativeCore.analyze(text,base.filesDir)
            assertEquals(if(i==2)2 else 3,a.getJSONArray("clauses").length())
            val summary=ClausePresentation.summary(a,false)
            assertTrue(summary.contains("Medical assistance: not needed"))
            assertFalse(summary.contains(text))
            assertTrue(summary.contains("observation"))
            if(i<2)assertTrue(summary.contains("Boat transport: need mentioned"))
            assertFalse(summary.contains("Needs clarification:"))
        }
        val unknown="नया अज्ञात उपकरण"
        assertTrue(ClausePresentation.summary(NativeCore.analyze(unknown,base.filesDir),false).contains(unknown))
    }
}
