package org.emergencynetwork.app.nativecore

import org.json.JSONObject

object ClausePresentation {
    fun summary(analysis:JSONObject,hi:Boolean):String = format(analysis,hi).split("\n\n").joinToString("\n") { "• "+it.substringAfter('\n',it) }
    fun format(analysis:JSONObject,hi:Boolean):String {
        val clauses=analysis.optJSONArray("clauses")
        if(clauses==null || clauses.length()==0)return if(hi)"स्पष्ट कथन लिखें; अनजान अर्थ की पुष्टि चाहिए।" else "Enter a statement; unfamiliar meaning needs clarification."
        return (0 until clauses.length()).joinToString("\n\n") { i ->
            val c=clauses.getJSONObject(i);val claims=c.optJSONArray("claims")
            val interpretations=(0 until (claims?.length()?:0)).joinToString("; ") { j ->
                val claim=claims!!.getJSONObject(j)
                val tag=when(claim.optString("tag")) {
                    "BOAT_TRANSPORT" -> if(hi)"नाव" else "Boat transport"
                    "MEDICAL_ASSISTANCE" -> if(hi)"चिकित्सा सहायता" else "Medical assistance"
                    "WATER_STORAGE" -> if(hi)"पानी की टंकी" else "Water storage tank"
                    "FLOOD_WATER" -> if(hi)"पानी / बाढ़ का उल्लेख" else "Water / flood mention"
                    else -> claim.optString("tag").replace('_',' ')
                }
                val state=when {
                    claim.optString("negation_status")=="NEGATED" && claim.optString("tag")=="MEDICAL_ASSISTANCE" && listOf("needed","required","chahiye","चाहिए").any{c.optString("text").lowercase().contains(it)} -> if(hi)"नहीं चाहिए" else "not needed — explicitly negated"
                    claim.optString("negation_status")=="NEGATED" -> if(hi)"नकारा गया — उपलब्ध क्षमता न मानें" else "negated — not an available capability"
                    claim.optString("role")=="OFFERED_CAPABILITY" -> if(hi)"खुद की पेशकश — अप्रमाणित" else "self-declared offer — unverified"
                    claim.optString("role")=="OBSERVATION" -> if(hi)"अवलोकन" else "observation"
                    else -> if(hi)"ज़रूरत का उल्लेख" else "need mentioned"
                }
                "$tag: $state"+(if(claim.optBoolean("is_uncertain"))if(hi)" (अनिश्चित)" else " (uncertain)" else "")
            }
            "${i+1}. ${c.optString("text")}\n"+interpretations.ifBlank{if(hi)"अर्थ अज्ञात — मानव स्पष्टीकरण चाहिए" else "Meaning unknown — human clarification needed"}
        }
    }
}
