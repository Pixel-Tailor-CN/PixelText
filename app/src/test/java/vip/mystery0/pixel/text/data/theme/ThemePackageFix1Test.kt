package vip.mystery0.pixel.text.data.theme

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import vip.mystery0.pixel.text.data.repository.ThemeLibraryRepositoryImpl
import vip.mystery0.pixel.text.data.repository.ThemePackageRepositoryImpl
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.assertPackageFailure
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.buildValidPackageBytes
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.createCleanStaticWebp
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.jsonString
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeColorSource
import vip.mystery0.pixel.text.domain.theme.ThemeColorSourceKind
import vip.mystery0.pixel.text.domain.theme.ThemeImageDraft
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemePackageExportRequest
import vip.mystery0.pixel.text.domain.theme.ThemePackageFailureReason
import vip.mystery0.pixel.text.domain.theme.ThemePackageImportCommitResult
import vip.mystery0.pixel.text.domain.theme.ThemePublicInfo
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.normalized

/**
 * 任务 5A 第一轮整改的可复现先行红测（针对 B1–B6）。
 * 先在未修改的生产快照上执行并记录失败证据，生产修复后作为永久回归套件保留。
 */
class ThemePackageFix1Test {

    @get:Rule
    val temporary = TemporaryFolder()

    private lateinit var indexDir: File
    private lateinit var assetsDir: File
    private lateinit var draftsDir: File
    private lateinit var workDir: File
    private lateinit var scratchDir: File
    private lateinit var assetStore: ThemeAssetStore
    private lateinit var assetRepository: ThemeAssetRepository
    private lateinit var libraryRepository: ThemeLibraryRepositoryImpl
    private val imageProcessor = ThemePackageTestSupport.JvmTestWebpImageProcessor()
    private val scopes = mutableListOf<CoroutineScope>()
    private val seq = AtomicInteger(0)
    private var clock = 1_700_000_000_000L

    @Before
    fun setUp() {
        indexDir = temporary.newFolder("library")
        assetsDir = temporary.newFolder("assets")
        draftsDir = temporary.newFolder("drafts")
        workDir = temporary.newFolder("work")
        scratchDir = temporary.newFolder("scratch")
        assetStore = ThemeAssetStore(assetsDir, draftsDir, DefaultThemeFileSystem)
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
            ThemeLibraryStorage(indexDir, createThemeMoshi(), null).persist(ThemeLibrary()).getOrThrow()
            assertTrue(libraryRepository.ensureLoaded().isSuccess)
        }
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
        scopes.clear()
    }

    private fun newRepo(
        storageCheck: ThemePackageStorageCheck = DefaultThemePackageStorageCheck,
    ): ThemePackageRepositoryImpl = ThemePackageRepositoryImpl(
        libraryRepository = libraryRepository,
        assetRepository = assetRepository,
        codec = ThemePackageCodec(imageProcessor = imageProcessor, storageCheck = storageCheck),
        imageProcessor = imageProcessor,
        workDir = workDir,
        ioDispatcher = Dispatchers.IO,
        newThemeId = { "fix1_${seq.incrementAndGet()}" },
        nowMillis = { ++clock },
    )

    // B1：含合法竖线 `|` 的公开信息跨字段不能发生指纹碰撞。
    @Test
    fun publicInfoWithPipeDoesNotCollideAcrossFields() = runBlocking {
        val repo = newRepo()
        val themeJson = minimalThemeJson(paletteVersion = 1)
        val pkgA = buildValidPackageBytes(
            tempDir = scratchDir,
            name = "lake|sky",
            author = "stone",
            description = "d1|d2",
            source = "s1",
            themeJson = themeJson,
            assets = emptyMap(),
        )
        val pkgB = buildValidPackageBytes(
            tempDir = scratchDir,
            name = "lake",
            author = "sky|stone",
            description = "d1",
            source = "d2|s1",
            themeJson = themeJson,
            assets = emptyMap(),
        )

        val sessionA = repo.prepareImport(pkgA).getOrThrow()
        val hashA = sessionA.fingerprint
        val installedA = repo.install(sessionA) as ThemePackageImportCommitResult.Installed

        val sessionB = repo.prepareImport(pkgB).getOrThrow()
        assertNotEquals(hashA, sessionB.fingerprint)
        assertNull(sessionB.duplicateMatch)
        val installedB = repo.install(sessionB) as ThemePackageImportCommitResult.Installed
        assertNotEquals(installedA.themeId, installedB.themeId)

        val reimportA = repo.prepareImport(pkgA).getOrThrow()
        assertEquals(installedA.themeId, reimportA.duplicateMatch?.themeId)
        reimportA.release()
    }

    // B2：不支持的配色算法版本在导入与导出双向必须拒绝。
    @Test
    fun unsupportedPaletteVersionRejectedOnImportAndExport() = runBlocking {
        val repo = newRepo()
        val pkg999 = buildValidPackageBytes(
            tempDir = scratchDir,
            name = "FuturePalette",
            themeJson = minimalThemeJson(paletteVersion = 999),
            assets = emptyMap(),
        )
        assertPackageFailure(ThemePackageFailureReason.UNSUPPORTED_VERSION, repo.prepareImport(pkg999))

        val pkg0 = buildValidPackageBytes(
            tempDir = scratchDir,
            name = "ZeroPalette",
            themeJson = minimalThemeJson(paletteVersion = 0),
            assets = emptyMap(),
        )
        assertPackageFailure(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, repo.prepareImport(pkg0))

        // 导出也禁止生成本机无法导入的未知 paletteVersion 包。
        val badExportTheme = InstalledTheme(
            id = "theme_palette_2",
            displayName = "未来配色",
            originalDisplayName = "未来配色",
            installedAt = 1000L,
            original = ThemeVisuals(
                colorSource = ThemeColorSource(
                    kind = ThemeColorSourceKind.FIXED_SEED,
                    paletteVersion = 2,
                    useSameSeed = true,
                    lightSeedColor = 0xFF1A73E8.toInt(),
                ),
            ),
        )
        libraryRepository.update {
            it.copy(installedThemes = it.installedThemes + badExportTheme).normalized()
        }.getOrThrow()
        assertPackageFailure(
            ThemePackageFailureReason.UNSUPPORTED_VERSION,
            repo.prepareExport(ThemePackageExportRequest.Original("theme_palette_2")),
        )
    }

    // B3：导出确认后若工作资产或冻结归档被等长篡改，writeTo/writeToFile 均返回 INTEGRITY_CHECK_FAILED 且零写入不破坏原目标。
    @Test
    fun exportRejectsTamperedConfirmedAssetAndPreservesExistingTarget() = runBlocking {
        val repo = newRepo()
        val cleanBytes = createCleanStaticWebp(160, 240, "audit_art")
        File(assetsDir, "local_audit.webp").writeBytes(cleanBytes)
        val theme = InstalledTheme(
            id = "theme_audit",
            displayName = "审计主题",
            originalDisplayName = "审计主题",
            publicInfo = ThemePublicInfo(author = "作者"),
            installedAt = 1000L,
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(ThemeImageReference("local_audit")),
                    dark = ThemeBackground.none(),
                ),
            ),
        )
        libraryRepository.update {
            it.copy(installedThemes = it.installedThemes + theme).normalized()
        }.getOrThrow()

        val session = repo.prepareExport(ThemePackageExportRequest.Original("theme_audit")).getOrThrow()
        val frozenAsset = session.resolveAsset(session.assetSummaries.single().logicalId)!!
        assertArrayEquals(cleanBytes, frozenAsset.readBytes())

        // 对照：未篡改前两条路径均可正常写出完全一致的内容。
        val okTarget = File(scratchDir, "ok.pttheme")
        session.writeToFile(okTarget).getOrThrow()
        val okStream = ByteArrayOutputStream()
        session.writeTo(okStream).getOrThrow()
        assertEquals(session.estimatedPackageSizeBytes, okTarget.length())
        assertArrayEquals(okTarget.readBytes(), okStream.toByteArray())

        // 等长改写已确认的工作资产，断言流零写出且已有目标文件未被破坏。
        frozenAsset.writeBytes(ByteArray(cleanBytes.size) { 0x2A })
        val untouchedTarget = File(scratchDir, "existing_share.pttheme").apply {
            writeBytes("keep-existing-bytes".toByteArray(StandardCharsets.UTF_8))
        }
        val streamAfterTamper = ByteArrayOutputStream()
        val streamResult = session.writeTo(streamAfterTamper)
        assertPackageFailure(ThemePackageFailureReason.INTEGRITY_CHECK_FAILED, streamResult)
        assertEquals(0, streamAfterTamper.size())

        val fileResult = session.writeToFile(untouchedTarget)
        assertPackageFailure(ThemePackageFailureReason.INTEGRITY_CHECK_FAILED, fileResult)
        assertEquals("keep-existing-bytes", untouchedTarget.readText(StandardCharsets.UTF_8))

        session.release()
        assertTrue(workDir.listFiles().orEmpty().isEmpty())
    }

    // B4a：ZIP 解压阶段取消时 codec.inspect 必须直接抛出 CancellationException（不得吞成 CORRUPT_ARCHIVE）。
    @Test
    fun cancellationDuringDecompressionThrowsCancellationException() = runBlocking {
        val themeJson = """
            {
              "themeVersion": 1,
              "colorSource": {"kind": "SYSTEM_DYNAMIC", "paletteVersion": 1, "useSameSeed": true},
              "globalBackground": {"light": {"kind": "NONE"}, "dark": {"kind": "NONE"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"},
              "list": {"light": {"rowBackgroundOpacity": 0.86}, "dark": {"rowBackgroundOpacity": 0.86}, "backgrounds": {"light": {"kind": "INHERIT"}, "dark": {"kind": "INHERIT"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}},
              "detail": {"light": {}, "dark": {}, "backgrounds": {"light": {"kind": "IMAGE", "assetId": "bg_1"}, "dark": {"kind": "NONE"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}, "tintFromBackgroundImage": false}
            }
        """.trimIndent()
        val imgBytes = createCleanStaticWebp(120, 180, "cancel_decompression")
        val pkg = buildValidPackageBytes(scratchDir, themeJson = themeJson, assets = mapOf("bg_1" to imgBytes))

        var capturedJob: Job? = null
        val cancellingCodec = ThemePackageCodec(
            imageProcessor = imageProcessor,
            storageCheck = ThemePackageStorageCheck { _, _ ->
                // 提取 assets/bg_1.webp 前在生产磁盘检查回调中取消当前 Job，随后 copyLimited 检查 ensureActive。
                capturedJob?.cancel()
            },
        )
        val sessionDir = File(workDir, "inspect_cancel_session")
        var caughtException: Throwable? = null
        val decompressionJob = launch(Dispatchers.Default) {
            capturedJob = currentCoroutineContext()[Job]
            try {
                cancellingCodec.inspect(pkg, sessionDir)
                fail("expected CancellationException during decompression")
            } catch (error: Throwable) {
                caughtException = error
                if (error is CancellationException) throw error
            }
        }
        withTimeout(5000) { decompressionJob.join() }
        assertTrue(
            "expected CancellationException but was ${caughtException?.let { "${it::class.java.simpleName}:${it.message}" }}",
            caughtException is CancellationException,
        )
    }

    // B4b：阻塞流取消必须主动关闭流并有界返回 CancellationException。
    @Test
    fun cancellationDuringBlockingStreamClosesStreamAndThrowsCancellationException() = runBlocking {
        val streamOpened = CompletableDeferred<Unit>()
        val streamClosed = AtomicBoolean(false)
        val unblocked = CompletableDeferred<Unit>()
        val repo = newRepo()
        var streamCaught: Throwable? = null
        val streamJob = launch(Dispatchers.IO) {
            try {
                repo.prepareImport {
                    object : InputStream() {
                        override fun read(): Int {
                            streamOpened.complete(Unit)
                            runBlocking { unblocked.await() }
                            return -1
                        }
                        override fun close() {
                            streamClosed.set(true)
                            unblocked.complete(Unit)
                        }
                    }
                }
                fail("expected CancellationException on blocking stream")
            } catch (error: Throwable) {
                streamCaught = error
                if (error is CancellationException) throw error
            }
        }
        try {
            withTimeout(5000) { streamOpened.await() }
            streamJob.cancel()
            withTimeout(5000) { streamJob.join() }
            assertTrue("blocking input stream must be closed on cancel", streamClosed.get())
            assertTrue(
                "expected CancellationException but was ${streamCaught?.let { it::class.java.simpleName }}",
                streamCaught is CancellationException,
            )
            assertTrue(workDir.listFiles().orEmpty().isEmpty())
        } finally {
            unblocked.complete(Unit)
        }
    }

    // B5：release() 必须与在途 writeTo 串行化，写流期间不得释放快照或删工作目录。
    @Test
    fun exportReleaseSerializesWithInFlightWriteStream() = runBlocking {
        val repo = newRepo()
        val artBytes = createCleanStaticWebp(120, 120, "inflight")
        File(assetsDir, "local_inflight.webp").writeBytes(artBytes)
        val theme = InstalledTheme(
            id = "theme_inflight",
            displayName = "在途释放",
            originalDisplayName = "在途释放",
            installedAt = 1000L,
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(ThemeImageReference("local_inflight")),
                    dark = ThemeBackground.none(),
                ),
            ),
        )
        libraryRepository.update {
            it.copy(installedThemes = it.installedThemes + theme).normalized()
        }.getOrThrow()

        val session = repo.prepareExport(ThemePackageExportRequest.Original("theme_inflight")).getOrThrow()
        val enteredWrite = CompletableDeferred<Unit>()
        val allowFinishWrite = CompletableDeferred<Unit>()
        val buffer = ByteArrayOutputStream()
        val gatedOutput = object : OutputStream() {
            override fun write(b: Int) {
                if (enteredWrite.complete(Unit)) {
                    runBlocking { allowFinishWrite.await() }
                }
                buffer.write(b)
            }

            override fun write(b: ByteArray, off: Int, len: Int) {
                if (enteredWrite.complete(Unit)) {
                    runBlocking { allowFinishWrite.await() }
                }
                buffer.write(b, off, len)
            }
        }

        val writeJob = async(Dispatchers.IO) { session.writeTo(gatedOutput) }
        try {
            withTimeout(5000) { enteredWrite.await() }

            val releaseJob = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { session.release() }
            // UNDISPATCHED 确定性推进到 writeMutex.withLock 挂起点，不能提前删除工作目录或置 isReleased。
            assertFalse("in-flight writeTo must block concurrent release()", releaseJob.isCompleted)
            assertFalse("session must remain active while writeTo is in flight", session.isReleased)
            assertTrue(
                "frozen asset must remain on disk while writeTo is in flight",
                session.resolveAsset("bg_1")?.isFile == true,
            )

            allowFinishWrite.complete(Unit)
            val writeResult = withTimeout(5000) { writeJob.await() }
            assertEquals(session.estimatedPackageSizeBytes, writeResult.getOrThrow())
            val streamedBytes = buffer.toByteArray()
            assertEquals(session.estimatedPackageSizeBytes, streamedBytes.size.toLong())
            withTimeout(5000) { releaseJob.join() }
            assertTrue(session.isReleased)
            assertTrue(workDir.listFiles().orEmpty().isEmpty())

            // 验证流式写出的压缩包可完整重读导入
            repo.prepareImport { streamedBytes.inputStream() }.getOrThrow().release()
        } finally {
            allowFinishWrite.complete(Unit)
        }

        // 第二对照组：在途 writeTo 期间并发调用 release() 并立即取消 releaseJob，writeTo 仍成功且不提前释放，被取消的 release() 仍完成释放与清理。
        val session2 = repo.prepareExport(ThemePackageExportRequest.Original("theme_inflight")).getOrThrow()
        val enteredWrite2 = CompletableDeferred<Unit>()
        val allowFinishWrite2 = CompletableDeferred<Unit>()
        val buffer2 = ByteArrayOutputStream()
        val gatedOutput2 = object : OutputStream() {
            override fun write(b: Int) {
                if (enteredWrite2.complete(Unit)) {
                    runBlocking { allowFinishWrite2.await() }
                }
                buffer2.write(b)
            }

            override fun write(b: ByteArray, off: Int, len: Int) {
                if (enteredWrite2.complete(Unit)) {
                    runBlocking { allowFinishWrite2.await() }
                }
                buffer2.write(b, off, len)
            }
        }
        val writeJob2 = async(Dispatchers.IO) { session2.writeTo(gatedOutput2) }
        try {
            withTimeout(5000) { enteredWrite2.await() }
            val releaseJob2 = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { session2.release() }
            assertFalse(releaseJob2.isCompleted)
            assertFalse(session2.isReleased)

            releaseJob2.cancel()
            allowFinishWrite2.complete(Unit)
            val writeRes2 = withTimeout(5000) { writeJob2.await() }
            assertEquals(session2.estimatedPackageSizeBytes, writeRes2.getOrThrow())
            withTimeout(5000) { releaseJob2.join() }
            assertTrue(session2.isReleased)
            assertTrue(workDir.listFiles().orEmpty().isEmpty())
            repo.prepareImport { buffer2.toByteArray().inputStream() }.getOrThrow().release()
        } finally {
            allowFinishWrite2.complete(Unit)
        }
    }

    // B6：真实 ThemePackageWebpScanner 必须分别拒绝 0 尺寸 VP8、缺 start code 的 VP8、非关键帧 VP8、重复 VP8X、非首 chunk VP8X 及尺寸不一致。
    @Test
    fun productionWebpScannerRejectsMalformedVp8DuplicateVp8xAndDimensionMismatch() {
        val validVp8l = createCleanStaticWebp(100, 100, "ok").let { full ->
            // 提取 VP8L payload（跳过 12 字节 RIFF/WEBP 与 8 字节 VP8L 头）
            full.copyOfRange(20, full.size)
        }
        val vp8x100 = vp8xChunk(flags = 0x00, width = 100, height = 100)

        // 1a. VP8X(100x100) + keyframe + 合法 start code (9D 01 2A) 但宽高为 0x0
        val zeroDimVp8Payload = ByteArray(10).apply {
            this[0] = 0x10 // bit0 = 0 (keyframe)
            this[3] = 0x9D.toByte()
            this[4] = 0x01
            this[5] = 0x2A
            // bytes 6..9 remain 0 => w=0, h=0
        }
        val zeroDimVp8 = buildRiffWebp(listOf("VP8X" to vp8x100, "VP8 " to zeroDimVp8Payload))
        val sZero = ThemePackageWebpScanner.scan(File(scratchDir, "zero_dim_vp8.webp").apply { writeBytes(zeroDimVp8) })
        assertFalse("zero dimension VP8 must be rejected", sZero.isWellFormed)
        assertFalse(sZero.isCleanStaticWebp)

        // 1b. VP8X(100x100) + 宽高有效 100x100 + keyframe，但缺少 start code (9D 01 2A)
        val badStartCodeVp8Payload = ByteArray(16).apply {
            this[0] = 0x10 // bit0 = 0 (keyframe)
            this[3] = 0x00
            this[4] = 0x00
            this[5] = 0x00
            this[6] = 100.toByte()
            this[8] = 100.toByte()
        }
        val fakeVp8WithVp8x = buildRiffWebp(listOf("VP8X" to vp8x100, "VP8 " to badStartCodeVp8Payload))
        val s1 = ThemePackageWebpScanner.scan(File(scratchDir, "bad_start_code_vp8.webp").apply { writeBytes(fakeVp8WithVp8x) })
        assertFalse("VP8 missing start code with valid dimensions must be rejected", s1.isWellFormed)
        assertFalse(s1.isCleanStaticWebp)

        // 1c. 非关键帧 VP8（bit0 == 1，带合法 start code 9D 01 2A 与 100x100 尺寸）
        val nonKeyframeVp8Payload = ByteArray(16).apply {
            this[0] = 0x11 // bit0 = 1 (interframe / non-keyframe)
            this[3] = 0x9D.toByte()
            this[4] = 0x01
            this[5] = 0x2A
            this[6] = 100.toByte()
            this[8] = 100.toByte()
        }
        val nonKeyframeVp8 = buildRiffWebp(listOf("VP8X" to vp8x100, "VP8 " to nonKeyframeVp8Payload))
        val sNonKey = ThemePackageWebpScanner.scan(File(scratchDir, "non_keyframe_vp8.webp").apply { writeBytes(nonKeyframeVp8) })
        assertFalse("non-keyframe VP8 must be rejected", sNonKey.isWellFormed)

        // 2. 重复 VP8X chunk 与非首个 chunk 的 VP8X
        val dupVp8x = buildRiffWebp(listOf("VP8X" to vp8x100, "VP8X" to vp8x100, "VP8L" to validVp8l))
        val s2 = ThemePackageWebpScanner.scan(File(scratchDir, "dup_vp8x.webp").apply { writeBytes(dupVp8x) })
        assertFalse("duplicate VP8X must be rejected", s2.isWellFormed)

        val nonFirstVp8x = buildRiffWebp(listOf("VP8L" to validVp8l, "VP8X" to vp8x100))
        val sNonFirst = ThemePackageWebpScanner.scan(File(scratchDir, "non_first_vp8x.webp").apply { writeBytes(nonFirstVp8x) })
        assertFalse("non-first VP8X must be rejected", sNonFirst.isWellFormed)

        // 3. VP8X (200x200) 与 VP8L (100x100) 尺寸不一致
        val vp8x200 = vp8xChunk(flags = 0x00, width = 200, height = 200)
        val mismatch = buildRiffWebp(listOf("VP8X" to vp8x200, "VP8L" to validVp8l))
        val f3 = File(scratchDir, "mismatch_vp8x_vp8l.webp").apply { writeBytes(mismatch) }
        val s3 = ThemePackageWebpScanner.scan(f3)
        assertFalse("mismatched VP8X vs frame dimensions must be rejected", s3.isWellFormed)

        // 4. 正向对照：真实仓库插画静态 WebP 合法，正常动画 WebP 被识别为 isAnimated
        val repoArt = File("src/main/res/drawable-nodpi/ill_spam_learning_guide.webp")
            .takeIf { it.isFile }
            ?: File("app/src/main/res/drawable-nodpi/ill_spam_learning_guide.webp")
        assertTrue(repoArt.isFile)
        val artScan = ThemePackageWebpScanner.scan(repoArt)
        assertTrue(artScan.isWebp)
        assertTrue(artScan.isWellFormed)
        assertFalse(artScan.isAnimated)
        assertTrue(artScan.width > 0 && artScan.height > 0)

        val animFile = File(scratchDir, "anim.webp").apply {
            writeBytes(ThemePackageTestSupport.createAnimatedWebp(128, 128))
        }
        val animScan = ThemePackageWebpScanner.scan(animFile)
        assertTrue(animScan.isAnimated)

        // 5. 端到端导入同样以 INVALID_OR_ANIMATED_IMAGE 拒收上述异常容器，不误判为 LIMIT_EXCEEDED
        val repo = newRepo()
        val detailImageThemeJson = """
            {
              "themeVersion": 1,
              "colorSource": {"kind": "SYSTEM_DYNAMIC", "paletteVersion": 1, "useSameSeed": true},
              "globalBackground": {"light": {"kind": "NONE"}, "dark": {"kind": "NONE"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"},
              "list": {"light": {"rowBackgroundOpacity": 0.86}, "dark": {"rowBackgroundOpacity": 0.86}, "backgrounds": {"light": {"kind": "INHERIT"}, "dark": {"kind": "INHERIT"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}},
              "detail": {"light": {}, "dark": {}, "backgrounds": {"light": {"kind": "IMAGE", "assetId": "bg_1"}, "dark": {"kind": "NONE"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}, "tintFromBackgroundImage": false}
            }
        """.trimIndent()
        runBlocking {
            listOf(zeroDimVp8, fakeVp8WithVp8x, nonKeyframeVp8, dupVp8x, nonFirstVp8x, mismatch).forEach { badBytes ->
                assertPackageFailure(
                    ThemePackageFailureReason.INVALID_OR_ANIMATED_IMAGE,
                    repo.prepareImport(buildValidPackageBytes(scratchDir, themeJson = detailImageThemeJson, assets = mapOf("bg_1" to badBytes))),
                )
            }
        }
    }

    // B3 扩展：缓存私有文件原子发布失败（不支持原子移动）不粗暴降级覆盖，保留原目标且清理临时文件；
    // 冻结预览图或归档自身被篡改同样触发 INTEGRITY_CHECK_FAILED。
    @Test
    fun exportAtomicPublishFailurePreservesTargetAndTamperedFrozenArchiveFails() = runBlocking {
        val delegate = DefaultThemeFileSystem
        val failMove = AtomicBoolean(false)
        val moveTriggered = AtomicBoolean(false)
        val faultFs = object : ThemeFileSystem by delegate {
            override fun moveAtomically(source: File, target: File) {
                if (failMove.get() && target.name == "share_existing.pttheme") {
                    moveTriggered.set(true)
                    throw java.nio.file.AtomicMoveNotSupportedException(source.path, target.path, "injected")
                }
                delegate.moveAtomically(source, target)
            }
        }
        val faultCodec = ThemePackageCodec(imageProcessor = imageProcessor, fileSystem = faultFs)
        val repo = ThemePackageRepositoryImpl(
            libraryRepository = libraryRepository,
            assetRepository = assetRepository,
            codec = faultCodec,
            imageProcessor = imageProcessor,
            workDir = workDir,
            ioDispatcher = Dispatchers.IO,
        )
        val artBytes = createCleanStaticWebp(120, 120, "atomic_art")
        File(assetsDir, "local_atomic.webp").writeBytes(artBytes)
        val theme = InstalledTheme(
            id = "theme_atomic",
            displayName = "原子写出",
            originalDisplayName = "原子写出",
            installedAt = 1000L,
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(ThemeImageReference("local_atomic")),
                    dark = ThemeBackground.none(),
                ),
            ),
        )
        libraryRepository.update { it.copy(installedThemes = it.installedThemes + theme).normalized() }.getOrThrow()

        val previewBytes = createCleanStaticWebp(100, 100, "frozen_prev")
        val session = repo.prepareExport(
            ThemePackageExportRequest.Original("theme_atomic"),
            previewImageBytes = previewBytes,
        ).getOrThrow()

        val shareDir = File(scratchDir, "share_cache").apply { mkdirs() }
        val existingShare = File(shareDir, "share_existing.pttheme").apply {
            writeText("previous-share-content")
        }

        // 注入原子移动失败：必须触发并失败，且不覆盖 existingShare、不遗留 .tmp-
        failMove.set(true)
        assertPackageFailure(ThemePackageFailureReason.IO_ERROR, session.writeToFile(existingShare))
        assertTrue("fault moveAtomically must have been triggered", moveTriggered.get())
        assertEquals("previous-share-content", existingShare.readText())
        assertTrue(shareDir.listFiles { f -> f.name.contains(".tmp-") }.orEmpty().isEmpty())

        // 恢复后可重试成功，长度匹配 estimatedPackageSizeBytes 且可重新导入
        failMove.set(false)
        val writtenBytes = session.writeToFile(existingShare).getOrThrow()
        assertEquals(session.estimatedPackageSizeBytes, writtenBytes)
        assertEquals(session.estimatedPackageSizeBytes, existingShare.length())
        repo.prepareImport(existingShare).getOrThrow().release()

        // 情况 A：单独等长篡改会话目录中的 preview.webp -> writeTo 与 writeToFile 均返回 INTEGRITY_CHECK_FAILED，零写入且原文件无损。
        val sessionFolder = workDir.listFiles()!!.single()
        val previewFile = File(sessionFolder, "preview.webp")
        assertTrue(previewFile.isFile)
        val prevOriginal = previewFile.readBytes()
        previewFile.writeBytes(ByteArray(prevOriginal.size) { ((prevOriginal[it].toInt() xor 0x55) and 0xFF).toByte() })
        val outAfterPreviewTamper = ByteArrayOutputStream()
        assertPackageFailure(ThemePackageFailureReason.INTEGRITY_CHECK_FAILED, session.writeTo(outAfterPreviewTamper))
        assertEquals(0, outAfterPreviewTamper.size())
        val untouchedForPreview = File(shareDir, "keep_on_preview_tamper.pttheme").apply { writeText("keep-preview") }
        assertPackageFailure(ThemePackageFailureReason.INTEGRITY_CHECK_FAILED, session.writeToFile(untouchedForPreview))
        assertEquals("keep-preview", untouchedForPreview.readText())
        assertTrue(shareDir.listFiles { f -> f.name.contains(".tmp-") }.orEmpty().isEmpty())
        session.release()
        assertTrue(workDir.listFiles().orEmpty().isEmpty())

        // 情况 B：在全新干净会话上单独等长篡改 frozen_package.pttheme（preview 未改）-> writeTo 与 writeToFile 均拒收且零写入。
        val sessionArchiveTest = repo.prepareExport(
            ThemePackageExportRequest.Original("theme_atomic"),
            previewImageBytes = previewBytes,
        ).getOrThrow()
        val archiveSessionFolder = workDir.listFiles()!!.single()
        val frozenArchive = File(archiveSessionFolder, "frozen_package.pttheme")
        assertTrue(frozenArchive.isFile)
        val frozenOriginal = frozenArchive.readBytes()
        frozenArchive.writeBytes(ByteArray(frozenOriginal.size) { ((frozenOriginal[it].toInt() xor 0x3C) and 0xFF).toByte() })
        val outAfterArchiveTamper = ByteArrayOutputStream()
        assertPackageFailure(ThemePackageFailureReason.INTEGRITY_CHECK_FAILED, sessionArchiveTest.writeTo(outAfterArchiveTamper))
        assertEquals(0, outAfterArchiveTamper.size())
        val untouchedForArchive = File(shareDir, "keep_on_archive_tamper.pttheme").apply { writeText("keep-archive") }
        assertPackageFailure(ThemePackageFailureReason.INTEGRITY_CHECK_FAILED, sessionArchiveTest.writeToFile(untouchedForArchive))
        assertEquals("keep-archive", untouchedForArchive.readText())
        assertTrue(shareDir.listFiles { f -> f.name.contains(".tmp-") }.orEmpty().isEmpty())
        sessionArchiveTest.release()
        assertTrue(workDir.listFiles().orEmpty().isEmpty())
    }

    // B5 扩展：在途 install() 与并发 release() 串行互斥；包含成功路径与 install 自身失败时不自动释放、取消中的 release() 仍独立完成清理。
    @Test
    fun importReleaseSerializesWithInFlightInstallAndCompletesCleanupOnCancel() = runBlocking {
        val delegate = DefaultThemeFileSystem
        val enteredPublish = CompletableDeferred<Unit>()
        val allowPublish = CompletableDeferred<Unit>()
        val gatedFs = object : ThemeFileSystem by delegate {
            override fun publishNoReplace(source: File, target: File) {
                if (enteredPublish.complete(Unit)) {
                    runBlocking { allowPublish.await() }
                }
                delegate.publishNoReplace(source, target)
            }
        }
        val gatedAssetStore = ThemeAssetStore(assetsDir, draftsDir, gatedFs)
        val gatedScope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }
        val gatedLibRepo = ThemeLibraryRepositoryImpl(
            storage = ThemeLibraryStorage(indexDir, createThemeMoshi(), null),
            assets = gatedAssetStore,
            scope = gatedScope,
            ioDispatcher = Dispatchers.IO,
        )
        assertTrue(gatedLibRepo.ensureLoaded().isSuccess)
        val gatedAssetRepo = object : ThemeAssetRepository {
            override suspend fun createDraftBackground(mode: ThemeMode, sourceUri: String): Result<ThemeImageDraft> = error("unused")
            override suspend fun commitDraft(draft: ThemeImageDraft): Result<ThemeImageReference> = gatedAssetStore.publishDraft(draft)
            override fun discardDraft(draft: ThemeImageDraft) { gatedAssetStore.discardDraft(draft) }
            override fun resolve(reference: ThemeImageReference): File? = gatedAssetStore.resolve(reference)
            override fun resolve(draft: ThemeImageDraft): File? = gatedAssetStore.resolve(draft)
            override suspend fun cleanStaleDrafts() = Unit
        }
        val gatedRepo = ThemePackageRepositoryImpl(
            libraryRepository = gatedLibRepo,
            assetRepository = gatedAssetRepo,
            codec = ThemePackageCodec(imageProcessor = imageProcessor),
            imageProcessor = imageProcessor,
            workDir = workDir,
            ioDispatcher = Dispatchers.IO,
            newThemeId = { "gated_${seq.incrementAndGet()}" },
            nowMillis = { ++clock },
        )

        val themeJson = """
            {
              "themeVersion": 1,
              "colorSource": {"kind": "SYSTEM_DYNAMIC", "paletteVersion": 1, "useSameSeed": true},
              "globalBackground": {"light": {"kind": "NONE"}, "dark": {"kind": "NONE"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"},
              "list": {"light": {"rowBackgroundOpacity": 0.86}, "dark": {"rowBackgroundOpacity": 0.86}, "backgrounds": {"light": {"kind": "INHERIT"}, "dark": {"kind": "INHERIT"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}},
              "detail": {"light": {}, "dark": {}, "backgrounds": {"light": {"kind": "IMAGE", "assetId": "bg_1"}, "dark": {"kind": "NONE"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}, "tintFromBackgroundImage": false}
            }
        """.trimIndent()
        val img = createCleanStaticWebp(120, 120, "gated_img")
        val pkg = buildValidPackageBytes(scratchDir, name = "在途安装", themeJson = themeJson, assets = mapOf("bg_1" to img))

        // 1. 成功路径：UNDISPATCHED 确定性抢占挂起、释放后落盘主题与资产完整存在
        val session = gatedRepo.prepareImport(pkg).getOrThrow()
        val installJob = async(Dispatchers.Default) { gatedRepo.install(session) }
        try {
            withTimeout(5000) { enteredPublish.await() }
            val releaseJob = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { session.release() }
            assertFalse("release must wait for in-flight install", releaseJob.isCompleted)
            assertFalse(session.isReleased)
            assertTrue(session.resolveAsset(ThemeImageReference("bg_1"))?.isFile == true)

            allowPublish.complete(Unit)

            val installResult = withTimeout(5000) { installJob.await() }
            assertTrue(installResult is ThemePackageImportCommitResult.Installed)
            val installedId = (installResult as ThemePackageImportCommitResult.Installed).themeId
            val installedTheme = gatedLibRepo.library.value.findTheme(installedId)!!
            val installedRef = installedTheme.original.detail.backgrounds.light.image!!
            assertArrayEquals(img, gatedAssetRepo.resolve(installedRef)!!.readBytes())
            withTimeout(5000) { releaseJob.join() }
            assertTrue(session.isReleased)
            assertTrue(workDir.listFiles().orEmpty().isEmpty())
        } finally {
            allowPublish.complete(Unit)
        }

        // 2. 失败路径：install 在 release 挂起并被取消后才恢复且失败（install 本身不触发 releaseLocked），
        // 被取消的 releaseJob 仍须自行完成 isReleased=true 与 workDir 清理。
        val enteredPublish2 = CompletableDeferred<Unit>()
        val allowPublish2 = CompletableDeferred<Unit>()
        val gatedFs2 = object : ThemeFileSystem by delegate {
            override fun publishNoReplace(source: File, target: File) {
                if (enteredPublish2.complete(Unit)) {
                    runBlocking { allowPublish2.await() }
                }
                throw java.io.IOException("injected publish failure so install fails without releasing")
            }
        }
        val gatedAssetStore2 = ThemeAssetStore(assetsDir, draftsDir, gatedFs2)
        val gatedLibRepo2 = ThemeLibraryRepositoryImpl(
            storage = ThemeLibraryStorage(indexDir, createThemeMoshi(), null),
            assets = gatedAssetStore2,
            scope = gatedScope,
            ioDispatcher = Dispatchers.IO,
        )
        assertTrue(gatedLibRepo2.ensureLoaded().isSuccess)
        val gatedAssetRepo2 = object : ThemeAssetRepository {
            override suspend fun createDraftBackground(mode: ThemeMode, sourceUri: String): Result<ThemeImageDraft> = error("unused")
            override suspend fun commitDraft(draft: ThemeImageDraft): Result<ThemeImageReference> = gatedAssetStore2.publishDraft(draft)
            override fun discardDraft(draft: ThemeImageDraft) { gatedAssetStore2.discardDraft(draft) }
            override fun resolve(reference: ThemeImageReference): File? = gatedAssetStore2.resolve(reference)
            override fun resolve(draft: ThemeImageDraft): File? = gatedAssetStore2.resolve(draft)
            override suspend fun cleanStaleDrafts() = Unit
        }
        val gatedRepo2 = ThemePackageRepositoryImpl(
            libraryRepository = gatedLibRepo2,
            assetRepository = gatedAssetRepo2,
            codec = ThemePackageCodec(imageProcessor = imageProcessor),
            imageProcessor = imageProcessor,
            workDir = workDir,
            ioDispatcher = Dispatchers.IO,
            newThemeId = { "gated_fail_${seq.incrementAndGet()}" },
            nowMillis = { ++clock },
        )
        val pkg2 = buildValidPackageBytes(scratchDir, name = "在途失败取消", themeJson = themeJson, assets = mapOf("bg_1" to img))
        val session2 = gatedRepo2.prepareImport(pkg2).getOrThrow()
        val installFailJob = async(Dispatchers.Default) { gatedRepo2.install(session2) }
        try {
            withTimeout(5000) { enteredPublish2.await() }
            val releaseJob2 = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { session2.release() }
            assertFalse("release2 must deterministically suspend on actionMutex", releaseJob2.isCompleted)
            assertFalse(session2.isReleased)

            // 先取消 releaseJob2，再放行 install2 使其失败
            releaseJob2.cancel()
            allowPublish2.complete(Unit)

            val failResult = withTimeout(5000) { installFailJob.await() }
            assertTrue("expected installFailJob to return Failed", failResult is ThemePackageImportCommitResult.Failed)
            withTimeout(5000) { releaseJob2.join() }
            assertTrue("cancelled releaseJob2 must itself mark session2 released", session2.isReleased)
            assertTrue("cancelled releaseJob2 must clean session2 workDir", workDir.listFiles().orEmpty().isEmpty())
        } finally {
            allowPublish2.complete(Unit)
        }
    }

    private fun minimalThemeJson(paletteVersion: Int): String = """
        {
          "themeVersion": 1,
          "colorSource": {"kind": "FIXED_SEED", "paletteVersion": $paletteVersion, "useSameSeed": true, "lightSeedColor": -15043608},
          "globalBackground": {"light": {"kind": "NONE"}, "dark": {"kind": "NONE"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"},
          "list": {"light": {"rowBackgroundOpacity": 0.86}, "dark": {"rowBackgroundOpacity": 0.86}, "backgrounds": {"light": {"kind": "INHERIT"}, "dark": {"kind": "INHERIT"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}},
          "detail": {"light": {}, "dark": {}, "backgrounds": {"light": {"kind": "INHERIT"}, "dark": {"kind": "INHERIT"}, "useSameBackgroundImage": false, "sharedBackgroundImageMode": "LIGHT"}, "tintFromBackgroundImage": false}
        }
    """.trimIndent()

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
}
