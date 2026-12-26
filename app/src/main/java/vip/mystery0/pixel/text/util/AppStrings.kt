package vip.mystery0.pixel.text.util

import android.content.Context
import androidx.annotation.StringRes

/**
 * 在非 Compose / 无直接 Context 引用的领域或数据层中读取本地化字符串资源。
 */
object AppStrings {
    private lateinit var appContext: Context

    fun init(context: Context) {
        // 保留应用上下文并在读取时按当前应用语言解析，避免后台 Worker 或语言切换后读到过期配置。
        appContext = context.applicationContext ?: context
    }

    fun get(@StringRes resId: Int, vararg formatArgs: Any): String {
        val localized = AppLocaleManager.localizedContext(appContext)
        return if (formatArgs.isEmpty()) {
            localized.getString(resId)
        } else {
            localized.getString(resId, *formatArgs)
        }
    }
}
