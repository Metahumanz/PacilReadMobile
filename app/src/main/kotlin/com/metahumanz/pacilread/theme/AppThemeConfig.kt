package com.metahumanz.pacilread.theme

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 对标 FlClash `ThemeProps` 的高自由度应用主题配置模型。
 * 同时保持与 PacilRead 旧版静态预设及历史 JSON 字段的完全向后兼容。
 */
data class AppThemeConfig(
    val basePresetId: String = PRESET_YUNBAI,
    val classicPaletteLocked: Boolean = false,
    val themeMode: String = MODE_SYSTEM,
    val readerUiThemeMode: String = READER_MODE_FOLLOW_APP,
    val pureBlack: Boolean = false,
    val useDynamicColor: Boolean = false,
    val primarySeedColor: Int = DEFAULT_PRIMARY_SEED,
    val schemeVariant: String = SCHEME_VIBRANT,
    val surfaceStyle: String = SURFACE_FILLED,
    val cornerPreset: String = CORNER_ROUNDED,
    val cardRadiusDp: Int = 20,
    val buttonRadiusDp: Int = 12,
    val dialogRadiusDp: Int = 24,
    val inputRadiusDp: Int = 16,
    val borderStrengthPercent: Int = 50,
    val elevationPercent: Int = 45,
    val glassOpacityPercent: Int = 82,
    val fontScaleEnabled: Boolean = false,
    val fontScale: Float = 1.0f,
    val uiFontStyle: String = FONT_SYSTEM,
    val floatingNavBar: Boolean = true,
    val liquidGlassMode: String = LIQUID_STANDARD,
    val liquidGlassNavEnabled: Boolean = true,
    val liquidGlassBlurEnabled: Boolean = true,
    val liquidGlassNavLabelMode: String = NAV_LABEL_BOTH,
    val liquidGlassTintStrength: Int = 28,
    val customSwatches: List<Int> = emptyList(),
    val appPopupStyle: String = POPUP_AUTO,
    val appPopupMaterial: String = MATERIAL_FOLLOW,
    val readerPopupStyle: String = POPUP_AUTO,
    val readerMaterialStyle: String = MATERIAL_FOLLOW,
    val readerGlassOpacityPercent: Int = 82,
) {
    // Keep the floating preferences when switching temporarily to the classic dock.
    val effectiveNavLabelMode: String
        get() = if (!floatingNavBar && liquidGlassNavLabelMode == NAV_LABEL_BOTH) NAV_LABEL_ICONS else liquidGlassNavLabelMode

    val isLiquidGlassActiveOnNav: Boolean
        get() = floatingNavBar && liquidGlassMode != LIQUID_NONE

    /** A classic preset only describes one appearance. Keep explicit customizations across night changes. */
    internal fun forAppearance(dark: Boolean, lightChoice: String?, darkChoice: String?): AppThemeConfig {
        if (!classicPaletteLocked || useDynamicColor || basePresetId == PRESET_CUSTOM) return this
        val darkPreset = basePresetId == PRESET_JIYE || basePresetId == PRESET_YEMU
        if (darkPreset == dark) return this
        val target = if (dark) {
            if (darkChoice == PRESET_JIYE) presetJiye() else presetYemu()
        } else {
            if (lightChoice == PRESET_YAOBAI) presetYaobai() else presetYunbai()
        }
        val source = presetForId(basePresetId)
        val customCorners = cornerPreset != source.cornerPreset || cardRadiusDp != source.cardRadiusDp ||
            buttonRadiusDp != source.buttonRadiusDp || inputRadiusDp != source.inputRadiusDp ||
            dialogRadiusDp != source.dialogRadiusDp
        return copy(
            basePresetId = target.basePresetId,
            primarySeedColor = target.primarySeedColor,
            schemeVariant = target.schemeVariant,
            surfaceStyle = if (surfaceStyle == source.surfaceStyle) target.surfaceStyle else surfaceStyle,
            uiFontStyle = if (uiFontStyle == source.uiFontStyle) target.uiFontStyle else uiFontStyle,
            cornerPreset = if (customCorners) cornerPreset else target.cornerPreset,
            cardRadiusDp = if (customCorners) cardRadiusDp else target.cardRadiusDp,
            buttonRadiusDp = if (customCorners) buttonRadiusDp else target.buttonRadiusDp,
            inputRadiusDp = if (customCorners) inputRadiusDp else target.inputRadiusDp,
            dialogRadiusDp = if (customCorners) dialogRadiusDp else target.dialogRadiusDp,
            borderStrengthPercent = if (borderStrengthPercent == source.borderStrengthPercent)
                target.borderStrengthPercent else borderStrengthPercent,
            elevationPercent = if (elevationPercent == source.elevationPercent) target.elevationPercent else elevationPercent,
        )
    }

    /**
     * 规范化全部数值范围与枚举取值，并保持新旧导航字段同步。
     */
    fun normalized(): AppThemeConfig {
        val safePreset = normalizePresetId(basePresetId)
        val safeCorner = normalizeCornerPreset(cornerPreset)
        val safeLiquidMode = normalizeLiquidGlassMode(liquidGlassMode)
        val safeCardRadius = cardRadiusDp.coerceIn(0, 32)
        val safeButtonRadius = buttonRadiusDp.coerceIn(0, 28)
        val safeDialogRadius = dialogRadiusDp.coerceIn(0, 32)
        val safeInputRadius = inputRadiusDp.coerceIn(0, 24)
        val safeSwatches = customSwatches
            .map { it or 0xFF000000.toInt() }
            .distinct()
            .take(MAX_CUSTOM_SWATCHES)
        val safeFontScale = (max(0.85f, min(1.30f, fontScale)) * 100f).roundToInt() / 100f
        return copy(
            basePresetId = safePreset,
            themeMode = normalizeThemeMode(themeMode),
            readerUiThemeMode = normalizeReaderUiThemeMode(readerUiThemeMode),
            primarySeedColor = primarySeedColor or 0xFF000000.toInt(),
            schemeVariant = normalizeSchemeVariant(schemeVariant),
            surfaceStyle = normalizeSurfaceStyle(surfaceStyle),
            cornerPreset = safeCorner,
            cardRadiusDp = safeCardRadius,
            buttonRadiusDp = safeButtonRadius,
            dialogRadiusDp = safeDialogRadius,
            inputRadiusDp = safeInputRadius,
            borderStrengthPercent = borderStrengthPercent.coerceIn(0, 100),
            elevationPercent = elevationPercent.coerceIn(0, 100),
            glassOpacityPercent = glassOpacityPercent.coerceIn(20, 100),
            fontScale = safeFontScale,
            uiFontStyle = normalizeFontStyle(uiFontStyle),
            liquidGlassMode = safeLiquidMode,
            liquidGlassNavEnabled = floatingNavBar && safeLiquidMode != LIQUID_NONE,
            liquidGlassBlurEnabled = floatingNavBar && safeLiquidMode == LIQUID_ULTRA,
            liquidGlassNavLabelMode = normalizeNavLabelMode(liquidGlassNavLabelMode),
            liquidGlassTintStrength = liquidGlassTintStrength.coerceIn(0, 100),
            customSwatches = safeSwatches,
            appPopupStyle = normalizePopupStyle(appPopupStyle),
            appPopupMaterial = normalizeMaterialStyle(appPopupMaterial),
            readerPopupStyle = normalizePopupStyle(readerPopupStyle),
            readerMaterialStyle = normalizeMaterialStyle(readerMaterialStyle),
            readerGlassOpacityPercent = readerGlassOpacityPercent.coerceIn(20, 100),
        )
    }

    /**
     * 切换内置经典预设（云白 / 曜白 / 夜幕 / 极夜），精确还原原 themes.xml 质感，
     * 并保留用户的导航偏好、字体缩放与自定义常用色板。
     */
    fun applyBuiltInPreset(presetId: String): AppThemeConfig {
        val template = presetForId(presetId)
        return template.copy(
            classicPaletteLocked = true,
            themeMode = themeMode,
            readerUiThemeMode = readerUiThemeMode,
            fontScaleEnabled = fontScaleEnabled,
            fontScale = fontScale,
            floatingNavBar = floatingNavBar,
            liquidGlassMode = liquidGlassMode,
            liquidGlassNavLabelMode = liquidGlassNavLabelMode,
            liquidGlassTintStrength = liquidGlassTintStrength,
            customSwatches = customSwatches,
            appPopupStyle = appPopupStyle,
            appPopupMaterial = appPopupMaterial,
            readerPopupStyle = readerPopupStyle,
            readerMaterialStyle = readerMaterialStyle,
            readerGlassOpacityPercent = readerGlassOpacityPercent,
        ).normalized()
    }

    /**
     * 应用一键圆角档位。
     */
    fun withCornerPreset(preset: String): AppThemeConfig = when (normalizeCornerPreset(preset)) {
        CORNER_SHARP -> copy(
            cornerPreset = CORNER_SHARP,
            cardRadiusDp = 0,
            buttonRadiusDp = 0,
            dialogRadiusDp = 0,
            inputRadiusDp = 0,
        )
        CORNER_COMPACT -> copy(
            cornerPreset = CORNER_COMPACT,
            cardRadiusDp = 12,
            buttonRadiusDp = 8,
            dialogRadiusDp = 14,
            inputRadiusDp = 8,
        )
        CORNER_PILL -> copy(
            cornerPreset = CORNER_PILL,
            cardRadiusDp = 28,
            buttonRadiusDp = 24,
            dialogRadiusDp = 30,
            inputRadiusDp = 22,
        )
        CORNER_CUSTOM -> copy(cornerPreset = CORNER_CUSTOM)
        else -> copy(
            cornerPreset = CORNER_ROUNDED,
            cardRadiusDp = 20,
            buttonRadiusDp = 12,
            dialogRadiusDp = 24,
            inputRadiusDp = 16,
        )
    }.normalized()

    /**
     * 生成用于缓存与 Activity 变化检测的稳定签名。
     */
    fun signatureKey(resolvedDark: Boolean, dynamicSeedOrNull: Int?): String {
        val effectiveSeed = if (useDynamicColor && dynamicSeedOrNull != null) {
            dynamicSeedOrNull or 0xFF000000.toInt()
        } else {
            primarySeedColor or 0xFF000000.toInt()
        }
        return buildString(144) {
            append(basePresetId).append('|')
            append(if (classicPaletteLocked) "C" else "H").append('|')
            append(if (resolvedDark) "D" else "L").append('|')
            append(if (pureBlack) "1" else "0").append('|')
            append(if (useDynamicColor) "1" else "0").append('|')
            append(effectiveSeed.toUInt().toString(16)).append('|')
            append(schemeVariant).append('|')
            append(surfaceStyle).append('|')
            append(cardRadiusDp).append(',').append(buttonRadiusDp).append(',')
            append(dialogRadiusDp).append(',').append(inputRadiusDp).append('|')
            append(borderStrengthPercent).append(',').append(elevationPercent).append(',')
            append(glassOpacityPercent).append('|')
            append(if (fontScaleEnabled) "1" else "0").append(':')
            append((fontScale * 100f).roundToInt()).append('|')
            append(uiFontStyle).append('|')
            append(if (floatingNavBar) "F" else "D").append(',')
            append(liquidGlassMode).append(',')
            append(liquidGlassNavLabelMode).append(',')
            append(liquidGlassTintStrength).append('|')
            append(appPopupStyle).append(',').append(appPopupMaterial).append('|')
            append(readerPopupStyle).append(',').append(readerMaterialStyle).append(',').append(readerGlassOpacityPercent)
        }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        val n = normalized()
        put("basePresetId", n.basePresetId)
        put("classicPaletteLocked", n.classicPaletteLocked)
        put("themeMode", n.themeMode)
        put("readerUiThemeMode", n.readerUiThemeMode)
        put("pureBlack", n.pureBlack)
        put("useDynamicColor", n.useDynamicColor)
        put("primarySeedColor", n.primarySeedColor)
        put("schemeVariant", n.schemeVariant)
        put("surfaceStyle", n.surfaceStyle)
        put("cornerPreset", n.cornerPreset)
        put("cardRadiusDp", n.cardRadiusDp)
        put("buttonRadiusDp", n.buttonRadiusDp)
        put("dialogRadiusDp", n.dialogRadiusDp)
        put("inputRadiusDp", n.inputRadiusDp)
        put("borderStrengthPercent", n.borderStrengthPercent)
        put("elevationPercent", n.elevationPercent)
        put("glassOpacityPercent", n.glassOpacityPercent)
        put("fontScaleEnabled", n.fontScaleEnabled)
        put("fontScale", n.fontScale.toDouble())
        put("uiFontStyle", n.uiFontStyle)
        put("floatingNavBar", n.floatingNavBar)
        put("liquidGlassMode", n.liquidGlassMode)
        put("liquidGlassNavEnabled", n.liquidGlassNavEnabled)
        put("liquidGlassBlurEnabled", n.liquidGlassBlurEnabled)
        put("liquidGlassNavLabelMode", n.liquidGlassNavLabelMode)
        put("liquidGlassTintStrength", n.liquidGlassTintStrength)
        put("customSwatches", JSONArray().apply {
            for (color in n.customSwatches) put(color)
        })
        put("appPopupStyle", n.appPopupStyle)
        put("appPopupMaterial", n.appPopupMaterial)
        put("readerPopupStyle", n.readerPopupStyle)
        put("readerMaterialStyle", n.readerMaterialStyle)
        put("readerGlassOpacityPercent", n.readerGlassOpacityPercent)
    }

    fun toJsonString(): String = toJson().toString()

    companion object {
        const val PRESET_YUNBAI = "yunbai"
        const val PRESET_YAOBAI = "yaobai"
        const val PRESET_YEMU = "yemu"
        const val PRESET_JIYE = "jiye"
        const val PRESET_CUSTOM = "custom"

        const val MODE_SYSTEM = "system"
        const val MODE_LIGHT = "light"
        const val MODE_DARK = "dark"
        const val READER_MODE_FOLLOW_APP = "follow_app"

        // 对标 Google 官方 HCT DynamicScheme（7 种算法）
        const val SCHEME_VIBRANT = "vibrant"
        const val SCHEME_TONAL = "tonal"
        const val SCHEME_FIDELITY = "fidelity"
        const val SCHEME_EXPRESSIVE = "expressive"
        const val SCHEME_CONTENT = "content"
        const val SCHEME_NEUTRAL = "neutral"
        const val SCHEME_MONOCHROME = "monochrome"

        @JvmField
        val ALL_SCHEMES: List<String> = listOf(
            SCHEME_VIBRANT,
            SCHEME_TONAL,
            SCHEME_FIDELITY,
            SCHEME_EXPRESSIVE,
            SCHEME_CONTENT,
            SCHEME_NEUTRAL,
            SCHEME_MONOCHROME,
        )

        // 对标 FlClash LiquidGlassMode
        const val LIQUID_NONE = "none"
        const val LIQUID_STANDARD = "standard"
        const val LIQUID_ULTRA = "ultra"

        const val SURFACE_FILLED = "filled"
        const val SURFACE_OUTLINED = "outlined"
        const val SURFACE_FROSTED = "frosted"
        const val SURFACE_LIQUID = "liquid"

        const val CORNER_SHARP = "sharp"
        const val CORNER_COMPACT = "compact"
        const val CORNER_ROUNDED = "rounded"
        const val CORNER_PILL = "pill"
        const val CORNER_CUSTOM = "custom"

        const val FONT_SYSTEM = "system"
        const val FONT_SANS = "sans"
        const val FONT_SERIF = "serif"
        const val FONT_MONO = "mono"

        const val NAV_LABEL_ICONS = "icons"
        const val NAV_LABEL_TEXT = "text"
        const val NAV_LABEL_BOTH = "both"

        const val POPUP_AUTO = "auto"
        const val POPUP_SHEET = "sheet"
        const val POPUP_CLASSIC = "classic"

        const val MATERIAL_FOLLOW = "follow"
        const val MATERIAL_SOLID = "solid"
        const val MATERIAL_FROSTED = "frosted"
        const val MATERIAL_LIQUID = "liquid"

        const val DEFAULT_PRIMARY_SEED: Int = 0xFF1B61C9.toInt()
        const val MAX_CUSTOM_SWATCHES = 16

        /** 经典预设：云白（忠实还原 PacilRead 原生洁白蓝韵） */
        @JvmStatic
        fun presetYunbai(): AppThemeConfig = AppThemeConfig(
            basePresetId = PRESET_YUNBAI,
            classicPaletteLocked = true,
            primarySeedColor = 0xFF1B61C9.toInt(),
            schemeVariant = SCHEME_VIBRANT,
            surfaceStyle = SURFACE_FILLED,
            cornerPreset = CORNER_ROUNDED,
            cardRadiusDp = 20,
            buttonRadiusDp = 12,
            dialogRadiusDp = 24,
            inputRadiusDp = 16,
            borderStrengthPercent = 50,
            elevationPercent = 45,
            glassOpacityPercent = 82,
            uiFontStyle = FONT_SYSTEM,
            pureBlack = false,
            floatingNavBar = true,
            liquidGlassMode = LIQUID_STANDARD,
        )

        /** 经典预设：曜白（锐利直角极简纯白） */
        @JvmStatic
        fun presetYaobai(): AppThemeConfig = AppThemeConfig(
            basePresetId = PRESET_YAOBAI,
            classicPaletteLocked = true,
            primarySeedColor = 0xFF1C69D4.toInt(),
            schemeVariant = SCHEME_NEUTRAL,
            surfaceStyle = SURFACE_OUTLINED,
            cornerPreset = CORNER_SHARP,
            cardRadiusDp = 0,
            buttonRadiusDp = 0,
            dialogRadiusDp = 0,
            inputRadiusDp = 0,
            borderStrengthPercent = 70,
            elevationPercent = 10,
            glassOpacityPercent = 94,
            uiFontStyle = FONT_SANS,
            pureBlack = false,
            floatingNavBar = false,
            liquidGlassMode = LIQUID_NONE,
        )

        /** 经典预设：夜幕（温润深暖灰夜） */
        @JvmStatic
        fun presetYemu(): AppThemeConfig = AppThemeConfig(
            basePresetId = PRESET_YEMU,
            classicPaletteLocked = true,
            primarySeedColor = 0xFF007AFF.toInt(),
            schemeVariant = SCHEME_FIDELITY,
            surfaceStyle = SURFACE_FILLED,
            cornerPreset = CORNER_ROUNDED,
            cardRadiusDp = 20,
            buttonRadiusDp = 8,
            dialogRadiusDp = 20,
            inputRadiusDp = 8,
            borderStrengthPercent = 45,
            elevationPercent = 35,
            glassOpacityPercent = 84,
            uiFontStyle = FONT_MONO,
            pureBlack = false,
            floatingNavBar = true,
            liquidGlassMode = LIQUID_STANDARD,
        )

        /** 经典预设：极夜（Linear 风深邃靛紫） */
        @JvmStatic
        fun presetJiye(): AppThemeConfig = AppThemeConfig(
            basePresetId = PRESET_JIYE,
            classicPaletteLocked = true,
            primarySeedColor = 0xFF5E6AD2.toInt(),
            schemeVariant = SCHEME_NEUTRAL,
            surfaceStyle = SURFACE_OUTLINED,
            cornerPreset = CORNER_COMPACT,
            cardRadiusDp = 12,
            buttonRadiusDp = 6,
            dialogRadiusDp = 12,
            inputRadiusDp = 6,
            borderStrengthPercent = 40,
            elevationPercent = 30,
            glassOpacityPercent = 86,
            uiFontStyle = FONT_SYSTEM,
            pureBlack = false,
            floatingNavBar = true,
            liquidGlassMode = LIQUID_STANDARD,
        )

        @JvmStatic
        fun presetForId(presetId: String?): AppThemeConfig = when (presetId) {
            PRESET_YAOBAI -> presetYaobai()
            PRESET_YEMU -> presetYemu()
            PRESET_JIYE -> presetJiye()
            else -> presetYunbai()
        }

        /**
         * 从旧版静态主题偏好无损迁移构造初始配置。
         */
        @JvmStatic
        fun migrateFromLegacy(
            appThemeMode: String?,
            readerUiThemeMode: String?,
            lightStyleVariant: String?,
            darkStyleVariant: String?,
            glassOpacityPercent: Int,
            homeBottomNavStyle: String?,
        ): AppThemeConfig {
            val safeMode = normalizeThemeMode(appThemeMode)
            val basePreset = if (safeMode == MODE_DARK) {
                if (darkStyleVariant == PRESET_JIYE) PRESET_JIYE else PRESET_YEMU
            } else {
                if (lightStyleVariant == PRESET_YAOBAI) PRESET_YAOBAI else PRESET_YUNBAI
            }
            return presetForId(basePreset).copy(
                themeMode = safeMode,
                readerUiThemeMode = normalizeReaderUiThemeMode(readerUiThemeMode),
                glassOpacityPercent = glassOpacityPercent.coerceIn(20, 100),
                liquidGlassNavLabelMode = normalizeNavLabelMode(homeBottomNavStyle),
                floatingNavBar = true,
                liquidGlassMode = LIQUID_STANDARD,
            ).normalized()
        }

        @JvmStatic
        fun fromJson(json: JSONObject?): AppThemeConfig {
            if (json == null) return presetYunbai()
            val swatches = ArrayList<Int>()
            val swatchArray = json.optJSONArray("customSwatches")
            if (swatchArray != null) {
                for (index in 0 until swatchArray.length()) {
                    val value = swatchArray.opt(index)
                    when (value) {
                        is Number -> swatches.add(value.toInt() or 0xFF000000.toInt())
                        is String -> parseColorHex(value)?.let(swatches::add)
                    }
                }
            }
            val seedRaw = json.opt("primarySeedColor")
            val parsedSeed = when (seedRaw) {
                is Number -> seedRaw.toInt()
                is String -> parseColorHex(seedRaw) ?: DEFAULT_PRIMARY_SEED
                else -> DEFAULT_PRIMARY_SEED
            }
            val legacyNavEnabled = json.optBoolean("liquidGlassNavEnabled", true)
            val legacyBlurEnabled = json.optBoolean("liquidGlassBlurEnabled", true)
            val floating = if (json.has("floatingNavBar")) {
                json.optBoolean("floatingNavBar", true)
            } else {
                legacyNavEnabled
            }
            val liquidMode = if (json.has("liquidGlassMode")) {
                json.optString("liquidGlassMode", LIQUID_STANDARD)
            } else {
                when {
                    !legacyNavEnabled -> LIQUID_NONE
                    legacyBlurEnabled -> LIQUID_ULTRA
                    else -> LIQUID_STANDARD
                }
            }
            val parsedFontScale = json.optDouble("fontScale", 1.0).toFloat()
            val fontScaleEnabled = if (json.has("fontScaleEnabled")) {
                json.optBoolean("fontScaleEnabled", false)
            } else {
                kotlin.math.abs(parsedFontScale - 1.0f) >= 0.01f
            }
            val classicLocked = if (json.has("classicPaletteLocked")) {
                json.optBoolean("classicPaletteLocked", false)
            } else {
                false
            }
            return AppThemeConfig(
                basePresetId = json.optString("basePresetId", PRESET_YUNBAI),
                classicPaletteLocked = classicLocked,
                themeMode = json.optString("themeMode", MODE_SYSTEM),
                readerUiThemeMode = json.optString("readerUiThemeMode", READER_MODE_FOLLOW_APP),
                pureBlack = json.optBoolean("pureBlack", false),
                useDynamicColor = json.optBoolean("useDynamicColor", false),
                primarySeedColor = parsedSeed,
                schemeVariant = json.optString("schemeVariant", SCHEME_VIBRANT),
                surfaceStyle = json.optString("surfaceStyle", SURFACE_FILLED),
                cornerPreset = json.optString("cornerPreset", CORNER_ROUNDED),
                cardRadiusDp = json.optInt("cardRadiusDp", 20),
                buttonRadiusDp = json.optInt("buttonRadiusDp", 12),
                dialogRadiusDp = json.optInt("dialogRadiusDp", 24),
                inputRadiusDp = json.optInt("inputRadiusDp", 16),
                borderStrengthPercent = json.optInt("borderStrengthPercent", 50),
                elevationPercent = json.optInt("elevationPercent", 45),
                glassOpacityPercent = json.optInt("glassOpacityPercent", 82),
                fontScaleEnabled = fontScaleEnabled,
                fontScale = parsedFontScale,
                uiFontStyle = json.optString("uiFontStyle", FONT_SYSTEM),
                floatingNavBar = floating,
                liquidGlassMode = liquidMode,
                liquidGlassNavEnabled = legacyNavEnabled,
                liquidGlassBlurEnabled = legacyBlurEnabled,
                liquidGlassNavLabelMode = json.optString("liquidGlassNavLabelMode", NAV_LABEL_BOTH),
                liquidGlassTintStrength = json.optInt("liquidGlassTintStrength", 28),
                customSwatches = swatches,
                appPopupStyle = json.optString("appPopupStyle", POPUP_AUTO),
                appPopupMaterial = json.optString("appPopupMaterial", MATERIAL_FOLLOW),
                readerPopupStyle = json.optString("readerPopupStyle", POPUP_AUTO),
                readerMaterialStyle = json.optString("readerMaterialStyle", MATERIAL_FOLLOW),
                readerGlassOpacityPercent = json.optInt("readerGlassOpacityPercent", 82),
            ).normalized()
        }

        @JvmStatic
        fun fromJsonString(raw: String?): AppThemeConfig? {
            if (raw.isNullOrBlank()) return null
            return try {
                fromJson(JSONObject(raw))
            } catch (_: Exception) {
                null
            }
        }

        @JvmStatic
        fun parseColorHex(raw: String?): Int? {
            val cleaned = raw?.trim()?.removePrefix("#")?.uppercase().orEmpty()
            return when (cleaned.length) {
                6 -> cleaned.toLongOrNull(16)?.let { (0xFF000000L or it).toInt() }
                8 -> cleaned.toLongOrNull(16)?.let { (0xFF000000L or it).toInt() }
                else -> null
            }
        }

        @JvmStatic
        fun formatColorHex(color: Int): String = String.format("#%06X", color and 0xFFFFFF)

        @JvmStatic
        fun normalizePresetId(value: String?): String = when (value) {
            PRESET_YAOBAI, PRESET_YEMU, PRESET_JIYE, PRESET_CUSTOM -> value
            else -> PRESET_YUNBAI
        }

        @JvmStatic
        fun normalizeThemeMode(value: String?): String = when (value) {
            MODE_LIGHT, MODE_DARK -> value
            else -> MODE_SYSTEM
        }

        @JvmStatic
        fun normalizeReaderUiThemeMode(value: String?): String = when (value) {
            MODE_SYSTEM, MODE_LIGHT, MODE_DARK -> value
            else -> READER_MODE_FOLLOW_APP
        }

        @JvmStatic
        fun normalizeSchemeVariant(value: String?): String = when (value) {
            SCHEME_TONAL, SCHEME_FIDELITY, SCHEME_VIBRANT, SCHEME_EXPRESSIVE,
            SCHEME_CONTENT, SCHEME_NEUTRAL, SCHEME_MONOCHROME,
            -> value
            else -> SCHEME_VIBRANT
        }

        @JvmStatic
        fun normalizeLiquidGlassMode(value: String?): String = when (value) {
            LIQUID_NONE, LIQUID_STANDARD, LIQUID_ULTRA -> value
            else -> LIQUID_STANDARD
        }

        @JvmStatic
        fun normalizeSurfaceStyle(value: String?): String = when (value) {
            SURFACE_OUTLINED, SURFACE_FROSTED, SURFACE_LIQUID -> value
            else -> SURFACE_FILLED
        }

        @JvmStatic
        fun normalizeCornerPreset(value: String?): String = when (value) {
            CORNER_SHARP, CORNER_COMPACT, CORNER_PILL, CORNER_CUSTOM -> value
            else -> CORNER_ROUNDED
        }

        @JvmStatic
        fun normalizeFontStyle(value: String?): String = when (value) {
            FONT_SANS, FONT_SERIF, FONT_MONO -> value
            else -> FONT_SYSTEM
        }

        @JvmStatic
        fun normalizeNavLabelMode(value: String?): String = when (value) {
            NAV_LABEL_ICONS, NAV_LABEL_TEXT, NAV_LABEL_BOTH -> value
            else -> NAV_LABEL_ICONS
        }

        @JvmStatic
        fun presetDisplayName(presetId: String?): String = when (presetId) {
            PRESET_YAOBAI -> "曜白"
            PRESET_YEMU -> "夜幕"
            PRESET_JIYE -> "极夜"
            PRESET_CUSTOM -> "自定义"
            else -> "云白"
        }

        @JvmStatic
        fun schemeDisplayName(variant: String?): String = when (variant) {
            SCHEME_TONAL -> "柔和"
            SCHEME_FIDELITY -> "忠实"
            SCHEME_EXPRESSIVE -> "表现"
            SCHEME_CONTENT -> "内容"
            SCHEME_NEUTRAL -> "中性"
            SCHEME_MONOCHROME -> "单色"
            else -> "鲜活"
        }

        @JvmStatic
        fun liquidGlassDisplayName(mode: String?): String = when (mode) {
            LIQUID_NONE -> "无"
            LIQUID_ULTRA -> "极致"
            else -> "标准"
        }

        @JvmStatic
        fun fontStyleDisplayName(style: String?): String = when (style) {
            FONT_SANS -> "无衬线"
            FONT_SERIF -> "衬线"
            FONT_MONO -> "等宽"
            else -> "系统默认"
        }

        @JvmStatic
        fun navLabelDisplayName(mode: String?): String = when (mode) {
            NAV_LABEL_ICONS -> "仅图标"
            NAV_LABEL_TEXT -> "仅文字"
            else -> "图标+文字"
        }

        @JvmStatic
        fun normalizePopupStyle(value: String?): String = when (value) {
            POPUP_SHEET, POPUP_CLASSIC -> value
            else -> POPUP_AUTO
        }

        @JvmStatic
        fun normalizeMaterialStyle(value: String?): String = when (value) {
            MATERIAL_SOLID, MATERIAL_FROSTED, MATERIAL_LIQUID -> value
            else -> MATERIAL_FOLLOW
        }

        @JvmStatic
        fun popupStyleDisplayName(style: String?, followLabel: String = "跟随材质"): String = when (style) {
            POPUP_SHEET -> "灵动浮窗"
            POPUP_CLASSIC -> "经典弹窗"
            else -> followLabel
        }

        @JvmStatic
        fun materialStyleDisplayName(style: String?, followLabel: String = "跟随应用"): String = when (style) {
            MATERIAL_SOLID -> "实色"
            MATERIAL_FROSTED -> "轻透磨砂"
            MATERIAL_LIQUID -> "液态玻璃"
            else -> followLabel
        }
    }
}
