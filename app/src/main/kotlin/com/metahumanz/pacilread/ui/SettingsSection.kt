package com.metahumanz.pacilread.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Bundle
import android.os.Parcelable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.doOnLayout
import com.metahumanz.pacilread.R
import com.metahumanz.pacilread.storage.SettingsStore
import com.metahumanz.pacilread.theme.AppThemeConfig
import com.metahumanz.pacilread.theme.AppThemeTokens
import com.metahumanz.pacilread.theme.DynamicPaletteEngine
import com.metahumanz.pacilread.theme.ThemeModeHelper
import kotlin.math.roundToInt

private fun View.dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
private const val ANDROID = "http://schemas.android.com/apk/res/android"

class SettingsSection(context: Context, attrs: AttributeSet) : LinearLayout(context, attrs) {
    internal val title = attrs.getAttributeValue(ANDROID, "text")
    private val summary = attrs.getAttributeValue(ANDROID, "hint")
    internal val body = LinearLayout(context).apply { orientation = VERTICAL }
    internal var parentSection: SettingsSection? = null
    private val glyph = ImageView(context)
    private val arrow = TextView(context)
    private val label = TextView(context)
    private val caption = TextView(context)

    override fun onFinishInflate() {
        super.onFinishInflate()
        while (childCount > 0) {
            val child = getChildAt(0)
            removeViewAt(0)
            body.addView(child)
        }
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val icon = when (id) {
            R.id.settings_group_theme -> R.drawable.ic_pref_theme
            R.id.settings_group_glass -> R.drawable.ic_pref_glass
            R.id.settings_group_home -> R.drawable.ic_pref_home
            R.id.settings_group_fonts -> R.drawable.ic_pref_fonts
            R.id.settings_group_surface -> R.drawable.ic_pref_surface
            R.id.settings_group_presets -> R.drawable.ic_pref_presets
            R.id.settings_group_reading -> R.drawable.ic_pref_reading
            R.id.settings_group_reader_theme -> R.drawable.ic_pref_reader_theme
            R.id.settings_group_tts -> R.drawable.ic_pref_tts
            R.id.settings_group_replacement_rules -> R.drawable.ic_pref_replacement_rules
            R.id.settings_group_reading_stats -> R.drawable.ic_pref_reading_stats
            R.id.settings_group_webdav -> R.drawable.ic_pref_webdav
            R.id.settings_group_backup -> R.drawable.ic_pref_backup
            R.id.settings_group_about -> R.drawable.ic_pref_about
            else -> 0
        }
        val inset = if (icon == 0) 0 else dp(16)
        setPadding(inset, dp(10), inset, dp(10))
        if (icon != 0) {
            glyph.setImageResource(icon)
            addView(glyph, LayoutParams(dp(21), dp(21)).apply { marginEnd = dp(14) })
        }
        addView(LinearLayout(context).apply {
            orientation = VERTICAL
            addView(label.apply {
                setTextAppearance(R.style.AppChromeBody)
                textSize = 16f
                text = title
            })
            addView(caption.apply {
                setTextAppearance(R.style.AppChromeCaption)
                setPadding(0, dp(2), 0, 0)
                text = summary
            })
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        arrow.text = "›"
        arrow.textSize = 24f
        arrow.gravity = Gravity.CENTER
        addView(arrow, dp(22), dp(34))
        contentDescription = "$title，$summary"
        isFocusable = true
        val ripple = android.util.TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
        if (ripple.resourceId != 0) foreground = context.getDrawable(ripple.resourceId)
    }

    internal fun style(t: AppThemeTokens, current: Boolean) {
        isSelected = current
        val secondary = if (current) t.badgeText else t.textSecondary
        glyph.setColorFilter(secondary)
        label.setTextColor(if (current) t.badgeText else t.textPrimary)
        caption.setTextColor(secondary)
        arrow.setTextColor(secondary)
        if (current) setBackgroundColor(t.primaryContainer) else background = null
    }
}

/** Each page retains its own scroll position and controls while another page covers it. */
private class SettingsPane(context: Context, content: View, val bar: ViewGroup) : FrameLayout(context) {
    val dim = ColorDrawable(0xff000000.toInt()).apply { alpha = 0 }
    val scroll = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        clipToPadding = false
        setPadding(dp(18), dp(72), dp(18), dp(24))
        addView(content)
    }
    init {
        foreground = dim
        bar.isClickable = true
        bar.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        addView(scroll, LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        addView(bar, LayoutParams.MATCH_PARENT, dp(72))
    }

    fun style(t: AppThemeTokens, color: Int) {
        setBackgroundColor(color)
        bar.clipToPadding = !t.glassPanelsEnabled
        // A stationary veil over the actual scroll content, including during predictive back.
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(
            color, color, color, DynamicPaletteEngine.withAlpha(color, 0.97f),
            DynamicPaletteEngine.withAlpha(color, 0.55f), DynamicPaletteEngine.withAlpha(color, 0f),
        ))
        for (i in 0 until bar.childCount) {
            when (val child = bar.getChildAt(i)) {
                is TextView -> child.setTextColor(t.textPrimary)
                is ImageButton -> {
                    child.setColorFilter(t.textPrimary)
                    if (t.glassPanelsEnabled) {
                        HomeControls.pill(child, t)
                        continue
                    }
                    HomeControls.restore(child)
                    val circle = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(t.appSurface)
                        setStroke(1, t.border)
                    }
                    child.background = RippleDrawable(
                        android.content.res.ColorStateList.valueOf(t.liquidGlassIndicatorFill), circle, null,
                    )
                }
            }
        }
    }
}

class SettingsPages(context: Context, attrs: AttributeSet) : FrameLayout(context, attrs) {
    private lateinit var index: SettingsPane
    private val details = FrameLayout(context)
    private val sections = linkedMapOf<Int, SettingsSection>()
    private val panes = linkedMapOf<Int, SettingsPane>()
    private val cards = mutableListOf<LinearLayout>()
    private val headers = mutableListOf<TextView>()
    private var selected: SettingsSection? = null
    private var wide = false
    private var tokens = ThemeModeHelper.resolveAppTokens(context)
    private val dock get() = rootView.findViewById<LiquidGlassNavBarView>(R.id.bottom_navigation)
    internal var onDepthChanged: ((Boolean) -> Unit)? = null

    override fun onFinishInflate() {
        super.onFinishInflate()
        val header = findViewById<ViewGroup>(R.id.settings_main_header)
        val groups = findViewById<LinearLayout>(R.id.settings_content_groups)
        removeAllViews()
        index = SettingsPane(context, groups, header)
        addView(index)
        addView(details)
        index.scroll.setOnScrollChangeListener { _, _, _, _, _ -> dock?.requestBackdropRefresh() }

        fun collect(section: SettingsSection, parent: SettingsSection?) {
            section.parentSection = parent
            sections[section.id] = section
            section.setOnClickListener { navigate(section) }
            val bar = LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), 0, dp(16), 0)
                addView(ImageButton(context).apply {
                    setImageResource(R.drawable.ic_arrow_back)
                    contentDescription = "返回上一级"
                    setOnClickListener { goBack() }
                }, dp(44), dp(44))
                addView(TextView(context).apply {
                    setTextAppearance(R.style.AppChromeBarTitle)
                    text = section.title
                }, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            }
            val pane = SettingsPane(context, section.body, bar)
            pane.scroll.setOnScrollChangeListener { _, _, _, _, _ -> dock?.requestBackdropRefresh() }
            panes[section.id] = pane
            details.addView(pane)
            for (i in 0 until section.body.childCount) {
                (section.body.getChildAt(i) as? SettingsSection)?.let { collect(it, section) }
            }
        }

        val rows = List(groups.childCount) { groups.getChildAt(it) }
        groups.removeAllViews()
        for (row in rows) {
            when (row) {
                is TextView -> {
                    headers.add(row)
                    row.textSize = 15f
                    groups.addView(row)
                    val card = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        clipToOutline = true
                        showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
                    }
                    cards.add(card)
                    groups.addView(card, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(16)
                    })
                }
                is SettingsSection -> {
                    collect(row, null)
                    cards.last().addView(row, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
                }
                else -> groups.addView(row)
            }
        }
        applyPalette(tokens)
    }

    fun applyPalette(t: AppThemeTokens) {
        tokens = t
        val color = if (t.isPureBlack) t.appBackground else DynamicPaletteEngine.blend(
            t.appBackground, t.textPrimary, if (t.isDark) 0.015f else 0.045f,
        )
        index.style(t, color)
        panes.values.forEach { it.style(t, color) }
        headers.forEach { it.setTextColor(t.textSecondary) }
        cards.forEach { card ->
            card.background = GradientDrawable().apply {
                cornerRadius = dp(t.cardRadiusDp).toFloat()
                setColor(t.cardFill)
                if (t.surfaceStyle == AppThemeConfig.SURFACE_OUTLINED || t.isPureBlack) setStroke(1, t.cardStroke)
            }
            card.dividerDrawable = InsetDrawable(GradientDrawable().apply {
                setColor(t.border)
                setSize(1, maxOf(1, dp(1) / 2))
            }, dp(51), 0, dp(16), 0)
        }
        if (motion == null) display()
    }

    fun applyBottomInset(extra: Int) {
        for (pane in panes.values + index) {
            val scroll = pane.scroll
            scroll.setPadding(scroll.paddingLeft, scroll.paddingTop, scroll.paddingRight, dp(24) + extra)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val available = MeasureSpec.getSize(widthMeasureSpec)
        val split = available >= dp(700) * resources.configuration.fontScale.coerceAtLeast(1f)
        if (split != wide) {
            stopAnimation()
            wide = split
            display()
        }
        val column = if (wide) (available * 0.38f).roundToInt() else 0
        (index.layoutParams as LayoutParams).width = if (wide) column else LayoutParams.MATCH_PARENT
        (details.layoutParams as LayoutParams).leftMargin = column
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun active(section: SettingsSection?) = section ?: if (wide) sections.values.first() else null
    private fun pane(section: SettingsSection?) = active(section)?.let { panes.getValue(it.id) } ?: index

    private fun display() {
        motion = null
        val active = active(selected)
        index.visibility = if (wide || active == null) VISIBLE else GONE
        details.visibility = if (active != null) VISIBLE else GONE
        val current = active?.parentSection ?: active
        for ((id, section) in sections) {
            val page = panes.getValue(id)
            page.visibility = if (section === active) VISIBLE else GONE
            val back = !wide || section.parentSection != null
            page.bar.getChildAt(0).visibility = if (back) VISIBLE else GONE
            page.bar.getChildAt(1).setPadding(if (back) dp(14) else 0, 0, 0, 0)
            section.style(tokens, wide && current === section)
        }
        onDepthChanged?.invoke(canGoBack())
        dock?.requestBackdropRefresh()
    }

    private class Motion(val front: SettingsPane, val under: SettingsPane, val style: SettingsTransition) {
        var reveal = 0f
        var previewStart = 0f
        fun draw(value: Float, width: Int) {
            reveal = value
            front.translationX = width * style.detailOffset(value)
            under.translationX = width * style.parentOffset(value)
            front.alpha = style.detailAlpha(value)
            under.dim.alpha = if (style == SettingsTransition.SLIDE) ((1f - value) * 32).roundToInt() else 0
        }
        fun clear() {
            front.translationX = 0f
            under.translationX = 0f
            under.dim.alpha = 0
            front.alpha = 1f
        }
    }

    // The detail container is GONE before its first entry and has no measured width yet.
    // Both gesture edges uncover the same parent. Only the reading direction mirrors the stack.
    private val travel: Int
        get() {
            val span = if (wide) details.width else width
            return if (layoutDirection == LAYOUT_DIRECTION_RTL) -span else span
        }
    private var motion: Motion? = null
    private var animator: ValueAnimator? = null
    private val fluid get() = TransitionMotionModeHelper.isFluidMode(SettingsStore(context))

    private fun stopAnimator() {
        animator?.removeAllListeners()
        animator?.cancel()
        animator = null
    }

    private fun stopAnimation() {
        stopAnimator()
        motion?.clear()
        motion = null
    }

    private fun prepare(front: SettingsPane, under: SettingsPane, style: SettingsTransition): Motion {
        details.visibility = VISIBLE
        under.visibility = VISIBLE
        front.visibility = VISIBLE
        front.bringToFront()
        return Motion(front, under, style).also { motion = it }
    }

    private fun runMotion(m: Motion, end: Float) {
        val start = m.reveal
        val distance = kotlin.math.abs(start - end)
        val animation = ValueAnimator.ofFloat(start, end)
        animator = animation
        animation.duration = m.style.duration(distance, returning = end == 1f)
        animation.interpolator = if (m.style == SettingsTransition.BASIC) PathInterpolator(.24f, .34f, .28f, 1f)
            else PathInterpolator(.22f, .72f, .16f, 1f)
        animation.addUpdateListener {
            m.draw(it.animatedValue as Float, travel)
            dock?.requestBackdropRefresh()
        }
        animation.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                animator = null
                m.clear()
                display()
            }
        })
        animation.start()
    }

    private fun navigate(target: SettingsSection?) {
        if (target === selected) return
        findFocus()?.clearFocus()
        val from = pane(selected)
        val to = pane(target)
        // Selecting a child's parent from the left column is a pop too.
        val returning = active(selected)?.let { it.parentSection === target } == true
        val front = if (returning) from else to
        val under = if (returning) to else from
        selected = target
        val end = if (returning) 1f else 0f
        // A gesture commit or quick reversal must continue from the frame already on screen.
        motion?.takeIf { it.front === front && it.under === under }?.let {
            stopAnimator()
            onDepthChanged?.invoke(canGoBack())
            runMotion(it, end)
            return
        }
        stopAnimation()
        display()
        if (from === to || !isLaidOut) return
        val style = when {
            wide && target?.parentSection == null && !returning -> SettingsTransition.COLUMN
            fluid -> SettingsTransition.SLIDE
            else -> SettingsTransition.BASIC
        }
        val m = prepare(front, under, style)
        m.draw(1f - end, travel)
        runMotion(m, end)
    }

    fun beginPreview() {
        if (!canGoBack() || !fluid) return
        val front = pane(selected)
        val under = pane(selected?.parentSection)
        motion?.takeIf { it.front === front && it.under === under }?.let {
            stopAnimator()
            it.previewStart = it.reveal
            return
        }
        stopAnimation()
        display()
        prepare(front, under, SettingsTransition.SLIDE).draw(0f, travel)
    }

    fun previewBack(progress: Float) {
        if (animator != null) return
        motion?.let { it.draw(backReveal(it.previewStart, progress), travel) }
        dock?.requestBackdropRefresh()
    }

    fun resetPreview() {
        if (animator == null) motion?.let { runMotion(it, 0f) }
    }

    override fun onDetachedFromWindow() {
        stopAnimation()
        display()
        super.onDetachedFromWindow()
    }

    fun canGoBack() = selected != null && (!wide || selected?.parentSection != null)

    fun goBack(): Boolean {
        if (!canGoBack()) return false
        navigate(selected?.parentSection)
        return true
    }

    override fun onSaveInstanceState(): Parcelable = Bundle().apply {
        putParcelable("base", super@SettingsPages.onSaveInstanceState())
        putInt("section", selected?.id ?: NO_ID)
        putInt("index", index.scroll.scrollY)
        panes.forEach { (id, page) -> putInt(id.toString(), page.scroll.scrollY) }
    }

    @Suppress("DEPRECATION")
    override fun onRestoreInstanceState(state: Parcelable?) {
        if (state !is Bundle) return super.onRestoreInstanceState(state)
        super.onRestoreInstanceState(state.getParcelable("base"))
        selected = sections[state.getInt("section")]
        display()
        fun restore(view: ScrollView, offset: Int) {
            if (offset > 0) view.doOnLayout { view.scrollTo(0, offset) }
        }
        restore(index.scroll, state.getInt("index"))
        panes.forEach { (id, page) -> restore(page.scroll, state.getInt(id.toString())) }
    }
}
