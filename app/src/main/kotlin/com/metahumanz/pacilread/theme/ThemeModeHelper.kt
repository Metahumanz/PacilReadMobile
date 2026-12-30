package com.metahumanz.pacilread.theme

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.util.TypedValue
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import androidx.annotation.ColorRes
import androidx.annotation.StyleRes
import androidx.core.content.ContextCompat
import com.metahumanz.pacilread.R
import com.metahumanz.pacilread.storage.SettingsStore

object ThemeModeHelper {
    const val MODE_SYSTEM = "system"
    const val MODE_LIGHT = "light"
    const val MODE_DARK = "dark"
    const val MODE_FOLLOW_APP = "follow_app"
    const val LIGHT_STYLE_YAOBAI = "yaobai"
    const val LIGHT_STYLE_YUNBAI = "yunbai"
    const val DARK_STYLE_YEMU = "yemu"
    const val DARK_STYLE_JIYE = "jiye"
    private const val PREFS_NAME = "pacil_read_settings"
    private const val KEY_APP_THEME_MODE = "app_theme_mode"
    private const val KEY_READER_UI_THEME_MODE = "reader_ui_theme_mode"
    private const val KEY_APP_LIGHT_STYLE_VARIANT = "app_light_style_variant"
    private const val KEY_APP_DARK_STYLE_VARIANT = "app_dark_style_variant"
    private const val KEY_APP_THEME_CONFIG_JSON = "app_theme_config_json"
    private const val KEY_GLASS_OPACITY_PERCENT = "glass_opacity_percent"
    private const val KEY_HOME_BOTTOM_NAV_STYLE = "home_bottom_nav_style"

    // Include the legacy choices: an upgrade can scroll through hundreds of book bindings
    // before the first edit creates a JSON theme. A night change must invalidate both paths.
    private data class ThemeInput(
        val json: String?,
        val mode: String?,
        val readerMode: String?,
        val light: String?,
        val dark: String?,
        val opacity: Int,
        val labels: String?,
        val systemDark: Boolean,
    )

    private data class ParsedTheme(val input: ThemeInput, val config: AppThemeConfig)

    @Volatile
    private var parsedTheme: ParsedTheme? = null

    @Volatile
    private var cachedAppTokens: AppThemeTokens? = null

    @Volatile
    private var cachedReaderTokens: AppThemeTokens? = null

    @JvmStatic
    fun invalidateCache() {
        parsedTheme = null
        cachedAppTokens = null
        cachedReaderTokens = null
    }

    @JvmStatic
    fun getAppThemeConfig(context: Context?): AppThemeConfig {
        if (context == null) return AppThemeConfig.presetYunbai()
        val prefs = preferences(context)
        val input = ThemeInput(
            prefs.getString(KEY_APP_THEME_CONFIG_JSON, null),
            prefs.getString(KEY_APP_THEME_MODE, MODE_SYSTEM),
            prefs.getString(KEY_READER_UI_THEME_MODE, MODE_FOLLOW_APP),
            prefs.getString(KEY_APP_LIGHT_STYLE_VARIANT, LIGHT_STYLE_YUNBAI),
            prefs.getString(KEY_APP_DARK_STYLE_VARIANT, DARK_STYLE_YEMU),
            prefs.getInt(KEY_GLASS_OPACITY_PERCENT, 82),
            prefs.getString(KEY_HOME_BOTTOM_NAV_STYLE, AppThemeConfig.NAV_LABEL_ICONS),
            isSystemDark(context),
        )
        parsedTheme?.let { if (it.input == input) return it.config }
        val raw = AppThemeConfig.fromJsonString(input.json) ?: AppThemeConfig.migrateFromLegacy(
            input.mode, input.readerMode, input.light, input.dark, input.opacity, input.labels,
        )
        val dark = raw.themeMode == MODE_DARK || (raw.themeMode == MODE_SYSTEM && input.systemDark)
        val resolved = raw.forAppearance(dark, input.light, input.dark)
        parsedTheme = ParsedTheme(input, resolved)
        return resolved
    }

    @JvmStatic
    fun resolveSystemDynamicSeedColor(context: Context?): Int? {
        if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return try {
            ContextCompat.getColor(context.applicationContext, android.R.color.system_accent1_500)
        } catch (_: Exception) {
            null
        }
    }

    @JvmStatic
    fun resolveAppTokens(context: Context?): AppThemeTokens {
        val config = getAppThemeConfig(context)
        val isDark = config.themeMode == MODE_DARK || (config.themeMode == MODE_SYSTEM && isSystemDark(context))
        val dynamicSeed = if (config.useDynamicColor) resolveSystemDynamicSeedColor(context) else null
        val signature = config.signatureKey(isDark, dynamicSeed)
        val cached = cachedAppTokens
        if (cached != null && cached.signature == signature) return cached
        return DynamicPaletteEngine.resolveTokens(config, isDark, dynamicSeed).also {
            cachedAppTokens = it
        }
    }

    @JvmStatic
    fun resolveReaderTokens(context: Context?): AppThemeTokens {
        val isDark = getResolvedReaderBucket(context) == MODE_DARK
        val raw = getAppThemeConfig(context)
        val config = if (context == null || raw.readerUiThemeMode == MODE_FOLLOW_APP) raw
        else raw.forAppearance(isDark, getAppLightStyleVariant(context), getAppDarkStyleVariant(context))
        val dynamicSeed = if (config.useDynamicColor) resolveSystemDynamicSeedColor(context) else null
        val signature = config.signatureKey(isDark, dynamicSeed)
        val cached = cachedReaderTokens
        if (cached != null && cached.signature == signature) return cached
        return DynamicPaletteEngine.resolveTokens(config, isDark, dynamicSeed).also {
            cachedReaderTokens = it
        }
    }

    @JvmStatic
    fun getAppThemeSignature(context: Context?): String = resolveAppTokens(context).signature

    @JvmStatic
    fun getReaderThemeSignature(context: Context?): String = resolveReaderTokens(context).signature

    @JvmStatic fun wrapForApp(base: Context): Context = wrap(base, getResolvedAppBucket(base), applyFontScale = true)
    @JvmStatic fun wrapForReader(base: Context): Context = wrap(base, getResolvedReaderBucket(base), applyFontScale = false)

    @JvmStatic fun getAppThemeMode(context: Context?): String = getAppThemeConfig(context).themeMode
    @JvmStatic fun getReaderUiThemeMode(context: Context?): String = getAppThemeConfig(context).readerUiThemeMode

    @JvmStatic fun getAppLightStyleVariant(context: Context?): String =
        SettingsStore.normalizeAppLightStyleVariant(preferences(context).getString(KEY_APP_LIGHT_STYLE_VARIANT, LIGHT_STYLE_YUNBAI))
    @JvmStatic fun getAppDarkStyleVariant(context: Context?): String =
        SettingsStore.normalizeAppDarkStyleVariant(preferences(context).getString(KEY_APP_DARK_STYLE_VARIANT, DARK_STYLE_YEMU))

    @JvmStatic
    fun getResolvedAppBucket(context: Context?): String {
        val mode = getAppThemeMode(context)
        return if (mode == MODE_LIGHT || mode == MODE_DARK) mode else if (isSystemDark(context)) MODE_DARK else MODE_LIGHT
    }

    @JvmStatic
    fun getResolvedReaderBucket(context: Context?): String = when (val mode = getReaderUiThemeMode(context)) {
        MODE_FOLLOW_APP -> getResolvedAppBucket(context)
        MODE_SYSTEM -> if (isSystemDark(context)) MODE_DARK else MODE_LIGHT
        else -> if (mode == MODE_DARK) MODE_DARK else MODE_LIGHT
    }

    @JvmStatic fun getResolvedReaderThemeMode(context: Context?): String = getResolvedReaderBucket(context)

    @JvmStatic fun getResolvedAppStyleVariant(context: Context?): String {
        val config = getAppThemeConfig(context)
        return if (config.basePresetId != AppThemeConfig.PRESET_CUSTOM) config.basePresetId
        else if (getResolvedAppBucket(context) == MODE_DARK) DARK_STYLE_YEMU else LIGHT_STYLE_YUNBAI
    }

    @JvmStatic fun getResolvedReaderStyleVariant(context: Context?): String =
        if (getResolvedReaderBucket(context) == MODE_DARK) getAppDarkStyleVariant(context) else getAppLightStyleVariant(context)

    @StyleRes @JvmStatic fun resolveAppThemeResId(context: Context?): Int =
        resolveThemeResId(getResolvedAppBucket(context), getResolvedAppStyleVariant(context))
    @StyleRes @JvmStatic fun resolveReaderThemeResId(context: Context?): Int =
        resolveReaderThemeResId(getResolvedReaderBucket(context), getResolvedReaderStyleVariant(context))
    @JvmStatic fun getResolvedAppAppearanceLabel(context: Context?): String =
        getAppearanceLabel(getResolvedAppBucket(context), getResolvedAppStyleVariant(context))
    @JvmStatic fun getResolvedReaderAppearanceLabel(context: Context?): String =
        getAppearanceLabel(getResolvedReaderBucket(context), getResolvedReaderStyleVariant(context))
    @JvmStatic fun getBucketLabel(bucket: String?): String = if (bucket == MODE_DARK) "深色" else "浅色"
    @JvmStatic fun getStyleLabel(styleVariant: String?): String = AppThemeConfig.presetDisplayName(styleVariant)
    @JvmStatic fun getAppearanceLabel(bucket: String?, styleVariant: String?): String =
        "${getBucketLabel(bucket)}·${getStyleLabel(styleVariant)}"

    @JvmStatic
    fun isDark(resources: Resources): Boolean =
        resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    @JvmStatic
    fun isSystemDark(context: Context?): Boolean = isDark(context?.applicationContext?.resources ?: Resources.getSystem())

    @ColorInt
    @JvmStatic
    fun resolveColor(context: Context?, @ColorRes colorResId: Int): Int {
        if (context == null) return 0
        val tokens = resolveTokensForContext(context)
        val mapped = resolveTokenColorForRes(tokens, colorResId)
        if (mapped != null) return mapped
        val value = TypedValue()
        context.resources.getValue(colorResId, value, true)
        if (isInlineColor(value)) return value.data
        if (value.type == TypedValue.TYPE_ATTRIBUTE) return resolveThemeAttrColor(context, value.data)
        return ContextCompat.getColor(context, if (value.resourceId != 0) value.resourceId else colorResId)
    }

    @ColorInt
    @JvmStatic
    fun resolveThemeAttrColor(context: Context, @AttrRes attrResId: Int): Int {
        val tokens = resolveTokensForContext(context)
        val mapped = resolveTokenColorForAttr(tokens, attrResId)
        if (mapped != null) return mapped
        val value = TypedValue()
        if (!context.theme.resolveAttribute(attrResId, value, true)) return 0
        if (isInlineColor(value)) return value.data
        return if (value.resourceId != 0) ContextCompat.getColor(context, value.resourceId) else 0
    }

    private fun resolveTokensForContext(context: Context): AppThemeTokens =
        if (context is ThemedReaderActivity) resolveReaderTokens(context) else resolveAppTokens(context)

    private fun resolveTokenColorForRes(tokens: AppThemeTokens, @ColorRes colorResId: Int): Int? = when (colorResId) {
        R.color.surface, R.color.app_surface -> tokens.appSurface
        R.color.surface_variant, R.color.app_surface_secondary -> tokens.appSurfaceSecondary
        R.color.surface_raised, R.color.app_surface_raised -> tokens.appSurfaceRaised
        R.color.primary, R.color.app_primary -> tokens.primary
        R.color.primary_variant, R.color.app_primary_variant, R.color.app_primary_hover -> tokens.primaryVariant
        R.color.accent -> tokens.primary
        R.color.accent_soft, R.color.app_primary_tint -> tokens.primaryTint
        R.color.on_surface, R.color.app_text_primary -> tokens.textPrimary
        R.color.on_surface_muted, R.color.app_text_secondary -> tokens.textSecondary
        R.color.app_text_muted -> tokens.textMuted
        R.color.app_text_on_primary, R.color.app_button_primary_text -> tokens.buttonPrimaryText
        R.color.app_button_outline_text -> tokens.buttonOutlineText
        R.color.app_button_secondary_text -> tokens.buttonSecondaryText
        R.color.app_button_positive_text -> tokens.buttonPositiveText
        R.color.app_button_danger_text -> tokens.buttonDangerText
        R.color.card -> tokens.cardFill
        R.color.divider, R.color.app_border -> tokens.border
        R.color.app_border_strong -> tokens.borderStrong
        R.color.app_background -> tokens.appBackground
        R.color.backdrop_top, R.color.app_backdrop_top -> tokens.backdropTop
        R.color.backdrop_bottom, R.color.app_backdrop_bottom -> tokens.backdropBottom
        R.color.glass_fill, R.color.app_glass_fill -> tokens.glassFill
        R.color.glass_fill_strong, R.color.app_glass_fill_strong -> tokens.glassFillStrong
        R.color.glass_stroke, R.color.app_glass_stroke -> tokens.glassStroke
        R.color.app_nav_text_active -> tokens.navTextActive
        R.color.app_nav_text_idle -> tokens.navTextIdle
        R.color.app_nav_active_bg -> tokens.navActiveBg
        R.color.app_nav_idle_bg -> tokens.navIdleBg
        R.color.app_scrim -> tokens.scrim
        R.color.app_badge_fill -> tokens.badgeFill
        R.color.app_badge_stroke -> tokens.badgeStroke
        R.color.app_badge_text -> tokens.badgeText
        R.color.positive, R.color.app_positive -> tokens.positive
        R.color.danger, R.color.app_danger -> tokens.danger
        R.color.reader_menu_text -> tokens.readerMenuText
        R.color.reader_menu_text_muted -> tokens.readerMenuTextMuted
        R.color.reader_menu_button_text -> tokens.readerMenuButtonText
        R.color.reader_menu_button_active_text -> tokens.readerMenuButtonActiveText
        else -> null
    }

    private fun resolveTokenColorForAttr(tokens: AppThemeTokens, @AttrRes attrResId: Int): Int? = when (attrResId) {
        R.attr.themeColorAppBackground -> tokens.appBackground
        R.attr.themeColorAppSurface, R.attr.themeColorSurface -> tokens.appSurface
        R.attr.themeColorAppSurfaceSecondary, R.attr.themeColorSurfaceVariant -> tokens.appSurfaceSecondary
        R.attr.themeColorAppSurfaceRaised, R.attr.themeColorSurfaceRaised -> tokens.appSurfaceRaised
        R.attr.themeColorAppBackdropTop, R.attr.themeColorBackdropTop -> tokens.backdropTop
        R.attr.themeColorAppBackdropBottom, R.attr.themeColorBackdropBottom -> tokens.backdropBottom
        R.attr.themeColorAppTextPrimary, R.attr.themeColorOnSurface -> tokens.textPrimary
        R.attr.themeColorAppTextSecondary, R.attr.themeColorOnSurfaceMuted -> tokens.textSecondary
        R.attr.themeColorAppTextMuted -> tokens.textMuted
        R.attr.themeColorAppTextOnPrimary, R.attr.themeColorAppButtonPrimaryText -> tokens.buttonPrimaryText
        R.attr.themeColorAppPrimary, R.attr.themeColorPrimary, R.attr.themeColorAccent -> tokens.primary
        R.attr.themeColorAppPrimaryVariant, R.attr.themeColorPrimaryVariant, R.attr.themeColorAppPrimaryHover -> tokens.primaryVariant
        R.attr.themeColorAppPrimaryTint, R.attr.themeColorAccentSoft -> tokens.primaryTint
        R.attr.themeColorAppBorder, R.attr.themeColorDivider -> tokens.border
        R.attr.themeColorAppBorderStrong -> tokens.borderStrong
        R.attr.themeColorAppGlassFill, R.attr.themeColorGlassFill -> tokens.glassFill
        R.attr.themeColorAppGlassFillStrong, R.attr.themeColorGlassFillStrong -> tokens.glassFillStrong
        R.attr.themeColorAppGlassStroke, R.attr.themeColorGlassStroke -> tokens.glassStroke
        R.attr.themeColorAppPrimaryButtonFill -> tokens.primaryButtonFill
        R.attr.themeColorAppPrimaryButtonStroke -> tokens.primaryButtonStroke
        R.attr.themeColorAppOutlineButtonFill -> tokens.outlineButtonFill
        R.attr.themeColorAppOutlineButtonStroke -> tokens.outlineButtonStroke
        R.attr.themeColorAppSoftButtonFill -> tokens.softButtonFill
        R.attr.themeColorAppSoftButtonStroke -> tokens.softButtonStroke
        R.attr.themeColorAppCardFill, R.attr.themeColorCard -> tokens.cardFill
        R.attr.themeColorAppCardStroke -> tokens.cardStroke
        R.attr.themeColorAppDialogFill -> tokens.dialogFill
        R.attr.themeColorAppDialogStroke -> tokens.dialogStroke
        R.attr.themeColorAppInputFill -> tokens.inputFill
        R.attr.themeColorAppInputStroke -> tokens.inputStroke
        R.attr.themeColorAppSidebarFill -> tokens.sidebarFill
        R.attr.themeColorAppSidebarStroke -> tokens.sidebarStroke
        R.attr.themeColorAppNavTextActive -> tokens.navTextActive
        R.attr.themeColorAppNavTextIdle -> tokens.navTextIdle
        R.attr.themeColorAppNavActiveBg -> tokens.navActiveBg
        R.attr.themeColorAppNavIdleBg -> tokens.navIdleBg
        R.attr.themeColorAppScrim -> tokens.scrim
        R.attr.themeColorAppBadgeFill -> tokens.badgeFill
        R.attr.themeColorAppBadgeStroke -> tokens.badgeStroke
        R.attr.themeColorAppBadgeText -> tokens.badgeText
        R.attr.themeColorAppPositive, R.attr.themeColorPositive -> tokens.positive
        R.attr.themeColorAppDanger, R.attr.themeColorDanger -> tokens.danger
        R.attr.themeColorReaderMenuText -> tokens.readerMenuText
        R.attr.themeColorReaderMenuTextMuted -> tokens.readerMenuTextMuted
        R.attr.themeColorReaderMenuButtonText -> tokens.readerMenuButtonText
        R.attr.themeColorReaderMenuButtonActiveText -> tokens.readerMenuButtonActiveText
        R.attr.themeColorReaderMenuButtonActiveFill -> tokens.readerMenuButtonActiveFill
        R.attr.themeColorReaderMenuButtonActiveStroke -> tokens.readerMenuButtonActiveStroke
        R.attr.themeColorBookCoverStart -> tokens.bookCoverStart
        R.attr.themeColorBookCoverEnd -> tokens.bookCoverEnd
        else -> null
    }

    private fun wrap(base: Context, bucket: String, applyFontScale: Boolean): Context {
        val configuration = Configuration(base.resources.configuration)
        configuration.uiMode = configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or
            if (bucket == MODE_DARK) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        if (applyFontScale) {
            val cfg = getAppThemeConfig(base)
            if (cfg.fontScaleEnabled) {
                configuration.fontScale = cfg.fontScale.coerceIn(0.85f, 1.30f)
            }
        }
        return base.createConfigurationContext(configuration)
    }

    @StyleRes
    private fun resolveThemeResId(bucket: String, styleVariant: String): Int = if (bucket == MODE_DARK) {
        if (styleVariant == DARK_STYLE_JIYE) R.style.PacilReadTheme_Jiye else R.style.PacilReadTheme_Yemu
    } else {
        if (styleVariant == LIGHT_STYLE_YAOBAI) R.style.PacilReadTheme_Yaobai else R.style.PacilReadTheme_Yunbai
    }

    @StyleRes
    private fun resolveReaderThemeResId(bucket: String, styleVariant: String): Int = if (bucket == MODE_DARK) {
        if (styleVariant == DARK_STYLE_JIYE) R.style.PacilReadTheme_ReaderJiye else R.style.PacilReadTheme_ReaderYemu
    } else {
        if (styleVariant == LIGHT_STYLE_YAOBAI) R.style.PacilReadTheme_ReaderYaobai else R.style.PacilReadTheme_ReaderYunbai
    }

    private fun preferences(context: Context?): SharedPreferences =
        requireNotNull(context).applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private fun isInlineColor(value: TypedValue): Boolean =
        value.type >= TypedValue.TYPE_FIRST_COLOR_INT && value.type <= TypedValue.TYPE_LAST_COLOR_INT
}
