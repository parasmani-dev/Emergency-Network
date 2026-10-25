package org.emergencynetwork.app.peer

/** Persistent sharing permission is pinned to a cryptographic key, never only a Bluetooth name/MAC. */
data class RememberedPhone(val address:String,val actor:String,val name:String)

class PeerPins(initial:List<RememberedPhone> = emptyList()) {
    private val entries=linkedMapOf<String,RememberedPhone>()
    init { initial.forEach{remember(it)} }
    @Synchronized fun remember(phone:RememberedPhone) {
        require(phone.address.matches(Regex("[0-9A-F]{2}(:[0-9A-F]{2}){5}")))
        require(phone.actor.matches(Regex("[0-9a-f]{64}")) && phone.name.length<=80)
        val old=entries[phone.address]
        require(old==null || old.actor==phone.actor){"Device key changed. Forget this phone and compare keys again before sharing."}
        require(old!=null || entries.size<32){"Remembered phone limit reached; forget an unused phone"}
        entries.remove(phone.address)
        entries[phone.address]=phone
    }
    @Synchronized fun accepts(address:String,actor:String)=entries[address]?.actor?.let{it==actor}?:true
    @Synchronized fun forget(address:String){entries.remove(address)}
    @Synchronized fun snapshot()=entries.values.toList()
}
