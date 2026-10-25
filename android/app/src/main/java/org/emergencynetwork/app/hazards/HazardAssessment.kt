package org.emergencynetwork.app.hazards

import org.emergencynetwork.app.peer.PeerEvent
import kotlin.math.*

enum class FixSource { GPS, NETWORK, MANUAL, MOCK, UNKNOWN }

data class GeoEstimate(val latitude:Double?,val longitude:Double?,val uncertaintyM:Double?,
    val observedEpochMs:Long?,val source:FixSource,val localElapsedMs:Long?=null) {
    fun validate() {
        require((latitude==null)==(longitude==null)){"Latitude and longitude must both be supplied or both unknown"}
        latitude?.let {require(it.isFinite() && it in -90.0..90.0){"Invalid latitude"}}
        longitude?.let {require(it.isFinite() && it in -180.0..180.0){"Invalid longitude"}}
        uncertaintyM?.let {require(it.isFinite() && it in 1.0..100_000.0){"Uncertainty must be 1–100000 metres; unknown is not zero"}}
        observedEpochMs?.let {require(it>=0){"Invalid observation time"}}
        localElapsedMs?.let{require(it>=0)}
    }
    fun age(now:Long,elapsedNowMs:Long?=null):Long? {
        if(localElapsedMs!=null && elapsedNowMs!=null)return if(elapsedNowMs>=localElapsedMs)elapsedNowMs-localElapsedMs else null
        return observedEpochMs?.let{if(it<=now)now-it else null}
    }
    fun isFreshDeviceFix(now:Long,elapsedNowMs:Long?=null)=latitude!=null && uncertaintyM!=null && uncertaintyM<=100 &&
        source in setOf(FixSource.GPS,FixSource.NETWORK) && age(now,elapsedNowMs)?.let{it<=120_000}==true
}

enum class HazardKind { FLOOD, FIRE_SMOKE, DEBRIS, POWER_LINE, ROAD_DAMAGE, OTHER }
enum class Restriction { CAUTION, BLOCK }
data class HazardObservation(val location:GeoEstimate,val radiusM:Double,val kind:HazardKind,val restriction:Restriction,val observedEpochMs:Long?=null) {
    fun validate(){location.validate();require(observedEpochMs==null || observedEpochMs>=0);require(radiusM.isFinite() && radiusM in 1.0..10_000.0){"Hazard radius must be 1–10000 metres"}}
    fun detail():String {
        validate()
        return listOf("H1",location.latitude,location.longitude,location.uncertaintyM,radiusM,location.observedEpochMs,location.source.name,observedEpochMs)
            .joinToString(";"){it?.toString()?:"?"}
    }
    fun level()="${kind.name}:${restriction.name}"
    companion object {
        fun parse(detail:String,level:String):HazardObservation {
            val f=detail.split(';');val l=level.split(':');require(f.size==8 && f[0]=="H1" && l.size==2){"Invalid hazard profile"}
            fun number(index:Int)=if(f[index]=="?")null else f[index].toDouble()
            val time=if(f[5]=="?")null else f[5].toLong()
            return HazardObservation(GeoEstimate(number(1),number(2),number(3),time,FixSource.valueOf(f[6])),f[4].toDouble(),
                HazardKind.valueOf(l[0]),Restriction.valueOf(l[1]),if(f[7]=="?")null else f[7].toLong()).also{it.validate()}
        }
    }
}

data class SharedHazard(val root:PeerEvent,val observations:List<PeerEvent>,val clearClaims:List<PeerEvent>)
object HazardHistory {
    fun validateEventFields(kind:String,id:String,ref:String,text:String,detail:String,level:String) {
        require(text.isNotBlank()){"Describe what you observed"}
        if(kind=="HAZARD")require(ref.isEmpty()) else require(ref==java.util.UUID.fromString(ref).toString() && ref!=id)
        if(kind=="HAZARD_CLEAR")require(detail.isEmpty() && level.isEmpty()) else HazardObservation.parse(detail,level)
    }
    fun groups(events:List<PeerEvent>):List<SharedHazard> = events.filter{it.kind=="HAZARD"}.map { root ->
        SharedHazard(root,listOf(root)+events.filter{it.kind=="HAZARD_UPDATE" && it.ref==root.id && it.actor==root.actor && it.incident==root.incident},
            events.filter{it.kind=="HAZARD_CLEAR" && it.ref==root.id && it.incident==root.incident})
    }
}

data class RouteCandidate(val name:String,val points:List<GeoEstimate>)
data class SegmentFinding(val eventId:String,val reporter:String,val segment:Int,val distanceM:Double?,val bufferM:Double?,
    val restriction:Restriction,val note:String)
enum class AssessmentStatus { HOLD_REPORTED_HAZARD, CAUTION_REPORTED_HAZARD, LOCATION_UNCERTAIN, NO_KNOWN_INTERSECTION, NO_ROUTE }
data class RouteAssessment(val name:String,val status:AssessmentStatus,val lengthM:Double?,val findings:List<SegmentFinding>,val warnings:List<String>) {
    fun explanation():String = buildString {
        append("${status.name.replace('_',' ')}\n")
        append("Proposed path: $name. ")
        if(lengthM!=null)append("Approximate geometry length ${lengthM.roundToInt()} m, not walking distance or ETA. ")
        append("${findings.size} reported-hazard finding(s).\n")
        findings.take(40).forEach { append("• segment ${it.segment+1}, event ${it.eventId.take(8)}, device ${it.reporter.take(12)}: ${it.note}\n") }
        if(findings.size>40)append("Additional findings: ${findings.size-40}; do not interpret truncated detail as clearance.\n")
        warnings.forEach{append("• $it\n")}
        append("Not navigation or permission to travel. Geometry is a user-proposed corridor, not a verified road. Missing reports, signatures, equipment claims and clearance claims do not establish safety. Recheck physical conditions; do not enter reported danger.")
    }
}

/** Whole spherical segments, expanded by uncertainty and an explicit model margin.
 * No distance is interpreted as a reliable GPS fix or a verified walkable road. */
object HazardRouteAssessment {
    private const val EARTH=6_371_008.8
    private data class V(val x:Double,val y:Double,val z:Double) {
        fun dot(b:V)=x*b.x+y*b.y+z*b.z
        fun cross(b:V)=V(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x)
        fun norm()=sqrt(dot(this))
        fun scale(s:Double)=V(x*s,y*s,z*s)
        fun minus(b:V)=V(x-b.x,y-b.y,z-b.z)
    }
    private fun vector(p:GeoEstimate):V {
        p.validate();require(p.latitude!=null)
        val lat=Math.toRadians(p.latitude);val lon=Math.toRadians(p.longitude!!)
        return V(cos(lat)*cos(lon),cos(lat)*sin(lon),sin(lat))
    }
    private fun angle(a:V,b:V)=atan2(a.cross(b).norm(),a.dot(b).coerceIn(-1.0,1.0))
    fun distance(a:GeoEstimate,b:GeoEstimate)=angle(vector(a),vector(b))*EARTH
    fun segmentDistance(point:GeoEstimate,start:GeoEstimate,end:GeoEstimate):Double {
        val p=vector(point);val a=vector(start);val b=vector(end);val arc=angle(a,b)
        if(arc<1e-12)return angle(p,a)*EARTH
        require(arc<Math.PI-1e-6){"Antipodal endpoints do not define a unique corridor"}
        val cross=a.cross(b);val normal=cross.scale(1.0/cross.norm())
        val projected=p.minus(normal.scale(p.dot(normal)));val norm=projected.norm()
        if(norm<1e-12)return min(angle(p,a),angle(p,b))*EARTH
        val q=projected.scale(1.0/norm)
        return if(angle(a,q)+angle(q,b)<=arc+1e-10)angle(p,q)*EARTH else min(angle(p,a),angle(p,b))*EARTH
    }
    fun assess(candidate:RouteCandidate,hazards:List<SharedHazard>,now:Long,corridorM:Double=30.0,elapsedNowMs:Long?=null):RouteAssessment {
        require(candidate.name.length<=80 && corridorM.isFinite() && corridorM in 5.0..500.0)
        if(candidate.points.size !in 2..16)return RouteAssessment(candidate.name,AssessmentStatus.NO_ROUTE,null,emptyList(),listOf("Supply 2–16 waypoints. A straight line is not a road."))
        candidate.points.forEach{it.validate()}
        if(candidate.points.any{it.latitude==null})return RouteAssessment(candidate.name,AssessmentStatus.LOCATION_UNCERTAIN,null,emptyList(),listOf("A waypoint has unknown coordinates; no intersection exclusion is possible."))
        val lengths=candidate.points.zipWithNext().map{(a,b)->distance(a,b)}
        if(lengths.any{it>5_000} || lengths.sum()>20_000)return RouteAssessment(candidate.name,AssessmentStatus.NO_ROUTE,null,emptyList(),listOf("Supported local geometry: at most 5 km per segment and 20 km total. Add actual intermediate waypoints; do not infer roads."))
        val findings=mutableListOf<SegmentFinding>();val warnings=linkedSetOf<String>()
        var unknown=candidate.points.any{it.uncertaintyM==null}
        if(unknown)warnings+="Waypoint uncertainty is unknown; distance cannot exclude a hazard."
        if(!candidate.points.first().isFreshDeviceFix(now,elapsedNowMs)) {
            unknown=true;warnings+="Origin is manual, mock, stale, future-dated or has unknown/poor accuracy. Current physical origin is unverified."
        }
        if(candidate.points.any{it.source==FixSource.MOCK})warnings+="A mock location is present; it is not physical-location evidence."
        if(hazards.isEmpty()) {unknown=true;warnings+="No hazard observations received. This is missing evidence, not an all-clear."}
        for(group in hazards) {
            if(group.clearClaims.isNotEmpty())warnings+="Hazard ${group.root.id.take(8)} has clearance claim(s); these do not remove the original or updated reported zones. Distinct keys are not verified independent witnesses."
            for(event in group.observations) {
                val h=HazardObservation.parse(event.detail,event.level);val age=h.observedEpochMs?.let{if(it<=now)now-it else null}
                val dated=age!=null && age<=15*60_000L
                if(!dated){unknown=true;warnings+="Hazard ${event.id.take(8)} is stale/future-dated or age unknown. It remains relevant; time alone never clears danger."}
                if(h.location.source in setOf(FixSource.GPS,FixSource.NETWORK) && h.location.age(now)?.let{it<=120_000}!=true){unknown=true;warnings+="Hazard ${event.id.take(8)} used a stale/unknown-age device fix. Fix time and hazard observation time are separate."}
                if(h.location.source==FixSource.MOCK)warnings+="Hazard ${event.id.take(8)} uses a claimed mock location; authenticity/location are unverified."
                if(h.location.latitude==null || h.location.uncertaintyM==null) {
                    unknown=true;findings+=SegmentFinding(event.id,event.actor,0,null,null,h.restriction,"Hazard position or uncertainty unknown; cannot exclude this observation.");continue
                }
                for(i in lengths.indices) {
                    val a=candidate.points[i];val b=candidate.points[i+1]
                    if(a.uncertaintyM==null || b.uncertaintyM==null){unknown=true;continue}
                    val distance=segmentDistance(h.location,a,b)
                    // 1% of segment length + 5m is a conservative numeric/spherical-model
                    // margin, not a measured location accuracy or a safety certificate.
                    val buffer=h.radiusM+h.location.uncertaintyM+max(a.uncertaintyM,b.uncertaintyM)+corridorM+5+lengths[i]*0.01
                    if(distance<=buffer)findings+=SegmentFinding(event.id,event.actor,i,distance,buffer,h.restriction,
                        "${h.kind}: ${h.restriction}; distance ~${distance.roundToInt()}m, expanded radius ~${buffer.roundToInt()}m (hazard radius + both uncertainties + corridor/model margin). ${if(dated)"Reported time is a claim, not trusted clock proof." else "Stale/unknown-age zone retained."}")
                }
            }
        }
        val intersecting=findings.filter{it.distanceM!=null}
        val status=when {
            intersecting.any{it.restriction==Restriction.BLOCK}->AssessmentStatus.HOLD_REPORTED_HAZARD
            unknown->AssessmentStatus.LOCATION_UNCERTAIN
            intersecting.isNotEmpty()->AssessmentStatus.CAUTION_REPORTED_HAZARD
            else->AssessmentStatus.NO_KNOWN_INTERSECTION
        }
        warnings+="Observed times, GPS accuracy and sources can be spoofed. A small claimed error radius is not proof of actual accuracy."
        return RouteAssessment(candidate.name,status,lengths.sum(),findings,warnings.toList())
    }
}
