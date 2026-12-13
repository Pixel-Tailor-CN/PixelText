package vip.mystery0.pixel.text.ui.theme

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import vip.mystery0.pixel.text.domain.theme.ConversationDetailVisuals
import vip.mystery0.pixel.text.domain.theme.ConversationListAppearance
import vip.mystery0.pixel.text.domain.theme.ConversationListVisuals
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundOrigin
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeColorSource
import vip.mystery0.pixel.text.domain.theme.ThemeColorSourceKind
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import java.io.File
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

class ThemeBackgroundLoaderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun corruptedOrDeletedFileMarksAssetUnavailableAndForcesOpaqueListAndGlobalDetail() = runBlocking {
        val callerThread = Thread.currentThread()
        val resolveThreads = Collections.synchronizedList(mutableListOf<Thread>())
        val decodeThreads = Collections.synchronizedList(mutableListOf<Thread>())

        val assetDir = tempFolder.newFolder("assets_corrupt")
        val targetRef = ThemeImageReference("corrupt_bg")
        val corruptFile = File(assetDir, "corrupt_bg.webp").apply {
            writeBytes(byteArrayOf(0x01, 0x02, 0x03))
        }
        val validRef = ThemeImageReference("deleted_later")
        val deletedLaterFile = File(assetDir, "deleted_later.webp").apply {
            writeBytes("VALID:img".encodeToByteArray())
        }

        val loader = ThemeBackgroundAssetLoader<String>(
            bitmapByteSize = { it.length * 4 },
            ioDispatcher = Dispatchers.IO,
        )
        val decoder: suspend (File, Int, Int) -> String? = { file, _, _ ->
            decodeThreads.add(Thread.currentThread())
            val content = file.readText()
            if (content.startsWith("VALID:")) content else null
        }

        // 1. 损坏文件存在（file.isFile == true），但解码返回 null -> 必须判定不可用并强制列表安全不透明、详情回退全局
        val corruptKey = ThemeBackgroundRequestKey(
            repoIdentity = "repo_1",
            assetId = targetRef.assetId,
            revisionKey = 1L,
            targetWidthPx = 1080,
            targetHeightPx = 1920,
        )
        val corruptPayload = loader.load(
            requestKey = corruptKey,
            reference = targetRef,
            resolveFile = { ref ->
                resolveThreads.add(Thread.currentThread())
                if (ref == targetRef) corruptFile else null
            },
            decode = decoder,
        )
        assertFalse(corruptPayload.isAvailable)
        assertNull(corruptPayload.bitmap)
        assertNull(corruptPayload.contentStamp)
        assertFalse(corruptPayload.isAssetAvailableFor(targetRef))
        assertTrue(resolveThreads.isNotEmpty())
        assertTrue(decodeThreads.isNotEmpty())
        assertTrue(resolveThreads.all { it !== callerThread })
        assertTrue(decodeThreads.all { it !== callerThread })

        val systemScheme = lightColorScheme(surface = Color(0xFFFDFBFF), primary = Color(0xFF1A73E8))
        val corruptVisuals = ThemeVisuals(
            colorSource = ThemeColorSource(
                kind = ThemeColorSourceKind.FIXED_SEED,
                lightSeedColor = 0xFF1A73E8.toInt(),
            ),
            list = ConversationListVisuals(
                light = ConversationListAppearance(rowBackgroundOpacity = 0.60f),
                backgrounds = ThemeBackgrounds(light = ThemeBackground.image(targetRef)),
            ),
            detail = ConversationDetailVisuals(
                backgrounds = ThemeBackgrounds(light = ThemeBackground.image(targetRef)),
                tintFromBackgroundImage = true,
            ),
        )
        val corruptState = resolveThemeRenderState(
            visuals = corruptVisuals,
            readingPreferences = ReadingPreferences(),
            mode = ThemeMode.LIGHT,
            systemColorScheme = systemScheme,
            highTextContrastEnabled = false,
            detailBackgroundSeedColor = 0xFF2E7D32.toInt(),
            isAssetAvailable = { corruptPayload.isAssetAvailableFor(it) },
        )
        assertFalse(corruptState.listStyle.hasBackgroundImage)
        assertNull(corruptState.listStyle.background.image)
        assertEquals(ThemeBackgroundOrigin.NONE, corruptState.listStyle.background.origin)
        assertEquals(1f, corruptState.listStyle.rowBackgroundOpacity, 0.001f)
        assertEquals(255, corruptState.listStyle.rowBackgroundColor.toArgb() ushr 24)
        assertNull(corruptState.detailStyle.background.image)
        assertEquals(corruptState.globalColorScheme.primary, corruptState.detailColorScheme.primary)

        // 2. 先成功加载随后磁盘文件被删除 -> 下次后台 load 必须清理缓存并回到不可用
        val validKey = ThemeBackgroundRequestKey(
            repoIdentity = "repo_1",
            assetId = validRef.assetId,
            revisionKey = 1L,
            targetWidthPx = 1080,
            targetHeightPx = 1920,
        )
        val firstLoad = loader.load(
            requestKey = validKey,
            reference = validRef,
            resolveFile = { ref ->
                resolveThreads.add(Thread.currentThread())
                if (ref == validRef) deletedLaterFile else null
            },
            decode = decoder,
        )
        assertTrue(firstLoad.isAvailable)
        assertEquals("VALID:img", firstLoad.bitmap)
        assertTrue(loader.peekMemory(validKey, validRef).isAvailable)
        assertTrue(resolveThreads.all { it !== callerThread })
        assertTrue(decodeThreads.all { it !== callerThread })

        assertTrue(deletedLaterFile.delete())
        val afterDelete = loader.load(
            requestKey = validKey,
            reference = validRef,
            resolveFile = { ref ->
                resolveThreads.add(Thread.currentThread())
                if (ref == validRef) deletedLaterFile else null
            },
            decode = decoder,
        )
        assertFalse(afterDelete.isAvailable)
        assertNull(afterDelete.bitmap)
        assertFalse(loader.peekMemory(validKey, validRef).isAvailable)
    }

    @Test
    fun crossRepositoryIsolationAndContentStampCacheReuseWorkAccurately() = runBlocking {
        val repoADir = tempFolder.newFolder("repo_a")
        val repoBDir = tempFolder.newFolder("repo_b")
        val sharedRef = ThemeImageReference("same_asset_id")
        val fileA = File(repoADir, "same_asset_id.png").apply {
            writeText("DECODED_REPO_A")
        }
        val fileB = File(repoBDir, "same_asset_id.png").apply {
            writeText("DECODED_REPO_B_LONGER")
        }

        val decodeCount = AtomicInteger(0)
        val loader = ThemeBackgroundAssetLoader<String>(
            bitmapByteSize = { it.length * 4 },
            ioDispatcher = Dispatchers.IO,
        )
        val decoder: suspend (File, Int, Int) -> String? = { file, _, _ ->
            decodeCount.incrementAndGet()
            file.readText()
        }

        val repoAIdentity = Any()
        val repoBIdentity = Any()
        val keyA = ThemeBackgroundRequestKey(repoAIdentity, sharedRef.assetId, 1L, 1080, 1920)
        val keyB = ThemeBackgroundRequestKey(repoBIdentity, sharedRef.assetId, 1L, 1080, 1920)

        val loadA1 = loader.load(keyA, sharedRef, { fileA }, decoder)
        assertTrue(loadA1.isAvailable)
        assertEquals("DECODED_REPO_A", loadA1.bitmap)

        // 仅仓库 A 已加载时：A peek 命中，仓库 B 同 assetId 的 peek 必须未命中
        val peekAOnly = loader.peekMemory(keyA, sharedRef)
        assertTrue(peekAOnly.isAvailable)
        assertEquals("DECODED_REPO_A", peekAOnly.bitmap)
        val peekBBeforeLoad = loader.peekMemory(keyB, sharedRef)
        assertFalse(peekBBeforeLoad.isAvailable)
        assertNull(peekBBeforeLoad.bitmap)
        assertTrue(peekBBeforeLoad.isLoading)

        val loadA2 = loader.load(keyA, sharedRef, { fileA }, decoder)
        val loadB1 = loader.load(keyB, sharedRef, { fileB }, decoder)

        assertEquals("DECODED_REPO_A", loadA2.bitmap)
        assertTrue(loadB1.isAvailable)
        assertEquals("DECODED_REPO_B_LONGER", loadB1.bitmap)
        assertNotEquals(loadA1.bitmap, loadB1.bitmap)
        // A 命中内容戳缓存不重复解码，仅解码 A 和 B 共 2 次
        assertEquals(2, decodeCount.get())

        // 仓库 B 写入后：A 与 B 的 peek 均保留各自独立值，互不串扰
        val peekAAfterB = loader.peekMemory(keyA, sharedRef)
        val peekBAfterB = loader.peekMemory(keyB, sharedRef)
        assertTrue(peekAAfterB.isAvailable)
        assertEquals("DECODED_REPO_A", peekAAfterB.bitmap)
        assertTrue(peekBAfterB.isAvailable)
        assertEquals("DECODED_REPO_B_LONGER", peekBAfterB.bitmap)

        // 仓库 A 文件被覆盖为更长内容时，内容戳变化触发重新解码
        fileA.writeText("DECODED_REPO_A_UPDATED_CONTENT")
        val loadA3 = loader.load(keyA, sharedRef, { fileA }, decoder)
        assertEquals("DECODED_REPO_A_UPDATED_CONTENT", loadA3.bitmap)
        assertEquals(3, decodeCount.get())
    }

    @Test
    fun switchingThemesIgnoresStaleLateCompletionAndDoesNotCacheCancelledDecode() = runBlocking {
        val dir = tempFolder.newFolder("assets_async")
        val refA = ThemeImageReference("theme_a_bg")
        val refB = ThemeImageReference("theme_b_bg")
        val fileA = File(dir, "a.png").apply { writeText("IMG_A") }
        val fileB = File(dir, "b.png").apply { writeText("IMG_B") }

        val loader = ThemeBackgroundAssetLoader<String>(
            bitmapByteSize = { it.length * 4 },
            ioDispatcher = Dispatchers.IO,
        )
        val startedA = CompletableDeferred<Unit>()
        val releaseA = CompletableDeferred<Unit>()
        val decodeAReturned = CompletableDeferred<Unit>()
        val keyA = ThemeBackgroundRequestKey("repo", refA.assetId, 1L, 1080, 1920)
        val keyB = ThemeBackgroundRequestKey("repo", refB.assetId, 2L, 1080, 1920)

        val jobA = async {
            loader.load(
                requestKey = keyA,
                reference = refA,
                resolveFile = { fileA },
                decode = { file, _, _ ->
                    // 仅将门闩等待与解码结果返回置于不可取消块内，模拟真实非协作解码在取消后才迟到返回
                    withContext(NonCancellable) {
                        startedA.complete(Unit)
                        withTimeout(5_000) { releaseA.await() }
                        file.readText().also { decodeAReturned.complete(Unit) }
                    }
                },
            )
        }
        try {
            withTimeout(5_000) { startedA.await() }

            // B 后发先到完成并缓存
            val resultB = loader.load(
                requestKey = keyB,
                reference = refB,
                resolveFile = { fileB },
                decode = { file, _, _ -> file.readText() },
            )
            assertTrue(resultB.isAvailable)
            assertEquals("IMG_B", resultB.bitmap)

            // 取消仍在解码中的 A，随后放行门闩使 A 真实完成解码返回值
            jobA.cancel()
            releaseA.complete(Unit)
            withTimeout(5_000) { decodeAReturned.await() }
            jobA.join()
            assertTrue(jobA.isCancelled)

            // A 虽已真实解码返回字符串，但返回时 loader 检查取消状态，严禁污染内存缓存
            val peekA = loader.peekMemory(keyA, refA)
            assertFalse(peekA.isAvailable)
            assertNull(peekA.bitmap)
            assertEquals("IMG_B", loader.peekMemory(keyB, refB).bitmap)

            // 使用真实 loader.load 产出的 payload 验证 selectLatestBackgroundPayload 匹配与不匹配两侧
            val freshResultA = loader.load(
                requestKey = keyA,
                reference = refA,
                resolveFile = { fileA },
                decode = { file, _, _ -> file.readText() },
            )
            assertEquals("IMG_A", freshResultA.bitmap)
            val loadingFallbackB = ThemeBackgroundPayload<String>(
                requestKey = keyB,
                reference = refB,
                file = null,
                contentStamp = null,
                bitmap = null,
                isAvailable = false,
                isLoading = true,
            )

            // 不匹配请求键时（迟到旧结果 keyA 试图覆盖当前 keyB），必须保留 fallback B
            val rejectedLateA = selectLatestBackgroundPayload(
                currentKey = keyB,
                candidate = freshResultA,
                fallback = resultB,
            )
            assertEquals(keyB, rejectedLateA.requestKey)
            assertEquals("IMG_B", rejectedLateA.bitmap)

            // 匹配请求键时（当前 keyB 的正式结果到达），必须采用 candidate B 而非 loading fallback
            val acceptedB = selectLatestBackgroundPayload(
                currentKey = keyB,
                candidate = resultB,
                fallback = loadingFallbackB,
            )
            assertEquals(keyB, acceptedB.requestKey)
            assertTrue(acceptedB.isAvailable)
            assertEquals("IMG_B", acceptedB.bitmap)
        } finally {
            releaseA.complete(Unit)
        }
    }

    @Test
    fun calculateBoundedInSampleSizeCapsUltraTallAndUltraWideImages() {
        assertEquals(1, calculateBoundedInSampleSize(1080, 1920, 1080, 1920))
        assertEquals(2, calculateBoundedInSampleSize(4000, 3000, 1080, 2160))
        assertEquals(8, calculateBoundedInSampleSize(400, 12000, 1080, 2160))
        assertEquals(8, calculateBoundedInSampleSize(16000, 300, 1080, 2160))
    }
}
