package org.emergencynetwork.app.peer

/** Fixed-memory handshake/approval rate budget, reset only by starting a new sharing session. */
class ConnectionBudget(private val clock: () -> Long = System::nanoTime) {
    private var window = clock()
    private var total = 0
    private val perPeer = HashMap<String, Int>()
    @Synchronized fun allow(address: String): Boolean {
        val now = clock()
        if (now - window >= 60_000_000_000L) { window = now; total = 0; perPeer.clear() }
        val count = perPeer[address] ?: 0
        if (total >= 32 || count >= 8) return false
        total++; perPeer[address] = count + 1
        return true
    }
}
