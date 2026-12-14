package vip.mystery0.pixel.text.viewmodel.theme

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import vip.mystery0.pixel.text.data.theme.ThemePhotoSample

class ThemePhotoColorExtractorTest {
    @Test
    fun forwardsSelectionAndReturnsBothSeedAndThumbnail() = runBlocking {
        val extractor = ThemePhotoColorExtractor { source ->
            assertEquals("selection", source)
            ThemePhotoSample(0xff3288cc.toInt(), byteArrayOf(9, 2))
        }
        val result = extractor.extract("selection") as ThemeImageColorExtractionResult.Success
        assertEquals(0xff3288cc.toInt(), result.extraction.seedColor)
        assertArrayEquals(byteArrayOf(9, 2), result.extraction.thumbnailBytes)
    }

    @Test
    fun transparentAndUnreadableInputsHaveDifferentRecoveryPaths() = runBlocking {
        assertSame(ThemeImageColorExtractionResult.NoExtractableColor,
            ThemePhotoColorExtractor { null }.extract("transparent"))
        for (error in listOf(IOException(), SecurityException())) {
            assertSame(ThemeImageColorExtractionResult.Unreadable,
                ThemePhotoColorExtractor { throw error }.extract("inaccessible"))
        }
    }

    @Test
    fun propagatesCancellationWithoutTurningItIntoAnImageError() {
        val cancelled = CancellationException()
        val thrown = assertThrows(CancellationException::class.java) {
            runBlocking { ThemePhotoColorExtractor { throw cancelled }.extract("cancelled") }
        }
        assertSame(cancelled, thrown)
    }
}
