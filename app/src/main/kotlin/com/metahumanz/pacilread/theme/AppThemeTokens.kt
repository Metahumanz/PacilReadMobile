package com.metahumanz.pacilread.theme

/**
 * 动态主题解析后的完整视觉 Token 集合。
 * 同时覆盖 Material 3 HCT 表面阶梯、PacilRead 原有语义槽位以及 FlClash 液态玻璃光学色值。
 */
data class AppThemeTokens(
    val signature: String,
    val basePresetId: String,
    val classicPaletteLocked: Boolean,
    val isDark: Boolean,
    val isPureBlack: Boolean,
    val schemeVariant: String,
    val surfaceStyle: String,
    val primarySeed: Int,

    // 核心主色与语义色
    val primary: Int,
    val primaryVariant: Int,
    val primaryHover: Int,
    val primaryTint: Int,
    val primaryContainer: Int,
    val onPrimaryContainer: Int,
    val positive: Int,
    val danger: Int,

    // 背景与 M3 Surface Tonal 阶梯
    val appBackground: Int,
    val appSurface: Int,
    val appSurfaceSecondary: Int,
    val appSurfaceRaised: Int,
    val surfaceContainerHigh: Int,
    val surfaceContainerHighest: Int,
    val backdropTop: Int,
    val backdropBottom: Int,

    // 文本颜色（均经过 WCAG 对比度护栏校验）
    val textPrimary: Int,
    val textSecondary: Int,
    val textMuted: Int,
    val textOnPrimary: Int,

    // 边框与遮罩
    val border: Int,
    val borderStrong: Int,
    val scrim: Int,

    // 组件填充与描边
    val cardFill: Int,
    val cardStroke: Int,
    val dialogFill: Int,
    val dialogStroke: Int,
    val inputFill: Int,
    val inputStroke: Int,
    val sidebarFill: Int,
    val sidebarStroke: Int,
    val primaryButtonFill: Int,
    val primaryButtonStroke: Int,
    val outlineButtonFill: Int,
    val outlineButtonStroke: Int,
    val outlineLightFill: Int,
    val outlineLightStroke: Int,
    val softButtonFill: Int,
    val softButtonStroke: Int,
    val badgeFill: Int,
    val badgeStroke: Int,
    val badgeText: Int,

    // 按钮文字
    val buttonPrimaryText: Int,
    val buttonOutlineText: Int,
    val buttonSecondaryText: Int,
    val buttonPositiveText: Int,
    val buttonDangerText: Int,

    // 导航与玻璃
    val navTextActive: Int,
    val navTextIdle: Int,
    val navActiveBg: Int,
    val navIdleBg: Int,
    val glassFill: Int,
    val glassFillStrong: Int,
    val glassStroke: Int,

    // 阅读器 Chrome 菜单色
    val readerMenuText: Int,
    val readerMenuTextMuted: Int,
    val readerMenuButtonText: Int,
    val readerMenuButtonActiveText: Int,
    val readerMenuPanelFill: Int,
    val readerMenuPanelStroke: Int,
    val readerMenuButtonFill: Int,
    val readerMenuButtonStroke: Int,
    val readerMenuButtonActiveFill: Int,
    val readerMenuButtonActiveStroke: Int,

    // 封面默认渐变
    val bookCoverStart: Int,
    val bookCoverEnd: Int,

    // FlClash 液态玻璃光学色值
    val liquidGlassBase: Int,
    val liquidGlassSheenTop: Int,
    val liquidGlassRimTop: Int,
    val liquidGlassRimMid: Int,
    val liquidGlassRimBottom: Int,
    val liquidGlassOuterLine: Int,
    val liquidGlassIndicatorFill: Int,
    val liquidGlassIndicatorStroke: Int,
    val liquidGlassShadowColor: Int,

    // 几何与材质参数
    val cardRadiusDp: Int,
    val buttonRadiusDp: Int,
    val dialogRadiusDp: Int,
    val inputRadiusDp: Int,
    val navItemRadiusDp: Int,
    val sidebarRadiusDp: Int,
    val borderStrengthPercent: Int,
    val elevationPercent: Int,
    val glassOpacityPercent: Int,
    val liquidGlassTintStrength: Int,
    val fontScaleEnabled: Boolean,
    val fontScale: Float,
    val uiFontStyle: String,
    val floatingNavBar: Boolean,
    val liquidGlassMode: String,
    val liquidGlassNavEnabled: Boolean,
    val liquidGlassBlurEnabled: Boolean,
    val liquidGlassNavLabelMode: String,
    val appPopupStyle: String = AppThemeConfig.POPUP_AUTO,
    val appPopupMaterial: String = AppThemeConfig.MATERIAL_FOLLOW,
    val readerPopupStyle: String = AppThemeConfig.POPUP_AUTO,
    val readerMaterialStyle: String = AppThemeConfig.MATERIAL_FOLLOW,
    val readerGlassOpacityPercent: Int = 82,
) {
    val glassPanelsEnabled: Boolean get() = liquidGlassNavEnabled

    val appModernPopupsEnabled: Boolean
        get() = when (appPopupStyle) {
            AppThemeConfig.POPUP_SHEET -> true
            AppThemeConfig.POPUP_CLASSIC -> false
            else -> glassPanelsEnabled
        }

    val effectiveAppPopupMaterial: String
        get() = when (appPopupMaterial) {
            AppThemeConfig.MATERIAL_SOLID,
            AppThemeConfig.MATERIAL_FROSTED,
            AppThemeConfig.MATERIAL_LIQUID,
            -> appPopupMaterial
            else -> when (liquidGlassMode) {
                AppThemeConfig.LIQUID_NONE -> AppThemeConfig.MATERIAL_SOLID
                AppThemeConfig.LIQUID_ULTRA -> AppThemeConfig.MATERIAL_LIQUID
                else -> AppThemeConfig.MATERIAL_FROSTED
            }
        }

    val readerModernPopupsEnabled: Boolean
        get() = when (readerPopupStyle) {
            AppThemeConfig.POPUP_SHEET -> true
            AppThemeConfig.POPUP_CLASSIC -> false
            else -> appModernPopupsEnabled
        }

    val effectiveReaderMaterial: String
        get() = when (readerMaterialStyle) {
            AppThemeConfig.MATERIAL_SOLID,
            AppThemeConfig.MATERIAL_FROSTED,
            AppThemeConfig.MATERIAL_LIQUID,
            -> readerMaterialStyle
            else -> effectiveAppPopupMaterial
        }

    val effectiveReaderGlassOpacityPercent: Int
        get() = if (readerMaterialStyle == AppThemeConfig.MATERIAL_FOLLOW) glassOpacityPercent else readerGlassOpacityPercent
}
