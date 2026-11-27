package org.emergencynetwork.app.peer

import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.UUID

enum class LivePhase { IDLE, INCOMING, WAITING, ACTIVE }

data class LiveState(val phase: LivePhase = LivePhase.IDLE, val round: UUID? = null,
                     val own: MapPin? = null, val remote: MapPin? = null)

data class LiveFrame(val kind: Int, val round: UUID, val pin: MapPin? = null) {
    fun write(out: DataOutputStream, now: Long) {
        if (kind == FIX && (pin == null || !current(pin, now))) return
        out.writeInt(kind)
        out.writeLong(round.mostSignificantBits)
        out.writeLong(round.leastSignificantBits)
        if (kind == FIX) pin!!.writeBody(out, now)
        out.flush()
    }

    companion object {
        const val INVITE = -2
        const val ACCEPT = -3
        const val STOP = -4
        const val FIX = -5
        fun current(pin: MapPin, now: Long) = now - pin.fixedAtMs in 0 until 30_000L
        fun read(kind: Int, input: DataInputStream, now: Long): LiveFrame {
            require(kind in FIX..INVITE)
            val round = UUID(input.readLong(), input.readLong())
            return LiveFrame(kind, round, if (kind == FIX) MapPin.read(input, now) else null)
        }
    }
}

/** One instance per authenticated socket. A fresh round also separates successive shares on that socket. */
class LiveMapChannel(private val send: (LiveFrame) -> Boolean) {
    private var state = LiveState()
    private var deadline = 0L

    @Synchronized fun snapshot(now: Long): LiveState {
        if (state.phase in listOf(LivePhase.WAITING, LivePhase.INCOMING) && now >= deadline) stop(state.round)
        return state.copy(own = state.own?.takeIf { LiveFrame.current(it, now) },
            remote = state.remote?.takeIf { LiveFrame.current(it, now) })
    }

    @Synchronized fun agree(expected: UUID?, now: Long): Boolean {
        snapshot(now)
        val id = expected ?: UUID.randomUUID()
        val phase = when {
            expected == null && state.phase == LivePhase.IDLE -> LivePhase.WAITING
            expected != null && state.phase == LivePhase.INCOMING && state.round == expected -> LivePhase.ACTIVE
            else -> return false
        }
        val kind = if (phase == LivePhase.ACTIVE) LiveFrame.ACCEPT else LiveFrame.INVITE
        if (!send(LiveFrame(kind, id))) return false
        state = LiveState(phase, id)
        deadline = now + 60_000
        return true
    }

    @Synchronized fun receive(frame: LiveFrame, now: Long): Boolean {
        snapshot(now)
        if (frame.kind == LiveFrame.INVITE) {
            if (state.phase == LivePhase.IDLE) {
                state = LiveState(LivePhase.INCOMING, frame.round)
                deadline = now + 60_000
                return true
            }
            // Both users explicitly invited the same phone. Converge on one shared round.
            if (state.phase == LivePhase.WAITING && frame.round < state.round!! &&
                send(LiveFrame(LiveFrame.ACCEPT, frame.round))) state = LiveState(LivePhase.ACTIVE, frame.round)
        } else if (frame.round == state.round) {
            when (frame.kind) {
                LiveFrame.STOP -> state = LiveState()
                LiveFrame.ACCEPT -> if (state.phase == LivePhase.WAITING) state = LiveState(LivePhase.ACTIVE, frame.round)
                LiveFrame.FIX -> if (state.phase == LivePhase.ACTIVE && frame.pin != null && LiveFrame.current(frame.pin, now))
                    state = state.copy(remote = frame.pin)
            }
        }
        return false
    }

    @Synchronized fun offer(pin: MapPin, now: Long): Boolean {
        val id = state.round ?: return false
        if (!mayWrite(id) || !LiveFrame.current(pin, now) || !send(LiveFrame(LiveFrame.FIX, id, pin))) return false
        state = state.copy(own = pin)
        return true
    }

    @Synchronized fun mayWrite(id: UUID) = state.phase == LivePhase.ACTIVE && state.round == id

    @Synchronized fun stop(id: UUID?) {
        if (id == null || state.round != id) return
        state = LiveState()
        send(LiveFrame(LiveFrame.STOP, id))
    }
}
