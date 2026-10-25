package org.emergencynetwork.app.triage

import android.content.Context
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import org.emergencynetwork.app.ui.NetworkUi

object TriageWizardDialog {
    fun show(c:Context,language:Int,submit:(String,String)->Unit) {
        val w=TriageWords(language);val body=NetworkUi.column(c);body.setPadding(24,12,24,12)
        val scroll=ScrollView(c);scroll.addView(body)
        NetworkUi.notice(c,body,w.t("Training prototype. One anonymous person per tag. Do not enter names or locations. Adult START requires training. No automatic death declaration.","प्रशिक्षण नमूना। प्रति टैग एक अज्ञात व्यक्ति। नाम या स्थान न डालें। वयस्क START के लिए प्रशिक्षण ज़रूरी है। स्वतः मृत्यु घोषणा नहीं।","Training prototype. Har tag mein ek anjaan vyakti. Naam ya jagah na dein. Adult START ke liye training zaroori hai. Apne aap mrityu ghoshna nahi."))
        body.addView(NetworkUi.text(c,w.t("Age bracket","उम्र वर्ग","Umar varg")))
        val age=Spinner(c);age.contentDescription=w.t("Age bracket","उम्र वर्ग","Umar varg");age.adapter=ArrayAdapter(c,android.R.layout.simple_spinner_dropdown_item,listOf(w.t("Unknown","अज्ञात","Pata nahi"),w.t("Adult","वयस्क","Vayask"),w.t("Child","बच्चा","Bachcha"),w.t("Infant","शिशु","Shishu")));body.addView(age)
        val trained=CheckBox(c).apply{text=w.t("I am trained in adult START (self-declared)","मुझे वयस्क START का प्रशिक्षण मिला है (स्वयं घोषित)","Mujhe adult START ki training mili hai (khud bataya)")};body.addView(trained)
        val badge=NetworkUi.text(c,"",18f);body.addView(badge)
        val why=NetworkUi.text(c,"",14f);body.addView(why)
        val panels=mutableListOf<LinearLayout>();val answers=mutableListOf<Spinner>()
        val questions=listOf(
            w.t("1 · Can the person walk?","1 · क्या व्यक्ति चल सकते हैं?","1 · Kya vyakti chal sakte hain?"),
            w.t("2 · Breathing spontaneously?","2 · क्या स्वयं साँस चल रही है?","2 · Kya khud saans chal rahi hai?"),
            w.t("2a · Breathing after airway repositioning by a trained responder? Leave Unknown if not assessed.","2क · प्रशिक्षित सहायक द्वारा वायुमार्ग की स्थिति सुधारने के बाद साँस है? जाँच नहीं हुई तो अज्ञात रखें।","2a · Trained responder ke airway reposition karne ke baad saans hai? Jaanch na hui toh Pata nahi rakhein."),
            w.t("3 · More than 30 breaths per minute?","3 · प्रति मिनट 30 से अधिक साँस?","3 · Ek minute mein 30 se zyada saans?"),
            w.t("3a · Radial (wrist) pulse present?","3क · क्या कलाई की नब्ज़ है?","3a · Kya kalai ki nabz hai?"),
            w.t("4 · Can follow a simple command?","4 · क्या सरल निर्देश का पालन कर सकते हैं?","4 · Kya saral nirdesh maan sakte hain?"))
        questions.forEach{q->val p=NetworkUi.column(c);body.addView(p);p.addView(NetworkUi.text(c,q));val a=Spinner(c);a.contentDescription=q;a.adapter=ArrayAdapter(c,android.R.layout.simple_spinner_dropdown_item,listOf(w.t("Unknown / not assessed","अज्ञात / जाँच नहीं हुई","Pata nahi / jaanch nahi hui"),w.t("Yes","हाँ","Haan"),w.t("No","नहीं","Nahi")));p.addView(a);panels+=p;answers+=a}
        val trapped=CheckBox(c).apply{text=w.t("Trapped in debris (observed)","मलबे में फँसे हैं (देखा गया)","Malbe mein phanse hain (dekha gaya)")};body.addView(trapped)
        fun wire():String {
            val a=answers.map{when(it.selectedItemPosition){1->"Y";2->"N";else->"U"}}.toMutableList()
            if(age.selectedItemPosition!=1 || !trained.isChecked)a.indices.forEach{a[it]="U"}
            if(a[0]!="N")(1..5).forEach{a[it]="U"}
            if(a[1]!="N")a[2]="U"
            if(a[1]!="Y")(3..5).forEach{a[it]="U"}
            if(a[3]!="N"){a[4]="U";a[5]="U"};if(a[4]!="Y")a[5]="U"
            return (listOf("T1",listOf("UNKNOWN","ADULT","CHILD","INFANT")[age.selectedItemPosition])+a+listOf(if(trapped.isChecked)"Y" else "N",if(trained.isChecked)"Y" else "N","1",System.currentTimeMillis().coerceAtLeast(1).toString())).joinToString("|")
        }
        fun refresh(){val p=TriageWire.parts(wire());val adult=p[1]=="ADULT"&&p[9]=="Y";val visible=listOf(adult,adult&&p[2]=="N",adult&&p[2]=="N"&&p[3]=="N",adult&&p[2]=="N"&&p[3]=="Y",adult&&p[2]=="N"&&p[3]=="Y"&&p[5]=="N",adult&&p[2]=="N"&&p[3]=="Y"&&p[5]=="N"&&p[6]=="Y")
            panels.forEachIndexed{i,v->v.visibility=if(visible[i])View.VISIBLE else View.GONE}
            runCatching{TriageNative.evaluate(wire(),c.filesDir)}.onSuccess{badge.text=w.level(it.getString("level"));TriageVisual.badge(badge,it.getString("level"));why.text=w.reason(it.getString("reason"))}.onFailure{badge.text=w.t("Assessment unavailable","जाँच उपलब्ध नहीं","Jaanch uplabdh nahi");TriageVisual.badge(badge,"UNASSESSED");why.text=""}
        }
        val listener=object:AdapterView.OnItemSelectedListener{override fun onNothingSelected(p:AdapterView<*>?){};override fun onItemSelected(p:AdapterView<*>?,v:View?,position:Int,id:Long){refresh()}}
        age.onItemSelectedListener=listener;answers.forEach{it.onItemSelectedListener=listener};trained.setOnCheckedChangeListener{_,_->refresh()}
        val dialog=AlertDialog.Builder(c).setTitle(w.t("Rapid casualty assessment","त्वरित घायल जाँच","Tez ghayal jaanch")).setView(scroll).setNegativeButton(w.t("Cancel","रद्द","Radd"),null).setPositiveButton(w.t("Review tag","टैग की समीक्षा","Tag dekhein"),null).create()
        dialog.setOnShowListener{refresh();dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
            runCatching{val value=wire();val result=TriageNative.evaluate(value,c.filesDir);val level=result.getString("level")
                AlertDialog.Builder(c).setTitle(w.level(level)).setMessage(w.reason(result.getString("reason"))+"\n\n"+w.t("Sign and share this observation with approved phones? Check for an existing tag first. Signatures do not prove medical qualifications.","यह अवलोकन हस्ताक्षरित करके अनुमत फ़ोनों से साझा करें? पहले पुराना टैग जाँचें। हस्ताक्षर चिकित्सा योग्यता साबित नहीं करते।","Yeh avlokan sign karke approved phones se share karein? Pehle purana tag dekhein. Signature medical yogyata nahi batata.")).setNegativeButton(w.t("Back","वापस","Wapas"),null).setPositiveButton(w.t("Sign and save","हस्ताक्षर और सहेजें","Sign aur save")){_,_->submit(value,level);dialog.dismiss()}.show()
            }.onFailure{Toast.makeText(c,w.t("Could not evaluate; tag not saved.","जाँच नहीं हुई; टैग नहीं सहेजा गया।","Jaanch nahi hui; tag save nahi hua."),Toast.LENGTH_LONG).show()}
        }};dialog.show()
    }
}
