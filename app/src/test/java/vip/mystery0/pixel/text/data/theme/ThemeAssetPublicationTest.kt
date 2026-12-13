package vip.mystery0.pixel.text.data.theme

import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import vip.mystery0.pixel.text.data.repository.ThemeLibraryRepositoryImpl
import vip.mystery0.pixel.text.domain.theme.BUILTIN_THEME_ID
import vip.mystery0.pixel.text.domain.theme.ConversationDetailColors
import vip.mystery0.pixel.text.domain.theme.ConversationDetailVisuals
import vip.mystery0.pixel.text.domain.theme.ConversationListVisuals
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeSource
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals

class ThemeAssetPublicationTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private lateinit var rootDir: File
    private lateinit var assetsDir: File
    private lateinit var draftsDir: File
    private val scopes = mutableListOf<CoroutineScope>()

    @Before
    fun setUp() {
        rootDir = temporary.newFolder("theme_root")
        assetsDir = File(rootDir, "assets").apply { mkdirs() }
        draftsDir = File(rootDir, "drafts").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
        scopes.clear()
    }

    @Test
    fun stageBytesAndStageFilePublishFullSyncedBytesWithoutLeavingTempFiles() {
        val ids = ArrayDeque(listOf("img_bytes", "img_file"))
        val store = ThemeAssetStore(
            assetsDir = assetsDir,
            draftsDir = draftsDir,
            fs = DefaultThemeFileSystem,
            newAssetId = { ids.removeFirst() },
        )
        val rawBytes = byteArrayOf(0x52, 0x49, 0x46, 0x46, 1, 2, 3, 4)
        val draftBytes = byteArrayOf(0x57, 0x45, 0x42, 0x50, 9, 8, 7, 6)
        val sourceDraft = File(draftsDir, "draft_source.webp").apply { writeBytes(draftBytes) }

        val bytesRef = store.stageBytes(rawBytes).getOrThrow()
        val fileRef = store.stageFile(sourceDraft).getOrThrow()

        assertEquals("img_bytes", bytesRef.assetId)
        assertEquals("img_file", fileRef.assetId)
        assertArrayEquals(rawBytes, store.resolve(bytesRef)!!.readBytes())
        assertArrayEquals(draftBytes, store.resolve(fileRef)!!.readBytes())
        assertArrayEquals(draftBytes, sourceDraft.readBytes())
        assertTrue(store.isPendingPublished(bytesRef))
        assertTrue(store.isPendingPublished(fileRef))
        assertEquals(
            setOf("img_bytes.webp", "img_file.webp"),
            assetsDir.listFiles().orEmpty().map { it.name }.toSet(),
        )

        store.confirmReferenced(setOf(bytesRef, fileRef))
        assertFalse(store.isPendingPublished(bytesRef))
        assertFalse(store.isPendingPublished(fileRef))
    }

    @Test
    fun publishNoReplaceRejectsExistingTargetWithoutOverwritingOrDeletingSource() {
        val source = File(draftsDir, "source.webp").apply { writeBytes(byteArrayOf(11, 22, 33)) }
        val existingTarget = File(assetsDir, "existing.webp").apply { writeBytes(byteArrayOf(7, 9)) }
        val moveCalls = AtomicInteger(0)
        val fs = JvmThemeFileSystem { src, dst ->
            moveCalls.incrementAndGet()
            Files.move(
                src.toPath(),
                dst.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        }

        assertThrows(FileAlreadyExistsException::class.java) {
            fs.publishNoReplace(source, existingTarget)
        }

        assertEquals(0, moveCalls.get())
        assertArrayEquals(byteArrayOf(7, 9), existingTarget.readBytes())
        assertTrue(source.isFile)
        assertArrayEquals(byteArrayOf(11, 22, 33), source.readBytes())
    }

    @Test
    fun stageFileRejectsLateTargetCollisionAndPreservesTargetAndSourceDraft() {
        val delegate = DefaultThemeFileSystem
        val targetName = "late_file.webp"
        val fs = object : ThemeFileSystem by delegate {
            override fun publishNoReplace(source: File, target: File) {
                if (target.name == targetName) {
                    target.writeBytes(byteArrayOf(42, 43))
                }
                delegate.publishNoReplace(source, target)
            }
        }
        val store = ThemeAssetStore(
            assetsDir = assetsDir,
            draftsDir = draftsDir,
            fs = fs,
            newAssetId = { "late_file" },
        )
        val sourceDraft = File(draftsDir, "draft_keep.webp").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }

        val result = store.stageFile(sourceDraft)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is FileAlreadyExistsException)
        val target = File(assetsDir, targetName)
        assertArrayEquals(byteArrayOf(42, 43), target.readBytes())
        assertTrue(sourceDraft.isFile)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), sourceDraft.readBytes())
        assertFalse(store.isPendingPublished(ThemeImageReference("late_file")))
        assertEquals(listOf(targetName), assetsDir.listFiles().orEmpty().map { it.name })
    }

    @Test
    fun concurrentPublishNoReplaceOnSameTargetAllowsSingleWinnerWithoutOverwrite() {
        val firstSource = File(assetsDir, "first.tmp-11111111-1111-1111-1111-111111111111.webp")
            .apply { writeBytes(byteArrayOf(1, 1, 1, 1)) }
        val secondSource = File(assetsDir, "second.tmp-22222222-2222-2222-2222-222222222222.webp")
            .apply { writeBytes(byteArrayOf(2, 2, 2, 2)) }
        val sharedTarget = File(assetsDir, "raced.webp")
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(2)
        try {
            val f1 = pool.submit<Result<Unit>> {
                ready.countDown()
                check(start.await(5, TimeUnit.SECONDS))
                runCatching { DefaultThemeFileSystem.publishNoReplace(firstSource, sharedTarget) }
            }
            val f2 = pool.submit<Result<Unit>> {
                ready.countDown()
                check(start.await(5, TimeUnit.SECONDS))
                runCatching { DefaultThemeFileSystem.publishNoReplace(secondSource, sharedTarget) }
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS))
            start.countDown()
            val r1 = f1.get(5, TimeUnit.SECONDS)
            val r2 = f2.get(5, TimeUnit.SECONDS)

            val successes = listOf(r1, r2).count { it.isSuccess }
            val failures = listOf(r1, r2).mapNotNull { it.exceptionOrNull() }
            assertEquals(1, successes)
            assertEquals(1, failures.size)
            assertTrue(failures.single() is FileAlreadyExistsException)
            assertTrue(sharedTarget.isFile)
            val finalBytes = sharedTarget.readBytes()
            if (r1.isSuccess) {
                assertArrayEquals(byteArrayOf(1, 1, 1, 1), finalBytes)
                assertFalse(firstSource.exists())
                assertTrue(secondSource.isFile)
                assertArrayEquals(byteArrayOf(2, 2, 2, 2), secondSource.readBytes())
            } else {
                assertArrayEquals(byteArrayOf(2, 2, 2, 2), finalBytes)
                assertFalse(secondSource.exists())
                assertTrue(firstSource.isFile)
                assertArrayEquals(byteArrayOf(1, 1, 1, 1), firstSource.readBytes())
            }
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun unsupportedAtomicMoveDuringStageFailsWithoutFallbackCleansPlaceholderAndAllowsRetry() {
        val failMove = AtomicInteger(1)
        val sawZeroBytePlaceholder = AtomicBoolean(false)
        val fs = JvmThemeFileSystem { source, target ->
            if (failMove.getAndDecrement() > 0) {
                sawZeroBytePlaceholder.set(target.isFile && target.length() == 0L)
                throw AtomicMoveNotSupportedException(source.path, target.path, "injected unsupported")
            }
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
        val unrelated = File(assetsDir, "unrelated.webp").apply { writeBytes(byteArrayOf(99)) }
        val store = ThemeAssetStore(
            assetsDir = assetsDir,
            draftsDir = draftsDir,
            fs = fs,
            newAssetId = { "retryable_bytes" },
        )

        val failed = store.stageBytes(byteArrayOf(5, 6, 7, 8))

        assertTrue(failed.isFailure)
        assertTrue(failed.exceptionOrNull() is AtomicMoveNotSupportedException)
        assertTrue("移动故障前应已排他创建零字节占位", sawZeroBytePlaceholder.get())
        val target = File(assetsDir, "retryable_bytes.webp")
        assertFalse("失败后不得遗留空占位文件", target.exists())
        assertFalse(store.isPendingPublished(ThemeImageReference("retryable_bytes")))
        assertEquals(listOf("unrelated.webp"), assetsDir.listFiles().orEmpty().map { it.name })
        assertArrayEquals(byteArrayOf(99), unrelated.readBytes())

        val retried = store.stageBytes(byteArrayOf(5, 6, 7, 8))
        assertTrue(retried.isSuccess)
        assertEquals("retryable_bytes", retried.getOrThrow().assetId)
        assertArrayEquals(byteArrayOf(5, 6, 7, 8), target.readBytes())
        assertEquals(
            setOf("retryable_bytes.webp", "unrelated.webp"),
            assetsDir.listFiles().orEmpty().map { it.name }.toSet(),
        )
    }

    @Test
    fun moveFailureDuringStageFileCleansPlaceholderAndTempWhileKeepingDraftForRetry() {
        val remainingFailures = AtomicInteger(1)
        val sawZeroBytePlaceholder = AtomicBoolean(false)
        val fs = JvmThemeFileSystem { source, target ->
            if (remainingFailures.getAndDecrement() > 0) {
                sawZeroBytePlaceholder.set(target.isFile && target.length() == 0L)
                throw IOException("injected move io error")
            }
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
        val sourceDraft = File(draftsDir, "draft_retry.webp").apply {
            writeBytes(byteArrayOf(12, 34, 56, 78))
        }
        val store = ThemeAssetStore(
            assetsDir = assetsDir,
            draftsDir = draftsDir,
            fs = fs,
            newAssetId = { "retryable_file" },
        )

        val firstAttempt = store.stageFile(sourceDraft)
        assertTrue(firstAttempt.isFailure)
        assertTrue(firstAttempt.exceptionOrNull() is IOException)
        assertTrue("移动故障前应已排他创建零字节占位", sawZeroBytePlaceholder.get())
        val target = File(assetsDir, "retryable_file.webp")
        assertFalse(target.exists())
        assertTrue(assetsDir.listFiles().orEmpty().isEmpty())
        assertTrue(sourceDraft.isFile)
        assertArrayEquals(byteArrayOf(12, 34, 56, 78), sourceDraft.readBytes())
        assertFalse(store.isPendingPublished(ThemeImageReference("retryable_file")))

        val secondAttempt = store.stageFile(sourceDraft)
        assertTrue(secondAttempt.isSuccess)
        assertArrayEquals(byteArrayOf(12, 34, 56, 78), target.readBytes())
        assertArrayEquals(byteArrayOf(12, 34, 56, 78), sourceDraft.readBytes())
        assertEquals(listOf("retryable_file.webp"), assetsDir.listFiles().orEmpty().map { it.name })
    }

    @Test
    fun indexMoveAtomicallyFailureDoesNotTriggerOnAssetPublishPath() {
        val indexDir = temporary.newFolder("index_root")
        val delegate = DefaultThemeFileSystem
        val indexOnlyFailureFs = object : ThemeFileSystem by delegate {
            override fun moveAtomically(source: File, target: File) {
                throw AtomicMoveNotSupportedException(source.path, target.path, "index fault")
            }
        }
        val normalStorage = ThemeLibraryStorage(
            rootDir = indexDir,
            moshi = createThemeMoshi(),
            legacySource = null,
            fs = delegate,
        )
        assertTrue(normalStorage.persist(ThemeLibrary()).isSuccess)
        val oldIndexBytes = normalStorage.libraryFile.readBytes()

        val store = ThemeAssetStore(
            assetsDir = assetsDir,
            draftsDir = draftsDir,
            fs = indexOnlyFailureFs,
            newAssetId = { "asset_unaffected" },
        )
        val published = store.stageBytes(byteArrayOf(8, 9, 10)).getOrThrow()
        assertArrayEquals(byteArrayOf(8, 9, 10), store.resolve(published)!!.readBytes())

        val failingStorage = ThemeLibraryStorage(
            rootDir = indexDir,
            moshi = createThemeMoshi(),
            legacySource = null,
            fs = indexOnlyFailureFs,
        )
        val persistResult = failingStorage.persist(
            ThemeLibrary(
                installedThemes = listOf(
                    InstalledTheme.builtin(),
                    themeWithDetailBackground(id = "theme_1", installedAt = 1000L, bg = published),
                ),
                activeThemeId = "theme_1",
            ),
        )
        assertTrue(persistResult.isFailure)
        assertTrue(persistResult.exceptionOrNull() is AtomicMoveNotSupportedException)
        assertArrayEquals(oldIndexBytes, normalStorage.libraryFile.readBytes())
        assertArrayEquals(byteArrayOf(8, 9, 10), store.resolve(published)!!.readBytes())
    }

    @Test
    fun repositoryUpdateWithAssetsRollsBackPublishedAssetOnCancellationAndIndexFailure() = runBlocking {
        val indexDir = temporary.newFolder("repo_index")
        val ids = ArrayDeque(listOf("staged_cancel", "staged_index_fail"))
        val store = ThemeAssetStore(
            assetsDir = assetsDir,
            draftsDir = draftsDir,
            fs = DefaultThemeFileSystem,
            newAssetId = { ids.removeFirst() },
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined).also { scopes += it }
        val storage = ThemeLibraryStorage(
            rootDir = indexDir,
            moshi = createThemeMoshi(),
            legacySource = null,
            fs = DefaultThemeFileSystem,
        )
        assertTrue(storage.persist(ThemeLibrary()).isSuccess)
        val initialIndexBytes = storage.libraryFile.readBytes()
        val repository = ThemeLibraryRepositoryImpl(
            storage = storage,
            assets = store,
            scope = scope,
            ioDispatcher = Dispatchers.Unconfined,
        )
        assertTrue(repository.ensureLoaded().isSuccess)
        val initialLibrary = repository.library.value

        val stagedRef = CompletableDeferred<ThemeImageReference>()
        val release = CompletableDeferred<Unit>()
        val cancelTransformCalled = AtomicBoolean(false)
        var cancelPublishedRef: ThemeImageReference? = null
        val job: Job = launch(Dispatchers.Default) {
            repository.updateWithAssets(
                prepare = { staging ->
                    val ref = staging.publish(byteArrayOf(3, 1, 4, 1)).getOrThrow()
                    cancelPublishedRef = ref
                    stagedRef.complete(ref)
                    release.await()
                },
                transform = { current ->
                    cancelTransformCalled.set(true)
                    val ref = requireNotNull(cancelPublishedRef)
                    current.copy(
                        activeThemeId = "theme_cancel",
                        installedThemes = current.installedThemes + themeWithDetailBackground(
                            id = "theme_cancel",
                            installedAt = 1500L,
                            bg = ref,
                        ),
                    )
                },
            )
        }
        val cancelRef = withTimeout(5000) { stagedRef.await() }
        assertEquals("staged_cancel", cancelRef.assetId)
        val cancelStagedFile = store.resolve(cancelRef)
        assertNotNull(cancelStagedFile)
        assertArrayEquals(byteArrayOf(3, 1, 4, 1), cancelStagedFile!!.readBytes())
        assertTrue(store.isPendingPublished(cancelRef))

        job.cancel(CancellationException("user cancelled"))
        release.complete(Unit)
        withTimeout(5000) { job.join() }

        assertTrue(job.isCancelled)
        assertFalse("取消后不应进入提交 transform", cancelTransformCalled.get())
        assertNull("取消后尚未提交的正式图应被回收", store.resolve(cancelRef))
        assertFalse(store.isPendingPublished(cancelRef))
        assertEquals(initialLibrary, repository.library.value)
        assertArrayEquals(initialIndexBytes, storage.libraryFile.readBytes())
        assertTrue(assetsDir.listFiles().orEmpty().isEmpty())

        // 随后索引替换失败也应回滚该事务已接入新主题的发布图，且仅索引替换到达目标故障边界。
        val delegate = DefaultThemeFileSystem
        val indexMoveAttempts = AtomicInteger(0)
        val nonIndexMoveAttempts = AtomicInteger(0)
        var injectedIndexException: AtomicMoveNotSupportedException? = null
        val indexFailFs = object : ThemeFileSystem by delegate {
            override fun moveAtomically(source: File, target: File) {
                if (target == storage.libraryFile) {
                    indexMoveAttempts.incrementAndGet()
                    val error = AtomicMoveNotSupportedException(
                        source.path,
                        target.path,
                        "injected index fail",
                    )
                    injectedIndexException = error
                    throw error
                }
                nonIndexMoveAttempts.incrementAndGet()
                delegate.moveAtomically(source, target)
            }
        }
        val failingRepo = ThemeLibraryRepositoryImpl(
            storage = ThemeLibraryStorage(
                rootDir = indexDir,
                moshi = createThemeMoshi(),
                legacySource = null,
                fs = indexFailFs,
            ),
            assets = store,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined).also { scopes += it },
            ioDispatcher = Dispatchers.Unconfined,
        )
        assertTrue(failingRepo.ensureLoaded().isSuccess)

        var publishedForFail: ThemeImageReference? = null
        val failTransformCalled = AtomicBoolean(false)
        val failedCommit = failingRepo.updateWithAssets(
            prepare = { staging ->
                val ref = staging.publish(byteArrayOf(6, 5, 4)).getOrThrow()
                publishedForFail = ref
                val midFile = store.resolve(ref)
                assertNotNull(midFile)
                assertArrayEquals(byteArrayOf(6, 5, 4), midFile!!.readBytes())
                assertTrue(store.isPendingPublished(ref))
            },
            transform = { current ->
                failTransformCalled.set(true)
                val ref = requireNotNull(publishedForFail)
                current.copy(
                    activeThemeId = "theme_fail",
                    installedThemes = current.installedThemes + themeWithDetailBackground(
                        id = "theme_fail",
                        installedAt = 2000L,
                        bg = ref,
                    ),
                )
            },
        )
        val failedRef = requireNotNull(publishedForFail)
        assertEquals("staged_index_fail", failedRef.assetId)
        assertTrue(failTransformCalled.get())
        assertEquals(1, indexMoveAttempts.get())
        assertEquals(0, nonIndexMoveAttempts.get())
        assertTrue(failedCommit.isFailure)
        val error = failedCommit.exceptionOrNull()
        assertTrue(error is AtomicMoveNotSupportedException)
        assertTrue("失败原因必须为索引替换注入的原始异常", error === injectedIndexException)
        assertEquals(initialLibrary, failingRepo.library.value)
        assertArrayEquals(initialIndexBytes, storage.libraryFile.readBytes())
        assertTrue(indexDir.listFiles().orEmpty().none { it.name.contains(".tmp-") })
        assertNull("索引失败后已发布图应被回滚", store.resolve(failedRef))
        assertFalse(store.isPendingPublished(failedRef))
        assertTrue(assetsDir.listFiles().orEmpty().isEmpty())

        val reopenedRepo = ThemeLibraryRepositoryImpl(
            storage = ThemeLibraryStorage(
                rootDir = indexDir,
                moshi = createThemeMoshi(),
                legacySource = null,
                fs = DefaultThemeFileSystem,
            ),
            assets = store,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined).also { scopes += it },
            ioDispatcher = Dispatchers.Unconfined,
        )
        assertTrue(reopenedRepo.ensureLoaded().isSuccess)
        assertEquals(initialLibrary, reopenedRepo.library.value)
        assertTrue(assetsDir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun collectGarbageKeepsPendingPublishedAndExternalFilesWhileRemovingOrphans() {
        val ids = ArrayDeque(listOf("pending_keep", "committed_keep", "orphan_drop"))
        val store = ThemeAssetStore(
            assetsDir = assetsDir,
            draftsDir = draftsDir,
            fs = DefaultThemeFileSystem,
            newAssetId = { ids.removeFirst() },
        )
        val pendingRef = store.stageBytes(byteArrayOf(1, 2)).getOrThrow()
        val committedRef = store.stageBytes(byteArrayOf(3, 4)).getOrThrow()
        val orphanRef = store.stageBytes(byteArrayOf(5, 6)).getOrThrow()
        store.confirmReferenced(setOf(committedRef, orphanRef))
        val orphanTemp = File(
            assetsDir,
            "stale.tmp-12345678-1234-1234-1234-1234567890ab.webp",
        ).apply { writeBytes(byteArrayOf(7)) }
        val externalFile = File(assetsDir, "external.keep").apply { writeBytes(byteArrayOf(8)) }

        val deleted = store.collectGarbage(setOf(committedRef))

        assertEquals(2, deleted)
        assertNotNull(store.resolve(pendingRef))
        assertNotNull(store.resolve(committedRef))
        assertNull(store.resolve(orphanRef))
        assertFalse(orphanTemp.exists())
        assertTrue(externalFile.isFile)
    }

    private fun themeWithDetailBackground(
        id: String,
        installedAt: Long,
        bg: ThemeImageReference?,
    ): InstalledTheme = InstalledTheme(
        id = id,
        displayName = id,
        originalDisplayName = id,
        source = ThemeSource.CREATED,
        installedAt = installedAt,
        original = ThemeVisuals(
            globalBackground = ThemeBackgrounds.none(),
            list = ConversationListVisuals(backgrounds = ThemeBackgrounds.none()),
            detail = ConversationDetailVisuals(
                light = ConversationDetailColors(),
                dark = ConversationDetailColors(),
                backgrounds = ThemeBackgrounds(
                    light = bg?.let { ThemeBackground.image(it) } ?: ThemeBackground.none(),
                    dark = ThemeBackground.none(),
                ),
            ),
        ),
    )
}
