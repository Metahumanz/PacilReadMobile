package com.metahumanz.pacilread.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeBridgeSyncHelperTest {

    private class MemoryBridgeStore(
        initialConfig: AppThemeConfig = AppThemeConfig.presetYunbai(),
    ) : ThemeBridgeSyncHelper.BridgeStore {
        override var readerTheme: String = "paper"
        override var readerTextColor: String = "ink_brown"
        override var customTextColor: String = "#5A4330"
        override var readerBackgroundPath: String = "/tmp/bg.jpg"
        override var readerFontFamily: String = "system_default"
        override var readerSyncedBgColor: Int = 0
        override var readerSyncedPageColor: Int = 0
        override var readerSyncedTextColor: Int = 0
        override var readerThemeUndoSnapshotJson: String = ""
        override var appThemeUndoSnapshotJson: String = ""
        private var config: AppThemeConfig = initialConfig

        override fun getAppThemeConfig(): AppThemeConfig = config
        override fun saveAppThemeConfig(config: AppThemeConfig) {
            this.config = config.normalized()
        }
    }

    @Test
    fun `界面套用到阅读正文并可通过撤销完整恢复`() {
        val store = MemoryBridgeStore(
            AppThemeConfig.presetJiye().copy(
                pureBlack = true,
                uiFontStyle = AppThemeConfig.FONT_MONO,
            ),
        )
        val tokens = DynamicPaletteEngine.resolveTokens(store.getAppThemeConfig(), isDark = true)

        assertFalse(ThemeBridgeSyncHelper.canUndoAppThemeToReader(store))
        ThemeBridgeSyncHelper.applyAppThemeToReader(store, tokens)

        assertEquals(ThemeBridgeSyncHelper.READER_THEME_APP_SYNC, store.readerTheme)
        assertEquals("theme_default", store.readerTextColor)
        assertEquals("", store.readerBackgroundPath)
        assertEquals("monospace", store.readerFontFamily)
        assertEquals(0xFF000000.toInt(), store.readerSyncedBgColor)
        assertTrue(DynamicPaletteEngine.contrastRatio(store.readerSyncedTextColor, store.readerSyncedPageColor) >= 4.5)
        assertTrue(ThemeBridgeSyncHelper.canUndoAppThemeToReader(store))

        assertTrue(ThemeBridgeSyncHelper.undoAppThemeToReader(store))
        assertEquals("paper", store.readerTheme)
        assertEquals("ink_brown", store.readerTextColor)
        assertEquals("#5A4330", store.customTextColor)
        assertEquals("/tmp/bg.jpg", store.readerBackgroundPath)
        assertEquals("system_default", store.readerFontFamily)
        assertFalse(ThemeBridgeSyncHelper.canUndoAppThemeToReader(store))
    }

    @Test
    fun `阅读正文套用到应用界面并可通过撤销完整恢复`() {
        val initial = AppThemeConfig.presetYunbai().copy(primarySeedColor = 0xFF1B61C9.toInt())
        val store = MemoryBridgeStore(initial)

        assertFalse(ThemeBridgeSyncHelper.canUndoReaderThemeToApp(store))
        val applied = ThemeBridgeSyncHelper.applyReaderThemeToApp(
            store = store,
            readerBgColor = 0xFF0B1320.toInt(),
            readerTextColor = 0xFFDDE7EE.toInt(),
            readerFontFamily = "sans-serif",
        )
        assertEquals(AppThemeConfig.MODE_DARK, applied.themeMode)
        assertEquals(AppThemeConfig.PRESET_CUSTOM, applied.basePresetId)
        assertEquals(AppThemeConfig.FONT_SANS, applied.uiFontStyle)
        assertTrue(ThemeBridgeSyncHelper.canUndoReaderThemeToApp(store))

        assertTrue(ThemeBridgeSyncHelper.undoReaderThemeToApp(store))
        assertEquals(initial.normalized(), store.getAppThemeConfig())
        assertFalse(ThemeBridgeSyncHelper.canUndoReaderThemeToApp(store))
    }

    @Test
    fun `从护眼绿正文提取主色应落在绿色色相范围`() {
        val seed = DynamicPaletteEngine.extractSeedFromReaderPalette(
            backgroundColor = 0xFFDCEAD7.toInt(),
            textColor = 0xFF2A4B2A.toInt(),
        )
        val hue = DynamicPaletteEngine.rgbToHsl(seed)[0]
        assertTrue("护眼绿提取色相应在 90..160 之间，实际=$hue", hue in 90f..160f)
    }
}
