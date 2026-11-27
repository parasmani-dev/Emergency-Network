package org.emergencynetwork.app

import org.emergencynetwork.app.peer.PeerLinkInfo
import org.emergencynetwork.app.peer.PeerLinkState
import org.emergencynetwork.app.radar.RadarConnection
import org.emergencynetwork.app.radar.radarConnections
import org.junit.Assert.assertEquals
import org.junit.Test

class RadarConnectionsTest {
    @Test fun radarIncludesEveryConnectedIdentityAndCombinesDuplicateTransports() {
        val bluetooth = listOf(
            PeerLinkInfo("1", "Multi-transport", PeerLinkState.CONNECTED, "both"),
            PeerLinkInfo("2", "Bluetooth", PeerLinkState.CONNECTED, "radio"),
            PeerLinkInfo("3", "Disconnected", PeerLinkState.RECONNECTING, "old"),
            PeerLinkInfo("4", "Pending identity", PeerLinkState.CONNECTED)
        )
        assertEquals(listOf(
            RadarConnection("both", listOf("Bluetooth", "Wi-Fi")),
            RadarConnection("radio", listOf("Bluetooth")),
            RadarConnection("wifi", listOf("Wi-Fi"))
        ), radarConnections(bluetooth, setOf("wifi", "both")))
    }
}
