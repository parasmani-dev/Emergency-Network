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

/** Native, offline presentation. Zero bloat, instant 60fps on low-end devices. */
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
            it.minHeight = dp(c, if (primary) 48 else 44)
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

    fun disclosure(c: Context, parent: LinearLayout, title: String, open: Boolean = false): LinearLayout {
        val container = column(c)
        parent.addView(container, LinearLayout.LayoutParams(-1, -2))
        val body = column(c)
        body.visibility = if (open) View.VISIBLE else View.GONE
        val toggle = button(c, container, "") {}
        fun update() {
            toggle.text = (if (body.visibility == View.VISIBLE) "▾  " else "▸  ") + title
            toggle.contentDescription = title + words(c, if (body.visibility == View.VISIBLE) ", expanded" else ", collapsed", if (body.visibility == View.VISIBLE) "، खुला" else "، बंद")
        }
        toggle.setOnClickListener {
            body.visibility = if (body.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            update()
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
     * - 4-tab Material 3 bottom navigation
     */
    fun shell(
        activity: AppCompatActivity,
        title: String,
        subtitle: String,
        tab: Int,
        content: View,
        primary: Pair<String, () -> Unit>? = null,
        status: View? = null
    ) {
        val c = activity
        val root = column(c).apply { setBackgroundColor(c.getColor(R.color.surface)) }

        // --- Compact Modern Header ---
        val header = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 12))
            background = shape(c, R.color.hero_surface, 14, true, R.color.outline)
        }

        val headerTextCol = column(c).apply {
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        val brandRow = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brandDot = View(c).apply {
            background = shape(c, R.color.hero_accent, 6, false)
        }
        brandRow.addView(brandDot, LinearLayout.LayoutParams(dp(c, 7), dp(c, 7)).apply { rightMargin = dp(c, 6) })
        brandRow.addView(text(c, "EMERGENCY NETWORK", 11f, true).apply {
            letterSpacing = .10f
            typeface = readableTypeface(Typeface.BOLD)
            setTextColor(c.getColor(R.color.hero_accent))
            setPadding(0, 0, 0, 0)
        })
        headerTextCol.addView(brandRow)

        headerTextCol.addView(text(c, title, 18.5f).apply {
            typeface = readableTypeface(Typeface.BOLD)
            setTextColor(c.getColor(R.color.hero_text))
            setPadding(0, dp(c, 1), 0, dp(c, 1))
        })
        headerTextCol.addView(text(c, subtitle, 12f, true).apply {
            setTextColor(c.getColor(R.color.hero_muted))
            setPadding(0, 0, 0, 0)
        })
        header.addView(headerTextCol)

        // Right side badge in header
        val headerBadge = text(c, words(c, "● OFFLINE", "● ऑफ़लाइन"), 11f).apply {
            typeface = readableTypeface(Typeface.BOLD)
            setPadding(dp(c, 9), dp(c, 4), dp(c, 9), dp(c, 4))
            background = shape(c, R.color.warning_surface, 8, false)
            setTextColor(c.getColor(R.color.warning_text))
        }
        header.addView(headerBadge, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(c, 8) })

        // Attach header inside scrollable content so large text or small screens can scroll gracefully
        if (content is ScrollView && content.childCount == 1 && content.getChildAt(0) is LinearLayout) {
            content.isFillViewport = true
            val body = content.getChildAt(0) as LinearLayout
            body.addView(header, 0, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(c, 10) })
            status?.let { body.addView(it, 1) }
        } else {
            root.addView(header, LinearLayout.LayoutParams(-1, -2).apply {
                setMargins(dp(c, 16), dp(c, 8), dp(c, 16), dp(c, 8))
            })
            status?.let { root.addView(it) }
        }

        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))

        // Fixed primary CTA Bar (e.g. "Report a need")
        primary?.let { (label, action) ->
            val bar = column(c).apply {
                setPadding(dp(c, 16), dp(c, 6), dp(c, 16), dp(c, 6))
                setBackgroundColor(c.getColor(R.color.surface))
            }
            button(c, bar, label, true, action)
            root.addView(bar)
        }

        // --- Modern 4-Tab Bottom Navigation ---
        val nav = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(c, 8), dp(c, 6), dp(c, 8), dp(c, 8))
            setBackgroundColor(c.getColor(R.color.card_background))
            elevation = dp(c, 6).toFloat()
        }
        nav.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES

        val largeText = c.resources.configuration.fontScale >= 1.3f
        val navRows = if (largeText) {
            nav.orientation = LinearLayout.VERTICAL
            List(2) { LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }.also { nav.addView(it) } }
        } else listOf(nav)

        val labels = listOf(
            words(c, "Hub", "हब"),
            words(c, "Hazards", "खतरे"),
            words(c, "Local only", "स्थानीय"),
            words(c, "Command", "कमांड")
        )
        val destinations = listOf(
            PeerActivity::class.java,
            HazardActivity::class.java,
            org.emergencynetwork.app.MainActivity::class.java,
            org.emergencynetwork.app.authority.AuthorityActivity::class.java
        )

        labels.forEachIndexed { position, label ->
            val index = position
            val isCurrent = index == tab
            val b = MaterialButton(c).apply {
                text = label
                isAllCaps = false
                textSize = if (largeText) 12.5f else 11.5f
                minHeight = dp(c, 44)
                minimumWidth = 0
                minWidth = 0
                cornerRadius = dp(c, 10)
                insetTop = 0
                insetBottom = 0
                elevation = 0f
                stateListAnimator = null
                typeface = readableTypeface(if (isCurrent) Typeface.BOLD else Typeface.NORMAL)
                isSelected = isCurrent
                contentDescription = label + if (isCurrent) words(c, ", selected", ", चयनित") else ""
                backgroundTintList = ColorStateList.valueOf(c.getColor(if (isCurrent) R.color.primary_container else R.color.card_background))
                setTextColor(c.getColor(if (isCurrent) R.color.on_primary_container else R.color.text_secondary))
                if (isCurrent) {
                    strokeColor = ColorStateList.valueOf(c.getColor(R.color.primary))
                    strokeWidth = dp(c, 1)
                }
                setPadding(dp(c, 2), dp(c, 2), dp(c, 2), dp(c, 2))
                setOnClickListener {
                    if (index != tab) {
                        c.startActivity(Intent(c, destinations[position]).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                    }
                }
            }
            navRows[if (largeText && position >= 2) 1 else 0].addView(b, LinearLayout.LayoutParams(0, -2, 1f).apply {
                setMargins(dp(c, 2), dp(c, 2), dp(c, 2), dp(c, 2))
            })
        }
        root.addView(nav)

        applyReadableFont(root)
        activity.setContentView(root)
        activity.window.statusBarColor = c.getColor(R.color.surface)
        activity.window.navigationBarColor = c.getColor(R.color.card_background)
        @Suppress("DEPRECATION")
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            activity.window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        } else {
            activity.window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
    }
}
