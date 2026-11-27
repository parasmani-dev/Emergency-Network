package org.emergencynetwork.app.ui

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import org.emergencynetwork.app.R
import org.emergencynetwork.app.hazards.HazardActivity
import org.emergencynetwork.app.peer.PeerActivity

/** Keep app dialogs legible without adding external font assets. */
class ReadableDialogBuilder(context: Context) : androidx.appcompat.app.AlertDialog.Builder(context) {
    override fun create(): androidx.appcompat.app.AlertDialog = super.create().also { dialog ->
        dialog.window?.decorView?.post { dialog.window?.decorView?.let { NetworkUi.applyReadableFont(it) } }
    }
}

/** Native offline presentation. Resource use and physical radio behaviour need separate measurement. */
object NetworkUi {
    private val platformTypeface: Typeface by lazy {
        listOf(
            "/system/fonts/Roboto-Regular.ttf",
            "/system/fonts/RobotoStatic-Regular.ttf",
            "/system/fonts/NotoSans-Regular.ttf"
        ).firstNotNullOfOrNull { path -> runCatching { Typeface.createFromFile(path) }.getOrNull() }
            ?: Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }

    private val platformBoldTypeface: Typeface by lazy {
        listOf(
            "/system/fonts/Roboto-Bold.ttf",
            "/system/fonts/Roboto-Medium.ttf",
            "/system/fonts/NotoSans-Bold.ttf"
        ).firstNotNullOfOrNull { path -> runCatching { Typeface.createFromFile(path) }.getOrNull() }
            ?: Typeface.create(platformTypeface, Typeface.BOLD)
    }

    fun readableTypeface(style: Int = Typeface.NORMAL): Typeface =
        if (style == Typeface.BOLD) platformBoldTypeface else Typeface.create(platformTypeface, style)

    fun applyReadableFont(view: View) {
        if (view is TextView) {
            val isBold = view.typeface?.isBold == true || view.typeface?.style == Typeface.BOLD
            view.typeface = readableTypeface(if (isBold) Typeface.BOLD else Typeface.NORMAL)
        }
        if (view is com.google.android.material.textfield.TextInputLayout) {
            view.typeface = readableTypeface(Typeface.NORMAL)
        }
        if (view is CompoundButton) {
            view.typeface = readableTypeface(Typeface.NORMAL)
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) applyReadableFont(view.getChildAt(i))
        }
    }

    fun dp(c: Context, value: Int) = (value * c.resources.displayMetrics.density).toInt()

    fun words(c: Context, en: String, hi: String) =
        if (c.resources.configuration.locales[0].language == "hi") hi else en

    fun column(c: Context) = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }

    fun text(c: Context, value: String, size: Float = 14f, muted: Boolean = false) = TextView(c).apply {
        text = value
        textSize = size
        typeface = readableTypeface(if (size >= 16f) Typeface.BOLD else Typeface.NORMAL)
        setTextColor(c.getColor(if (muted) R.color.text_secondary else R.color.on_surface))
        setPadding(0, dp(c, 2), 0, dp(c, 2))
        setLineSpacing(dp(c, 2).toFloat(), 1.15f)
        if (size >= 16f) androidx.core.view.ViewCompat.setAccessibilityHeading(this, true)
    }

    /** Uniform Section Heading (17sp Bold, Charcoal) */
    fun sectionHeader(c: Context, parent: LinearLayout, value: String) = text(c, value, 17f).also {
        it.typeface = readableTypeface(Typeface.BOLD)
        it.setTextColor(c.getColor(R.color.on_surface))
        it.setPadding(0, dp(c, 14), 0, dp(c, 6))
        androidx.core.view.ViewCompat.setAccessibilityHeading(it, true)
        parent.addView(it, LinearLayout.LayoutParams(-1, -2))
    }

    /** Uniform Card Title (15.5sp Bold, Charcoal) */
    fun cardTitle(c: Context, parent: LinearLayout, value: String) = text(c, value, 15.5f).also {
        it.typeface = readableTypeface(Typeface.BOLD)
        it.setTextColor(c.getColor(R.color.on_surface))
        it.setPadding(0, 0, 0, dp(c, 4))
        parent.addView(it, LinearLayout.LayoutParams(-1, -2))
    }

    /** Uniform Body Text (14sp Regular, Charcoal) */
    fun bodyText(c: Context, parent: LinearLayout, value: String) = text(c, value, 14f).also {
        it.setPadding(0, dp(c, 2), 0, dp(c, 2))
        parent.addView(it, LinearLayout.LayoutParams(-1, -2))
    }

    /** Uniform Metadata Text (12sp Regular, Muted Charcoal) */
    fun metaText(c: Context, parent: LinearLayout, value: String) = text(c, value, 12f, true).also {
        it.setPadding(0, dp(c, 1), 0, dp(c, 1))
        parent.addView(it, LinearLayout.LayoutParams(-1, -2))
    }

    /** Uniform Empty State Notice */
    fun emptyState(c: Context, parent: LinearLayout, value: String) = TextView(c).apply {
        text = value
        textSize = 13.5f
        gravity = Gravity.CENTER
        typeface = readableTypeface(Typeface.NORMAL)
        setTextColor(c.getColor(R.color.text_secondary))
        setPadding(dp(c, 16), dp(c, 24), dp(c, 16), dp(c, 24))
        parent.addView(this, LinearLayout.LayoutParams(-1, -2))
    }

    fun shape(c: Context, color: Int, radius: Int = 14, stroke: Boolean = true, strokeColor: Int = R.color.outline) =
        GradientDrawable().apply {
            setColor(c.getColor(color))
            cornerRadius = dp(c, radius).toFloat()
            if (stroke) setStroke(dp(c, 1), c.getColor(strokeColor))
        }

    fun card(c: Context, parent: LinearLayout) = column(c).also {
        it.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14))
        it.background = shape(c, R.color.card_background, 14, true, R.color.outline)
        parent.addView(it, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(c, 12) })
    }

    /** Standardized input field across all pages */
    fun field(c: Context, parent: LinearLayout, hint: String, max: Int = 256, maxLines: Int = 1): EditText =
        EditText(c).apply {
            this.hint = hint
            inputType = android.text.InputType.TYPE_CLASS_TEXT or (if(maxLines>1) android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0)
            this.maxLines = maxLines
            filters = arrayOf(InputFilter.LengthFilter(max))
            textSize = 14f
            typeface = readableTypeface(Typeface.NORMAL)
            setTextColor(c.getColor(R.color.on_surface))
            setHintTextColor(c.getColor(R.color.text_secondary))
            background = shape(c, R.color.card_background, 10, true, R.color.outline)
            setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(c, 4)
                bottomMargin = dp(c, 8)
            }
            parent.addView(this)
        }

    /** Standardized readable spinner adapter */
    fun spinnerAdapter(c: Context, items: List<String>): ArrayAdapter<String> =
        object : ArrayAdapter<String>(c, android.R.layout.simple_spinner_item, items) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                (super.getView(position, convertView, parent) as TextView).apply {
                    typeface = readableTypeface(Typeface.NORMAL)
                    textSize = 14f
                    setTextColor(c.getColor(R.color.on_surface))
                    setPadding(dp(c, 6), dp(c, 6), dp(c, 6), dp(c, 6))
                }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View =
                (super.getDropDownView(position, convertView, parent) as TextView).apply {
                    typeface = readableTypeface(Typeface.NORMAL)
                    textSize = 14f
                    setTextColor(c.getColor(R.color.on_surface))
                    setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12))
                    setBackgroundColor(c.getColor(R.color.card_background))
                }
        }.apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }

    fun spinnerAdapter(c: Context, items: Array<String>): ArrayAdapter<String> =
        spinnerAdapter(c, items.toList())

    fun button(c: Context, parent: LinearLayout, value: String, primary: Boolean = false, action: () -> Unit): Button =
        MaterialButton(c).also {
            it.text = value
            it.isAllCaps = false
            it.textSize = if (primary) 15f else 13.5f
            it.typeface = readableTypeface(if (primary) Typeface.BOLD else Typeface.NORMAL)
            it.minHeight = dp(c, 48)
            it.cornerRadius = dp(c, if (primary) 12 else 10)
            it.setPadding(dp(c, 14), dp(c, 6), dp(c, 14), dp(c, 6))
            it.insetTop = 0
            it.insetBottom = 0
            it.elevation = 0f
            it.stateListAnimator = null
            it.backgroundTintList = ColorStateList.valueOf(c.getColor(if (primary) R.color.primary else R.color.card_background))
            it.setTextColor(c.getColor(if (primary) R.color.on_primary else R.color.on_surface))
            if (!primary) {
                it.strokeColor = ColorStateList.valueOf(c.getColor(R.color.outline))
                it.strokeWidth = dp(c, 1)
            }
            parent.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(c, 3); bottomMargin = dp(c, 3) })
            it.setOnClickListener { action() }
        }

    fun toggle(c:Context,label:String,checked:Boolean=false)=ToggleButton(c).apply{
        textOn=label;textOff=label;text=label;isChecked=checked;isAllCaps=false;textSize=14f
        contentDescription=label;minHeight=dp(c,48);minWidth=0;elevation=0f;stateListAnimator=null
        setPadding(dp(c,6),dp(c,6),dp(c,6),dp(c,6));typeface=readableTypeface(Typeface.BOLD)
        background=android.graphics.drawable.StateListDrawable().apply{
            addState(intArrayOf(android.R.attr.state_checked),shape(c,R.color.primary_container,12,false))
            addState(intArrayOf(),shape(c,R.color.info_surface,12,false))
        }
        setTextColor(ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf()),intArrayOf(c.getColor(R.color.on_primary_container),c.getColor(R.color.text_secondary))))
    }
    fun badge(c: Context, parent: LinearLayout, value: String, urgent: Boolean = false) = text(c, value, 11f).also {
        it.typeface = readableTypeface(Typeface.BOLD)
        it.setPadding(dp(c, 9), dp(c, 3), dp(c, 9), dp(c, 3))
        it.background = shape(c, if (urgent) R.color.danger_surface else R.color.info_surface, 6, true, if (urgent) R.color.danger_text else R.color.outline)
        it.setTextColor(c.getColor(if (urgent) R.color.danger_text else R.color.on_surface))
        parent.addView(it, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = dp(c, 4) })
    }

    fun warningBadge(c: Context, parent: LinearLayout, value: String) = text(c, value, 11f).also {
        it.typeface = readableTypeface(Typeface.BOLD)
        it.setPadding(dp(c, 9), dp(c, 3), dp(c, 9), dp(c, 3))
        it.background = shape(c, R.color.warning_surface, 6, false)
        it.setTextColor(c.getColor(R.color.warning_text))
        parent.addView(it, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = dp(c, 4) })
    }

    fun disclosure(c: Context, parent: LinearLayout, title: String, open: Boolean = false, onToggle: ((Boolean) -> Unit)? = null): LinearLayout {
        val container = column(c)
        parent.addView(container, LinearLayout.LayoutParams(-1, -2))
        val body = column(c)
        body.visibility = if (open) View.VISIBLE else View.GONE
        val toggle = button(c, container, "") {}
        fun update() {
            toggle.text = (if (body.visibility == View.VISIBLE) "−  " else "+  ") + title
            toggle.contentDescription = title + words(c, if (body.visibility == View.VISIBLE) ", expanded" else ", collapsed", if (body.visibility == View.VISIBLE) ", खुला" else ", बंद")
        }
        toggle.setOnClickListener {
            body.visibility = if (body.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            update()
            onToggle?.invoke(body.visibility == View.VISIBLE)
        }
        update()
        container.addView(body)
        return body
    }

    fun notice(c: Context, parent: LinearLayout, value: String) = text(c, value, 12.5f).also {
        it.setPadding(dp(c, 14), dp(c, 10), dp(c, 14), dp(c, 10))
        it.background = shape(c, R.color.info_surface, 10, true, R.color.outline)
        it.setTextColor(c.getColor(R.color.on_surface))
        parent.addView(it, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(c, 10) })
    }

    fun dangerNotice(c: Context, parent: LinearLayout, value: String) = text(c, value, 12.5f).also {
        it.typeface = readableTypeface(Typeface.BOLD)
        it.setPadding(dp(c, 14), dp(c, 10), dp(c, 14), dp(c, 10))
        it.background = shape(c, R.color.danger_surface, 10, true, R.color.danger_text)
        it.setTextColor(c.getColor(R.color.danger_text))
        parent.addView(it, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(c, 10) })
    }

    fun warning(c: Context, parent: LinearLayout, value: String) = notice(c, parent, value).also {
        it.background = shape(c, R.color.warning_surface, 10, false)
        it.setTextColor(c.getColor(R.color.warning_text))
    }

    /** Modern Material 3 Bottom Sheet replacement for old pop-up alert dialogs. */
    fun bottomSheet(
        c: Context,
        title: String,
        bodyContent: View,
        positiveText: String? = null,
        positiveAction: (() -> Unit)? = null,
        negativeText: String? = words(c, "Cancel", "रद्द"),
        negativeAction: (() -> Unit)? = null
    ): BottomSheetDialog {
        val sheet = BottomSheetDialog(c, R.style.Theme_EmergencyNetwork_BottomSheet)
        val root = column(c).apply {
            setPadding(dp(c, 20), dp(c, 12), dp(c, 20), dp(c, 24))
            background = GradientDrawable().apply {
                setColor(c.getColor(R.color.card_background))
                cornerRadii = floatArrayOf(
                    dp(c, 24).toFloat(), dp(c, 24).toFloat(),
                    dp(c, 24).toFloat(), dp(c, 24).toFloat(),
                    0f, 0f, 0f, 0f
                )
            }
        }

        // Top drag handle pill
        val handle = View(c).apply {
            background = shape(c, R.color.outline, 4, false)
        }
        root.addView(handle, LinearLayout.LayoutParams(dp(c, 36), dp(c, 4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(c, 14)
        })

        // Header Title
        val header = text(c, title, 19f).apply {
            typeface = readableTypeface(Typeface.BOLD)
            setTextColor(c.getColor(R.color.on_surface))
            setPadding(0, 0, 0, dp(c, 10))
        }
        root.addView(header)

        // Content ScrollView
        val scroll = NestedScrollView(c).apply {
            isFillViewport = true
            addView(bodyContent)
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        // Action Buttons Row
        val actions = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(c, 14), 0, 0)
        }

        if (negativeText != null) {
            val negBtn = button(c, actions, negativeText, false) {
                negativeAction?.invoke()
                sheet.dismiss()
            }
            negBtn.layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(c, 6) }
        }

        if (positiveText != null) {
            val posBtn = button(c, actions, positiveText, true) {
                positiveAction?.invoke()
                sheet.dismiss()
            }
            posBtn.layoutParams = LinearLayout.LayoutParams(0, -2, 1.4f).apply { leftMargin = dp(c, 6) }
        }

        root.addView(actions, LinearLayout.LayoutParams(-1, -2))
        applyReadableFont(root)
        sheet.setContentView(root)

        sheet.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        sheet.behavior.skipCollapsed = true
        return sheet
    }

    /**
     * Shell container with:
     * - Compact modern Top App Bar
     * - Scrollable dashboard body
     * - Pinned primary action bar
     * - Current three-tab navigation with optional connection settings
     */
    fun shell(activity:AppCompatActivity,title:String,subtitle:String,tab:Int,content:View,primary:Pair<String,()->Unit>?=null,status:View?=null,settings:(()->Unit)?=null) {
        val c=activity;val root=column(c);root.setBackgroundColor(c.getColor(R.color.surface))
        val header=column(c).apply{setPadding(dp(c,20),dp(c,8),dp(c,16),dp(c,8))}
        val brand=LinearLayout(c).apply{gravity=android.view.Gravity.CENTER_VERTICAL}
        brand.addView(text(c,title,26f).apply { typeface=readableTypeface(Typeface.BOLD) },LinearLayout.LayoutParams(0,-2,1f))
        settings?.let{open->brand.addView(android.widget.ImageButton(c).apply{setImageResource(R.drawable.ic_settings);contentDescription=words(c,"Connection settings","कनेक्शन सेटिंग");setColorFilter(c.getColor(R.color.text_secondary));background=shape(c,R.color.info_surface,14,false);setOnClickListener{open()}},LinearLayout.LayoutParams(dp(c,48),dp(c,48)))}
        header.addView(brand)
        if (subtitle.isNotBlank()) header.addView(text(c,subtitle,13f,true))
        root.addView(header)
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
                text=label;isAllCaps=false;textSize=12f;minHeight=dp(c,56);cornerRadius=dp(c,14)
                iconGravity=MaterialButton.ICON_GRAVITY_TEXT_TOP
                setIconResource(listOf(R.drawable.ic_nav_hub,R.drawable.ic_nav_hazards,R.drawable.ic_nav_command)[position])
                iconSize=dp(c,20);iconPadding=dp(c,2)
                iconTint=ColorStateList.valueOf(c.getColor(if(index==tab) R.color.on_primary_container else R.color.text_secondary))
                insetTop=0;insetBottom=0;stateListAnimator=null;elevation=0f
                isSelected=index==tab;contentDescription=label+if(index==tab) words(c,", selected",", चयनित") else ""
                backgroundTintList=ColorStateList.valueOf(c.getColor(if(index==tab) R.color.primary_container else R.color.card_background))
                setTextColor(c.getColor(if(index==tab) R.color.on_primary_container else R.color.text_secondary))
                setPadding(dp(c,4),dp(c,4),dp(c,4),dp(c,4))
                setOnClickListener {if(index!=tab)c.startActivity(Intent(c,destinations[position]).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))}
            }
            nav.addView(b,LinearLayout.LayoutParams(0,-2,1f))
        }
        root.addView(View(c).apply { setBackgroundColor(c.getColor(R.color.outline)) }, LinearLayout.LayoutParams(-1, dp(c,1)))
        root.addView(nav);applyReadableFont(root);activity.setContentView(root)
        activity.window.statusBarColor=c.getColor(R.color.surface)
        activity.window.navigationBarColor=c.getColor(R.color.card_background)
        @Suppress("DEPRECATION")
        activity.window.decorView.systemUiVisibility=if ((c.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES) 0
            else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    }
}
