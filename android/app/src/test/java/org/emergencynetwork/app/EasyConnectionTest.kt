package org.emergencynetwork.app

import org.emergencynetwork.app.peer.*
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.util.concurrent.*

class EasyConnectionTest {
    private fun phone(i:Int,key:String="a".repeat(64))=RememberedPhone("AA:BB:CC:DD:EE:${i.toString(16).padStart(2,'0').uppercase()}",key,"TEST phone $i")
    @Test fun rememberedApprovalIsPinnedToKeyNotNameOrAddressAlone(){val pins=PeerPins(listOf(phone(1)));assertTrue(pins.accepts(phone(1).address,"a".repeat(64)));assertFalse(pins.accepts(phone(1).address,"b".repeat(64)));assertThrows(IllegalArgumentException::class.java){pins.remember(phone(1,"b".repeat(64)))}}
    @Test fun forgetRequiresFreshApprovalBeforeNewKeyCanBeRemembered(){val p=PeerPins(listOf(phone(1)));p.forget(phone(1).address);assertTrue(p.snapshot().isEmpty());p.remember(phone(1,"b".repeat(64)));assertEquals("b".repeat(64),p.snapshot().single().actor)}
    @Test fun peerStorageCannotGrowWithoutBound(){val p=PeerPins();repeat(32){p.remember(phone(it))};assertThrows(IllegalArgumentException::class.java){p.remember(phone(32))};assertEquals(32,p.snapshot().size)}
    @Test fun malformedRememberedEntriesFailClosed(){for(p in listOf(phone(1).copy(address="not-an-address"),phone(1).copy(actor="NDRF verified"),phone(1).copy(name="x".repeat(81))))assertThrows(IllegalArgumentException::class.java){PeerPins(listOf(p))}}
    private fun readiness(session:String,allowed:Boolean,marker:String="EN-READY-1")=ByteArrayOutputStream().also{DataOutputStream(it).use{d->d.writeUTF(marker);d.writeUTF(session);d.writeBoolean(allowed)}}.toByteArray()
    @Test fun readinessIsBoundToFreshHandshakeSession(){val session="a".repeat(64);assertThrows(IllegalArgumentException::class.java){LinkApproval.exchange(DataInputStream(ByteArrayInputStream(readiness("b".repeat(64),true))),DataOutputStream(ByteArrayOutputStream()),session,true)}}
    @Test fun remoteDeclineStopsBeforeAnyJournalByte(){val session="a".repeat(64);val written=ByteArrayOutputStream();assertThrows(SharingDeclined::class.java){LinkApproval.exchange(DataInputStream(ByteArrayInputStream(readiness(session,false))),DataOutputStream(written),session,true)};assertArrayEquals(readiness(session,true),written.toByteArray())}
    @Test fun localDeclineDoesNotBlockWaitingForRemoteReply(){val session="a".repeat(64);val written=ByteArrayOutputStream();assertThrows(SharingDeclined::class.java){LinkApproval.exchange(DataInputStream(ByteArrayInputStream(byteArrayOf())),DataOutputStream(written),session,false)};assertArrayEquals(readiness(session,false),written.toByteArray())}
    @Test fun oldReadyMarkerCannotStartSynchronization(){val session="a".repeat(64);assertThrows(IllegalArgumentException::class.java){LinkApproval.exchange(DataInputStream(ByteArrayInputStream(readiness(session,true,"EN-READY-0"))),DataOutputStream(ByteArrayOutputStream()),session,true)}}
    private fun signer()=PeerSigner(KeyPairGenerator.getInstance("EC").apply{initialize(ECGenParameterSpec("secp256r1"))}.generateKeyPair())
    @Test fun senderWaitsForHumanApprovalAfterKeyProofBeforeSendingReports(){
        val a=signer();val b=signer();val report=a.event("REPORT",text="TEST no history before approval",level="HIGH")
        val server=ServerSocket(0,1,java.net.InetAddress.getLoopbackAddress());server.soTimeout=3000
        val pool=Executors.newFixedThreadPool(2);val proofDone=CountDownLatch(1);val approve=CountDownLatch(1)
        try {
            val receiver=pool.submit<PeerEvent>{server.accept().use{socket->socket.soTimeout=3000;val input=DataInputStream(socket.getInputStream());val output=DataOutputStream(socket.getOutputStream());val identity=LinkHandshake.exchange(input,output,b,false);proofDone.countDown();check(approve.await(3,TimeUnit.SECONDS));LinkApproval.exchange(input,output,identity.sessionId,true);val bytes=ByteArray(input.readInt());input.readFully(bytes);PeerEvent.decode(bytes)}}
            val sender=pool.submit<Unit>{Socket(java.net.InetAddress.getLoopbackAddress(),server.localPort).use{socket->socket.soTimeout=3000;val input=DataInputStream(socket.getInputStream());val output=DataOutputStream(socket.getOutputStream());val identity=LinkHandshake.exchange(input,output,a,true);LinkApproval.exchange(input,output,identity.sessionId,true);EventStreamWriter(output).send(report)}}
            assertTrue(proofDone.await(3,TimeUnit.SECONDS));assertThrows(TimeoutException::class.java){sender.get(150,TimeUnit.MILLISECONDS)}
            approve.countDown();assertEquals(report.id,receiver.get(3,TimeUnit.SECONDS).id);sender.get(3,TimeUnit.SECONDS)
        } finally {approve.countDown();server.close();pool.shutdownNow()}
    }
}
