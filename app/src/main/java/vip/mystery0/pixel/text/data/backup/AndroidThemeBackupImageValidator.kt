package vip.mystery0.pixel.text.data.backup

import android.graphics.BitmapFactory
import java.io.File

/**
 * 真实图片解码校验；仅检查扩展名或头部尺寸不算通过。
 * 纯 JVM 测试通过 [ThemeBackupImageValidator] 注入受控实现。
 */
internal class AndroidThemeBackupImageValidator : ThemeBackupImageValidator {
    override fun isValid(file: File): Boolean {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth !in 1..MAX_BACKUP_THEME_IMAGE_EDGE ||
                bounds.outHeight !in 1..MAX_BACKUP_THEME_IMAGE_EDGE
            ) {
                return false
            }
            val bitmap = BitmapFactory.decodeFile(file.path) ?: return false
            try {
                bitmap.width in 1..MAX_BACKUP_THEME_IMAGE_EDGE &&
                    bitmap.height in 1..MAX_BACKUP_THEME_IMAGE_EDGE
            } finally {
                bitmap.recycle()
            }
        } catch (_: Throwable) {
            false
        }
    }
}
