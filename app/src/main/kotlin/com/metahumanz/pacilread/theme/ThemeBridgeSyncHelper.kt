package com.metahumanz.pacilread.theme

import org.json.JSONObject

/**
 * 界面主题 ⇄ 阅读正文样式 双向套用与一键撤销助手。
 * 通过轻量存储接口解耦 Android SharedPreferences，保证纯 JVM 单测可完整覆盖。
 */
object ThemeBridgeSyncHelper {
    const val READER_THEME_APP_SYNC = "app_sync"

    interface BridgeStore {
        var readerTheme: String
        var readerTextColor: String
        var customTextColor: String
        var readerBackgroundPath: String
        var readerFontFamily: String
        var readerSyncedBgColor: Int
        var readerSyncedPageColor: Int
        var readerSyncedTextColor: Int
        var readerThemeUndoSnapshotJson: String
        var appThemeUndoSnapshotJson: String
        fun getAppThemeConfig(): AppThemeConfig
        fun saveAppThemeConfig(config: AppThemeConfig)
    }

    data class ReaderSnapshot(
        val readerTheme: String,
        val readerTextColor: String,
        val customTextColor: String,
        val readerBackgroundPath: String,
        val readerFontFamily: String,
        val readerSyncedBgColor: Int,
        val readerSyncedPageColor: Int,
        val readerSyncedTextColor: Int,
    ) {
        fun toJsonString(): String = JSONObject().apply {
            put("readerTheme", readerTheme)
            put("readerTextColor", readerTextColor)
            put("customTextColor", customTextColor)
            put("readerBackgroundPath", readerBackgroundPath)
            put("readerFontFamily", readerFontFamily)
            put("readerSyncedBgColor", readerSyncedBgColor)
            put("readerSyncedPageColor", readerSyncedPageColor)
            put("readerSyncedTextColor", readerSyncedTextColor)
        }.toString()

        companion object {
            fun fromJsonString(raw: String?): ReaderSnapshot? {
                if (raw.isNullOrBlank()) return null
                return try {
                    val json = JSONObject(raw)
                    ReaderSnapshot(
                        readerTheme = json.optString("readerTheme", "paper"),
                        readerTextColor = json.optString("readerTextColor", "theme_default"),
                        customTextColor = json.optString("customTextColor", ""),
                        readerBackgroundPath = json.optString("readerBackgroundPath", ""),
                        readerFontFamily = json.optString("readerFontFamily", "system_default"),
                        readerSyncedBgColor = json.optInt("readerSyncedBgColor", 0),
                        readerSyncedPageColor = json.optInt("readerSyncedPageColor", 0),
                        readerSyncedTextColor = json.optInt("readerSyncedTextColor", 0),
                    )
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    /**
     * 方向 A：将当前应用界面主题套用到阅读正文（并保存套用前快照供撤销）。
     */
    @JvmStatic
    fun applyAppThemeToReader(store: BridgeStore, tokens: AppThemeTokens): ReaderSnapshot {
        val snapshot = ReaderSnapshot(
            readerTheme = store.readerTheme,
            readerTextColor = store.readerTextColor,
            customTextColor = store.customTextColor,
            readerBackgroundPath = store.readerBackgroundPath,
            readerFontFamily = store.readerFontFamily,
            readerSyncedBgColor = store.readerSyncedBgColor,
            readerSyncedPageColor = store.readerSyncedPageColor,
            readerSyncedTextColor = store.readerSyncedTextColor,
        )
        store.readerThemeUndoSnapshotJson = snapshot.toJsonString()

        val syncedBg = DynamicPaletteEngine.opaque(tokens.appBackground)
        val syncedPage = DynamicPaletteEngine.opaque(tokens.appSurface)
        val syncedText = DynamicPaletteEngine.ensureContrast(tokens.textPrimary, syncedPage, 4.5)

        store.readerSyncedBgColor = syncedBg
        store.readerSyncedPageColor = syncedPage
        store.readerSyncedTextColor = syncedText
        store.readerTheme = READER_THEME_APP_SYNC
        store.readerTextColor = "theme_default"
        store.customTextColor = ""
        store.readerBackgroundPath = ""
        store.readerFontFamily = when (tokens.uiFontStyle) {
            AppThemeConfig.FONT_MONO -> "monospace"
            AppThemeConfig.FONT_SANS -> "sans-serif"
            else -> "system_default"
        }
        return snapshot
    }

    @JvmStatic
    fun canUndoAppThemeToReader(store: BridgeStore): Boolean =
        ReaderSnapshot.fromJsonString(store.readerThemeUndoSnapshotJson) != null

    @JvmStatic
    fun undoAppThemeToReader(store: BridgeStore): Boolean {
        val snapshot = ReaderSnapshot.fromJsonString(store.readerThemeUndoSnapshotJson) ?: return false
        store.readerTheme = snapshot.readerTheme
        store.readerTextColor = snapshot.readerTextColor
        store.customTextColor = snapshot.customTextColor
        store.readerBackgroundPath = snapshot.readerBackgroundPath
        store.readerFontFamily = snapshot.readerFontFamily
        store.readerSyncedBgColor = snapshot.readerSyncedBgColor
        store.readerSyncedPageColor = snapshot.readerSyncedPageColor
        store.readerSyncedTextColor = snapshot.readerSyncedTextColor
        store.readerThemeUndoSnapshotJson = ""
        return true
    }

    /**
     * 方向 B：从当前阅读正文配色与字体反推并套用到应用界面（并保存套用前快照供撤销）。
     */
    @JvmStatic
    fun applyReaderThemeToApp(
        store: BridgeStore,
        readerBgColor: Int,
        readerTextColor: Int,
        readerFontFamily: String?,
    ): AppThemeConfig {
        val previousConfig = store.getAppThemeConfig()
        store.appThemeUndoSnapshotJson = previousConfig.toJsonString()

        val dark = DynamicPaletteEngine.isDark(readerBgColor)
        val pureBlack = dark && DynamicPaletteEngine.relativeLuminance(readerBgColor) < 0.03
        val extractedSeed = DynamicPaletteEngine.extractSeedFromReaderPalette(readerBgColor, readerTextColor)
        val mappedFont = when (readerFontFamily) {
            "monospace" -> AppThemeConfig.FONT_MONO
            "sans-serif" -> AppThemeConfig.FONT_SANS
            else -> AppThemeConfig.FONT_SYSTEM
        }

        val nextConfig = previousConfig.copy(
            basePresetId = AppThemeConfig.PRESET_CUSTOM,
            themeMode = if (dark) AppThemeConfig.MODE_DARK else AppThemeConfig.MODE_LIGHT,
            pureBlack = pureBlack,
            useDynamicColor = false,
            primarySeedColor = extractedSeed,
            schemeVariant = AppThemeConfig.SCHEME_TONAL,
            uiFontStyle = mappedFont,
        ).normalized()
        store.saveAppThemeConfig(nextConfig)
        return nextConfig
    }

    @JvmStatic
    fun canUndoReaderThemeToApp(store: BridgeStore): Boolean =
        AppThemeConfig.fromJsonString(store.appThemeUndoSnapshotJson) != null

    @JvmStatic
    fun undoReaderThemeToApp(store: BridgeStore): Boolean {
        val previous = AppThemeConfig.fromJsonString(store.appThemeUndoSnapshotJson) ?: return false
        store.saveAppThemeConfig(previous)
        store.appThemeUndoSnapshotJson = ""
        return true
    }
}
