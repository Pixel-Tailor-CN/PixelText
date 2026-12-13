package vip.mystery0.pixel.text.data.theme

import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileAlreadyExistsException
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import vip.mystery0.pixel.text.data.repository.ThemeConfigurationRepositoryImpl
import vip.mystery0.pixel.text.data.repository.ThemeLibraryRepositoryImpl
import vip.mystery0.pixel.text.domain.theme.BUILTIN_THEME_ID
import vip.mystery0.pixel.text.domain.theme.ConversationDetailAppearanceOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailColors
import vip.mystery0.pixel.text.domain.theme.ConversationDetailOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailVisuals
import vip.mystery0.pixel.text.domain.theme.ConversationListVisuals
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeAssetSnapshot
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorSelection
import vip.mystery0.pixel.text.domain.theme.ThemeColorType
import vip.mystery0.pixel.text.domain.theme.ThemeConfiguration
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationEditBaseline
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationEditField
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationEditTarget
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationSaveResult
import vip.mystery0.pixel.text.domain.theme.ThemeImageDraft
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryLoadState
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeModePreference
import vip.mystery0.pixel.text.domain.theme.ThemeOverrides
import vip.mystery0.pixel.text.domain.theme.ThemePublicInfo
import vip.mystery0.pixel.text.domain.theme.ThemeSource
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.effectiveVisuals
import vip.mystery0.pixel.text.domain.theme.normalized

class ThemeStorageFix2Test {

    @get:Rule
    val temporary = TemporaryFolder()

    private lateinit var indexDir: File
    private lateinit var assetsDir: File
    private lateinit var draftsDir: File
    private lateinit var fs: TestFileSystem
    private lateinit var legacy: FakeLegacySource
    private val scopes = mutableListOf<CoroutineScope>()

    @Before
    fun setUp() {
        indexDir = temporary.newFolder("library")
        assetsDir = temporary.newFolder("assets")
        draftsDir = temporary.newFolder("drafts")
        fs = TestFileSystem()
        legacy = FakeLegacySource()
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
        scopes.clear()
    }

    @Test
    fun saveForTargetThenScaleKeepsColorBackgroundAndFiles() = runBlocking {
        seedOriginalAndOverrideTheme()
        val repository = newRepository(Dispatchers.Default)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val session = facade.captureEditSession().getOrThrow()
        val gate = oneShotIndexGate()
        val transformEntered = CompletableDeferred<Unit>()
        val save = async(Dispatchers.Default) {
            facade.saveForTarget(session.target, session.configuration) { staging ->
                val image = staging.publish(byteArrayOf(3)).getOrThrow()
                session.configuration.recolor(RED).withLightBackground(image)
            }
        }
        val scale = try {
            withTimeout(5000) { gate.entered.await() }
            val action = async(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
                facade.update { old ->
                    transformEntered.complete(Unit)
                    old.copy(conversationDetail = old.conversationDetail.copy(textScale = 1.4f))
                }
            }
            assertFalse(
                "旧 update 不应在保存提交完成前读取和变换",
                transformEntered.isCompleted,
            )
            action
        } finally {
            gate.release.countDown()
        }
        assertTrue(withTimeout(5000) { save.await() } is ThemeConfigurationSaveResult.Saved)
        assertTrue(withTimeout(5000) { scale.await() }.isSuccess)
        facade.releaseEditSession(session)

        assertSavedColorBackgroundAndScale(repository)
        val reopened = newRepository(Dispatchers.Default)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertSavedColorBackgroundAndScale(reopened)
    }

    @Test
    fun scaleThenSaveForTargetKeepsBothWrites() = runBlocking {
        seedOriginalAndOverrideTheme()
        val repository = newRepository(Dispatchers.Default)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val session = facade.captureEditSession().getOrThrow()
        val gate = oneShotIndexGate()
        val scale = async(Dispatchers.Default) {
            facade.update { old ->
                old.copy(conversationDetail = old.conversationDetail.copy(textScale = 1.4f))
            }
        }
        val save = try {
            withTimeout(5000) { gate.entered.await() }
            val action = async(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
                facade.saveForTarget(session.target, session.configuration) { staging ->
                    val image = staging.publish(byteArrayOf(3)).getOrThrow()
                    session.configuration.recolor(RED).withLightBackground(image)
                }
            }
            assertFalse("后发保存不应在缩放提交前完成", action.isCompleted)
            action
        } finally {
            gate.release.countDown()
        }
        assertTrue(withTimeout(5000) { scale.await() }.isSuccess)
        assertTrue(withTimeout(5000) { save.await() } is ThemeConfigurationSaveResult.Saved)
        facade.releaseEditSession(session)

        assertSavedColorBackgroundAndScale(repository)
        val reopened = newRepository(Dispatchers.Default)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertSavedColorBackgroundAndScale(reopened)
    }

    @Test
    fun updateWithAssetsCancelledWhileQueuedDoesNotCommit() = runBlocking {
        persistInitial(ThemeLibrary())
        val store = newAssetStore(newAssetId = { "queued_cancel" })
        val repository = newRepository(store, Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        val gate = oneShotIndexGate()
        val hold = async(Dispatchers.Default) {
            repository.update { current ->
                current.copy(
                    readingPreferences = current.readingPreferences.copy(textScale = 1.25f),
                )
            }
        }
        val prepared = CompletableDeferred<ThemeImageReference>()
        val queued = try {
            withTimeout(5000) { gate.entered.await() }
            val action = launch(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
                repository.updateWithAssets(
                    prepare = { staging ->
                        prepared.complete(staging.publish(byteArrayOf(7, 8)).getOrThrow())
                    },
                    transform = { current ->
                        current.copy(appearanceMode = ThemeModePreference.DARK)
                    },
                )
            }
            val published = withTimeout(5000) { prepared.await() }
            assertFalse(action.isCompleted)
            assertTrue("取消前正式图应已实际发布", assetFile(published.assetId).exists())
            action.cancel()
            action
        } finally {
            gate.release.countDown()
        }
        assertTrue(withTimeout(5000) { hold.await() }.isSuccess)
        withTimeout(5000) { queued.join() }
        assertTrue(queued.isCancelled)
        assertFalse("排队取消后的正式图应准确消失", assetFile("queued_cancel").exists())
        assertTrue(assetsDir.listFiles().orEmpty().none { it.name.contains(".tmp-") })
        assertEquals(ThemeModePreference.FOLLOW_SYSTEM, repository.library.value.appearanceMode)
        assertEquals(1.25f, repository.library.value.readingPreferences.textScale)
        val disk = (newStorage().load() as ThemeStorageLoadResult.Success).library
        assertEquals(ThemeModePreference.FOLLOW_SYSTEM, disk.appearanceMode)
        assertEquals(1.25f, disk.readingPreferences.textScale)
        val reopened = newRepository(Dispatchers.Unconfined)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(ThemeModePreference.FOLLOW_SYSTEM, reopened.library.value.appearanceMode)
        assertEquals(1.25f, reopened.library.value.readingPreferences.textScale)
    }

    @Test
    fun sessionHandoffAfterSaveProtectsNewImageUntilRelease() = runBlocking {
        persistInitial(ThemeLibrary())
        val store = newAssetStore()
        val repository = newRepository(store, Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val session = facade.captureEditSession().getOrThrow()
        val result = facade.saveForTarget(session.target, session.configuration) { staging ->
            val image = staging.publish(byteArrayOf(42)).getOrThrow()
            session.configuration.withLightBackground(image)
        }
        assertTrue(result is ThemeConfigurationSaveResult.Saved)
        val saved = result as ThemeConfigurationSaveResult.Saved
        val image = saved.configuration.conversationDetail.light.backgroundImage!!
        // 保存后活动项切到别的主题，交接仍必须绑定保存结果的目标。
        assertTrue(
            repository.update { it.copy(activeThemeId = BUILTIN_THEME_ID) }.isSuccess,
        )
        val refreshed = facade.refreshEditSession(session, saved.target.themeId).getOrThrow()
        assertEquals(saved.target.themeId, refreshed.target.themeId)
        assertEquals(image, refreshed.configuration.conversationDetail.light.backgroundImage)
        assertNotNull(store.resolve(image))

        assertTrue(repository.update { it.deleteTheme(saved.target.themeId) }.isSuccess)
        assertNotNull("保存后未交接到新目标快照", store.resolve(image))
        facade.releaseEditSession(refreshed)
        assertNull(store.resolve(image))
    }

    @Test
    fun sessionHandoffAfterCleanExternalImageChangeReleasesOldImage() = runBlocking {
        val theme = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.image(ref("bg_old")),
                    ),
                ),
            ),
        )
        writeAsset("bg_old", 11)
        persistInitial(libraryOf(theme, active = "theme_a"))
        val store = newAssetStore()
        val repository = newRepository(store, Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val session = facade.captureEditSession().getOrThrow()
        assertNotNull(store.resolve(ref("bg_old")))
        writeAsset("bg_new", 22)
        assertTrue(
            repository.update { current ->
                current.updateThemeOverrides("theme_a") { overrides ->
                    overrides.copy(
                        detail = overrides.detail.copy(
                            light = overrides.detail.light.copy(
                                background = ThemeBackground.image(ref("bg_new")),
                            ),
                        ),
                    )
                }
            }.isSuccess,
        )
        val refreshed = facade.refreshEditSession(session, "theme_a").getOrThrow()
        assertNotNull(store.resolve(ref("bg_new")))
        assertNull("干净跟随新基线后旧图应可回收", store.resolve(ref("bg_old")))

        assertTrue(repository.update { it.deleteTheme("theme_a") }.isSuccess)
        assertNotNull(store.resolve(ref("bg_new")))
        facade.releaseEditSession(refreshed)
        assertNull(store.resolve(ref("bg_new")))
    }

    @Test
    fun cancelledEditSessionHandoffKeepsNewSnapshotReclaimable() = runBlocking {
        val theme = detailTheme(id = "theme_a", installedAt = 1000L, lightBg = "bg_11")
        writeAsset("bg_11", 11)
        persistInitial(libraryOf(theme, active = "theme_a"))
        val store = newAssetStore()
        // 回收在 IO 调度器执行，才能在释放旧快照期间从测试线程取消调用者。
        val repository = newRepository(store, Dispatchers.Default)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val session = facade.captureEditSession().getOrThrow()

        val entered = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val armed = AtomicBoolean(true)
        fs.listGate = { directory ->
            if (directory.name == "assets" && armed.compareAndSet(true, false)) {
                entered.complete(Unit)
                check(release.await(5, TimeUnit.SECONDS))
            }
        }
        val handoff = async(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
            facade.refreshEditSession(session, "theme_a").getOrThrow()
        }
        try {
            withTimeout(5000) { entered.await() }
            handoff.cancel()
        } finally {
            fs.listGate = null
            release.countDown()
        }
        withTimeout(5000) { handoff.join() }

        // 不能从已取消的 Deferred 取回新会话；释放原会话必须覆盖交接后的资源。
        facade.releaseEditSession(session)
        facade.releaseEditSession(session)
        assertTrue(repository.update { it.deleteTheme("theme_a") }.isSuccess)
        assertNull("取消交接后新快照不得滞留", store.resolve(ref("bg_11")))
    }

    @Test
    fun dirtyDraftDoesNotRebindBaselineAndKeepsOldImageProtected() = runBlocking {
        val theme = detailTheme(id = "theme_a", installedAt = 1000L)
        persistInitial(libraryOf(theme, active = "theme_a"))
        val store = newAssetStore()
        val repository = newRepository(store, Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        writeAsset("bg_11", 11)
        switchExternalBackground(repository, "theme_a", "bg_11")
        val facade = newFacade(repository)
        val session = facade.captureEditSession().getOrThrow()
        val baseline = ThemeConfigurationEditBaseline(facade, session)

        writeAsset("bg_33", 33)
        switchExternalBackground(repository, "theme_a", "bg_33")
        val persisted = repository.library.value.toLegacyConfiguration("theme_a")!!
        val dirtyDraft = baseline.base.recolor(BLUE)
        assertFalse(
            "脏草稿不得自动切到外部新图",
            baseline.shouldAdopt(dirtyDraft, persisted, isReady = true, isSaving = false),
        )
        var displayed: ThemeConfiguration? = null
        val adopted = baseline.adoptLatest(canAdopt = { false }, onAdopted = { displayed = it })
        assertNull("交接边界内草稿已变脏时应保留旧基线", adopted)
        assertNull("拒绝交接不得把新基线展示出去", displayed)
        assertEquals(ref("bg_11"), baseline.base.conversationDetail.light.backgroundImage)

        assertTrue(repository.update { it.deleteTheme("theme_a") }.isSuccess)
        assertNotNull("脏草稿展示的旧图必须仍可读", store.resolve(ref("bg_11")))
        assertNull("未被采用的交换图应随目标删除回收", store.resolve(ref("bg_33")))
        baseline.release()
        assertNull(store.resolve(ref("bg_11")))
    }

    @Test
    fun manualUndoRebindsBaselineToProtectedExternalImage() = runBlocking {
        val theme = detailTheme(id = "theme_a", installedAt = 1000L)
        persistInitial(libraryOf(theme, active = "theme_a"))
        val store = newAssetStore()
        val repository = newRepository(store, Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        writeAsset("bg_11", 11)
        switchExternalBackground(repository, "theme_a", "bg_11")
        val facade = newFacade(repository)
        val session = facade.captureEditSession().getOrThrow()
        val baseline = ThemeConfigurationEditBaseline(facade, session)

        writeAsset("bg_33", 33)
        switchExternalBackground(repository, "theme_a", "bg_33")
        val persisted = repository.library.value.toLegacyConfiguration("theme_a")!!
        // 用户把颜色等改动撤回，草稿重新等于旧基线。
        assertTrue(
            baseline.shouldAdopt(baseline.base, persisted, isReady = true, isSaving = false),
        )
        var displayed: ThemeConfiguration? = null
        val adopted = baseline.adoptLatest(canAdopt = { true }, onAdopted = { displayed = it })
        assertNotNull(adopted)
        assertEquals(ref("bg_33"), adopted!!.conversationDetail.light.backgroundImage)
        assertEquals("展示投影必须与交接结果一致", adopted, displayed)
        assertEquals("撤销后基线必须切到外部新图", adopted, baseline.base)
        assertEquals(adopted, baseline.configuration)
        assertNull("交接后旧图应回收", store.resolve(ref("bg_11")))

        assertTrue(repository.update { it.deleteTheme("theme_a") }.isSuccess)
        assertNotNull("自动变基展示的新图必须受保护", store.resolve(ref("bg_33")))
        baseline.release()
        assertNull(store.resolve(ref("bg_33")))
    }

    @Test
    fun saveHandsOffNewImageBeforeQueuedDeleteRuns() = runBlocking {
        persistInitial(ThemeLibrary())
        val store = newAssetStore()
        val repository = newRepository(store, Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val session = facade.captureEditSession().getOrThrow()
        val savedTarget = "created"
        // 另一个合法调用者一看到新安装项就删除，模拟主控观察到的提交后空窗。
        val queuedDelete = launch(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
            repository.library.first { it.findTheme(savedTarget) != null }
            repository.update { it.deleteTheme(savedTarget) }.getOrThrow()
        }
        val result = facade.saveForTarget(
            target = session.target,
            base = session.configuration,
            session = session,
        ) { staging ->
            val image = staging.publish(byteArrayOf(42)).getOrThrow()
            session.configuration.withLightBackground(image)
        }
        assertTrue(result is ThemeConfigurationSaveResult.Saved)
        withTimeout(5000) { queuedDelete.join() }
        val saved = result as ThemeConfigurationSaveResult.Saved
        val image = saved.configuration.conversationDetail.light.backgroundImage!!
        assertEquals(savedTarget, session.target.themeId)
        assertNull("目标已删除，不得复活", repository.library.value.findTheme(savedTarget))
        assertNotNull("保存会话应在删除运行前已持有新图", store.resolve(image))
        assertArrayEquals(
            "保存后的正式图应保留原字节",
            byteArrayOf(42),
            store.resolve(image)!!.readBytes(),
        )
        facade.releaseEditSession(session)
        assertNull(store.resolve(image))
    }

    @Test
    fun equivalentSaveHandsOffMergedProjectionBeforeDelete() = runBlocking {
        // 原版无图，图 11 只是个人覆盖：换图后仅剩 A 的旧快照还引用它。
        val theme = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.image(ref("bg_11")),
                    ),
                ),
            ),
        )
        writeAsset("bg_11", 11)
        persistInitial(libraryOf(theme, active = "theme_a"))
        val store = newAssetStore()
        val repository = newRepository(store, Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)

        // 两个编辑者都从默认气泡色和图 11 打开同一安装项。
        val editorA = facade.captureEditSession("theme_a").getOrThrow()
        val editorB = facade.captureEditSession("theme_a").getOrThrow()
        var published: ThemeImageReference? = null
        val savedB = facade.saveForTarget(
            target = editorB.target,
            base = editorB.configuration,
            session = editorB,
        ) { staging ->
            val image = staging.publish(byteArrayOf(33)).getOrThrow()
            published = image
            editorB.configuration.recolor(BLUE).withLightBackground(image)
        }
        assertTrue(savedB is ThemeConfigurationSaveResult.Saved)
        facade.releaseEditSession(editorB)
        val image = published!!
        assertEquals(1L, (savedB as ThemeConfigurationSaveResult.Saved).target.revision)
        assertEquals(1L, repository.library.value.findTheme("theme_a")!!.revision)
        assertArrayEquals(byteArrayOf(33), store.resolve(image)!!.readBytes())
        // 其他编辑者已释放，只有 A 的旧快照仍引用旧图。
        assertArrayEquals("A 保存前旧图仍由其旧快照保护", byteArrayOf(11), assetFile("bg_11").readBytes())

        val indexBefore = indexDir.resolve(THEME_LIBRARY_FILE_NAME).readBytes()
        val libraryBefore = repository.library.value
        // A 只改蓝色；B 已把同一项改成蓝色并换图 33，三方合并结果与当前库完全等价。
        val savedA = facade.saveForTarget(
            target = editorA.target,
            base = editorA.configuration,
            session = editorA,
        ) { editorA.configuration.recolor(BLUE) }
        assertTrue(savedA is ThemeConfigurationSaveResult.Saved)
        val saved = savedA as ThemeConfigurationSaveResult.Saved

        val expected = repository.library.value.toLegacyConfiguration("theme_a")!!
        assertEquals(expected, saved.configuration)
        assertEquals(ThemeConfigurationEditTarget("theme_a", 1L), saved.target)
        assertEquals(BLUE, saved.configuration.conversationDetail.light.sentBubbleColor)
        assertEquals(image, saved.configuration.conversationDetail.light.backgroundImage)
        assertEquals("会话必须持有保存后的目标与修订", saved.target, editorA.target)
        assertEquals("会话必须持有保存后的最终投影", saved.configuration, editorA.configuration)
        assertArrayEquals(
            "会话必须能读出保存后的真实字节",
            byteArrayOf(33),
            store.resolve(
                editorA.configuration.conversationDetail.light.backgroundImage!!,
            )!!.readBytes(),
        )
        assertEquals("等价保存不得升版", 1L, repository.library.value.findTheme("theme_a")!!.revision)
        assertEquals("等价保存不得改写内存库", libraryBefore, repository.library.value)
        assertArrayEquals(
            "等价保存不得重写索引",
            indexBefore,
            indexDir.resolve(THEME_LIBRARY_FILE_NAME).readBytes(),
        )
        // 等价保存接管新快照后，旧快照释放，旧图应立即回收；未采用暂存图也不得漏盘。
        assertFalse("等价保存交接后旧快照必须交出旧图", assetFile("bg_11").exists())
        assertEquals(
            setOf("${image.assetId}.webp"),
            assetsDir.listFiles().orEmpty().map { it.name }.toSet(),
        )

        assertTrue(repository.update { it.deleteTheme("theme_a") }.isSuccess)
        assertNull("目标已删除，不得复活", repository.library.value.findTheme("theme_a"))
        assertArrayEquals(
            "删除后会话仍须读出保存后的真实字节",
            byteArrayOf(33),
            store.resolve(image)!!.readBytes(),
        )
        assertEquals(
            setOf("${image.assetId}.webp"),
            assetsDir.listFiles().orEmpty().map { it.name }.toSet(),
        )
        facade.releaseEditSession(editorA)
        facade.releaseEditSession(editorA)
        assertNull(store.resolve(image))
        assertTrue(assetsDir.listFiles().orEmpty().isEmpty())

        val reopened = newRepository(Dispatchers.Unconfined)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertNull(reopened.library.value.findTheme("theme_a"))
    }

    @Test
    fun rollbackKeepsAdoptedImageUntilLastHolderReleases() = runBlocking {
        persistInitial(ThemeLibrary())
        val store = newAssetStore()
        val repository = newRepository(store, Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        var adopted: ThemeImageReference? = null
        var pin: ThemeAssetSnapshot? = null
        val rejected = repository.updateWithAssets(
            prepare = { staging ->
                val image = staging.publish(byteArrayOf(25)).getOrThrow()
                adopted = image
                // 另一笔提交在 A 变换失败前先真正采用该引用并取得快照。
                facade.update { it.withLightBackground(image) }.getOrThrow()
                pin = repository.acquireAssetSnapshot()
            },
            transform = { error("injected transform failure") },
        )
        assertTrue(rejected.isFailure)
        val image = adopted!!
        val pinned = pin!!
        assertTrue(image in repository.library.value.referencedAssets())
        assertTrue(image in pinned.references)
        assertNotNull("已被索引和快照采用的图不得被回滚删除", store.resolve(image))
        assertArrayEquals(byteArrayOf(25), store.resolve(image)!!.readBytes())

        val reopened = newRepository(Dispatchers.Unconfined)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertTrue(image in reopened.library.value.referencedAssets())
        assertArrayEquals(
            "重开后仍应读到原字节",
            byteArrayOf(25),
            newAssetStore().resolve(image)!!.readBytes(),
        )

        // 失败后再取一份快照，移除索引引用后仍由快照保活。
        val afterFailure = repository.acquireAssetSnapshot()
        val activeId = repository.library.value.activeThemeId
        assertTrue(repository.update { it.deleteTheme(activeId) }.isSuccess)
        assertNotNull("快照仍持有的图不得被回滚删除", store.resolve(image))
        afterFailure.release()
        assertNotNull("失败前取得的快照仍持有", store.resolve(image))
        pinned.release()
        assertNull("最后一位持有者释放后才回收", store.resolve(image))
    }

    @Test
    fun crossDispatcherPublishCancellationRemovesPublishedAsset() = runBlocking {
        persistInitial(ThemeLibrary())
        val store = newAssetStore(newAssetId = { "cross" })
        val repository = newRepository(store, Dispatchers.Default)
        assertTrue(repository.ensureLoaded().isSuccess)
        assertTrue(
            repository.update { current ->
                current.copy(
                    readingPreferences = current.readingPreferences.copy(textScale = 1.25f),
                )
            }.isSuccess,
        )
        val entered = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        fs.postPublishGate = {
            entered.complete(Unit)
            check(release.await(5, TimeUnit.SECONDS))
        }
        val action = launch(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
            repository.updateWithAssets(
                prepare = { staging -> staging.publish(byteArrayOf(4, 5)).getOrThrow() },
                transform = { current -> current.copy(appearanceMode = ThemeModePreference.DARK) },
            )
        }
        try {
            withTimeout(5000) { entered.await() }
            assertTrue("取消前正式图应已实际发布", assetFile("cross").exists())
            action.cancel()
        } finally {
            release.countDown()
        }
        withTimeout(5000) { action.join() }
        assertTrue(action.isCancelled)
        assertFalse(assetFile("cross").exists())
        assertEquals(ThemeModePreference.FOLLOW_SYSTEM, repository.library.value.appearanceMode)
        assertEquals(1.25f, repository.library.value.readingPreferences.textScale)
        val disk = (newStorage().load() as ThemeStorageLoadResult.Success).library
        assertEquals(ThemeModePreference.FOLLOW_SYSTEM, disk.appearanceMode)
        assertEquals(1.25f, disk.readingPreferences.textScale)
        val reopened = newRepository(Dispatchers.Unconfined)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(ThemeModePreference.FOLLOW_SYSTEM, reopened.library.value.appearanceMode)
        assertEquals(1.25f, reopened.library.value.readingPreferences.textScale)
    }

    @Test
    fun sourceFilePublishCancellationRemovesFormalAndKeepsDraft() = runBlocking<Unit> {
        persistInitial(ThemeLibrary())
        val store = newAssetStore(newAssetId = { "cross_file" })
        val repository = newRepository(store, Dispatchers.Default)
        assertTrue(repository.ensureLoaded().isSuccess)
        assertTrue(
            repository.update { current ->
                current.copy(
                    readingPreferences = current.readingPreferences.copy(textScale = 1.25f),
                )
            }.isSuccess,
        )
        val draft = ThemeImageDraft("draft_cross", ThemeMode.LIGHT)
        val draftFile = store.draftFileForWrite(draft.draftId)!!
        draftFile.writeBytes(byteArrayOf(4, 5))
        store.registerDraft(draft.draftId)
        val entered = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        fs.postPublishGate = {
            entered.complete(Unit)
            check(release.await(5, TimeUnit.SECONDS))
        }
        val action = launch(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
            repository.updateWithAssets(
                prepare = { staging -> staging.publish(draftFile).getOrThrow() },
                transform = { current -> current.copy(appearanceMode = ThemeModePreference.DARK) },
            )
        }
        try {
            withTimeout(5000) { entered.await() }
            assertTrue(assetFile("cross_file").exists())
            action.cancel()
        } finally {
            release.countDown()
        }
        withTimeout(5000) { action.join() }
        assertTrue(action.isCancelled)
        assertFalse(assetFile("cross_file").exists())
        assertTrue(draftFile.exists())
        assertArrayEquals(byteArrayOf(4, 5), draftFile.readBytes())
        assertEquals(ThemeModePreference.FOLLOW_SYSTEM, repository.library.value.appearanceMode)
        assertEquals(1.25f, repository.library.value.readingPreferences.textScale)
        val disk = (newStorage().load() as ThemeStorageLoadResult.Success).library
        assertEquals(ThemeModePreference.FOLLOW_SYSTEM, disk.appearanceMode)
        assertEquals(1.25f, disk.readingPreferences.textScale)
        val reopened = newRepository(Dispatchers.Unconfined)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(ThemeModePreference.FOLLOW_SYSTEM, reopened.library.value.appearanceMode)
        assertEquals(1.25f, reopened.library.value.readingPreferences.textScale)
        store.discardDraft(draft)
    }

    @Test
    fun badLibraryDiscardKeepsUnknownFormalAsset() = runBlocking {
        indexDir.resolve("library.json").writeText("{}", StandardCharsets.UTF_8)
        val repository = newRepository(Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isFailure)
        val owned = assetFile("owned").apply { writeBytes(byteArrayOf(8)) }
        val result = repository.discardUnpublishedAssets(setOf(ref("owned")))
        assertTrue(result.isSuccess)
        assertTrue(owned.exists())
    }

    @Test
    fun editSessionKeepsImageAfterTargetDeletedUntilRelease() = runBlocking {
        seedOriginalAndOverrideTheme()
        val repository = newRepository(Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val session = facade.captureEditSession().getOrThrow()
        val selected = session.configuration.conversationDetail.light.backgroundImage!!
        assertNotNull(newAssetStore().resolve(selected))
        assertTrue(repository.update { it.deleteTheme(session.target.themeId) }.isSuccess)
        assertNotNull(newAssetStore().resolve(selected))
        facade.releaseEditSession(session)
        assertNull(newAssetStore().resolve(selected))
    }

    @Test
    fun lateTargetCollisionIsRejectedWithoutOverwrite() {
        val store = newAssetStore(newAssetId = { "late" })
        fs.lateCollision = true
        val result = store.stageBytes(byteArrayOf(22))
        assertTrue(result.isFailure)
        val target = assetFile("late")
        assertTrue(target.exists())
        assertArrayEquals(byteArrayOf(19), target.readBytes())
    }

    @Test
    fun capturedSameProjectionTargetIsUsedAfterActiveSwitch() = runBlocking {
        val theme = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            revision = 3L,
            lightColor = BLUE,
        )
        val other = detailTheme(
            id = "theme_b",
            installedAt = 2000L,
            revision = 1L,
            lightColor = BLUE,
        )
        persistInitial(libraryOf(theme, other, active = "theme_a"))
        val repository = newRepository(Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val session = facade.captureEditSession().getOrThrow()
        assertEquals("theme_a", session.target.themeId)
        assertTrue(repository.update { it.copy(activeThemeId = "theme_b") }.isSuccess)
        val result = facade.saveForTarget(session.target, session.configuration) {
            session.configuration.recolor(RED)
        }
        assertTrue(result is ThemeConfigurationSaveResult.Saved)
        val saved = result as ThemeConfigurationSaveResult.Saved
        assertEquals("theme_a", saved.target.themeId)
        assertEquals(4L, saved.target.revision)
        assertEquals(RED, saved.configuration.conversationDetail.light.sentBubbleColor)
        facade.releaseEditSession(session)
        assertEquals("theme_b", repository.library.value.activeThemeId)
        assertEquals(1L, repository.library.value.findTheme("theme_b")!!.revision)
        assertEquals(BLUE, repository.library.value.findTheme("theme_b")!!
            .effectiveVisuals().detail.light.sentBubbleColor)
        assertEquals(RED, repository.library.value.findTheme("theme_a")!!
            .effectiveVisuals().detail.light.sentBubbleColor)
        val reopened = newRepository(Dispatchers.Unconfined)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals("theme_b", reopened.library.value.activeThemeId)
        assertEquals(4L, reopened.library.value.findTheme("theme_a")!!.revision)
        assertEquals(BLUE, reopened.library.value.findTheme("theme_b")!!
            .effectiveVisuals().detail.light.sentBubbleColor)
        assertEquals(RED, reopened.library.value.findTheme("theme_a")!!
            .effectiveVisuals().detail.light.sentBubbleColor)
    }

    @Test
    fun deletedTargetRollsBackReadingAndPublishedDraft() = runBlocking<Unit> {
        val theme = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            revision = 3L,
            lightBg = "bg_original",
        )
        writeAsset("bg_original", 11)
        persistInitial(libraryOf(theme, active = "theme_a", reading = ReadingPreferences(textScale = 1.2f)))
        val store = newAssetStore()
        val repository = newRepository(store, Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val session = facade.captureEditSession().getOrThrow()
        val draft = ThemeImageDraft("draft_deleted", ThemeMode.LIGHT)
        val draftFile = store.draftFileForWrite(draft.draftId)!!
        draftFile.writeBytes(byteArrayOf(31))
        store.registerDraft(draft.draftId)
        assertTrue(repository.update { it.deleteTheme("theme_a") }.isSuccess)
        val beforeDelete = repository.library.value
        val oldIndex = indexDir.resolve(THEME_LIBRARY_FILE_NAME).readBytes()
        var published: ThemeImageReference? = null
        val result = facade.saveForTarget(session.target, session.configuration) { staging ->
            val image = staging.publish(draftFile).getOrThrow()
            published = image
            val changed = session.configuration.recolor(RED).withLightBackground(image)
            changed.copy(
                conversationDetail = changed.conversationDetail.copy(textScale = 1.6f),
            )
        }
        assertEquals(ThemeConfigurationSaveResult.TargetMissing("theme_a"), result)
        assertEquals(beforeDelete, repository.library.value)
        assertArrayEquals(oldIndex, indexDir.resolve(THEME_LIBRARY_FILE_NAME).readBytes())
        assertEquals(1.2f, repository.library.value.readingPreferences.textScale)
        assertTrue(draftFile.exists())
        assertArrayEquals(byteArrayOf(31), draftFile.readBytes())
        assertNotNull(published)
        assertNull(store.resolve(published!!))
        assertTrue(
            assetsDir.listFiles().orEmpty().none { it.name.startsWith("theme_") },
        )
        assertTrue(assetFile("bg_original").exists())
        val reopened = newRepository(Dispatchers.Unconfined)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(beforeDelete, reopened.library.value)
        assertEquals(1.2f, reopened.library.value.readingPreferences.textScale)
        facade.releaseEditSession(session)
        store.discardDraft(draft)
    }

    @Test
    fun conflictRollsBackReadingUnrelatedVisualAndDraftImage() = runBlocking<Unit> {
        val theme = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            revision = 3L,
            lightColor = custom("#FF111111"),
        )
        persistInitial(libraryOf(theme, active = "theme_a"))
        val store = newAssetStore()
        val repository = newRepository(store, Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val session = facade.captureEditSession().getOrThrow()
        assertTrue(facade.update { it.recolor(BLUE) }.isSuccess)
        val before = repository.library.value
        val oldIndex = indexDir.resolve(THEME_LIBRARY_FILE_NAME).readBytes()
        val draft = ThemeImageDraft("draft_conflict", ThemeMode.LIGHT)
        val draftFile = store.draftFileForWrite(draft.draftId)!!
        draftFile.writeBytes(byteArrayOf(32))
        store.registerDraft(draft.draftId)
        var published: ThemeImageReference? = null
        val result = facade.saveForTarget(session.target, session.configuration) { staging ->
            val image = staging.publish(draftFile).getOrThrow()
            published = image
            val changed = session.configuration.recolor(RED).withLightBackground(image)
            changed.copy(
                conversationDetail = changed.conversationDetail.copy(
                    dark = changed.conversationDetail.dark.copy(
                        receivedBubbleColor = custom("#FF00AA00"),
                    ),
                    textScale = 1.6f,
                ),
            )
        }
        assertTrue(result is ThemeConfigurationSaveResult.Conflict)
        assertEquals(
            setOf(ThemeConfigurationEditField.LIGHT_SENT_BUBBLE_COLOR),
            (result as ThemeConfigurationSaveResult.Conflict).conflictingFields,
        )
        assertEquals(before, repository.library.value)
        assertArrayEquals(oldIndex, indexDir.resolve(THEME_LIBRARY_FILE_NAME).readBytes())
        assertEquals(1f, repository.library.value.readingPreferences.textScale)
        assertTrue(draftFile.exists())
        assertArrayEquals(byteArrayOf(32), draftFile.readBytes())
        assertNotNull(published)
        assertNull(store.resolve(published!!))
        assertTrue(
            assetsDir.listFiles().orEmpty().none { it.name.startsWith("theme_") },
        )
        val reopened = newRepository(Dispatchers.Unconfined)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(before, reopened.library.value)
        facade.releaseEditSession(session)
        store.discardDraft(draft)
    }

    @Test
    fun delayedLoadSessionAndSnapshotWaitThenSaveReopen() = runBlocking {
        val theme = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            lightColor = custom("#FF112233"),
        )
        persistInitial(libraryOf(theme, active = "theme_a"))
        val entered = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        fs.readGate = {
            entered.complete(Unit)
            check(release.await(5, TimeUnit.SECONDS))
        }
        val repository = newRepository(Dispatchers.Unconfined)
        val facade = newFacade(repository)
        val loadJob = testScope(Dispatchers.Default).launch { repository.ensureLoaded() }
        try {
            withTimeout(5000) { entered.await() }
            val session = async(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
                facade.captureEditSession()
            }
            val snapshot = async(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
                repository.acquireAssetSnapshot()
            }
            assertFalse(session.isCompleted)
            assertFalse(snapshot.isCompleted)
            release.countDown()
            val edit = withTimeout(5000) { session.await() }.getOrThrow()
            val pin = withTimeout(5000) { snapshot.await() }
            try {
                assertEquals("theme_a", edit.target.themeId)
                assertEquals(custom("#FF112233"), edit.configuration.conversationDetail.light.sentBubbleColor)
                assertEquals("theme_a", pin.library.activeThemeId)
                val result = facade.saveForTarget(edit.target, edit.configuration) {
                    edit.configuration.recolor(RED)
                }
                assertTrue(result is ThemeConfigurationSaveResult.Saved)
            } finally {
                pin.release()
                facade.releaseEditSession(edit)
            }
        } finally {
            release.countDown()
            withTimeout(5000) { loadJob.join() }
        }
        val reopened = newRepository(Dispatchers.Unconfined)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(RED, reopened.library.value.findTheme("theme_a")!!
            .effectiveVisuals().detail.light.sentBubbleColor)
        assertEquals(1L, reopened.library.value.findTheme("theme_a")!!.revision)
    }

    @Test
    fun existingLibraryKeepsItsVisualsAndReadingAgainstValidLegacy() = runBlocking {
        val theme = detailTheme(
            id = "theme_keep",
            installedAt = 1000L,
            lightBg = "bg_keep",
            lightColor = custom("#FF112233"),
        )
        writeAsset("bg_keep", 33)
        persistInitial(
            libraryOf(
                theme,
                active = "theme_keep",
                reading = ReadingPreferences(showSimInfo = true, inputPlaceholder = "新库", textScale = 1.2f),
            ),
        )
        legacy.json = """
            {
              "schemaVersion": 1,
              "conversationDetail": {
                "light": {
                  "sentBubbleColor": {"type": "CUSTOM_ARGB", "value": "#FFAA0000"},
                  "backgroundImage": {"assetId": "bg_legacy"}
                },
                "showSimInfo": false,
                "inputPlaceholder": "旧库",
                "textScale": 1.6
              }
            }
        """.trimIndent()
        val repository = newRepository(Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        assertTrue(repository.loadState.value is ThemeLibraryLoadState.Ready)
        assertEquals(listOf("builtin", "theme_keep"), repository.library.value.installedThemes.map { it.id })
        assertEquals("theme_keep", repository.library.value.activeThemeId)
        assertEquals(setOf(ref("bg_keep")), repository.library.value.referencedAssets())
        assertEquals(custom("#FF112233"), repository.library.value.findTheme("theme_keep")!!
            .effectiveVisuals().detail.light.sentBubbleColor)
        assertEquals(ref("bg_keep"), repository.library.value.findTheme("theme_keep")!!
            .effectiveVisuals().detail.backgrounds.light.image)
        assertEquals(ReadingPreferences(true, "新库", 1.2f), repository.library.value.readingPreferences)
        assertArrayEquals(byteArrayOf(33), assetFile("bg_keep").readBytes())
        assertFalse(assetFile("bg_legacy").exists())
        val reopened = newRepository(Dispatchers.Unconfined)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(repository.library.value, reopened.library.value)
    }

    @Test
    fun unsupportedAtomicMoveExceptionsKeepNonEmptyIndexAndImages() = runBlocking {
        listOf("atomic", "exists").forEach { kind ->
            val root = temporary.newFolder("index_$kind")
            val assets = temporary.newFolder("assets_$kind")
            val normalStorage = ThemeLibraryStorage(
                rootDir = root,
                moshi = createThemeMoshi(),
                legacySource = FakeLegacySource(),
                fs = DefaultThemeFileSystem,
            )
            val theme = detailTheme("theme_a", installedAt = 1000L, lightBg = "bg_atomic")
            File(assets, "bg_atomic.webp").writeBytes(byteArrayOf(44))
            assertTrue(
                normalStorage.persist(libraryOf(theme, active = "theme_a")).isSuccess,
            )
            val oldBytes = root.resolve(THEME_LIBRARY_FILE_NAME).readBytes()
            val throwingFs = JvmThemeFileSystem { source, target ->
                if (kind == "atomic") {
                    throw AtomicMoveNotSupportedException(source.path, target.path, "injected")
                }
                throw FileAlreadyExistsException(target.path)
            }
            val throwingStorage = ThemeLibraryStorage(
                rootDir = root,
                moshi = createThemeMoshi(),
                legacySource = FakeLegacySource(),
                fs = throwingFs,
            )
            val repository = ThemeLibraryRepositoryImpl(
                storage = throwingStorage,
                assets = ThemeAssetStore(assets, temporary.newFolder("drafts_$kind"), throwingFs),
                scope = testScope(Dispatchers.Unconfined),
                ioDispatcher = Dispatchers.Unconfined,
            )
            assertTrue(repository.ensureLoaded().isSuccess)
            val before = repository.library.value
            val result = repository.update {
                it.copy(readingPreferences = ReadingPreferences(textScale = 1.5f))
            }
            assertTrue("$kind 异常应向上传递", result.isFailure)
            val error = result.exceptionOrNull()
            assertTrue(
                "$kind 应保留明确异常类型 actual=$error",
                when (kind) {
                    "atomic" -> error is AtomicMoveNotSupportedException
                    else -> error is FileAlreadyExistsException
                },
            )
            assertArrayEquals(oldBytes, root.resolve(THEME_LIBRARY_FILE_NAME).readBytes())
            assertArrayEquals(byteArrayOf(44), File(assets, "bg_atomic.webp").readBytes())
            assertEquals(before, repository.library.value)
            assertTrue(root.listFiles().orEmpty().none { it.name.contains(".tmp-") })
            val reopened = ThemeLibraryRepositoryImpl(
                storage = ThemeLibraryStorage(
                    rootDir = root,
                    moshi = createThemeMoshi(),
                    legacySource = FakeLegacySource(),
                    fs = DefaultThemeFileSystem,
                ),
                assets = ThemeAssetStore(assets, temporary.newFolder("drafts_reopen_$kind")),
                scope = testScope(Dispatchers.Unconfined),
                ioDispatcher = Dispatchers.Unconfined,
            )
            assertTrue(reopened.ensureLoaded().isSuccess)
            assertEquals("theme_a", reopened.library.value.activeThemeId)
            assertArrayEquals(byteArrayOf(44), File(assets, "bg_atomic.webp").readBytes())
        }
    }

    @Test
    fun queuedGenericUpdateAfterActiveDeleteOnlyChangesReading() = runBlocking {
        val theme = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            lightColor = GREEN,
        )
        persistInitial(libraryOf(theme, active = "theme_a"))
        val repository = newRepository(Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        val facade = newFacade(repository)
        val gate = oneShotIndexGate()
        val remove = async(Dispatchers.Default) {
            repository.update { it.deleteTheme("theme_a") }
        }
        val scale = try {
            withTimeout(5000) { gate.entered.await() }
            val action = async(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
                facade.update { old ->
                    old.copy(conversationDetail = old.conversationDetail.copy(textScale = 1.4f))
                }
            }
            assertFalse("活动项删除提交前排队 update 不应完成", action.isCompleted)
            action
        } finally {
            gate.release.countDown()
        }
        assertTrue(withTimeout(5000) { remove.await() }.isSuccess)
        assertTrue(withTimeout(5000) { scale.await() }.isSuccess)
        assertEquals(BUILTIN_THEME_ID, repository.library.value.activeThemeId)
        assertNull(repository.library.value.findTheme("theme_a"))
        assertEquals(1.4f, repository.library.value.readingPreferences.textScale)
        assertEquals(InstalledTheme.builtin(), repository.library.value.activeTheme())
        val reopened = newRepository(Dispatchers.Unconfined)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(BUILTIN_THEME_ID, reopened.library.value.activeThemeId)
        assertNull(reopened.library.value.findTheme("theme_a"))
        assertEquals(1.4f, reopened.library.value.readingPreferences.textScale)
    }

    @Test
    fun unadoptedAndEquivalentStagedAssetsRollBack() = runBlocking {
        persistInitial(ThemeLibrary())
        val store = newAssetStore()
        val repository = newRepository(store, Dispatchers.Unconfined)
        assertTrue(repository.ensureLoaded().isSuccess)
        val before = repository.library.value
        val unadoptedDraft = ThemeImageDraft("draft_unadopted", ThemeMode.LIGHT)
        val unadoptedFile = store.draftFileForWrite(unadoptedDraft.draftId)!!
        unadoptedFile.writeBytes(byteArrayOf(1))
        store.registerDraft(unadoptedDraft.draftId)
        var unadopted: ThemeImageReference? = null
        val unchanged = repository.updateWithAssets(
            prepare = { staging ->
                unadopted = staging.publish(unadoptedFile).getOrThrow()
            },
            transform = { current -> current },
        )
        assertTrue(unchanged.isSuccess)
        assertNotNull(unadopted)
        assertNull(store.resolve(unadopted!!))
        assertTrue(unadoptedFile.exists())
        store.discardDraft(unadoptedDraft)
        assertFalse(unadoptedFile.exists())
        assertEquals(before, repository.library.value)
        val throwingDraft = ThemeImageDraft("draft_throwing", ThemeMode.LIGHT)
        val throwingFile = store.draftFileForWrite(throwingDraft.draftId)!!
        throwingFile.writeBytes(byteArrayOf(2))
        store.registerDraft(throwingDraft.draftId)
        var published: ThemeImageReference? = null
        val throwing = repository.updateWithAssets(
            prepare = { staging -> published = staging.publish(throwingFile).getOrThrow() },
            transform = { error("injected transform failure") },
        )
        assertTrue(throwing.isFailure)
        assertNotNull(published)
        assertNull(store.resolve(published!!))
        assertTrue(throwingFile.exists())
        store.discardDraft(throwingDraft)
        assertEquals(before, repository.library.value)
        assertTrue(assetsDir.listFiles().orEmpty().none { it.name.contains(".tmp-") })
    }

    private fun seedOriginalAndOverrideTheme() {
        writeAsset("bg_original", 11)
        writeAsset("bg_old_override", 12)
        val theme = detailTheme(
            id = "theme_a",
            installedAt = 1000L,
            revision = 3L,
            lightBg = "bg_original",
            lightColor = GREEN,
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.image(ref("bg_old_override")),
                    ),
                ),
            ),
        )
        persistInitial(libraryOf(theme, active = "theme_a"))
    }

    private fun assertSavedColorBackgroundAndScale(repository: ThemeLibraryRepositoryImpl) {
        val library = repository.library.value
        val active = library.activeTheme()
        assertEquals(RED, active.effectiveVisuals().detail.light.sentBubbleColor)
        val image = active.effectiveVisuals().detail.backgrounds.light.image
        assertNotNull(image)
        assertNotNull(newAssetStore().resolve(image!!))
        assertEquals(1.4f, library.readingPreferences.textScale)
        assertArrayEquals(byteArrayOf(11), assetFile("bg_original").readBytes())
        assertFalse(assetFile("bg_old_override").exists())
        assertTrue(image.assetId != "bg_old_override")
        assertTrue(image.assetId != "bg_original")
        assertArrayEquals(
            byteArrayOf(3),
            newAssetStore().resolve(image)!!.readBytes(),
        )
    }

    private suspend fun switchExternalBackground(
        repository: ThemeLibraryRepositoryImpl,
        themeId: String,
        assetId: String,
    ) {
        assertTrue(
            repository.update { current ->
                current.updateThemeOverrides(themeId) { overrides ->
                    overrides.copy(
                        detail = overrides.detail.copy(
                            light = overrides.detail.light.copy(
                                background = ThemeBackground.image(ref(assetId)),
                            ),
                        ),
                    )
                }
            }.isSuccess,
        )
    }

    private fun oneShotIndexGate(): Gate {
        val entered = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val armed = AtomicBoolean(true)
        fs.moveGate = { target ->
            if (target.name == THEME_LIBRARY_FILE_NAME && armed.compareAndSet(true, false)) {
                entered.complete(Unit)
                check(release.await(5, TimeUnit.SECONDS))
            }
        }
        return Gate(entered, release)
    }

    private fun newStorage(): ThemeLibraryStorage = ThemeLibraryStorage(
        rootDir = indexDir,
        moshi = createThemeMoshi(),
        legacySource = legacy,
        fs = fs,
        newThemeId = { "created" },
        installedAt = { 2000L },
    )

    private fun newAssetStore(
        newAssetId: () -> String = { "theme_${UUID.randomUUID()}" },
    ): ThemeAssetStore = ThemeAssetStore(
        assetsDir = assetsDir,
        draftsDir = draftsDir,
        fs = fs,
        newAssetId = newAssetId,
    )

    private fun newRepository(
        dispatcher: CoroutineDispatcher,
    ): ThemeLibraryRepositoryImpl = newRepository(newAssetStore(), dispatcher)

    private fun newRepository(
        store: ThemeAssetStore,
        dispatcher: CoroutineDispatcher,
    ): ThemeLibraryRepositoryImpl = ThemeLibraryRepositoryImpl(
        storage = newStorage(),
        assets = store,
        scope = testScope(dispatcher),
        ioDispatcher = dispatcher,
    )

    private fun newFacade(repository: ThemeLibraryRepositoryImpl): ThemeConfigurationRepositoryImpl =
        ThemeConfigurationRepositoryImpl(
            libraryRepository = repository,
            scope = testScope(Dispatchers.Unconfined),
            newThemeId = { "created" },
            installedAt = { 2000L },
        )

    private fun testScope(dispatcher: CoroutineDispatcher): CoroutineScope =
        CoroutineScope(dispatcher).also { scopes += it }

    private fun persistInitial(library: ThemeLibrary) {
        assertTrue(newStorage().persist(library).isSuccess)
    }

    private fun writeAsset(id: String, value: Int) {
        File(assetsDir, "$id.webp").writeBytes(byteArrayOf(value.toByte()))
    }

    private fun assetFile(id: String): File = File(assetsDir, "$id.webp")

    private fun ref(id: String): ThemeImageReference = ThemeImageReference(id)

    private fun custom(argb: String): ThemeColorReference =
        ThemeColorReference(ThemeColorType.CUSTOM_ARGB, argb)

    private fun ThemeConfiguration.recolor(color: ThemeColorReference): ThemeConfiguration =
        copy(
            conversationDetail = conversationDetail.copy(
                light = conversationDetail.light.copy(sentBubbleColor = color),
            ),
        )

    private fun ThemeConfiguration.withLightBackground(
        image: ThemeImageReference,
    ): ThemeConfiguration = copy(
        conversationDetail = conversationDetail.copy(
            light = conversationDetail.light.copy(backgroundImage = image),
        ),
    )

    private fun detailTheme(
        id: String,
        installedAt: Long = 1000L,
        revision: Long = 0L,
        lightColor: ThemeColorReference? = null,
        lightBg: String? = null,
        overrides: ThemeOverrides = ThemeOverrides(),
    ): InstalledTheme = InstalledTheme(
        id = id,
        displayName = id,
        originalDisplayName = id,
        source = ThemeSource.CREATED,
        installedAt = installedAt,
        revision = revision,
        original = ThemeVisuals(
            globalBackground = ThemeBackgrounds.none(),
            list = ConversationListVisuals(backgrounds = ThemeBackgrounds.none()),
            detail = ConversationDetailVisuals(
                light = ConversationDetailColors(sentBubbleColor = lightColor),
                dark = ConversationDetailColors(),
                backgrounds = ThemeBackgrounds(
                    light = lightBg?.let { ThemeBackground.image(ref(it)) } ?: ThemeBackground.none(),
                    dark = ThemeBackground.none(),
                ),
            ),
        ),
        overrides = overrides,
    )

    private fun libraryOf(
        vararg themes: InstalledTheme,
        active: String = BUILTIN_THEME_ID,
        reading: ReadingPreferences = ReadingPreferences(),
    ): ThemeLibrary = ThemeLibrary(
        activeThemeId = active,
        readingPreferences = reading,
        installedThemes = listOf(InstalledTheme.builtin()) + themes,
    ).normalized()

    private class FakeLegacySource : ThemeLegacySource {
        var json: String? = null
        override fun readLegacyConfigurationJson(): String? = json
        override fun readLegacyTextScale(): Float? = null
        override fun clearLegacyConfiguration() { json = null }
        override fun clearLegacyTextScale() = Unit
    }

    private class Gate(
        val entered: CompletableDeferred<Unit>,
        val release: CountDownLatch,
    )

    private class TestFileSystem : ThemeFileSystem {
        private val delegate = DefaultThemeFileSystem
        @Volatile var moveGate: ((File) -> Unit)? = null
        @Volatile var publishGate: ((File) -> Unit)? = null
        @Volatile var postPublishGate: ((File) -> Unit)? = null
        @Volatile var readGate: (() -> Unit)? = null
        @Volatile var listGate: ((File) -> Unit)? = null
        @Volatile var lateCollision: Boolean = false

        override fun ensureDirectory(directory: File): Boolean = delegate.ensureDirectory(directory)
        override fun exists(file: File): Boolean = delegate.exists(file)
        override fun readBytes(file: File): ByteArray {
            readGate?.invoke()
            return delegate.readBytes(file)
        }
        override fun writeBytes(file: File, bytes: ByteArray) = delegate.writeBytes(file, bytes)
        override fun copyFile(source: File, target: File) = delegate.copyFile(source, target)
        override fun moveAtomically(source: File, target: File) {
            moveGate?.invoke(target)
            delegate.moveAtomically(source, target)
        }
        override fun publishNoReplace(source: File, target: File) {
            publishGate?.invoke(target)
            if (lateCollision) {
                target.writeBytes(byteArrayOf(19))
            }
            delegate.publishNoReplace(source, target)
            postPublishGate?.invoke(target)
        }
        override fun delete(file: File): Boolean = delegate.delete(file)
        override fun listFiles(directory: File): List<File> {
            listGate?.invoke(directory)
            return delegate.listFiles(directory)
        }
    }

    private companion object {
        private const val THEME_LIBRARY_FILE_NAME = "library.json"
        private val GREEN = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF00AA00")
        private val BLUE = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF0000BB")
        private val RED = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FFCC0000")
    }
}
