package vip.mystery0.pixel.text.data.repository

import android.content.Context
import android.util.Log
import vip.mystery0.pixel.text.data.theme.ThemeLegacySource

/**
 * 旧 v1 主题配置与更早字号偏好的 SharedPreferences 读取边界。
 * 迁移成功并重读校验后才会清理旧键；清理失败保留原值供下次重试。
 */
internal class SharedPreferencesThemeLegacySource(context: Context) : ThemeLegacySource {
    private val appContext = context.applicationContext
    private val prefs by lazy {
        appContext.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val legacyPrefs by lazy {
        appContext.getSharedPreferences(LEGACY_APP_PREFS_NAME, Context.MODE_PRIVATE)
    }

    override fun readLegacyConfigurationJson(): String? =
        prefs.getString(KEY_CURRENT_THEME, null)

    override fun readLegacyTextScale(): Float? {
        if (!legacyPrefs.contains(LEGACY_TEXT_SCALE_KEY)) {
            return null
        }
        return legacyPrefs.getFloat(LEGACY_TEXT_SCALE_KEY, 1f)
    }

    override fun clearLegacyConfiguration() {
        if (!prefs.edit().remove(KEY_CURRENT_THEME).commit()) {
            Log.w(TAG, "theme legacy configuration remove failed")
        }
    }

    override fun clearLegacyTextScale() {
        if (!legacyPrefs.edit().remove(LEGACY_TEXT_SCALE_KEY).commit()) {
            Log.w(TAG, "theme legacy scale remove failed")
        }
    }

    private companion object {
        private const val TAG = "ThemeLegacySource"
        private const val THEME_PREFS_NAME = "theme_configuration"
        private const val KEY_CURRENT_THEME = "current_theme"
        private const val LEGACY_APP_PREFS_NAME = "app_settings"
        private const val LEGACY_TEXT_SCALE_KEY = "conversation_detail_text_scale"
    }
}
