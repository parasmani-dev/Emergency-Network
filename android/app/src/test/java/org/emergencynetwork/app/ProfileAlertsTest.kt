package org.emergencynetwork.app

import org.emergencynetwork.app.peer.*
import org.emergencynetwork.app.profile.SharedProfiles
import org.emergencynetwork.app.alerts.StagePolicy
import org.junit.Assert.*
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

class ProfileAlertsTest {
    private fun signer()=PeerSigner(KeyPairGenerator.getInstance("EC").apply{initialize(ECGenParameterSpec("secp256r1"))}.generateKeyPair())
    private fun report(a:PeerSigner)=a.event("REPORT",text="TEST water",level="HIGH")
    private fun complete(a:PeerSigner,b:PeerSigner):List<PeerEvent> {
        val r=report(a);val v=b.event("VOLUNTEER",r.id,r.id,"Boat","Ready")
        val assign=a.event("ASSIGN",r.id,v.id,fingerprint("CODE".toByteArray()))
        val arrival=b.event("ARRIVAL",r.id,assign.id,"CODE");val confirm=a.event("CONFIRM",r.id,arrival.id)
        val care=b.event("CARE",r.id,confirm.id);val outcome=a.event("OUTCOME",r.id,care.id,"TEST need met")
        return listOf(r,v,assign,arrival,confirm,care,outcome)
    }
    private fun diff(before:List<PeerEvent>,after:List<PeerEvent>)=StagePolicy.changes(before,PeerLedger(before).views(),after,PeerLedger(after).views())
    @Test fun namesSupportEnglishHindiAndRejectSpoofingControls() {
        listOf("Paras Mani","आरती शर्मा","Aarti 2","O'Neil").forEach{assertTrue(it,SharedProfiles.validName(it))}
        listOf("A"," name","abc\nadmin","abc\u202Eadmin","abc\u200Bxyz","<Admin>","a".repeat(41)).forEach{assertFalse(it,SharedProfiles.validName(it))}
    }
    @Test fun profileSignaturesAndRenamesConvergeDespiteReordering() {
        val a=signer();val p=a.event("PROFILE",text="Paras",detail="BOTH")
        val update=a.event("PROFILE",p.id,p.id,"Paras Mani","HELPER")
        val decoded=listOf(update,p).map{PeerEvent.decode(it.encode())}
        assertEquals("Paras Mani",SharedProfiles.profile(decoded,a.actor)!!.name)
        assertFalse(p.copy(text="Forged Name").verified())
        assertEquals(SharedProfiles.label(listOf(p,update),a.actor),SharedProfiles.label(decoded,a.actor))
    }
    @Test fun identicalNamesRemainDistinctDeviceBindings() {
        val a=signer();val b=signer();val events=listOf(a.event("PROFILE",text="Aarti",detail="HELPER"),b.event("PROFILE",text="Aarti",detail="HELPER"))
        assertNotEquals(SharedProfiles.label(events,a.actor),SharedProfiles.label(events,b.actor))
    }
    @Test fun competingRenameBranchesDoNotPickWhoArrivedFirst() {
        val a=signer();val p=a.event("PROFILE",text="Paras",detail="BOTH")
        val e=listOf(p,a.event("PROFILE",p.id,p.id,"Paras A","BOTH"),a.event("PROFILE",p.id,p.id,"Paras B","BOTH"))
        assertNull(SharedProfiles.profile(e,a.actor));assertNull(SharedProfiles.profile(e.reversed(),a.actor))
    }
    @Test fun anotherKeyCannotRenameTheOriginalProfile() {
        val a=signer();val b=signer();val p=a.event("PROFILE",text="Paras",detail="BOTH")
        val fake=b.event("PROFILE",p.id,p.id,"Attacker","HELPER")
        assertEquals("Paras",SharedProfiles.profile(listOf(p,fake),a.actor)!!.name)
        assertNull(SharedProfiles.profile(listOf(p,fake),b.actor))
    }
    @Test fun reviewsRequireOutcomeAndActualCounterparty() {
        val a=signer();val b=signer();val evil=signer();val events=complete(a,b);val r=events.first();val outcome=events.last()
        val good=a.event("REVIEW",r.id,outcome.id,"Clear communication",b.actor,"5")
        val fake=evil.event("REVIEW",r.id,outcome.id,"Invented review",b.actor,"5")
        val self=b.event("REVIEW",r.id,outcome.id,"Self praise",a.actor,"5") // valid reciprocal review, different target
        val all=events+good+fake+self
        assertEquals(listOf(good.id),SharedProfiles.reviews(all,PeerLedger(all).views(),b.actor).map{it.id})
        assertEquals(listOf(self.id),SharedProfiles.reviews(all,PeerLedger(all).views(),a.actor).map{it.id})
        assertEquals(1,SharedProfiles.countedReviews(all,PeerLedger(all).views(),a.actor).size)
        val noOutcome=events.dropLast(1)+good
        assertTrue(SharedProfiles.reviews(noOutcome,PeerLedger(noOutcome).views(),b.actor).isEmpty())
        assertThrows(IllegalArgumentException::class.java){b.event("REVIEW",r.id,outcome.id,"Self",b.actor,"5")}
    }
    @Test fun conflictingReviewsAndForgedTargetAreNotCounted() {
        val a=signer();val b=signer();val c=signer();val e=complete(a,b);val r=e.first();val o=e.last()
        val first=a.event("REVIEW",r.id,o.id,"Good",b.actor,"5");val second=a.event("REVIEW",r.id,o.id,"Different",b.actor,"1")
        val all=e+first+second+a.event("REVIEW",r.id,o.id,"Wrong target",c.actor,"5")
        assertTrue(SharedProfiles.reviews(all,PeerLedger(all).views(),b.actor).isEmpty())
        assertTrue(SharedProfiles.reviews(all,PeerLedger(all).views(),c.actor).isEmpty())
    }
    @Test fun repeatedEncountersDoNotInflateReviewerCount() {
        val a=signer();val b=signer();val x=complete(a,b);val y=complete(a,b)
        val all=x+y+a.event("REVIEW",x.first().id,x.last().id,"Good first",b.actor,"5")+a.event("REVIEW",y.first().id,y.last().id,"Good again",b.actor,"4")
        assertEquals(2,SharedProfiles.reviews(all,PeerLedger(all).views(),b.actor).size)
        assertEquals(1,SharedProfiles.countedReviews(all,PeerLedger(all).views(),b.actor).size)
    }
    @Test fun everyRealLifecycleStageHasAnAlertAndDuplicatesDoNot() {
        val a=signer();val b=signer();val events=complete(a,b);var before=emptyList<PeerEvent>()
        events.forEach{e->val after=before+e;assertEquals(e.kind,diff(before,after).single().kind);assertTrue(diff(after,after).isEmpty());before=after}
    }
    @Test fun forgedAssignmentAndWrongArrivalNeverAnnounceAStage() {
        val a=signer();val b=signer();val evil=signer();val e=complete(a,b)
        val before=e.take(2);val forged=evil.event("ASSIGN",e.first().id,e[1].id,fingerprint("CODE".toByteArray()))
        assertTrue(diff(before,before+forged).isEmpty())
        val wrong=b.event("ARRIVAL",e.first().id,e[2].id,"WRONG")
        assertTrue(diff(e.take(3),e.take(3)+wrong).isEmpty())
    }
    @Test fun outOfOrderDependenciesOnlyAlertWhenTheStageBecomesValid() {
        val a=signer();val b=signer();val e=complete(a,b)
        assertTrue(diff(emptyList(),listOf(e[3])).isEmpty())
        val changes=diff(listOf(e[3]),e.take(4));assertTrue(changes.any{it.kind=="ARRIVAL"})
    }
    @Test fun receiptStageIsOnePerIncidentAndProfilesDoNotMakeAlertNoise() {
        val a=signer();val b=signer();val c=signer();val r=report(a);val first=b.event("RECEIPT",r.id,r.id)
        assertEquals("RECEIPT",diff(listOf(r),listOf(r,first)).single().kind)
        assertTrue(diff(listOf(r,first),listOf(r,first,c.event("RECEIPT",r.id,r.id))).isEmpty())
        assertTrue(diff(emptyList(),listOf(a.event("PROFILE",text="Paras",detail="BOTH"))).isEmpty())
    }
}
