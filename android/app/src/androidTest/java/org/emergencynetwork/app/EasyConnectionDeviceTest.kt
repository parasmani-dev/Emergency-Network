package org.emergencynetwork.app

import android.content.*
import android.os.SystemClock
import android.view.*
import android.widget.*
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.action.ViewActions.click
import org.hamcrest.Matchers.not
import org.emergencynetwork.app.peer.*
import org.emergencynetwork.app.authority.AuthorityStore
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class EasyConnectionDeviceTest {
    @org.junit.Before fun setup(){UiProfileFixture.ensure()}
    private val base get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun all(v:View):List<View> = listOf(v)+if(v is ViewGroup)(0 until v.childCount).flatMap{all(v.getChildAt(it))} else emptyList()
    @Test fun connectionSheetShowsNearbyActionsAndKeepsSettingsOptional() {
        ActivityScenario.launch(PeerActivity::class.java).use { scenario ->
            val deadline=SystemClock.elapsedRealtime()+15000;var ready=false
            while(!ready && SystemClock.elapsedRealtime()<deadline){scenario.onActivity{a->ready=all(a.window.decorView).filterIsInstance<TextView>().any{it.text.toString().startsWith("This device key")}};if(!ready)SystemClock.sleep(100)}
            assertTrue(ready)
            scenario.onActivity{a->all(a.window.decorView).filterIsInstance<Button>().first{it.text.toString()=="Connect phones / manage sharing"}.performClick()}
            onView(withText("Find nearby phones")).check(matches(isDisplayed()))
            onView(withText("Make this phone visible")).check(matches(isDisplayed()))
            onView(withText("Start / reconnect approved phones")).check(matches(isDisplayed()))
            onView(withText("Android Bluetooth settings (fallback)")).check(matches(not(isDisplayed())))
            onView(withText("+  More options")).perform(click())
            onView(withText("Android Bluetooth settings (fallback)")).check(matches(isDisplayed()))
            onView(withText("Done")).perform(click())
        }
    }
    @Test fun rememberedSharingPinsPersistWithoutGrantingAuthorityAndCanBeForgotten() {
        val id="remembered-${UUID.randomUUID()}";val context=object:ContextWrapper(base){override fun getApplicationContext():Context=this;override fun getSharedPreferences(n:String,m:Int)=base.getSharedPreferences("$id-$n",m)}
        val prefs=context.getSharedPreferences("approved_bluetooth_v1",Context.MODE_PRIVATE)
        try {
            val entry=RememberedPhone("AA:BB:CC:DD:EE:01","a".repeat(64),"TEST remembered phone")
            RememberedPhones(context).remember(entry)
            assertEquals(entry,RememberedPhones(context).snapshot().single())
            assertFalse(AuthorityStore(context).keys().contains(entry.actor))
            assertThrows(IllegalArgumentException::class.java){RememberedPhones(context).remember(entry.copy(actor="b".repeat(64)))}
            RememberedPhones(context).forget(entry.address);assertTrue(RememberedPhones(context).snapshot().isEmpty())
            RememberedPhones(context).remember(entry.copy(actor="b".repeat(64)))
            assertEquals("b".repeat(64),RememberedPhones(context).snapshot().single().actor)
            prefs.edit().putString("phones","invalid").commit()
            assertThrows(org.json.JSONException::class.java){RememberedPhones(context).snapshot()}
        }finally{prefs.edit().clear().commit()}
    }
}
