package org.emergencynetwork.app.authority

import org.emergencynetwork.app.peer.*
import java.io.*
import java.time.Instant
import java.util.Base64
import java.util.zip.*

/** Offline handoff only. CAP Test status deliberately prevents a prototype becoming an operational alert. */
object ReliefExport {
    private fun xml(s:String)=buildString {
        s.codePoints().forEach { raw ->
            val point=if(raw==9 || raw==10 || raw==13 || raw in 0x20..0xd7ff || raw in 0xe000..0xfffd || raw in 0x10000..0x10ffff)raw else 0xfffd
            when(point){38->append("&amp;");60->append("&lt;");62->append("&gt;");34->append("&quot;");39->append("&apos;");else->appendCodePoint(point)}
        }
    }
    fun cap(e:PeerEvent,events:List<PeerEvent>,trusted:Set<String>,epochMs:Long):String {
        require(e.kind in setOf("REPORT","OFFICIAL_DISPATCH","OFFICIAL_ADVISORY"))
        val authority=AuthorityPolicy.verified(e,events,trusted)
        val time=if(e.kind=="REPORT")epochMs else AuthorityPolicy.stamp(e.level).epochMs
        val sent=java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ssxxx").withZone(java.time.ZoneOffset.UTC).format(Instant.ofEpochMilli(time))
        return """<?xml version="1.0" encoding="UTF-8"?>
<alert xmlns="urn:oasis:names:tc:emergency:cap:1.2">
<identifier>${e.id}</identifier><sender>device-${e.actor}</sender><sent>${sent}</sent>
<status>Test</status><msgType>Alert</msgType><scope>Restricted</scope><restriction>Research handoff to explicitly selected recipient</restriction>
<note>Prototype export; not an operational alert or NDMA submission. Device wall clock is unverified. REPORT sent time is export time. Original signed bytes are in ledger.json.</note>
<info><language>en-IN</language><category>Safety</category><event>${xml(e.kind)}</event><urgency>Unknown</urgency><severity>Unknown</severity><certainty>Unknown</certainty>
<senderName>${if(authority)"Locally approved authority key" else "Unverified source"}</senderName><headline>${xml(e.kind)}</headline><description>${xml(e.text)}</description>
<parameter><valueName>localKeyApproval</valueName><value>$authority</value></parameter>
<parameter><valueName>incident</valueName><value>${e.incident}</value></parameter>
<area><areaDesc>${xml(if(e.kind=="REPORT")e.detail.ifBlank{"Location unknown"} else "See advisory text; geographic extent unverified")}</areaDesc></area></info></alert>"""
    }
    fun summary(events:List<PeerEvent>,trusted:Set<String>):String=buildString {
        appendLine("EMERGENCY COMMUNITY REPORTS — REQUIRES VERIFICATION")
        appendLine("Device clocks, identities, capabilities and locations are unverified. Status is based on signed claims, not independent confirmation. Export is not official receipt or a rescue commitment.")
        val views=PeerLedger(events).views()
        appendLine("Reports: ${views.size}; active: ${views.count{!it.resolved}}; resolved: ${views.count{it.resolved}}")
        views.forEachIndexed { i,v ->
            appendLine("\n${i+1}. ${v.report.level} | ${v.status}")
            appendLine("Report ID: ${v.report.id}")
            appendLine("Reporter (self-declared): ${org.emergencynetwork.app.profile.SharedProfiles.label(events,v.report.actor)}")
            appendLine("Need: ${v.report.text}");appendLine("Location (unverified): ${v.report.detail.ifBlank{"Unknown"}}")
            appendLine("Stored by ${v.receipts.size} other device(s); storage does not mean help accepted.")
        }
        appendLine("\nCAMPS AND PUBLIC ADVISORIES")
        events.filter{it.kind=="OFFICIAL_ADVISORY"}.forEach { e ->
            appendLine("${AdvisoryPresentation.category(e.detail)} | ${if(AuthorityPolicy.verified(e,events,trusted))"Locally approved source key" else "UNVERIFIED AUTHORITY CLAIM"}")
            appendLine(e.text);appendLine("ID: ${e.id}")
        }
    }
    fun write(output:OutputStream,events:List<PeerEvent>,trusted:Set<String>,epochMs:Long) {
        require(events.size<=512)
        ZipOutputStream(output).use { zip ->
            fun entry(name:String,bytes:ByteArray){zip.putNextEntry(ZipEntry(name));zip.write(bytes);zip.closeEntry()}
            val encoded=events.joinToString(",",prefix="{\"format\":\"EN-PEER-1-original-signed-bytes\",\"events\":[",postfix="]}") {
                "\"${Base64.getEncoder().encodeToString(it.encode())}\""
            }
            entry("REPORTS.txt",summary(events,trusted).toByteArray(Charsets.UTF_8))
            entry("ledger.json",encoded.toByteArray(Charsets.UTF_8))
            events.filter{it.kind in setOf("REPORT","OFFICIAL_DISPATCH","OFFICIAL_ADVISORY")}.forEach {
                entry("cap/${it.id}.xml",cap(it,events,trusted,epochMs).toByteArray(Charsets.UTF_8))
            }
            entry("README.txt","Research CAP 1.2 Test-status export. No government accreditation or automatic NDMA upload. Contains sensitive report/location data and signed source frames. Share only with an intended recipient. Local approval is not government identity verification.".toByteArray())
        }
    }
}
