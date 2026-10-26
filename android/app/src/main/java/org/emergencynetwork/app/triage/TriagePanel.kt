package org.emergencynetwork.app.triage

import android.content.Context
import android.widget.*
import androidx.appcompat.app.AlertDialog
import org.emergencynetwork.app.peer.*
import org.emergencynetwork.app.ui.NetworkUi

/** Presentation of the Rust census over the already verified, durably stored mesh journal. */
class TriagePanel(private val c:Context,private val runAction:(()->Unit)->Unit) {
    val banner=NetworkUi.column(c)
    val cards=NetworkUi.column(c)
    private var language=c.getSharedPreferences("triage_ui",Context.MODE_PRIVATE).getInt("language",0).coerceIn(0,2)
    private var filter:String?=null
    private var detailsOpen=false
    private var session:PeerSession?=null
    private val w get()=TriageWords(language)
    fun languageMenu(){AlertDialog.Builder(c).setTitle("Triage language / भाषा").setSingleChoiceItems(arrayOf("English","हिन्दी","Hinglish"),language){d,n->language=n;c.getSharedPreferences("triage_ui",Context.MODE_PRIVATE).edit().putInt("language",n).apply();d.dismiss();session?.let{render(it)}}.show()}
    fun create(){val s=session?:return;TriageWizardDialog.show(c,language){wire,level->runAction{require(TriageNative.evaluate(wire,c.filesDir).getString("level")==level);s.publish("CASUALTY_TRIAGE",text=wire,level=level)}}}
    fun render(s:PeerSession) {
        session=s;banner.removeAllViews();cards.removeAllViews()
        val census=runCatching{TriageNative.census(s.snapshot(),c.filesDir)}.getOrElse{banner.addView(NetworkUi.text(c,w.t("Casualty census unavailable — retained history needs review","घायल गणना उपलब्ध नहीं — इतिहास की समीक्षा करें","Ghayal ginti uplabdh nahi — history dekhein")));return}
        val counts = listOf(
            "RED" to "red_immediate",
            "YELLOW" to "yellow_delayed",
            "GREEN" to "green_minor",
            "BLACK" to "black_triage",
            "UNASSESSED" to "unassessed"
        )
        val grid = NetworkUi.column(c)
        val perRow = if (c.resources.configuration.fontScale >= 1.3f) 2 else 3
        val rows = List((counts.size + perRow - 1) / perRow) { LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; isBaselineAligned = false }.also { grid.addView(it) } }
        counts.forEachIndexed { index, (level, key) ->
            val shortName = when(level) {
                "RED" -> w.t("Red · Immediate", "लाल · तत्काल", "Laal · Turant")
                "YELLOW" -> w.t("Yellow · Delayed", "पीला · विलंबित", "Peela · Der se")
                "GREEN" -> w.t("Green · Minor", "हरा · मामूली", "Hara · Mamooli")
                "BLACK" -> w.t("Black · Provisional", "काला · अस्थायी", "Kaala · Asthayi")
                else -> w.t("Unassessed", "जाँच बाकी", "Jaanch baaki")
            }
            val isFiltered = filter == level
            val b = com.google.android.material.button.MaterialButton(c).apply {
                val value = census.getInt(key).toString()
                text = android.text.SpannableString("$value\n$shortName").apply {
                    setSpan(android.text.style.AbsoluteSizeSpan(20, true), 0, value.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                textSize = 12f
                typeface = NetworkUi.readableTypeface(android.graphics.Typeface.BOLD)
                isAllCaps = false
                minHeight = NetworkUi.dp(c, 64)
                minimumWidth = 0
                minWidth = 0
                cornerRadius = NetworkUi.dp(c, 8)
                insetTop = 0
                insetBottom = 0
                elevation = 0f
                stateListAnimator = null
                backgroundTintList = android.content.res.ColorStateList.valueOf(c.getColor(if (isFiltered || level == "RED") org.emergencynetwork.app.R.color.danger_surface else if (level == "YELLOW") org.emergencynetwork.app.R.color.warning_surface else org.emergencynetwork.app.R.color.card_background))
                setTextColor(c.getColor(if (isFiltered) org.emergencynetwork.app.R.color.on_primary_container else org.emergencynetwork.app.R.color.on_surface))
                strokeColor = android.content.res.ColorStateList.valueOf(c.getColor(if (isFiltered) org.emergencynetwork.app.R.color.primary else org.emergencynetwork.app.R.color.outline))
                strokeWidth = NetworkUi.dp(c, 1)
                setPadding(NetworkUi.dp(c, 2), 0, NetworkUi.dp(c, 2), 0)
                contentDescription = w.level(level) + ": " + census.getInt(key)
                setOnClickListener {
                    filter = if (filter == level) null else level
                    render(s)
                }
            }
            rows[index / perRow].addView(b, LinearLayout.LayoutParams(0, -2, 1f).apply {
                setMargins(NetworkUi.dp(c, 3), NetworkUi.dp(c, 3), NetworkUi.dp(c, 3), NetworkUi.dp(c, 3))
            })
        }
        repeat((perRow - counts.size % perRow) % perRow) { rows.last().addView(android.view.View(c), LinearLayout.LayoutParams(0, 1, 1f)) }
        banner.addView(NetworkUi.text(c, w.t("Reported casualty tags", "दर्ज घायल टैग", "Darj ghayal tags"), 16f).apply { typeface = NetworkUi.readableTypeface(android.graphics.Typeface.BOLD) })
        banner.addView(grid)
        val summaryTxt = NetworkUi.text(c, w.t("Casualty tags", "घायल टैग", "Ghayal tags") + ": ${census.getInt("total_casualties")} · " + w.t("Trapped", "फँसे", "Phanse") + ": ${census.getInt("trapped_count")}" + if (filter == null) "" else " · ${w.level(filter!!)}", 12f, true).apply {
            gravity = android.view.Gravity.CENTER
            setPadding(0, 0, 0, NetworkUi.dp(c, 6))
        }
        banner.addView(summaryTxt)
        val panel=NetworkUi.disclosure(c,cards,w.t("Casualty census & tags","घायल गणना और टैग","Ghayal ginti aur tags"),detailsOpen,onToggle={detailsOpen=it})
        NetworkUi.notice(c,panel,w.t("Reported tags, not verified people. Disconnected groups may each tag the same person; reconcile in person. Unknown and conflicting cases need trained review. Black is a provisional category, never a death certificate.","टैग की गिनती है, सत्यापित लोगों की नहीं। अलग समूह एक व्यक्ति को फिर टैग दे सकते हैं; सामने मिलकर जाँचें। अज्ञात और मतभेद में प्रशिक्षित समीक्षा चाहिए। काला एक अस्थायी वर्ग है, मृत्यु प्रमाण नहीं।","Yeh tags ki ginti hai, verified logon ki nahi. Alag groups ek vyakti ko dobara tag de sakte hain; saamne jaanch karein. Anjaan aur matbhed mein trained review chahiye. Kaala ek asthayi varg hai, mrityu pramaan nahi."))
        NetworkUi.button(c,panel,w.t("New casualty assessment","नया घायल आकलन","Naya ghayal aakalan")){create()}
        val more=NetworkUi.disclosure(c,panel,w.t("Language & census details","भाषा और गणना विवरण","Bhasha aur ginti vivaran"))
        NetworkUi.button(c,more,"English / हिन्दी / Hinglish"){languageMenu()}
        NetworkUi.text(c,w.t("Pending or rejected updates","लंबित या अस्वीकृत बदलाव","Pending ya asweekrit updates")+": ${census.getInt("pending_or_rejected")} · "+w.t("Conflicts","मतभेद","Matbhed")+": ${census.getInt("conflicts")}",12f).also{more.addView(it)}
        val values=census.getJSONArray("casualties")
        for(i in 0 until values.length()){
            val item=values.getJSONObject(i);val level=item.getString("level");if(filter!=null && level!=filter)continue
            val card=NetworkUi.card(c,panel)
            TriageVisual.badge(NetworkUi.badge(c,card,w.level(level),level=="RED"),level)
            card.addView(NetworkUi.text(c,w.t("Tag","टैग","Tag")+" ${item.getString("casualty_id").take(8)} · "+w.t("One person","एक व्यक्ति","Ek vyakti")))
            card.addView(NetworkUi.text(c,w.reason(item.getString("reason")),14f))
            val p=TriageWire.parts(item.getString("wire"))
            card.addView(NetworkUi.text(c,w.t("Age bracket","उम्र वर्ग","Umar varg")+": "+when(p[1]){"ADULT"->w.t("Adult","वयस्क","Vayask");"CHILD"->w.t("Child","बच्चा","Bachcha");"INFANT"->w.t("Infant","शिशु","Shishu");else->w.t("Unknown","अज्ञात","Pata nahi")}+" · "+w.t("Trapped","फँसे","Phanse")+": "+if(item.getBoolean("trapped"))w.t("Yes","हाँ","Haan") else w.t("No","नहीं","Nahi"),13f))
            val history=NetworkUi.disclosure(c,card,w.t("Signed tag evidence","हस्ताक्षरित टैग प्रमाण","Signed tag saboot"))
            history.addView(NetworkUi.text(c,w.t("Anonymous casualty ID","अज्ञात व्यक्ति ID","Anjaan vyakti ID")+": ${item.getString("casualty_id")}\n"+w.t("Assessor device","जाँचकर्ता डिवाइस","Jaanchkarta device")+": ${item.getString("actor")}\n"+w.t("Local clock only; unverified","केवल स्थानीय घड़ी; अप्रमाणित","Sirf local ghadi; apramanit")+": ${p[11]}",12f))
            if(item.getString("actor")==s.signer.actor && !item.getBoolean("conflict"))NetworkUi.button(c,card,w.t("Reassess this person","इस व्यक्ति की पुनः जाँच","Is vyakti ki dobara jaanch")){
                val id=item.getString("casualty_id");val parent=item.getString("event_id")
                TriageWizardDialog.show(c,language){wire,newLevel->runAction{val fresh=TriageNative.census(s.snapshot(),c.filesDir).getJSONArray("casualties");val current=(0 until fresh.length()).map{fresh.getJSONObject(it)}.first{it.getString("casualty_id")==id};require(!current.getBoolean("conflict") && current.getString("event_id")==parent){"Tag changed; reopen assessment"};require(TriageNative.evaluate(wire,c.filesDir).getString("level")==newLevel);s.publish("TRIAGE_UPDATE",id,parent,wire,level=newLevel)}}
            }
        }
        NetworkUi.applyReadableFont(banner)
        NetworkUi.applyReadableFont(cards)
    }
}