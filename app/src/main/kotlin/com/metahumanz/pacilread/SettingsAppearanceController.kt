package com.metahumanz.pacilread

import com.metahumanz.pacilread.ui.HomeControls
import com.metahumanz.pacilread.ui.bindMenu
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import com.metahumanz.pacilread.reader.modern.theme.ReaderDisplayModeHelper
import com.metahumanz.pacilread.storage.SettingsStore
import com.metahumanz.pacilread.theme.AppThemeConfig
import com.metahumanz.pacilread.theme.AppThemePresetRecord
import com.metahumanz.pacilread.theme.AppThemeStylist
import com.metahumanz.pacilread.theme.AppThemeTokens
import com.metahumanz.pacilread.theme.DynamicPaletteEngine
import com.metahumanz.pacilread.theme.ThemeBridgeSyncHelper
import com.metahumanz.pacilread.theme.ThemeModeHelper
import com.metahumanz.pacilread.ui.HsvColorPlaneView
import com.metahumanz.pacilread.ui.PacilMiniScreenView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 原生设置页「个性化与显示」卡片控制器。
 *
 * 将全部高频外观配置（预览、深浅/纯黑、4 套经典风格、精选色板与 HCT 算法、
 * 悬浮/停靠底栏、液态玻璃档位、阅读器主题与双向同步、界面字体与缩放）直接平铺在
 * PacilRead 原生 `bg_app_card` 中，高阶细调与主题方案在同卡片内原地折叠展开，零额外跳转页。
 */
internal class SettingsAppearanceController(
    private val activity: Activity,
    private val settingsStore: SettingsStore,
    private val onThemeChanged: (requiresRecreate: Boolean) -> Unit,
) {
    private val miniScreen: PacilMiniScreenView? = activity.findViewById(R.id.preview_settings_mini_screen)
    private val previewAa: TextView? = activity.findViewById(R.id.text_appearance_preview_aa)
    private val previewFont: TextView? = activity.findViewById(R.id.text_appearance_preview_font)
    private val summaryText: TextView? = activity.findViewById(R.id.text_appearance_summary)
    private val resetButton: Button? = activity.findViewById(R.id.button_appearance_reset)

    private val modeSystemBtn: Button? = activity.findViewById(R.id.button_app_theme_system)
    private val modeLightBtn: Button? = activity.findViewById(R.id.button_app_theme_light)
    private val modeDarkBtn: Button? = activity.findViewById(R.id.button_app_theme_dark)
    private val pureBlackCheck: CheckBox? = activity.findViewById(R.id.check_appearance_pure_black)

    private val lightYaobaiBtn: Button? = activity.findViewById(R.id.button_light_style_yaobai)
    private val lightYunbaiBtn: Button? = activity.findViewById(R.id.button_light_style_yunbai)
    private val darkYemuBtn: Button? = activity.findViewById(R.id.button_dark_style_yemu)
    private val darkJiyeBtn: Button? = activity.findViewById(R.id.button_dark_style_jiye)

    private val swatchesContainer: LinearLayout? = activity.findViewById(R.id.layout_appearance_swatches)
    private val schemeSpinner: Spinner? = activity.findViewById(R.id.spinner_appearance_scheme)

    private val navFloatingBtn: Button? = activity.findViewById(R.id.button_nav_style_floating)
    private val navDockedBtn: Button? = activity.findViewById(R.id.button_nav_style_docked)
    private val glassNoneBtn: Button? = activity.findViewById(R.id.button_liquid_glass_none)
    private val glassStandardBtn: Button? = activity.findViewById(R.id.button_liquid_glass_standard)
    private val glassUltraBtn: Button? = activity.findViewById(R.id.button_liquid_glass_ultra)
    private val glassDockedHint: TextView? = activity.findViewById(R.id.text_liquid_glass_docked_hint)
    private val glassOpacityText: TextView? = activity.findViewById(R.id.text_glass_opacity)
    private val glassOpacitySeek: SeekBar? = activity.findViewById(R.id.seek_glass_opacity)

    private val appPopupAutoBtn: Button? = activity.findViewById(R.id.button_app_popup_auto)
    private val appPopupSheetBtn: Button? = activity.findViewById(R.id.button_app_popup_sheet)
    private val appPopupClassicBtn: Button? = activity.findViewById(R.id.button_app_popup_classic)
    private val appPopupHint: TextView? = activity.findViewById(R.id.text_app_popup_hint)
    private val appMaterialFollowBtn: Button? = activity.findViewById(R.id.button_app_material_follow)
    private val appMaterialSolidBtn: Button? = activity.findViewById(R.id.button_app_material_solid)
    private val appMaterialFrostedBtn: Button? = activity.findViewById(R.id.button_app_material_frosted)
    private val appMaterialLiquidBtn: Button? = activity.findViewById(R.id.button_app_material_liquid)
    private val appMaterialHint: TextView? = activity.findViewById(R.id.text_app_material_hint)

    private val readerFollowAppBtn: Button? = activity.findViewById(R.id.button_reader_theme_follow_app)
    private val readerSystemBtn: Button? = activity.findViewById(R.id.button_reader_theme_system)
    private val readerLightBtn: Button? = activity.findViewById(R.id.button_reader_theme_light)
    private val readerDarkBtn: Button? = activity.findViewById(R.id.button_reader_theme_dark)
    private val syncAppToReaderBtn: Button? = activity.findViewById(R.id.button_sync_app_to_reader)
    private val syncReaderToAppBtn: Button? = activity.findViewById(R.id.button_sync_reader_to_app)
    private val readerMaterialFollowBtn: Button? = activity.findViewById(R.id.button_reader_material_follow)
    private val readerMaterialSolidBtn: Button? = activity.findViewById(R.id.button_reader_material_solid)
    private val readerMaterialFrostedBtn: Button? = activity.findViewById(R.id.button_reader_material_frosted)
    private val readerMaterialLiquidBtn: Button? = activity.findViewById(R.id.button_reader_material_liquid)
    private val readerMaterialHint: TextView? = activity.findViewById(R.id.text_reader_material_hint)
    private val readerGlassOpacityText: TextView? = activity.findViewById(R.id.text_reader_glass_opacity)
    private val readerGlassOpacitySeek: SeekBar? = activity.findViewById(R.id.seek_reader_glass_opacity)
    private val readerPopupAutoBtn: Button? = activity.findViewById(R.id.button_reader_popup_auto)
    private val readerPopupSheetBtn: Button? = activity.findViewById(R.id.button_reader_popup_sheet)
    private val readerPopupClassicBtn: Button? = activity.findViewById(R.id.button_reader_popup_classic)
    private val readerPopupHint: TextView? = activity.findViewById(R.id.text_reader_popup_hint)

    private val fontSystemBtn: Button? = activity.findViewById(R.id.button_ui_font_system)
    private val fontSansBtn: Button? = activity.findViewById(R.id.button_ui_font_sans)
    private val fontSerifBtn: Button? = activity.findViewById(R.id.button_ui_font_serif)
    private val fontMonoBtn: Button? = activity.findViewById(R.id.button_ui_font_mono)
    private val fontScaleCheck: CheckBox? = activity.findViewById(R.id.check_appearance_font_scale)
    private val fontScaleLayout: View? = activity.findViewById(R.id.layout_appearance_font_scale)
    private val fontScaleValueText: TextView? = activity.findViewById(R.id.text_appearance_font_scale_value)
    private val fontScaleSeek: SeekBar? = activity.findViewById(R.id.seek_appearance_font_scale)

    private val navLabelBothBtn: Button? = activity.findViewById(R.id.button_nav_label_both)
    private val navLabelIconsBtn: Button? = activity.findViewById(R.id.button_nav_label_icons)
    private val navLabelTextBtn: Button? = activity.findViewById(R.id.button_nav_label_text)

    private val surfaceFilledBtn: Button? = activity.findViewById(R.id.button_surface_filled)
    private val surfaceOutlinedBtn: Button? = activity.findViewById(R.id.button_surface_outlined)
    private val surfaceFrostedBtn: Button? = activity.findViewById(R.id.button_surface_frosted)
    private val surfaceLiquidBtn: Button? = activity.findViewById(R.id.button_surface_liquid)

    private val cornerSharpBtn: Button? = activity.findViewById(R.id.button_corner_sharp)
    private val cornerCompactBtn: Button? = activity.findViewById(R.id.button_corner_compact)
    private val cornerRoundedBtn: Button? = activity.findViewById(R.id.button_corner_rounded)
    private val cornerPillBtn: Button? = activity.findViewById(R.id.button_corner_pill)
    private val cornerCustomBtn: Button? = activity.findViewById(R.id.button_corner_custom)

    private val advancedSlidersContainer: LinearLayout? = activity.findViewById(R.id.layout_appearance_advanced_sliders)
    private val presetSaveBtn: Button? = activity.findViewById(R.id.button_preset_save)
    private val presetImportBtn: Button? = activity.findViewById(R.id.button_preset_import)
    private val presetExportBtn: Button? = activity.findViewById(R.id.button_preset_export)
    private val savedPresetsContainer: LinearLayout? = activity.findViewById(R.id.layout_saved_theme_presets)

    private var binding = false
    private var glassPreviewConfig: AppThemeConfig? = null
    private var glassPreviewTokens: AppThemeTokens? = null
    private val schemeKeys = AppThemeConfig.ALL_SCHEMES

    init {
        setupSchemeSpinner()
        setupListeners()
        bindValues()
    }

    fun bindValues() {
        val config = settingsStore.getAppThemeConfig()
        val tokens = ThemeModeHelper.resolveAppTokens(activity)
        binding = true

        activity.findViewById<com.metahumanz.pacilread.ui.SettingsPages>(R.id.settings_pages).applyPalette(tokens)

        // 顶部实时微缩预览
        miniScreen?.configureInteractive(tokens, config.floatingNavBar, config.isLiquidGlassActiveOnNav)
        val light = DynamicPaletteEngine.resolveTokens(config, false, tokens.primarySeed)
        val dark = DynamicPaletteEngine.resolveTokens(config, true, tokens.primarySeed)
        val floating = config.floatingNavBar
        val glass = config.isLiquidGlassActiveOnNav
        fun thumb(id: Int, button: Button?) = activity.findViewById<PacilMiniScreenView>(id).apply {
            setOnClickListener { button?.performClick() }
        }
        thumb(R.id.thumb_auto, modeSystemBtn).configureSplitThumb(light, dark, floating, glass)
        thumb(R.id.thumb_light, modeLightBtn).configureThumb(light, floating, glass)
        thumb(R.id.thumb_dark, modeDarkBtn).configureThumb(dark, floating, glass)
        thumb(R.id.thumb_floating, navFloatingBtn).configureThumb(tokens, true, config.liquidGlassMode != AppThemeConfig.LIQUID_NONE)
        thumb(R.id.thumb_docked, navDockedBtn).configureThumb(tokens, false, false)
        thumb(R.id.thumb_solid, glassNoneBtn).configureThumb(tokens, true, false)
        thumb(R.id.thumb_standard, glassStandardBtn)
        thumb(R.id.thumb_ultra, glassUltraBtn)
        glassPreviewConfig = config
        glassPreviewTokens = tokens
        previewGlass(config, tokens)
        val font = AppThemeStylist.resolveTypefaceFamily(tokens.uiFontStyle)
        previewAa?.typeface = Typeface.create(font, Typeface.BOLD)
        previewFont?.text = AppThemeConfig.fontStyleDisplayName(config.uiFontStyle)
        summaryText?.text = buildSummary(config, tokens)
        summaryText?.setTextColor(tokens.textSecondary)
        activity.findViewById<TextView>(R.id.text_appearance_preview_hint).setTextColor(tokens.textSecondary)
        glassDockedHint?.setTextColor(tokens.textSecondary)
        appPopupHint?.setTextColor(tokens.textSecondary)
        appMaterialHint?.setTextColor(tokens.textSecondary)
        readerMaterialHint?.setTextColor(tokens.textSecondary)
        readerPopupHint?.setTextColor(tokens.textSecondary)

        val isDefault = config.classicPaletteLocked &&
            config.basePresetId == AppThemeConfig.PRESET_YUNBAI &&
            config.themeMode == AppThemeConfig.MODE_SYSTEM &&
            !config.pureBlack &&
            !config.useDynamicColor &&
            config.floatingNavBar &&
            config.liquidGlassMode == AppThemeConfig.LIQUID_STANDARD &&
            config.appPopupStyle == AppThemeConfig.POPUP_AUTO &&
            config.appPopupMaterial == AppThemeConfig.MATERIAL_FOLLOW &&
            config.readerPopupStyle == AppThemeConfig.POPUP_AUTO &&
            config.readerMaterialStyle == AppThemeConfig.MATERIAL_FOLLOW &&
            config.readerGlassOpacityPercent == 82 &&
            !config.fontScaleEnabled
        resetButton?.visibility = if (isDefault) View.GONE else View.VISIBLE

        // 应用主题模式与纯黑
        AppUiUtils.styleToggleButton(activity, modeSystemBtn, config.themeMode == AppThemeConfig.MODE_SYSTEM)
        AppUiUtils.styleToggleButton(activity, modeLightBtn, config.themeMode == AppThemeConfig.MODE_LIGHT)
        AppUiUtils.styleToggleButton(activity, modeDarkBtn, config.themeMode == AppThemeConfig.MODE_DARK)
        pureBlackCheck?.isChecked = config.pureBlack

        // 经典四风格
        AppUiUtils.styleToggleButton(activity, lightYaobaiBtn, config.classicPaletteLocked && config.basePresetId == AppThemeConfig.PRESET_YAOBAI)
        AppUiUtils.styleToggleButton(activity, lightYunbaiBtn, config.classicPaletteLocked && config.basePresetId == AppThemeConfig.PRESET_YUNBAI)
        AppUiUtils.styleToggleButton(activity, darkYemuBtn, config.classicPaletteLocked && config.basePresetId == AppThemeConfig.PRESET_YEMU)
        AppUiUtils.styleToggleButton(activity, darkJiyeBtn, config.classicPaletteLocked && config.basePresetId == AppThemeConfig.PRESET_JIYE)

        // 色板与算法下拉
        renderSwatches(config, tokens)
        val schemeIdx = schemeKeys.indexOf(config.schemeVariant).coerceAtLeast(0)
        schemeSpinner?.setSelection(if (config.classicPaletteLocked) 0 else schemeIdx + 1)

        // 导航栏与液态玻璃
        AppUiUtils.styleToggleButton(activity, navFloatingBtn, config.floatingNavBar)
        AppUiUtils.styleToggleButton(activity, navDockedBtn, !config.floatingNavBar)
        AppUiUtils.styleToggleButton(activity, glassNoneBtn, config.liquidGlassMode == AppThemeConfig.LIQUID_NONE)
        AppUiUtils.styleToggleButton(activity, glassStandardBtn, config.liquidGlassMode == AppThemeConfig.LIQUID_STANDARD)
        AppUiUtils.styleToggleButton(activity, glassUltraBtn, config.liquidGlassMode == AppThemeConfig.LIQUID_ULTRA)
        activity.findViewById<View>(R.id.glass_material_choices).visibility = if (floating) View.VISIBLE else View.GONE
        navLabelBothBtn?.visibility = if (floating) View.VISIBLE else View.GONE
        val showAppOpacity = glass ||
            config.appPopupMaterial == AppThemeConfig.MATERIAL_FROSTED ||
            config.appPopupMaterial == AppThemeConfig.MATERIAL_LIQUID
        glassOpacitySeek?.visibility = if (showAppOpacity) View.VISIBLE else View.GONE
        glassOpacityText?.visibility = if (showAppOpacity) View.VISIBLE else View.GONE
        glassDockedHint?.visibility = if (!config.floatingNavBar) View.VISIBLE else View.GONE

        glassOpacityText?.text = "玻璃不透明度：${config.glassOpacityPercent}%"
        glassOpacitySeek?.progress = (config.glassOpacityPercent - 20).coerceIn(0, 80)

        // 应用弹窗与材质
        AppUiUtils.styleToggleButton(activity, appPopupAutoBtn, config.appPopupStyle == AppThemeConfig.POPUP_AUTO)
        AppUiUtils.styleToggleButton(activity, appPopupSheetBtn, config.appPopupStyle == AppThemeConfig.POPUP_SHEET)
        AppUiUtils.styleToggleButton(activity, appPopupClassicBtn, config.appPopupStyle == AppThemeConfig.POPUP_CLASSIC)
        AppUiUtils.styleToggleButton(activity, appMaterialFollowBtn, config.appPopupMaterial == AppThemeConfig.MATERIAL_FOLLOW)
        AppUiUtils.styleToggleButton(activity, appMaterialSolidBtn, config.appPopupMaterial == AppThemeConfig.MATERIAL_SOLID)
        AppUiUtils.styleToggleButton(activity, appMaterialFrostedBtn, config.appPopupMaterial == AppThemeConfig.MATERIAL_FROSTED)
        AppUiUtils.styleToggleButton(activity, appMaterialLiquidBtn, config.appPopupMaterial == AppThemeConfig.MATERIAL_LIQUID)
        appPopupHint?.text = "当前：${if (tokens.appModernPopupsEnabled) "灵动浮窗（底部面板与锚定动作菜单）" else "经典弹窗（居中对话框）"}"
        appMaterialHint?.text = "当前：${AppThemeConfig.materialStyleDisplayName(tokens.effectiveAppPopupMaterial)}（应用于书架与设置菜单、面板和对话框）"

        // 阅读界面主题、材质与弹窗
        AppUiUtils.styleToggleButton(activity, readerFollowAppBtn, config.readerUiThemeMode == AppThemeConfig.READER_MODE_FOLLOW_APP)
        AppUiUtils.styleToggleButton(activity, readerSystemBtn, config.readerUiThemeMode == AppThemeConfig.MODE_SYSTEM)
        AppUiUtils.styleToggleButton(activity, readerLightBtn, config.readerUiThemeMode == AppThemeConfig.MODE_LIGHT)
        AppUiUtils.styleToggleButton(activity, readerDarkBtn, config.readerUiThemeMode == AppThemeConfig.MODE_DARK)
        AppUiUtils.styleToggleButton(activity, readerMaterialFollowBtn, config.readerMaterialStyle == AppThemeConfig.MATERIAL_FOLLOW)
        AppUiUtils.styleToggleButton(activity, readerMaterialSolidBtn, config.readerMaterialStyle == AppThemeConfig.MATERIAL_SOLID)
        AppUiUtils.styleToggleButton(activity, readerMaterialFrostedBtn, config.readerMaterialStyle == AppThemeConfig.MATERIAL_FROSTED)
        AppUiUtils.styleToggleButton(activity, readerMaterialLiquidBtn, config.readerMaterialStyle == AppThemeConfig.MATERIAL_LIQUID)
        val showReaderOpacity = config.readerMaterialStyle == AppThemeConfig.MATERIAL_FROSTED ||
            config.readerMaterialStyle == AppThemeConfig.MATERIAL_LIQUID
        readerGlassOpacityText?.visibility = if (showReaderOpacity) View.VISIBLE else View.GONE
        readerGlassOpacitySeek?.visibility = if (showReaderOpacity) View.VISIBLE else View.GONE
        readerGlassOpacityText?.text = "阅读玻璃不透明度：${config.readerGlassOpacityPercent}%"
        readerGlassOpacitySeek?.progress = (config.readerGlassOpacityPercent - 20).coerceIn(0, 80)
        AppUiUtils.styleToggleButton(activity, readerPopupAutoBtn, config.readerPopupStyle == AppThemeConfig.POPUP_AUTO)
        AppUiUtils.styleToggleButton(activity, readerPopupSheetBtn, config.readerPopupStyle == AppThemeConfig.POPUP_SHEET)
        AppUiUtils.styleToggleButton(activity, readerPopupClassicBtn, config.readerPopupStyle == AppThemeConfig.POPUP_CLASSIC)
        readerMaterialHint?.text = if (config.readerMaterialStyle == AppThemeConfig.MATERIAL_FOLLOW) {
            "当前跟随应用：${AppThemeConfig.materialStyleDisplayName(tokens.effectiveReaderMaterial)}（不透明度 ${tokens.effectiveReaderGlassOpacityPercent}%）"
        } else {
            "当前独立设置：${AppThemeConfig.materialStyleDisplayName(tokens.effectiveReaderMaterial)}"
        }
        readerPopupHint?.text = "当前：${if (tokens.readerModernPopupsEnabled) "灵动浮窗（书架同款单列菜单与底部面板）" else "经典弹窗（2×3 网格菜单与居中对话框）"}"

        // 字体与缩放
        AppUiUtils.styleToggleButton(activity, fontSystemBtn, config.uiFontStyle == AppThemeConfig.FONT_SYSTEM)
        AppUiUtils.styleToggleButton(activity, fontSansBtn, config.uiFontStyle == AppThemeConfig.FONT_SANS)
        AppUiUtils.styleToggleButton(activity, fontSerifBtn, config.uiFontStyle == AppThemeConfig.FONT_SERIF)
        AppUiUtils.styleToggleButton(activity, fontMonoBtn, config.uiFontStyle == AppThemeConfig.FONT_MONO)
        fontScaleCheck?.isChecked = config.fontScaleEnabled
        fontScaleLayout?.visibility = if (config.fontScaleEnabled) View.VISIBLE else View.GONE
        val scalePct = (config.fontScale * 100f).roundToInt()
        fontScaleValueText?.text = "当前字号缩放：${scalePct}%（不影响阅读正文）"
        fontScaleSeek?.progress = ((config.fontScale - 0.85f) / 0.05f).roundToInt().coerceIn(0, 9)

        AppUiUtils.styleToggleButton(activity, navLabelBothBtn, config.effectiveNavLabelMode == AppThemeConfig.NAV_LABEL_BOTH)
        AppUiUtils.styleToggleButton(activity, navLabelIconsBtn, config.effectiveNavLabelMode == AppThemeConfig.NAV_LABEL_ICONS)
        AppUiUtils.styleToggleButton(activity, navLabelTextBtn, config.effectiveNavLabelMode == AppThemeConfig.NAV_LABEL_TEXT)
        AppUiUtils.styleToggleButton(activity, surfaceFilledBtn, config.surfaceStyle == AppThemeConfig.SURFACE_FILLED)
        AppUiUtils.styleToggleButton(activity, surfaceOutlinedBtn, config.surfaceStyle == AppThemeConfig.SURFACE_OUTLINED)
        AppUiUtils.styleToggleButton(activity, surfaceFrostedBtn, config.surfaceStyle == AppThemeConfig.SURFACE_FROSTED)
        AppUiUtils.styleToggleButton(activity, surfaceLiquidBtn, config.surfaceStyle == AppThemeConfig.SURFACE_LIQUID)
        AppUiUtils.styleToggleButton(activity, cornerSharpBtn, config.cornerPreset == AppThemeConfig.CORNER_SHARP)
        AppUiUtils.styleToggleButton(activity, cornerCompactBtn, config.cornerPreset == AppThemeConfig.CORNER_COMPACT)
        AppUiUtils.styleToggleButton(activity, cornerRoundedBtn, config.cornerPreset == AppThemeConfig.CORNER_ROUNDED)
        AppUiUtils.styleToggleButton(activity, cornerPillBtn, config.cornerPreset == AppThemeConfig.CORNER_PILL)
        AppUiUtils.styleToggleButton(activity, cornerCustomBtn, config.cornerPreset == AppThemeConfig.CORNER_CUSTOM)
        renderAdvancedSliders(config, tokens)
        renderSavedPresets(tokens)

        binding = false
    }

    private fun previewGlass(config: AppThemeConfig, tokens: AppThemeTokens) {
        // Only update the preview while dragging. Rebuilding the entire form would
        // detach the SeekBar from its active pointer.
        fun draw(id: Int, mode: String) {
            val fill = DynamicPaletteEngine.glassFill(config.copy(liquidGlassMode = mode),
                tokens.isDark, tokens.surfaceContainerHighest, tokens.primary)
            if (config.isLiquidGlassActiveOnNav && mode == config.liquidGlassMode) {
                activity.findViewById<com.metahumanz.pacilread.ui.LiquidGlassNavBarView>(R.id.bottom_navigation)
                    ?.previewGlassFill(fill)
            }
            activity.findViewById<PacilMiniScreenView>(id)
                .configureThumb(tokens.copy(liquidGlassBase = fill), true, true)
        }
        draw(R.id.thumb_standard, AppThemeConfig.LIQUID_STANDARD)
        draw(R.id.thumb_ultra, AppThemeConfig.LIQUID_ULTRA)
    }

    private fun setupSchemeSpinner() {
        val labels = ArrayList<String>(schemeKeys.size + 1).apply {
            add("配色风格：经典原味（跟随风格预设）")
            for (key in schemeKeys) add("配色风格：${AppThemeConfig.schemeDisplayName(key)}")
        }
        schemeSpinner?.bindMenu(activity, labels.toTypedArray())
        schemeSpinner?.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (binding) return
                if (position == 0) {
                    updateConfig { it.copy(classicPaletteLocked = true) }
                } else {
                    val key = schemeKeys.getOrNull(position - 1) ?: return
                    updateConfig { it.copy(schemeVariant = key, classicPaletteLocked = false) }
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun setupListeners() {
        resetButton?.setOnClickListener {
            updateConfig {
                AppThemeConfig.presetYunbai().copy(
                    classicPaletteLocked = true,
                    themeMode = AppThemeConfig.MODE_SYSTEM,
                    readerUiThemeMode = it.readerUiThemeMode,
                    floatingNavBar = true,
                    liquidGlassMode = AppThemeConfig.LIQUID_STANDARD,
                    appPopupStyle = AppThemeConfig.POPUP_AUTO,
                    appPopupMaterial = AppThemeConfig.MATERIAL_FOLLOW,
                    readerPopupStyle = AppThemeConfig.POPUP_AUTO,
                    readerMaterialStyle = AppThemeConfig.MATERIAL_FOLLOW,
                    readerGlassOpacityPercent = 82,
                    fontScaleEnabled = false,
                    fontScale = 1.0f,
                )
            }
            AppUiUtils.showToast(activity, "已重置为默认云白外观")
        }

        modeSystemBtn?.setOnClickListener { updateConfig { it.copy(themeMode = AppThemeConfig.MODE_SYSTEM) } }
        modeLightBtn?.setOnClickListener { updateConfig { it.copy(themeMode = AppThemeConfig.MODE_LIGHT) } }
        modeDarkBtn?.setOnClickListener { updateConfig { it.copy(themeMode = AppThemeConfig.MODE_DARK) } }
        activity.findViewById<CheckBox>(R.id.check_classic_icon)?.apply {
            val launcher = LauncherIcon(activity)
            isChecked = launcher.isClassic
            setOnClickListener {
                try {
                    launcher.select(isChecked)
                    AppUiUtils.showToast(activity, "已切换图标，桌面可能稍后刷新")
                } catch (_: RuntimeException) {
                    isChecked = launcher.isClassic
                    AppUiUtils.showToast(activity, "无法切换桌面图标，请稍后重试")
                }
            }
        }
        pureBlackCheck?.setOnCheckedChangeListener { _, checked ->
            if (!binding) updateConfig { it.copy(pureBlack = checked, classicPaletteLocked = if (checked) false else it.classicPaletteLocked) }
        }

        lightYaobaiBtn?.setOnClickListener {
            updateConfig { it.applyBuiltInPreset(AppThemeConfig.PRESET_YAOBAI).copy(themeMode = AppThemeConfig.MODE_LIGHT) }
        }
        lightYunbaiBtn?.setOnClickListener {
            updateConfig { it.applyBuiltInPreset(AppThemeConfig.PRESET_YUNBAI).copy(themeMode = AppThemeConfig.MODE_LIGHT) }
        }
        darkYemuBtn?.setOnClickListener {
            updateConfig { it.applyBuiltInPreset(AppThemeConfig.PRESET_YEMU).copy(themeMode = AppThemeConfig.MODE_DARK) }
        }
        darkJiyeBtn?.setOnClickListener {
            updateConfig { it.applyBuiltInPreset(AppThemeConfig.PRESET_JIYE).copy(themeMode = AppThemeConfig.MODE_DARK) }
        }

        navFloatingBtn?.setOnClickListener { updateConfig { it.copy(floatingNavBar = true) } }
        navDockedBtn?.setOnClickListener { updateConfig { it.copy(floatingNavBar = false) } }
        glassNoneBtn?.setOnClickListener { updateConfig { it.copy(liquidGlassMode = AppThemeConfig.LIQUID_NONE) } }
        glassStandardBtn?.setOnClickListener { updateConfig { it.copy(liquidGlassMode = AppThemeConfig.LIQUID_STANDARD) } }
        glassUltraBtn?.setOnClickListener { updateConfig { it.copy(liquidGlassMode = AppThemeConfig.LIQUID_ULTRA) } }

        glassOpacitySeek?.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val value = (progress + 20).coerceIn(20, 100)
                glassOpacityText?.text = "玻璃不透明度：${value}%"
                val config = glassPreviewConfig ?: return
                val tokens = glassPreviewTokens ?: return
                previewGlass(config.copy(glassOpacityPercent = value), tokens)
            }

            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) {
                val value = ((sb?.progress ?: 62) + 20).coerceIn(20, 100)
                updateConfig { it.copy(glassOpacityPercent = value) }
            }
        })

        readerFollowAppBtn?.setOnClickListener { updateConfig { it.copy(readerUiThemeMode = AppThemeConfig.READER_MODE_FOLLOW_APP) } }
        readerSystemBtn?.setOnClickListener { updateConfig { it.copy(readerUiThemeMode = AppThemeConfig.MODE_SYSTEM) } }
        readerLightBtn?.setOnClickListener { updateConfig { it.copy(readerUiThemeMode = AppThemeConfig.MODE_LIGHT) } }
        readerDarkBtn?.setOnClickListener { updateConfig { it.copy(readerUiThemeMode = AppThemeConfig.MODE_DARK) } }

        appPopupAutoBtn?.setOnClickListener { updateConfig { it.copy(appPopupStyle = AppThemeConfig.POPUP_AUTO) } }
        appPopupSheetBtn?.setOnClickListener { updateConfig { it.copy(appPopupStyle = AppThemeConfig.POPUP_SHEET) } }
        appPopupClassicBtn?.setOnClickListener { updateConfig { it.copy(appPopupStyle = AppThemeConfig.POPUP_CLASSIC) } }
        appMaterialFollowBtn?.setOnClickListener { updateConfig { it.copy(appPopupMaterial = AppThemeConfig.MATERIAL_FOLLOW) } }
        appMaterialSolidBtn?.setOnClickListener { updateConfig { it.copy(appPopupMaterial = AppThemeConfig.MATERIAL_SOLID) } }
        appMaterialFrostedBtn?.setOnClickListener { updateConfig { it.copy(appPopupMaterial = AppThemeConfig.MATERIAL_FROSTED) } }
        appMaterialLiquidBtn?.setOnClickListener { updateConfig { it.copy(appPopupMaterial = AppThemeConfig.MATERIAL_LIQUID) } }

        readerMaterialFollowBtn?.setOnClickListener { updateConfig { it.copy(readerMaterialStyle = AppThemeConfig.MATERIAL_FOLLOW) } }
        readerMaterialSolidBtn?.setOnClickListener { updateConfig { it.copy(readerMaterialStyle = AppThemeConfig.MATERIAL_SOLID) } }
        readerMaterialFrostedBtn?.setOnClickListener { updateConfig { it.copy(readerMaterialStyle = AppThemeConfig.MATERIAL_FROSTED) } }
        readerMaterialLiquidBtn?.setOnClickListener { updateConfig { it.copy(readerMaterialStyle = AppThemeConfig.MATERIAL_LIQUID) } }
        readerGlassOpacitySeek?.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val value = (progress + 20).coerceIn(20, 100)
                readerGlassOpacityText?.text = "阅读玻璃不透明度：${value}%"
            }

            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) {
                val value = ((sb?.progress ?: 62) + 20).coerceIn(20, 100)
                updateConfig { it.copy(readerGlassOpacityPercent = value) }
            }
        })
        readerPopupAutoBtn?.setOnClickListener { updateConfig { it.copy(readerPopupStyle = AppThemeConfig.POPUP_AUTO) } }
        readerPopupSheetBtn?.setOnClickListener { updateConfig { it.copy(readerPopupStyle = AppThemeConfig.POPUP_SHEET) } }
        readerPopupClassicBtn?.setOnClickListener { updateConfig { it.copy(readerPopupStyle = AppThemeConfig.POPUP_CLASSIC) } }

        syncAppToReaderBtn?.setOnClickListener { handleSyncAppToReader() }
        syncReaderToAppBtn?.setOnClickListener { handleSyncReaderToApp() }

        fontSystemBtn?.setOnClickListener { updateConfig { it.copy(uiFontStyle = AppThemeConfig.FONT_SYSTEM) } }
        fontSansBtn?.setOnClickListener { updateConfig { it.copy(uiFontStyle = AppThemeConfig.FONT_SANS) } }
        fontSerifBtn?.setOnClickListener { updateConfig { it.copy(uiFontStyle = AppThemeConfig.FONT_SERIF) } }
        fontMonoBtn?.setOnClickListener { updateConfig { it.copy(uiFontStyle = AppThemeConfig.FONT_MONO) } }

        fontScaleCheck?.setOnCheckedChangeListener { _, checked ->
            if (!binding) updateConfig(requiresRecreate = true) { it.copy(fontScaleEnabled = checked) }
        }
        fontScaleSeek?.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val pct = ((0.85f + progress * 0.05f) * 100f).roundToInt()
                fontScaleValueText?.text = "当前字号缩放：${pct}%（不影响阅读正文）"
            }

            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) {
                val scale = 0.85f + (sb?.progress ?: 3) * 0.05f
                updateConfig(requiresRecreate = true) { it.copy(fontScale = scale) }
            }
        })


        navLabelBothBtn?.setOnClickListener { updateConfig { it.copy(liquidGlassNavLabelMode = AppThemeConfig.NAV_LABEL_BOTH) } }
        navLabelIconsBtn?.setOnClickListener { updateConfig { it.copy(liquidGlassNavLabelMode = AppThemeConfig.NAV_LABEL_ICONS) } }
        navLabelTextBtn?.setOnClickListener { updateConfig { it.copy(liquidGlassNavLabelMode = AppThemeConfig.NAV_LABEL_TEXT) } }

        surfaceFilledBtn?.setOnClickListener { updateConfig { it.copy(surfaceStyle = AppThemeConfig.SURFACE_FILLED) } }
        surfaceOutlinedBtn?.setOnClickListener { updateConfig { it.copy(surfaceStyle = AppThemeConfig.SURFACE_OUTLINED) } }
        surfaceFrostedBtn?.setOnClickListener { updateConfig { it.copy(surfaceStyle = AppThemeConfig.SURFACE_FROSTED) } }
        surfaceLiquidBtn?.setOnClickListener { updateConfig { it.copy(surfaceStyle = AppThemeConfig.SURFACE_LIQUID) } }

        cornerSharpBtn?.setOnClickListener { updateConfig { it.withCornerPreset(AppThemeConfig.CORNER_SHARP) } }
        cornerCompactBtn?.setOnClickListener { updateConfig { it.withCornerPreset(AppThemeConfig.CORNER_COMPACT) } }
        cornerRoundedBtn?.setOnClickListener { updateConfig { it.withCornerPreset(AppThemeConfig.CORNER_ROUNDED) } }
        cornerPillBtn?.setOnClickListener { updateConfig { it.withCornerPreset(AppThemeConfig.CORNER_PILL) } }
        cornerCustomBtn?.setOnClickListener { updateConfig { it.withCornerPreset(AppThemeConfig.CORNER_CUSTOM) } }

        presetSaveBtn?.setOnClickListener { promptSavePreset() }
        presetImportBtn?.setOnClickListener { promptImportPreset() }
        presetExportBtn?.setOnClickListener {
            val config = settingsStore.getAppThemeConfig()
            showExportDialog(AppThemePresetRecord.create("${AppThemeConfig.presetDisplayName(config.basePresetId)}方案", config))
        }
    }

    private fun updateConfig(
        requiresRecreate: Boolean = false,
        transform: (AppThemeConfig) -> AppThemeConfig,
    ) {
        val current = settingsStore.getAppThemeConfig()
        val next = transform(current).normalized()
        if (current == next) return
        val fontScaleChanged = current.fontScaleEnabled != next.fontScaleEnabled ||
            abs(current.fontScale - next.fontScale) >= 0.005f
        val oldStyle = ThemeModeHelper.resolveAppThemeResId(activity)
        settingsStore.saveAppThemeConfig(next)
        ThemeModeHelper.invalidateCache()
        bindValues()
        onThemeChanged(requiresRecreate || fontScaleChanged || oldStyle != ThemeModeHelper.resolveAppThemeResId(activity))
    }

    private fun buildSummary(config: AppThemeConfig, tokens: AppThemeTokens): String {
        val modeLabel = if (tokens.isPureBlack) "纯黑" else if (tokens.isDark) "深色" else "浅色"
        val styleLabel = if (tokens.classicPaletteLocked) {
            AppThemeConfig.presetDisplayName(tokens.basePresetId)
        } else {
            AppThemeConfig.schemeDisplayName(config.schemeVariant)
        }
        val navLabel = when {
            !config.floatingNavBar -> "停靠底栏"
            config.liquidGlassMode == AppThemeConfig.LIQUID_ULTRA -> "悬浮·极致液态玻璃"
            config.liquidGlassMode == AppThemeConfig.LIQUID_STANDARD -> "悬浮·标准液态玻璃"
            else -> "悬浮底栏"
        }
        return "$modeLabel · $styleLabel\n$navLabel"
    }

    private fun renderSwatches(config: AppThemeConfig, tokens: AppThemeTokens) {
        val host = swatchesContainer ?: return
        host.removeAllViews()
        val dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val dynamicSeed = ThemeModeHelper.resolveSystemDynamicSeedColor(activity) ?: AppThemeConfig.DEFAULT_PRIMARY_SEED

        val entries = ArrayList<SwatchItem>()
        entries.add(SwatchItem(color = null, displayColor = dynamicSeed, isCustom = false, enabled = dynamicSupported))
        for (c in DynamicPaletteEngine.BUILT_IN_SWATCHES) entries.add(SwatchItem(c, c, false, true))
        for (c in config.customSwatches) entries.add(SwatchItem(c, c, true, true))

        val columns = 6
        var row: LinearLayout? = null
        val total = entries.size + 1
        for (idx in 0 until total) {
            if (idx % columns == 0) {
                row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { if (idx > 0) topMargin = dp(6) }
                }
                host.addView(row)
            }
            val cell = FrameLayout(activity)
            if (idx < entries.size) {
                val item = entries[idx]
                val selected = if (item.color == null) {
                    config.useDynamicColor && dynamicSupported
                } else {
                    !config.useDynamicColor &&
                        (config.primarySeedColor or 0xFF000000.toInt()) == (item.color or 0xFF000000.toInt())
                }
                cell.addView(buildSwatchView(item, selected, tokens), FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER))
            } else {
                cell.addView(buildAddSwatchView(config, tokens), FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER))
            }
            row?.addView(cell, LinearLayout.LayoutParams(0, dp(42), 1f))
        }
        val rem = total % columns
        if (rem != 0) {
            repeat(columns - rem) { row?.addView(View(activity), LinearLayout.LayoutParams(0, dp(42), 1f)) }
        }
    }

    private fun buildSwatchView(item: SwatchItem, selected: Boolean, tokens: AppThemeTokens): View {
        val wrap = FrameLayout(activity).apply {
            if (tokens.glassPanelsEnabled) HomeControls.spring(this)
            alpha = if (item.enabled) 1f else 0.4f
            setOnClickListener {
                if (!item.enabled) {
                    AppUiUtils.showToast(activity, "壁纸动态取色需要 Android 12 及以上系统")
                    return@setOnClickListener
                }
                if (item.color == null) {
                    updateConfig { it.copy(useDynamicColor = true, classicPaletteLocked = false) }
                } else {
                    updateConfig { it.copy(useDynamicColor = false, classicPaletteLocked = false, primarySeedColor = item.color) }
                }
            }
            if (item.color != null) {
                setOnLongClickListener {
                    showSwatchActionDialog(it, item.color, item.isCustom)
                    true
                }
            }
        }
        if (selected) {
            wrap.addView(View(activity).apply {
                background = AppThemeStylist.createRoundedDrawable(0x00000000, item.displayColor, max(2, dp(2)), dp(999).toFloat())
            }, FrameLayout.LayoutParams(dp(38), dp(38), Gravity.CENTER))
        }
        wrap.addView(TextView(activity).apply {
            gravity = Gravity.CENTER
            text = if (selected) "✓" else ""
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (DynamicPaletteEngine.isDark(item.displayColor)) Color.WHITE else 0xFF141820.toInt())
            background = AppThemeStylist.createRoundedDrawable(
                fillColor = item.displayColor,
                strokeColor = if (tokens.isDark) 0x26FFFFFF else 0x1A000000,
                strokeWidthPx = max(1, dp(1)),
                radiusPx = dp(999).toFloat(),
            )
        }, FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER))
        if (item.color == null) {
            wrap.addView(TextView(activity).apply {
                gravity = Gravity.CENTER
                text = "自"
                textSize = 8f
                setTypeface(null, Typeface.BOLD)
                setTextColor(tokens.textPrimary)
                background = AppThemeStylist.createRoundedDrawable(tokens.appSurface, tokens.borderStrong, max(1, dp(1)), dp(999).toFloat())
            }, FrameLayout.LayoutParams(dp(16), dp(16), Gravity.BOTTOM or Gravity.END))
        }
        return wrap
    }

    private fun buildAddSwatchView(config: AppThemeConfig, tokens: AppThemeTokens): View = FrameLayout(activity).apply {
        if (tokens.glassPanelsEnabled) HomeControls.spring(this)
        setOnClickListener { showCustomColorDialog(config.primarySeedColor, editingColor = null) }
        addView(TextView(activity).apply {
            gravity = Gravity.CENTER
            text = "+"
            textSize = 16f
            setTextColor(tokens.textSecondary)
            background = AppThemeStylist.createRoundedDrawable(
                fillColor = if (tokens.isDark) tokens.appSurfaceRaised else tokens.appSurfaceSecondary,
                strokeColor = tokens.border,
                strokeWidthPx = max(1, dp(1)),
                radiusPx = dp(999).toFloat(),
            )
        }, FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER))
    }

    private fun showSwatchActionDialog(anchor: View, color: Int, isCustom: Boolean) {
        val choices = if (isCustom) listOf(
            MenuChoice("编辑颜色", R.drawable.ic_action_edit) { showCustomColorDialog(color, editingColor = color) },
            MenuChoice("删除颜色", R.drawable.ic_action_delete, danger = true) {
                updateConfig { cfg ->
                    val nextSwatches = cfg.customSwatches.filterNot { it == color }
                    val nextSeed = if (cfg.primarySeedColor == color) AppThemeConfig.DEFAULT_PRIMARY_SEED else cfg.primarySeedColor
                    cfg.copy(customSwatches = nextSwatches, primarySeedColor = nextSeed)
                }
            },
        ) else listOf(MenuChoice("基于此色微调并另存", R.drawable.ic_action_edit) {
            showCustomColorDialog(color, editingColor = null)
        })
        activity.showActionMenu(anchor, AppThemeConfig.formatColorHex(color), choices, plainSource = null)
    }

    /**
     * 使用 PacilRead 原生 `bg_app_dialog` 风格的紧凑自定义取色弹窗（双屏预览 + HSV 色盘 + Hex）。
     */
    private fun showCustomColorDialog(initialColor: Int, editingColor: Int?) {
        val tokens = ThemeModeHelper.resolveAppTokens(activity)
        val config = settingsStore.getAppThemeConfig()
        var pickedColor = initialColor or 0xFF000000.toInt()
        val hsv = FloatArray(3)
        Color.colorToHSV(pickedColor, hsv)
        var updatingHex = false

        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(4))
        }
        val topRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val previewSwatch = View(activity).apply {
            background = AppThemeStylist.createRoundedDrawable(pickedColor, tokens.border, max(1, dp(1)), dp(6).toFloat())
        }
        topRow.addView(previewSwatch, LinearLayout.LayoutParams(dp(40), dp(40)))
        val hexInput = EditText(activity).apply {
            hint = "#1B61C9"
            isSingleLine = true
            setText(AppThemeConfig.formatColorHex(pickedColor))
            background = AppThemeStylist.createSurfaceDrawable(activity, tokens, AppThemeStylist.ROLE_INPUT)
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        topRow.addView(hexInput, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10) })
        content.addView(topRow)

        val colorPlane = HsvColorPlaneView(activity).apply {
            setColor(pickedColor)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(160)).apply { topMargin = dp(12) }
        }
        content.addView(colorPlane)

        val hueSeek = SeekBar(activity).apply {
            max = 360
            progress = hsv[0].roundToInt().coerceIn(0, 360)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
        }
        content.addView(hueSeek)

        val syncPreview = { color: Int, updateText: Boolean ->
            pickedColor = color or 0xFF000000.toInt()
            previewSwatch.background = AppThemeStylist.createRoundedDrawable(pickedColor, tokens.border, max(1, dp(1)), dp(6).toFloat())
            if (updateText) {
                updatingHex = true
                hexInput.setText(AppThemeConfig.formatColorHex(pickedColor))
                updatingHex = false
            }
        }
        colorPlane.setOnColorChangeListener { c -> syncPreview(c, true) }
        hueSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) colorPlane.setHue(p.toFloat())
            }
            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })
        hexInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (updatingHex) return
                val parsed = AppThemeConfig.parseColorHex(s?.toString()) ?: return
                colorPlane.setColor(parsed)
                Color.colorToHSV(parsed, hsv)
                hueSeek.progress = hsv[0].roundToInt().coerceIn(0, 360)
                syncPreview(parsed, false)
            }
        })

        AppPrompt(activity, if (editingColor == null) "添加自定义主题色" else "编辑主题色")
            .setView(ScrollView(activity).apply { addView(content) })
            .setNegativeButton("取消", null)
            .setPositiveButton("应用并保存") { _, _ ->
                updateConfig { cfg ->
                    val nextList = ArrayList(cfg.customSwatches)
                    if (editingColor != null) {
                        val idx = nextList.indexOf(editingColor)
                        if (idx >= 0) nextList[idx] = pickedColor else nextList.add(pickedColor)
                    } else if (!nextList.contains(pickedColor)) {
                        nextList.add(pickedColor)
                    }
                    cfg.copy(
                        useDynamicColor = false,
                        classicPaletteLocked = false,
                        primarySeedColor = pickedColor,
                        customSwatches = nextList,
                    )
                }
            }
            .show()
    }

    private fun renderAdvancedSliders(config: AppThemeConfig, tokens: AppThemeTokens) {
        val host = advancedSlidersContainer ?: return
        host.removeAllViews()
        if (config.cornerPreset == AppThemeConfig.CORNER_CUSTOM) {
            host.addView(buildSliderRow("卡片圆角", config.cardRadiusDp, 0, 32, "dp", tokens) { v ->
                updateConfig { it.copy(cornerPreset = AppThemeConfig.CORNER_CUSTOM, cardRadiusDp = v) }
            })
            host.addView(buildSliderRow("按钮圆角", config.buttonRadiusDp, 0, 28, "dp", tokens) { v ->
                updateConfig { it.copy(cornerPreset = AppThemeConfig.CORNER_CUSTOM, buttonRadiusDp = v) }
            })
            host.addView(buildSliderRow("弹窗圆角", config.dialogRadiusDp, 0, 32, "dp", tokens) { v ->
                updateConfig { it.copy(cornerPreset = AppThemeConfig.CORNER_CUSTOM, dialogRadiusDp = v) }
            })
            host.addView(buildSliderRow("输入框圆角", config.inputRadiusDp, 0, 24, "dp", tokens) { v ->
                updateConfig { it.copy(cornerPreset = AppThemeConfig.CORNER_CUSTOM, inputRadiusDp = v) }
            })
        }
        host.addView(buildSliderRow("边框强度", config.borderStrengthPercent, 0, 100, "%", tokens) { v ->
            updateConfig { it.copy(borderStrengthPercent = v) }
        })
        host.addView(buildSliderRow("阴影层次", config.elevationPercent, 0, 100, "%", tokens) { v ->
            updateConfig { it.copy(elevationPercent = v) }
        })
        val tint = activity.findViewById<LinearLayout>(R.id.layout_glass_tint)
        tint.removeAllViews()
        tint.visibility = if (config.isLiquidGlassActiveOnNav) View.VISIBLE else View.GONE
        tint.addView(buildSliderRow("玻璃染色强度", config.liquidGlassTintStrength, 0, 100, "%", tokens,
            onPreview = { previewGlass(config.copy(liquidGlassTintStrength = it), tokens) },
        ) { v ->
            updateConfig { it.copy(liquidGlassTintStrength = v) }
        })
    }

    private fun buildSliderRow(
        label: String,
        value: Int,
        minValue: Int,
        maxValue: Int,
        unit: String,
        tokens: AppThemeTokens,
        onPreview: ((Int) -> Unit)? = null,
        onCommit: (Int) -> Unit,
    ): View {
        val wrapper = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(8) }
        }
        val titleRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        titleRow.addView(TextView(activity).apply {
            text = label
            textSize = 13f
            setTextColor(tokens.textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val valueText = TextView(activity).apply {
            text = "$value $unit"
            textSize = 12f
            setTextColor(tokens.textSecondary)
        }
        titleRow.addView(valueText)
        wrapper.addView(titleRow)

        val seek = SeekBar(activity).apply {
            minimumHeight = dp(44)
            thumbTintList = android.content.res.ColorStateList.valueOf(tokens.primary)
            progressTintList = thumbTintList
            max = maxValue - minValue
            progress = (value - minValue).coerceIn(0, maxValue - minValue)
            setPadding(0, dp(4), 0, dp(2))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    valueText.text = "${p + minValue} $unit"
                    onPreview?.invoke(p + minValue)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    onCommit((sb?.progress ?: 0) + minValue)
                }
            })
        }
        wrapper.addView(seek)
        return wrapper
    }

    private fun renderSavedPresets(tokens: AppThemeTokens) {
        val host = savedPresetsContainer ?: return
        host.removeAllViews()
        val presets = settingsStore.getAppThemePresets()
        if (presets.isEmpty()) {
            host.addView(TextView(activity).apply {
                text = "暂无已保存方案"
                textSize = 12f
                setTextColor(tokens.textMuted)
            })
            return
        }
        for (preset in presets) {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(6), 0, dp(6))
            }
            val dot = View(activity).apply {
                background = AppThemeStylist.createRoundedDrawable(preset.config.primarySeedColor, tokens.border, max(1, dp(1)), dp(999).toFloat())
            }
            row.addView(dot, LinearLayout.LayoutParams(dp(14), dp(14)))
            row.addView(TextView(activity).apply {
                text = preset.name
                textSize = 13f
                setTextColor(tokens.textPrimary)
                isSingleLine = true
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8) }
            })
            val applyBtn: View
            val moreBtn: View
            if (tokens.glassPanelsEnabled) {
                row.clipToPadding = false
                fun action(icon: Int, label: Int) = ImageButton(activity).apply {
                    setImageResource(icon)
                    setColorFilter(tokens.textPrimary)
                    setPadding(0, 0, 0, 0)
                    contentDescription = activity.getString(label, preset.name)
                    tooltipText = contentDescription
                    HomeControls.pill(this, tokens)
                }
                applyBtn = action(R.drawable.ic_filter_selected, R.string.preset_apply_action)
                moreBtn = action(R.drawable.ic_action_more, R.string.preset_more_action)
                row.addView(applyBtn, dp(44), dp(44))
                row.addView(moreBtn, LinearLayout.LayoutParams(dp(44), dp(44)).apply {
                    marginStart = dp(8)
                    marginEnd = dp(5)
                })
            } else {
                fun action(label: String, size: Float, inset: Int, role: String) = Button(activity).apply {
                    text = label
                    textSize = size
                    isAllCaps = false
                    minimumWidth = 0
                    minimumHeight = 0
                    setPadding(dp(inset), 0, dp(inset), 0)
                    AppThemeStylist.styleActionButton(activity, this, role, tokens)
                }
                applyBtn = action("应用", 11.5f, 10, AppThemeStylist.ROLE_OUTLINE_BUTTON)
                moreBtn = action("⋯", 13f, 8, AppThemeStylist.ROLE_SOFT_BUTTON)
                row.addView(applyBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)))
                row.addView(moreBtn, LinearLayout.LayoutParams(dp(36), dp(32)).apply { marginStart = dp(6) })
            }
            applyBtn.setOnClickListener {
                updateConfig { preset.config }
                AppUiUtils.showToast(activity, "已应用「${preset.name}」")
            }
            moreBtn.setOnClickListener { showPresetActionDialog(it, preset) }
            host.addView(row)
        }
    }

    private fun showPresetActionDialog(anchor: View, preset: AppThemePresetRecord) {
        activity.showActionMenu(anchor, preset.name, listOf(
            MenuChoice("导出 JSON", R.drawable.ic_action_export) { showExportDialog(preset) },
            MenuChoice("删除方案", R.drawable.ic_action_delete, danger = true) {
                settingsStore.deleteAppThemePreset(preset.id)
                bindValues()
            },
        ), plainSource = null)
    }

    private fun promptSavePreset() {
        val tokens = ThemeModeHelper.resolveAppTokens(activity)
        val input = EditText(activity).apply {
            hint = "例如：柔和海蓝"
            isSingleLine = true
            background = AppThemeStylist.createSurfaceDrawable(activity, tokens, AppThemeStylist.ROLE_INPUT)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val wrap = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(10), dp(20), dp(4))
            addView(input)
        }
        AppPrompt(activity, "保存当前主题方案")
            .setView(wrap)
            .setNegativeButton("取消", null)
            .setPositiveButton("保存") { _, _ ->
                val name = input.text?.toString()?.trim().orEmpty().ifEmpty { "自定义方案" }
                settingsStore.addOrUpdateAppThemePreset(AppThemePresetRecord.create(name, settingsStore.getAppThemeConfig()))
                bindValues()
                AppUiUtils.showToast(activity, "已保存「$name」")
            }
            .show()
    }

    private fun promptImportPreset() {
        val tokens = ThemeModeHelper.resolveAppTokens(activity)
        val input = EditText(activity).apply {
            hint = "粘贴主题方案 JSON"
            minLines = 3
            background = AppThemeStylist.createSurfaceDrawable(activity, tokens, AppThemeStylist.ROLE_INPUT)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val wrap = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(10), dp(20), dp(4))
            addView(input)
        }
        AppPrompt(activity, "导入主题方案 JSON")
            .setView(wrap)
            .setNegativeButton("取消", null)
            .setPositiveButton("导入并应用") { _, _ ->
                val parsed = AppThemePresetRecord.importFromJsonString(input.text?.toString())
                if (parsed == null) {
                    AppUiUtils.showToast(activity, "JSON 格式无效")
                } else {
                    settingsStore.addOrUpdateAppThemePreset(parsed)
                    updateConfig { parsed.config }
                    AppUiUtils.showToast(activity, "已导入并应用「${parsed.name}」")
                }
            }
            .show()
    }

    private fun showExportDialog(preset: AppThemePresetRecord) {
        val json = preset.exportStandaloneJson()
        AppPrompt(activity, "导出：${preset.name}")
            .setMessage(json)
            .setNegativeButton("关闭", null)
            .setPositiveButton("复制 JSON") { _, _ ->
                val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("pacilread_theme", json))
                AppUiUtils.showToast(activity, "已复制到剪贴板")
            }
            .show()
    }

    private fun handleSyncAppToReader() {
        val tokens = ThemeModeHelper.resolveAppTokens(activity)
        ThemeBridgeSyncHelper.applyAppThemeToReader(settingsStore, tokens)
        AppPrompt(activity, "已同步到阅读器")
            .setMessage("阅读正文背景、文字与字体已跟随当前应用主题。")
            .setNegativeButton("撤销") { _, _ ->
                if (ThemeBridgeSyncHelper.undoAppThemeToReader(settingsStore)) {
                    AppUiUtils.showToast(activity, "已撤销同步")
                }
            }
            .setPositiveButton("好的", null)
            .show()
    }

    private fun handleSyncReaderToApp() {
        val palette = ReaderDisplayModeHelper.resolvePalette(activity, settingsStore)
        ThemeBridgeSyncHelper.applyReaderThemeToApp(
            store = settingsStore,
            readerBgColor = palette.backgroundColor,
            readerTextColor = palette.textColor,
            readerFontFamily = settingsStore.readerFontFamily,
        )
        ThemeModeHelper.invalidateCache()
        bindValues()
        onThemeChanged(false)
        AppPrompt(activity, "已从阅读器同步")
            .setMessage("应用主色与深浅模式已根据「${palette.displayName}」自动生成。")
            .setNegativeButton("撤销") { _, _ ->
                if (ThemeBridgeSyncHelper.undoReaderThemeToApp(settingsStore)) {
                    ThemeModeHelper.invalidateCache()
                    bindValues()
                    onThemeChanged(false)
                    AppUiUtils.showToast(activity, "已撤销同步")
                }
            }
            .setPositiveButton("好的", null)
            .show()
    }

    private fun dp(value: Int): Int = (activity.resources.displayMetrics.density * value).roundToInt()

    private data class SwatchItem(
        val color: Int?,
        val displayColor: Int,
        val isCustom: Boolean,
        val enabled: Boolean,
    )
}
