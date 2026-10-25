package org.emergencynetwork.app.triage

/** Explicit language selector works offline, including Hinglish on an English phone. */
class TriageWords(val language:Int) {
    fun t(en:String,hi:String,hg:String)=when(language){1->hi;2->hg;else->en}
    fun level(s:String)=when(s){
        "RED"->t("RED · Immediate","लाल · तत्काल","LAAL · Turant")
        "YELLOW"->t("YELLOW · Delayed","पीला · विलंबित","PEELA · Der se")
        "GREEN"->t("GREEN · Minor","हरा · मामूली","HARA · Mamooli")
        "BLACK"->t("BLACK · No breathing after airway reassessment","काला · वायुमार्ग जाँच के बाद साँस नहीं","KAALA · Airway dobara jaanchne ke baad saans nahi")
        else->t("UNASSESSED · Trained review needed","अवर्गीकृत · प्रशिक्षित जाँच ज़रूरी","JAANCH BAAKI · Prashikshit jaanch zaroori")
    }
    fun reason(s:String)=when(s){
        "WALKING"->t("Reported able to walk.","चलने में सक्षम बताया गया।","Chal sakte hain, aisa bataya gaya.")
        "BREATHING_AFTER_AIRWAY"->t("Breathing resumed after airway repositioning.","वायुमार्ग की स्थिति सुधारने के बाद साँस शुरू हुई।","Airway ki sthiti sudharne ke baad saans shuru hui.")
        "NO_BREATHING_AFTER_AIRWAY"->t("No breathing reported after trained airway reassessment. This is not a death declaration.","प्रशिक्षित वायुमार्ग पुनः जाँच के बाद साँस नहीं बताई गई। यह मृत्यु की घोषणा नहीं है।","Prashikshit airway jaanch ke baad saans nahi batayi gayi. Yeh mrityu ki ghoshna nahi hai.")
        "RESPIRATION_OVER_30"->t("Respiration reported over 30 breaths/minute.","साँस प्रति मिनट 30 से अधिक बताई गई।","Saans ek minute mein 30 se zyada batayi gayi.")
        "RADIAL_PULSE_ABSENT"->t("Radial pulse reported absent.","कलाई की नब्ज़ नहीं बताई गई।","Kalai ki nabz nahi batayi gayi.")
        "CANNOT_FOLLOW_COMMANDS"->t("Unable to follow simple commands.","सरल निर्देशों का पालन नहीं कर पा रहे।","Saral nirdesh nahi maan pa rahe.")
        "RPM_WITHIN_THRESHOLDS"->t("Breathing, pulse and command responses meet the adult START delayed branch.","साँस, नब्ज़ और निर्देश प्रतिक्रिया वयस्क START की विलंबित श्रेणी में हैं।","Saans, nabz aur nirdesh ki pratikriya adult START ki delayed shreni mein hain.")
        "PEDIATRIC_OR_AGE_UNKNOWN"->t("Child, infant or unknown age: adult START is not applied. Request trained assessment.","बच्चे, शिशु या अज्ञात उम्र पर वयस्क START लागू नहीं। प्रशिक्षित जाँच बुलाएँ।","Bachche, shishu ya anjaan umar par adult START nahi lagta. Prashikshit jaanch bulayein.")
        "CONCURRENT_REASSESSMENT"->t("Conflicting reassessments: review in person; no automatic winner.","पुनः जाँच में मतभेद: सामने समीक्षा करें; स्वतः निर्णय नहीं।","Dobara jaanch mein matbhed: saamne jaanch karein; apne aap faisla nahi.")
        else->t("Required observation or trained assessment is missing. Do not assume a normal result.","ज़रूरी अवलोकन या प्रशिक्षित जाँच उपलब्ध नहीं। सामान्य परिणाम न मानें।","Zaroori jaankari ya prashikshit jaanch nahi hai. Sab theek na maanein.")
    }
}
