package com.metahumanz.pacilread.theme

import android.annotation.SuppressLint
import com.google.android.material.color.utilities.DynamicScheme
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.MaterialDynamicColors
import com.google.android.material.color.utilities.SchemeContent
import com.google.android.material.color.utilities.SchemeExpressive
import com.google.android.material.color.utilities.SchemeFidelity
import com.google.android.material.color.utilities.SchemeMonochrome
import com.google.android.material.color.utilities.SchemeNeutral
import com.google.android.material.color.utilities.SchemeTonalSpot
import com.google.android.material.color.utilities.SchemeVibrant
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 基于 Google 官方 HCT DynamicScheme 的动态配色引擎（代码级对标 FlClash）。
 *
 * - 使用 `com.google.android.material.color.utilities.*` 官方算法生成 7 种 M3 色板；
 * - 复刻 FlClash 的 `SurfaceLevel` 层次与 `toPureBlack` 阶梯压暗；
 * - 当 `classicPaletteLocked == true` 且未开纯黑/动态取色时，忠实还原 PacilRead 原生 4 套经典预设；
 * - 所有函数均无 Android 运行时强依赖，可直接通过本地 JVM JUnit 单元测试。
 */
@SuppressLint("RestrictedApi")
object DynamicPaletteEngine {
    /** FlClash 风格精选主色圆点预设 */
    @JvmField
    val BUILT_IN_SWATCHES: IntArray = intArrayOf(
        0xFF1B61C9.toInt(), // 云蓝（PacilRead 默认）
        0xFF5E6AD2.toInt(), // 极夜靛紫
        0xFF0A84FF.toInt(), // 晴空蓝
        0xFF00897B.toInt(), // 青碧
        0xFF2E7D32.toInt(), // 森翠
        0xFFD97706.toInt(), // 琥珀金
        0xFFEA580C.toInt(), // 珊瑚橙
        0xFFDC2626.toInt(), // 绯红
        0xFFC026D3.toInt(), // 蔷薇洋红
        0xFF7C3AED.toInt(), // 丁香紫
        0xFF475569.toInt(), // 石墨灰
        0xFF7C5A43.toInt(), // 暖褐纸墨
    )

    @JvmStatic
    fun resolveTokens(
        config: AppThemeConfig,
        isDark: Boolean,
        systemDynamicSeed: Int? = null,
    ): AppThemeTokens {
        val safe = config.normalized()
        val rawSeed = if (safe.useDynamicColor && systemDynamicSeed != null) {
            opaque(systemDynamicSeed)
        } else {
            opaque(safe.primarySeedColor)
        }
        val useClassic = safe.classicPaletteLocked && !safe.useDynamicColor && !(isDark && safe.pureBlack)
        val isPureBlack = isDark && safe.pureBlack

        val scheme = buildScheme(rawSeed, isDark, safe.schemeVariant)
        val hctPrimary = MaterialDynamicColors.primary.getArgb(scheme)
        val hctOnPrimary = MaterialDynamicColors.onPrimary.getArgb(scheme)
        val hctPrimaryContainer = MaterialDynamicColors.primaryContainer.getArgb(scheme)
        val hctOnPrimaryContainer = MaterialDynamicColors.onPrimaryContainer.getArgb(scheme)
        val hctSurface = MaterialDynamicColors.surface.getArgb(scheme)
        val hctLowest = MaterialDynamicColors.surfaceSub2.getArgb(scheme)
        val hctLow = MaterialDynamicColors.surfaceSub1.getArgb(scheme)
        val hctContainer = MaterialDynamicColors.surfaceContainer.getArgb(scheme)
        val hctHigh = MaterialDynamicColors.surfaceAdd1.getArgb(scheme)
        val hctHighest = MaterialDynamicColors.surfaceAdd2.getArgb(scheme)
        val hctOnSurface = MaterialDynamicColors.onSurface.getArgb(scheme)
        val hctOnSurfaceVariant = MaterialDynamicColors.onSurfaceVariant.getArgb(scheme)
        val hctOutline = MaterialDynamicColors.outline.getArgb(scheme)
        val hctOutlineVariant = MaterialDynamicColors.outlineVariant.getArgb(scheme)

        // 表面层次：浅色保持纯白通透卡片不发灰，深色严格分层，纯黑按 FlClash toPureBlack 压暗
        val appBackground: Int
        val appSurface: Int
        val appSurfaceSecondary: Int
        val appSurfaceRaised: Int
        val surfaceContainerHigh: Int
        val surfaceContainerHighest: Int
        val backdropTop: Int
        val backdropBottom: Int
        val primary: Int
        val primaryVariant: Int
        val primaryContainer: Int
        val onPrimaryContainer: Int
        val rawTextPrimary: Int
        val rawTextSecondary: Int
        val rawTextMuted: Int
        val baseBorder: Int
        val baseBorderStrong: Int

        if (useClassic) {
            when {
                !isDark && safe.basePresetId == AppThemeConfig.PRESET_YAOBAI -> {
                    appBackground = 0xFFFFFFFF.toInt()
                    appSurface = 0xFFFFFFFF.toInt()
                    appSurfaceSecondary = 0xFFFAFBFC.toInt()
                    appSurfaceRaised = 0xFFFFFFFF.toInt()
                    surfaceContainerHigh = 0xFFF2F4F7.toInt()
                    surfaceContainerHighest = 0xFFE9EDF2.toInt()
                    backdropTop = 0xFFFFFFFF.toInt()
                    backdropBottom = 0xFFF5F7F9.toInt()
                    primary = 0xFF1C69D4.toInt()
                    primaryVariant = 0xFF0653B6.toInt()
                    primaryContainer = 0xFFEEF4FB.toInt()
                    onPrimaryContainer = 0xFF0653B6.toInt()
                    rawTextPrimary = 0xFF262626.toInt()
                    rawTextSecondary = 0xFF757575.toInt()
                    rawTextMuted = 0xFF8C8C8C.toInt()
                    baseBorder = 0xFFD6D9DD.toInt()
                    baseBorderStrong = 0xFFB8BEC6.toInt()
                }
                isDark && safe.basePresetId == AppThemeConfig.PRESET_JIYE -> {
                    appBackground = 0xFF08090A.toInt()
                    appSurface = 0xFF141517.toInt()
                    appSurfaceSecondary = 0xFF0F1011.toInt()
                    appSurfaceRaised = 0xFF1E2024.toInt()
                    surfaceContainerHigh = 0xFF23252A.toInt()
                    surfaceContainerHighest = 0xFF2C2E35.toInt()
                    backdropTop = 0xFF08090A.toInt()
                    backdropBottom = 0xFF0F1011.toInt()
                    primary = 0xFF5E6AD2.toInt()
                    primaryVariant = 0xFF7170FF.toInt()
                    primaryContainer = 0xFF1A1E36.toInt()
                    onPrimaryContainer = 0xFFC5CAFA.toInt()
                    rawTextPrimary = 0xFFF7F8F8.toInt()
                    rawTextSecondary = 0xFFD0D6E0.toInt()
                    rawTextMuted = 0xFF8A8F98.toInt()
                    baseBorder = 0x1AFFFFFF
                    baseBorderStrong = 0x2BFFFFFF
                }
                isDark && safe.basePresetId == AppThemeConfig.PRESET_YEMU -> {
                    appBackground = 0xFF201D1D.toInt()
                    appSurface = 0xFF302C2C.toInt()
                    appSurfaceSecondary = 0xFF282424.toInt()
                    appSurfaceRaised = 0xFF383434.toInt()
                    surfaceContainerHigh = 0xFF3D3939.toInt()
                    surfaceContainerHighest = 0xFF474343.toInt()
                    backdropTop = 0xFF201D1D.toInt()
                    backdropBottom = 0xFF241F1F.toInt()
                    primary = 0xFF0A84FF.toInt()
                    primaryVariant = 0xFF0062CC.toInt()
                    primaryContainer = 0xFF132842.toInt()
                    onPrimaryContainer = 0xFFBFD9FF.toInt()
                    rawTextPrimary = 0xFFFDFCFC.toInt()
                    rawTextSecondary = 0xFFB0AEAE.toInt()
                    rawTextMuted = 0xFF8A8888.toInt()
                    baseBorder = 0x28FFFFFF
                    baseBorderStrong = 0x42FFFFFF
                }
                !isDark -> { // 云白（PacilRead 默认原生浅色）
                    appBackground = 0xFFFFFFFF.toInt()
                    appSurface = 0xFFFFFFFF.toInt()
                    appSurfaceSecondary = 0xFFF8FAFC.toInt()
                    appSurfaceRaised = 0xFFFBFCFE.toInt()
                    surfaceContainerHigh = 0xFFF1F5F9.toInt()
                    surfaceContainerHighest = 0xFFE6ECF4.toInt()
                    backdropTop = 0xFFFFFFFF.toInt()
                    backdropBottom = 0xFFF8FAFC.toInt()
                    primary = 0xFF1B61C9.toInt()
                    primaryVariant = 0xFF254FAD.toInt()
                    primaryContainer = 0xFFEEF4FD.toInt()
                    onPrimaryContainer = 0xFF1B4F9E.toInt()
                    rawTextPrimary = 0xFF181D26.toInt()
                    rawTextSecondary = 0xFF475060.toInt()
                    rawTextMuted = 0xFF6E7684.toInt()
                    baseBorder = 0xFFE0E2E6.toInt()
                    baseBorderStrong = 0xFFCDD4DD.toInt()
                }
                else -> { // 经典预设在深色模式下的 HCT 兜底
                    appBackground = hctSurface
                    appSurface = hctContainer
                    appSurfaceSecondary = hctLow
                    appSurfaceRaised = hctHigh
                    surfaceContainerHigh = hctHigh
                    surfaceContainerHighest = hctHighest
                    backdropTop = hctSurface
                    backdropBottom = hctLow
                    primary = hctPrimary
                    primaryVariant = blend(hctPrimary, 0xFF000000.toInt(), 0.14f)
                    primaryContainer = hctPrimaryContainer
                    onPrimaryContainer = hctOnPrimaryContainer
                    rawTextPrimary = hctOnSurface
                    rawTextSecondary = hctOnSurfaceVariant
                    rawTextMuted = blend(hctOnSurfaceVariant, hctSurface, 0.25f)
                    baseBorder = hctOutlineVariant
                    baseBorderStrong = hctOutline
                }
            }
        } else if (isPureBlack) {
            // FlClash toPureBlack 阶梯压暗：背景纯黑，卡片分层微抬升
            appBackground = 0xFF000000.toInt()
            appSurface = scheme.neutralPalette.tone(7)
            appSurfaceSecondary = scheme.neutralPalette.tone(4)
            appSurfaceRaised = scheme.neutralPalette.tone(12)
            surfaceContainerHigh = scheme.neutralPalette.tone(12)
            surfaceContainerHighest = scheme.neutralPalette.tone(16)
            backdropTop = 0xFF000000.toInt()
            backdropBottom = 0xFF000000.toInt()
            primary = hctPrimary
            primaryVariant = scheme.primaryPalette.tone(68)
            primaryContainer = hctPrimaryContainer
            onPrimaryContainer = hctOnPrimaryContainer
            rawTextPrimary = hctOnSurface
            rawTextSecondary = hctOnSurfaceVariant
            rawTextMuted = blend(hctOnSurfaceVariant, 0xFF000000.toInt(), 0.24f)
            baseBorder = withAlpha(0xFFFFFFFF.toInt(), 0.11f)
            baseBorderStrong = withAlpha(0xFFFFFFFF.toInt(), 0.22f)
        } else if (isDark) {
            appBackground = hctSurface
            appSurface = hctContainer
            appSurfaceSecondary = hctLow
            appSurfaceRaised = hctHigh
            surfaceContainerHigh = hctHigh
            surfaceContainerHighest = hctHighest
            backdropTop = hctSurface
            backdropBottom = hctLow
            primary = hctPrimary
            primaryVariant = scheme.primaryPalette.tone(68)
            primaryContainer = hctPrimaryContainer
            onPrimaryContainer = hctOnPrimaryContainer
            rawTextPrimary = hctOnSurface
            rawTextSecondary = hctOnSurfaceVariant
            rawTextMuted = blend(hctOnSurfaceVariant, hctSurface, 0.22f)
            baseBorder = hctOutlineVariant
            baseBorderStrong = hctOutline
        } else {
            // 官方 HCT 浅色：背景使用清透 surfaceLow，卡片使用纯净 surfaceLowest（#FFFFFF）
            appBackground = hctLow
            appSurface = hctLowest
            appSurfaceSecondary = hctContainer
            appSurfaceRaised = hctLowest
            surfaceContainerHigh = hctHigh
            surfaceContainerHighest = hctHighest
            backdropTop = hctLowest
            backdropBottom = hctLow
            primary = hctPrimary
            primaryVariant = scheme.primaryPalette.tone(32)
            primaryContainer = hctPrimaryContainer
            onPrimaryContainer = hctOnPrimaryContainer
            rawTextPrimary = hctOnSurface
            rawTextSecondary = hctOnSurfaceVariant
            rawTextMuted = blend(hctOnSurfaceVariant, hctLowest, 0.22f)
            baseBorder = hctOutlineVariant
            baseBorderStrong = hctOutline
        }

        val primaryHover = primaryVariant
        val primaryTint = blend(appSurface, primary, if (isDark) 0.20f else 0.10f)
        // FlClash 对齐：深色 destructive 使用柔和红，浅色使用清晰正红
        val positive = if (isDark) 0xFF34D399.toInt() else 0xFF0E7A43.toInt()
        val danger = if (isDark) 0xFFFF6961.toInt() else 0xFFD93025.toInt()

        // 文本对比度护栏
        val textPrimary = ensureContrast(rawTextPrimary, appSurface, 7.0)
        val textSecondary = ensureContrast(rawTextSecondary, appSurface, 4.5)
        val textMuted = ensureContrast(rawTextMuted, appBackground, 3.4)

        // 边框透明度按 borderStrengthPercent 温和缩放
        val borderRatio = safe.borderStrengthPercent / 100f
        val borderAlphaFactor = (0.45f + borderRatio * 0.90f).coerceIn(0f, 1.35f)
        val border = if (useClassic && !isDark && safe.borderStrengthPercent in 40..75) {
            baseBorder
        } else {
            withAlpha(opaque(baseBorder), (alpha(baseBorder) / 255f * borderAlphaFactor).coerceIn(0.08f, if (isDark) 0.34f else 0.42f))
        }
        val borderStrong = if (useClassic && !isDark && safe.borderStrengthPercent in 40..75) {
            baseBorderStrong
        } else {
            withAlpha(opaque(baseBorderStrong), (alpha(baseBorderStrong) / 255f * borderAlphaFactor).coerceIn(0.14f, if (isDark) 0.50f else 0.58f))
        }

        // 表面材质
        val glassAlpha = (safe.glassOpacityPercent / 100f).coerceIn(0.20f, 1.0f)
        val cardFillAlpha = when (safe.surfaceStyle) {
            AppThemeConfig.SURFACE_OUTLINED -> if (isDark) 0.65f else 0.92f
            AppThemeConfig.SURFACE_FROSTED -> (glassAlpha * if (isDark) 0.88f else 0.90f).coerceIn(0.32f, 0.96f)
            AppThemeConfig.SURFACE_LIQUID -> (glassAlpha * if (isDark) 0.78f else 0.82f).coerceIn(0.28f, 0.92f)
            else -> 1.0f
        }
        val cardFill = if (cardFillAlpha >= 0.99f) appSurface else withAlpha(appSurface, cardFillAlpha)
        val cardStroke = when (safe.surfaceStyle) {
            AppThemeConfig.SURFACE_OUTLINED -> borderStrong
            AppThemeConfig.SURFACE_LIQUID -> withAlpha(if (isDark) 0xFFFFFFFF.toInt() else blend(0xFFFFFFFF.toInt(), primary, 0.16f), if (isDark) 0.24f else 0.55f)
            else -> border
        }

        val dialogFill = withAlpha(appSurface, if (safe.surfaceStyle == AppThemeConfig.SURFACE_LIQUID) 0.92f else 0.98f)
        val dialogStroke = if (safe.surfaceStyle == AppThemeConfig.SURFACE_LIQUID) cardStroke else borderStrong
        val inputFill = if (useClassic && !isDark) 0xFFFFFFFF.toInt() else appSurfaceSecondary
        val inputStroke = border
        // The landscape drawer has no backdrop blur. Keep text behind it from showing through the labels.
        val sidebarFill = withAlpha(appSurface, when {
            safe.surfaceStyle == AppThemeConfig.SURFACE_FILLED -> 0.98f
            safe.isLiquidGlassActiveOnNav -> glassAlpha.coerceIn(0.93f, 0.96f)
            else -> glassAlpha.coerceIn(0.68f, 0.96f)
        })
        val sidebarStroke = border

        val primaryButtonFill = primary
        val primaryButtonStroke = primaryVariant
        val textOnPrimary = ensureContrast(
            if (useClassic) 0xFFFFFFFF.toInt() else hctOnPrimary,
            primaryButtonFill,
            4.5,
        )
        val outlineButtonFill = if (isDark) appSurfaceRaised else 0xFFFFFFFF.toInt()
        val outlineButtonStroke = borderStrong
        val outlineLightFill = withAlpha(appSurfaceSecondary, if (isDark) 0.72f else 0.94f)
        val softButtonFill = primaryContainer
        val softButtonStroke = withAlpha(primary, if (isDark) 0.28f else 0.16f)
        val badgeFill = primaryContainer
        val badgeStroke = withAlpha(primary, 0.20f)
        val badgeText = ensureContrast(onPrimaryContainer, badgeFill, 4.5)

        val buttonOutlineText = ensureContrast(textPrimary, outlineButtonFill, 4.5)
        val buttonSecondaryText = ensureContrast(onPrimaryContainer, primaryContainer, 4.5)
        val buttonPositiveText = ensureContrast(0xFFFFFFFF.toInt(), positive, 4.5)
        val buttonDangerText = ensureContrast(0xFFFFFFFF.toInt(), danger, 4.5)

        val navActiveBg = if (safe.floatingNavBar && !safe.isLiquidGlassActiveOnNav) {
            surfaceContainerHighest
        } else {
            primaryContainer
        }
        val navTextActive = ensureContrast(primary, navActiveBg, 4.2)
        val navTextIdle = ensureContrast(textSecondary, appSurface, 4.2)

        val glassFill = withAlpha(appSurface, glassAlpha)
        val glassFillStrong = withAlpha(appSurface, (glassAlpha + 0.10f).coerceIn(0.30f, 0.98f))
        val glassStroke = withAlpha(if (isDark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt(), if (isDark) 0.18f else 0.10f)

        // ========== FlClash 液态玻璃光学色值（严格对齐 .agents/liquid-glass.md） ==========
        val isUltra = safe.liquidGlassMode == AppThemeConfig.LIQUID_ULTRA
        val liquidGlassBase = glassFill(safe, isDark, surfaceContainerHighest, primary)
        val liquidGlassSheenTop = withAlpha(0xFFFFFFFF.toInt(), if (isDark) (if (isUltra) 0.16f else 0.08f) else (if (isUltra) 0.52f else 0.34f))
        // 三段式对角镜面高光：topLeft -> mid(15%) -> bottomRight(50%)
        val rimPeak = if (isDark) (if (isUltra) 0.40f else 0.28f) else (if (isUltra) 0.90f else 0.72f)
        val liquidGlassRimTop = withAlpha(0xFFFFFFFF.toInt(), rimPeak)
        val liquidGlassRimMid = withAlpha(0xFFFFFFFF.toInt(), rimPeak * 0.15f)
        val liquidGlassRimBottom = withAlpha(0xFFFFFFFF.toInt(), rimPeak * 0.50f)
        // FlClash 实测：浅色带极微弱外界线，深色底栏不画外黑线
        val liquidGlassOuterLine = if (isDark) 0x00000000 else withAlpha(0xFF000000.toInt(), 0.09f)
        // Keep the selected destination tinted even on a neutral backdrop.
        val liquidGlassIndicatorFill = withAlpha(primary, if (isDark) 0.20f else 0.12f)
        val liquidGlassIndicatorStroke = withAlpha(if (isDark) 0xFFFFFFFF.toInt() else 0xFFFFFFFF.toInt(), if (isDark) 0.26f else 0.72f)
        val liquidGlassShadowColor = withAlpha(0xFF000000.toInt(), if (isDark) 0.36f else 0.12f)

        val readerMenuPanelFill = withAlpha(appSurface, 0.96f)
        val readerMenuPanelStroke = borderStrong
        val readerMenuButtonFill = appSurfaceSecondary
        val readerMenuButtonStroke = border
        val readerMenuText = ensureContrast(textPrimary, appSurface, 4.5)
        val readerMenuTextMuted = ensureContrast(textSecondary, appSurface, 4.5)

        val navItemRadiusDp = (safe.buttonRadiusDp + 2).coerceIn(0, 28)
        val sidebarRadiusDp = (safe.dialogRadiusDp + 4).coerceIn(0, 34)
        val scrim = withAlpha(0xFF000000.toInt(), if (isDark) 0.52f else 0.26f)

        return AppThemeTokens(
            signature = safe.signatureKey(isDark, systemDynamicSeed),
            basePresetId = safe.basePresetId,
            classicPaletteLocked = useClassic,
            isDark = isDark,
            isPureBlack = isPureBlack,
            schemeVariant = safe.schemeVariant,
            surfaceStyle = safe.surfaceStyle,
            primarySeed = rawSeed,
            primary = primary,
            primaryVariant = primaryVariant,
            primaryHover = primaryHover,
            primaryTint = primaryTint,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            positive = positive,
            danger = danger,
            appBackground = appBackground,
            appSurface = appSurface,
            appSurfaceSecondary = appSurfaceSecondary,
            appSurfaceRaised = appSurfaceRaised,
            surfaceContainerHigh = surfaceContainerHigh,
            surfaceContainerHighest = surfaceContainerHighest,
            backdropTop = backdropTop,
            backdropBottom = backdropBottom,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            textMuted = textMuted,
            textOnPrimary = textOnPrimary,
            border = border,
            borderStrong = borderStrong,
            scrim = scrim,
            cardFill = cardFill,
            cardStroke = cardStroke,
            dialogFill = dialogFill,
            dialogStroke = dialogStroke,
            inputFill = inputFill,
            inputStroke = inputStroke,
            sidebarFill = sidebarFill,
            sidebarStroke = sidebarStroke,
            primaryButtonFill = primaryButtonFill,
            primaryButtonStroke = primaryButtonStroke,
            outlineButtonFill = outlineButtonFill,
            outlineButtonStroke = outlineButtonStroke,
            outlineLightFill = outlineLightFill,
            outlineLightStroke = border,
            softButtonFill = softButtonFill,
            softButtonStroke = softButtonStroke,
            badgeFill = badgeFill,
            badgeStroke = badgeStroke,
            badgeText = badgeText,
            buttonPrimaryText = textOnPrimary,
            buttonOutlineText = buttonOutlineText,
            buttonSecondaryText = buttonSecondaryText,
            buttonPositiveText = buttonPositiveText,
            buttonDangerText = buttonDangerText,
            navTextActive = navTextActive,
            navTextIdle = navTextIdle,
            navActiveBg = navActiveBg,
            navIdleBg = 0x00000000,
            glassFill = glassFill,
            glassFillStrong = glassFillStrong,
            glassStroke = glassStroke,
            readerMenuText = readerMenuText,
            readerMenuTextMuted = readerMenuTextMuted,
            readerMenuButtonText = readerMenuText,
            readerMenuButtonActiveText = textOnPrimary,
            readerMenuPanelFill = readerMenuPanelFill,
            readerMenuPanelStroke = readerMenuPanelStroke,
            readerMenuButtonFill = readerMenuButtonFill,
            readerMenuButtonStroke = readerMenuButtonStroke,
            readerMenuButtonActiveFill = primaryButtonFill,
            readerMenuButtonActiveStroke = primaryButtonStroke,
            bookCoverStart = primaryVariant,
            bookCoverEnd = primary,
            liquidGlassBase = liquidGlassBase,
            liquidGlassSheenTop = liquidGlassSheenTop,
            liquidGlassRimTop = liquidGlassRimTop,
            liquidGlassRimMid = liquidGlassRimMid,
            liquidGlassRimBottom = liquidGlassRimBottom,
            liquidGlassOuterLine = liquidGlassOuterLine,
            liquidGlassIndicatorFill = liquidGlassIndicatorFill,
            liquidGlassIndicatorStroke = liquidGlassIndicatorStroke,
            liquidGlassShadowColor = liquidGlassShadowColor,
            cardRadiusDp = safe.cardRadiusDp,
            buttonRadiusDp = safe.buttonRadiusDp,
            dialogRadiusDp = safe.dialogRadiusDp,
            inputRadiusDp = safe.inputRadiusDp,
            navItemRadiusDp = navItemRadiusDp,
            sidebarRadiusDp = sidebarRadiusDp,
            borderStrengthPercent = safe.borderStrengthPercent,
            elevationPercent = safe.elevationPercent,
            glassOpacityPercent = safe.glassOpacityPercent,
            liquidGlassTintStrength = safe.liquidGlassTintStrength,
            fontScaleEnabled = safe.fontScaleEnabled,
            fontScale = safe.fontScale,
            uiFontStyle = safe.uiFontStyle,
            floatingNavBar = safe.floatingNavBar,
            liquidGlassMode = if (safe.isLiquidGlassActiveOnNav) safe.liquidGlassMode else AppThemeConfig.LIQUID_NONE,
            liquidGlassNavEnabled = safe.isLiquidGlassActiveOnNav,
            liquidGlassBlurEnabled = safe.isLiquidGlassActiveOnNav && safe.liquidGlassMode == AppThemeConfig.LIQUID_ULTRA,
            liquidGlassNavLabelMode = safe.effectiveNavLabelMode,
            appPopupStyle = safe.appPopupStyle,
            appPopupMaterial = safe.appPopupMaterial,
            readerPopupStyle = safe.readerPopupStyle,
            readerMaterialStyle = safe.readerMaterialStyle,
            readerGlassOpacityPercent = safe.readerGlassOpacityPercent,
        )
    }

    // Estimate the resting glass under a destination, including the selected lens.
    internal fun dockInk(tokens: AppThemeTokens, backdrop: Int, selected: Boolean): Int {
        val tint = tokens.liquidGlassBase
        val base = blend(backdrop, tint, alpha(tint) / 255f)
        val lens = tokens.liquidGlassIndicatorFill
        val background = if (selected) blend(base, lens, alpha(lens) / 255f) else base
        return ensureContrast(if (selected) tokens.navTextActive else tokens.navTextIdle, background, 4.5)
    }

    internal fun glassFill(
        safe: AppThemeConfig, isDark: Boolean, surfaceContainerHighest: Int, primary: Int,
    ): Int {
        val isUltra = safe.liquidGlassMode == AppThemeConfig.LIQUID_ULTRA
        val tintRatio = safe.liquidGlassTintStrength / 100f
        val glassTintRgb = if (isDark) {
            // 深色模式以 surfaceContainerHighest 为基底，避免把暗色页面糊成灰雾
            blend(surfaceContainerHighest, primary, tintRatio * 0.18f)
        } else {
            // 浅色以中性灰白为底，给白色高光留出亮度空间
            blend(0xFFF4F4F4.toInt(), primary, tintRatio * 0.14f)
        }
        val baseGlassAlpha = when {
            isUltra && isDark -> 0.42f
            isUltra -> 0.50f
            isDark -> 0.48f
            else -> 0.576f
        }
        val adjustedGlassAlpha = (baseGlassAlpha + (safe.glassOpacityPercent - 82) * 0.004f).coerceIn(0.28f, 0.92f)
        return withAlpha(glassTintRgb, adjustedGlassAlpha)
    }

    private fun buildScheme(seedArgb: Int, isDark: Boolean, variant: String): DynamicScheme {
        val hct = Hct.fromInt(opaque(seedArgb))
        return when (variant) {
            AppThemeConfig.SCHEME_TONAL -> SchemeTonalSpot(hct, isDark, 0.0)
            AppThemeConfig.SCHEME_FIDELITY -> SchemeFidelity(hct, isDark, 0.0)
            AppThemeConfig.SCHEME_EXPRESSIVE -> SchemeExpressive(hct, isDark, 0.0)
            AppThemeConfig.SCHEME_CONTENT -> SchemeContent(hct, isDark, 0.0)
            AppThemeConfig.SCHEME_NEUTRAL -> SchemeNeutral(hct, isDark, 0.0)
            AppThemeConfig.SCHEME_MONOCHROME -> SchemeMonochrome(hct, isDark, 0.0)
            else -> SchemeVibrant(hct, isDark, 0.0)
        }
    }

    /**
     * 从阅读正文色彩中提炼和谐的应用主色种子。
     */
    @JvmStatic
    fun extractSeedFromReaderPalette(backgroundColor: Int, textColor: Int): Int {
        val textHsl = rgbToHsl(opaque(textColor))
        val bgHsl = rgbToHsl(opaque(backgroundColor))
        val bgDark = isDark(backgroundColor)
        return when {
            textHsl[1] >= 0.22f -> hslToRgb(textHsl[0], textHsl[1].coerceIn(0.32f, 0.78f), if (bgDark) 0.62f else 0.42f)
            bgHsl[1] >= 0.14f -> hslToRgb(bgHsl[0], (bgHsl[1] * 2.1f).coerceIn(0.32f, 0.72f), if (bgDark) 0.60f else 0.40f)
            bgDark -> 0xFF5E6AD2.toInt()
            else -> 0xFF7C5A43.toInt()
        }
    }

    @JvmStatic
    fun argb(alpha: Int, red: Int, green: Int, blue: Int): Int =
        ((alpha.coerceIn(0, 255)) shl 24) or
            ((red.coerceIn(0, 255)) shl 16) or
            ((green.coerceIn(0, 255)) shl 8) or
            (blue.coerceIn(0, 255))

    @JvmStatic
    fun rgb(red: Int, green: Int, blue: Int): Int = argb(255, red, green, blue)

    @JvmStatic
    fun alpha(color: Int): Int = (color ushr 24) and 0xFF

    @JvmStatic
    fun red(color: Int): Int = (color ushr 16) and 0xFF

    @JvmStatic
    fun green(color: Int): Int = (color ushr 8) and 0xFF

    @JvmStatic
    fun blue(color: Int): Int = color and 0xFF

    @JvmStatic
    fun opaque(color: Int): Int = color or 0xFF000000.toInt()

    @JvmStatic
    fun withAlpha(color: Int, alphaFraction: Float): Int =
        argb((alphaFraction.coerceIn(0f, 1f) * 255f).roundToInt(), red(color), green(color), blue(color))

    @JvmStatic
    fun blend(fromColor: Int, toColor: Int, amount: Float): Int {
        val safeAmount = amount.coerceIn(0f, 1f)
        val inverse = 1f - safeAmount
        return rgb(
            (red(fromColor) * inverse + red(toColor) * safeAmount).roundToInt(),
            (green(fromColor) * inverse + green(toColor) * safeAmount).roundToInt(),
            (blue(fromColor) * inverse + blue(toColor) * safeAmount).roundToInt(),
        )
    }

    // Inputs are 8-bit channels. Dock contrast can be recomputed for every slot on every frame.
    private val linearChannels = DoubleArray(256) { linearize(it / 255.0) }

    @JvmStatic
    fun relativeLuminance(color: Int): Double =
        0.2126 * linearChannels[red(color)] +
            0.7152 * linearChannels[green(color)] +
            0.0722 * linearChannels[blue(color)]

    @JvmStatic
    fun contrastRatio(firstColor: Int, secondColor: Int): Double {
        val l1 = relativeLuminance(opaque(firstColor)) + 0.05
        val l2 = relativeLuminance(opaque(secondColor)) + 0.05
        return max(l1, l2) / min(l1, l2)
    }

    @JvmStatic
    fun isDark(color: Int): Boolean = relativeLuminance(opaque(color)) < 0.32

    @JvmStatic
    fun ensureContrast(preferredColor: Int, backgroundColor: Int, minRatio: Double): Int {
        val fg = opaque(preferredColor)
        val bg = opaque(backgroundColor)
        if (contrastRatio(fg, bg) >= minRatio) return fg
        val darkInk = 0xFF141820.toInt()
        val lightInk = 0xFFFFFFFF.toInt()
        val target = if (contrastRatio(darkInk, bg) >= contrastRatio(lightInk, bg)) darkInk else lightInk
        for (step in 1..10) {
            val candidate = blend(fg, target, step / 10f)
            if (contrastRatio(candidate, bg) >= minRatio) return candidate
        }
        return target
    }

    @JvmStatic
    fun rgbToHsl(color: Int): FloatArray {
        val r = red(color) / 255f
        val g = green(color) / 255f
        val b = blue(color) / 255f
        val maxChannel = max(r, max(g, b))
        val minChannel = min(r, min(g, b))
        val delta = maxChannel - minChannel
        val l = (maxChannel + minChannel) / 2f
        val h: Float
        val s: Float
        if (delta == 0f) {
            h = 0f
            s = 0f
        } else {
            s = delta / (1f - abs(2f * l - 1f))
            h = when (maxChannel) {
                r -> 60f * (((g - b) / delta) % 6f)
                g -> 60f * (((b - r) / delta) + 2f)
                else -> 60f * (((r - g) / delta) + 4f)
            }
        }
        val normalizedHue = ((h % 360f) + 360f) % 360f
        return floatArrayOf(normalizedHue, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    @JvmStatic
    fun hslToRgb(hue: Float, saturation: Float, lightness: Float): Int {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val l = lightness.coerceIn(0f, 1f)
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return rgb(
            ((r1 + m) * 255f).roundToInt(),
            ((g1 + m) * 255f).roundToInt(),
            ((b1 + m) * 255f).roundToInt(),
        )
    }

    private fun linearize(channel: Double): Double =
        if (channel <= 0.03928) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)
}
