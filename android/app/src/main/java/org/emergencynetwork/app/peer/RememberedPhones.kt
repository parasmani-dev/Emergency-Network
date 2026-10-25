package org.emergencynetwork.app.peer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class RememberedPhones(context:Context) {
    private val prefs=context.applicationContext.getSharedPreferences("approved_bluetooth_v1",Context.MODE_PRIVATE)
    @Synchronized fun snapshot():List<RememberedPhone> {
        val raw=prefs.getString("phones","[]")!!;require(raw.length<=16384){"Remembered phones data is invalid; sharing stopped"}
        val list=JSONArray(raw);require(list.length()<=32)
        return PeerPins((0 until list.length()).map{i->list.getJSONObject(i).let{RememberedPhone(it.getString("address"),it.getString("actor"),it.getString("name"))}}).snapshot()
    }
    @Synchronized fun remember(phone:RememberedPhone) {val pins=PeerPins(snapshot());pins.remember(phone);save(pins.snapshot())}
    @Synchronized fun forget(address:String){save(snapshot().filter{it.address!=address})}
    private fun save(phones:List<RememberedPhone>){val list=JSONArray();phones.forEach{list.put(JSONObject().put("address",it.address).put("actor",it.actor).put("name",it.name))};check(prefs.edit().putString("phones",list.toString()).commit())}
}
