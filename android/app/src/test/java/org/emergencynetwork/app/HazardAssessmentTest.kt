package org.emergencynetwork.app

import org.emergencynetwork.app.hazards.*
import org.emergencynetwork.app.peer.*
import org.junit.Assert.*
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

class HazardAssessmentTest {
    private val now=1_800_000_000_000L
    private fun signer()=PeerSigner(KeyPairGenerator.getInstance("EC").apply{initialize(ECGenParameterSpec("secp256r1"))}.generateKeyPair())
    private fun point(lat:Double,lon:Double,error:Double?=5.0,time:Long?=now,source:FixSource=FixSource.GPS)=GeoEstimate(lat,lon,error,time,source)
    private fun path()=RouteCandidate("Test candidate",listOf(point(0.0,0.0),point(0.0,0.01)))
    private fun observation(p:GeoEstimate=point(0.0,0.0098),severity:Restriction=Restriction.BLOCK,time:Long?=now)=HazardObservation(p,20.0,HazardKind.FLOOD,severity,time)
    private fun hazard(s:PeerSigner=signer(),h:HazardObservation=observation()):PeerEvent=s.event("HAZARD",text="TEST: observed water",detail=h.detail(),level=h.level())
    private fun result(h:List<PeerEvent>,route:RouteCandidate=path(),at:Long=now)=HazardRouteAssessment.assess(route,HazardHistory.groups(h),at)

    @Test fun hazardNearEndpointBlocksWholeSegmentNotOnlyMidpoint() {
        val e=hazard();val r=result(listOf(e))
        assertEquals(AssessmentStatus.HOLD_REPORTED_HAZARD,r.status)
        assertEquals(e.id,r.findings.single().eventId)
        assertTrue(r.findings.single().distanceM!!<1.0)
    }
    @Test fun hazardNearMiddleAndBeyondEndpointUseCorrectSegmentDistance() {
        assertEquals(0.0,HazardRouteAssessment.segmentDistance(point(0.0,0.005),point(0.0,0.0),point(0.0,0.01)),0.001)
        val outside=HazardRouteAssessment.segmentDistance(point(0.0,0.02),point(0.0,0.0),point(0.0,0.01))
        assertEquals(1111.95,outside,1.0)
    }
    @Test fun uncertaintyCanTurnANearMissIntoAHold() {
        val near=point(0.001,0.005,error=100.0)
        assertEquals(AssessmentStatus.HOLD_REPORTED_HAZARD,result(listOf(hazard(h=observation(near)))).status)
        val precise=near.copy(uncertaintyM=1.0)
        assertEquals(AssessmentStatus.NO_KNOWN_INTERSECTION,result(listOf(hazard(h=observation(precise)))).status)
    }
    @Test fun neitherNoReportsNorUnknownLocationsProduceSafeRoute() {
        assertEquals(AssessmentStatus.LOCATION_UNCERTAIN,result(emptyList()).status)
        val unknown=GeoEstimate(null,null,null,null,FixSource.UNKNOWN)
        val r=result(listOf(hazard(h=observation(unknown))))
        assertEquals(AssessmentStatus.LOCATION_UNCERTAIN,r.status)
        assertTrue(r.findings.single().distanceM==null)
        assertFalse(AssessmentStatus.entries.any{it.name.contains("SAFE")})
    }
    @Test fun futureStaleAndMockOriginsCannotBeUsedToExcludeDanger() {
        val far=hazard(h=observation(point(0.02,0.005)))
        for(origin in listOf(point(0.0,0.0,time=now-121_000),point(0.0,0.0,time=now+1000),point(0.0,0.0,source=FixSource.MOCK),point(0.0,0.0,error=null))) {
            assertEquals(AssessmentStatus.LOCATION_UNCERTAIN,result(listOf(far),path().copy(points=listOf(origin,path().points.last()))).status)
        }
    }
    @Test fun staleHazardStillBlocksAndDoesNotExpireIntoSafety() {
        val stale=hazard(h=observation(time=now-86_400_000))
        val r=result(listOf(stale));assertEquals(AssessmentStatus.HOLD_REPORTED_HAZARD,r.status)
        assertTrue(r.warnings.any{it.contains("time alone never clears")})
    }
    @Test fun fixTimestampIsNotHazardObservationTimestamp() {
        val h=hazard(h=observation(point(0.02,0.005),time=null))
        val r=result(listOf(h));assertEquals(AssessmentStatus.LOCATION_UNCERTAIN,r.status)
        assertTrue(r.warnings.any{it.contains("age unknown")})
    }
    @Test fun originalReporterAndMultipleKeysCannotEraseHazardWithClearClaims() {
        val s=signer();val e=hazard(s)
        val clear=listOf(s.event("HAZARD_CLEAR",e.incident,e.id,"I think clear"),signer().event("HAZARD_CLEAR",e.incident,e.id,"Looks clear"),signer().event("HAZARD_CLEAR",e.incident,e.id,"All clear"))
        assertEquals(AssessmentStatus.HOLD_REPORTED_HAZARD,result(listOf(e)+clear).status)
    }
    @Test fun updateMovingTheZoneAwayCannotEraseOriginalFootprint() {
        val s=signer();val e=hazard(s);val moved=observation(point(0.03,0.03))
        val update=s.event("HAZARD_UPDATE",e.incident,e.id,"New location estimate",moved.detail(),moved.level())
        assertEquals(2,HazardHistory.groups(listOf(update,e)).single().observations.size)
        assertEquals(AssessmentStatus.HOLD_REPORTED_HAZARD,result(listOf(update,e)).status)
    }
    @Test fun otherDeviceCannotUpdateAnotherReportersGeometry() {
        val e=hazard();val moved=observation(point(0.03,0.03))
        val forged=signer().event("HAZARD_UPDATE",e.incident,e.id,"Pretend author",moved.detail(),moved.level())
        assertEquals(1,HazardHistory.groups(listOf(e,forged)).single().observations.size)
    }
    @Test fun signedBytesPreserveGeometryAndTamperingIsRejected() {
        val e=hazard();val decoded=PeerEvent.decode(e.encode())
        assertEquals(e.detail,decoded.detail)
        assertFalse(e.copy(detail=observation(point(1.0,1.0)).detail()).verified())
        assertEquals(observation(),HazardObservation.parse(decoded.detail,decoded.level))
    }
    @Test fun invalidCoordinatesAndNonFiniteValuesAreRejected() {
        for(p in listOf(point(Double.NaN,0.0),point(91.0,0.0),point(0.0,181.0),point(0.0,Double.POSITIVE_INFINITY),point(0.0,0.0,error=0.0),point(0.0,0.0,error=-2.0)))
            assertThrows(IllegalArgumentException::class.java){p.validate()}
        assertThrows(IllegalArgumentException::class.java){observation().copy(radiusM=Double.NaN).validate()}
        assertThrows(IllegalArgumentException::class.java){observation().copy(radiusM=-1.0).validate()}
        assertThrows(IllegalArgumentException::class.java){GeoEstimate(null,0.0,null,null,FixSource.UNKNOWN).validate()}
    }
    @Test fun routeLimitsFailClosedAndRepeatedPointsDoNotCrash() {
        assertEquals(AssessmentStatus.NO_ROUTE,result(emptyList(),RouteCandidate("Empty",emptyList())).status)
        assertEquals(AssessmentStatus.NO_ROUTE,result(emptyList(),RouteCandidate("Long",listOf(point(0.0,0.0),point(0.0,1.0)))).status)
        assertEquals(0.0,HazardRouteAssessment.segmentDistance(point(0.0,0.0),point(0.0,0.0),point(0.0,0.0)),0.001)
    }
    @Test fun datelineAndHighLatitudeGeometryUseShortArc() {
        val a=point(0.0,179.99);val b=point(0.0,-179.99)
        assertEquals(2223.9,HazardRouteAssessment.distance(a,b),2.0)
        assertEquals(0.0,HazardRouteAssessment.segmentDistance(point(0.0,180.0),a,b),0.01)
        val polar=HazardRouteAssessment.segmentDistance(point(89.99,0.0),point(89.99,-5.0),point(89.99,5.0))
        assertTrue(polar.isFinite() && polar<10.0)
    }
    @Test fun blockedAlternativeAndNonIntersectingAlternativeStayDistinctButNeverSafe() {
        val e=hazard();val a=path()
        val b=RouteCandidate("Detour",listOf(point(0.0,0.0),point(0.003,0.0),point(0.003,0.01),point(0.0,0.01)))
        // Endpoint itself is hazardous, so a detour to that endpoint must still hold.
        assertEquals(AssessmentStatus.HOLD_REPORTED_HAZARD,result(listOf(e),a).status)
        assertEquals(AssessmentStatus.HOLD_REPORTED_HAZARD,result(listOf(e),b).status)
        val middle=hazard(h=observation(point(0.0,0.005)))
        assertEquals(AssessmentStatus.NO_KNOWN_INTERSECTION,result(listOf(middle),b).status)
    }
    @Test fun cautionIsSeparateFromBlockingAndBoatClaimsDoNotOverrideBlocks() {
        assertEquals(AssessmentStatus.CAUTION_REPORTED_HAZARD,result(listOf(hazard(h=observation(severity=Restriction.CAUTION)))).status)
        val r=result(listOf(hazard()))
        assertEquals(AssessmentStatus.HOLD_REPORTED_HAZARD,r.status)
        assertTrue(r.explanation().contains("equipment claims"))
    }
    @Test fun hazardReplaysAreIdempotentAndDoNotCancelArrivals() {
        val s=signer();val responder=signer();val report=s.event("REPORT",text="TEST need",level="HIGH")
        val offer=responder.event("VOLUNTEER",report.id,report.id,"Boat","Available")
        val assignment=s.event("ASSIGN",report.id,offer.id,fingerprint("CODE".toByteArray()))
        val arrival=responder.event("ARRIVAL",report.id,assignment.id,"CODE")
        val e=hazard();val ledger=PeerLedger(listOf(report,offer,assignment,arrival,e))
        repeat(20){assertFalse(ledger.merge(e))}
        assertEquals(1,HazardHistory.groups(ledger.snapshot()).size)
        assertEquals(1,ledger.views().single().arrivals.size)
    }
    @Test fun hazardBudgetDoesNotConsumeAllReportCapacity() {
        val s=signer();val ledger=PeerLedger();repeat(24){ledger.merge(hazard(s))}
        assertThrows(IllegalArgumentException::class.java){ledger.merge(hazard(s))}
        assertTrue(ledger.merge(s.event("REPORT",text="New incident",level="HIGH")))
    }
    @Test fun closestSegmentDistanceIsNeverWorseThanEitherEndpoint() {
        val random=java.util.Random(81)
        repeat(150){
            val lat=random.nextDouble()*160-80;val lon=random.nextDouble()*340-170
            val a=point(lat,lon);val b=point(lat+0.01,lon+0.02);val p=point(lat+random.nextDouble()*0.02-0.005,lon+random.nextDouble()*0.04-0.01)
            val d=HazardRouteAssessment.segmentDistance(p,a,b)
            assertTrue(d>=0 && d<=minOf(HazardRouteAssessment.distance(p,a),HazardRouteAssessment.distance(p,b))+0.001)
        }
    }
    @Test fun localFixUsesMonotonicAgeSoWallClockChangesCannotRefreshIt() {
        val origin=point(0.0,0.0,time=now).copy(localElapsedMs=1000)
        val route=path().copy(points=listOf(origin,path().points.last()))
        val h=hazard(h=observation(point(0.03,0.03)))
        val r=HazardRouteAssessment.assess(route,HazardHistory.groups(listOf(h)),now,elapsedNowMs=200_000)
        assertEquals(AssessmentStatus.LOCATION_UNCERTAIN,r.status)
        assertEquals(199_000L,origin.age(now+9_999_999,200_000))
        assertNull(origin.age(now,500))
    }
}
