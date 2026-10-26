package org.emergencynetwork.app.wifi

import java.net.InetAddress

object WifiEndpoint {
    fun allowed(a:InetAddress):Boolean = !a.isAnyLocalAddress && !a.isMulticastAddress && (a.isLoopbackAddress||a.isSiteLocalAddress||a.isLinkLocalAddress||(a.address.size==16&&(a.address[0].toInt() and 0xfe)==0xfc))
    fun parse(raw:String):InetAddress {
        val parts=raw.trim().split('.');require(parts.size==4&&parts.all{it.matches(Regex("0|[1-9][0-9]{0,2}"))&&(it.toIntOrNull()?:256) in 0..255}){"Enter the host phone's local IPv4 address, not a website"}
        return InetAddress.getByAddress(parts.map{it.toInt().toByte()}.toByteArray()).also{require(allowed(it)){"Only local-network addresses are allowed"}}
    }
}
