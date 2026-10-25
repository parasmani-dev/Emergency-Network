package org.emergencynetwork.app

import android.app.NotificationManager
import android.app.Notification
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
import org.emergencynetwork.app.profile.*
import org.emergencynetwork.app.alerts.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.KeyStore
import java.util.UUID

class ProfileNotificationTest {
    @Test fun firstRunFormRejectsEmptyNameAndSavesHindiProfileToTheSameDeviceKey() {
        val c=InstrumentationRegistry.getInstrumentation().targetContext
        org.junit.Assume.assumeFalse(c.getSystemService(android.app.KeyguardManager::class.java).isDeviceSecure)
        UiProfileFixture.ensure()
        val unique=UUID.randomUUID().toString();val isolated=context("first-profile-$unique");val alias="first-profile-$unique"
        try {
            val s=PeerSession(isolated,alias);assertNull(s.profile());val key=s.signer.actor
            ActivityScenario.launch(PeerActivity::class.java).use { scenario->
                scenario.onActivity{a->ProfileDialogs.edit(a,s,true){name,role,_,done->s.saveProfile(name,role);done()}}
                onView(withText("Save profile")).perform(click())
                assertNull("Empty name must not create a profile",s.profile())
                onView(withHint("Your display name")).perform(replaceText("आरती शर्मा"),closeSoftKeyboard())
                onView(withText("Enable event alerts and sounds")).perform(scrollTo(),click())
                onView(withText("Save profile")).perform(click())
                assertEquals("आरती शर्मा",s.profile()!!.name)
                assertEquals(key,s.signer.actor)
                assertEquals("आरती शर्मा",PeerSession(isolated,alias).profile()!!.name)
            }
        } finally {
            KeyStore.getInstance("AndroidKeyStore").apply{load(null);deleteEntry(alias)}
            isolated.filesDir.listFiles()?.forEach{it.delete()};isolated.filesDir.delete()
        }
    }
    @Test fun localLockHidesContentAndCannotAuthenticateWithoutASystemCredential() {
        val c=InstrumentationRegistry.getInstrumentation().targetContext
        org.junit.Assume.assumeFalse(c.getSystemService(android.app.KeyguardManager::class.java).isDeviceSecure)
        UiProfileFixture.ensure();LocalAccess.configure(c,true)
        try {
            ActivityScenario.launch(PeerActivity::class.java).use {scenario->
                scenario.onActivity{a->
                    assertEquals(View.INVISIBLE,a.findViewById<View>(android.R.id.content).visibility)
                    assertFalse(LocalAccess.unlocked)
                    assertTrue(a.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
                }
            }
        } finally {LocalAccess.configure(c,false)}
    }
    private fun context(name:String):Context {
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        return object:ContextWrapper(base) {
            override fun getFilesDir()=File(base.cacheDir,name).apply{mkdirs()}
            override fun getSharedPreferences(n:String,mode:Int)=base.getSharedPreferences("$name-$n",mode)
        }
    }
    @Test fun signedNamesRenamesAndEligibleReviewsSyncAcrossIndependentAndroidStores() {
        val suffix=UUID.randomUUID().toString();val ca=context("profile-a-$suffix");val cb=context("profile-b-$suffix")
        val ka="profile-a-$suffix";val kb="profile-b-$suffix"
        try {
            val a=PeerSession(ca,ka);val b=PeerSession(cb,kb)
            a.saveProfile("आरती","REQUESTER");b.saveProfile("Paras","HELPER")
            a.outgoing={b.receive(PeerEvent.decode(it.encode()))};b.outgoing={a.receive(PeerEvent.decode(it.encode()))}
            a.snapshot().forEach{b.receive(PeerEvent.decode(it.encode()))};b.snapshot().forEach{a.receive(PeerEvent.decode(it.encode()))}
            assertTrue(b.displayName(a.signer.actor).startsWith("आरती"))
            b.saveProfile("Paras Mani","HELPER");assertTrue(a.displayName(b.signer.actor).startsWith("Paras Mani"))
            a.publish("REPORT",text="TEST fictional water need",level="HIGH");val id=a.views().single().report.id
            assertThrows(IllegalArgumentException::class.java){a.review(id,b.signer.actor,5,"Too early")}
            b.volunteer(id,"Water","Available");a.assign(id,a.views().single().volunteers.single().id)
            b.arrive(id,a.arrivalCode(id)!!);a.confirm(id);b.startCare(id);a.resolve(id,"Fictional need met")
            a.review(id,b.signer.actor,4,"Clear communication")
            assertThrows(IllegalArgumentException::class.java){a.review(id,b.signer.actor,5,"Duplicate")}
            val restored=PeerSession(cb,kb)
            assertEquals("Paras Mani",restored.profile()!!.name)
            assertEquals(1,SharedProfiles.countedReviews(restored.snapshot(),restored.views(),b.signer.actor).size)
            assertEquals("4",SharedProfiles.countedReviews(restored.snapshot(),restored.views(),b.signer.actor).single().level)
        } finally {
            val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)};store.deleteEntry(ka);store.deleteEntry(kb)
            listOf(ca,cb).forEach{c->c.filesDir.listFiles()?.forEach{it.delete()};c.filesDir.delete()}
        }
    }
    @Test fun notificationsUseConfiguredSoundRedactDetailsAndDoNotRepeatOnDuplicate() {
        val c=InstrumentationRegistry.getInstrumentation().targetContext
        val manager=c.getSystemService(NotificationManager::class.java);val alerts=StageNotifications(c)
        val wasEnabled=alerts.enabled();val unique=UUID.randomUUID().toString();val testContext=context("alert-$unique");val alias="alert-$unique"
        try {
            assertNotNull(manager.getNotificationChannel("emergency_stages_v1").sound)
            assertNull(manager.getNotificationChannel("emergency_receipts_v1").sound)
            assertTrue("Grant notification permission to the test app before this instrumentation test",alerts.permitted())
            alerts.setEnabled(true);val s=PeerSession(testContext,alias)
            s.publish("REPORT",text="PRIVATE TEST insulin at synthetic address $unique",level="CRITICAL")
            val e=s.snapshot().single();val deadline=SystemClock.elapsedRealtime()+10_000
            while(manager.activeNotifications.none{it.tag==e.id} && SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(50)
            val posted=manager.activeNotifications.single{it.tag==e.id}
            assertEquals(Notification.VISIBILITY_PRIVATE,posted.notification.visibility)
            assertEquals("New help request",posted.notification.extras.getCharSequence(Notification.EXTRA_TITLE))
            assertEquals("Unlock the app for details. Statements and receipts do not prove rescue.",posted.notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
            assertEquals("New group update",posted.notification.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
            s.receive(e);assertEquals(1,manager.activeNotifications.count{it.tag==e.id})
            assertTrue(s.views().single().status.startsWith("OPEN"))
            manager.cancel(e.id,0)
        } finally {
            alerts.setEnabled(wasEnabled);KeyStore.getInstance("AndroidKeyStore").apply{load(null);deleteEntry(alias)}
            testContext.filesDir.listFiles()?.forEach{it.delete()};testContext.filesDir.delete()
        }
    }
    @Test fun profileNameAppearsOnHubAndPersistsThroughActivityRecreation() {
        UiProfileFixture.ensure()
        val expected=PeerSession(InstrumentationRegistry.getInstrumentation().targetContext).profile()!!.name
        fun all(v:View):List<View> = listOf(v)+(if(v is ViewGroup)(0 until v.childCount).flatMap{all(v.getChildAt(it))} else emptyList())
        ActivityScenario.launch(PeerActivity::class.java).use {scenario ->
            fun awaitName(){val end=SystemClock.elapsedRealtime()+20_000;var visible=false
                while(!visible && SystemClock.elapsedRealtime()<end){scenario.onActivity{a->visible=all(a.window.decorView).filterIsInstance<TextView>().any{it.isShown && it.text.toString().contains(expected)}};if(!visible)SystemClock.sleep(100)}
                assertTrue("Signed display name must be visible on the Hub",visible)}
            awaitName();scenario.recreate();awaitName()
        }
    }
}
