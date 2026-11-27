package org.emergencynetwork.app

import android.bluetooth.BluetoothManager
import android.content.*
import android.os.SystemClock
import android.view.*
import android.widget.*
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.emergencynetwork.app.peer.*
import org.emergencynetwork.app.radar.RadarChart
import org.emergencynetwork.app.profile.SharedProfiles
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class HubRadarDeviceTest {
    private val c get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun all(v:View):List<View> = listOf(v)+if(v is ViewGroup)(0 until v.childCount).flatMap{all(v.getChildAt(it))}else emptyList()
    private fun ready(s:ActivityScenario<PeerActivity>){val end=SystemClock.elapsedRealtime()+15000;var ok=false;while(!ok&&SystemClock.elapsedRealtime()<end){s.onActivity{a->ok=all(a.window.decorView).filterIsInstance<TextView>().any{it.text.toString().startsWith("This device key")}};SystemClock.sleep(50)};assertTrue(ok)}
    @Test fun settingsOwnsConnectionsAndHubSwitchesRequestsCensusRadar(){
        UiProfileFixture.ensure();ActivityScenario.launch(PeerActivity::class.java).use{s->ready(s);s.onActivity{a->
            fun views()=all(a.window.decorView)
            val connect=views().filterIsInstance<Button>().first{it.text.toString()=="Connect phones / manage sharing"}
            assertFalse(connect.isShown)
            assertTrue(views().filterIsInstance<Button>().single{it.text.toString()=="Pair a nearby phone"}.isShown)
            views().filterIsInstance<ImageButton>().single{it.contentDescription=="Connection settings"}.performClick();assertTrue(connect.isShown)
            views().filterIsInstance<ImageButton>().single{it.contentDescription=="Connection settings"}.performClick();assertFalse(connect.isShown)
            views().filterIsInstance<ToggleButton>().single{it.text.toString()=="Census"}.performClick()
            assertTrue(views().filterIsInstance<TextView>().first{it.text.toString().startsWith("Casualty tags:")}.isShown)
            assertTrue(views().filterIsInstance<Button>().single{it.text.toString()=="New casualty assessment"}.isShown)
            views().filterIsInstance<ToggleButton>().single{it.text.toString()=="Map"}.performClick()
            assertTrue(views().filterIsInstance<Button>().single{it.text.toString()=="Locate this phone"}.isShown)
            assertTrue(views().filterIsInstance<org.emergencynetwork.app.radar.CoordinateMap>().single().markers.isEmpty())
            views().filterIsInstance<Button>().single{it.text.toString().contains("Device scan & casualty radar")}.performClick()
            assertTrue(views().filterIsInstance<RadarChart>().single().isShown)
            assertTrue(views().filterIsInstance<RadarChart>().single().contentDescription.toString().contains("not geographic"))
            assertFalse(views().filterIsInstance<TextView>().first{it.text.toString().startsWith("Casualty tags:")}.isShown)
            views().filterIsInstance<ToggleButton>().single{it.text.toString()=="Requests"}.performClick()
            assertFalse(views().filterIsInstance<RadarChart>().single().isShown)
        }}
    }
    @Test fun actualAndroidDiscoveryStartsAndLeavingRadarCancelsOwnedScan(){
        UiProfileFixture.ensure();val adapter=c.getSystemService(BluetoothManager::class.java).adapter
        @Suppress("MissingPermission") assertTrue(adapter.isEnabled)
        ActivityScenario.launch(PeerActivity::class.java).use{s->ready(s);s.onActivity{a->
            val views=all(a.window.decorView)
            views.filterIsInstance<ToggleButton>().single{it.text.toString()=="Map"}.performClick()
            views.filterIsInstance<Button>().single{it.text.toString().contains("Device scan & casualty radar")}.performClick()
            views.filterIsInstance<Button>().single{it.text.toString()=="Scan nearby devices"}.performClick()
            assertTrue("Android did not start an actual Bluetooth discovery",adapter.isDiscovering)
            assertTrue(views.filterIsInstance<RadarChart>().single().scanning)
            views.filterIsInstance<ToggleButton>().single{it.text.toString()=="Requests"}.performClick()
        }
        val end=SystemClock.elapsedRealtime()+3000;while(adapter.isDiscovering&&SystemClock.elapsedRealtime()<end)SystemClock.sleep(50)
        assertFalse(adapter.isDiscovering)}
    }
    @Test fun signedReciprocalReviewsSyncAndCountForBothParticipants(){
        fun node():PeerSession{val id="reviews-${UUID.randomUUID()}";val dir=java.io.File(c.cacheDir,id).apply{mkdirs()};val wrapper=object:ContextWrapper(c){override fun getApplicationContext():Context=this;override fun getFilesDir()=dir;override fun getSharedPreferences(n:String,m:Int)=c.getSharedPreferences("$id-$n",m)};return PeerSession(wrapper,id)}
        val a=node();val b=node()
        fun sync(){a.snapshot().forEach{b.receive(it)};b.snapshot().forEach{a.receive(it)}}
        a.saveProfile("TEST Requester","REQUESTER");b.saveProfile("TEST Helper","HELPER")
        a.publish("REPORT",text="TEST boat request",level="HIGH");sync();val id=a.views().single().report.id
        b.volunteer(id,"TEST boat","TEST available");sync();a.assign(id,a.views().single().volunteers.single().id);sync()
        assertThrows(IllegalArgumentException::class.java){a.review(id,b.signer.actor,5,"TEST premature")}
        b.arrive(id,a.arrivalCode(id)!!);sync();a.confirm(id);sync();b.startCare(id);sync();a.resolve(id,"TEST completed");sync()
        a.review(id,b.signer.actor,5,"TEST reliable helper");b.review(id,a.signer.actor,4,"TEST clear directions");sync()
        for(s in listOf(a,b)){
            assertEquals("TEST Requester",s.profile(a.signer.actor)?.name)
            assertEquals(1,SharedProfiles.countedReviews(s.snapshot(),s.views(),a.signer.actor).size)
            assertEquals(1,SharedProfiles.countedReviews(s.snapshot(),s.views(),b.signer.actor).size)
        }
        assertThrows(IllegalArgumentException::class.java){a.review(id,b.signer.actor,5,"TEST duplicate")}
    }
}
