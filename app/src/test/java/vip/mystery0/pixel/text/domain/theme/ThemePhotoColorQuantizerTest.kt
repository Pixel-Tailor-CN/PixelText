package vip.mystery0.pixel.text.domain.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePhotoColorQuantizerTest {

    @Test
    fun goldenPureSolidColorsExtractExactSeedAcrossSmallAndDownsampledSizes() {
        val goldenColors = listOf(
            0xFFD32F2F.toInt(),
            0xFF2E7D32.toInt(),
            0xFF1565C0.toInt(),
            0xFFEF6C00.toInt(),
        )
        for (color in goldenColors) {
            val small = IntArray(64 * 64) { color }
            assertEquals(
                "small pure color should extract exact seed",
                color,
                ThemePhotoColorQuantizer.extractSeedColor(small, 64, 64),
            )

            val large = IntArray(256 * 256) { color }
            assertEquals(
                "downsampled pure color should extract exact seed",
                color,
                ThemePhotoColorQuantizer.extractSeedColor(large, 256, 256),
            )
        }

        // 纯不透明中性灰应正常产生非空不透明种子，不误判为无色透明。
        val neutral = IntArray(32 * 32) { 0xFF808080.toInt() }
        val neutralSeed = ThemePhotoColorQuantizer.extractSeedColor(neutral, 32, 32)
        assertNotNull(neutralSeed)
        assertEquals(0xFF, neutralSeed!! ushr 24)
    }

    @Test
    fun transparencyAndAlphaThresholdExcludeBelow128AndKeep128AndAbove() {
        val fullyTransparent = IntArray(64 * 64) { 0x002E7D32 }
        assertNull(ThemePhotoColorQuantizer.extractSeedColor(fullyTransparent, 64, 64))

        val belowThreshold = IntArray(64 * 64) { 0x7F2E7D32 }
        assertNull(ThemePhotoColorQuantizer.extractSeedColor(belowThreshold, 64, 64))

        val belowThresholdDownsampled = IntArray(256 * 256) { 0x7F1565C0 }
        assertNull(ThemePhotoColorQuantizer.extractSeedColor(belowThresholdDownsampled, 256, 256))

        val atThreshold = IntArray(64 * 64) { 0x802E7D32.toInt() }
        assertEquals(
            0xFF2E7D32.toInt(),
            ThemePhotoColorQuantizer.extractSeedColor(atThreshold, 64, 64),
        )

        val atThresholdDownsampled = IntArray(256 * 256) { 0x801565C0.toInt() }
        assertEquals(
            0xFF1565C0.toInt(),
            ThemePhotoColorQuantizer.extractSeedColor(atThresholdDownsampled, 256, 256),
        )

        val aboveThresholdDownsampled = IntArray(256 * 256) { 0x81EF6C00.toInt() }
        assertEquals(
            0xFFEF6C00.toInt(),
            ThemePhotoColorQuantizer.extractSeedColor(aboveThresholdDownsampled, 256, 256),
        )
    }

    @Test
    fun transparentAndSubThresholdRegionsNeverDrownOutVisibleColor() {
        val width = 256
        val height = 256
        val pixels = IntArray(width * height) { index ->
            if (index % 2 == 0) 0x00D32F2F else 0x7FD32F2F
        }
        // 仅在右下角保留约 4% 的不透明蓝色像素，96% 为透明/半透明红色。
        val blue = 0xFF1565C0.toInt()
        for (y in 204 until height) {
            for (x in 204 until width) {
                pixels[y * width + x] = blue
            }
        }
        assertEquals(
            blue,
            ThemePhotoColorQuantizer.extractSeedColor(pixels, width, height),
        )

        // 极端稀疏可见像素：512x512 透明画布中仅有 2x2 不透明绿色块，降采样不得漏掉。
        val sparseW = 512
        val sparseH = 512
        val green = 0xFF2E7D32.toInt()
        val sparsePixels = IntArray(sparseW * sparseH) { 0x00000000 }
        for (y in 5..6) {
            for (x in 3..4) {
                sparsePixels[y * sparseW + x] = green
            }
        }
        assertEquals(
            green,
            ThemePhotoColorQuantizer.extractSeedColor(sparsePixels, sparseW, sparseH),
        )
    }

    @Test
    fun dominantColorWinsOverMinorityNeutralPixelsWhenDownsampled() {
        val width = 400
        val height = 300
        val green = 0xFF2E7D32.toInt()
        val gray = 0xFF757575.toInt()
        // 首尾与中心均放置少数中性灰，主体绿色居中环绕，避免“取首/末/中心像素”捷径误过。
        val greenMajority = buildBorderAndCenterMinorityImage(
            width = width,
            height = height,
            dominantColor = green,
            minorityColor = gray,
        )
        assertEquals(gray, greenMajority.first())
        assertEquals(gray, greenMajority.last())
        assertEquals(gray, greenMajority[(height / 2) * width + (width / 2)])

        val greenSeed = ThemePhotoColorQuantizer.extractSeedColor(greenMajority, width, height)
        assertNotNull(greenSeed)
        assertNotEquals(gray, greenSeed)
        val gR = (greenSeed!! ushr 16) and 0xFF
        val gG = (greenSeed ushr 8) and 0xFF
        val gB = greenSeed and 0xFF
        assertTrue(
            "expected green-dominant seed but got 0x${greenSeed.toUInt().toString(16)}",
            gG > gR + 40 && gG > gB + 40,
        )

        val crimson = 0xFFD32F2F.toInt()
        val crimsonMajority = buildBorderAndCenterMinorityImage(
            width = width,
            height = height,
            dominantColor = crimson,
            minorityColor = gray,
        )
        assertEquals(gray, crimsonMajority.first())
        assertEquals(gray, crimsonMajority.last())
        assertEquals(gray, crimsonMajority[(height / 2) * width + (width / 2)])

        val crimsonSeed = ThemePhotoColorQuantizer.extractSeedColor(crimsonMajority, width, height)
        assertNotNull(crimsonSeed)
        assertNotEquals(gray, crimsonSeed)
        val cR = (crimsonSeed!! ushr 16) and 0xFF
        val cG = (crimsonSeed ushr 8) and 0xFF
        val cB = crimsonSeed and 0xFF
        assertTrue(
            "expected red-dominant seed but got 0x${crimsonSeed.toUInt().toString(16)}",
            cR > cG + 40 && cR > cB + 40,
        )
    }

    @Test
    fun downsampledSeedFollowsAreaWhenVividRedAndGreenSwapMajorities() {
        // 两色的 HCT 色度均约为 65，明度均约为 55，避免中性灰被降权掩盖面积颠倒。
        val red = 0xFFDE5847.toInt()
        val green = 0xFF2C9733.toInt()
        val width = 256
        val height = 200

        fun assertDominantSeed(majority: Int, minority: Int) {
            // 首尾和中心各放 10 行少数色，共 30/200 行，其余 85% 均为主色。
            val pixels = IntArray(width * height) { index ->
                when (index / width) {
                    in 0..9, in 95..104, in 190..199 -> minority
                    else -> majority
                }
            }
            val seed = ThemePhotoColorQuantizer.extractSeedColor(pixels, width, height)
            assertNotNull(seed)
            assertEquals(0xFF, seed!! ushr 24)
            assertEquals(majority and 0xFFFFFF, seed and 0xFFFFFF)
        }

        assertDominantSeed(majority = green, minority = red)
        assertDominantSeed(majority = red, minority = green)
    }

    @Test
    fun extremeAspectRatiosSinglePixelAndInvalidInputsAreHandledSafely() {
        val purple = 0xFF6750A4.toInt()
        assertEquals(
            purple,
            ThemePhotoColorQuantizer.extractSeedColor(intArrayOf(purple), 1, 1),
        )

        val teal = 0xFF00897B.toInt()
        val ultraWide = IntArray(4000 * 4) { teal }
        assertEquals(128 to 1, ThemePhotoColorQuantizer.calculateBoundedSize(4000, 4, 128))
        assertEquals(
            teal,
            ThemePhotoColorQuantizer.extractSeedColor(ultraWide, 4000, 4),
        )

        val pink = 0xFFC2185B.toInt()
        val ultraTall = IntArray(4 * 4000) { pink }
        assertEquals(1 to 128, ThemePhotoColorQuantizer.calculateBoundedSize(4, 4000, 128))
        assertEquals(
            pink,
            ThemePhotoColorQuantizer.extractSeedColor(ultraTall, 4, 4000),
        )

        // 缩略图尺寸边界：超宽压缩不归零，小图不放大。
        assertEquals(512 to 1, ThemePhotoColorQuantizer.calculateBoundedSize(4000, 4, 512))
        assertEquals(300 to 200, ThemePhotoColorQuantizer.calculateBoundedSize(300, 200, 512))

        // 非法尺寸与截断数组安全返回 null，不越界不溢出。
        assertNull(ThemePhotoColorQuantizer.extractSeedColor(IntArray(0), 0, 0))
        assertNull(ThemePhotoColorQuantizer.extractSeedColor(intArrayOf(purple), 0, 1))
        assertNull(ThemePhotoColorQuantizer.extractSeedColor(intArrayOf(purple), 1, -4))
        assertNull(ThemePhotoColorQuantizer.extractSeedColor(intArrayOf(purple), 2, 2))
        assertNull(ThemePhotoColorQuantizer.extractSeedColor(intArrayOf(purple), 100_000, 100_000))
    }

    private fun buildBorderAndCenterMinorityImage(
        width: Int,
        height: Int,
        dominantColor: Int,
        minorityColor: Int,
    ): IntArray {
        val pixels = IntArray(width * height) { dominantColor }
        // 顶部 6% 与底部 6% 行填充少数色，确保首尾像素均为少数色。
        val borderRows = (height * 6) / 100
        for (y in 0 until borderRows) {
            val topOffset = y * width
            val bottomOffset = (height - 1 - y) * width
            for (x in 0 until width) {
                pixels[topOffset + x] = minorityColor
                pixels[bottomOffset + x] = minorityColor
            }
        }
        // 中心 40x40 区域填充少数色，总少数色约占 13%，主色约占 87%。
        val centerXStart = width / 2 - 20
        val centerXEnd = width / 2 + 20
        val centerYStart = height / 2 - 20
        val centerYEnd = height / 2 + 20
        for (y in centerYStart until centerYEnd) {
            val rowOffset = y * width
            for (x in centerXStart until centerXEnd) {
                pixels[rowOffset + x] = minorityColor
            }
        }
        return pixels
    }
}
