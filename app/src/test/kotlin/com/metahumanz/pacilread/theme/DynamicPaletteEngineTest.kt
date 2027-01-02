package com.metahumanz.pacilread.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicPaletteEngineTest {

    @Test
    fun overlayAndSmallButtonStylesRequireAFloatingGlassDock() {
        for (floating in listOf(false, true)) {
            for (mode in listOf(AppThemeConfig.LIQUID_NONE, AppThemeConfig.LIQUID_STANDARD, AppThemeConfig.LIQUID_ULTRA)) {
                val config = AppThemeConfig.presetYunbai().copy(floatingNavBar = floating, liquidGlassMode = mode)
                for (dark in listOf(false, true)) {
                    val palette = DynamicPaletteEngine.resolveTokens(config, dark)
                    assertEquals(floating && mode != AppThemeConfig.LIQUID_NONE, palette.glassPanelsEnabled)
                }
            }
        }
    }

    @Test
    fun dockLabelsRemainLegibleOverCovers() {
        for (dark in listOf(false, true)) {
            val t = DynamicPaletteEngine.resolveTokens(AppThemeConfig.presetYunbai(), dark)
            for (cover in listOf(0xff2255aa.toInt(), -1, 0xff000000.toInt())) {
                for (selected in listOf(false, true)) {
                    with(DynamicPaletteEngine) {
                        val base = blend(cover, t.liquidGlassBase, alpha(t.liquidGlassBase) / 255f)
                        val lens = t.liquidGlassIndicatorFill
                        val surface = if (selected) blend(base, lens, alpha(lens) / 255f) else base
                        assertTrue(contrastRatio(dockInk(t, cover, selected), surface) >= 4.5)
                    }
                }
            }
        }
    }

    @Test
    fun glassPreviewMatchesNavigationAcrossModesAndOpacity() {
        for (dark in listOf(false, true)) {
            for (mode in listOf(AppThemeConfig.LIQUID_STANDARD, AppThemeConfig.LIQUID_ULTRA)) {
                val config = AppThemeConfig.presetYunbai().copy(liquidGlassMode = mode)
                val palette = DynamicPaletteEngine.resolveTokens(config, dark)
                var previousAlpha = -1
                for (percent in listOf(20, 50, 82, 100)) {
                    val changed = config.copy(glassOpacityPercent = percent)
                    val preview = DynamicPaletteEngine.glassFill(changed, dark, palette.surfaceContainerHighest, palette.primary)
                    assertEquals(DynamicPaletteEngine.resolveTokens(changed, dark).liquidGlassBase, preview)
                    assertTrue(DynamicPaletteEngine.alpha(preview) > previousAlpha)
                    previousAlpha = DynamicPaletteEngine.alpha(preview)
                }
            }
        }
    }

    @Test
    fun `全部 7 种官方 HCT 算法在浅色与深色下均满足可读对比度`() {
        val base = AppThemeConfig.presetYunbai().copy(classicPaletteLocked = false)
        for (scheme in AppThemeConfig.ALL_SCHEMES) {
            for (isDark in listOf(false, true)) {
                val tokens = DynamicPaletteEngine.resolveTokens(
                    config = base.copy(schemeVariant = scheme),
                    isDark = isDark,
                )
                assertTrue(
                    "置顶和分类标签对比度不足 scheme=$scheme dark=$isDark",
                    DynamicPaletteEngine.contrastRatio(tokens.badgeText, tokens.badgeFill) >= 4.5,
                )
                assertTrue(
                    "文件类型对比度不足 scheme=$scheme dark=$isDark",
                    DynamicPaletteEngine.contrastRatio(tokens.buttonOutlineText, tokens.outlineButtonFill) >= 4.5,
                )
                assertTrue(
                    "快捷标签对比度不足 scheme=$scheme dark=$isDark",
                    DynamicPaletteEngine.contrastRatio(tokens.buttonSecondaryText, tokens.softButtonFill) >= 4.5,
                )
                assertTrue(
                    "正文主文字对比度不足 scheme=$scheme dark=$isDark",
                    DynamicPaletteEngine.contrastRatio(tokens.textPrimary, tokens.appSurface) >= 4.5,
                )
                assertTrue(
                    "主按钮文字对比度不足 scheme=$scheme dark=$isDark",
                    DynamicPaletteEngine.contrastRatio(tokens.buttonPrimaryText, tokens.primaryButtonFill) >= 4.5,
                )
                assertTrue(
                    "次级文字对比度不足 scheme=$scheme dark=$isDark",
                    DynamicPaletteEngine.contrastRatio(tokens.textSecondary, tokens.appSurface) >= 4.5,
                )
                assertTrue(
                    "阅读菜单文字对比度不足 scheme=$scheme dark=$isDark",
                    DynamicPaletteEngine.contrastRatio(tokens.readerMenuText, tokens.appSurface) >= 4.5,
                )
            }
        }
    }

    @Test
    fun `经典预设锁定模式下忠实还原云白纯白质感`() {
        val tokens = DynamicPaletteEngine.resolveTokens(
            config = AppThemeConfig.presetYunbai(),
            isDark = false,
        )
        assertTrue(tokens.classicPaletteLocked)
        assertEquals(0xFFFFFFFF.toInt(), tokens.appBackground)
        assertEquals(0xFFFFFFFF.toInt(), tokens.appSurface)
        assertEquals(0xFF1B61C9.toInt(), tokens.primary)
    }

    @Test
    fun `纯黑模式按 FlClash 阶梯压暗且背景为纯黑`() {
        val darkStd = DynamicPaletteEngine.resolveTokens(
            AppThemeConfig.presetJiye().copy(classicPaletteLocked = false, pureBlack = false),
            isDark = true,
        )
        val darkPure = DynamicPaletteEngine.resolveTokens(
            AppThemeConfig.presetJiye().copy(classicPaletteLocked = false, pureBlack = true),
            isDark = true,
        )
        assertEquals(0xFF000000.toInt(), darkPure.appBackground)
        assertTrue(darkPure.isPureBlack)
        assertTrue(DynamicPaletteEngine.relativeLuminance(darkPure.appSurface) < DynamicPaletteEngine.relativeLuminance(darkStd.appSurface))
        assertTrue(DynamicPaletteEngine.contrastRatio(darkPure.textPrimary, darkPure.appBackground) >= 7.0)
        // 深色底栏不画外黑线（FlClash 实测）
        assertEquals(0x00000000, darkPure.liquidGlassOuterLine)
    }

    @Test
    fun `极端亮黄与极暗种子色下按钮文字仍可读`() {
        val yellowTokens = DynamicPaletteEngine.resolveTokens(
            AppThemeConfig.presetYunbai().copy(
                classicPaletteLocked = false,
                primarySeedColor = 0xFFFFFF00.toInt(),
                schemeVariant = AppThemeConfig.SCHEME_FIDELITY,
            ),
            isDark = false,
        )
        assertTrue(DynamicPaletteEngine.contrastRatio(yellowTokens.buttonPrimaryText, yellowTokens.primaryButtonFill) >= 4.5)
    }

    @Test
    fun `单色算法生成无饱和度灰阶主色`() {
        val tokens = DynamicPaletteEngine.resolveTokens(
            AppThemeConfig.presetYunbai().copy(
                classicPaletteLocked = false,
                primarySeedColor = 0xFFDC2626.toInt(),
                schemeVariant = AppThemeConfig.SCHEME_MONOCHROME,
            ),
            isDark = false,
        )
        val hsl = DynamicPaletteEngine.rgbToHsl(tokens.primary)
        assertTrue("单色模式饱和度应接近 0，实际=${hsl[1]}", hsl[1] < 0.02f)
    }

    @Test
    fun `动态取色仅在启用且提供系统种子时生效`() {
        val base = AppThemeConfig.presetYunbai().copy(
            classicPaletteLocked = false,
            primarySeedColor = 0xFF1B61C9.toInt(),
            useDynamicColor = true,
        )
        val withDynamic = DynamicPaletteEngine.resolveTokens(base, isDark = false, systemDynamicSeed = 0xFF00897B.toInt())
        val withoutDynamic = DynamicPaletteEngine.resolveTokens(base, isDark = false, systemDynamicSeed = null)
        assertNotEquals(withDynamic.primary, withoutDynamic.primary)
        assertEquals(0xFF00897B.toInt(), withDynamic.primarySeed)
        assertEquals(0xFF1B61C9.toInt(), withoutDynamic.primarySeed)
    }

    @Test
    fun `配置 JSON 序列化与预设导入导出往返无损`() {
        val config = AppThemeConfig.presetJiye().copy(
            classicPaletteLocked = false,
            pureBlack = true,
            primarySeedColor = 0xFF00897B.toInt(),
            schemeVariant = AppThemeConfig.SCHEME_EXPRESSIVE,
            surfaceStyle = AppThemeConfig.SURFACE_LIQUID,
            cardRadiusDp = 26,
            buttonRadiusDp = 18,
            fontScaleEnabled = true,
            fontScale = 1.15f,
            uiFontStyle = AppThemeConfig.FONT_SERIF,
            floatingNavBar = true,
            liquidGlassMode = AppThemeConfig.LIQUID_ULTRA,
            liquidGlassNavLabelMode = AppThemeConfig.NAV_LABEL_BOTH,
            liquidGlassTintStrength = 64,
            customSwatches = listOf(0xFF112233.toInt(), 0xFF445566.toInt()),
        )
        val roundTrip = AppThemeConfig.fromJsonString(config.toJsonString())
        assertEquals(config.normalized(), roundTrip)

        val preset = AppThemePresetRecord.create("测试液态方案", config)
        val imported = AppThemePresetRecord.importFromJsonString(preset.exportStandaloneJson())
        assertNotNull(imported)
        assertEquals("测试液态方案", imported!!.name)
        assertEquals(config.normalized(), imported.config)
    }

    @Test
    fun `停靠底栏不启用液态玻璃且兼容旧 JSON 映射`() {
        val docked = AppThemeConfig.presetYunbai().copy(
            floatingNavBar = false,
            liquidGlassMode = AppThemeConfig.LIQUID_ULTRA,
        ).normalized()
        assertFalse(docked.isLiquidGlassActiveOnNav)
        assertFalse(docked.liquidGlassNavEnabled)
        assertFalse(docked.liquidGlassBlurEnabled)
        for (dark in listOf(false, true)) {
            val classic = DynamicPaletteEngine.resolveTokens(docked.copy(liquidGlassNavLabelMode = AppThemeConfig.NAV_LABEL_BOTH), dark)
            assertEquals(AppThemeConfig.LIQUID_NONE, classic.liquidGlassMode)
            assertFalse(classic.liquidGlassBlurEnabled)
            assertEquals(AppThemeConfig.NAV_LABEL_ICONS, classic.liquidGlassNavLabelMode)
            val restored = DynamicPaletteEngine.resolveTokens(docked.copy(floatingNavBar = true), dark)
            assertEquals(AppThemeConfig.LIQUID_ULTRA, restored.liquidGlassMode)
        }

        val legacyJson = """{"liquidGlassNavEnabled":true,"liquidGlassBlurEnabled":true,"fontScale":1.1}"""
        val migrated = AppThemeConfig.fromJsonString(legacyJson)!!
        assertTrue(migrated.floatingNavBar)
        assertEquals(AppThemeConfig.LIQUID_ULTRA, migrated.liquidGlassMode)
        assertTrue(migrated.fontScaleEnabled)
        assertEquals(AppThemeConfig.POPUP_AUTO, migrated.appPopupStyle)
        assertEquals(AppThemeConfig.MATERIAL_FOLLOW, migrated.appPopupMaterial)
        assertEquals(AppThemeConfig.POPUP_AUTO, migrated.readerPopupStyle)
        assertEquals(AppThemeConfig.MATERIAL_FOLLOW, migrated.readerMaterialStyle)
        assertEquals(82, migrated.readerGlassOpacityPercent)
    }

    @Test
    fun `外部与阅读弹窗及材质独立配置往返并正确解析`() {
        val custom = AppThemeConfig.presetYunbai().copy(
            floatingNavBar = false,
            liquidGlassMode = AppThemeConfig.LIQUID_NONE,
            glassOpacityPercent = 76,
            appPopupStyle = AppThemeConfig.POPUP_SHEET,
            appPopupMaterial = AppThemeConfig.MATERIAL_FROSTED,
            readerPopupStyle = AppThemeConfig.POPUP_CLASSIC,
            readerMaterialStyle = AppThemeConfig.MATERIAL_LIQUID,
            readerGlassOpacityPercent = 120,
        ).normalized()

        assertEquals(100, custom.readerGlassOpacityPercent)
        val roundTrip = AppThemeConfig.fromJsonString(custom.toJsonString())!!
        assertEquals(custom, roundTrip)

        val presetApplied = custom.applyBuiltInPreset(AppThemeConfig.PRESET_JIYE)
        assertEquals(AppThemeConfig.POPUP_SHEET, presetApplied.appPopupStyle)
        assertEquals(AppThemeConfig.MATERIAL_FROSTED, presetApplied.appPopupMaterial)
        assertEquals(AppThemeConfig.POPUP_CLASSIC, presetApplied.readerPopupStyle)
        assertEquals(AppThemeConfig.MATERIAL_LIQUID, presetApplied.readerMaterialStyle)
        assertEquals(100, presetApplied.readerGlassOpacityPercent)

        val tokens = DynamicPaletteEngine.resolveTokens(custom, isDark = false)
        assertFalse(tokens.glassPanelsEnabled)
        assertTrue(tokens.appModernPopupsEnabled)
        assertEquals(AppThemeConfig.MATERIAL_FROSTED, tokens.effectiveAppPopupMaterial)
        assertFalse(tokens.readerModernPopupsEnabled)
        assertEquals(AppThemeConfig.MATERIAL_LIQUID, tokens.effectiveReaderMaterial)
        assertEquals(100, tokens.effectiveReaderGlassOpacityPercent)

        val following = AppThemeConfig.presetYunbai().copy(
            floatingNavBar = true,
            liquidGlassMode = AppThemeConfig.LIQUID_ULTRA,
            glassOpacityPercent = 68,
            appPopupStyle = AppThemeConfig.POPUP_AUTO,
            appPopupMaterial = AppThemeConfig.MATERIAL_FOLLOW,
            readerPopupStyle = AppThemeConfig.POPUP_AUTO,
            readerMaterialStyle = AppThemeConfig.MATERIAL_FOLLOW,
            readerGlassOpacityPercent = 95,
        )
        val followingTokens = DynamicPaletteEngine.resolveTokens(following, isDark = true)
        assertTrue(followingTokens.appModernPopupsEnabled)
        assertEquals(AppThemeConfig.MATERIAL_LIQUID, followingTokens.effectiveAppPopupMaterial)
        assertTrue(followingTokens.readerModernPopupsEnabled)
        assertEquals(AppThemeConfig.MATERIAL_LIQUID, followingTokens.effectiveReaderMaterial)
        assertEquals(68, followingTokens.effectiveReaderGlassOpacityPercent)

        val appClassicFollow = following.copy(appPopupStyle = AppThemeConfig.POPUP_CLASSIC)
        val appClassicTokens = DynamicPaletteEngine.resolveTokens(appClassicFollow, isDark = false)
        assertFalse(appClassicTokens.appModernPopupsEnabled)
        assertFalse(appClassicTokens.readerModernPopupsEnabled)
    }
}
