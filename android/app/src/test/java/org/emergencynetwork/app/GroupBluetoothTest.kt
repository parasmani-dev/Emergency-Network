package org.emergencynetwork.app

import org.emergencynetwork.app.peer.*
import org.junit.Assert.*
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

class GroupBluetoothTest {
    private fun signer() = PeerSigner(KeyPairGenerator.getInstance("EC").apply {
        initialize(ECGenParameterSpec("secp256r1"))
    }.generateKeyPair())

    private fun report(a: PeerSigner, text: String = "TEST: Need water pump at Sector 4") =
        a.event("REPORT", text = text, detail = "Sector 4", level = "HIGH")

    @Test
    fun multiHopLinearRelayPropagatesFromAToCThroughRelayB() {
        val nodeA = signer()
        val nodeB = signer()
        val nodeC = signer()

        val ledgerA = PeerLedger()
        val ledgerB = PeerLedger()
        val ledgerC = PeerLedger()

        val routerB = GroupRouter("nodeB")
        routerB.registerPeer("nodeA", "Phone A", PeerLinkState.CONNECTED)
        routerB.registerPeer("nodeC", "Phone C", PeerLinkState.CONNECTED)

        // Step 1: Phone A creates report R
        val r = report(nodeA)
        ledgerA.merge(r)

        // Step 2: Phone A transmits R to Phone B
        ledgerB.merge(r)
        routerB.recordFrameReceived("nodeA")

        // Step 3: Phone B forwards R to its other connected peers (C), excluding A
        val bRecipients = routerB.selectRecipientsForForwarding(r, sourceAddress = "nodeA")
        assertEquals(listOf("nodeC"), bRecipients)

        // Step 4: Phone C receives R from B
        ledgerC.merge(r)
        assertEquals(1, ledgerC.views().size)
        assertEquals(r.text, ledgerC.views().single().report.text)

        // Step 5: Phone C creates a signed storage receipt and sends it back to B
        val receiptC = nodeC.event("RECEIPT", r.id, r.id)
        ledgerC.merge(receiptC)
        ledgerB.merge(receiptC)
        routerB.recordFrameReceived("nodeC")

        // Step 6: Phone B forwards receiptC to A (excluding C)
        val receiptRecipients = routerB.selectRecipientsForForwarding(receiptC, sourceAddress = "nodeC")
        assertEquals(listOf("nodeA"), receiptRecipients)

        // Step 7: Phone A receives receiptC
        ledgerA.merge(receiptC)
        val viewA = ledgerA.views().single()
        assertEquals(1, viewA.receipts.size)
        assertEquals(nodeC.actor, viewA.receipts.single().actor)
        assertTrue(viewA.deliveryStatus().contains("Storage acknowledged by 1 peer device"))
    }

    @Test
    fun triangleTopologyDoesNotLoopIndefinitely() {
        val nodeA = signer()
        val r = report(nodeA)

        val routerB = GroupRouter("nodeB")
        routerB.registerPeer("nodeA", "Phone A", PeerLinkState.CONNECTED)
        routerB.registerPeer("nodeC", "Phone C", PeerLinkState.CONNECTED)

        val routerC = GroupRouter("nodeC")
        routerC.registerPeer("nodeA", "Phone A", PeerLinkState.CONNECTED)
        routerC.registerPeer("nodeB", "Phone B", PeerLinkState.CONNECTED)

        // A sends to B and C
        val bToRecipients = routerB.selectRecipientsForForwarding(r, sourceAddress = "nodeA")
        assertEquals(listOf("nodeC"), bToRecipients)

        val cToRecipients = routerC.selectRecipientsForForwarding(r, sourceAddress = "nodeA")
        assertEquals(listOf("nodeB"), cToRecipients)

        // B forwards to C, but C has already forwarded or tracked this event ID
        val cDuplicateAttempt = routerC.selectRecipientsForForwarding(r, sourceAddress = "nodeB")
        assertTrue("Triangle loop must be terminated; duplicate event ID dropped", cDuplicateAttempt.isEmpty())

        // C forwards to B, B drops duplicate
        val bDuplicateAttempt = routerB.selectRecipientsForForwarding(r, sourceAddress = "nodeC")
        assertTrue("Triangle loop must be terminated; duplicate event ID dropped", bDuplicateAttempt.isEmpty())
    }

    @Test
    fun boundedReconnectionBackoffProgression() {
        assertEquals(2, GroupRouter.backoffDelayForAttempt(1))
        assertEquals(4, GroupRouter.backoffDelayForAttempt(2))
        assertEquals(8, GroupRouter.backoffDelayForAttempt(3))
        assertEquals(16, GroupRouter.backoffDelayForAttempt(4))
        assertEquals(30, GroupRouter.backoffDelayForAttempt(5))
        // Attempt beyond 5 caps at 30 seconds
        assertEquals(30, GroupRouter.backoffDelayForAttempt(6))
        assertEquals(5, GroupRouter.MAX_RECONNECT_ATTEMPTS)
    }

    @Test
    fun deterministicSimultaneousConflictResolution() {
        val addr1 = "02:00:00:00:00:01"
        val addr2 = "02:00:00:00:00:02"

        // Exactly one node's incoming connection wins
        val incomingWinsOnNode1 = GroupRouter.shouldIncomingWin(addr1, addr2)
        val incomingWinsOnNode2 = GroupRouter.shouldIncomingWin(addr2, addr1)

        assertTrue("addr2 > addr1, so incoming wins on node 1", incomingWinsOnNode1)
        assertFalse("addr1 < addr2, so outgoing wins on node 2", incomingWinsOnNode2)
        assertNotEquals(incomingWinsOnNode1, incomingWinsOnNode2)
    }

    @Test
    fun deliveryStatusDistinguishesAwaitingFromAcknowledgedStorage() {
        val a = signer()
        val b = signer()
        val r = report(a)
        val ledger = PeerLedger(listOf(r))

        val initialView = ledger.views().single()
        assertEquals(0, initialView.receipts.size)
        assertTrue(initialView.deliveryStatus().startsWith("Draft / pending radio transport — awaiting peer storage receipt"))

        val receipt = b.event("RECEIPT", r.id, r.id)
        ledger.merge(receipt)

        val updatedView = ledger.views().single()
        assertEquals(1, updatedView.receipts.size)
        assertTrue(updatedView.deliveryStatus().contains("Storage acknowledged by 1 peer device"))
        assertTrue(updatedView.deliveryStatus().contains("not consent or rescue"))
    }
}
