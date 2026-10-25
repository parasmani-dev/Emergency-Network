package org.emergencynetwork.app.authority

import android.content.Context
import org.emergencynetwork.app.peer.*

class AuthorityStore(context:Context) {
    private val preferences=context.applicationContext.getSharedPreferences("authority_local_v1",Context.MODE_PRIVATE)
    fun keys():Set<String> = preferences.getStringSet("trusted",emptySet())!!.toSet()
    fun unit(actor:String)=preferences.getString("unit:$actor",null)
    fun approve(actor:String,unit:String) {
        require(AuthorityPolicy.validKey(actor) && unit.isNotBlank() && unit.length<=80 && unit.none{it.isISOControl()})
        val keys=keys();require(keys.size<32 || actor in keys)
        check(preferences.edit().putStringSet("trusted",keys+actor).putString("unit:$actor",unit).commit())
    }
    fun revoke(actor:String) {check(preferences.edit().putStringSet("trusted",keys()-actor).remove("unit:$actor").putBoolean("active:$actor",false).commit())}
    fun active(actor:String)=actor in keys() && preferences.getBoolean("active:$actor",false)
    fun setActive(actor:String,enabled:Boolean) {require(!enabled || actor in keys());check(preferences.edit().putBoolean("active:$actor",enabled).commit())}
    @Synchronized fun nextLevel(actor:String,events:List<PeerEvent>,urgency:String):String {
        require(active(actor)){"Approve this device key and enable Command mode first"}
        val receivedMax=events.filter{it.actor==actor && it.kind in setOf("OFFICIAL_DISPATCH","OFFICIAL_ADVISORY")}
            .mapNotNull{runCatching{AuthorityPolicy.stamp(it.level).sequence}.getOrNull()}.maxOrNull()?:0L
        val previous=maxOf(preferences.getLong("sequence:$actor",0),receivedMax)
        require(previous<Long.MAX_VALUE)
        val next=previous+1
        check(preferences.edit().putLong("sequence:$actor",next).commit())
        return "A1|$next|${System.currentTimeMillis().coerceAtLeast(1)}|$urgency"
    }
}
