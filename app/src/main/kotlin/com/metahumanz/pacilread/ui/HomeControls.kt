package com.metahumanz.pacilread.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.StateListAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Point
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.transition.ChangeBounds
import android.transition.Fade
import android.transition.TransitionManager
import android.transition.TransitionSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import android.widget.Button
import android.widget.CompoundButton
import android.widget.ImageButton
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import com.metahumanz.pacilread.BookshelfActivity
import com.metahumanz.pacilread.PreviewActivity
import com.metahumanz.pacilread.R
import com.metahumanz.pacilread.SettingsActivity
import com.metahumanz.pacilread.ReadingStatsActivity
import com.metahumanz.pacilread.theme.AppThemeStylist
import com.metahumanz.pacilread.theme.AppThemeTokens
import com.metahumanz.pacilread.theme.DynamicPaletteEngine

/** Only opt in on home surfaces. Keep the original animator for in-place theme changes. */
internal object HomeControls {
    private const val HEADER_PILL_PAD_DP = 3
    private const val HEADER_CELL_WIDTH_DP = 42
    private const val HEADER_CELL_HEIGHT_DP = 38
    private const val HEADER_ICON_DP = 21

    private class Original(view: View) {
        val animator = view.stateListAnimator
        val tint = view.backgroundTintList
        val elevation = view.elevation
        val translationZ = view.translationZ
        val background = view.background
        val colors = (view as? TextView)?.textColors
        val oldEnd = (view.layoutParams as? ViewGroup.MarginLayoutParams)?.marginEnd ?: 0
        val paddingLeft = view.paddingLeft
        val paddingTop = view.paddingTop
        val paddingRight = view.paddingRight
        val paddingBottom = view.paddingBottom
        val lift = ControlLift()
        var icon: IconState? = null
    }

    private class IconState(button: TextView) {
        val text = button.text
        val description = button.contentDescription
        val tooltip = button.tooltipText
        val foreground = button.foreground
        val width = button.layoutParams.width
        val height = button.layoutParams.height
        val start = button.paddingStart
        val end = button.paddingEnd
        val header = generateSequence(button.parent as? ViewGroup) { it.parent as? ViewGroup }
            .firstOrNull { it.id == R.id.shelf_header }
        val headerTop = header?.paddingTop ?: 0
        val headerEnd = header?.paddingEnd ?: 0

        fun insetHeader(extraTop: Int, extraEnd: Int) {
            header?.run {
                setPaddingRelative(paddingStart, headerTop + extraTop, headerEnd + extraEnd, paddingBottom)
            }
        }
    }

    fun bind(host: Context, view: View, role: String?, tokens: AppThemeTokens) {
        if (host !is BookshelfActivity && host !is SettingsActivity && host !is PreviewActivity && host !is ReadingStatsActivity) return
        // A row's padding clips its own buttons, and the next container can also
        // clip that row. Keep the default clipping in the original theme.
        if (view is ViewGroup) when (view.id) {
            R.id.shelf_header, R.id.shelf_header_actions, R.id.shelf_search_row, R.id.shelf_view_modes,
            R.id.bookshelf_body, R.id.home_stats_content, R.id.layout_reading_stats_content -> {
                view.clipToPadding = !tokens.glassPanelsEnabled
                view.clipChildren = !tokens.glassPanelsEnabled
            }
        }
        if (!tokens.glassPanelsEnabled) {
            restore(view, restoreAppearance = role == null || view is ImageButton || view.id == R.id.shelf_header_actions)
            if (view.id == R.id.button_shelf_filter && view is Button) shelfFilter(view, glass = false)
            return
        }
        if (view.id == R.id.shelf_header_actions) {
            view.getTag(R.id.tag_home_control) as? Original ?: Original(view).also {
                view.setTag(R.id.tag_home_control, it)
            }
            val pad = (HEADER_PILL_PAD_DP * view.resources.displayMetrics.density).toInt()
            view.setPadding(pad, pad, pad, pad)
            view.elevation = 0f
            view.background = HomeButtonGlass(tokens, view.resources.displayMetrics.density)
            view.outlineProvider = ViewOutlineProvider.BACKGROUND
            return
        }
        if (view.id == R.id.container_search || view.id == R.id.shelf_view_modes) {
            val saved = view.getTag(R.id.tag_home_control) as? Original ?: Original(view).also {
                view.setTag(R.id.tag_home_control, it)
            }
            if (view.id == R.id.shelf_view_modes) {
                setEnd(view, saved.oldEnd + (4 * view.resources.displayMetrics.density).toInt())
            }
            view.elevation = 0f
            view.background = HomeButtonGlass(tokens, view.resources.displayMetrics.density)
            return
        }
        if (view.id == R.id.icon_search && view is TextView) {
            spring(view)
            icon(view, R.drawable.ic_action_search, "搜索书架", tokens.textSecondary, 18, 18)
            return
        }
        if (view !is ImageButton && (view !is Button || view is CompoundButton)) return
        if (view is ImageButton) {
            pill(view, tokens)
            return
        }
        if (view is Button) {
            val primary = role == AppThemeStylist.ROLE_PRIMARY_BUTTON
            when (view.id) {
                R.id.button_header_action -> {
                    val saved = view.getTag(R.id.tag_home_control) as? Original ?: Original(view).also {
                        view.setTag(R.id.tag_home_control, it)
                    }
                    val density = view.resources.displayMetrics.density
                    (view as? ShelfAddButton)?.glass = true
                    sharedGlassCell(view, tokens.textPrimary, spring = false)
                    view.stateListAnimator = null
                    view.translationZ = 0f
                    icon(view, R.drawable.ic_shelf_add_plus, view.context.getString(R.string.shelf_add_action),
                        tokens.textPrimary, HEADER_CELL_WIDTH_DP, HEADER_ICON_DP, HEADER_CELL_HEIGHT_DP)
                    saved.icon?.insetHeader((4 * density).toInt(), (8 * density).toInt())
                    return
                }
                R.id.button_header_manage -> {
                    sharedGlassCell(view, tokens.textPrimary, spring = true)
                    managementIcon(view)
                    return
                }
                R.id.button_shelf_filter -> {
                    pill(view, tokens, if (primary) tokens.primaryButtonFill else null,
                        if (primary) tokens.buttonPrimaryText else tokens.textPrimary)
                    shelfFilter(view, glass = true)
                    return
                }
                R.id.button_open_drawer -> {
                    pill(view, tokens)
                    icon(view, R.drawable.ic_home_menu, "打开侧栏", tokens.textPrimary, 42, 24)
                    return
                }
                R.id.button_mode_card, R.id.button_mode_list -> {
                    val grid = view.id == R.id.button_mode_card
                    val ink = if (primary) tokens.buttonPrimaryText else tokens.textPrimary
                    view.isSelected = primary
                    pill(view, tokens, if (primary) tokens.primaryButtonFill else Color.TRANSPARENT, ink)
                    icon(view, if (grid) R.drawable.ic_action_grid else R.drawable.ic_action_list,
                        if (grid) "网格视图" else "列表视图", ink, 0, 18)
                    setControlHeight(view, 38)
                    return
                }
            }
        }
        // Framework themes can inflate XML backgrounds with a different ConstantState.
        // Dynamic controls already carry a resolved role; only static actions need a fallback.
        val resolved = role ?: when (view.id) {
            R.id.button_home_generate_annual_report, R.id.button_empty_action, R.id.button_tag_match_mode,
            R.id.button_preset_save -> AppThemeStylist.ROLE_PRIMARY_BUTTON
            R.id.button_filter_clear, R.id.button_appearance_reset, R.id.button_preset_export,
            R.id.button_sync_app_to_reader, R.id.button_sync_reader_to_app -> AppThemeStylist.ROLE_SOFT_BUTTON
            R.id.button_optimize_database, R.id.button_full_backup, R.id.button_lite_backup ->
                AppThemeStylist.ROLE_POSITIVE_BUTTON
            R.id.button_open_reading_stats, R.id.button_preset_import, R.id.button_tag_filter_more,
            R.id.button_check_update, R.id.button_sync_diff_preview, R.id.button_test_webdav,
            R.id.button_test_tts, R.id.button_full_restore, R.id.button_lite_restore ->
                AppThemeStylist.ROLE_OUTLINE_BUTTON
            else -> return
        }
        when (resolved) {
            AppThemeStylist.ROLE_PRIMARY_BUTTON -> pill(view, tokens, tokens.primaryButtonFill, tokens.buttonPrimaryText)
            AppThemeStylist.ROLE_POSITIVE_BUTTON -> pill(view, tokens, tokens.positive, tokens.buttonPositiveText)
            AppThemeStylist.ROLE_DANGER_BUTTON -> pill(view, tokens,
                DynamicPaletteEngine.withAlpha(tokens.danger, .13f),
                DynamicPaletteEngine.ensureContrast(tokens.danger, tokens.appSurface, 4.8))
            AppThemeStylist.ROLE_SOFT_BUTTON -> pill(view, tokens,
                DynamicPaletteEngine.withAlpha(tokens.primary, .10f),
                DynamicPaletteEngine.ensureContrast(tokens.primary, tokens.appSurface, 4.8))
            AppThemeStylist.ROLE_OUTLINE_BUTTON, AppThemeStylist.ROLE_OUTLINE_LIGHT_BUTTON ->
                pill(view, tokens)
        }
    }

    private fun setControlHeight(view: View, dp: Int) {
        val pixels = (dp * view.resources.displayMetrics.density).toInt()
        val params = view.layoutParams ?: return
        if (params.height != pixels) view.layoutParams = params.apply { height = pixels }
    }

    private fun setEnd(view: View, end: Int) {
        val params = view.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        if (params.marginEnd != end) view.layoutParams = params.apply { marginEnd = end }
    }

    /** The same control owns edit and done. Its state survives in-place theme changes. */
    fun setShelfManagement(manage: Button, add: View, enabled: Boolean, fluid: Boolean) {
        val group = manage.parent as? ViewGroup
        val header = (group?.parent as? ViewGroup) ?: group
        val glass = group?.background is HomeButtonGlass || manage.background is HomeButtonGlass
        if (glass && fluid && header != null && header.isLaidOut && header.isShown &&
            manage.isActivated != enabled && ValueAnimator.areAnimatorsEnabled()) {
            // Restrict layout animation to the fused pill and its two actions.
            val shift = ChangeBounds().addTarget(manage).setDuration(220)
            if (group != null && group.id == R.id.shelf_header_actions) shift.addTarget(group)
            shift.interpolator = PathInterpolator(.3f, 0f, .15f, 1f)
            val fade = Fade().addTarget(add).setDuration(if (enabled) 85L else 110L)
            if (enabled) shift.startDelay = 52 else fade.startDelay = 120
            TransitionManager.beginDelayedTransition(header, TransitionSet().addTransition(shift).addTransition(fade))
        }
        manage.isActivated = enabled
        add.isEnabled = !enabled
        add.visibility = if (enabled) View.GONE else View.VISIBLE
        if (glass) managementIcon(manage) else manage.setText(manageLabel(enabled))
    }

    private fun manageLabel(active: Boolean) = if (active) R.string.shelf_done else R.string.shelf_manage

    private fun managementIcon(button: Button) {
        val active = button.isActivated
        val density = button.resources.displayMetrics.density
        setEnd(button, if (active) 0 else (2 * density).toInt())
        icon(
            button,
            if (active) R.drawable.ic_filter_selected else R.drawable.ic_shelf_manage,
            button.context.getString(if (active) R.string.shelf_finish_action else R.string.shelf_manage_action),
            button.currentTextColor,
            if (active) HEADER_CELL_HEIGHT_DP else HEADER_CELL_WIDTH_DP,
            HEADER_ICON_DP,
            HEADER_CELL_HEIGHT_DP,
        )
    }

    private fun sharedGlassCell(view: Button, ink: Int, spring: Boolean) {
        if (spring) spring(view)
        val density = view.resources.displayMetrics.density
        val mask = GradientDrawable().apply {
            cornerRadius = (HEADER_CELL_HEIGHT_DP * 0.5f) * density
            setColor(Color.WHITE)
        }
        view.backgroundTintList = null
        view.elevation = 0f
        view.background = RippleDrawable(
            ColorStateList.valueOf(DynamicPaletteEngine.withAlpha(ink, 0.14f)),
            null,
            mask,
        )
        view.setTextColor(ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
            intArrayOf(DynamicPaletteEngine.withAlpha(ink, .42f), ink)))
    }

    private fun shelfFilter(button: Button, glass: Boolean) {
        val count = button.getTag(R.id.tag_shelf_filter_count) as? Int ?: 0
        val label = if (count == 0) button.context.getString(R.string.shelf_filter_action)
            else button.context.getString(R.string.shelf_filter_active, count)
        if (!glass) {
            button.contentDescription = label
            button.text = if (count == 0) button.context.getString(R.string.shelf_filter)
                else button.context.getString(R.string.shelf_filter_count, count)
            return
        }
        icon(button, R.drawable.ic_action_filter, label, button.currentTextColor, 44, 20)
        val dp = button.resources.displayMetrics.density
        // Keep the count in live text so large type and multiple digits expand the pill.
        if (count > 0) {
            button.tooltipText = null // Long press clears an active filter.
            val layer = button.foreground as LayerDrawable
            layer.setLayerGravity(0, Gravity.START or Gravity.CENTER_VERTICAL)
            layer.setLayerInsetStart(0, (10 * dp).toInt())
            button.setPaddingRelative((34 * dp).toInt(), button.paddingTop, (12 * dp).toInt(), button.paddingBottom)
            button.text = button.context.getString(R.string.shelf_filter_badge, count)
            button.layoutParams = button.layoutParams.apply { width = ViewGroup.LayoutParams.WRAP_CONTENT }
        } else {
            button.setPaddingRelative(0, button.paddingTop, 0, button.paddingBottom)
        }
    }

    private fun icon(
        button: TextView, res: Int, label: String, ink: Int,
        size: Int, image: Int, heightDp: Int = size,
    ) {
        val saved = button.getTag(R.id.tag_home_control) as Original
        if (saved.icon == null) saved.icon = IconState(button)
        val density = button.resources.displayMetrics.density
        val px = (image * density).toInt()
        val drawable = requireNotNull(AppCompatResources.getDrawable(button.context, res)).mutate()
        drawable.setTint(ink)
        button.text = ""
        button.contentDescription = label
        button.tooltipText = label
        button.foreground = LayerDrawable(arrayOf(drawable)).apply {
            setLayerSize(0, px, px)
            setLayerGravity(0, Gravity.CENTER)
        }
        if (size > 0) button.layoutParams = button.layoutParams.apply {
            width = (size * density).toInt()
            height = (heightDp * density).toInt()
        }
    }

    fun pill(view: View, tokens: AppThemeTokens, fill: Int? = null, ink: Int = tokens.textPrimary) {
        spring(view)
        val density = view.resources.displayMetrics.density
        view.backgroundTintList = null
        view.background = if (fill == Color.TRANSPARENT) ColorDrawable(Color.TRANSPARENT)
            else HomeButtonGlass(tokens, density, fill)
        view.elevation = 0f
        if (view is TextView) {
            view.setTextColor(ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
                intArrayOf(DynamicPaletteEngine.withAlpha(ink, .42f), ink)))
        }
    }

    fun spring(view: View) {
        if (view.getTag(R.id.tag_home_control) != null) return
        val state = Original(view)
        view.setTag(R.id.tag_home_control, state)
        val dp = view.resources.displayMetrics.density
        var gain = 0f
        fun zoom(pressed: Boolean) = ValueAnimator.ofFloat(0f, 1f).apply {
            interpolator = LinearInterpolator()
            var previous = 0f
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationStart(animation: Animator) {
                    if (pressed && state.lift.idle) {
                        val ideal = ControlLift.scale(1f, view.width / dp, view.height / dp) - 1f
                        gain = minOf(ideal, visibleGain(view, (6 * dp).toInt()))
                    }
                    // Android enters the default state for every button on attach.
                    // Avoid running a release spring on an untouched screen.
                    animation.duration = when {
                        pressed -> 510L
                        state.lift.idle -> 0L
                        else -> 760L
                    }
                    state.lift.press(pressed)
                    previous = 0f
                }
            })
            addUpdateListener {
                val seconds = it.animatedFraction * duration * .001f
                if (it.animatedFraction == 1f) state.lift.finish(pressed)
                val amount = state.lift.step(seconds - previous)
                previous = seconds
                val scale = 1f + amount * gain
                view.scaleX = scale
                view.scaleY = scale
            }
        }
        // Let Android cancel the pressed state when the enclosing scroll view intercepts.
        view.stateListAnimator = StateListAnimator().apply {
            addState(intArrayOf(android.R.attr.state_enabled, android.R.attr.state_pressed), zoom(true))
            addState(intArrayOf(), zoom(false))
        }
        view.translationZ = 0f
    }

    // Scrollers and tight groups must keep their clipping. Probe the visible
    // margins once per press, reserving room for the overshoot of the spring.
    private fun visibleGain(view: View, pad: Int): Float {
        val w = view.width
        val h = view.height
        if (w <= 0 || h <= 0) return 0f
        val area = Rect(-pad, -pad, w + pad, h + pad)
        val origin = Point()
        if (view.parent?.getChildVisibleRect(view, area, origin) != true) return 0f
        val x = minOf(origin.x - area.left, area.right - origin.x - w)
        val y = minOf(origin.y - area.top, area.bottom - origin.y - h)
        return 1.8f * minOf(x.toFloat() / w, y.toFloat() / h).coerceAtLeast(0f)
    }

    fun restore(view: View, restoreAppearance: Boolean = true) {
        val original = view.getTag(R.id.tag_home_control) as? Original ?: return
        if (view is ShelfAddButton) view.glass = false
        if (view.id == R.id.shelf_header_actions) {
            view.setPadding(original.paddingLeft, original.paddingTop, original.paddingRight, original.paddingBottom)
        }
        if (view.id == R.id.shelf_view_modes || view.id == R.id.button_header_manage) setEnd(view, original.oldEnd)
        if (restoreAppearance) {
            view.background = original.background
            if (view is TextView && original.colors != null) view.setTextColor(original.colors)
        }
        if (view is TextView) original.icon?.let { state ->
            state.insetHeader(0, 0)
            if (view.id == R.id.button_header_manage) view.setText(manageLabel(view.isActivated))
            else view.text = state.text
            if (view.id == R.id.button_shelf_filter) {
                view.setPaddingRelative(state.start, view.paddingTop, state.end, view.paddingBottom)
            }
            view.contentDescription = state.description
            view.tooltipText = state.tooltip
            view.foreground = state.foreground
            view.layoutParams = view.layoutParams.apply {
                width = state.width
                height = state.height
            }
        }
        view.scaleX = 1f
        view.scaleY = 1f
        view.backgroundTintList = original.tint
        view.elevation = original.elevation
        view.translationZ = original.translationZ
        // Give the platform animator the last word on resting elevation, even
        // when this button was first styled before it attached to the window.
        view.stateListAnimator = original.animator
        view.jumpDrawablesToCurrentState()
        view.setTag(R.id.tag_home_control, null)
    }
}
