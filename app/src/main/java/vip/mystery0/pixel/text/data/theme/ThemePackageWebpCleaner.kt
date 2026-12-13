package vip.mystery0.pixel.text.data.theme

import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * 纯 Kotlin 流式 RIFF/WebP 非视觉元数据剥离工具：
 * 仅在已完成像素解码确认且方向/色彩空间无需重编码的静态 WebP 上使用，
 * 保留原始 `ALPH` 与 `VP8 `/`VP8L` 有效图像载荷，剥离 `ICCP`/`XMP `/`EXIF` 等附加块并重写准确容器头。
 */
internal object ThemePackageWebpCleaner {

    private val STRIP_SAFE_CHUNKS = setOf("VP8X", "ICCP", "XMP ", "ALPH", "VP8 ", "VP8L")

    /**
     * 判断静态 WebP 是否仅包含可直接剥离而不影响像素方向/解析的非视觉块（不含 `EXIF`、动图块或未知块）。
     * 调用前需另外确认色彩空间为 sRGB，否则非 sRGB ICCP 必须先经过解码转换。
     */
    fun hasOnlyStripSafeMetadataChunks(file: File): Boolean {
        val scan = ThemePackageWebpScanner.scan(file)
        if (!scan.isWebp || !scan.isWellFormed || scan.isAnimated || scan.width <= 0 || scan.height <= 0) {
            return false
        }
        val fileLength = file.length()
        return try {
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(12L)
                while (raf.filePointer < fileLength) {
                    val header = ByteArray(8)
                    raf.readFully(header)
                    val fourCc = String(header, 0, 4, StandardCharsets.US_ASCII)
                    if (fourCc !in STRIP_SAFE_CHUNKS) {
                        return@use false
                    }
                    val size = readLeInt(header, 4).toLong() and 0xFFFFFFFFL
                    val paddedSize = size + (size and 1L)
                    val payloadStart = raf.filePointer
                    if (fourCc == "VP8X") {
                        if (size != 10L) return@use false
                        val flags = raf.readUnsignedByte()
                        // 仅允许 ICCP(0x20)、ALPH(0x10)、XMP(0x04)，禁止 EXIF/ANIM/未知保留位直接无损剥离。
                        if ((flags and 0xCB) != 0) {
                            return@use false
                        }
                    }
                    raf.seek(payloadStart + paddedSize)
                }
                true
            }
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * 将合法静态 WebP 流式清理为不含任何非视觉元数据的纯净静态 WebP：
     * - 含 `ALPH` 时输出 `VP8X(flags=0x10) + ALPH + VP8/VP8L`；
     * - 不含 `ALPH` 时仅输出单一 `VP8/VP8L` chunk（同步移除多余 `VP8X`）。
     */
    fun stripMetadataToCleanWebp(inputFile: File, outputFile: File): Boolean {
        val scan = ThemePackageWebpScanner.scan(inputFile)
        if (!scan.isWebp || !scan.isWellFormed || scan.isAnimated || scan.width <= 0 || scan.height <= 0) {
            return false
        }
        val fileLength = inputFile.length()
        val keptChunks = mutableListOf<KeptChunk>()
        try {
            RandomAccessFile(inputFile, "r").use { raf ->
                raf.seek(12L)
                while (raf.filePointer < fileLength) {
                    if (fileLength - raf.filePointer < 8L) return false
                    val header = ByteArray(8)
                    raf.readFully(header)
                    val fourCc = String(header, 0, 4, StandardCharsets.US_ASCII)
                    val size = readLeInt(header, 4).toLong() and 0xFFFFFFFFL
                    val paddedSize = size + (size and 1L)
                    val payloadStart = raf.filePointer
                    if (payloadStart + paddedSize > fileLength) return false
                    if (fourCc == "ALPH" || fourCc == "VP8 " || fourCc == "VP8L") {
                        keptChunks += KeptChunk(fourCc = fourCc, payloadStart = payloadStart, size = size)
                    }
                    raf.seek(payloadStart + paddedSize)
                }
            }
        } catch (_: Throwable) {
            return false
        }

        val imageChunk = keptChunks.singleOrNull { it.fourCc == "VP8 " || it.fourCc == "VP8L" }
            ?: return false
        val alphChunk = keptChunks.singleOrNull { it.fourCc == "ALPH" }
        val orderedChunks = if (alphChunk != null) listOf(alphChunk, imageChunk) else listOf(imageChunk)
        val hasAlph = alphChunk != null
        val vp8xSectionBytes = if (hasAlph) 18L else 0L
        val chunksTotalBytes = orderedChunks.sumOf { 8L + it.size + (it.size and 1L) }
        val riffSize = 4L + vp8xSectionBytes + chunksTotalBytes
        if (riffSize > 0xFFFF_FFFFL) return false

        val parent = outputFile.parentFile ?: return false
        parent.mkdirs()
        val tempFile = File(parent, "${outputFile.name}.strip-${UUID.randomUUID()}")
        try {
            RandomAccessFile(inputFile, "r").use { raf ->
                FileOutputStream(tempFile).use { out ->
                    out.write("RIFF".toByteArray(StandardCharsets.US_ASCII))
                    out.write(leIntBytes(riffSize.toInt()))
                    out.write("WEBP".toByteArray(StandardCharsets.US_ASCII))
                    if (hasAlph) {
                        out.write("VP8X".toByteArray(StandardCharsets.US_ASCII))
                        out.write(leIntBytes(10))
                        out.write(buildVp8xPayload(flags = 0x10, width = scan.width, height = scan.height))
                    }
                    val buffer = ByteArray(64 * 1024)
                    for (chunk in orderedChunks) {
                        out.write(chunk.fourCc.toByteArray(StandardCharsets.US_ASCII))
                        out.write(leIntBytes(chunk.size.toInt()))
                        raf.seek(chunk.payloadStart)
                        var remaining = chunk.size
                        while (remaining > 0L) {
                            val toRead = minOf(remaining, buffer.size.toLong()).toInt()
                            raf.readFully(buffer, 0, toRead)
                            out.write(buffer, 0, toRead)
                            remaining -= toRead
                        }
                        if ((chunk.size and 1L) == 1L) {
                            out.write(0)
                        }
                    }
                    out.flush()
                    out.fd.sync()
                }
            }

            val verified = ThemePackageWebpScanner.scan(tempFile)
            if (!verified.isWebp ||
                !verified.isWellFormed ||
                verified.isAnimated ||
                !verified.isCleanStaticWebp ||
                verified.width != scan.width ||
                verified.height != scan.height
            ) {
                return false
            }

            try {
                Files.move(
                    tempFile.toPath(),
                    outputFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(
                    tempFile.toPath(),
                    outputFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
            return true
        } catch (_: Throwable) {
            return false
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    private data class KeptChunk(
        val fourCc: String,
        val payloadStart: Long,
        val size: Long,
    )

    private fun buildVp8xPayload(flags: Int, width: Int, height: Int): ByteArray = ByteArray(10).apply {
        this[0] = flags.toByte()
        val wMinus1 = width - 1
        val hMinus1 = height - 1
        this[4] = (wMinus1 and 0xFF).toByte()
        this[5] = ((wMinus1 ushr 8) and 0xFF).toByte()
        this[6] = ((wMinus1 ushr 16) and 0xFF).toByte()
        this[7] = (hMinus1 and 0xFF).toByte()
        this[8] = ((hMinus1 ushr 8) and 0xFF).toByte()
        this[9] = ((hMinus1 ushr 16) and 0xFF).toByte()
    }

    private fun leIntBytes(value: Int): ByteArray = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value ushr 8) and 0xFF).toByte(),
        ((value ushr 16) and 0xFF).toByte(),
        ((value ushr 24) and 0xFF).toByte(),
    )

    private fun readLeInt(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
}
