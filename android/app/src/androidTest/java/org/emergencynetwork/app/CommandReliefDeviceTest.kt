package org.emergencynetwork.app

import android.content.*
import android.os.SystemClock
import android.view.*
import android.widget.*
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.espresso.action.ViewActions.*
import org.emergencynetwork.app.peer.*
import org.emergencynetwork.app.authority.*
import org.emergencynetwork.app.nativecore.*
import org.emergencynetwork.app.hazards.HazardBridge
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.KeyStore
import java.util.UUID

class CommandReliefDeviceTest {
    @org.junit.Before fun setup(){UiProfileFixture.ensure()}
    private val base get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun all(v:View):List<View> = listOf(v)+if(v is ViewGroup)(0 until v.childCount).flatMap{all(v.getChildAt(it))} else emptyList()
    private fun waitFor(check:()->Boolean) {val deadline=SystemClock.elapsedRealtime()+15000;while(SystemClock.elapsedRealtime()<deadline){if(check())return;SystemClock.sleep(100)};assertTrue("Timed out waiting for Android state",check())}
    private fun context(name:String)=object:ContextWrapper(base){val folder=File(base.cacheDir,name).apply{mkdirs()};override fun getFilesDir()=folder;override fun getSharedPreferences(n:String,m:Int)=base.getSharedPreferences("$name-$n",m)}
    @Test fun exactOwnerMessageHasBoatNeedAndNegatedMedicalClauseViaRealJni() {
        val text="paani ki tanki bhar gayi hai mujhe boat chahiye and medical assistance nhi chahiye"
        val analysis=NativeCore.analyze(text,base.filesDir);val clauses=analysis.getJSONArray("clauses")
        assertEquals(3,clauses.length());assertEquals("mujhe boat chahiye",clauses.getJSONObject(1).getString("text"))
        val claims=analysis.getJSONArray("extracted_claims")
        assertTrue((0 until claims.length()).any{claims.getJSONObject(it).let{c->c.getString("tag")=="BOAT_TRANSPORT" && c.getString("negation_status")=="AFFIRMED"}})
        assertTrue((0 until claims.length()).any{claims.getJSONObject(it).let{c->c.getString("tag")=="MEDICAL_ASSISTANCE" && c.getString("negation_status")=="NEGATED"}})
        assertTrue(ClausePresentation.format(analysis,false).contains("not needed"))
        val unknown=NativeCore.analyze("नया अज्ञात उपकरण",base.filesDir)
        assertTrue(unknown.getJSONArray("clauses").getJSONObject(0).getBoolean("needs_clarification"))
    }
    @Test fun withdrawalAfterCodeEntrySyncsAndAllowsReplacementAfterRestart() {
        val id=UUID.randomUUID().toString();val ca=context("withdraw-a-$id");val cb=context("withdraw-b-$id");val cc=context("withdraw-c-$id");val contexts=listOf(ca,cb,cc);val aliases=listOf("withdraw-a-$id","withdraw-b-$id","withdraw-c-$id")
        try {
            val a=PeerSession(ca,aliases[0]);val b=PeerSession(cb,aliases[1]);val c=PeerSession(cc,aliases[2]);val stores=listOf(a,b,c)
            fun sync(){repeat(2){stores.forEach{source->source.snapshot().forEach{e->stores.filter{it!==source}.forEach{it.receive(PeerEvent.decode(e.encode()))}}}}}
            a.publish("REPORT",text="TEST withdrawal recovery",level="HIGH");sync();val incident=a.views().single().report.id
            b.volunteer(incident,"TEST boat","TEST available");sync();a.assign(incident,a.views().single().volunteers.single().id);sync()
            b.arrive(incident,a.arrivalCode(incident)!!);sync();assertEquals(1,a.views().single().arrivals.size)
            assertThrows(IllegalArgumentException::class.java){a.withdraw(incident,"TEST reporter cannot impersonate helper")}
            b.withdraw(incident,"TEST boat failed; replacement needed");sync()
            assertTrue(stores.all{it.views().single().status.startsWith("NEEDS HELP AGAIN")})
            assertEquals(1,PeerSession(ca,aliases[0]).views().single().recordedArrivals.size)
            c.volunteer(incident,"TEST replacement","TEST ready");sync();a.assign(incident,a.views().single().volunteers.first{it.actor==c.signer.actor}.id);sync()
            c.arrive(incident,a.arrivalCode(incident)!!);sync();a.confirm(incident);sync();c.startCare(incident);sync();a.resolve(incident,"TEST need met by replacement");sync()
            assertTrue(stores.all{it.views().single().resolved});assertTrue(a.views().filterNot{it.resolved}.isEmpty());assertEquals(2,a.views().single().recordedArrivals.size)
        } finally {val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)};aliases.forEach{store.deleteEntry(it)};contexts.forEach{it.filesDir.listFiles()?.forEach{f->f.delete()};it.filesDir.delete()}}
    }
    @Test fun resolvedRequestLeavesActiveHubButRemainsInHistory() {
        ActivityScenario.launch(PeerActivity::class.java).use { hub ->
            waitFor{runCatching{HazardBridge.withSession{it.signer.actor.isNotBlank()}}.getOrDefault(false)}
            val marker="TEST ARCHIVE ${UUID.randomUUID()}"
            val helper=PeerSigner(java.security.KeyPairGenerator.getInstance("EC").apply{initialize(java.security.spec.ECGenParameterSpec("secp256r1"))}.generateKeyPair())
            HazardBridge.withSession { session ->
                session.publish("REPORT",text=marker,level="MEDIUM")
                val report=session.views().first{it.report.text==marker}.report
                val offer=helper.event("VOLUNTEER",report.id,report.id,"TEST capable helper","TEST ready")
                session.receive(offer);session.assign(report.id,offer.id)
                val assignment=session.views().first{it.report.id==report.id}.assignment!!
                session.receive(helper.event("ARRIVAL",report.id,assignment.id,session.arrivalCode(report.id)!!));session.confirm(report.id)
                val confirmation=session.views().first{it.report.id==report.id}.confirmations.single()
                session.receive(helper.event("CARE",report.id,confirmation.id));session.resolve(report.id,"TEST resolved archive")
            }
            fun visible():Boolean {var shown=false;hub.onActivity{a->shown=all(a.window.decorView).filterIsInstance<TextView>().any{it.text.toString().contains("Needs clarification: "+marker)}};return shown}
            waitFor{!visible()}
            hub.onActivity{a->all(a.window.decorView).filterIsInstance<Button>().first{it.text.toString()=="Active / resolved history"}.performClick()}
            waitFor{visible()}
            assertTrue(HazardBridge.withSession{it.views().first{v->v.report.text==marker}.resolved})
        }
    }
    @Test fun commandTabRendersRejectsEmptyInputAndSignsLocallyApprovedResponse() {
        ActivityScenario.launch(PeerActivity::class.java).use { hub ->
            waitFor{runCatching{HazardBridge.withSession{it.signer.actor.isNotBlank()}}.getOrDefault(false)}
            val marker="TEST COMMAND ${UUID.randomUUID()}"
            HazardBridge.withSession{it.publish("REPORT",text=marker,level="CRITICAL")}
            val own=HazardBridge.withSession{it.signer.actor};val store=AuthorityStore(base)
            val wasTrusted=own in store.keys();val previousUnit=store.unit(own);val wasActive=store.active(own)
            try {
                store.approve(own,"TEST-UNIT");store.setActive(own,true)
                hub.onActivity { a -> all(a.window.decorView).filterIsInstance<Button>().first{it.text.toString()=="Command"}.performClick() }
                fun command(block:(AuthorityActivity)->Unit) {
                    InstrumentationRegistry.getInstrumentation().runOnMainSync {
                        val activity=androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                            .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED).filterIsInstance<AuthorityActivity>().singleOrNull()
                        if(activity!=null)block(activity)
                    }
                }
                run {
                    var rendered=false
                    waitFor{command{a->rendered=all(a.window.decorView).filterIsInstance<TextView>().any{it.text.toString().contains("Needs clarification: "+marker)}};rendered}
                    command { a->
                        val text=all(a.window.decorView).filterIsInstance<TextView>().first{it.text.toString().contains("Needs clarification: "+marker)}
                        val card=text.parent as ViewGroup
                        all(card).filterIsInstance<Button>().first{it.text.toString()=="Respond as authority"}.performClick()
                    }
                    onView(withText("Sign response")).perform(click())
                    onView(withHint("Action and instructions; ETA is a claim")).check {v,_->assertNotNull((v as EditText).error)}
                    onView(withHint("Action and instructions; ETA is a claim")).perform(replaceText("TEST unit en route; wait at synthetic gate"),closeSoftKeyboard())
                    onView(withText("Sign response")).perform(click())
                    waitFor{HazardBridge.withSession{it.snapshot().any{e->e.kind=="OFFICIAL_DISPATCH" && e.text.startsWith("TEST unit en route")}}}
                }
                androidx.test.espresso.Espresso.pressBackUnconditionally()
                waitFor{var visible=false;hub.onActivity{a->visible=all(a.window.decorView).filterIsInstance<TextView>().any{it.text.toString().contains("OFFICIAL RESPONSE · locally approved key")}};visible}
            } finally {if(wasTrusted){store.approve(own,previousUnit?:"TEST-UNIT");store.setActive(own,wasActive)}else store.revoke(own)}
        }
    }

    @Test fun ownAuthorityCanBeExplicitlyEnabledAndAdvisoryPublishedWithoutCopyingKey(){
        val own=MeshRuntime.session(base).signer.actor;val store=AuthorityStore(base)
        val scenario=ActivityScenario.launch(AuthorityActivity::class.java)
        try{
            waitFor{var ok=false;scenario.onActivity{a->ok=all(a.window.decorView).filterIsInstance<Button>().any{it.text.toString()=="Enable this device for prototype advisories"}};ok}
            scenario.onActivity{a->all(a.window.decorView).filterIsInstance<Button>().first{it.text.toString()=="Enable this device for prototype advisories"}.performClick()}
            onView(withHint("Unit / camp name")).perform(replaceText("TEST CAMP"),closeSoftKeyboard())
            onView(withText("Approve locally & enable")).perform(click())
            waitFor{store.active(own)}
            scenario.onActivity{a->all(a.window.decorView).filterIsInstance<Button>().first{it.text.toString()=="New official advisory"}.performClick()}
            onView(withHint("Advisory title")).perform(replaceText("TEST SPRINT CAMP"))
            onView(withHint("Landmark directions / instructions")).perform(replaceText("TEST school gate 2"),closeSoftKeyboard())
            onView(withText("Sign advisory")).perform(click())
            waitFor{MeshRuntime.session(base).snapshot().any{it.kind=="OFFICIAL_ADVISORY"&&it.text.contains("TEST SPRINT CAMP")}}
        }finally{scenario.close();store.revoke(own)}
    }
}
