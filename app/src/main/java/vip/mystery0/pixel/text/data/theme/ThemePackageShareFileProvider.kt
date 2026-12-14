package vip.mystery0.pixel.text.data.theme

import android.net.Uri
import androidx.core.content.FileProvider
import vip.mystery0.pixel.text.domain.theme.THEME_PACKAGE_EXTENSION

/**
 * 独立主题分享 FileProvider，仅暴露专有分享缓存目录，并为 `.pttheme` 提供专用 MIME。
 */
class ThemePackageShareFileProvider : FileProvider() {
    override fun getType(uri: Uri): String? {
        val path = uri.path.orEmpty()
        val last = uri.lastPathSegment.orEmpty()
        if (path.startsWith("/theme_package_share/") &&
            last.endsWith(".$THEME_PACKAGE_EXTENSION", ignoreCase = true)
        ) {
            return vip.mystery0.pixel.text.domain.theme.THEME_PACKAGE_MIME_TYPE
        }
        return super.getType(uri)
    }
}
