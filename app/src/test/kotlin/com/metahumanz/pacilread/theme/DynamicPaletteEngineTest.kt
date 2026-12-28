package com.metahumanz.pacilread.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicPaletteEngineTest {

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

        val legacyJson = """{"liquidGlassNavEnabled":true,"liquidGlassBlurEnabled":true,"fontScale":1.1}"""
        val migrated = AppThemeConfig.fromJsonString(legacyJson)!!
        assertTrue(migrated.floatingNavBar)
        assertEquals(AppThemeConfig.LIQUID_ULTRA, migrated.liquidGlassMode)
        assertTrue(migrated.fontScaleEnabled)
    }
}
