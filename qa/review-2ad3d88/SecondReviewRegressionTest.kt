package org.emergencynetwork.app
import org.emergencynetwork.app.peer.*
import org.junit.Assert.*
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

class SecondReviewRegressionTest {
 private fun signer()=PeerSigner(KeyPairGenerator.getInstance("EC").apply{initialize(ECGenParameterSpec("secp256r1"))}.generateKeyPair())
 @Test fun productionHandshakeMustBeConstructibleBeforeSocketSnapshot() {
  val s=signer()
  // Exact call from PeerActivity's createHandshake, invoked before Link.write sends history.
  val hs=s.event("WITNESS",s.actor,s.actor,"PEER_IDENTITY")
  assertTrue("Identity handshake must pass its own event validator",hs.verified())
 }
 @Test fun maskedMacEvenEvenPairMustChooseComplementaryDirections() {
  assertNotEquals("Both ends prefer incoming for even/even MAC suffixes",
   GroupRouter.shouldIncomingWin("02:00:00:00:00:00","AA:00:00:00:00:02"),
   GroupRouter.shouldIncomingWin("02:00:00:00:00:00","BB:00:00:00:00:04"))
 }
 @Test fun maskedMacOddOddPairMustChooseComplementaryDirections() {
  assertNotEquals("Both ends prefer outgoing for odd/odd MAC suffixes",
   GroupRouter.shouldIncomingWin("02:00:00:00:00:00","AA:00:00:00:00:01"),
   GroupRouter.shouldIncomingWin("02:00:00:00:00:00","BB:00:00:00:00:03"))
 }
 @Test fun reconnectMustResynchronizeWithoutAssumingRemoteDurability() {
  val r=GroupRouter("A");val e=signer().event("REPORT",text="TEST retry",level="HIGH")
  r.registerPeer("B","B",PeerLinkState.CONNECTED);r.markDelivered("B",e.id)
  r.updatePeerState("B",PeerLinkState.DISCONNECTED)
  r.registerPeer("B","B",PeerLinkState.CONNECTED)
  assertTrue("Old per-link delivery set suppresses reconnect snapshot",r.selectRecipientsForForwarding(e).contains("B"))
 }
 @Test fun failedQueuedWriteMustNotLoseRetryEligibility() {
  val r=GroupRouter("A");val e=signer().event("REPORT",text="TEST failed socket write",level="HIGH")
  r.registerPeer("B","B",PeerLinkState.CONNECTED)
  assertTrue(r.selectRecipientsForForwarding(e).contains("B"))
  // broadcast marks delivered immediately after offer, before any socket write/receipt.
  r.markDelivered("B",e.id)
  r.updatePeerState("B",PeerLinkState.DISCONNECTED);r.registerPeer("B","B",PeerLinkState.CONNECTED)
  assertTrue("Enqueue is not successful write or durable storage",r.selectRecipientsForForwarding(e).contains("B"))
 }
}
