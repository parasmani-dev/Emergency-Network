package org.emergencynetwork.app.peer

import java.io.DataInputStream
import java.io.DataOutputStream

/** One foreground fix, scoped to a single approved socket. Monotonic time is local to each phone. */
data class MapPin(val latitude: Double, val longitude: Double, val accuracy: Double, val fixedAtMs: Long) {
    init {
        require(latitude in -90.0..90.0 && longitude in -180.0..180.0)
        require(accuracy in 1.0..100_000.0)
    }

    fun fresh(now: Long) = now - fixedAtMs in 0 until LIFETIME_MS

    fun writeIfFresh(out: DataOutputStream, now: Long) {
        if (!fresh(now)) return
        out.writeInt(FRAME)
        writeBody(out, now)
        out.flush()
    }

    internal fun writeBody(out: DataOutputStream, now: Long) {
        out.writeDouble(latitude)
        out.writeDouble(longitude)
        out.writeDouble(accuracy)
        out.writeInt((now - fixedAtMs).toInt())
    }

    companion object {
        const val FRAME = -1
        const val LIFETIME_MS = 120_000L

        fun read(input: DataInputStream, now: Long): MapPin {
            val lat = input.readDouble()
            val lon = input.readDouble()
            val accuracy = input.readDouble()
            val age = input.readInt().toLong()
            require(age in 0 until LIFETIME_MS)
            return MapPin(lat, lon, accuracy, now - age)
        }
    }
}

data class MapPeer(val sessionId: String, val actor: String, val supportsPins: Boolean, val pin: MapPin?, val live: LiveState? = null)
