package vip.mystery0.pixel.text.data.theme

import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets

internal data class WebpContainerScan(
    val isWebp: Boolean,
    val isWellFormed: Boolean,
    val width: Int,
    val height: Int,
    val isAnimated: Boolean,
    val isCleanStaticWebp: Boolean,
)

/**
 * 纯 Kotlin 流式 RIFF/WebP 容器探针：仅读取 12 字节容器头与各 chunk 8 字节头信息并跳过载荷，
 * 不把整张图片读入内存，即可在像素解码前识别超限/无效尺寸、重复或非法 chunk、
 * 动态动画（ANIM/ANMF）以及 EXIF/XMP/ICCP 等元数据。
 */
internal object ThemePackageWebpScanner {

    fun scan(file: File): WebpContainerScan {
        if (!file.isFile) {
            return notWebp()
        }
        val fileLength = file.length()
        if (fileLength < 12L) {
            return notWebp()
        }
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val header = ByteArray(12)
                raf.readFully(header)
                val isRiff = header[0] == 'R'.code.toByte() &&
                    header[1] == 'I'.code.toByte() &&
                    header[2] == 'F'.code.toByte() &&
                    header[3] == 'F'.code.toByte()
                val isWebp = header[8] == 'W'.code.toByte() &&
                    header[9] == 'E'.code.toByte() &&
                    header[10] == 'B'.code.toByte() &&
                    header[11] == 'P'.code.toByte()
                if (!isRiff || !isWebp) {
                    return@use notWebp()
                }
                val declaredRiffSize = readLeInt(header, 4).toLong() and 0xFFFFFFFFL
                if (declaredRiffSize + 8L != fileLength || fileLength < 20L) {
                    return@use malformedWebp()
                }

                var chunkIndex = 0
                var hasVp8x = false
                var hasAnimFlag = false
                var hasAnimChunk = false
                var hasAnmfChunk = false
                var hasAlphChunk = false
                var hasMetadata = false
                var imageChunkCount = 0
                var canvasWidth = 0
                var canvasHeight = 0
                var frameWidth = 0
                var frameHeight = 0

                while (raf.filePointer < fileLength) {
                    if (fileLength - raf.filePointer < 8L) {
                        return@use malformedWebp()
                    }
                    val chunkHeader = ByteArray(8)
                    raf.readFully(chunkHeader)
                    val fourCc = String(chunkHeader, 0, 4, StandardCharsets.US_ASCII)
                    val chunkSize = readLeInt(chunkHeader, 4).toLong() and 0xFFFFFFFFL
                    val paddedSize = chunkSize + (chunkSize and 1L)
                    val payloadStart = raf.filePointer
                    if (payloadStart + paddedSize > fileLength) {
                        return@use malformedWebp()
                    }

                    when (fourCc) {
                        "VP8X" -> {
                            // VP8X 若存在必须是首个 chunk，不能重复，且长度固定 10 字节。
                            if (chunkIndex != 0 || hasVp8x || chunkSize != 10L) {
                                return@use malformedWebp()
                            }
                            hasVp8x = true
                            val vp8x = ByteArray(10)
                            raf.readFully(vp8x)
                            val flags = vp8x[0].toInt() and 0xFF
                            if ((flags and 0x02) != 0) hasAnimFlag = true
                            if ((flags and 0x2C) != 0) hasMetadata = true // ICCP(0x20)/EXIF(0x08)/XMP(0x04)
                            if ((flags and 0xC1) != 0) hasMetadata = true // 未知保留位强迫重编码清理
                            canvasWidth = 1 + ((vp8x[4].toInt() and 0xFF) or
                                ((vp8x[5].toInt() and 0xFF) shl 8) or
                                ((vp8x[6].toInt() and 0xFF) shl 16))
                            canvasHeight = 1 + ((vp8x[7].toInt() and 0xFF) or
                                ((vp8x[8].toInt() and 0xFF) shl 8) or
                                ((vp8x[9].toInt() and 0xFF) shl 16))
                            if (canvasWidth <= 0 || canvasHeight <= 0) {
                                return@use malformedWebp()
                            }
                        }
                        "VP8 " -> {
                            if (chunkSize < 10L) return@use malformedWebp()
                            val vp8 = ByteArray(10)
                            raf.readFully(vp8)
                            val isKeyFrame = (vp8[0].toInt() and 0x01) == 0
                            val hasStartCode = (vp8[3].toInt() and 0xFF) == 0x9D &&
                                (vp8[4].toInt() and 0xFF) == 0x01 &&
                                (vp8[5].toInt() and 0xFF) == 0x2A
                            if (!isKeyFrame || !hasStartCode) {
                                return@use malformedWebp()
                            }
                            val w = ((vp8[6].toInt() and 0xFF) or
                                ((vp8[7].toInt() and 0xFF) shl 8)) and 0x3FFF
                            val h = ((vp8[8].toInt() and 0xFF) or
                                ((vp8[9].toInt() and 0xFF) shl 8)) and 0x3FFF
                            if (w <= 0 || h <= 0) {
                                return@use malformedWebp()
                            }
                            imageChunkCount++
                            if (imageChunkCount > 1) {
                                return@use malformedWebp()
                            }
                            frameWidth = w
                            frameHeight = h
                        }
                        "VP8L" -> {
                            if (chunkSize < 5L) return@use malformedWebp()
                            val vp8l = ByteArray(5)
                            raf.readFully(vp8l)
                            if ((vp8l[0].toInt() and 0xFF) != 0x2F) {
                                return@use malformedWebp()
                            }
                            val bits = readLeInt(vp8l, 1)
                            val w = (bits and 0x3FFF) + 1
                            val h = ((bits ushr 14) and 0x3FFF) + 1
                            if (w <= 0 || h <= 0) {
                                return@use malformedWebp()
                            }
                            imageChunkCount++
                            if (imageChunkCount > 1) {
                                return@use malformedWebp()
                            }
                            frameWidth = w
                            frameHeight = h
                        }
                        "ALPH" -> {
                            if (!hasVp8x || chunkSize < 1L || hasAlphChunk) {
                                return@use malformedWebp()
                            }
                            hasAlphChunk = true
                        }
                        "ANIM" -> {
                            if (!hasVp8x || !hasAnimFlag || chunkSize != 6L || hasAnimChunk) {
                                return@use malformedWebp(isAnimated = true)
                            }
                            hasAnimChunk = true
                        }
                        "ANMF" -> {
                            if (!hasVp8x || !hasAnimFlag || chunkSize < 16L) {
                                return@use malformedWebp(isAnimated = true)
                            }
                            hasAnmfChunk = true
                        }
                        "EXIF", "XMP ", "ICCP" -> hasMetadata = true
                        else -> hasMetadata = true
                    }
                    chunkIndex++
                    raf.seek(payloadStart + paddedSize)
                }

                val isAnimated = hasAnimFlag || hasAnimChunk || hasAnmfChunk
                if (isAnimated) {
                    val animWellFormed = hasVp8x &&
                        hasAnimFlag &&
                        hasAnimChunk &&
                        hasAnmfChunk &&
                        imageChunkCount == 0 &&
                        canvasWidth > 0 &&
                        canvasHeight > 0
                    return@use WebpContainerScan(
                        isWebp = true,
                        isWellFormed = animWellFormed,
                        width = canvasWidth,
                        height = canvasHeight,
                        isAnimated = true,
                        isCleanStaticWebp = false,
                    )
                }

                if (imageChunkCount != 1 || frameWidth <= 0 || frameHeight <= 0) {
                    return@use malformedWebp()
                }
                if (hasVp8x && (canvasWidth != frameWidth || canvasHeight != frameHeight)) {
                    return@use malformedWebp()
                }
                val finalWidth = if (hasVp8x) canvasWidth else frameWidth
                val finalHeight = if (hasVp8x) canvasHeight else frameHeight

                WebpContainerScan(
                    isWebp = true,
                    isWellFormed = true,
                    width = finalWidth,
                    height = finalHeight,
                    isAnimated = false,
                    isCleanStaticWebp = !hasMetadata,
                )
            }
        } catch (_: Throwable) {
            malformedWebp()
        }
    }

    private fun notWebp(): WebpContainerScan = WebpContainerScan(
        isWebp = false,
        isWellFormed = false,
        width = 0,
        height = 0,
        isAnimated = false,
        isCleanStaticWebp = false,
    )

    private fun malformedWebp(isAnimated: Boolean = false): WebpContainerScan = WebpContainerScan(
        isWebp = true,
        isWellFormed = false,
        width = 0,
        height = 0,
        isAnimated = isAnimated,
        isCleanStaticWebp = false,
    )

    private fun readLeInt(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
}
