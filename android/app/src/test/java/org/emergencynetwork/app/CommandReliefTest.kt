package org.emergencynetwork.app

import org.emergencynetwork.app.peer.*
import org.emergencynetwork.app.authority.*
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class CommandReliefTest {
    private fun signer()=PeerSigner(KeyPairGenerator.getInstance("EC").apply{initialize(ECGenParameterSpec("secp256r1"))}.generateKeyPair())
    private data class Flow(val reporter:PeerSigner,val helper:PeerSigner,val report:PeerEvent,val offer:PeerEvent,val assignment:PeerEvent,val arrival:PeerEvent)
    private fun flow():Flow {val a=signer();val b=signer();val r=a.event("REPORT",text="TEST need boat",level="HIGH");val offer=b.event("VOLUNTEER",r.id,r.id,"TEST boat","TEST available");val assignment=a.event("ASSIGN",r.id,offer.id,fingerprint("TESTCODE".toByteArray()));val arrival=b.event("ARRIVAL",r.id,assignment.id,"TESTCODE");return Flow(a,b,r,offer,assignment,arrival)}
    private fun Flow.events()=listOf(report,offer,assignment,arrival)
    private fun authority(s:PeerSigner,r:PeerEvent,seq:Int=1)=s.event("OFFICIAL_DISPATCH",r.id,r.id,"TEST unit responding","TEST-UNIT","A1|$seq|1792960000000|HIGH")
    @Test fun responderWithdrawalReopensAndPreservesPhysicalArrivalHistory(){
        val f=flow();val withdraw=f.helper.event("WITHDRAW",f.report.id,f.assignment.id,"TEST equipment failed")
        val v=PeerLedger(f.events()+withdraw).views().single()
        assertTrue(v.assignments.isEmpty());assertTrue(v.arrivals.isEmpty());assertEquals(1,v.recordedArrivals.size);assertFalse(v.resolved)
        assertTrue(v.status.startsWith("NEEDS HELP AGAIN"));assertTrue(v.volunteers.isEmpty())
    }
    @Test fun thirdPartyCannotUndoAnArrivedResponder(){val f=flow();val attack=signer().event("WITHDRAW",f.report.id,f.assignment.id,"TEST forged standdown");val v=PeerLedger(f.events()+attack).views().single();assertEquals(1,v.assignments.size);assertEquals(1,v.arrivals.size);assertTrue(v.withdrawals.isEmpty())}
    @Test fun reorderedWithdrawalAndReplacementConvergeWithoutResurrectingOldArrival(){
        val f=flow();val w=f.helper.event("WITHDRAW",f.report.id,f.assignment.id,"TEST cannot continue");val c=signer();val offer=c.event("VOLUNTEER",f.report.id,f.report.id,"TEST replacement boat","TEST ready");val next=f.reporter.event("ASSIGN",f.report.id,offer.id,fingerprint("NEWCODE".toByteArray()));val events=f.events()+listOf(w,offer,next)
        for(order in listOf(events,events.reversed(),events.sortedBy{it.id})) {val v=PeerLedger(order).views().single();assertEquals(c.actor,v.chosen?.actor);assertTrue(v.arrivals.isEmpty());assertEquals(1,v.recordedArrivals.size);assertFalse(v.resolved)}
    }
    @Test fun resolvedRequestsCanBeFilteredWithoutDeletingSignedHistory(){
        val f=flow();val confirm=f.reporter.event("CONFIRM",f.report.id,f.arrival.id);val care=f.helper.event("CARE",f.report.id,confirm.id);val end=f.reporter.event("OUTCOME",f.report.id,care.id,"TEST need met");val ledger=PeerLedger(f.events()+listOf(confirm,care,end));assertTrue(ledger.views().filterNot{it.resolved}.isEmpty());assertEquals(1,ledger.views().filter{it.resolved}.size);assertEquals(7,ledger.snapshot().size)
    }
    @Test fun authoritySignatureAloneNeverGrantsVerification(){val f=flow();val s=signer();val e=authority(s,f.report);assertTrue(e.verified());assertFalse(AuthorityPolicy.verified(e,f.events()+e,emptySet()));assertTrue(AuthorityPolicy.verified(e,f.events()+e,setOf(s.actor)));assertEquals(1,PeerLedger(f.events()+e).views().single().officialClaims.size)}
    @Test fun authoritySequenceEquivocationIsQuarantinedInEitherOrder(){val f=flow();val s=signer();val a=authority(s,f.report);val b=authority(s,f.report);for(events in listOf(listOf(a,b),listOf(b,a))){assertFalse(AuthorityPolicy.verified(a,events,setOf(s.actor)));assertFalse(AuthorityPolicy.verified(b,events,setOf(s.actor)))}}
    @Test fun authorityCannotReplaceVolunteerAssignmentOrFabricateArrival(){val f=flow();val s=signer();val e=authority(s,f.report);val v=PeerLedger(f.events()+e).views().single();assertEquals(f.helper.actor,v.chosen?.actor);assertEquals(1,v.arrivals.size);assertTrue(v.confirmations.isEmpty());assertFalse(v.resolved)}
    @Test fun authorityFieldsRejectInvalidReferencesUnitsAndClocks(){val f=flow();val s=signer();assertThrows(IllegalArgumentException::class.java){s.event("OFFICIAL_DISPATCH",f.report.id,f.report.id,"TEST responding","","A1|1|1|HIGH")};assertThrows(IllegalArgumentException::class.java){s.event("OFFICIAL_DISPATCH",f.report.id,f.report.id,"TEST responding","UNIT","A1|0|1|HIGH")};assertThrows(IllegalArgumentException::class.java){s.event("OFFICIAL_ADVISORY",text="TEST camp",detail="UNKNOWN",level="A1|1|1|HIGH")}}
    @Test fun advisoryIsSelfReferencedAndOriginalBytesAreExported(){
        val s=signer();val e=s.event("OFFICIAL_ADVISORY",text="TEST <camp> & directions",detail="CAMP_LOCATION",level="A1|1|1792960000000|HIGH");assertEquals(e.id,e.ref);assertEquals(e.id,e.incident)
        val bytes=ByteArrayOutputStream();ReliefExport.write(bytes,listOf(e),setOf(s.actor),1792960000000)
        val entries=linkedMapOf<String,ByteArray>();ZipInputStream(ByteArrayInputStream(bytes.toByteArray())).use { zip->while(true){val entry=zip.nextEntry?:break;entries[entry.name]=zip.readBytes()} }
        assertTrue(entries["ledger.json"]!!.toString(Charsets.UTF_8).contains(java.util.Base64.getEncoder().encodeToString(e.encode())))
        val xml=entries["cap/${e.id}.xml"]!!;val doc=DocumentBuilderFactory.newInstance().apply{isNamespaceAware=true}.newDocumentBuilder().parse(ByteArrayInputStream(xml))
        assertEquals("Test",doc.getElementsByTagNameNS("urn:oasis:names:tc:emergency:cap:1.2","status").item(0).textContent)
        assertEquals(e.text,doc.getElementsByTagNameNS("urn:oasis:names:tc:emergency:cap:1.2","description").item(0).textContent)
    }
    @Test fun capExportUsesExplicitTimezoneAndReplacesForbiddenXmlCharacters() {
        val report=signer().event("REPORT",text="TEST \u0000 \uffff <tag>",level="HIGH")
        val xml=ReliefExport.cap(report,listOf(report),emptySet(),1792960000000)
        assertTrue(xml.contains("+00:00</sent>"));assertTrue(xml.contains("&lt;tag&gt;"))
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
    }

    @Test fun advisoryReceiptsAreDistinctAndNeverProveCampValidity(){
        val a=signer();val b=signer();val c=signer()
        val camp=a.event("OFFICIAL_ADVISORY",text="TEST school camp",detail="CAMP_LOCATION",level="A1|1|1|HIGH")
        val r=b.event("RECEIPT",camp.id,camp.id)
        val duplicate=b.event("RECEIPT",camp.id,camp.id)
        val wrong=c.event("RECEIPT",camp.id,java.util.UUID.randomUUID().toString())
        assertEquals(1,AdvisoryPresentation.receipts(camp,listOf(camp,r,duplicate,wrong)).size)
        assertFalse(AuthorityPolicy.verified(camp,listOf(camp,r),emptySet()))
        assertEquals("Relief camp / shelter",AdvisoryPresentation.category(camp.detail))
    }
    @Test fun readableExportIncludesRelayedNeedsLocationAndUnverifiedCamp(){
        val a=signer();val report=a.event("REPORT",text="TEST need water",detail="TEST School Gate 2",level="HIGH")
        val camp=signer().event("OFFICIAL_ADVISORY",text="TEST school camp",detail="CAMP_LOCATION",level="A1|1|1|HIGH")
        val summary=ReliefExport.summary(listOf(camp,report),emptySet())
        assertTrue(summary.contains(report.id));assertTrue(summary.contains(report.text));assertTrue(summary.contains(report.detail));assertTrue(summary.contains("active: 1"))
        assertTrue(summary.contains("UNVERIFIED AUTHORITY CLAIM"));assertTrue(summary.contains("not official receipt"))
    }
}
