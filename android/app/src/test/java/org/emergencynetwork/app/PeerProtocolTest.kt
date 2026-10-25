package org.emergencynetwork.app

import org.emergencynetwork.app.peer.*
import org.junit.Assert.*
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

class PeerProtocolTest {
    private fun signer()=PeerSigner(KeyPairGenerator.getInstance("EC").apply{initialize(ECGenParameterSpec("secp256r1"))}.generateKeyPair())
    private fun report(a:PeerSigner)=a.event("REPORT",text="मदद चाहिए, boat nahi hai",detail="Gate 2",level="CRITICAL")
    @Test fun signaturesRejectTamperingAndOversizedFrames() {
        val a=signer();val r=report(a)
        assertTrue(r.verified());assertFalse(r.copy(text="Forged message").verified())
        assertTrue(PeerEvent.decode(r.encode()).encode().contentEquals(r.encode()))
        assertThrows(IllegalArgumentException::class.java){PeerEvent.decode(ByteArray(5000))}
        assertThrows(IllegalArgumentException::class.java){PeerEvent.decode(r.encode()+byteArrayOf(1))}
    }
    @Test fun twoPhonesConvergeThroughReceiptVolunteerSelectionAndTwoPartyArrival() {
        val reporter=signer();val responder=signer();val a=PeerLedger();val b=PeerLedger()
        val r=report(reporter);a.merge(r);b.merge(PeerEvent.decode(r.encode()))
        assertEquals(0,a.views().single().receipts.size)
        val receipt=responder.event("RECEIPT",r.id,r.id);a.merge(receipt);b.merge(receipt)
        assertEquals(1,a.views().single().receipts.size)
        assertTrue(a.views().single().status.startsWith("OPEN"))
        val offer=responder.event("VOLUNTEER",r.id,r.id,"Boat, two seats","Available now; not a medic")
        a.merge(offer);b.merge(offer)
        assertTrue(a.views().single().status.startsWith("VOLUNTEER OFFER"))
        val code="ABCD2345XY"
        val selected=reporter.event("ASSIGN",r.id,offer.id,fingerprint(code.toByteArray()))
        a.merge(selected);b.merge(selected)
        assertTrue(a.views().single().status.startsWith("ASSIGNED"))
        val arrived=responder.event("ARRIVAL",r.id,selected.id,code);a.merge(arrived);b.merge(arrived)
        assertTrue(a.views().single().status.startsWith("ARRIVAL CLAIMED"))
        val confirmed=reporter.event("CONFIRM",r.id,arrived.id);a.merge(confirmed);b.merge(confirmed)
        assertTrue(a.views().single().status.startsWith("ARRIVAL CONFIRMED BY REPORTER"))
        assertEquals(a.views().single().status,b.views().single().status)
        assertTrue(a.views().single().explanation().contains("not verified people"))
        assertTrue(a.views().single().explanation().contains("not a medic"))
    }
    @Test fun attackerCannotAssignOrConfirmForTheReporter() {
        val a=signer();val b=signer();val evil=signer();val l=PeerLedger();val r=report(a);l.merge(r)
        val offer=b.event("VOLUNTEER",r.id,r.id,"Nurse","Claim only");l.merge(offer)
        val forged=evil.event("ASSIGN",r.id,offer.id,fingerprint("CODE".toByteArray()));l.merge(forged)
        assertNull(l.views().single().assignment)
        val selection=a.event("ASSIGN",r.id,offer.id,fingerprint("CODE".toByteArray()));l.merge(selection)
        val arrival=b.event("ARRIVAL",r.id,selection.id,"CODE");l.merge(arrival)
        l.merge(evil.event("CONFIRM",r.id,arrival.id))
        assertEquals(0,l.views().single().confirmations.size)
    }
    @Test fun wrongCodeAndUnselectedResponderCannotClaimArrival() {
        val a=signer();val b=signer();val evil=signer();val l=PeerLedger();val r=report(a);l.merge(r)
        val offer=b.event("VOLUNTEER",r.id,r.id,"Boat","Ready");l.merge(offer)
        val selected=a.event("ASSIGN",r.id,offer.id,fingerprint("SECRET".toByteArray()));l.merge(selected)
        l.merge(b.event("ARRIVAL",r.id,selected.id,"WRONG"))
        l.merge(evil.event("ARRIVAL",r.id,selected.id,"SECRET"))
        assertTrue(l.views().single().arrivals.isEmpty())
    }
    @Test fun partitionsRejoinInAnyOrderWithoutErasingArrivalOrHidingConflict() {
        val a=signer();val b=signer();val c=signer();val r=report(a)
        val offer=b.event("VOLUNTEER",r.id,r.id,"Boat","Ready")
        val second=c.event("VOLUNTEER",r.id,r.id,"Medic","Unverified")
        val selected=a.event("ASSIGN",r.id,offer.id,fingerprint("ONE".toByteArray()))
        val arrived=b.event("ARRIVAL",r.id,selected.id,"ONE")
        val conflict=a.event("ASSIGN",r.id,second.id,fingerprint("TWO".toByteArray()))
        val all=listOf(r,offer,second,selected,arrived,conflict)
        val first=PeerLedger(all);val reverse=PeerLedger(all.reversed())
        for(l in listOf(first,reverse)) {
            assertTrue(l.views().single().status.startsWith("CONFLICT"))
            assertEquals(1,l.views().single().arrivals.size)
            assertTrue(l.views().single().status.contains("protected"))
        }
        assertEquals(first.views().single().status,reverse.views().single().status)
    }
    @Test fun duplicatePacketsDoNotRepeatActionsOrInflateWitnesses() {
        val a=signer();val b=signer();val r=report(a);val l=PeerLedger(listOf(r))
        val observation=b.event("WITNESS",r.id,r.id,"I saw water, cause uncertain")
        assertTrue(l.merge(observation));repeat(50){assertFalse(l.merge(observation))}
        l.merge(b.event("WITNESS",r.id,r.id,"Same device, new observation"))
        assertEquals(1,l.views().single().witnesses.size)
    }
    @Test fun persistedSignedBytesReopenWithOriginalUnicodeAndArrival() {
        val a=signer();val r=report(a);val bytes=r.encode()
        val reopened=PeerLedger(listOf(PeerEvent.decode(bytes)))
        assertEquals(r.text,reopened.views().single().report.text)
        assertEquals(r.actor,reopened.views().single().report.actor)
    }
    @Test fun receiptDoesNotBecomeConsentAndSelfWitnessIsExcluded() {
        val a=signer();val b=signer();val r=report(a);val l=PeerLedger(listOf(r))
        l.merge(a.event("WITNESS",r.id,r.id,"I confirm my own claim"))
        l.merge(b.event("RECEIPT",r.id,r.id))
        assertTrue(l.views().single().witnesses.isEmpty())
        assertTrue(l.views().single().volunteers.isEmpty())
        assertTrue(l.views().single().status.startsWith("OPEN"))
    }
    @Test fun hazardIsVisibleAndDoesNotSilentlyEraseAnArrival() {
        val a=signer();val b=signer();val r=report(a)
        val offer=b.event("VOLUNTEER",r.id,r.id,"Boat","Ready")
        val selected=a.event("ASSIGN",r.id,offer.id,fingerprint("ONE".toByteArray()))
        val arrival=b.event("ARRIVAL",r.id,selected.id,"ONE")
        val l=PeerLedger(listOf(r,offer,selected,arrival,b.event("UNSAFE",r.id,r.id,"Rising floodwater")))
        assertEquals(1,l.views().single().arrivals.size)
        assertTrue(l.views().single().explanation().contains("Rising floodwater"))
    }
    @Test fun perActorIncidentBudgetRejectsRepeatedNewEvents() {
        val a=signer();val r=report(a);val l=PeerLedger(listOf(r))
        repeat(8){l.merge(a.event("UNSAFE",r.id,r.id,"Concern $it"))}
        assertThrows(IllegalArgumentException::class.java){l.merge(a.event("UNSAFE",r.id,r.id,"Flood more"))}
    }
    @Test fun reportBudgetReservesSpaceForExistingIncidentActions() {
        val a=signer();val l=PeerLedger();val reports=List(32){report(a)};reports.forEach{l.merge(it)}
        assertThrows(IllegalArgumentException::class.java){l.merge(report(a))}
        assertTrue(l.merge(a.event("UNSAFE",reports.first().id,reports.first().id,"Existing incident concern")))
    }
    @Test fun invalidFieldShapesAreRejectedBeforeTheyCanBecomeReceipts() {
        val a=signer();val r=report(a)
        assertThrows(IllegalArgumentException::class.java){a.event("RECEIPT",r.id,r.id,"Invented payload")}
        assertThrows(IllegalArgumentException::class.java){a.event("REPORT",text="Test",level="DIAGNOSED")}
        assertThrows(IllegalArgumentException::class.java){a.event("ASSIGN",r.id,r.id,"not-a-code-hash")}
    }
    @Test fun sameResponderSelectedOnTwoIslandsProducesCapacityConflictAfterRejoin() {
        val a=signer();val b=signer();val responder=signer();val r=report(a);val other=report(b)
        val firstOffer=responder.event("VOLUNTEER",r.id,r.id,"Boat","Available when offered")
        val secondOffer=responder.event("VOLUNTEER",other.id,other.id,"Boat","Available when offered")
        val first=a.event("ASSIGN",r.id,firstOffer.id,fingerprint("ONE".toByteArray()))
        val second=b.event("ASSIGN",other.id,secondOffer.id,fingerprint("TWO".toByteArray()))
        val arrival=responder.event("ARRIVAL",r.id,first.id,"ONE")
        val l=PeerLedger(listOf(r,other,firstOffer,secondOffer,first,second,arrival))
        assertTrue(l.views().all{it.capacityConflict && it.status.startsWith("CAPACITY CONFLICT")})
        assertEquals(1,l.views().first{it.report.id==r.id}.arrivals.size)
    }
}
