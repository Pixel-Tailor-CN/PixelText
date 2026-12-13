package vip.mystery0.pixel.text.data.theme

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import vip.mystery0.pixel.text.domain.theme.ThemePackageFailureReason

/**
 * 独立于生产 DTO 与编解码器的合成 WebP / ZIP 构造器及纯 JVM 图片处理器，
 * 用于验证容器边界、限额、元数据清理与安全攻击面。
 */
internal object ThemePackageTestSupport {

    private val SIGNATURE_MARKER = "SYNTH_VP8L_DATA".toByteArray(StandardCharsets.US_ASCII)

    /**
     * 构造合法且可被 RIFF/VP8L 解析的最小纯净静态 WebP 字节。
     * [targetSizeBytes] 不为空时，在合法 VP8L chunk 内填充至精确总字节数（不借助 EXIF 等元数据）。
     */
    fun createCleanStaticWebp(
        width: Int,
        height: Int,
        payloadTag: String = "clean",
        targetSizeBytes: Int? = null,
    ): ByteArray {
        val vp8lPayload = buildVp8lPayload(width, height, payloadTag, targetSizeBytes)
        val chunkSize = vp8lPayload.size
        val paddedChunkSize = chunkSize + (chunkSize and 1)
        val riffSize = 4 + 8 + paddedChunkSize
        val out = ByteArrayOutputStream(8 + riffSize)
        out.writeAscii("RIFF")
        out.writeLeInt(riffSize)
        out.writeAscii("WEBP")
        out.writeAscii("VP8L")
        out.writeLeInt(chunkSize)
        out.write(vp8lPayload)
        if ((chunkSize and 1) == 1) {
            out.write(0)
        }
        return out.toByteArray()
    }

    /**
     * 直接向文件流式写出指定大小的合法纯净静态 WebP，避免在 JVM 堆上分配 16 MiB+ 数组。
     */
    fun writeCleanStaticWebpStreaming(
        file: File,
        width: Int,
        height: Int,
        totalBytes: Int,
        payloadTag: String = "stream",
    ) {
        require(totalBytes >= 64 && totalBytes % 2 == 0) {
            "totalBytes must be even and >= 64"
        }
        val chunkSize = totalBytes - 20 // 12 (RIFF+WEBP) + 8 (VP8L header)
        val riffSize = totalBytes - 8
        val header = buildVp8lHeader(width, height, payloadTag)
        require(header.size <= chunkSize)
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { out ->
            out.write("RIFF".toByteArray(StandardCharsets.US_ASCII))
            out.write(leIntBytes(riffSize))
            out.write("WEBP".toByteArray(StandardCharsets.US_ASCII))
            out.write("VP8L".toByteArray(StandardCharsets.US_ASCII))
            out.write(leIntBytes(chunkSize))
            out.write(header)
            val zeros = ByteArray(64 * 1024)
            var remaining = chunkSize - header.size
            while (remaining > 0) {
                val writeNow = minOf(remaining, zeros.size)
                out.write(zeros, 0, writeNow)
                remaining -= writeNow
            }
        }
    }

    /** 构造携带 EXIF 与 XMP 元数据的静态 WebP。 */
    fun createDirtyStaticWebpWithMetadata(
        width: Int,
        height: Int,
        exifMarker: String = "Exif\u0000\u0000GPS_LAT_31_23_LON_121_47",
        xmpMarker: String = "<x:xmpmeta>PRIVATE_CAMERA_MODEL</x:xmpmeta>",
        payloadTag: String = "dirty",
    ): ByteArray {
        val vp8lPayload = buildVp8lPayload(width, height, payloadTag, null)
        val exifBytes = exifMarker.toByteArray(StandardCharsets.UTF_8)
        val xmpBytes = xmpMarker.toByteArray(StandardCharsets.UTF_8)
        val vp8xPayload = ByteArray(10).apply {
            this[0] = 0x0C // EXIF (0x08) | XMP (0x04)
            val wMinus1 = width - 1
            val hMinus1 = height - 1
            this[4] = (wMinus1 and 0xFF).toByte()
            this[5] = ((wMinus1 ushr 8) and 0xFF).toByte()
            this[6] = ((wMinus1 ushr 16) and 0xFF).toByte()
            this[7] = (hMinus1 and 0xFF).toByte()
            this[8] = ((hMinus1 ushr 8) and 0xFF).toByte()
            this[9] = ((hMinus1 ushr 16) and 0xFF).toByte()
        }
        val body = ByteArrayOutputStream()
        body.writeChunk("VP8X", vp8xPayload)
        body.writeChunk("VP8L", vp8lPayload)
        body.writeChunk("EXIF", exifBytes)
        body.writeChunk("XMP ", xmpBytes)
        val bodyBytes = body.toByteArray()
        val out = ByteArrayOutputStream(12 + bodyBytes.size)
        out.writeAscii("RIFF")
        out.writeLeInt(4 + bodyBytes.size)
        out.writeAscii("WEBP")
        out.write(bodyBytes)
        return out.toByteArray()
    }

    /** 构造动态 WebP（含 VP8X animation 位与 ANIM/ANMF chunk）。 */
    fun createAnimatedWebp(width: Int, height: Int): ByteArray {
        val vp8xPayload = ByteArray(10).apply {
            this[0] = 0x02 // animation flag
            val wMinus1 = width - 1
            val hMinus1 = height - 1
            this[4] = (wMinus1 and 0xFF).toByte()
            this[5] = ((wMinus1 ushr 8) and 0xFF).toByte()
            this[6] = ((wMinus1 ushr 16) and 0xFF).toByte()
            this[7] = (hMinus1 and 0xFF).toByte()
            this[8] = ((hMinus1 ushr 8) and 0xFF).toByte()
            this[9] = ((hMinus1 ushr 16) and 0xFF).toByte()
        }
        val animPayload = ByteArray(6)
        val vp8lPayload = buildVp8lPayload(width, height, "frame1", null)
        val anmfPayload = ByteArray(16 + 8 + vp8lPayload.size)
        System.arraycopy("VP8L".toByteArray(StandardCharsets.US_ASCII), 0, anmfPayload, 16, 4)
        System.arraycopy(leIntBytes(vp8lPayload.size), 0, anmfPayload, 20, 4)
        System.arraycopy(vp8lPayload, 0, anmfPayload, 24, vp8lPayload.size)

        val body = ByteArrayOutputStream()
        body.writeChunk("VP8X", vp8xPayload)
        body.writeChunk("ANIM", animPayload)
        body.writeChunk("ANMF", anmfPayload)
        val bodyBytes = body.toByteArray()
        val out = ByteArrayOutputStream(12 + bodyBytes.size)
        out.writeAscii("RIFF")
        out.writeLeInt(4 + bodyBytes.size)
        out.writeAscii("WEBP")
        out.write(bodyBytes)
        return out.toByteArray()
    }

    private fun buildVp8lHeader(width: Int, height: Int, tag: String): ByteArray {
        val bits = ((height - 1) shl 14) or (width - 1)
        val tagBytes = tag.toByteArray(StandardCharsets.UTF_8)
        val out = ByteArrayOutputStream(5 + SIGNATURE_MARKER.size + 4 + tagBytes.size)
        out.write(0x2F) // VP8L signature
        out.write(leIntBytes(bits))
        out.write(SIGNATURE_MARKER)
        out.write(leIntBytes(tagBytes.size))
        out.write(tagBytes)
        return out.toByteArray()
    }

    private fun buildVp8lPayload(
        width: Int,
        height: Int,
        tag: String,
        targetTotalFileBytes: Int?,
    ): ByteArray {
        val header = buildVp8lHeader(width, height, tag)
        if (targetTotalFileBytes == null) {
            return header
        }
        val requiredPayloadSize = targetTotalFileBytes - 20
        require(requiredPayloadSize >= header.size)
        val full = ByteArray(requiredPayloadSize)
        System.arraycopy(header, 0, full, 0, header.size)
        return full
    }

    /** 构造合法纯净静态 VP8 (有损关键帧) WebP，含标准 0x9D 0x01 0x2A start code。 */
    fun createCleanStaticVp8LossyWebp(width: Int, height: Int): ByteArray {
        val vp8Payload = ByteArray(16).apply {
            // frame tag: keyframe bit0=0
            this[0] = 0x10
            this[1] = 0x00
            this[2] = 0x00
            // VP8 start code
            this[3] = 0x9D.toByte()
            this[4] = 0x01
            this[5] = 0x2A
            this[6] = (width and 0xFF).toByte()
            this[7] = ((width ushr 8) and 0x3F).toByte()
            this[8] = (height and 0xFF).toByte()
            this[9] = ((height ushr 8) and 0x3F).toByte()
        }
        val body = ByteArrayOutputStream().apply {
            writeChunk("VP8 ", vp8Payload)
        }.toByteArray()
        return ByteArrayOutputStream(12 + body.size).apply {
            writeAscii("RIFF")
            writeLeInt(4 + body.size)
            writeAscii("WEBP")
            write(body)
        }.toByteArray()
    }

    /**
     * 纯 JVM 受限图片处理器替身：WebP 与 PNG/APNG 容器结构、尺寸、动画标志及无损元数据剥离
     * 全部直接委托生产 [ThemePackageWebpScanner]、[ThemePackagePngScanner] 与 [ThemePackageWebpCleaner]，
     * 仅在需要像素解码/重编码时以窄像素替身模拟 Android `ImageDecoder`。
     */
    class JvmTestWebpImageProcessor : ThemePackageImageProcessor {
        override fun processImage(
            inputFile: File,
            outputFile: File,
            maxBytes: Long,
            maxEdgePx: Int,
        ): ThemePackageImageResult {
            if (!inputFile.isFile || inputFile.length() <= 0L) {
                return ThemePackageImageResult.InvalidOrUnsupported
            }
            if (inputFile.length() > maxBytes) {
                return ThemePackageImageResult.SizeLimitExceeded
            }

            val pngScan = ThemePackagePngScanner.scan(inputFile)
            if (pngScan.isPng) {
                if (pngScan.isAnimated) {
                    return ThemePackageImageResult.AnimatedNotAllowed
                }
                if (!pngScan.isWellFormed || pngScan.width <= 0 || pngScan.height <= 0) {
                    return ThemePackageImageResult.InvalidOrUnsupported
                }
                if (pngScan.width > maxEdgePx || pngScan.height > maxEdgePx) {
                    return ThemePackageImageResult.DimensionsExceeded(pngScan.width, pngScan.height)
                }
                val converted = createCleanStaticWebp(
                    width = pngScan.width,
                    height = pngScan.height,
                    payloadTag = "png_converted",
                )
                if (converted.size.toLong() > maxBytes) {
                    return ThemePackageImageResult.SizeLimitExceeded
                }
                outputFile.parentFile?.mkdirs()
                outputFile.writeBytes(converted)
                return ThemePackageImageResult.Valid(
                    file = outputFile,
                    width = pngScan.width,
                    height = pngScan.height,
                    reusedOriginal = false,
                )
            }

            val scan = ThemePackageWebpScanner.scan(inputFile)
            if (!scan.isWebp) {
                return ThemePackageImageResult.InvalidOrUnsupported
            }
            if (scan.isAnimated) {
                return ThemePackageImageResult.AnimatedNotAllowed
            }
            if (!scan.isWellFormed || scan.width <= 0 || scan.height <= 0) {
                return ThemePackageImageResult.InvalidOrUnsupported
            }
            if (scan.width > maxEdgePx || scan.height > maxEdgePx) {
                return ThemePackageImageResult.DimensionsExceeded(scan.width, scan.height)
            }

            outputFile.parentFile?.mkdirs()
            if (scan.isCleanStaticWebp) {
                inputFile.inputStream().use { input ->
                    outputFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                return ThemePackageImageResult.Valid(
                    file = outputFile,
                    width = scan.width,
                    height = scan.height,
                    reusedOriginal = true,
                )
            }
            if (ThemePackageWebpCleaner.hasOnlyStripSafeMetadataChunks(inputFile) &&
                ThemePackageWebpCleaner.stripMetadataToCleanWebp(inputFile, outputFile)
            ) {
                if (outputFile.length() !in 1L..maxBytes) {
                    outputFile.delete()
                    return ThemePackageImageResult.SizeLimitExceeded
                }
                return ThemePackageImageResult.Valid(
                    file = outputFile,
                    width = scan.width,
                    height = scan.height,
                    reusedOriginal = false,
                )
            }
            val cleaned = createCleanStaticWebp(
                width = scan.width,
                height = scan.height,
                payloadTag = readSyntheticTagBestEffort(inputFile) ?: "cleaned",
            )
            if (cleaned.size.toLong() > maxBytes) {
                return ThemePackageImageResult.SizeLimitExceeded
            }
            outputFile.writeBytes(cleaned)
            return ThemePackageImageResult.Valid(
                file = outputFile,
                width = scan.width,
                height = scan.height,
                reusedOriginal = false,
            )
        }

        private fun readSyntheticTagBestEffort(file: File): String? {
            return try {
                RandomAccessFile(file, "r").use { raf ->
                    val len = minOf(file.length(), 4096L).toInt()
                    val head = ByteArray(len)
                    raf.readFully(head)
                    val markerIndex = findSubarray(head, SIGNATURE_MARKER) ?: return@use null
                    val lenOffset = markerIndex + SIGNATURE_MARKER.size
                    if (lenOffset + 4 > head.size) return@use null
                    val tagLen = readLeInt(head, lenOffset)
                    val tagStart = lenOffset + 4
                    if (tagLen !in 0..64 || tagStart + tagLen > head.size) return@use null
                    String(head, tagStart, tagLen, StandardCharsets.UTF_8)
                }
            } catch (_: Throwable) {
                null
            }
        }

        private fun findSubarray(haystack: ByteArray, needle: ByteArray): Int? {
            if (needle.isEmpty() || haystack.size < needle.size) return null
            outer@ for (i in 0..(haystack.size - needle.size)) {
                for (j in needle.indices) {
                    if (haystack[i + j] != needle[j]) continue@outer
                }
                return i
            }
            return null
        }
    }

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read < 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** 独立手写 ZIP 容器（可按任意条目名、时间戳、压缩方式与字节构造）。 */
    fun writeRawZip(
        target: File,
        entries: List<RawZipEntry>,
        compressionLevel: Int = Deflater.DEFAULT_COMPRESSION,
    ) {
        target.parentFile?.mkdirs()
        ZipOutputStream(target.outputStream()).use { zos ->
            zos.setLevel(compressionLevel)
            entries.forEach { entry ->
                val zipEntry = ZipEntry(entry.name).apply {
                    time = entry.timeMillis
                    if (entry.method != null) {
                        method = entry.method
                        if (entry.method == ZipEntry.STORED) {
                            val data = entry.bytes ?: ByteArray(0)
                            size = data.size.toLong()
                            compressedSize = data.size.toLong()
                            crc = CRC32().apply { update(data) }.value
                        }
                    }
                }
                zos.putNextEntry(zipEntry)
                entry.streamWriter?.invoke(zos) ?: entry.bytes?.let { zos.write(it) }
                zos.closeEntry()
            }
        }
    }

    /** 构造含重复条目名的原始 ZIP（直接拼接两个 ZIP 的本地条目并重建唯一中央目录）。 */
    fun writeDuplicateEntryZip(target: File, entries: List<Pair<String, ByteArray>>) {
        writeRawZipWithCustomCentralDirectory(
            target = target,
            entries = entries.map { (name, bytes) ->
                CustomCdEntry(name = name, bytes = bytes)
            },
        )
    }

    /** 构造含 POSIX 符号链接外部属性的 ZIP（`0xA000` in upper 16 bits）。 */
    fun writeSymlinkZip(target: File, entries: List<Pair<String, ByteArray>>, symlinkIndex: Int) {
        writeRawZipWithCustomCentralDirectory(
            target = target,
            entries = entries.mapIndexed { idx, (name, bytes) ->
                CustomCdEntry(
                    name = name,
                    bytes = bytes,
                    externalAttributes = if (idx == symlinkIndex) (0xA1FF shl 16) else (0x81A4 shl 16),
                    versionMadeBy = 0x031E,
                )
            },
        )
    }

    /** 构造在中央目录与本地头故意声明小 uncompressedSize 的压缩流炸弹。 */
    fun writeSpoofedSizeBombZip(
        target: File,
        entriesBeforeBomb: List<Pair<String, ByteArray>>,
        bombEntryName: String,
        spoofedDeclaredSize: Int,
        actualZeroBytesCount: Int,
    ) {
        val raw = ByteArrayOutputStream()
        val cdRecords = mutableListOf<ByteArray>()
        fun writeEntry(name: String, writer: (ByteArrayOutputStream) -> Unit, overrideSize: Int?) {
            val offset = raw.size()
            val nameBytes = name.toByteArray(StandardCharsets.UTF_8)
            val uncompressedBuf = ByteArrayOutputStream()
            writer(uncompressedBuf)
            val data = uncompressedBuf.toByteArray()
            val crcVal = CRC32().apply { update(data) }.value
            val compressed = deflateRaw(data)
            val reportedUncompressed = overrideSize ?: data.size

            // Local file header
            val lfh = ByteBuffer.allocate(30 + nameBytes.size).order(ByteOrder.LITTLE_ENDIAN)
            lfh.putInt(0x04034B50)
            lfh.putShort(20)
            lfh.putShort(0)
            lfh.putShort(8) // deflated
            lfh.putShort(0)
            lfh.putShort(0)
            lfh.putInt(crcVal.toInt())
            lfh.putInt(compressed.size)
            lfh.putInt(reportedUncompressed)
            lfh.putShort(nameBytes.size.toShort())
            lfh.putShort(0)
            lfh.put(nameBytes)
            raw.write(lfh.array())
            raw.write(compressed)

            val cdh = ByteBuffer.allocate(46 + nameBytes.size).order(ByteOrder.LITTLE_ENDIAN)
            cdh.putInt(0x02014B50)
            cdh.putShort(0x031E)
            cdh.putShort(20)
            cdh.putShort(0)
            cdh.putShort(8)
            cdh.putShort(0)
            cdh.putShort(0)
            cdh.putInt(crcVal.toInt())
            cdh.putInt(compressed.size)
            cdh.putInt(reportedUncompressed)
            cdh.putShort(nameBytes.size.toShort())
            cdh.putShort(0)
            cdh.putShort(0)
            cdh.putShort(0)
            cdh.putShort(0)
            cdh.putInt(0)
            cdh.putInt(offset)
            cdh.put(nameBytes)
            cdRecords += cdh.array()
        }

        entriesBeforeBomb.forEach { (name, bytes) ->
            writeEntry(name, { it.write(bytes) }, null)
        }
        writeEntry(
            bombEntryName,
            { out ->
                val chunk = ByteArray(64 * 1024)
                var rem = actualZeroBytesCount
                while (rem > 0) {
                    val n = minOf(rem, chunk.size)
                    out.write(chunk, 0, n)
                    rem -= n
                }
            },
            spoofedDeclaredSize,
        )
        val cdOffset = raw.size()
        cdRecords.forEach { raw.write(it) }
        val cdSize = raw.size() - cdOffset
        val eocd = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN)
        eocd.putInt(0x06054B50)
        eocd.putShort(0)
        eocd.putShort(0)
        eocd.putShort(cdRecords.size.toShort())
        eocd.putShort(cdRecords.size.toShort())
        eocd.putInt(cdSize)
        eocd.putInt(cdOffset)
        eocd.putShort(0)
        raw.write(eocd.array())
        target.writeBytes(raw.toByteArray())
    }

    fun writeEncryptedZip(
        target: File,
        entries: List<Pair<String, ByteArray>>,
        aes: Boolean,
    ) {
        if (target.exists()) target.delete()
        ZipFile(target, "secret123".toCharArray()).use { zip ->
            entries.forEach { (name, bytes) ->
                val params = ZipParameters().apply {
                    fileNameInZip = name
                    isEncryptFiles = true
                    encryptionMethod = if (aes) EncryptionMethod.AES else EncryptionMethod.ZIP_STANDARD
                    if (aes) {
                        aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                    }
                }
                zip.addStream(bytes.inputStream(), params)
            }
        }
    }

    fun buildManifestJson(
        name: String,
        author: String? = null,
        description: String? = null,
        source: String? = null,
        entries: Map<String, ByteArray>,
        format: String = "pixeltext-theme",
        packageVersion: Any = 1,
        extraRawEntries: List<String> = emptyList(),
        sizeOverrides: Map<String, Long> = emptyMap(),
        shaOverrides: Map<String, String> = emptyMap(),
    ): String {
        val entriesJson = buildList {
            entries.forEach { (path, bytes) ->
                val size = sizeOverrides[path] ?: bytes.size.toLong()
                val sha = shaOverrides[path] ?: sha256(bytes)
                add("""{"path":${jsonString(path)},"size":$size,"sha256":${jsonString(sha)}}""")
            }
            addAll(extraRawEntries)
        }.joinToString(",")
        return buildString {
            append("{")
            append("\"format\":").append(jsonString(format)).append(",")
            append("\"packageVersion\":").append(if (packageVersion is String) jsonString(packageVersion) else packageVersion).append(",")
            append("\"name\":").append(jsonString(name)).append(",")
            if (author != null) append("\"author\":").append(jsonString(author)).append(",")
            if (description != null) append("\"description\":").append(jsonString(description)).append(",")
            if (source != null) append("\"source\":").append(jsonString(source)).append(",")
            append("\"entries\":[").append(entriesJson).append("]")
            append("}")
        }
    }

    fun buildValidPackageBytes(
        tempDir: File,
        name: String = "山茶",
        author: String? = "作者",
        description: String? = "合成测试主题",
        source: String? = null,
        themeJson: String,
        assets: Map<String, ByteArray>,
        previewBytes: ByteArray? = null,
        zipTimeMillis: Long = 1_700_000_000_000L,
        compressionLevel: Int = Deflater.DEFAULT_COMPRESSION,
        zipMethod: Int? = null,
    ): File {
        val zipEntriesData = linkedMapOf<String, ByteArray>()
        zipEntriesData["theme.json"] = themeJson.toByteArray(StandardCharsets.UTF_8)
        assets.forEach { (id, bytes) ->
            zipEntriesData["assets/$id.webp"] = bytes
        }
        if (previewBytes != null) {
            zipEntriesData["preview.webp"] = previewBytes
        }
        val manifestBytes = buildManifestJson(
            name = name,
            author = author,
            description = description,
            source = source,
            entries = zipEntriesData,
        ).toByteArray(StandardCharsets.UTF_8)

        val outFile = File(tempDir, "pkg_${System.nanoTime()}.pttheme")
        val rawEntries = buildList {
            add(RawZipEntry("manifest.json", manifestBytes, zipTimeMillis, zipMethod))
            zipEntriesData.forEach { (path, bytes) ->
                add(RawZipEntry(path, bytes, zipTimeMillis, zipMethod))
            }
        }
        writeRawZip(outFile, rawEntries, compressionLevel)
        return outFile
    }

    fun jsonString(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        value.forEach { ch ->
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append("\\u%04x".format(ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    data class RawZipEntry(
        val name: String,
        val bytes: ByteArray? = null,
        val timeMillis: Long = 1_700_000_000_000L,
        val method: Int? = null,
        val streamWriter: ((ZipOutputStream) -> Unit)? = null,
    )

    private data class CustomCdEntry(
        val name: String,
        val bytes: ByteArray,
        val externalAttributes: Int = 0,
        val versionMadeBy: Int = 20,
    )

    private fun writeRawZipWithCustomCentralDirectory(
        target: File,
        entries: List<CustomCdEntry>,
    ) {
        val raw = ByteArrayOutputStream()
        val cdRecords = mutableListOf<ByteArray>()
        entries.forEach { entry ->
            val offset = raw.size()
            val nameBytes = entry.name.toByteArray(StandardCharsets.UTF_8)
            val crcVal = CRC32().apply { update(entry.bytes) }.value
            val lfh = ByteBuffer.allocate(30 + nameBytes.size).order(ByteOrder.LITTLE_ENDIAN)
            lfh.putInt(0x04034B50)
            lfh.putShort(20)
            lfh.putShort(0)
            lfh.putShort(0) // STORED
            lfh.putShort(0)
            lfh.putShort(0)
            lfh.putInt(crcVal.toInt())
            lfh.putInt(entry.bytes.size)
            lfh.putInt(entry.bytes.size)
            lfh.putShort(nameBytes.size.toShort())
            lfh.putShort(0)
            lfh.put(nameBytes)
            raw.write(lfh.array())
            raw.write(entry.bytes)

            val cdh = ByteBuffer.allocate(46 + nameBytes.size).order(ByteOrder.LITTLE_ENDIAN)
            cdh.putInt(0x02014B50)
            cdh.putShort(entry.versionMadeBy.toShort())
            cdh.putShort(20)
            cdh.putShort(0)
            cdh.putShort(0) // STORED
            cdh.putShort(0)
            cdh.putShort(0)
            cdh.putInt(crcVal.toInt())
            cdh.putInt(entry.bytes.size)
            cdh.putInt(entry.bytes.size)
            cdh.putShort(nameBytes.size.toShort())
            cdh.putShort(0)
            cdh.putShort(0)
            cdh.putShort(0)
            cdh.putShort(0)
            cdh.putInt(entry.externalAttributes)
            cdh.putInt(offset)
            cdh.put(nameBytes)
            cdRecords += cdh.array()
        }
        val cdOffset = raw.size()
        cdRecords.forEach { raw.write(it) }
        val cdSize = raw.size() - cdOffset
        val eocd = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN)
        eocd.putInt(0x06054B50)
        eocd.putShort(0)
        eocd.putShort(0)
        eocd.putShort(cdRecords.size.toShort())
        eocd.putShort(cdRecords.size.toShort())
        eocd.putInt(cdSize)
        eocd.putInt(cdOffset)
        eocd.putShort(0)
        raw.write(eocd.array())
        target.writeBytes(raw.toByteArray())
    }

    private fun deflateRaw(data: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        deflater.setInput(data)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            if (n > 0) out.write(buf, 0, n)
        }
        deflater.end()
        return out.toByteArray()
    }

    private fun ByteArrayOutputStream.writeAscii(text: String) {
        write(text.toByteArray(StandardCharsets.US_ASCII))
    }

    private fun ByteArrayOutputStream.writeLeInt(value: Int) {
        write(leIntBytes(value))
    }

    private fun ByteArrayOutputStream.writeChunk(fourCc: String, payload: ByteArray) {
        writeAscii(fourCc)
        writeLeInt(payload.size)
        write(payload)
        if ((payload.size and 1) == 1) {
            write(0)
        }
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

    fun assertPackageFailure(
        expectedReason: ThemePackageFailureReason,
        result: Result<*>,
    ) {
        org.junit.Assert.assertTrue(
            "expected failure=$expectedReason but was success",
            result.isFailure,
        )
        val ex = result.exceptionOrNull()
        org.junit.Assert.assertTrue(
            "expected ThemePackageException($expectedReason) but was ${ex?.let { it::class.java.simpleName }}: ${ex?.message}",
            ex is vip.mystery0.pixel.text.domain.theme.ThemePackageException,
        )
        org.junit.Assert.assertEquals(
            expectedReason,
            (ex as vip.mystery0.pixel.text.domain.theme.ThemePackageException).reason,
        )
    }

    /** 流式生成指定总字节数的惰性 InputStream（不分配大数组）。 */
    fun repeatingInputStream(pattern: ByteArray, totalBytes: Long): InputStream =
        object : InputStream() {
            private var remaining = totalBytes
            private var pos = 0

            override fun read(): Int {
                if (remaining <= 0L) return -1
                remaining--
                val b = pattern[pos].toInt() and 0xFF
                pos = (pos + 1) % pattern.size
                return b
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (remaining <= 0L) return -1
                val toRead = minOf(len.toLong(), remaining).toInt()
                var written = 0
                while (written < toRead) {
                    val chunk = minOf(toRead - written, pattern.size - pos)
                    System.arraycopy(pattern, pos, b, off + written, chunk)
                    written += chunk
                    pos = (pos + chunk) % pattern.size
                }
                remaining -= toRead
                return toRead
            }
        }
}
