package vip.mystery0.pixel.text.data.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePhotoContractTest {

    @Test
    fun contentUriValidatorAndNormalizerEnforceAuthorityAndCanonicalContentScheme() {
        // 合法系统照片选择器、DocumentsProvider 与多用户标记 authority 必须放行并规范化小写 scheme。
        assertTrue(
            isSupportedPhotoContentUri(
                "content://media/picker/0/com.android.providers.media.photopicker/media/42",
            ),
        )
        assertEquals(
            "content://com.android.providers.media.documents/document/image%3A12",
            normalizeSupportedPhotoContentUri(
                "  CONTENT://com.android.providers.media.documents/document/image%3A12  ",
            ),
        )
        assertEquals(
            "content://10@com.android.providers.media.documents/document/image%3A99",
            normalizeSupportedPhotoContentUri(
                "Content://10@com.android.providers.media.documents/document/image%3A99",
            ),
        )
        assertTrue(isSupportedPhotoContentUri("content://0@media/external/images/media/7"))

        // 缺少 authority、空段、空格及非 content scheme 必须全部拒绝。
        val invalidUris = listOf(
            "",
            "   ",
            "content://",
            "content://   ",
            "content:///path",
            "content:///storage/emulated/0/DCIM/a.jpg",
            "content://?x",
            "content://#fragment",
            "content://@media/external/images/media/1",
            "content://10@/external/images/media/1",
            "content://10@20@media/external/images/media/1",
            "content://bad host/image.jpg",
            "content:/media/picker/1",
            "file:///sdcard/DCIM/photo.jpg",
            "http://example.com/photo.png",
            "https://example.com/photo.png",
            "android.resource://vip.mystery0.pixel.text/1",
            "relative/path/photo.webp",
        )
        for (uri in invalidUris) {
            assertFalse("expected rejected uri: $uri", isSupportedPhotoContentUri(uri))
            assertNull("expected null normalized uri: $uri", normalizeSupportedPhotoContentUri(uri))
        }
    }

    @Test
    fun photoSampleEqualityAndToStringDoNotExposeRawPayloadOrSeedColor() {
        // 使用两位与三位十进制字节（0x52=82, 0x49=73, 0x6B=107, 0x7B=123），避免与长度 4 碰撞。
        val sampleA = ThemePhotoSample(
            seedColor = 0xFF1565C0.toInt(),
            thumbnailBytes = byteArrayOf(0x52, 0x49, 0x6B, 0x7B),
        )
        val sampleB = ThemePhotoSample(
            seedColor = 0xFF1565C0.toInt(),
            thumbnailBytes = byteArrayOf(0x52, 0x49, 0x6B, 0x7B),
        )
        val sampleDifferentColor = ThemePhotoSample(
            seedColor = 0xFF2E7D32.toInt(),
            thumbnailBytes = byteArrayOf(0x52, 0x49, 0x6B, 0x7B),
        )
        // 同色、等长、仅末尾单字节不同：若删除 contentEquals 会直接退化为误判相等。
        val sampleDifferentLastByte = ThemePhotoSample(
            seedColor = 0xFF1565C0.toInt(),
            thumbnailBytes = byteArrayOf(0x52, 0x49, 0x6B, 0x7C),
        )

        assertEquals(sampleA, sampleB)
        assertEquals(sampleA.hashCode(), sampleB.hashCode())
        assertNotEquals(sampleA, sampleDifferentColor)
        assertNotEquals(sampleA, sampleDifferentLastByte)

        val description = sampleA.toString()
        assertTrue(description.contains("thumbnailSize=4"))
        // 禁止输出原始字节载荷（十进制列表、十六进制、ASCII 或 ByteArray 默认地址表示）。
        assertFalse(description.contains("82"))
        assertFalse(description.contains("73"))
        assertFalse(description.contains("107"))
        assertFalse(description.contains("123"))
        assertFalse(description.contains("52", ignoreCase = true))
        assertFalse(description.contains("6b", ignoreCase = true))
        assertFalse(description.contains("7b", ignoreCase = true))
        assertFalse(description.contains("RIk"))
        assertFalse(description.contains("[B@"))
        assertFalse(description.contains(sampleA.thumbnailBytes.contentToString()))
        // 禁止输出用户提取种子色（十六进制、有符号十进制、无符号十进制及字段名）。
        assertFalse(description.contains("seedColor", ignoreCase = true))
        assertFalse(description.contains("1565c0", ignoreCase = true))
        assertFalse(description.contains(sampleA.seedColor.toString()))
        assertFalse(description.contains(sampleA.seedColor.toUInt().toString()))
    }
}
