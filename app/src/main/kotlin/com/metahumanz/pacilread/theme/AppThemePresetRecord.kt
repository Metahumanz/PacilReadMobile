package com.metahumanz.pacilread.theme

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * 用户保存的自定义主题方案，支持列表持久化与单方案 JSON 导入导出。
 */
data class AppThemePresetRecord(
    val id: String,
    val name: String,
    val updatedAt: Long,
    val config: AppThemeConfig,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("updatedAt", updatedAt)
        put("config", config.toJson())
    }

    /**
     * 导出用于分享或剪贴板备份的单方案 JSON 包装文本。
     */
    fun exportStandaloneJson(): String = JSONObject().apply {
        put("format", EXPORT_FORMAT)
        put("version", EXPORT_VERSION)
        put("name", name)
        put("updatedAt", updatedAt)
        put("config", config.toJson())
    }.toString(2)

    companion object {
        const val EXPORT_FORMAT = "pacilread_theme_preset"
        const val EXPORT_VERSION = 1

        @JvmStatic
        fun create(name: String, config: AppThemeConfig, nowMs: Long = System.currentTimeMillis()): AppThemePresetRecord =
            AppThemePresetRecord(
                id = UUID.randomUUID().toString(),
                name = name.trim().ifEmpty { "未命名方案" },
                updatedAt = nowMs,
                config = config.normalized(),
            )

        @JvmStatic
        fun fromJson(json: JSONObject?): AppThemePresetRecord? {
            if (json == null) return null
            val configJson = json.optJSONObject("config") ?: return null
            val id = json.optString("id", "").ifBlank { UUID.randomUUID().toString() }
            val name = json.optString("name", "").trim().ifEmpty { "未命名方案" }
            val updatedAt = json.optLong("updatedAt", System.currentTimeMillis())
            return AppThemePresetRecord(
                id = id,
                name = name,
                updatedAt = updatedAt,
                config = AppThemeConfig.fromJson(configJson),
            )
        }

        /**
         * 从导入的 JSON 文本解析方案；同时兼容包装格式与裸配置 JSON。
         */
        @JvmStatic
        fun importFromJsonString(raw: String?, fallbackName: String = "导入方案"): AppThemePresetRecord? {
            if (raw.isNullOrBlank()) return null
            return try {
                val root = JSONObject(raw.trim())
                val format = root.optString("format", "")
                val configObject = when {
                    format == EXPORT_FORMAT -> root.optJSONObject("config") ?: return null
                    root.has("config") -> root.optJSONObject("config") ?: return null
                    root.has("primarySeedColor") || root.has("themeMode") || root.has("basePresetId") -> root
                    else -> return null
                }
                val name = root.optString("name", "").trim().ifEmpty { fallbackName }
                create(name = name, config = AppThemeConfig.fromJson(configObject))
            } catch (_: Exception) {
                null
            }
        }

        @JvmStatic
        fun listToJsonString(presets: List<AppThemePresetRecord>): String = JSONArray().apply {
            for (preset in presets) put(preset.toJson())
        }.toString()

        @JvmStatic
        fun listFromJsonString(raw: String?): List<AppThemePresetRecord> {
            if (raw.isNullOrBlank()) return emptyList()
            return try {
                val array = JSONArray(raw)
                val result = ArrayList<AppThemePresetRecord>(array.length())
                for (index in 0 until array.length()) {
                    fromJson(array.optJSONObject(index))?.let(result::add)
                }
                result
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
