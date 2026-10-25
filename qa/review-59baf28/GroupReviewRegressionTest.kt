package org.emergencynetwork.app
import org.emergencynetwork.app.peer.*
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import org.junit.Test
import org.junit.Assert.*
class GroupReviewRegressionTest {
 private fun event():PeerEvent { val pair=KeyPairGenerator.getInstance("EC").apply{initialize(ECGenParameterSpec("secp256r1"))}.generateKeyPair();return PeerSigner(pair).event("REPORT",text="Independent queued report",level="HIGH") }
 @Test fun reportCreatedBeforeConnectionMustReachNewPeerOnSync() {
  val r=GroupRouter("A");val e=event();assertTrue(r.selectRecipientsForForwarding(e).isEmpty())
  r.registerPeer("B","B",PeerLinkState.CONNECTED)
  assertTrue("Queued report suppressed on initial sync",r.selectRecipientsForForwarding(e).contains("B"))
 }
 @Test fun laterConnectedPeerMustReceiveAnExistingEvent() {
  val r=GroupRouter("A");val e=event();r.registerPeer("B","B",PeerLinkState.CONNECTED)
  assertTrue(r.selectRecipientsForForwarding(e).contains("B"));r.registerPeer("C","C",PeerLinkState.CONNECTED)
  assertTrue("Global seen ID suppressed a peer that never received the report",r.selectRecipientsForForwarding(e).contains("C"))
 }
 @Test fun snapshotWriterForOneLinkMustNotConsumeAnotherLinksSync() {
  val r=GroupRouter("A");val e=event();r.registerPeer("B","B",PeerLinkState.CONNECTED);r.registerPeer("C","C",PeerLinkState.CONNECTED)
  val bWillWrite=r.selectRecipientsForForwarding(e).contains("B")
  val cWillWrite=r.selectRecipientsForForwarding(e).contains("C")
  assertTrue("Initial snapshot path loses C after B selects recipients for all peers",bWillWrite && cWillWrite)
 }
 @Test fun hiddenMacAddressesMustNotChooseIncomingOnBothEnds() {
  val a=GroupRouter.shouldIncomingWin("02:00:00:00:00:00","AA:00:00:00:00:01")
  val b=GroupRouter.shouldIncomingWin("02:00:00:00:00:00","BB:00:00:00:00:02")
  assertNotEquals("Both phones cancel outgoing when local MAC is inaccessible",a,b)
 }
 @Test fun unsentLocalReportMustNotClaimRadioSent() {
  val view=PeerLedger(listOf(event())).views().single()
  assertFalse("Fresh local ledger has no transport evidence",view.deliveryStatus().contains("Radio sent"))
 }
}
