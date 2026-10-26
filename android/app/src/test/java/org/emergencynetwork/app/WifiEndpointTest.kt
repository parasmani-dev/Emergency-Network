package org.emergencynetwork.app

import org.emergencynetwork.app.wifi.WifiEndpoint
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress

class WifiEndpointTest {
    @Test fun privateRouterAndHotspotAddressesAreAccepted(){for(s in listOf("192.168.1.20","192.168.43.1","10.0.2.15","172.16.1.2","172.31.255.1","127.0.0.1","169.254.1.2"))assertEquals(s,WifiEndpoint.parse(s).hostAddress)}
    @Test fun websitesPublicIpsAndMalformedInputCannotBecomeRemoteEndpoints(){for(s in listOf("example.com","https://192.168.1.1","8.8.8.8","172.32.1.2","0.0.0.0","224.0.0.1","192.168.01.1","192.168.1.256","192.168.1","192.168.1.1:1234"))assertThrows(IllegalArgumentException::class.java){WifiEndpoint.parse(s)}}
    @Test fun linkLocalAndUniqueLocalIpv6AreLocalButMulticastIsNot(){assertTrue(WifiEndpoint.allowed(InetAddress.getByName("fe80::1")));assertTrue(WifiEndpoint.allowed(InetAddress.getByName("fd12::1")));assertFalse(WifiEndpoint.allowed(InetAddress.getByName("ff02::1")));assertFalse(WifiEndpoint.allowed(InetAddress.getByName("2001:4860:4860::8888")))}
}
