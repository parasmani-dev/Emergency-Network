package org.emergencynetwork.app

import org.emergencynetwork.app.peer.LinkApproval
import org.emergencynetwork.app.peer.MapPin
import org.junit.Assert.*
import org.junit.Test
import java.io.*

class MapPinTest {
    private val session = "a".repeat(64)

    @Test fun pinsRequireBothVersionsToSupportThem() {
        for (local in listOf(false, true)) for (remote in listOf(false, true)) {
            val input = ByteArrayOutputStream()
            DataOutputStream(input).apply { writeUTF("EN-READY-1"); writeUTF(session); writeByte(if (remote) 2 else 1) }
            val reply = ByteArrayOutputStream()
            assertEquals(local && remote, LinkApproval.exchange(DataInputStream(input.toByteArray().inputStream()),
                DataOutputStream(reply), session, true, local))
            // An older peer can still read the response as its original Boolean.
            DataInputStream(reply.toByteArray().inputStream()).apply {
                assertEquals("EN-READY-1", readUTF()); assertEquals(session, readUTF()); assertTrue(readBoolean())
            }
        }
    }

    @Test fun ageSurvivesTransferBetweenIndependentPhoneClocks() {
        val pin = MapPin(20.0, -179.99, 14.0, 560_000)
        val bytes = ByteArrayOutputStream()
        pin.writeIfFresh(DataOutputStream(bytes), 570_000)
        DataInputStream(bytes.toByteArray().inputStream()).use {
            assertEquals(MapPin.FRAME, it.readInt())
            val received = MapPin.read(it, 2000)
            assertEquals(pin.copy(fixedAtMs = -8000), received)
            assertTrue(received.fresh(111_999))
            assertFalse(received.fresh(112_000))
        }
        bytes.reset()
        pin.writeIfFresh(DataOutputStream(bytes), 680_000)
        assertEquals(0, bytes.size())
    }

    @Test fun rejectsInvalidCoordinatesAccuracyAndAges() {
        fun read(lat: Double, lon: Double, accuracy: Double, age: Int) {
            val bytes = ByteArrayOutputStream()
            DataOutputStream(bytes).apply { writeDouble(lat); writeDouble(lon); writeDouble(accuracy); writeInt(age) }
            MapPin.read(DataInputStream(bytes.toByteArray().inputStream()), 1000)
        }
        assertThrows(IllegalArgumentException::class.java) { read(Double.NaN, 0.0, 1.0, 0) }
        assertThrows(IllegalArgumentException::class.java) { read(0.0, 181.0, 1.0, 0) }
        assertThrows(IllegalArgumentException::class.java) { read(0.0, 0.0, 0.0, 0) }
        assertThrows(IllegalArgumentException::class.java) { read(0.0, 0.0, 1.0, -1) }
        assertThrows(IllegalArgumentException::class.java) { read(0.0, 0.0, 1.0, 120000) }
    }
}
