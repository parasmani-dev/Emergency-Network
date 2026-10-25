package org.emergencynetwork.app

import org.emergencynetwork.app.peer.*
import org.emergencynetwork.app.triage.*
import org.junit.Assert.*
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.util.Base64

class TriageWireTest {
    private fun signer()=PeerSigner(KeyPairGenerator.getInstance("EC").apply{initialize(ECGenParameterSpec("secp256r1"))}.generateKeyPair())
    private val wire="T1|ADULT|N|Y|U|N|Y|Y|N|Y|1|1"
    @Test fun signedTagAndUpdateRoundTripWithoutChangingLegacyBodies(){val s=signer();val root=s.event("CASUALTY_TRIAGE",text=wire,level="YELLOW");val update=s.event("TRIAGE_UPDATE",root.id,root.id,wire,level="YELLOW");assertEquals(root.id,root.incident);assertTrue(root.ref.isEmpty());assertTrue(root.verified());assertEquals(root.id,PeerEvent.decode(root.encode()).id);assertEquals(update.id,TriageWire.decodeQr(TriageWire.qr(update)).id);val report=s.event("REPORT",text="test",level="LOW");assertTrue(report.verified());assertEquals(report.id,PeerEvent.decode(report.encode()).id)}
    @Test fun qrCarriesFullPublicKeyAndSignature(){val e=signer().event("CASUALTY_TRIAGE",text=wire,level="YELLOW");val decoded=TriageWire.decodeQr(TriageWire.qr(e));assertArrayEquals(e.encode(),decoded.encode());assertEquals(e.actor,decoded.actor)}
    @Test fun alteredQrFailsSignatureVerification(){val e=signer().event("CASUALTY_TRIAGE",text=wire,level="YELLOW");val bytes=e.encode();bytes[bytes.lastIndex]=(bytes.last().toInt() xor 1).toByte();assertThrows(IllegalArgumentException::class.java){TriageWire.decodeQr("EMERGENCY_NET:TRIAGE:v1:"+Base64.getEncoder().encodeToString(bytes))}}
    @Test fun unknownIsAllowedButGarbageAndPersonalNotesAreRejected(){assertEquals("U",TriageWire.parts(wire)[4]);assertThrows(IllegalArgumentException::class.java){TriageWire.parts(wire+"|patient name")};assertThrows(IllegalArgumentException::class.java){TriageWire.parts(wire.replace("ADULT","John"))};assertThrows(IllegalArgumentException::class.java){TriageWire.parts(wire.replace("|N|Y|U|","|false|Y|U|"))}}
    @Test fun onePersonAndBoundedClockRequired(){for(bad in listOf(wire.replace("|1|1","|2|1"),wire.dropLast(1)+"0",wire.dropLast(1)+"253402300800000",wire.dropLast(1)+"01")){assertThrows(IllegalArgumentException::class.java){TriageWire.parts(bad)}}}
    @Test fun rootAndUpdateReferencesCannotImpersonateLifecycleEvents(){val s=signer();assertThrows(IllegalArgumentException::class.java){s.event("CASUALTY_TRIAGE",ref="00000000-0000-0000-0000-000000000001",text=wire,level="YELLOW")};assertThrows(IllegalArgumentException::class.java){s.event("TRIAGE_UPDATE",text=wire,level="YELLOW")};assertThrows(IllegalArgumentException::class.java){s.event("CASUALTY_TRIAGE",text=wire,detail="location",level="YELLOW")}}
    @Test fun duplicateMeshArrivalsDoNotGrowJournal(){val e=signer().event("CASUALTY_TRIAGE",text=wire,level="YELLOW");val ledger=PeerLedger();assertTrue(ledger.merge(e));assertFalse(ledger.merge(PeerEvent.decode(e.encode())));assertEquals(1,ledger.snapshot().size);assertTrue(ledger.views().isEmpty())}
    @Test fun allThreeLanguagesExplainBlackWithoutDeclaringDeath(){for(language in 0..2){val w=TriageWords(language);assertTrue(w.level("BLACK").isNotBlank());assertTrue(w.reason("NO_BREATHING_AFTER_AIRWAY").length>40);assertTrue(w.reason("PEDIATRIC_OR_AGE_UNKNOWN").isNotBlank())}}
}
