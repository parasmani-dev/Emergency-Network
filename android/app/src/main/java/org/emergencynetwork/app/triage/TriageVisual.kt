package org.emergencynetwork.app.triage

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.TextView

object TriageVisual {
    /** Text names accompany color, including in monochrome and for color-blind users. */
    fun badge(view:TextView,level:String) {
        val background=when(level){"RED"->"#B71C1C";"YELLOW"->"#F9D648";"GREEN"->"#176B3A";"BLACK"->"#202124";else->"#E0E3E7"}
        view.setTextColor(Color.parseColor(if(level in setOf("YELLOW","UNASSESSED"))"#16181A" else "#FFFFFF"))
        view.background=GradientDrawable().apply{setColor(Color.parseColor(background));cornerRadius=12*view.resources.displayMetrics.density}
        val pad=(10*view.resources.displayMetrics.density).toInt();view.setPadding(pad,pad,pad,pad);view.setTypeface(null,Typeface.BOLD)
    }
}
