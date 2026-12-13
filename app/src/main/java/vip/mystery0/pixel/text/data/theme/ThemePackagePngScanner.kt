package vip.mystery0.pixel.text.data.theme

import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets

internal data class PngContainerScan(
    val isPng: Boolean,
    val isWellFormed: Boolean,
    val width: Int,
    val height: Int,
    val isAnimated: Boolean,
)

/**
 * 纯 Kotlin 流式 PNG/APNG 结构探针：
 * 仅校验 8 字节 PNG 签名与顶层 chunk 头部（长度、4 字节类型与边界），
 * 通过文件寻址跳过 `IDAT`/`tEXt` 等数据载荷，既不把整图读入内存，
 * 也不会被压缩数据或文本元数据中的 `acTL`/`fcTL`/`fdAT` 同名字节误判。
 */
internal object ThemePackagePngScanner {

    private val PNG_SIGNATURE = byteArrayOf(
        0x89.toByte(),
        0x50,
        0x4E,
        0x47,
        0x0D,
        0x0A,
        0x1A,
        0x0A,
    )

    fun scan(file: File): PngContainerScan {
        if (!file.isFile) {
            return notPng()
        }
        val fileLength = file.length()
        if (fileLength < PNG_SIGNATURE.size.toLong()) {
            return notPng()
        }
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val signature = ByteArray(PNG_SIGNATURE.size)
                raf.readFully(signature)
                if (!signature.contentEquals(PNG_SIGNATURE)) {
                    return@use notPng()
                }

                var chunkIndex = 0
                var hasIhdr = false
                var hasIdat = false
                var hasIend = false
                var isAnimated = false
                var width = 0
                var height = 0

                while (raf.filePointer < fileLength) {
                    if (fileLength - raf.filePointer < 8L) {
                        return@use malformedPng(isAnimated)
                    }
                    val chunkHeader = ByteArray(8)
                    raf.readFully(chunkHeader)
                    val rawLength = readBeInt(chunkHeader, 0).toLong() and 0xFFFFFFFFL
                    // PNG 规范规定 chunk length 为 31 位无符号非负整数（< 2^31）。
                    if ((rawLength and 0x8000_0000L) != 0L) {
                        return@use malformedPng(isAnimated)
                    }
                    for (i in 4..7) {
                        val b = chunkHeader[i].toInt() and 0xFF
                        val isAsciiLetter = (b in 'A'.code..'Z'.code) || (b in 'a'.code..'z'.code)
                        if (!isAsciiLetter) {
                            return@use malformedPng(isAnimated)
                        }
                    }
                    val type = String(chunkHeader, 4, 4, StandardCharsets.US_ASCII)
                    val payloadStart = raf.filePointer
                    if (rawLength > fileLength - payloadStart - 4L) {
                        return@use malformedPng(isAnimated)
                    }

                    if (chunkIndex == 0 && type != "IHDR") {
                        return@use malformedPng(isAnimated)
                    }

                    when (type) {
                        "IHDR" -> {
                            if (chunkIndex != 0 || hasIhdr || rawLength != 13L) {
                                return@use malformedPng(isAnimated)
                            }
                            hasIhdr = true
                            val ihdr = ByteArray(13)
                            raf.readFully(ihdr)
                            width = readBeInt(ihdr, 0)
                            height = readBeInt(ihdr, 4)
                            if (width <= 0 || height <= 0) {
                                return@use malformedPng(isAnimated)
                            }
                        }
                        "acTL", "fcTL", "fdAT" -> {
                            if (!hasIhdr) {
                                return@use malformedPng(isAnimated = true)
                            }
                            isAnimated = true
                        }
                        "IDAT" -> {
                            if (!hasIhdr || hasIend) {
                                return@use malformedPng(isAnimated)
                            }
                            hasIdat = true
                        }
                        "IEND" -> {
                            if (!hasIhdr || rawLength != 0L || hasIend) {
                                return@use malformedPng(isAnimated)
                            }
                            hasIend = true
                            raf.seek(payloadStart + 4L)
                            if (raf.filePointer != fileLength) {
                                return@use malformedPng(isAnimated)
                            }
                            break
                        }
                    }

                    chunkIndex++
                    raf.seek(payloadStart + rawLength + 4L)
                }

                val wellFormed = hasIhdr && hasIdat && hasIend && width > 0 && height > 0
                PngContainerScan(
                    isPng = true,
                    isWellFormed = wellFormed,
                    width = if (wellFormed || isAnimated) width else 0,
                    height = if (wellFormed || isAnimated) height else 0,
                    isAnimated = isAnimated,
                )
            }
        } catch (_: Throwable) {
            malformedPng()
        }
    }

    private fun notPng(): PngContainerScan = PngContainerScan(
        isPng = false,
        isWellFormed = false,
        width = 0,
        height = 0,
        isAnimated = false,
    )

    private fun malformedPng(isAnimated: Boolean = false): PngContainerScan = PngContainerScan(
        isPng = true,
        isWellFormed = false,
        width = 0,
        height = 0,
        isAnimated = isAnimated,
    )

    private fun readBeInt(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
}
