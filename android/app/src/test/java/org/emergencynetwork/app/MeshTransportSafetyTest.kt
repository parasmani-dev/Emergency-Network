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

class MeshTransportSafetyTest {
    private fun signer() = PeerSigner(KeyPairGenerator.getInstance("EC").apply {
        initialize(ECGenParameterSpec("secp256r1"))
    }.generateKeyPair())
    private data class Exchange(val a: LinkHandshake.Identity, val b: LinkHandshake.Identity, val remoteBytes: ByteArray)
    private fun exchange(a: PeerSigner, b: PeerSigner, liveA: Boolean = false, liveB: Boolean = false): Exchange {
        val server = ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress())
        server.soTimeout = 3000
        val executor = Executors.newSingleThreadExecutor()
        val captured = ByteArrayOutputStream()
        try {
            val future = executor.submit<LinkHandshake.Identity> {
                server.accept().use { socket ->
                    socket.soTimeout = 3000
                    val out = object: OutputStream() {
                        override fun write(value: Int) { socket.getOutputStream().write(value); captured.write(value) }
                        override fun write(bytes: ByteArray, offset: Int, length: Int) {
                            socket.getOutputStream().write(bytes, offset, length); captured.write(bytes, offset, length)
                        }
                        override fun flush() { socket.getOutputStream().flush() }
                    }
                    LinkHandshake.exchange(DataInputStream(socket.getInputStream()), DataOutputStream(out), b, false, liveMap = liveB)
                }
            }
            val identity = Socket(java.net.InetAddress.getLoopbackAddress(), server.localPort).use { socket ->
                socket.soTimeout = 3000
                LinkHandshake.exchange(DataInputStream(socket.getInputStream()), DataOutputStream(socket.getOutputStream()), a, true, liveMap = liveA)
            }
            return Exchange(identity, future.get(5, TimeUnit.SECONDS), captured.toByteArray())
        } finally { server.close(); executor.shutdownNow() }
    }
    @Test fun signedHandshakeNegotiatesLiveOnlyBetweenTwoCapablePhones() {
        val a = signer(); val b = signer()
        for (left in listOf(false,true)) for (right in listOf(false,true)) {
            val pair = exchange(a,b,left,right)
            assertEquals(left && right,pair.a.liveMap)
            assertEquals(left && right,pair.b.liveMap)
        }
    }

    @Test fun productionHandshakeAuthenticatesBothEndsAndSameSession() {
        val a=signer(); val b=signer(); val result=exchange(a,b)
        assertEquals(b.actor,result.a.actor);assertEquals(a.actor,result.b.actor)
        assertEquals(result.a.sessionId,result.b.sessionId)
    }
    @Test fun reconnectUsesFreshSessionTranscript() {
        val a=signer();val b=signer()
        assertNotEquals(exchange(a,b).a.sessionId,exchange(a,b).a.sessionId)
    }
    @Test fun capturedHandshakeCannotBeReplayedOnNewSocket() {
        val a=signer();val b=signer();val captured=exchange(a,b).remoteBytes
        assertThrows(IllegalArgumentException::class.java) {
            LinkHandshake.exchange(DataInputStream(ByteArrayInputStream(captured)),DataOutputStream(ByteArrayOutputStream()),a,true)
        }
    }
    @Test fun malformedHandshakeRejectedBeforeHistory() {
        val malformed=ByteArrayOutputStream().also { DataOutputStream(it).writeUTF("EN-LINK-1") }.toByteArray()
        assertThrows(IllegalArgumentException::class.java) {
            LinkHandshake.exchange(DataInputStream(ByteArrayInputStream(malformed)),DataOutputStream(ByteArrayOutputStream()),signer(),true)
        }
    }
    @Test fun duplicateDirectionsAgreeForEveryKeyOrdering() {
        repeat(20) {
            val a=signer().actor;val b=signer().actor
            assertNotEquals(LinkHandshake.preferIncoming(a,b),LinkHandshake.preferIncoming(b,a))
        }
    }
    @Test fun reconnectResendsEntireHistoryDespitePriorSuccessfulWrite() {
        val report=signer().event("REPORT",text="TEST resync",level="HIGH")
        val first=ByteArrayOutputStream(); EventStreamWriter(DataOutputStream(first)).send(report)
        val second=ByteArrayOutputStream(); EventStreamWriter(DataOutputStream(second)).send(report)
        assertArrayEquals(first.toByteArray(),second.toByteArray())
    }
    @Test fun failedWriteDoesNotConsumeEventOrIncrementCounter() {
        var fail=true;var count=0;val bytes=ByteArrayOutputStream()
        val output=object:OutputStream(){override fun write(value:Int){if(fail)throw IOException("TEST unavailable");bytes.write(value)}}
        val writer=EventStreamWriter(DataOutputStream(output)){count++}
        val report=signer().event("REPORT",text="TEST retry",level="HIGH")
        assertThrows(IOException::class.java){writer.send(report)};assertEquals(0,count)
        fail=false;writer.send(report);assertEquals(1,count)
        val input=DataInputStream(ByteArrayInputStream(bytes.toByteArray()));val encoded=ByteArray(input.readInt());input.readFully(encoded)
        assertEquals(report.id,PeerEvent.decode(encoded).id)
    }
    @Test fun duplicateSnapshotAndQueueEventWritesOnceAndHeartbeatsAreNotEvents() {
        val bytes=ByteArrayOutputStream();var count=0;val writer=EventStreamWriter(DataOutputStream(bytes)){count++}
        val report=signer().event("REPORT",text="TEST duplicate",level="LOW")
        writer.send(report);val length=bytes.size();writer.send(report);assertEquals(length,bytes.size())
        writer.send(null);assertEquals(length+4,bytes.size());assertEquals(1,count)
    }
    @Test fun profileFramesSurviveTransportWithoutChangingSignatures() {
        val profile=signer().event("PROFILE",text="Test Helper",detail="HELPER")
        val bytes=ByteArrayOutputStream();EventStreamWriter(DataOutputStream(bytes)).send(profile)
        val input=DataInputStream(ByteArrayInputStream(bytes.toByteArray()));val frame=ByteArray(input.readInt());input.readFully(frame)
        assertArrayEquals(profile.encode(),PeerEvent.decode(frame).encode())
    }
    @Test fun reconnectClearsRouterWriteSuppression() {
        val r=GroupRouter("A");val e=signer().event("REPORT",text="TEST reconnect",level="HIGH")
        r.registerPeer("B","B",PeerLinkState.CONNECTED);r.markDelivered("B",e.id)
        r.updatePeerState("B",PeerLinkState.DISCONNECTED);r.registerPeer("B","B",PeerLinkState.CONNECTED)
        assertTrue(r.selectRecipientsForForwarding(e).contains("B"))
    }
    @Test fun handshakeBudgetBoundsFreshIdentitiesAndResetsAfterWindow() {
        var time=0L;val budget=ConnectionBudget { time }
        repeat(32){assertTrue(budget.allow("peer-$it"))}
        assertFalse(budget.allow("fresh-key"))
        time=60_000_000_000L;assertTrue(budget.allow("fresh-key"))
    }
    @Test fun onePeerCannotConsumeAllHandshakeSlotsAndRollbackDoesNotRefill() {
        var time=0L;val budget=ConnectionBudget { time }
        repeat(8){assertTrue(budget.allow("A"))}
        assertFalse(budget.allow("A"));assertTrue(budget.allow("B"))
        time=-60_000_000_000L;assertFalse(budget.allow("A"))
    }
}
