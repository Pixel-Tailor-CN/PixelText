package vip.mystery0.pixel.text.data.theme

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.CRC32
import java.util.zip.Deflater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import vip.mystery0.pixel.text.data.repository.ThemeLibraryRepositoryImpl
import vip.mystery0.pixel.text.data.repository.ThemePackageRepositoryImpl
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.assertPackageFailure
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.buildValidPackageBytes
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.createCleanStaticVp8LossyWebp
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.createCleanStaticWebp
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeImageDraft
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemePackageExportRequest
import vip.mystery0.pixel.text.domain.theme.ThemePackageFailureReason
import vip.mystery0.pixel.text.domain.theme.ThemePackageImportCommitResult
import vip.mystery0.pixel.text.domain.theme.ThemePackageInstallMode
import vip.mystery0.pixel.text.domain.theme.ThemePublicInfo
import vip.mystery0.pixel.text.domain.theme.ThemeSource
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.normalized

class ThemePackageFix2Test {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var assetsDir: File
    private lateinit var draftsDir: File
    private lateinit var indexDir: File
    private lateinit var workDir: File
    private lateinit var scratchDir: File
    private lateinit var assetStore: ThemeAssetStore
    private lateinit var assetRepository: ThemeAssetRepository
    private lateinit var libraryRepository: ThemeLibraryRepositoryImpl
    private val imageProcessor = ThemePackageTestSupport.JvmTestWebpImageProcessor()
    private val scopes = mutableListOf<CoroutineScope>()
    private val seq = AtomicInteger(0)
    private var clock = 1_700_200_000_000L

    @Before
    fun setUp() {
        val root = tempFolder.newFolder("pttheme_fix2")
        assetsDir = File(root, "assets").apply { mkdirs() }
        draftsDir = File(root, "drafts").apply { mkdirs() }
        indexDir = File(root, "index").apply { mkdirs() }
        workDir = File(root, "work").apply { mkdirs() }
        scratchDir = File(root, "scratch").apply { mkdirs() }
        assetStore = ThemeAssetStore(assetsDir, draftsDir)
        assetRepository = object : ThemeAssetRepository {
            override suspend fun createDraftBackground(mode: ThemeMode, sourceUri: String): Result<ThemeImageDraft> =
                error("unused")
            override suspend fun commitDraft(draft: ThemeImageDraft): Result<ThemeImageReference> =
                assetStore.publishDraft(draft)
            override fun discardDraft(draft: ThemeImageDraft) {
                assetStore.discardDraft(draft)
            }
            override fun resolve(reference: ThemeImageReference): File? = assetStore.resolve(reference)
            override fun resolve(draft: ThemeImageDraft): File? = assetStore.resolve(draft)
            override suspend fun cleanStaleDrafts() = Unit
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }
        libraryRepository = ThemeLibraryRepositoryImpl(
            storage = ThemeLibraryStorage(indexDir, createThemeMoshi(), null),
            assets = assetStore,
            scope = scope,
            ioDispatcher = Dispatchers.IO,
        )
        runBlocking {
            assertTrue(libraryRepository.ensureLoaded().isSuccess)
        }
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
    }

    private fun newRepo(): ThemePackageRepositoryImpl = ThemePackageRepositoryImpl(
        libraryRepository = libraryRepository,
        assetRepository = assetRepository,
        codec = ThemePackageCodec(imageProcessor = imageProcessor),
        imageProcessor = imageProcessor,
        workDir = workDir,
        ioDispatcher = Dispatchers.IO,
        newThemeId = { "theme_fix2_${seq.incrementAndGet()}" },
        nowMillis = { ++clock },
    )

    // 缺陷 2 运行时复现：本机已有 Android 编码生成的 VP8X+ICCP 正式资产时，自导出后再导入仍须识别为已安装重复主题。
    @Test
    fun localAndroidIccpAssetSelfExportReimportRecognizedAsDuplicate() = runBlocking {
        val repo = newRepo()
        val cleanVp8lPayload = createCleanStaticWebp(128, 128, "android_iccp").let { full ->
            full.copyOfRange(20, full.size)
        }
        val androidIccpWebp = buildRiffWebp(
            listOf(
                "VP8X" to vp8xChunk(flags = 0x20, width = 128, height = 128),
                "ICCP" to ByteArray(456) { (it and 0xFF).toByte() },
                "VP8L" to cleanVp8lPayload,
            ),
        )
        File(assetsDir, "local_android_iccp.webp").writeBytes(androidIccpWebp)
        val theme = InstalledTheme(
            id = "theme_android_iccp",
            displayName = "本机Android图",
            originalDisplayName = "本机Android图",
            publicInfo = ThemePublicInfo(author = "作者", description = "测试自导自入指纹一致性"),
            source = ThemeSource.IMPORTED,
            installedAt = 1000L,
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(ThemeImageReference("local_android_iccp")),
                    dark = ThemeBackground.none(),
                ),
            ),
        )
        libraryRepository.update {
            it.copy(installedThemes = it.installedThemes + theme).normalized()
        }.getOrThrow()

        val exportSession = repo.prepareExport(ThemePackageExportRequest.Original("theme_android_iccp")).getOrThrow()
        val exportedFile = File(scratchDir, "android_iccp_roundtrip.pttheme")
        try {
            exportSession.writeToFile(exportedFile).getOrThrow()
        } finally {
            exportSession.release()
        }

        val importSession = repo.prepareImport(exportedFile).getOrThrow()
        try {
            assertNotNull("self-export/reimport of local VP8X+ICCP asset must match installed theme", importSession.duplicateMatch)
            assertEquals("theme_android_iccp", importSession.duplicateMatch?.themeId)
            val stagedFile = importSession.resolveAsset(importSession.previewVisuals.globalBackground.light.image!!)!!
            val stagedScan = ThemePackageWebpScanner.scan(stagedFile)
            assertTrue("re-imported clean asset must be clean static WebP", stagedScan.isCleanStaticWebp)
        } finally {
            importSession.release()
        }

        // 第二重验证：新仓库实例首次 prepareImport 在锁外仅对含 ICCP 的正式图做 1 次规范化摘要并缓存；
        // 后续 install 持锁复检不再触发任何二次解码或临时落盘。
        val localProbeCount = AtomicInteger(0)
        val countingProcessor = object : ThemePackageImageProcessor {
            override fun processImage(
                inputFile: File,
                outputFile: File,
                maxBytes: Long,
                maxEdgePx: Int,
            ): ThemePackageImageResult {
                if (inputFile.name == "local_android_iccp.webp") {
                    localProbeCount.incrementAndGet()
                }
                return imageProcessor.processImage(inputFile, outputFile, maxBytes, maxEdgePx)
            }
        }
        val coldRepo = ThemePackageRepositoryImpl(
            libraryRepository = libraryRepository,
            assetRepository = assetRepository,
            codec = ThemePackageCodec(imageProcessor = countingProcessor),
            imageProcessor = countingProcessor,
            workDir = workDir,
            ioDispatcher = Dispatchers.IO,
            newThemeId = { "theme_fix2_${seq.incrementAndGet()}" },
            nowMillis = { ++clock },
        )
        val coldImport = coldRepo.prepareImport(exportedFile).getOrThrow()
        assertEquals("cold prepareImport should canonicalize dirty local asset once outside lock", 1, localProbeCount.get())
        assertEquals("theme_android_iccp", coldImport.duplicateMatch?.themeId)
        val commitResult = coldRepo.install(
            session = coldImport,
            displayName = "本机Android图(副本)",
            mode = ThemePackageInstallMode.INSTALL_ONLY,
            allowDuplicateCopy = true,
        )
        assertTrue(commitResult is ThemePackageImportCommitResult.Installed)
        assertEquals(
            "install() lock phase must hit cached digest without re-decoding local asset",
            1,
            localProbeCount.get(),
        )
    }

    // 缺陷 1：真实 PNG chunk 结构识别（拒绝 APNG 的 acTL/fcTL/fdAT；不扫描 IDAT/tEXt 压缩或文本载荷内的同名字节）。
    @Test
    fun productionPngScannerRejectsApngAndAcceptsStaticPngWithTriggerBytesInIdatOrText() = runBlocking {
        val staticPng = buildPng(
            width = 48,
            height = 36,
            extraChunks = listOf(
                "IDAT" to deflateBytes("plain-pixel-data".toByteArray(StandardCharsets.UTF_8)),
            ),
        )
        val decoyStaticPng = buildPng(
            width = 64,
            height = 64,
            extraChunks = listOf(
                "tEXt" to "Comment\u0000acTLfcTLfdAT".toByteArray(StandardCharsets.ISO_8859_1),
                // 存储模式 zlib 块：将真实 "acTL"/"fcTL"/"fdAT" ASCII 字节原样落在 IDAT chunk 载荷里
                "IDAT" to storedZlibBytes("prefix_acTL_mid_fcTL_end_fdAT_suffix".toByteArray(StandardCharsets.US_ASCII)),
            ),
        )
        val apng = buildPng(
            width = 48,
            height = 36,
            extraChunks = listOf(
                "acTL" to byteArrayOf(0, 0, 0, 2, 0, 0, 0, 0), // 2 帧 APNG
                "fcTL" to ByteArray(26),
                "IDAT" to deflateBytes("frame-0".toByteArray(StandardCharsets.UTF_8)),
                "fcTL" to ByteArray(26),
                "fdAT" to byteArrayOf(0, 0, 0, 1) + deflateBytes("frame-1".toByteArray(StandardCharsets.UTF_8)),
            ),
        )
        val oversizedPng = buildPng(
            width = 2161,
            height = 100,
            extraChunks = listOf("IDAT" to deflateBytes(byteArrayOf(0, 1, 2, 3))),
        )
        val truncatedPng = apng.copyOfRange(0, 40)

        val staticScan = ThemePackagePngScanner.scan(File(scratchDir, "static.png").apply { writeBytes(staticPng) })
        assertTrue(staticScan.isPng)
        assertTrue(staticScan.isWellFormed)
        assertFalse(staticScan.isAnimated)
        assertEquals(48, staticScan.width)
        assertEquals(36, staticScan.height)

        val decoyScan = ThemePackagePngScanner.scan(File(scratchDir, "decoy_static.png").apply { writeBytes(decoyStaticPng) })
        assertTrue(decoyScan.isPng)
        assertTrue("static PNG with trigger bytes in IDAT/tEXt must remain well-formed", decoyScan.isWellFormed)
        assertFalse("decoy bytes inside IDAT/tEXt must NOT trigger animated detection", decoyScan.isAnimated)
        assertEquals(64, decoyScan.width)
        assertEquals(64, decoyScan.height)

        val apngScan = ThemePackagePngScanner.scan(File(scratchDir, "anim_apng.png").apply { writeBytes(apng) })
        assertTrue(apngScan.isPng)
        assertTrue("2-frame APNG with acTL/fcTL/fdAT must be detected as animated", apngScan.isAnimated)

        val oversizedScan = ThemePackagePngScanner.scan(File(scratchDir, "oversized.png").apply { writeBytes(oversizedPng) })
        assertTrue(oversizedScan.isPng)
        assertTrue(oversizedScan.isWellFormed)
        assertEquals(2161, oversizedScan.width)

        val truncScan = ThemePackagePngScanner.scan(File(scratchDir, "trunc.png").apply { writeBytes(truncatedPng) })
        assertTrue(truncScan.isPng)
        assertFalse(truncScan.isWellFormed)

        // 驱动与 Android 共享同一结构判断的端到端导入：APNG 被拒，带伪触发字节的静态 PNG 正常入包
        val repo = newRepo()
        val detailThemeJson = """
            {
              "themeVersion": 1,
              "colorSource": {"kind": "SYSTEM_DYNAMIC", "paletteVersion": 1, "useSameSeed": true},
              "globalBackground": {"light": {"kind": "NONE"}, "dark": {"kind": "NONE"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"},
              "list": {"light": {"rowBackgroundOpacity": 0.86}, "dark": {"rowBackgroundOpacity": 0.86}, "backgrounds": {"light": {"kind": "INHERIT"}, "dark": {"kind": "INHERIT"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}},
              "detail": {"light": {}, "dark": {}, "backgrounds": {"light": {"kind": "IMAGE", "assetId": "bg_1"}, "dark": {"kind": "NONE"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}, "tintFromBackgroundImage": false}
            }
        """.trimIndent()
        assertPackageFailure(
            ThemePackageFailureReason.INVALID_OR_ANIMATED_IMAGE,
            repo.prepareImport(buildValidPackageBytes(scratchDir, themeJson = detailThemeJson, assets = mapOf("bg_1" to apng))),
        )
        assertPackageFailure(
            ThemePackageFailureReason.LIMIT_EXCEEDED,
            repo.prepareImport(buildValidPackageBytes(scratchDir, themeJson = detailThemeJson, assets = mapOf("bg_1" to oversizedPng))),
        )
        val okSession = repo.prepareImport(
            buildValidPackageBytes(scratchDir, themeJson = detailThemeJson, assets = mapOf("bg_1" to decoyStaticPng)),
        ).getOrThrow()
        try {
            val outAsset = okSession.resolveAsset(ThemeImageReference("bg_1"))!!
            assertTrue(ThemePackageWebpScanner.scan(outAsset).isCleanStaticWebp)
        } finally {
            okSession.release()
        }
    }

    // 缺陷 2：Android VP8X+ICCP 输出一次规范化剥离非视觉元数据并保留 VP8/VP8L/ALPH；后续循环 100% 原字节复用不退化。
    @Test
    fun webpCleanerStripsAndroidIccpOnceAndSubsequentCyclesReuseExactBytes() {
        val rawLossyPayload = createCleanStaticVp8LossyWebp(120, 80).let { it.copyOfRange(20, it.size) }
        val androidLossyWithIccp = buildRiffWebp(
            listOf(
                "VP8X" to vp8xChunk(flags = 0x20, width = 120, height = 80),
                "ICCP" to ByteArray(456) { ((it * 7) and 0xFF).toByte() },
                "VP8 " to rawLossyPayload,
            ),
        )
        val inLossy = File(scratchDir, "android_lossy_iccp.webp").apply { writeBytes(androidLossyWithIccp) }
        val outLossy = File(scratchDir, "cleaned_lossy.webp")
        assertTrue(ThemePackageWebpCleaner.stripMetadataToCleanWebp(inLossy, outLossy))
        val lossyScan = ThemePackageWebpScanner.scan(outLossy)
        assertTrue(lossyScan.isWebp)
        assertTrue(lossyScan.isWellFormed)
        assertFalse(lossyScan.isAnimated)
        assertTrue("stripped Android VP8X+ICCP must be clean static WebP", lossyScan.isCleanStaticWebp)
        assertEquals(120, lossyScan.width)
        assertEquals(80, lossyScan.height)
        assertEquals(listOf("VP8 "), listWebpFourCcs(outLossy.readBytes()))

        // 含 ALPH + ICCP 时：保留 ALPH 位 (0x10) 与 ALPH 载荷，仅清除 ICCP 位与 chunk
        val fakeAlphPayload = ByteArray(24) { 0x42 }
        val androidAlphaIccp = buildRiffWebp(
            listOf(
                "VP8X" to vp8xChunk(flags = 0x30, width = 120, height = 80), // ICCP(0x20) | ALPH(0x10)
                "ICCP" to ByteArray(456) { 0x11 },
                "ALPH" to fakeAlphPayload,
                "VP8 " to rawLossyPayload,
            ),
        )
        val inAlpha = File(scratchDir, "android_alpha_iccp.webp").apply { writeBytes(androidAlphaIccp) }
        val outAlpha = File(scratchDir, "cleaned_alpha.webp")
        assertTrue(ThemePackageWebpCleaner.stripMetadataToCleanWebp(inAlpha, outAlpha))
        val alphaScan = ThemePackageWebpScanner.scan(outAlpha)
        assertTrue(alphaScan.isCleanStaticWebp)
        assertEquals(120, alphaScan.width)
        assertEquals(80, alphaScan.height)
        assertEquals(listOf("VP8X", "ALPH", "VP8 "), listWebpFourCcs(outAlpha.readBytes()))
        val cleanAlphaBytes = outAlpha.readBytes()
        assertEquals(0x10, cleanAlphaBytes[20].toInt() and 0xFF) // 仅保留 ALPH 标志

        // 4 轮连续经过处理器：第 1 轮规范化清理，第 2~4 轮必须 100% 字节相等且 reusedOriginal=true
        var currentFile = inLossy
        lateinit var cycle1Bytes: ByteArray
        for (cycle in 1..4) {
            val cycleOut = File(scratchDir, "cycle_$cycle.webp")
            val result = imageProcessor.processImage(
                inputFile = currentFile,
                outputFile = cycleOut,
                maxBytes = 16L * 1024 * 1024,
                maxEdgePx = 2160,
            )
            assertTrue("cycle $cycle must be Valid, was=$result", result is ThemePackageImageResult.Valid)
            val valid = result as ThemePackageImageResult.Valid
            val bytes = cycleOut.readBytes()
            if (cycle == 1) {
                assertFalse(valid.reusedOriginal)
                assertTrue(ThemePackageWebpScanner.scan(cycleOut).isCleanStaticWebp)
                cycle1Bytes = bytes
            } else {
                assertTrue("cycle $cycle must reuse clean WebP original bytes", valid.reusedOriginal)
                assertArrayEquals("cycle $cycle bytes must stay identical to cycle 1", cycle1Bytes, bytes)
            }
            currentFile = cycleOut
        }

        // 不得把动态 WebP 当干净图放行
        val animFile = File(scratchDir, "anim_refuse_strip.webp").apply {
            writeBytes(ThemePackageTestSupport.createAnimatedWebp(64, 64))
        }
        assertFalse(
            ThemePackageWebpCleaner.stripMetadataToCleanWebp(animFile, File(scratchDir, "should_not_exist.webp")),
        )
    }

    private fun vp8xChunk(flags: Int, width: Int, height: Int): ByteArray = ByteArray(10).apply {
        this[0] = flags.toByte()
        val w = width - 1
        val h = height - 1
        this[4] = (w and 0xFF).toByte()
        this[5] = ((w ushr 8) and 0xFF).toByte()
        this[6] = ((w ushr 16) and 0xFF).toByte()
        this[7] = (h and 0xFF).toByte()
        this[8] = ((h ushr 8) and 0xFF).toByte()
        this[9] = ((h ushr 16) and 0xFF).toByte()
    }

    private fun buildRiffWebp(chunks: List<Pair<String, ByteArray>>): ByteArray {
        val body = ByteArrayOutputStream()
        chunks.forEach { (fourCc, payload) ->
            body.write(fourCc.toByteArray(StandardCharsets.US_ASCII))
            body.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(payload.size).array())
            body.write(payload)
            if ((payload.size and 1) == 1) body.write(0)
        }
        val bodyBytes = body.toByteArray()
        return ByteArrayOutputStream(12 + bodyBytes.size).apply {
            write("RIFF".toByteArray(StandardCharsets.US_ASCII))
            write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(4 + bodyBytes.size).array())
            write("WEBP".toByteArray(StandardCharsets.US_ASCII))
            write(bodyBytes)
        }.toByteArray()
    }

    private fun listWebpFourCcs(webpBytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        var offset = 12
        while (offset + 8 <= webpBytes.size) {
            val fourCc = String(webpBytes, offset, 4, StandardCharsets.US_ASCII)
            val size = ByteBuffer.wrap(webpBytes, offset + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            result += fourCc
            offset += 8 + size + (size and 1)
        }
        return result
    }

    private fun buildPng(
        width: Int,
        height: Int,
        extraChunks: List<Pair<String, ByteArray>>,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        val ihdr = ByteBuffer.allocate(13).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(width)
            putInt(height)
            put(8) // bit depth
            put(6) // RGBA
            put(0)
            put(0)
            put(0)
        }.array()
        writePngChunk(out, "IHDR", ihdr)
        extraChunks.forEach { (type, data) -> writePngChunk(out, type, data) }
        writePngChunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun writePngChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val typeBytes = type.toByteArray(StandardCharsets.US_ASCII)
        require(typeBytes.size == 4)
        out.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(data.size).array())
        out.write(typeBytes)
        out.write(data)
        val crc = CRC32().apply {
            update(typeBytes)
            update(data)
        }.value.toInt()
        out.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(crc).array())
    }

    private fun deflateBytes(raw: ByteArray): ByteArray {
        val deflater = Deflater()
        deflater.setInput(raw)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            if (n > 0) out.write(buf, 0, n)
        }
        deflater.end()
        return out.toByteArray()
    }

    private fun storedZlibBytes(raw: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.NO_COMPRESSION)
        deflater.setInput(raw)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            if (n > 0) out.write(buf, 0, n)
        }
        deflater.end()
        return out.toByteArray()
    }
}
