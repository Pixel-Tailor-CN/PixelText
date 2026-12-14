package vip.mystery0.pixel.text.data.theme

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import vip.mystery0.pixel.text.data.repository.ThemeLibraryRepositoryImpl
import vip.mystery0.pixel.text.data.repository.ThemePackageRepositoryImpl
import vip.mystery0.pixel.text.data.theme.ThemePackageTestSupport.createCleanStaticWebp
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.THEME_PACKAGE_MIME_TYPE
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeColorSource
import vip.mystery0.pixel.text.domain.theme.ThemeColorSourceKind
import vip.mystery0.pixel.text.domain.theme.ThemeImageDraft
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemePackageAssetSummary
import vip.mystery0.pixel.text.domain.theme.ThemePackageException
import vip.mystery0.pixel.text.domain.theme.ThemePackageExportRequest
import vip.mystery0.pixel.text.domain.theme.ThemePackageExportSession
import vip.mystery0.pixel.text.domain.theme.ThemePackageExportVariant
import vip.mystery0.pixel.text.domain.theme.ThemePackageFailureReason
import vip.mystery0.pixel.text.domain.theme.ThemePackagePublicMetadata
import vip.mystery0.pixel.text.domain.theme.ThemePublicInfo
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals

/**
 * 验证外部 ACTION_VIEW 安全边界、私有 Provider 拒绝策略及独立分享缓存目录隔离与过期清理。
 */
class ThemePackageIntentAndShareTest {

    @get:Rule
    val temporary = TemporaryFolder()

    private lateinit var cacheRoot: File
    private lateinit var shareDir: File
    private lateinit var workDir: File
    private lateinit var indexDir: File
    private lateinit var assetsDir: File
    private lateinit var draftsDir: File
    private lateinit var assetStore: ThemeAssetStore
    private lateinit var assetRepository: ThemeAssetRepository
    private lateinit var libraryRepository: ThemeLibraryRepositoryImpl
    private val imageProcessor = ThemePackageTestSupport.JvmTestWebpImageProcessor()
    private val scopes = mutableListOf<CoroutineScope>()
    private val seq = AtomicInteger(0)
    private var clock = 1_700_000_000_000L

    @Before
    fun setUp() {
        cacheRoot = temporary.newFolder("cache")
        shareDir = File(cacheRoot, ThemePackageShareStore.SHARE_DIR_NAME)
        workDir = File(cacheRoot, "theme_packages")
        indexDir = temporary.newFolder("library")
        assetsDir = temporary.newFolder("assets")
        draftsDir = temporary.newFolder("drafts")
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

    @Test
    fun externalIntentAcceptsOnlyActionViewContentWithDedicatedMimeAndSingleUri() {
        val valid = ExternalThemeIntentInput(
            action = "android.intent.action.VIEW",
            dataUriString = "content://com.android.externalstorage.documents/document/camellia.pttheme",
            dataScheme = "content",
            dataAuthority = "com.android.externalstorage.documents",
            declaredMimeType = "$THEME_PACKAGE_MIME_TYPE; charset=utf-8",
            resolvedProviderMimeType = "application/octet-stream",
            resolvedProviderPackage = "com.android.externalstorage",
            appPackageName = "vip.mystery0.pixel.text",
            hasExtraStream = false,
            clipDataCount = 1,
            clipDataUris = listOf("content://com.android.externalstorage.documents/document/camellia.pttheme"),
        )
        assertEquals(
            ExternalThemeIntentResult.Accepted("content://com.android.externalstorage.documents/document/camellia.pttheme"),
            ThemePackageExternalIntentParser.validate(valid),
        )

        val validWithoutDeclaredMimeButMatchingProviderMime = valid.copy(
            declaredMimeType = null,
            resolvedProviderMimeType = THEME_PACKAGE_MIME_TYPE,
            clipDataCount = 0,
            clipDataUris = emptyList(),
        )
        assertEquals(
            ExternalThemeIntentResult.Accepted("content://com.android.externalstorage.documents/document/camellia.pttheme"),
            ThemePackageExternalIntentParser.validate(validWithoutDeclaredMimeButMatchingProviderMime),
        )
    }

    @Test
    fun externalIntentRejectsExplicitBypassNonContentMultiFileAndOwnProviders() {
        val base = ExternalThemeIntentInput(
            action = "android.intent.action.VIEW",
            dataUriString = "content://org.example.files/theme/1",
            dataScheme = "content",
            dataAuthority = "org.example.files",
            declaredMimeType = THEME_PACKAGE_MIME_TYPE,
            resolvedProviderMimeType = THEME_PACKAGE_MIME_TYPE,
            resolvedProviderPackage = "org.example.files",
            appPackageName = "vip.mystery0.pixel.text",
            hasExtraStream = false,
            clipDataCount = 0,
            clipDataUris = emptyList(),
        )

        assertEquals(
            ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.UNSUPPORTED_ACTION),
            ThemePackageExternalIntentParser.validate(base.copy(action = "android.intent.action.SEND")),
        )
        assertEquals(
            ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.NON_CONTENT_SCHEME),
            ThemePackageExternalIntentParser.validate(base.copy(dataScheme = "file", dataUriString = "file:///sdcard/a.pttheme", dataAuthority = null)),
        )
        assertEquals(
            ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.NON_CONTENT_SCHEME),
            ThemePackageExternalIntentParser.validate(base.copy(dataScheme = "https", dataUriString = "https://example.com/a.pttheme", dataAuthority = "example.com")),
        )
        assertEquals(
            ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.MULTI_FILE_OR_STREAM),
            ThemePackageExternalIntentParser.validate(base.copy(hasExtraStream = true)),
        )
        assertEquals(
            ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.MULTI_FILE_OR_STREAM),
            ThemePackageExternalIntentParser.validate(
                base.copy(
                    clipDataCount = 2,
                    clipDataUris = listOf("content://org.example.files/theme/1", "content://org.example.files/theme/2"),
                ),
            ),
        )
        assertEquals(
            ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.MULTI_FILE_OR_STREAM),
            ThemePackageExternalIntentParser.validate(
                base.copy(
                    clipDataCount = 1,
                    clipDataUris = listOf("content://org.example.files/theme/other"),
                ),
            ),
        )
        assertEquals(
            ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.UNSUPPORTED_MIME_TYPE),
            ThemePackageExternalIntentParser.validate(base.copy(declaredMimeType = "*/*")),
        )
        assertEquals(
            ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.UNSUPPORTED_MIME_TYPE),
            ThemePackageExternalIntentParser.validate(base.copy(declaredMimeType = "application/zip")),
        )
        assertEquals(
            ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.UNSUPPORTED_MIME_TYPE),
            ThemePackageExternalIntentParser.validate(base.copy(declaredMimeType = null, resolvedProviderMimeType = "application/zip")),
        )

        // 本应用私有 Provider 必须全部拦截，包括带用户前缀的 authority 与 resolvedProviderPackage
        listOf(
            "vip.mystery0.pixel.text.theme.share",
            "0@vip.mystery0.pixel.text.theme.share",
            "vip.mystery0.pixel.text.mms.attachment",
            "vip.mystery0.pixel.text.mms.send",
            "vip.mystery0.pixel.text.mms.download",
            "vip.mystery0.pixel.text",
        ).forEach { authority ->
            assertEquals(
                "must reject own authority=$authority",
                ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.OWN_PRIVATE_PROVIDER),
                ThemePackageExternalIntentParser.validate(
                    base.copy(
                        dataAuthority = authority,
                        dataUriString = "content://$authority/item.pttheme",
                    ),
                ),
            )
        }
        assertEquals(
            ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.OWN_PRIVATE_PROVIDER),
            ThemePackageExternalIntentParser.validate(
                base.copy(
                    dataAuthority = "custom.alias.authority",
                    resolvedProviderPackage = "vip.mystery0.pixel.text",
                ),
            ),
        )
    }

    @Test
    fun prepareShareFileFailureCleansUpCreatedShareDirectory() = runBlocking {
        val shareStore = ThemePackageShareStore(
            cacheRoot = cacheRoot,
            shareDir = shareDir,
            ioDispatcher = Dispatchers.IO,
        )
        val failingSession = object : ThemePackageExportSession {
            override val sessionId: String = "export_fail_1"
            override val targetThemeId: String = "custom_1"
            override val targetRevision: Long = 0L
            override val variant: ThemePackageExportVariant = ThemePackageExportVariant.ORIGINAL
            override val metadata: ThemePackagePublicMetadata = ThemePackagePublicMetadata(
                name = "FailTheme",
                publicInfo = ThemePublicInfo(),
                assetCount = 0,
                packageSizeBytes = 128L,
            )
            override val assetSummaries: List<ThemePackageAssetSummary> = emptyList()
            override val estimatedPackageSizeBytes: Long = 128L
            override val isReleased: Boolean = false
            override fun resolveAsset(logicalId: String): File? = null
            override suspend fun writeTo(output: OutputStream): Result<Long> =
                Result.failure(ThemePackageException(ThemePackageFailureReason.IO_ERROR))
            override suspend fun writeToFile(targetFile: File): Result<Long> {
                targetFile.writeBytes(byteArrayOf(1, 2))
                return Result.failure(ThemePackageException(ThemePackageFailureReason.IO_ERROR))
            }
            override suspend fun release() = Unit
        }

        val result = shareStore.prepareShareFile(failingSession)
        assertTrue(result.isFailure)
        assertTrue(
            "failed prepareShareFile must clean up created share directory",
            shareDir.listFiles().orEmpty().isEmpty(),
        )
    }

    @Test
    fun shareStoreWritesAtomicRandomPathAndProtectsInFlightShareFromExpiryCleanup() = runBlocking {
        val repo = ThemePackageRepositoryImpl(
            libraryRepository = libraryRepository,
            assetRepository = assetRepository,
            codec = ThemePackageCodec(imageProcessor = imageProcessor),
            imageProcessor = imageProcessor,
            workDir = workDir,
            ioDispatcher = Dispatchers.IO,
            newThemeId = { "theme_${seq.incrementAndGet()}" },
            nowMillis = { ++clock },
        )
        val bgBytes = createCleanStaticWebp(64, 64, "sharebg")
        val bgRef = assetStore.stageBytes(bgBytes).getOrThrow()
        val secretName = "我的私密主题名称_DO_NOT_LEAK_IN_PATH"
        val installedTheme = InstalledTheme(
            id = "custom_1",
            displayName = secretName,
            originalDisplayName = secretName,
            publicInfo = ThemePublicInfo(author = "Tester"),
            installedAt = 100L,
            original = ThemeVisuals(
                colorSource = ThemeColorSource(kind = ThemeColorSourceKind.FIXED_SEED, lightSeedColor = 0xFF1A73E8.toInt()),
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(bgRef),
                    dark = ThemeBackground.image(bgRef),
                    useSameBackgroundImage = true,
                ),
            ),
        )
        libraryRepository.update { lib ->
            lib.copy(installedThemes = lib.installedThemes + installedTheme)
        }.getOrThrow()

        var fakeNow = 1_700_000_000_000L
        val shareStore = ThemePackageShareStore(
            cacheRoot = cacheRoot,
            shareDir = shareDir,
            ioDispatcher = Dispatchers.IO,
            nowMillis = { fakeNow },
        )

        val exportSession = repo.prepareExport(
            ThemePackageExportRequest.Original(themeId = "custom_1", expectedRevision = 0L),
        ).getOrThrow()
        try {
            // 真实写入函数挂起后取消，连同部分写入的文件一起回收。
            val partial = CompletableDeferred<File>()
            val cancelledSession = object : ThemePackageExportSession by exportSession {
                override suspend fun writeToFile(targetFile: File): Result<Long> {
                    targetFile.writeBytes(byteArrayOf(1))
                    partial.complete(targetFile)
                    awaitCancellation()
                }
            }
            val cancelled = async { shareStore.prepareShareFile(cancelledSession) }
            try {
                val file = withTimeout(5_000) { partial.await() }
                assertTrue(file.isFile)
            } finally {
                cancelled.cancel()
                withTimeout(5_000) { cancelled.join() }
            }
            assertTrue(cancelled.isCancelled)
            assertTrue(shareDir.listFiles()!!.isEmpty())

            val oldShare = shareStore.prepareShareFile(exportSession).getOrThrow()
            val writeEntered = CompletableDeferred<File>()
            val writeGate = CompletableDeferred<Unit>()
            val gatedSession = object : ThemePackageExportSession by exportSession {
                override suspend fun writeToFile(targetFile: File): Result<Long> {
                    writeEntered.complete(targetFile)
                    writeGate.await()
                    return exportSession.writeToFile(targetFile)
                }
            }
            val shareDeferred = async { shareStore.prepareShareFile(gatedSession) }
            val sharedFile = try {
                val target = withTimeout(5_000) { writeEntered.await() }
                assertNotEquals(oldShare.parentFile, target.parentFile)
                assertTrue(target.parentFile!!.setLastModified(fakeNow))
                fakeNow += ThemePackageShareStore.SHARE_MAX_AGE_MILLIS + 1_000L
                shareStore.cleanExpiredShares()
                assertFalse(oldShare.parentFile!!.exists())
                assertEquals(target.parentFile, shareDir.listFiles()!!.single())
                writeGate.complete(Unit)
                withTimeout(5_000) { shareDeferred.await() }.getOrThrow()
            } finally {
                writeGate.complete(Unit)
                shareDeferred.cancel()
                withTimeout(5_000) { shareDeferred.join() }
            }
            assertTrue(sharedFile.isFile)
            assertEquals(shareDir.canonicalFile, sharedFile.parentFile?.parentFile?.canonicalFile)
            assertNotEquals(workDir.canonicalFile, sharedFile.parentFile?.parentFile?.canonicalFile)
            assertTrue(sharedFile.name.endsWith(".pttheme"))
            assertFalse(sharedFile.absolutePath.contains(secretName))
            assertFalse(sharedFile.absolutePath.contains("custom_1"))

            // 核对与冻结包逐字节一致，并可被同一编解码链路完整重读校验
            val expectedBytes = ByteArrayOutputStream().also { out ->
                exportSession.writeTo(out).getOrThrow()
            }.toByteArray()
            assertArrayEquals(expectedBytes, sharedFile.readBytes())

            val reimported = repo.prepareImport(sharedFile).getOrThrow()
            try {
                assertEquals(secretName, reimported.metadata.name)
                assertEquals(1, reimported.assetSummaries.size)
                val reimportedAsset = reimported.resolveAsset(reimported.previewVisuals.globalBackground.light.image!!)
                assertArrayEquals(bgBytes, reimportedAsset!!.readBytes())
            } finally {
                reimported.release()
            }

            // 未过期前清理必须保留
            shareStore.cleanExpiredShares()
            assertTrue("fresh share file must remain readable until expiry", sharedFile.exists())

            // 推进手动时钟超过有效期后，释放后文件可被过期清理
            fakeNow += ThemePackageShareStore.SHARE_MAX_AGE_MILLIS + 1_000L
            shareStore.cleanExpiredShares()
            assertFalse("expired share directory should be removed", sharedFile.parentFile!!.exists())
        } finally {
            exportSession.release()
        }
    }

    @Test
    fun safDocumentWriterCleansUpCreatedDocOnWriteFlushCloseFailureAndCancellation() = runBlocking {
        val safDir = temporary.newFolder("saf_docs")
        val unrelated = File(safDir, "unrelated.pttheme").apply { writeText("keep-me") }
        val deletedLog = mutableListOf<String>()
        val createdFiles = mutableMapOf<String, File>()

        fun newDoc(name: String): Pair<String, File> {
            val file = File(safDir, name).apply { createNewFile() }
            val uri = "content://com.android.externalstorage.documents/document/$name"
            createdFiles[uri] = file
            return uri to file
        }

        val deleteDoc: (String) -> Boolean = { uri ->
            deletedLog += uri
            createdFiles[uri]?.delete() ?: false
        }

        val (openUri, openFile) = newDoc("open_fail.pttheme")
        val openResult = ThemeSafDocumentWriter.writeAndCleanupOnFailure(
            uriString = openUri,
            ioDispatcher = Dispatchers.IO,
            openOutput = { null },
            deleteDocument = deleteDoc,
        ) { error("unreachable") }
        assertTrue(openResult.isFailure)
        assertFalse(openFile.exists())

        // 1) 写入途中抛出 IOException -> 关闭并删除本次新建文档
        val (midUri, midFile) = newDoc("mid_fail.pttheme")
        val midResult = ThemeSafDocumentWriter.writeAndCleanupOnFailure(
            uriString = midUri,
            ioDispatcher = Dispatchers.IO,
            openOutput = { uri -> createdFiles[uri]?.outputStream() },
            deleteDocument = deleteDoc,
        ) { out ->
            out.write(byteArrayOf(1, 2, 3))
            throw IOException("disk full mid write")
        }
        assertTrue(midResult.isFailure)
        assertFalse(midFile.exists())
        assertEquals(listOf(openUri, midUri), deletedLog)
        assertEquals("keep-me", unrelated.readText())

        // 2) flush() 抛出异常 -> 不得判成功，且删除本次新建文档
        val (flushUri, flushFile) = newDoc("flush_fail.pttheme")
        val flushResult = ThemeSafDocumentWriter.writeAndCleanupOnFailure(
            uriString = flushUri,
            ioDispatcher = Dispatchers.IO,
            openOutput = { uri ->
                object : FilterOutputStream(createdFiles[uri]!!.outputStream()) {
                    override fun flush() {
                        throw IOException("flush failed")
                    }
                }
            },
            deleteDocument = deleteDoc,
        ) { out ->
            out.write(byteArrayOf(4, 5, 6))
            Result.success(3L)
        }
        assertTrue(flushResult.isFailure)
        assertFalse(flushFile.exists())

        // 3) close() 抛出异常（写入本身看似返回成功）-> 不得判成功，且删除新建文档
        val (closeUri, closeFile) = newDoc("close_fail.pttheme")
        val closeResult = ThemeSafDocumentWriter.writeAndCleanupOnFailure(
            uriString = closeUri,
            ioDispatcher = Dispatchers.IO,
            openOutput = { uri ->
                object : FilterOutputStream(createdFiles[uri]!!.outputStream()) {
                    override fun close() {
                        out.close()
                        throw IOException("close sync failed")
                    }
                }
            },
            deleteDocument = deleteDoc,
        ) { out ->
            out.write(byteArrayOf(7, 8, 9))
            Result.success(3L)
        }
        assertTrue(closeResult.isFailure)
        assertFalse(closeFile.exists())

        // 4) write Lambda 返回 Result.failure -> 删除新建文档
        val (retFailUri, retFailFile) = newDoc("return_fail.pttheme")
        val retFailResult = ThemeSafDocumentWriter.writeAndCleanupOnFailure(
            uriString = retFailUri,
            ioDispatcher = Dispatchers.IO,
            openOutput = { uri -> createdFiles[uri]?.outputStream() },
            deleteDocument = deleteDoc,
        ) { out ->
            out.write(byteArrayOf(10))
            Result.failure(IOException("codec aborted"))
        }
        assertTrue(retFailResult.isFailure)
        assertFalse(retFailFile.exists())

        // 5) 写入中途协程取消 -> 传播 CancellationException，并清理新建文档
        val (cancelUri, cancelFile) = newDoc("cancel_fail.pttheme")
        val started = CompletableDeferred<Unit>()
        val cancellation = CompletableDeferred<Throwable?>()
        val job = launch(Dispatchers.IO) {
            try {
                ThemeSafDocumentWriter.writeAndCleanupOnFailure(
                    uriString = cancelUri,
                    ioDispatcher = Dispatchers.IO,
                    openOutput = { uri -> createdFiles[uri]?.outputStream() },
                    deleteDocument = deleteDoc,
                ) { out ->
                    out.write(byteArrayOf(11))
                    started.complete(Unit)
                    awaitCancellation()
                }
                cancellation.complete(null)
            } catch (error: CancellationException) {
                cancellation.complete(error)
                throw error
            }
        }
        try {
            withTimeout(5_000) { started.await() }
        } finally {
            job.cancel()
            withTimeout(5_000) { job.join() }
        }
        assertTrue(job.isCancelled)
        assertTrue(withTimeout(5_000) { cancellation.await() } is CancellationException)
        assertFalse(cancelFile.exists())
        assertEquals(listOf(openUri, midUri, flushUri, closeUri, retFailUri, cancelUri), deletedLog)

        // 6) 成功重试 -> 保留输出且写入完整字节，无关文件始终完好
        val (okUri, okFile) = newDoc("retry_ok.pttheme")
        val payload = byteArrayOf(21, 22, 23, 24)
        val okResult = ThemeSafDocumentWriter.writeAndCleanupOnFailure(
            uriString = okUri,
            ioDispatcher = Dispatchers.IO,
            openOutput = { uri -> createdFiles[uri]?.outputStream() },
            deleteDocument = deleteDoc,
        ) { out ->
            out.write(payload)
            Result.success(payload.size.toLong())
        }
        assertEquals(payload.size.toLong(), okResult.getOrThrow())
        assertTrue(okFile.exists())
        assertArrayEquals(payload, okFile.readBytes())
        assertFalse(deletedLog.contains(okUri))
        assertEquals("keep-me", unrelated.readText())
    }

    @Test
    fun cancelBeforeIoStartsStillRemovesCreatedDocumentWithoutOpeningIt() = runBlocking {
        val created = temporary.newFile("queued.pttheme")
        val unrelated = temporary.newFile("other.pttheme").apply { writeText("keep") }
        val uri = "content://saf/queued"
        val opened = mutableListOf<String>()
        val deleted = mutableListOf<String>()
        Executors.newSingleThreadExecutor().asCoroutineDispatcher().use { io ->
            val gate = CountDownLatch(1)
            val blocker = launch(io) { check(gate.await(10, TimeUnit.SECONDS)) }
            val save = launch(start = CoroutineStart.UNDISPATCHED) {
                ThemeSafDocumentWriter.writeAndCleanupOnFailure(
                    uriString = uri,
                    ioDispatcher = io,
                    openOutput = { target ->
                        opened += target
                        created.outputStream()
                    },
                    deleteDocument = { target ->
                        deleted += target
                        target == uri && created.delete()
                    },
                ) { error("unreachable") }
            }
            try {
                save.cancel()
            } finally {
                gate.countDown()
            }
            withTimeout(5_000) {
                blocker.join()
                save.join()
            }
            assertTrue(save.isCancelled)
            assertTrue(opened.isEmpty())
            assertEquals(listOf(uri), deleted)
            assertFalse(created.exists())
            assertEquals("keep", unrelated.readText())
        }
    }

    @Test
    fun externalPreFilterRejectsInvalidActionSchemeAndOwnProviderBeforeLookupAndHandlesGetTypePermissionDenied() {
        val rawBase = ExternalThemeIntentRawInput(
            action = "android.intent.action.VIEW",
            dataUriString = "content://com.other.provider/doc/mint.pttheme",
            dataScheme = "content",
            dataAuthority = "com.other.provider",
            declaredMimeType = null,
            appPackageName = "vip.mystery0.pixel.text",
            hasExtraStream = false,
            clipDataCount = 0,
            clipDataUris = emptyList(),
        )

        // 先行同步预筛拒绝非法 action/scheme/自有 authority，无需触发 provider IPC
        assertEquals(
            ExternalThemeIntentPreFilterResult.Rejected(ExternalThemeIntentRejectReason.UNSUPPORTED_ACTION),
            ThemePackageExternalIntentParser.preFilter(rawBase.copy(action = "android.intent.action.SEND")),
        )
        assertEquals(
            ExternalThemeIntentPreFilterResult.Rejected(ExternalThemeIntentRejectReason.NON_CONTENT_SCHEME),
            ThemePackageExternalIntentParser.preFilter(rawBase.copy(dataScheme = "file", dataAuthority = null)),
        )
        assertEquals(
            ExternalThemeIntentPreFilterResult.Rejected(ExternalThemeIntentRejectReason.OWN_PRIVATE_PROVIDER),
            ThemePackageExternalIntentParser.preFilter(rawBase.copy(dataAuthority = "0@vip.mystery0.pixel.text.theme.share")),
        )

        // 合法外部 URI（声明类型为 null 时）才需要进入后台 provider 查询
        assertEquals(
            ExternalThemeIntentPreFilterResult.NeedsProviderCheck(rawBase),
            ThemePackageExternalIntentParser.preFilter(rawBase),
        )

        // getType() 抛出 SecurityException -> 映射为 PERMISSION_DENIED，而非 UNSUPPORTED_MIME_TYPE
        assertEquals(
            ExternalThemeIntentResult.Rejected(ExternalThemeIntentRejectReason.PERMISSION_DENIED),
            ThemePackageExternalIntentParser.completeWithProviderInfo(
                raw = rawBase,
                resolvedProviderMimeType = null,
                resolvedProviderPackage = "com.other.provider",
                providerMimeDenied = true,
            ),
        )
    }
}
