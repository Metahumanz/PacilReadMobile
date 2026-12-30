package com.metahumanz.pacilread.theme

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.Spinner
import com.metahumanz.pacilread.ui.DropdownAdapter
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.appcompat.widget.SwitchCompat
import com.metahumanz.pacilread.R
import com.metahumanz.pacilread.ui.HomeControls
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 动态主题运行时渲染器。
 * 负责将 AppThemeTokens 实时应用到 Activity、Dialog、列表复用项等 View 树，
 * 无需为每种配色或圆角预设生成静态 XML 资源。
 */
object AppThemeStylist {
    const val ROLE_BACKDROP = "backdrop"
    const val ROLE_CARD = "card"
    const val ROLE_DIALOG = "dialog"
    const val ROLE_INPUT = "input"
    const val ROLE_SIDEBAR = "sidebar"
    const val ROLE_PRIMARY_BUTTON = "primary_button"
    const val ROLE_OUTLINE_BUTTON = "outline_button"
    const val ROLE_OUTLINE_LIGHT_BUTTON = "outline_light_button"
    const val ROLE_SOFT_BUTTON = "soft_button"
    const val ROLE_POSITIVE_BUTTON = "positive_button"
    const val ROLE_DANGER_BUTTON = "danger_button"
    const val ROLE_NAV_ACTIVE = "nav_active"
    const val ROLE_NAV_IDLE = "nav_idle"
    const val ROLE_BADGE = "badge"
    const val ROLE_CHIP = "chip"

    private val ROLE_DRAWABLES: List<Pair<Int, String>> = listOf(
        R.drawable.bg_window_backdrop to ROLE_BACKDROP,
        R.drawable.bg_app_card to ROLE_CARD,
        R.drawable.bg_card to ROLE_CARD,
        R.drawable.bg_app_dialog to ROLE_DIALOG,
        R.drawable.bg_dialog to ROLE_DIALOG,
        R.drawable.bg_app_input to ROLE_INPUT,
        R.drawable.bg_input to ROLE_INPUT,
        R.drawable.bg_sidebar_panel to ROLE_SIDEBAR,
        R.drawable.bg_app_primary_button to ROLE_PRIMARY_BUTTON,
        R.drawable.bg_primary_button to ROLE_PRIMARY_BUTTON,
        R.drawable.bg_app_outline_button to ROLE_OUTLINE_BUTTON,
        R.drawable.bg_outline_button to ROLE_OUTLINE_BUTTON,
        R.drawable.bg_app_outline_button_light to ROLE_OUTLINE_LIGHT_BUTTON,
        R.drawable.bg_outline_button_light to ROLE_OUTLINE_LIGHT_BUTTON,
        R.drawable.bg_app_soft_button to ROLE_SOFT_BUTTON,
        R.drawable.bg_soft_button to ROLE_SOFT_BUTTON,
        R.drawable.bg_app_positive_button to ROLE_POSITIVE_BUTTON,
        R.drawable.bg_positive_button to ROLE_POSITIVE_BUTTON,
        R.drawable.bg_app_danger_button to ROLE_DANGER_BUTTON,
        R.drawable.bg_danger_button to ROLE_DANGER_BUTTON,
        R.drawable.bg_nav_item_active to ROLE_NAV_ACTIVE,
        R.drawable.bg_nav_item_idle to ROLE_NAV_IDLE,
        R.drawable.bg_app_badge_latest to ROLE_BADGE,
        R.drawable.bg_chip to ROLE_CHIP,
    )

    @JvmStatic
    fun applyToActivity(activity: Activity, tokens: AppThemeTokens = ThemeModeHelper.resolveAppTokens(activity)) {
        activity.window.setBackgroundDrawable(ColorDrawable(tokens.appBackground))
        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        applyToHierarchy(activity, content, tokens)
    }

    @JvmStatic
    fun applyToDialog(context: Context, root: View?, forReader: Boolean = false) {
        if (root == null) return
        val tokens = if (forReader) ThemeModeHelper.resolveReaderTokens(context) else ThemeModeHelper.resolveAppTokens(context)
        applyToHierarchy(context, root, tokens)
    }

    @JvmStatic
    fun applyToHierarchy(context: Context, root: View?, tokens: AppThemeTokens) {
        if (root == null) return
        val roleMap = buildDrawableRoleMap(context)
        applyRecursive(context, root, tokens, roleMap)
        root.setTag(R.id.tag_dynamic_applied_signature, tokens.signature)
    }

    @JvmStatic
    fun applyToHierarchyIfNeeded(context: Context, root: View?, tokens: AppThemeTokens) {
        if (root == null) return
        if (root.getTag(R.id.tag_dynamic_applied_signature) == tokens.signature) return
        applyToHierarchy(context, root, tokens)
    }

    @JvmStatic
    fun resolveTypefaceFamily(uiFontStyle: String): Typeface = when (uiFontStyle) {
        AppThemeConfig.FONT_SANS -> Typeface.SANS_SERIF
        AppThemeConfig.FONT_SERIF -> Typeface.SERIF
        AppThemeConfig.FONT_MONO -> Typeface.MONOSPACE
        else -> Typeface.DEFAULT
    }

    @JvmStatic
    fun createRoundedDrawable(
        fillColor: Int,
        strokeColor: Int,
        strokeWidthPx: Int,
        radiusPx: Float,
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(fillColor)
        cornerRadius = radiusPx
        if (strokeWidthPx > 0 && DynamicPaletteEngine.alpha(strokeColor) > 0) {
            setStroke(strokeWidthPx, strokeColor)
        }
    }

    @JvmStatic
    fun createBackdropDrawable(tokens: AppThemeTokens): Drawable = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(tokens.backdropTop, tokens.appBackground, tokens.backdropBottom),
    )

    @JvmStatic
    fun createSurfaceDrawable(context: Context, tokens: AppThemeTokens, role: String): Drawable {
        val density = context.resources.displayMetrics.density
        val strokePx = if (tokens.borderStrengthPercent <= 2) 0 else max(1, (density * 1f).roundToInt())
        return when (role) {
            ROLE_BACKDROP -> createBackdropDrawable(tokens)
            ROLE_CARD -> {
                val radiusPx = tokens.cardRadiusDp * density
                val base = createRoundedDrawable(tokens.cardFill, tokens.cardStroke, strokePx, radiusPx)
                if (tokens.surfaceStyle == AppThemeConfig.SURFACE_LIQUID) {
                    val sheen = GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(
                            DynamicPaletteEngine.withAlpha(0xFFFFFFFF.toInt(), if (tokens.isDark) 0.12f else 0.34f),
                            0x00FFFFFF,
                        ),
                    ).apply { cornerRadius = radiusPx }
                    LayerDrawable(arrayOf(base, sheen))
                } else {
                    base
                }
            }
            ROLE_DIALOG -> createRoundedDrawable(tokens.dialogFill, tokens.dialogStroke, strokePx, tokens.dialogRadiusDp * density)
            ROLE_INPUT -> createRoundedDrawable(tokens.inputFill, tokens.inputStroke, strokePx, tokens.inputRadiusDp * density)
            ROLE_SIDEBAR -> {
                val radiusPx = tokens.sidebarRadiusDp * density
                val base = createRoundedDrawable(tokens.sidebarFill, tokens.sidebarStroke, strokePx, radiusPx)
                if (tokens.surfaceStyle == AppThemeConfig.SURFACE_LIQUID) {
                    val sheen = GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(
                            DynamicPaletteEngine.withAlpha(0xFFFFFFFF.toInt(), if (tokens.isDark) 0.10f else 0.28f),
                            0x00FFFFFF,
                        ),
                    ).apply { cornerRadius = radiusPx }
                    LayerDrawable(arrayOf(base, sheen))
                } else {
                    base
                }
            }
            ROLE_PRIMARY_BUTTON -> createRoundedDrawable(tokens.primaryButtonFill, tokens.primaryButtonStroke, strokePx, tokens.buttonRadiusDp * density)
            ROLE_OUTLINE_BUTTON -> createRoundedDrawable(tokens.outlineButtonFill, tokens.outlineButtonStroke, strokePx, tokens.buttonRadiusDp * density)
            ROLE_OUTLINE_LIGHT_BUTTON -> createRoundedDrawable(tokens.outlineLightFill, tokens.outlineLightStroke, strokePx, tokens.buttonRadiusDp * density)
            ROLE_SOFT_BUTTON -> createRoundedDrawable(tokens.softButtonFill, tokens.softButtonStroke, strokePx, tokens.buttonRadiusDp * density)
            ROLE_POSITIVE_BUTTON -> createRoundedDrawable(tokens.positive, tokens.positive, 0, tokens.buttonRadiusDp * density)
            ROLE_DANGER_BUTTON -> createRoundedDrawable(tokens.danger, tokens.danger, 0, tokens.buttonRadiusDp * density)
            ROLE_NAV_ACTIVE -> {
                val bg = createRoundedDrawable(tokens.navActiveBg, tokens.border, strokePx, tokens.navItemRadiusDp * density)
                val bar = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(tokens.primary)
                    cornerRadius = density * 2f
                    setSize((density * 3f).roundToInt(), (density * 18f).roundToInt())
                }
                LayerDrawable(arrayOf(bg, bar)).apply {
                    setLayerGravity(1, android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL)
                    setLayerInset(1, (density * 4f).roundToInt(), 0, 0, 0)
                }
            }
            ROLE_NAV_IDLE -> ColorDrawable(tokens.navIdleBg)
            ROLE_BADGE -> createRoundedDrawable(
                tokens.badgeFill,
                tokens.badgeStroke,
                strokePx,
                if (tokens.buttonRadiusDp == 0) 0f else 999f * density,
            )
            ROLE_CHIP -> createRoundedDrawable(
                tokens.softButtonFill,
                tokens.softButtonStroke,
                strokePx,
                if (tokens.buttonRadiusDp == 0) 0f else minOf(tokens.buttonRadiusDp, 6) * density,
            )
            else -> createRoundedDrawable(tokens.cardFill, tokens.cardStroke, strokePx, tokens.cardRadiusDp * density)
        }
    }

    @JvmStatic
    fun styleActionButton(context: Context, button: Button?, role: String, tokens: AppThemeTokens = ThemeModeHelper.resolveAppTokens(context)) {
        if (button == null) return
        button.setTag(R.id.tag_dynamic_surface_role, role)
        button.background = createSurfaceDrawable(context, tokens, role)
        val textColor = when (role) {
            ROLE_PRIMARY_BUTTON -> tokens.buttonPrimaryText
            ROLE_POSITIVE_BUTTON -> tokens.buttonPositiveText
            ROLE_DANGER_BUTTON -> tokens.buttonDangerText
            ROLE_SOFT_BUTTON -> tokens.buttonSecondaryText
            else -> tokens.buttonOutlineText
        }
        button.setTextColor(textColor)
        applyElevationIfApplicable(context, button, role, tokens)
        HomeControls.bind(context, button, role, tokens)
    }

    private fun applyRecursive(
        context: Context,
        view: View,
        tokens: AppThemeTokens,
        roleMap: Map<Drawable.ConstantState, String>,
    ) {
        val role = resolveViewRole(view, roleMap)
        if (role != null) {
            view.setTag(R.id.tag_dynamic_surface_role, role)
            val padLeft = view.paddingLeft
            val padTop = view.paddingTop
            val padRight = view.paddingRight
            val padBottom = view.paddingBottom
            view.background = createSurfaceDrawable(context, tokens, role)
            if (view !is Spinner) {
                view.setPadding(padLeft, padTop, padRight, padBottom)
            }
            applyElevationIfApplicable(context, view, role, tokens)
        }

        when (view) {
            is Spinner -> (view.adapter as? DropdownAdapter)?.applyTheme(tokens)
            is SwitchCompat -> applySwitchCompatTint(view, tokens)
            is Switch -> applySwitchTint(view, tokens)
            is SeekBar -> applySeekBarTint(view, tokens)
            is ProgressBar -> view.indeterminateTintList = ColorStateList.valueOf(tokens.primary)
            is CompoundButton -> {
                val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
                val colors = intArrayOf(tokens.primary, tokens.textMuted)
                view.buttonTintList = ColorStateList(states, colors)
            }
        }

        if (view is TextView) {
            applyFontStyle(view, tokens)
            applyRoleTextColor(view, role, tokens)
        }

        HomeControls.bind(context, view, role, tokens)
        if (view is ViewGroup && view !is Spinner) {
            for (index in 0 until view.childCount) {
                applyRecursive(context, view.getChildAt(index), tokens, roleMap)
            }
        }
    }

    private fun applyRoleTextColor(view: TextView, role: String?, tokens: AppThemeTokens) {
        if (view is EditText) {
            view.setTextColor(tokens.textPrimary)
            view.setHintTextColor(tokens.textMuted)
            return
        }
        when (role) {
            ROLE_PRIMARY_BUTTON -> view.setTextColor(tokens.buttonPrimaryText)
            ROLE_POSITIVE_BUTTON -> view.setTextColor(tokens.buttonPositiveText)
            ROLE_DANGER_BUTTON -> view.setTextColor(tokens.buttonDangerText)
            ROLE_SOFT_BUTTON -> view.setTextColor(tokens.buttonSecondaryText)
            ROLE_OUTLINE_BUTTON, ROLE_OUTLINE_LIGHT_BUTTON -> view.setTextColor(tokens.buttonOutlineText)
            ROLE_BADGE -> view.setTextColor(tokens.badgeText)
            ROLE_CHIP -> view.setTextColor(tokens.buttonSecondaryText)
        }
    }

    private fun applyFontStyle(view: TextView, tokens: AppThemeTokens) {
        if (tokens.classicPaletteLocked && tokens.uiFontStyle == AppThemeConfig.FONT_SYSTEM) return
        val savedStyle = view.getTag(R.id.tag_dynamic_original_typeface_style) as? Int
            ?: (view.typeface?.style ?: Typeface.NORMAL).also {
                view.setTag(R.id.tag_dynamic_original_typeface_style, it)
            }
        val family = resolveTypefaceFamily(tokens.uiFontStyle)
        if (view.typeface == null || view.typeface != Typeface.create(family, savedStyle)) {
            view.setTypeface(family, savedStyle)
        }
    }

    private fun applySeekBarTint(seekBar: SeekBar, tokens: AppThemeTokens) {
        val primaryList = ColorStateList.valueOf(tokens.primary)
        val trackColor = DynamicPaletteEngine.withAlpha(tokens.textMuted, if (tokens.isDark) 0.35f else 0.28f)
        seekBar.progressTintList = primaryList
        seekBar.thumbTintList = primaryList
        seekBar.progressBackgroundTintList = ColorStateList.valueOf(trackColor)
    }

    private fun applySwitchCompatTint(switch: SwitchCompat, tokens: AppThemeTokens) {
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val thumbColors = intArrayOf(tokens.textOnPrimary, if (tokens.isDark) tokens.textSecondary else 0xFFFFFFFF.toInt())
        val trackColors = intArrayOf(tokens.primary, DynamicPaletteEngine.withAlpha(tokens.textMuted, 0.32f))
        switch.thumbTintList = ColorStateList(states, thumbColors)
        switch.trackTintList = ColorStateList(states, trackColors)
    }

    private fun applySwitchTint(switch: Switch, tokens: AppThemeTokens) {
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val thumbColors = intArrayOf(tokens.textOnPrimary, if (tokens.isDark) tokens.textSecondary else 0xFFFFFFFF.toInt())
        val trackColors = intArrayOf(tokens.primary, DynamicPaletteEngine.withAlpha(tokens.textMuted, 0.32f))
        switch.thumbTintList = ColorStateList(states, thumbColors)
        switch.trackTintList = ColorStateList(states, trackColors)
    }

    private fun applyElevationIfApplicable(context: Context, view: View, role: String, tokens: AppThemeTokens) {
        val density = context.resources.displayMetrics.density
        val scale = (tokens.elevationPercent / 100f).coerceIn(0f, 1f)
        when (role) {
            ROLE_CARD -> view.elevation = if (tokens.isPureBlack || tokens.surfaceStyle == AppThemeConfig.SURFACE_OUTLINED) 0f else density * 4f * scale
            ROLE_DIALOG -> view.elevation = density * 12f * max(0.3f, scale)
            ROLE_PRIMARY_BUTTON -> view.elevation = density * 2f * scale
        }
    }

    private fun resolveViewRole(view: View, roleMap: Map<Drawable.ConstantState, String>): String? {
        // A cover can be any colour. Resolve badge backgrounds and ink together,
        // even when a themed drawable has a different ConstantState.
        if (view.id == R.id.text_pin) return ROLE_BADGE
        if (view.id == R.id.text_type) return ROLE_OUTLINE_BUTTON
        val tagged = view.getTag(R.id.tag_dynamic_surface_role) as? String
        if (tagged != null) return tagged
        val background = view.background ?: return null
        val state = background.constantState ?: return null
        return roleMap[state]
    }

    private fun buildDrawableRoleMap(context: Context): Map<Drawable.ConstantState, String> {
        val map = HashMap<Drawable.ConstantState, String>(ROLE_DRAWABLES.size)
        for ((resId, role) in ROLE_DRAWABLES) {
            val state = AppCompatResources.getDrawable(context, resId)?.constantState ?: continue
            map[state] = role
        }
        return map
    }
}
