package vip.mystery0.pixel.text.viewmodel.theme

import java.io.IOException
import vip.mystery0.pixel.text.data.theme.ThemePhotoSample

/** 照片读取器负责在 IO 线程采样，这里只转换当前编辑会话的结果。 */
internal class ThemePhotoColorExtractor(
    private val read: suspend (String) -> ThemePhotoSample?,
) : ThemeImageColorExtractor {
    override suspend fun extract(sourceUri: String): ThemeImageColorExtractionResult {
        val sample = try {
            read(sourceUri)
        } catch (_: IOException) {
            return ThemeImageColorExtractionResult.Unreadable
        } catch (_: SecurityException) {
            return ThemeImageColorExtractionResult.Unreadable
        } ?: return ThemeImageColorExtractionResult.NoExtractableColor
        return ThemeImageColorExtractionResult.Success(
            ThemeImageColorExtraction(sample.seedColor, sample.thumbnailBytes),
        )
    }
}
