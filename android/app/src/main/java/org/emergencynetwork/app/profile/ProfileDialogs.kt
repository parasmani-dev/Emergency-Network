package org.emergencynetwork.app.profile

import android.Manifest
import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.*
import androidx.appcompat.app.AlertDialog
import org.emergencynetwork.app.alerts.StageNotifications
import org.emergencynetwork.app.peer.PeerSession
import org.emergencynetwork.app.ui.NetworkUi

object ProfileDialogs {
    fun edit(a:LocalAccessActivity,s:PeerSession,initial:Boolean,save:(String,String,Boolean,()->Unit)->Unit):AlertDialog {
        fun t(en:String,hi:String)=NetworkUi.words(a,en,hi)
        lateinit var dialog:AlertDialog
        val body=NetworkUi.column(a).apply{setPadding(NetworkUi.dp(a,20),NetworkUi.dp(a,8),NetworkUi.dp(a,20),NetworkUi.dp(a,8))}
        body.addView(NetworkUi.text(a,t("Choose a name that approved group phones will see. This is a self-declared profile bound to this device; no real identity or professional credential is verified.","ऐसा नाम चुनें जो अनुमति दिए समूह को दिखे। प्रोफ़ाइल इस डिवाइस से जुड़ा खुद का दावा है; वास्तविक पहचान या योग्यता की पुष्टि नहीं है।"),14f))
        val name=EditText(a).apply{hint=t("Your display name","आपका दिखने वाला नाम");setSingleLine();filters=arrayOf(android.text.InputFilter.LengthFilter(40));setText(s.profile()?.name.orEmpty())};body.addView(name)
        val roles=listOf("BOTH","HELPER","REQUESTER")
        val role=Spinner(a).apply{adapter=ArrayAdapter(a,android.R.layout.simple_spinner_dropdown_item,listOf(t("Help and request help","मदद दें और लें"),t("Offer help","मदद दें"),t("Request help","मदद लें")));setSelection(roles.indexOf(s.profile()?.role?:"BOTH").coerceAtLeast(0))};body.addView(role)
        val secure=a.getSystemService(KeyguardManager::class.java).isDeviceSecure
        val protect=CheckBox(a).apply{text=t("Require this phone's screen lock","इस फ़ोन का स्क्रीन लॉक आवश्यक करें");isChecked=secure && (initial || LocalAccess.required(a));isEnabled=secure};body.addView(protect)
        if(!secure){body.addView(NetworkUi.text(a,t("No screen lock is configured. Your name can be saved, but local authentication is unavailable until you set a phone lock.","स्क्रीन लॉक सेट नहीं है। नाम सहेज सकते हैं, लेकिन फ़ोन लॉक सेट करने तक स्थानीय प्रमाणीकरण उपलब्ध नहीं है।"),13f))
            NetworkUi.button(a,body,t("Set phone screen lock","फ़ोन का स्क्रीन लॉक सेट करें")){dialog.dismiss();a.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))}}
        val alerts=CheckBox(a).apply{text=t("Enable event alerts and sounds","घटनाओं के अलर्ट और आवाज़ चालू करें");isChecked=true}
        if(initial)body.addView(alerts)
        val error=NetworkUi.text(a,"",13f);body.addView(error)
        val scroll=ScrollView(a).apply{addView(body)}
        dialog=AlertDialog.Builder(a).setTitle(if(initial)t("Set up your local profile","स्थानीय प्रोफ़ाइल बनाएँ") else t("My profile","मेरी प्रोफ़ाइल"))
            .setView(scroll).setCancelable(!initial).setPositiveButton(t("Save profile","प्रोफ़ाइल सहेजें"),null)
            .setNegativeButton(if(initial)t("Close app","ऐप बंद करें") else t("Cancel","रद्द")){_,_->if(initial)a.finishAffinity()}.create()
        dialog.setOnShowListener{dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val value=name.text.toString().trim();if(!SharedProfiles.validName(value)){error.text=t("Use 2–40 letters, numbers, spaces, apostrophes, dots or hyphens.","2–40 अक्षर, अंक, स्पेस, बिंदु या हाइफ़न लिखें।");return@setOnClickListener}
            fun store(){save(value,roles[role.selectedItemPosition],protect.isChecked){dialog.dismiss()
                if(initial){val notifications=StageNotifications(a);notifications.setEnabled(alerts.isChecked)
                    if(alerts.isChecked && Build.VERSION.SDK_INT>=33 && !notifications.permitted())a.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),82)}
            }}
            if(protect.isChecked || LocalAccess.required(a))a.authenticate{ok->if(ok)store() else error.text=t("Phone unlock was not confirmed. Profile unchanged.","फ़ोन अनलॉक की पुष्टि नहीं हुई। प्रोफ़ाइल नहीं बदली।")} else store()
        }};dialog.show();return dialog
    }
    fun alerts(a:LocalAccessActivity) {
        val notifications=StageNotifications(a)
        val t={en:String,hi:String->NetworkUi.words(a,en,hi)}
        val body=NetworkUi.column(a).apply{setPadding(NetworkUi.dp(a,20),0,NetworkUi.dp(a,20),0)}
        body.addView(NetworkUi.text(a,if(!notifications.enabled())t("Status: alerts disabled","स्थिति: अलर्ट बंद") else if(!notifications.permitted())t("Status: Android notification permission needed","स्थिति: एंड्रॉइड अलर्ट अनुमति चाहिए") else t("Status: enabled; phone/channel settings apply","स्थिति: चालू; फ़ोन और चैनल सेटिंग लागू"),14f))
        NetworkUi.button(a,body,t("Send a test notification","परीक्षण अलर्ट भेजें")){
            if(!notifications.test())Toast.makeText(a,t("Enable alerts and grant notification permission first.","पहले अलर्ट चालू करें और अनुमति दें।"),Toast.LENGTH_LONG).show()
        }
        AlertDialog.Builder(a).setTitle(t("Alerts & sounds","अलर्ट और आवाज़"))
            .setView(body)
            .setMessage(t("Lifecycle updates and hazards use notification sounds. Storage receipts are quiet. Bursts are limited to one sound every 5 seconds. Phone volume, Do Not Disturb and channel settings are respected. Reports are received only while the sharing app is running.","स्थिति और खतरे के अपडेट पर आवाज़ आती है। भंडारण प्राप्ति शांत रहती है। लगातार अपडेट में हर 5 सेकंड अधिकतम एक आवाज़। फ़ोन की आवाज़, DND और चैनल सेटिंग लागू होती हैं। रिपोर्ट तभी मिलती है जब साझाकरण ऐप चल रहा हो।"))
            .setPositiveButton(t("Enable alerts","अलर्ट चालू करें")){_,_->notifications.setEnabled(true);if(Build.VERSION.SDK_INT>=33 && !notifications.permitted())a.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),82)}
            .setNeutralButton(t("Sound settings","आवाज़ सेटिंग")){_,_->a.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,a.packageName))}
            .setNegativeButton(t("Disable alerts","अलर्ट बंद करें")){_,_->notifications.setEnabled(false)}.show()
    }
}
