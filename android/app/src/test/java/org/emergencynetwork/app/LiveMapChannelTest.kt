package org.emergencynetwork.app

import org.emergencynetwork.app.peer.*
import org.junit.Assert.*
import org.junit.Test
import java.io.*

class LiveMapChannelTest {
    private class Phone {
        val frames = ArrayDeque<LiveFrame>()
        val link = LiveMapChannel { frames.addLast(it); true }
        fun deliver(other: Phone, now: Long) {
            while (frames.isNotEmpty()) {
                val frame = frames.removeFirst()
                if (frame.kind == LiveFrame.FIX && !link.mayWrite(frame.round)) continue
                val buffer = ByteArrayOutputStream()
                frame.write(DataOutputStream(buffer), now)
                if (buffer.size() == 0) continue
                DataInputStream(buffer.toByteArray().inputStream()).use {
                    other.link.receive(LiveFrame.read(it.readInt(), it, now), now)
                    assertEquals(0, it.available())
                }
            }
        }
    }
    private val first = MapPin(20.0, 75.0, 10.0, 1000)
    private fun connect(a: Phone, b: Phone) {
        assertTrue(a.link.agree(null, 1000))
        a.deliver(b, 1000)
        assertFalse(a.link.offer(first, 1000))
        assertFalse(b.link.offer(first, 1000))
        assertTrue(b.link.agree(b.link.snapshot(1000).round, 1000))
        b.deliver(a, 1000)
    }

    @Test fun bothMarkersMoveAndStaleFixesDisappear() {
        val a = Phone(); val b = Phone()
        connect(a,b)
        for (i in 0..3) {
            val now = 1000L + i * 4000
            val here = first.copy(latitude = 20.0 + i * 0.0001, fixedAtMs = now)
            val there = here.copy(longitude = 75.01 + i * 0.0001)
            assertTrue(a.link.offer(here, now)); assertTrue(b.link.offer(there, now))
            a.deliver(b, now); b.deliver(a, now)
            assertEquals(here,b.link.snapshot(now).remote); assertEquals(there,a.link.snapshot(now).remote)
        }
        assertNull(a.link.snapshot(43_000).remote)
        assertEquals(LivePhase.ACTIVE, a.link.snapshot(43_000).phase)
    }

    @Test fun eitherEndCanRevokeAndQueuedOrPreviousRoundFixesAreDiscarded() {
        for (senderStops in listOf(true,false)) {
            val a = Phone(); val b = Phone()
            connect(a,b)
            val old = a.link.snapshot(1000).round!!
            assertTrue(a.link.offer(first,1000))
            if (senderStops) { a.link.stop(old); a.deliver(b,1000) }
            else { b.link.stop(old); b.deliver(a,1000); a.deliver(b,1000) }
            assertEquals(LiveState(), a.link.snapshot(1000)); assertEquals(LiveState(),b.link.snapshot(1000))
            connect(a,b)
            b.link.receive(LiveFrame(LiveFrame.FIX,old,first),1000)
            assertNull(b.link.snapshot(1000).remote)
            assertNotEquals(old,b.link.snapshot(1000).round)
        }
    }

    @Test fun simultaneousInvitationsConverge() {
        val a = Phone(); val b = Phone()
        a.link.agree(null,1000); b.link.agree(null,1000)
        a.deliver(b,1000); b.deliver(a,1000); a.deliver(b,1000)
        assertEquals(LivePhase.ACTIVE,a.link.snapshot(1000).phase)
        assertEquals(a.link.snapshot(1000),b.link.snapshot(1000))
    }

    @Test fun declinedExpiredAndDisconnectedSessionsCannotSendLocations() {
        val a = Phone(); val b = Phone()
        a.link.agree(null,1000); a.deliver(b,1000)
        b.link.stop(b.link.snapshot(1000).round); b.deliver(a,1000)
        assertFalse(a.link.offer(first,1000))
        a.link.agree(null,1000); a.deliver(b,1000)
        val round = b.link.snapshot(1000).round
        assertFalse(b.link.agree(round,62_000))
        assertEquals(LiveState(),a.link.snapshot(62_000))
        val reconnected = Phone()
        reconnected.link.receive(LiveFrame(LiveFrame.ACCEPT,round!!),63_000)
        assertFalse(reconnected.link.offer(first,63_000))
    }
}
