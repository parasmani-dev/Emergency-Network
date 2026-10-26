package org.emergencynetwork.app

import android.content.*
import android.os.SystemClock
import android.view.*
import android.widget.*
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.emergencynetwork.app.peer.*
import org.emergencynetwork.app.wifi.*
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.util.UUID
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicInteger

class WifiTransportDeviceTest {
    private val base get()=InstrumentationRegistry.getInstrumentation().targetContext
    private data class Node(val session:PeerSession,val alias:String)
    private fun node():Node {val id="wifi-test-${UUID.randomUUID()}";val dir=java.io.File(base.cacheDir,id).apply{mkdirs()};val c=object:ContextWrapper(base){override fun getApplicationContext():Context=this;override fun getFilesDir()=dir;override fun getSharedPreferences(n:String,m:Int)=base.getSharedPreferences("$id-$n",m)};return Node(PeerSession(c,id),id)}
    private fun waitFor(check:()->Boolean){val until=SystemClock.elapsedRealtime()+20000;while(!check()&&SystemClock.elapsedRealtime()<until)SystemClock.sleep(50);assertTrue("Timed out waiting for encrypted Wi-Fi transport",check())}
    private fun all(v:View):List<View> = listOf(v)+if(v is ViewGroup)(0 until v.childCount).flatMap{all(v.getChildAt(it))}else emptyList()
    @Test fun actualMutualTlsRequiresBothApprovalsThenSyncsAndReplaysAfterReconnect(){
        val a=node();val b=node();val debug=CopyOnWriteArrayList<String>();val approvals=AtomicInteger();val asked=CountDownLatch(1);val answer=java.util.concurrent.atomic.AtomicReference<((Boolean)->Unit)?>()
        val rememberedA=ConcurrentHashMap.newKeySet<String>();val rememberedB=ConcurrentHashMap.newKeySet<String>()
        val pa=WifiPeers(WifiTls.context(a.session.signer.actor,a.alias),a.session.signer,{a.session.snapshot()},{e,src->a.session.receive(e,src)},{_,reply->approvals.incrementAndGet();answer.set(reply);asked.countDown()},{debug.add(it)},{rememberedA},{rememberedA.add(it)})
        val pb=WifiPeers(WifiTls.context(b.session.signer.actor,b.alias),b.session.signer,{b.session.snapshot()},{e,src->b.session.receive(e,src)},{_,reply->approvals.incrementAndGet();reply(true)},{debug.add(it)},{rememberedB},{rememberedB.add(it)})
        a.session.meshOutgoing={e,src->pa.broadcast(e,src)};b.session.meshOutgoing={e,src->pb.broadcast(e,src)}
        try {
            pa.start();pb.start();a.session.publish("REPORT",text="TEST encrypted Wi-Fi offline message",level="HIGH");val report=a.session.views().single().report
            pb.connect(InetAddress.getLoopbackAddress(),pa.port);val reached=asked.await(20,TimeUnit.SECONDS);val stacks=if(reached)"" else Thread.getAllStackTraces().filter{it.value.any{frame->frame.className.contains("WifiPeers")}}.map{it.key.name+": "+it.value.joinToString(" > ")}.joinToString("\n");assertTrue("TLS and fresh key proof did not reach approval: $debug\n$stacks",reached);SystemClock.sleep(200);assertTrue(b.session.views().isEmpty());assertEquals(0,pa.count());answer.get()!!.invoke(true)
            waitFor{b.session.views().size==1&&a.session.views().single().receipts.size==1};assertEquals(report.id,b.session.views().single().report.id);assertArrayEquals(report.signature,b.session.views().single().report.signature)
            pa.disconnect(b.session.signer.actor);waitFor{pa.count()==0&&pb.count()==0}
            a.session.publish("REPORT",text="TEST retained while disconnected",level="LOW");pb.connect(InetAddress.getLoopbackAddress(),pa.port)
            waitFor{b.session.views().size==2&&pa.count()==1&&pb.count()==1};assertEquals(2,approvals.get());assertTrue(b.session.snapshot().all{it.verified()})
        }finally{pa.close();pb.close()}
    }
    @Test fun rejectedTlsPeerReceivesNoJournal(){
        val a=node();val b=node();val asked=CountDownLatch(1)
        val pa=WifiPeers(WifiTls.context(a.session.signer.actor,a.alias),a.session.signer,{a.session.snapshot()},{e,src->a.session.receive(e,src)},{_,reply->reply(false);asked.countDown()},{})
        val pb=WifiPeers(WifiTls.context(b.session.signer.actor,b.alias),b.session.signer,{b.session.snapshot()},{e,src->b.session.receive(e,src)},{_,reply->reply(true)},{})
        try{pa.start();pb.start();a.session.publish("REPORT",text="TEST must remain private on rejection",level="HIGH");pb.connect(InetAddress.getLoopbackAddress(),pa.port);assertTrue(asked.await(20,TimeUnit.SECONDS));SystemClock.sleep(300);assertTrue(b.session.snapshot().isEmpty());assertEquals(0,pa.count());assertEquals(0,pb.count())}finally{pa.close();pb.close()}
    }
    @Test fun wifiSheetHasNoConnectionCodeAndNoQrControls(){
        UiProfileFixture.ensure();ActivityScenario.launch(PeerActivity::class.java).use{scenario->waitFor{var ready=false;scenario.onActivity{a->ready=all(a.window.decorView).filterIsInstance<TextView>().any{it.text.toString().startsWith("This device key")}};ready};scenario.onActivity{a->all(a.window.decorView).filterIsInstance<Button>().first{it.text.toString()=="Connect over Wi-Fi"}.performClick()};androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Start Wi-Fi sharing / find phones")).check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Create offline hotspot")).check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Done")).perform(androidx.test.espresso.action.ViewActions.click())}
    }
    @Test fun threeTlsDevicesRelayCodeVerifiedArrivalWithoutDuplicatingReports(){
        val nodes=listOf(node(),node(),node());val transports=nodes.map{n->WifiPeers(WifiTls.context(n.session.signer.actor,n.alias),n.session.signer,{n.session.snapshot()},{e,src->n.session.receive(e,src)},{_,reply->reply(true)},{})}
        nodes.zip(transports).forEach{(n,p)->n.session.meshOutgoing={e,src->p.broadcast(e,src)}}
        try{
            transports.forEach{it.start()};transports[1].connect(InetAddress.getLoopbackAddress(),transports[0].port);transports[2].connect(InetAddress.getLoopbackAddress(),transports[1].port)
            waitFor{transports[0].count()==1&&transports[1].count()==2&&transports[2].count()==1}
            val a=nodes[0].session;val c=nodes[2].session
            a.publish("REPORT",text="TEST Wi-Fi relay and arrival verification",level="HIGH");val id=a.views().single().report.id
            waitFor{nodes.all{it.session.views().size==1}&&a.views().single().receipts.size==2}
            c.volunteer(id,"TEST boat","TEST available");waitFor{a.views().single().volunteers.size==1};a.assign(id,a.views().single().volunteers.single().id)
            waitFor{c.views().single().assignment!=null};assertThrows(IllegalArgumentException::class.java){c.arrive(id,"WRONGCODE")};assertTrue(c.views().single().arrivals.isEmpty())
            c.arrive(id,a.arrivalCode(id)!!);waitFor{a.views().single().arrivals.size==1};assertTrue(a.views().single().confirmations.isEmpty());a.confirm(id)
            waitFor{nodes.all{it.session.views().single().confirmations.size==1}};assertTrue(nodes.all{it.session.views().size==1})
        }finally{transports.forEach{it.close()}}
    }
    @Test fun unboundTlsProofCannotShareHistory(){
        val a=node();val b=node();val approvalCalls=AtomicInteger();val statuses=CopyOnWriteArrayList<String>()
        val pa=WifiPeers(WifiTls.context(a.session.signer.actor,a.alias),a.session.signer,{a.session.snapshot()},{e,src->a.session.receive(e,src)},{_,reply->approvalCalls.incrementAndGet();reply(true)},{statuses.add(it)})
        val socket=WifiTls.context(b.session.signer.actor,b.alias).socketFactory.createSocket() as javax.net.ssl.SSLSocket
        try{pa.start();a.session.publish("REPORT",text="TEST channel binding must protect history",level="HIGH");socket.soTimeout=15000;socket.connect(java.net.InetSocketAddress(InetAddress.getLoopbackAddress(),pa.port),10000);socket.startHandshake();assertThrows(IllegalArgumentException::class.java){LinkHandshake.exchange(java.io.DataInputStream(socket.inputStream),java.io.DataOutputStream(socket.outputStream),b.session.signer,true)};waitFor{statuses.any{it.startsWith("Wi-Fi connection closed at device proof")}};assertEquals(0,approvalCalls.get());assertEquals(0,pa.count())}finally{socket.close();pa.close()}
    }
    @Test fun actualAndroidNsdRegistersAndUnregistersTheLocalService(){
        val a=node();val registered=CountDownLatch(1)
        val pa=WifiPeers(WifiTls.context(a.session.signer.actor,a.alias),a.session.signer,{a.session.snapshot()},{_,_->},{_,reply->reply(false)},{})
        val discovery=WifiDiscovery(base,a.session.signer.actor,{},{},{if(it.startsWith("Wi-Fi discoverable as"))registered.countDown()})
        try{pa.start();discovery.start(pa.port);assertTrue("Android NSD did not register on the emulator network",registered.await(20,TimeUnit.SECONDS));assertEquals(0,pa.count())}finally{discovery.close();pa.close()}
    }

    @Test fun fourDevicesRelayCampReceiptsAndExportToFinalInternetGateway(){
        val nodes=List(4){node()}
        val radios=nodes.map{n->WifiPeers(WifiTls.context(n.session.signer.actor,n.alias),n.session.signer,{n.session.snapshot()},{e,src->n.session.receive(e,src)},{_,reply->reply(true)},{})}
        nodes.zip(radios).forEach{(n,p)->n.session.meshOutgoing={e,src->p.broadcast(e,src)}}
        try {
            radios.forEach{it.start()}
            for(i in 1..3)radios[i].connect(InetAddress.getLoopbackAddress(),radios[i-1].port)
            waitFor{radios.map{it.count()}==listOf(1,2,2,1)}
            val first=nodes.first().session
            first.publish("REPORT",text="TEST community needs drinking water",detail="TEST School Gate 2",level="HIGH")
            first.publish("OFFICIAL_ADVISORY",text="TEST Camp at school gate",detail="CAMP_LOCATION",level="A1|1|1|HIGH")
            val camp=first.snapshot().single{it.kind=="OFFICIAL_ADVISORY"}
            waitFor{nodes.all{n->n.session.snapshot().any{it.id==camp.id}} && org.emergencynetwork.app.authority.AdvisoryPresentation.receipts(camp,first.snapshot()).size==3}
            val last=nodes.last().session
            assertEquals(1,last.views().size)
            assertArrayEquals(camp.encode(),last.snapshot().single{it.id==camp.id}.encode())
            assertTrue(org.emergencynetwork.app.authority.ReliefExport.summary(last.snapshot(),emptySet()).contains("TEST School Gate 2"))
            assertTrue(org.emergencynetwork.app.authority.ReliefExport.summary(last.snapshot(),emptySet()).contains("UNVERIFIED AUTHORITY CLAIM"))
            first.receive(camp,"duplicate");SystemClock.sleep(200)
            assertEquals(3,org.emergencynetwork.app.authority.AdvisoryPresentation.receipts(camp,first.snapshot()).size)
        } finally{radios.forEach{it.close()}}
    }
}
