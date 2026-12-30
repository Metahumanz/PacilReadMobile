package com.metahumanz.pacilread.ui

import android.animation.StateListAnimator
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import com.metahumanz.pacilread.R
import com.metahumanz.pacilread.theme.AppThemeTokens
import com.metahumanz.pacilread.theme.DynamicPaletteEngine
import kotlin.math.roundToInt

/** Let adjacent actions share one lens. Only the pressed cell lights up. */
internal object GlassPanelControls {
    private class Original(val animator: StateListAnimator?, val elevation: Float)

    fun restore(button: Button) {
        val saved = button.getTag(R.id.tag_glass_button) as? Original ?: return
        HomeControls.restore(button)
        button.elevation = saved.elevation
        button.stateListAnimator = saved.animator
        button.setTag(R.id.tag_glass_button, null)
    }

    fun action(button: Button, ink: Int, filled: Boolean = false) {
        if (button.getTag(R.id.tag_glass_button) == null) {
            button.setTag(R.id.tag_glass_button, Original(button.stateListAnimator, button.elevation))
        }
        val density = button.resources.displayMetrics.density
        val dark = Color.luminance(ink) > .4f
        val mask = GradientDrawable().apply {
            cornerRadius = (if (filled) 16 else 19) * density
            setColor(Color.WHITE)
        }
        val surface = if (!filled) null else GradientDrawable().apply {
            cornerRadius = mask.cornerRadius
            setColor(if (dark) 0x17FFFFFF else 0x37FFFFFF)
            setStroke(1, if (dark) 0x24FFFFFF else 0x4DFFFFFF)
        }
        button.background = RippleDrawable(
            ColorStateList.valueOf(DynamicPaletteEngine.withAlpha(ink, .15f)), surface, mask,
        )
        HomeControls.spring(button)
        button.elevation = 0f
        button.setTextColor(ink)
    }

    fun input(field: EditText, tokens: AppThemeTokens) {
        if (!tokens.glassPanelsEnabled) return
        val density = field.resources.displayMetrics.density
        val x = (12 * density).roundToInt()
        val y = (9 * density).roundToInt()
        field.backgroundTintList = null
        field.background = GradientDrawable().apply {
            cornerRadius = 14 * density
            setColor(DynamicPaletteEngine.withAlpha(tokens.appSurfaceRaised, if (tokens.isDark) .78f else .67f))
            setStroke(1, DynamicPaletteEngine.withAlpha(tokens.textPrimary, .18f))
        }
        field.setPadding(x, y, x, y)
        field.setTextColor(tokens.textPrimary)
        field.setHintTextColor(tokens.textSecondary)
    }

    fun segment(button: Button, tokens: AppThemeTokens, selected: Boolean) {
        button.isSelected = selected
        button.backgroundTintList = null
        action(button, if (selected) tokens.buttonPrimaryText else tokens.textPrimary)
        if (selected) {
            val radius = 18f * button.resources.displayMetrics.density
            val fill = GradientDrawable().apply {
                cornerRadius = radius
                setColor(tokens.primaryButtonFill)
                setStroke(1, DynamicPaletteEngine.withAlpha(tokens.buttonPrimaryText, .24f))
            }
            button.background = RippleDrawable(
                ColorStateList.valueOf(DynamicPaletteEngine.withAlpha(tokens.buttonPrimaryText, .18f)), fill, null,
            )
        }
    }

    fun segmentTrack(group: LinearLayout, tokens: AppThemeTokens) {
        val density = group.resources.displayMetrics.density
        group.background = GradientDrawable().apply {
            cornerRadius = density * 21
            setColor(DynamicPaletteEngine.withAlpha(tokens.textPrimary, if (tokens.isDark) .14f else .07f))
        }
        val pad = (3 * density).roundToInt()
        group.setPadding(pad, pad, pad, pad)
    }
}
