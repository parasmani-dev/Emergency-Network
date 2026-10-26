package org.emergencynetwork.app

import android.content.ComponentName
import android.content.pm.ServiceInfo
import android.os.SystemClock
import android.view.*
import android.widget.TextView
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.emergencynetwork.app.peer.*
import org.emergencynetwork.app.authority.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.zip.ZipInputStream

class ReliefHandoffDeviceTest {
    private val c get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun all(v:View):List<View> = listOf(v)+if(v is ViewGroup)(0 until v.childCount).flatMap{all(v.getChildAt(it))}else emptyList()
    private fun ready(s:ActivityScenario<PeerActivity>){val end=SystemClock.elapsedRealtime()+20000;var ok=false;while(!ok&&SystemClock.elapsedRealtime()<end){s.onActivity{a->ok=all(a.window.decorView).filterIsInstance<TextView>().any{it.text.toString().startsWith("This device key")}};SystemClock.sleep(50)};assertTrue(ok)}
    @Test fun closingHubRetainsSingleSharedJournalAndReopeningReattachesUi(){
        UiProfileFixture.ensure();val original=MeshRuntime.session(c)
        ActivityScenario.launch(PeerActivity::class.java).use{ready(it)}
        assertSame(original,MeshRuntime.session(c));assertNull(MeshRuntime.observer)
        ActivityScenario.launch(PeerActivity::class.java).use{scenario->ready(scenario);assertSame(original,MeshRuntime.session(c));assertNotNull(MeshRuntime.observer)}
    }
    @Test fun sharingServiceIsPrivateConnectedDeviceAndNotStoppedWithTask(){
        @Suppress("DEPRECATION") val service=c.packageManager.getServiceInfo(ComponentName(c,MeshSharingService::class.java),0)
        assertFalse(service.exported);assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,service.foregroundServiceType)
        assertEquals(0,service.flags and ServiceInfo.FLAG_STOP_WITH_TASK)
    }
    @Test fun officialHandoffFileProviderServesZipWithReadableAndSignedHistory(){
        UiProfileFixture.ensure();val s=MeshRuntime.session(c)
        val file=File(c.cacheDir,"official-handoff/device-test.zip").apply{parentFile!!.mkdirs()}
        file.outputStream().use{ReliefExport.write(it,s.snapshot(),emptySet(),System.currentTimeMillis())}
        val uri=FileProvider.getUriForFile(c,"${c.packageName}.handoff",file)
        val names=mutableListOf<String>()
        c.contentResolver.openInputStream(uri)!!.use{input->ZipInputStream(input).use{zip->while(true){val entry=zip.nextEntry?:break;names+=entry.name;if(entry.name=="REPORTS.txt")assertTrue(zip.readBytes().toString(Charsets.UTF_8).contains("REQUIRES VERIFICATION"))}}}
        assertTrue(names.containsAll(listOf("REPORTS.txt","ledger.json","README.txt")))
    }

    @Test fun actualBluetoothForegroundServiceSurvivesClosingAndReopeningHubThenStops(){
        UiProfileFixture.ensure()
        val scenario=ActivityScenario.launch(PeerActivity::class.java)
        try {
            ready(scenario)
            scenario.onActivity{a->a.startForegroundService(android.content.Intent(a,MeshSharingService::class.java).putExtra("reconnect",false))}
            val end=SystemClock.elapsedRealtime()+10000
            while((!MeshSharingService.running || MeshRuntime.bluetooth?.isRunning()!=true)&&SystemClock.elapsedRealtime()<end)SystemClock.sleep(50)
            assertTrue("Android foreground Bluetooth service failed to start",MeshSharingService.running)
            val radio=MeshRuntime.bluetooth;assertNotNull(radio);assertTrue(radio!!.isRunning())
            scenario.close();SystemClock.sleep(1500)
            assertTrue(MeshSharingService.running);assertSame(radio,MeshRuntime.bluetooth);assertTrue(radio.isRunning())
            ActivityScenario.launch(PeerActivity::class.java).use{reopened->ready(reopened);assertSame(radio,MeshRuntime.bluetooth);reopened.onActivity{a->a.startService(android.content.Intent(a,MeshSharingService::class.java).setAction(MeshSharingService.STOP))}}
            val stopped=SystemClock.elapsedRealtime()+5000
            while(MeshSharingService.running&&SystemClock.elapsedRealtime()<stopped)SystemClock.sleep(50)
            assertFalse(MeshSharingService.running);assertNull(MeshRuntime.bluetooth)
        }finally{scenario.close();c.stopService(android.content.Intent(c,MeshSharingService::class.java));MeshRuntime.stop()}
    }

    @Test fun relayedCampIsVisibleWithoutExpandingAndCommunityWifiIsSecondary(){
        UiProfileFixture.ensure();val s=MeshRuntime.session(c)
        val key=java.security.KeyPairGenerator.getInstance("EC").apply{initialize(java.security.spec.ECGenParameterSpec("secp256r1"))}.generateKeyPair()
        val camp=PeerSigner(key).event("OFFICIAL_ADVISORY",text="TEST received camp at School Gate 2",detail="CAMP_LOCATION",level="A1|1|1|HIGH")
        s.receive(camp,"test-relay")
        ActivityScenario.launch(PeerActivity::class.java).use{scenario->ready(scenario);scenario.onActivity{a->
            val texts=all(a.window.decorView).filterIsInstance<TextView>()
            assertTrue(texts.first{it.text.toString()==camp.text}.isShown)
            assertTrue(texts.any{it.text.toString()=="UNVERIFIED AUTHORITY CLAIM"&&it.isShown})
            assertTrue(texts.any{it.text.toString().startsWith("Received and saved on this phone")&&it.isShown})
            assertFalse(texts.first{it.text.toString()=="Connect over Wi-Fi"}.isShown)
        }}
        assertEquals(1,AdvisoryPresentation.receipts(camp,s.snapshot()).count{it.actor==s.signer.actor})
    }
}
