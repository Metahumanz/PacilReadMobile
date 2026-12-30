package com.metahumanz.pacilread.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ClassicAppearanceTest {
    @Test fun upgradePreservesTheTwoClassicChoicesIncludingAfterEditingGlass() {
        for (light in listOf("yaobai", "yunbai")) {
            for (dark in listOf("jiye", "yemu")) {
                val migrated = AppThemeConfig.migrateFromLegacy("system", "follow_app", light, dark, 78, "icons")
                val night = migrated.forAppearance(true, light, dark)
                assertEquals(dark, night.basePresetId)
                assertEquals(AppThemeConfig.presetForId(dark).cardRadiusDp, night.cardRadiusDp)
                assertEquals(78, night.glassOpacityPercent)
                val edited = night.copy(liquidGlassMode = AppThemeConfig.LIQUID_ULTRA, glassOpacityPercent = 69)
                val loaded = requireNotNull(AppThemeConfig.fromJsonString(edited.toJsonString()))
                val day = loaded.forAppearance(false, light, dark)
                assertEquals(light, day.basePresetId)
                assertEquals(69, day.glassOpacityPercent)
                assertEquals(AppThemeConfig.LIQUID_ULTRA, day.liquidGlassMode)
                assertEquals("icons", day.liquidGlassNavLabelMode)
                assertEquals(night.primarySeedColor, day.forAppearance(true, light, dark).primarySeedColor)
            }
        }
    }

    @Test fun neverReplacesACustomPaletteOrResetsCustomCorners() {
        val custom = AppThemeConfig.presetYaobai().copy(classicPaletteLocked = false)
        assertSame(custom, custom.forAppearance(true, "yaobai", "jiye"))
        val manual = AppThemeConfig.presetYaobai().copy(
            cardRadiusDp = 17, cornerPreset = AppThemeConfig.CORNER_CUSTOM, uiFontStyle = AppThemeConfig.FONT_SERIF,
        )
        val night = manual.forAppearance(true, "yaobai", "jiye")
        assertEquals(17, night.cardRadiusDp)
        assertEquals(AppThemeConfig.FONT_SERIF, night.uiFontStyle)
    }
}
