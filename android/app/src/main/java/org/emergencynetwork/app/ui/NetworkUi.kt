package org.emergencynetwork.app.ui

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import org.emergencynetwork.app.R
import org.emergencynetwork.app.hazards.HazardActivity
import org.emergencynetwork.app.peer.PeerActivity

/** Native, offline presentation only. No synthetic connection, safety or trust indicators. */
object NetworkUi {
    fun dp(c:Context,value:Int)=(value*c.resources.displayMetrics.density).toInt()
    fun words(c:Context,en:String,hi:String)=if(c.resources.configuration.locales[0].language=="hi")hi else en
    fun column(c:Context)=LinearLayout(c).apply {orientation=LinearLayout.VERTICAL}
    fun text(c:Context,value:String,size:Float=16f,muted:Boolean=false)=TextView(c).apply {
        text=value;textSize=size;setTextColor(c.getColor(if(muted) R.color.text_secondary else R.color.on_surface))
        setPadding(0,dp(c,6),0,dp(c,6));setLineSpacing(dp(c,2).toFloat(),1f)
    }
    private fun shape(c:Context,color:Int,radius:Int=16,stroke:Boolean=true)=GradientDrawable().apply {
        setColor(c.getColor(color));cornerRadius=dp(c,radius).toFloat()
        if(stroke)setStroke(dp(c,1),c.getColor(R.color.outline))
    }
    fun card(c:Context,parent:LinearLayout)=column(c).also {
        it.setPadding(dp(c,16),dp(c,12),dp(c,16),dp(c,12))
        it.background=shape(c,R.color.card_background)
        parent.addView(it,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(c,12)})
    }
    fun button(c:Context,parent:LinearLayout,value:String,primary:Boolean=false,action:()->Unit):Button =
        MaterialButton(c).also {
            it.text=value;it.isAllCaps=false;it.textSize=15f;it.minHeight=dp(c,52);it.cornerRadius=dp(c,14)
            it.setPadding(dp(c,14),dp(c,8),dp(c,14),dp(c,8))
            it.insetTop=dp(c,3);it.insetBottom=dp(c,3)
            it.backgroundTintList=ColorStateList.valueOf(c.getColor(if(primary) R.color.primary else R.color.card_background))
            it.setTextColor(c.getColor(if(primary) R.color.on_primary else R.color.on_surface))
            if(!primary){it.strokeColor=ColorStateList.valueOf(c.getColor(R.color.outline));it.strokeWidth=dp(c,1)}
            parent.addView(it,LinearLayout.LayoutParams(-1,-2));it.setOnClickListener{action()}
        }
    fun toggle(c:Context,label:String,checked:Boolean=false)=ToggleButton(c).apply{
        textOn=label;textOff=label;text=label;isChecked=checked;isAllCaps=false;textSize=14f
        contentDescription=label;minHeight=dp(c,48);minWidth=0;elevation=0f;stateListAnimator=null
        setPadding(dp(c,6),dp(c,6),dp(c,6),dp(c,6));setTypeface(null,Typeface.BOLD)
        background=android.graphics.drawable.StateListDrawable().apply{
            addState(intArrayOf(android.R.attr.state_checked),shape(c,R.color.primary_container,12))
            addState(intArrayOf(),shape(c,R.color.card_background,12))
        }
        setTextColor(ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf()),intArrayOf(c.getColor(R.color.on_primary_container),c.getColor(R.color.text_secondary))))
    }
    fun badge(c:Context,parent:LinearLayout,value:String,urgent:Boolean=false)=text(c,value,12f).also {
        it.setTypeface(null,Typeface.BOLD);it.setPadding(dp(c,10),dp(c,6),dp(c,10),dp(c,6))
        it.background=shape(c,if(urgent) R.color.danger_surface else R.color.primary_container,8,false)
        it.setTextColor(c.getColor(if(urgent) R.color.danger_text else R.color.on_primary_container))
        parent.addView(it,LinearLayout.LayoutParams(-2,-2).apply{bottomMargin=dp(c,6)})
    }
    fun disclosure(c:Context,parent:LinearLayout,title:String,open:Boolean=false):LinearLayout {
        val container=column(c);parent.addView(container,LinearLayout.LayoutParams(-1,-2))
        val body=column(c);body.visibility=if(open) View.VISIBLE else View.GONE
        val toggle=button(c,container,""){}
        fun update(){toggle.text=(if(body.visibility==View.VISIBLE) "−  " else "+  ")+title
            toggle.contentDescription=title+words(c,if(body.visibility==View.VISIBLE) ", expanded" else ", collapsed",if(body.visibility==View.VISIBLE) "، खुला" else "، बंद")}
        toggle.setOnClickListener{body.visibility=if(body.visibility==View.VISIBLE) View.GONE else View.VISIBLE;update()}
        update();container.addView(body);return body
    }
    fun notice(c:Context,parent:LinearLayout,value:String)=text(c,value,13f,true).also {
        it.setPadding(dp(c,12),dp(c,10),dp(c,12),dp(c,10));it.background=shape(c,R.color.primary_container,12,false)
        it.setTextColor(c.getColor(R.color.on_primary_container));parent.addView(it,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(c,12)})
    }
    fun shell(activity:AppCompatActivity,title:String,subtitle:String,tab:Int,content:View,primary:Pair<String,()->Unit>?=null,status:View?=null,settings:(()->Unit)?=null) {
        val c=activity;val root=column(c);root.setBackgroundColor(c.getColor(R.color.surface))
        val header=column(c).apply{setPadding(dp(c,20),dp(c,12),dp(c,20),dp(c,8))}
        val brand=LinearLayout(c).apply{gravity=android.view.Gravity.CENTER_VERTICAL}
        brand.addView(text(c,"EMERGENCY NETWORK",11f,true).apply{letterSpacing=.14f;setTypeface(null,Typeface.BOLD)},LinearLayout.LayoutParams(0,-2,1f))
        settings?.let{open->brand.addView(android.widget.ImageButton(c).apply{setImageResource(R.drawable.ic_settings);contentDescription="Connection settings";setColorFilter(c.getColor(R.color.text_secondary));setBackgroundColor(android.graphics.Color.TRANSPARENT);setOnClickListener{open()}},LinearLayout.LayoutParams(dp(c,48),dp(c,48)))}
        header.addView(brand)
        header.addView(text(c,title,27f).apply{setTypeface(null,Typeface.BOLD)})
        header.addView(text(c,subtitle,13f,true));root.addView(header)
        status?.let{root.addView(it)}
        root.addView(content,LinearLayout.LayoutParams(-1,0,1f))
        primary?.let { (label,action)->
            val bar=column(c).apply{tag="primary_action_bar";setPadding(dp(c,16),dp(c,4),dp(c,16),dp(c,4))}
            button(c,bar,label,true,action);root.addView(bar)
        }
        val nav=LinearLayout(c).apply{orientation=LinearLayout.HORIZONTAL;setPadding(dp(c,8),dp(c,4),dp(c,8),dp(c,6));setBackgroundColor(c.getColor(R.color.card_background))}
        val labels=listOf(words(c,"Hub","समूह"),words(c,"Hazards","खतरे"),words(c,"Command","अधिकारी"))
        val destinations=listOf(PeerActivity::class.java,HazardActivity::class.java,org.emergencynetwork.app.authority.AuthorityActivity::class.java)
        labels.forEachIndexed { position,label ->
            val index=listOf(0,1,3)[position]
            val b=MaterialButton(c).apply {
                text=label;isAllCaps=false;textSize=13f;minHeight=dp(c,52);cornerRadius=dp(c,12)
                isSelected=index==tab;contentDescription=label+if(index==tab) words(c,", selected",", चयनित") else ""
                backgroundTintList=ColorStateList.valueOf(c.getColor(if(index==tab) R.color.primary_container else R.color.card_background))
                setTextColor(c.getColor(if(index==tab) R.color.on_primary_container else R.color.text_secondary))
                setPadding(dp(c,4),dp(c,4),dp(c,4),dp(c,4))
                setOnClickListener {if(index!=tab)c.startActivity(Intent(c,destinations[position]).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))}
            }
            nav.addView(b,LinearLayout.LayoutParams(0,-2,1f))
        }
        root.addView(nav);activity.setContentView(root)
        activity.window.statusBarColor=c.getColor(R.color.surface)
        activity.window.navigationBarColor=c.getColor(R.color.card_background)
        val night=c.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
        @Suppress("DEPRECATION")
        activity.window.decorView.systemUiVisibility=if(night) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    }
}
