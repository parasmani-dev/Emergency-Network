package org.emergencynetwork.app

import android.content.Context
import android.content.ContextWrapper
import android.widget.Button
import android.widget.EditText
import android.view.View
import android.view.ViewGroup
import android.os.SystemClock
import androidx.appcompat.app.AlertDialog
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.emergencynetwork.app.peer.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.KeyStore
import java.util.UUID

class PeerSessionTest {
    @org.junit.Before fun setUpProfile(){UiProfileFixture.ensure()}
    private fun context(name:String):Context {
        val base=InstrumentationRegistry.getInstrumentation().targetContext
        val folder=File(base.cacheDir,name).apply{mkdirs()}
        return object:ContextWrapper(base) {
            override fun getFilesDir()=folder
            override fun getSharedPreferences(n:String,mode:Int)=base.getSharedPreferences("$name-$n",mode)
        }
    }
    @Test fun failedStorageDoesNotPublishOrAcknowledgeTheReport() {
        val suffix=UUID.randomUUID().toString();val c=context("peer-storage-fail-$suffix");val alias="test-failure-$suffix"
        val folder=c.filesDir
        try {
            val s=PeerSession(c,alias);var published=0;s.outgoing={published++}
            assertTrue(folder.delete());folder.writeText("Deliberately blocked test directory")
            val report=s.signer.event("REPORT",text="TEST storage failure",level="HIGH")
            assertThrows(java.io.IOException::class.java){s.receive(report)}
            assertTrue(s.snapshot().isEmpty());assertEquals(0,published)
        }finally {
            folder.delete();KeyStore.getInstance("AndroidKeyStore").apply{load(null);deleteEntry(alias)}
        }
    }
    @Test fun twoIsolatedDeviceStoresExchangeSignedBytesAndConfirmArrivalAfterReconnect() {
        val suffix=UUID.randomUUID().toString();val ca=context("peer-a-$suffix");val cb=context("peer-b-$suffix")
        val ka="test-peer-a-$suffix";val kb="test-peer-b-$suffix"
        try {
            val a=PeerSession(ca,ka);val b=PeerSession(cb,kb)
            a.publish("REPORT",text="TEST: insulin चाहिए",detail="Synthetic Gate",level="CRITICAL")
            assertTrue(b.views().isEmpty())
            fun connect() {
                a.outgoing={b.receive(PeerEvent.decode(it.encode()))}
                b.outgoing={a.receive(PeerEvent.decode(it.encode()))}
                a.snapshot().forEach{b.receive(PeerEvent.decode(it.encode()))}
                b.snapshot().forEach{a.receive(PeerEvent.decode(it.encode()))}
            }
            connect();val id=a.views().single().report.id
            assertEquals(1,a.views().single().receipts.size)
            a.outgoing=null;b.outgoing=null
            b.volunteer(id,"Boat, not a medic","Available, requires route check")
            assertTrue(a.views().single().volunteers.isEmpty())
            connect();val offer=a.views().single().volunteers.single()
            a.assign(id,offer.id)
            assertTrue(b.views().single().status.startsWith("ASSIGNED"))
            assertThrows(IllegalArgumentException::class.java){b.arrive(id,"WRONG")}
            b.arrive(id,a.arrivalCode(id)!!)
            assertTrue(a.views().single().status.startsWith("ARRIVAL CLAIMED"))
            assertTrue(a.views().single().confirmations.isEmpty())
            a.confirm(id)
            assertTrue(b.views().single().status.startsWith("ARRIVAL CONFIRMED BY REPORTER"))
            b.startCare(id)
            assertTrue(a.views().single().status.startsWith("HELP STARTED ACCORDING TO RESPONDER"))
            a.resolve(id,"Fictional transport need met")
            assertTrue(b.views().single().status.startsWith("RESOLVED ACCORDING TO REPORTER"))
            assertEquals(a.views().single().status,PeerSession(ca,ka).views().single().status)
            assertEquals(b.views().single().status,PeerSession(cb,kb).views().single().status)
            // This is real Android Keystore/file/serialized-byte integration, NOT Bluetooth radio evidence.
        } finally {
            val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)};store.deleteEntry(ka);store.deleteEntry(kb)
            ca.filesDir.listFiles()?.forEach{it.delete()};ca.filesDir.delete();cb.filesDir.listFiles()?.forEach{it.delete()};cb.filesDir.delete()
        }
    }
    @Test fun replayRepairsMissingReceiptAfterReportWasAlreadyCommitted() {
        val suffix=UUID.randomUUID().toString();val c=context("receipt-recovery-$suffix");val alias="test-recovery-$suffix"
        try {
            val sender=PeerSigner(java.security.KeyPairGenerator.getInstance("EC").apply {
                initialize(java.security.spec.ECGenParameterSpec("secp256r1"))
            }.generateKeyPair())
            val report=sender.event("REPORT",text="TEST persisted before receipt",level="HIGH")
            // Simulate process interruption precisely between the two atomic commits.
            val bytes=report.encode()
            java.io.DataOutputStream(java.io.FileOutputStream(File(c.filesDir,"peer-events-v1.bin"))).use {
                it.writeInt(1);it.writeInt(bytes.size);it.write(bytes)
            }
            val recovered=PeerSession(c,alias)
            assertEquals(1,recovered.snapshot().size)
            recovered.receive(report,"test-source")
            assertEquals(1,recovered.views().single().receipts.size)
            recovered.receive(report,"test-source")
            assertEquals(1,recovered.views().single().receipts.size)
        } finally {
            KeyStore.getInstance("AndroidKeyStore").apply{load(null);deleteEntry(alias)}
            c.filesDir.listFiles()?.forEach{it.delete()};c.filesDir.delete()
        }
    }
    @Test fun sharedScreenCreatesReportAndShowsWhyWithoutInventingDelivery() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        ActivityScenario.launch(PeerActivity::class.java).use {scenario->
            val deadline=SystemClock.elapsedRealtime()+20_000
            var ready=false
            fun all(v:View):List<View> = listOf(v)+(if(v is ViewGroup)(0 until v.childCount).flatMap{all(v.getChildAt(it))} else emptyList())
            while(!ready && SystemClock.elapsedRealtime()<deadline) {
                scenario.onActivity {activity->ready=all(activity.window.decorView).filterIsInstance<android.widget.TextView>().any{it.text.toString().startsWith("This device key")}}
                if(!ready)SystemClock.sleep(100)
            }
            assertTrue("Peer identity did not initialize",ready)
            val marker="PEER UI TEST ${UUID.randomUUID()}"
            scenario.onActivity {activity->
                all(activity.window.decorView).filterIsInstance<Button>().first{it.text.toString()=="New report for the connected group"}.performClick()
            }
            instrumentation.waitForIdleSync()
            // Inspect the actual shown dialog via the Activity's current window root.
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withHint("What happened? English / Hindi / Hinglish"))
                .perform(androidx.test.espresso.action.ViewActions.replaceText(marker))
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Save and share"))
                .perform(androidx.test.espresso.action.ViewActions.click())
            var shown=false
            val saved=SystemClock.elapsedRealtime()+20_000
            while(!shown && SystemClock.elapsedRealtime()<saved) {
                scenario.onActivity{activity->val text=all(activity.window.decorView).filterIsInstance<android.widget.TextView>().joinToString(" "){it.text};shown=text.contains(marker)&&text.contains("0 peer device(s)")&&text.contains("OPEN — no responder assigned")}
                if(!shown)SystemClock.sleep(100)
            }
            assertTrue("Shared screen missing report, uncertainty, or explanation",shown)
        }
    }
}
