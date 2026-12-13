package vip.mystery0.pixel.text.data.theme

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import vip.mystery0.pixel.text.data.backup.BackupArchiveCore
import vip.mystery0.pixel.text.data.backup.BackupEntry
import vip.mystery0.pixel.text.data.backup.BackupFailure
import vip.mystery0.pixel.text.data.backup.BackupFailureReason
import vip.mystery0.pixel.text.data.backup.BackupManifest
import vip.mystery0.pixel.text.data.backup.BackupSettings
import vip.mystery0.pixel.text.data.backup.BackupSettingsFlow
import vip.mystery0.pixel.text.data.backup.BackupThemeLibraryCodec
import vip.mystery0.pixel.text.data.backup.MAX_BACKUP_ENTRIES_V1
import vip.mystery0.pixel.text.data.backup.MAX_BACKUP_ENTRIES_V2
import vip.mystery0.pixel.text.data.backup.MAX_BACKUP_SETTINGS_BYTES_V1
import vip.mystery0.pixel.text.data.backup.MAX_BACKUP_SETTINGS_BYTES_V2
import vip.mystery0.pixel.text.data.backup.MAX_BACKUP_THEME_IMAGE_BYTES
import vip.mystery0.pixel.text.data.backup.ThemeBackupImageValidator
import vip.mystery0.pixel.text.data.backup.backupEntryLimitFor
import vip.mystery0.pixel.text.data.backup.backupSettingsLimitFor
import vip.mystery0.pixel.text.data.repository.ThemeConfigurationRepositoryImpl
import vip.mystery0.pixel.text.data.repository.ThemeLibraryRepositoryImpl
import vip.mystery0.pixel.text.data.theme.THEME_LIBRARY_FILE_NAME
import vip.mystery0.pixel.text.domain.backup.BackupSection
import vip.mystery0.pixel.text.domain.backup.BackupThemeRestoreMode
import vip.mystery0.pixel.text.domain.theme.BUILTIN_THEME_ID
import vip.mystery0.pixel.text.domain.theme.ConversationDetailAppearanceOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailColors
import vip.mystery0.pixel.text.domain.theme.ConversationDetailOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailVisuals
import vip.mystery0.pixel.text.domain.theme.ConversationListAppearance
import vip.mystery0.pixel.text.domain.theme.ConversationListAppearanceOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationListOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationListVisuals
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundOverrides
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorSelection
import vip.mystery0.pixel.text.domain.theme.ThemeColorSource
import vip.mystery0.pixel.text.domain.theme.ThemeColorSourceKind
import vip.mystery0.pixel.text.domain.theme.ThemeColorType
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationSaveResult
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

class ThemeBackupTest {

    @get:Rule
    val temporary = TemporaryFolder()

    private lateinit var sourceIndex: File
    private lateinit var sourceAssets: File
    private lateinit var sourceDrafts: File
    private lateinit var targetIndex: File
    private lateinit var targetAssets: File
    private lateinit var targetDrafts: File
    private val scopes = mutableListOf<CoroutineScope>()
    private val core = BackupArchiveCore()
    private val validator = ThemeBackupImageValidator { file ->
        val bytes = file.readBytes()
        bytes.size >= 4 && bytes[0] == 'I'.code.toByte() &&
            bytes[1] == 'M'.code.toByte() && bytes[2] == 'G'.code.toByte() &&
            bytes[3] == '1'.code.toByte()
    }

    @Before
    fun setUp() {
        sourceIndex = temporary.newFolder("source_library")
        sourceAssets = temporary.newFolder("source_assets")
        sourceDrafts = temporary.newFolder("source_drafts")
        targetIndex = temporary.newFolder("target_library")
        targetAssets = temporary.newFolder("target_assets")
        targetDrafts = temporary.newFolder("target_drafts")
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
        scopes.clear()
    }

    @Test
    fun fullBackupRestoresOriginalAndOverrides() = runBlocking {
        val sourceLibrary = richSourceLibrary()
        writeAssets(
            sourceAssets,
            sourceLibrary.referencedAssets().map { it.assetId },
        )
        File(sourceDrafts, "draft_private.webp").writeBytes(bytes("private"))
        persist(sourceIndex, sourceLibrary)
        val sourceRepository = repository(sourceIndex, sourceAssets, sourceDrafts)
        assertTrue(sourceRepository.ensureLoaded().isSuccess)
        File(sourceAssets, "stray.webp").writeBytes(bytes("stray"))

        val backupDir = temporary.newFolder("theme_backup")
        // 使用受控 ID 序列验证碰撞跳过：前 3 个依次撞备份 ID、本机 ID 和 builtin。
        val idQueue = ArrayDeque(listOf("theme_a", "theme_existing", BUILTIN_THEME_ID, "custom_1", "custom_2"))
        val payloads = BackupThemeLibraryCodec(
            newThemeId = { idQueue.removeFirst() },
            installedAt = { 9000L },
        )
        val flow = BackupSettingsFlow(payloads, validator)
        flow.exportFromRepository(
            directory = backupDir,
            repository = sourceRepository,
            preferences = testPortablePreferences(),
            includeNormal = true,
            includeSpam = false,
            includeArchived = true,
            resolve = assetResolver(sourceAssets),
        )
        val archive = temporary.newFile("full.ptbackup")
        packageDirectory(backupDir, archive, schemaVersion = 2, sections = listOf(BackupSection.SETTINGS))
        val preview = temporary.newFolder("full_preview")
        val manifest = core.inspect(archive, null, preview)
        assertEquals(2, manifest.schemaVersion)
        assertEquals(setOf(BackupSection.SETTINGS), manifest.sections.toSet())
        assertEquals(
            sourceLibrary.referencedAssets().size + 1,
            manifest.entries.size,
        )

        val targetLibrary = targetWithExistingTheme()
        persistTarget(targetLibrary)
        val targetRepository = repository(targetIndex, targetAssets, targetDrafts)
        assertTrue(targetRepository.ensureLoaded().isSuccess)
        val facade = ThemeConfigurationRepositoryImpl(
            libraryRepository = targetRepository,
            scope = sceneScope(),
            newThemeId = { "created_should_not_happen" },
            installedAt = { 999L },
        )
        val session = facade.captureEditSession().getOrThrow()
        val oldId = session.target.themeId
        assertArrayEquals(bytes("existing_bg"), File(targetAssets, "existing_bg.webp").readBytes())

        val validated = flow.prepareRestore(
            directory = preview,
            selectedSections = setOf(BackupSection.SETTINGS),
            manifest = manifest,
            verifyStaged = { core.verifyStaged(preview, manifest) },
        )!!
        assertEquals(BackupThemeRestoreMode.REPLACE_LIBRARY, validated.themeRestoreMode)
        flow.commitTheme(preview, validated, targetRepository)

        val restored = targetRepository.library.value
        assertEquals(ThemeModePreference.DARK, restored.appearanceMode)
        assertEquals(ReadingPreferences(showSimInfo = false, inputPlaceholder = "写点什么", textScale = 1.35f), restored.readingPreferences)
        assertEquals(1, restored.installedThemes.count { it.id == BUILTIN_THEME_ID })
        assertEquals(3, restored.installedThemes.size)
        assertEquals(listOf(BUILTIN_THEME_ID, "custom_1", "custom_2"), restored.installedThemes.map { it.id })
        assertNull(restored.findTheme("theme_existing"))
        assertNull(restored.findTheme("theme_a"))
        assertNull(restored.findTheme("theme_b"))
        val restoredActive = restored.activeTheme()
        assertEquals("custom_1", restoredActive.id)
        assertEquals("海边-我的", restoredActive.displayName)
        assertEquals("海边", restoredActive.originalDisplayName)
        assertEquals(ThemePublicInfo(author = "作者", description = "简介", source = "来源"), restoredActive.publicInfo)
        assertEquals(ThemeSource.IMPORTED, restoredActive.source)
        assertEquals(3000L, restoredActive.installedAt)
        assertEquals(7L, restoredActive.revision)
        assertEquals(
            ThemeColorSource(
                kind = ThemeColorSourceKind.FIXED_SEED,
                paletteVersion = 2,
                useSameSeed = false,
                lightSeedColor = 0xFF112233.toInt(),
                darkSeedColor = 0xFF445566.toInt(),
            ),
            restoredActive.effectiveVisuals().colorSource,
        )
        val restoredVisuals = restoredActive.effectiveVisuals()
        // 验证原版与个人层各槽位完整保留，且隐藏槽与共用图独立可辨。
        assertTrue(restoredActive.original.globalBackground.useSameBackgroundImage)
        assertEquals(ThemeMode.LIGHT, restoredActive.original.globalBackground.sharedBackgroundImageMode)
        assertEquals(ThemeBackgroundKind.IMAGE, restoredActive.original.globalBackground.light.kind)
        assertEquals(ThemeBackgroundKind.IMAGE, restoredActive.original.globalBackground.dark.kind)
        assertEquals(ThemeBackground.none(), restoredActive.overrides.globalBackground.light)
        assertNull(restoredActive.overrides.globalBackground.dark)
        assertEquals(ThemeBackgroundKind.NONE, restoredVisuals.globalBackground.light.kind)
        assertEquals(ThemeBackgroundKind.IMAGE, restoredVisuals.globalBackground.dark.kind)
        assertEquals(
            restoredActive.original.globalBackground.dark.image,
            restoredVisuals.globalBackground.dark.image,
        )

        assertFalse(restoredActive.original.list.backgrounds.useSameBackgroundImage)
        assertEquals(ThemeBackgroundKind.IMAGE, restoredActive.original.list.backgrounds.light.kind)
        assertEquals(ThemeBackground.none(), restoredActive.original.list.backgrounds.dark)
        assertEquals(ThemeBackgroundKind.IMAGE, restoredActive.overrides.list.light.background?.kind)
        assertNull(restoredActive.overrides.list.dark.background)
        assertEquals(custom("#FF010203"), restoredActive.original.list.light.rowBackgroundColor)
        assertEquals(custom("#FF020304"), restoredActive.original.list.dark.rowBackgroundColor)
        assertEquals(
            ThemeColorSelection.custom(custom("#FF334455")),
            restoredActive.overrides.list.light.senderColor,
        )
        assertNull(restoredActive.overrides.list.light.summaryColor)
        assertEquals(custom("#FF010203"), restoredVisuals.list.light.rowBackgroundColor)
        assertEquals(custom("#FF334455"), restoredVisuals.list.light.senderColor)
        assertEquals(custom("#FF020304"), restoredVisuals.list.dark.rowBackgroundColor)

        assertTrue(restoredActive.original.detail.backgrounds.useSameBackgroundImage)
        assertEquals(ThemeMode.LIGHT, restoredActive.original.detail.backgrounds.sharedBackgroundImageMode)
        assertTrue(restoredActive.original.detail.tintFromBackgroundImage)
        assertEquals(ThemeBackgroundKind.IMAGE, restoredActive.original.detail.backgrounds.light.kind)
        assertEquals(ThemeBackgroundKind.IMAGE, restoredActive.original.detail.backgrounds.dark.kind)
        assertEquals(ThemeBackgroundKind.IMAGE, restoredActive.overrides.detail.light.background?.kind)
        assertEquals(ThemeBackground.none(), restoredActive.overrides.detail.dark.background)
        assertEquals(custom("#FF111111"), restoredActive.original.detail.light.sentBubbleColor)
        assertEquals(role("primary"), restoredActive.original.detail.dark.receivedTextColor)
        assertEquals(ThemeColorSelection.inherit(), restoredActive.overrides.detail.light.sentBubbleColor)
        assertNull(restoredActive.overrides.detail.light.receivedTextColor)
        assertEquals(ThemeColorSelection.custom(role("on_primary")), restoredActive.overrides.detail.dark.sentTextColor)
        assertNull(restoredVisuals.detail.light.sentBubbleColor)
        assertEquals(role("primary"), restoredVisuals.detail.dark.receivedTextColor)
        assertEquals(role("on_primary"), restoredVisuals.detail.dark.sentTextColor)
        assertEquals(ThemeBackgroundKind.IMAGE, restoredVisuals.detail.backgrounds.light.kind)
        assertEquals(
            restoredActive.overrides.detail.light.background?.image,
            restoredVisuals.detail.backgrounds.light.image,
        )
        assertEquals(ThemeBackgroundKind.NONE, restoredVisuals.detail.backgrounds.dark.kind)
        assertTrue(restoredVisuals.detail.backgrounds.useSameBackgroundImage)
        assertEquals(ThemeMode.LIGHT, restoredVisuals.detail.backgrounds.sharedBackgroundImageMode)

        val restoredInactive = restored.findTheme("custom_2")!!
        assertEquals("备用", restoredInactive.displayName)
        assertEquals(ThemeSource.COPIED, restoredInactive.source)
        assertEquals(2000L, restoredInactive.installedAt)
        assertEquals(
            restoredActive.original.detail.backgrounds.light.image,
            restoredInactive.original.detail.backgrounds.light.image,
        )

        // 旧资源一对一映射，原字节完整；不同旧图不能合并成同一个新图。
        val oldRefs = sourceLibrary.referencedAssets()
        val newRefs = restored.referencedAssets()
        assertEquals(oldRefs.size, newRefs.size)
        assertTrue(oldRefs.map { it.assetId }.toSet().intersect(newRefs.map { it.assetId }.toSet()).isEmpty())
        val sourceBytesByOld = oldRefs.associate { it to File(sourceAssets, "${it.assetId}.webp").readBytes() }
        val oldToNew = mapAssetIds(sourceLibrary, restored)
        oldRefs.forEach { old ->
            val new = oldToNew.getValue(old.assetId)
            assertArrayEquals(sourceBytesByOld.getValue(old), File(targetAssets, "${new.assetId}.webp").readBytes())
        }
        assertFalse(File(preview, "theme/draft_private.webp").exists())
        assertFalse(File(preview, "theme/stray.webp").exists())

        // 打开中的旧编辑会话不能绑定新安装项；释放前旧图可读，释放后被回收。
        assertEquals(oldId, session.target.themeId)
        val saved = facade.saveForTarget(session.target, session.configuration) { session.configuration }
        assertTrue(saved is ThemeConfigurationSaveResult.TargetMissing)
        assertNull(restored.findTheme(oldId))
        assertArrayEquals(bytes("existing_bg"), File(targetAssets, "existing_bg.webp").readBytes())
        facade.releaseEditSession(session)
        assertFalse(File(targetAssets, "existing_bg.webp").exists())

        // 已提交结果在磁盘重开后仍可用。
        val reopened = repository(targetIndex, targetAssets, targetDrafts)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(restored, reopened.library.value)
        val reopenedActive = reopened.library.value.activeTheme()
        assertEquals(restored.activeThemeId, reopenedActive.id)
        assertEquals(restoredActive.effectiveVisuals(), reopenedActive.effectiveVisuals())
        oldRefs.forEach { old ->
            val new = oldToNew.getValue(old.assetId)
            assertArrayEquals(sourceBytesByOld.getValue(old), File(targetAssets, "${new.assetId}.webp").readBytes())
        }
    }

    @Test
    fun legacyBackupPreservesOtherInstalls() = runBlocking {
        val targetLibrary = targetWithExistingTheme().let { library ->
            library.copy(
                installedThemes = library.installedThemes.map {
                    if (it.id == "theme_existing") it.copy(displayName = "我的原主题") else it
                },
            ).normalized()
        }
        persistTarget(targetLibrary)
        val targetRepository = repository(targetIndex, targetAssets, targetDrafts)
        assertTrue(targetRepository.ensureLoaded().isSuccess)
        val beforeOther = targetLibrary.findTheme("theme_existing")!!
        val beforeAppearance = targetLibrary.appearanceMode

        val backupDir = temporary.newFolder("legacy_backup")
        // 独立旧版样本：显式手写偏好列表，不从当前生产白名单或辅助常量生成。
        val independentPreferences = """
            [
              {"key":"auto_download_mms","type":"boolean","value":"false"},
              {"key":"spam_detection_enabled","type":"boolean","value":"true"},
              {"key":"mute_spam_notifications_enabled","type":"boolean","value":"false"},
              {"key":"spam_isolation_enabled","type":"boolean","value":"false"},
              {"key":"show_spam_content_by_default","type":"boolean","value":"false"},
              {"key":"smart_card_enabled","type":"boolean","value":"true"},
              {"key":"verification_code_notification_action_enabled","type":"boolean","value":"true"},
              {"key":"hide_verification_code_on_lock_screen_enabled","type":"boolean","value":"true"},
              {"key":"show_verification_code_content_by_default","type":"boolean","value":"true"},
              {"key":"verification_code_auto_delete_enabled","type":"boolean","value":"false"},
              {"key":"unread_badge_enabled","type":"boolean","value":"true"},
              {"key":"auto_hide_bottom_bar_enabled","type":"boolean","value":"true"},
              {"key":"resource_auto_check_enabled","type":"boolean","value":"false"},
              {"key":"spam_auto_action","type":"string","value":"none"},
              {"key":"navigation_transition_style","type":"string","value":"default"},
              {"key":"verification_code_retention_days","type":"int","value":"7"},
              {"key":"message_time_display_format","type":"string","value":"humanized"},
              {"key":"right_swipe_action","type":"string","value":"toggle_read"},
              {"key":"left_swipe_action","type":"string","value":"archive"},
              {"key":"sms_notification_icon_id","type":"string","value":"double_bubble"},
              {"key":"resource_auto_check_interval_hours","type":"long","value":"24"},
              {"key":"notification_action_mark_read_label","type":"string","value":"标为已读"},
              {"key":"notification_action_mark_read_order","type":"int","value":"0"},
              {"key":"notification_action_copy_code_label","type":"string","value":"复制 {code}"},
              {"key":"notification_action_copy_code_order","type":"int","value":"1"},
              {"key":"notification_action_reply_label","type":"string","value":"回复"},
              {"key":"notification_action_reply_order","type":"int","value":"2"}
            ]
        """.trimIndent()
        val themeJson = """
            {
              "schemaVersion": 1,
              "conversationDetail": {
                "light": {
                  "sentBubbleColor": {"type":"CUSTOM_ARGB","value":"#ff123456"},
                  "backgroundImage": {"assetId":"bg_v1_l"}
                },
                "dark": {
                  "receivedTextColor": {"type":"MATERIAL_ROLE","value":"primary"},
                  "backgroundImage": {"assetId":"bg_v1_d"}
                },
                "useSameBackgroundImage": true,
                "sharedBackgroundImageMode": "LIGHT",
                "generateColorsFromBackgroundImage": true,
                "showSimInfo": false,
                "inputPlaceholder": "旧版输入",
                "textScale": 1.25
              }
            }
        """.trimIndent()
        val settingsJson = """{"preferences":$independentPreferences,"theme":$themeJson,"includeNormal":true,"includeSpam":false,"includeArchived":false}"""
        File(backupDir, "settings.json").writeText(settingsJson)
        File(backupDir, "theme").mkdirs()
        File(backupDir, "theme/bg_v1_l.webp").writeBytes(bytes("v1_light"))
        File(backupDir, "theme/bg_v1_d.webp").writeBytes(bytes("v1_dark"))
        val archive = temporary.newFile("legacy.ptbackup")
        packageDirectory(backupDir, archive, schemaVersion = 1, sections = listOf(BackupSection.SETTINGS))
        val preview = temporary.newFolder("legacy_preview")
        val manifest = core.inspect(archive, null, preview)
        assertEquals(1, manifest.schemaVersion)
        val payloads = codec()
        val flow = BackupSettingsFlow(payloads, validator)
        val validated = flow.prepareRestore(
            directory = preview,
            selectedSections = setOf(BackupSection.SETTINGS),
            manifest = manifest,
            verifyStaged = { core.verifyStaged(preview, manifest) },
        )!!
        assertEquals(BackupThemeRestoreMode.LEGACY_MIGRATE_THEME, validated.themeRestoreMode)
        flow.commitTheme(preview, validated, targetRepository)

        val restored = targetRepository.library.value
        assertEquals(beforeAppearance, restored.appearanceMode)
        assertEquals(beforeOther, restored.findTheme("theme_existing"))
        assertNotEquals("theme_existing", restored.activeThemeId)
        val migrated = restored.installedThemes.single { it.id != BUILTIN_THEME_ID && it.id != "theme_existing" }
        assertEquals("我的原主题", migrated.displayName)
        assertEquals(ThemeSource.MIGRATED, migrated.source)
        assertEquals(0L, migrated.revision)
        assertFalse(migrated.hasVisualOverrides)
        assertEquals(restored.activeThemeId, migrated.id)
        assertEquals(1.25f, restored.readingPreferences.textScale)
        assertEquals("旧版输入", restored.readingPreferences.inputPlaceholder)
        assertFalse(restored.readingPreferences.showSimInfo)
        val visuals = migrated.effectiveVisuals()
        assertEquals(custom("#FF123456"), visuals.detail.light.sentBubbleColor)
        assertEquals(role("primary"), visuals.detail.dark.receivedTextColor)
        assertTrue(visuals.detail.backgrounds.useSameBackgroundImage)
        assertTrue(visuals.detail.tintFromBackgroundImage)
        val oldLight = "bg_v1_l"
        val oldDark = "bg_v1_d"
        val newLight = visuals.detail.backgrounds.light.image!!.assetId
        val newDark = visuals.detail.backgrounds.dark.image!!.assetId
        assertNotEquals(oldLight, newLight)
        assertNotEquals(oldDark, newDark)
        assertNotEquals(newLight, newDark)
        assertArrayEquals(bytes("v1_light"), File(targetAssets, "$newLight.webp").readBytes())
        assertArrayEquals(bytes("v1_dark"), File(targetAssets, "$newDark.webp").readBytes())
        assertArrayEquals(bytes("existing_bg"), File(targetAssets, "existing_bg.webp").readBytes())

        val reopened = repository(targetIndex, targetAssets, targetDrafts)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(restored, reopened.library.value)
    }

    @Test
    fun legacyReadingOnlySwitchesToBuiltinAndKeepsOtherThemes() = runBlocking {
        val targetLibrary = targetWithExistingTheme()
        persistTarget(targetLibrary)
        val targetRepository = repository(targetIndex, targetAssets, targetDrafts)
        assertTrue(targetRepository.ensureLoaded().isSuccess)
        val backupDir = temporary.newFolder("legacy_reading")
        val themeJson = """
            {
              "schemaVersion": 1,
              "conversationDetail": {
                "showSimInfo": false,
                "inputPlaceholder": "回复短信",
                "textScale": 1.4
              }
            }
        """.trimIndent()
        File(backupDir, "settings.json").writeText(legacySettingsJson(themeJson))
        val archive = temporary.newFile("legacy_reading.ptbackup")
        packageDirectory(backupDir, archive, schemaVersion = 1, sections = listOf(BackupSection.SETTINGS))
        val preview = temporary.newFolder("legacy_reading_preview")
        core.inspect(archive, null, preview)
        val payloads = codec()
        val validated = payloads.validate(preview, 1, backupSettingsLimitFor(1), validator)
        assertEquals(BackupThemeRestoreMode.LEGACY_READING_ONLY, validated.themeRestoreMode)
        assertTrue(payloads.restoreLegacy(preview, validated, targetRepository, validator).isSuccess)

        val restored = targetRepository.library.value
        assertEquals(BUILTIN_THEME_ID, restored.activeThemeId)
        assertEquals(2, restored.installedThemes.size)
        assertEquals(targetLibrary.findTheme("theme_existing"), restored.findTheme("theme_existing"))
        assertEquals(ReadingPreferences(false, "回复短信", 1.4f), restored.readingPreferences)
        assertEquals(ThemeModePreference.LIGHT, restored.appearanceMode)
        assertArrayEquals(bytes("existing_bg"), File(targetAssets, "existing_bg.webp").readBytes())
        val reopened = repository(targetIndex, targetAssets, targetDrafts)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(restored, reopened.library.value)
    }

    @Test
    fun legacyColorOnlyCountsAsVisualTheme() = runBlocking {
        val targetLibrary = targetWithExistingTheme()
        persistTarget(targetLibrary)
        val targetRepository = repository(targetIndex, targetAssets, targetDrafts)
        assertTrue(targetRepository.ensureLoaded().isSuccess)
        val backupDir = temporary.newFolder("legacy_color")
        val themeJson = """
            {
              "schemaVersion": 1,
              "conversationDetail": {
                "light": {"sentBubbleColor": {"type":"CUSTOM_ARGB","value":"#FF112233"}}
              }
            }
        """.trimIndent()
        File(backupDir, "settings.json").writeText(legacySettingsJson(themeJson))
        val archive = temporary.newFile("legacy_color.ptbackup")
        packageDirectory(backupDir, archive, schemaVersion = 1, sections = listOf(BackupSection.SETTINGS))
        val preview = temporary.newFolder("legacy_color_preview")
        core.inspect(archive, null, preview)
        val payloads = codec()
        val validated = payloads.validate(preview, 1, backupSettingsLimitFor(1), validator)
        assertEquals(BackupThemeRestoreMode.LEGACY_MIGRATE_THEME, validated.themeRestoreMode)
        assertTrue(payloads.restoreLegacy(preview, validated, targetRepository, validator).isSuccess)
        val restored = targetRepository.library.value
        val migrated = restored.installedThemes.single { it.source == ThemeSource.MIGRATED }
        assertEquals(
            custom("#FF112233"),
            migrated.effectiveVisuals().detail.light.sentBubbleColor,
        )
        assertEquals(restored.activeThemeId, migrated.id)
        assertEquals(targetLibrary.findTheme("theme_existing"), restored.findTheme("theme_existing"))
    }

    @Test
    fun backupWithoutSettingsDoesNotReadThemeLibrary() = runBlocking {
        val backupDir = temporary.newFolder("no_settings")
        File(backupDir, "databases").mkdirs()
        File(backupDir, "databases/message_mirror.db").writeBytes(bytes("db"))
        val archive = temporary.newFile("no_settings.ptbackup")
        packageDirectory(
            backupDir,
            archive,
            schemaVersion = 1,
            sections = listOf(BackupSection.SMS),
        )
        val preview = temporary.newFolder("no_settings_preview")
        val manifest = core.inspect(archive, null, preview)
        assertEquals(1, manifest.schemaVersion)
        assertFalse(File(preview, "settings.json").exists())
        assertFalse(File(preview, "theme").exists())

        val settingsArchive = temporary.newFile("no_settings_with_settings.ptbackup")
        val withoutSettingsManifest = rebuildManifest(
            backupDir,
            schemaVersion = 1,
            sections = listOf(BackupSection.SMS),
        )
        File(backupDir, "settings.json").writeText("{}")
        zipDirectory(backupDir, settingsArchive, withoutSettingsManifest, extraEntries = listOf("settings.json"))
        val error = assertFailure { core.inspect(settingsArchive, null, temporary.newFolder("reject")) }
        assertEquals(BackupFailureReason.ENTRIES_MISMATCH, error.reason)

        val themeArchive = temporary.newFile("no_settings_with_theme.ptbackup")
        File(backupDir, "theme").mkdirs()
        File(backupDir, "theme/unreferenced.webp").writeBytes(bytes("theme"))
        zipDirectory(
            backupDir,
            themeArchive,
            withoutSettingsManifest,
            extraEntries = listOf("theme/unreferenced.webp"),
        )
        val themeError = assertFailure { core.inspect(themeArchive, null, temporary.newFolder("reject_theme")) }
        assertEquals(BackupFailureReason.ENTRIES_MISMATCH, themeError.reason)

        // 清单与实际条目完全一致地列出 settings.json 或 theme/*.webp，但 sections 缺少 SETTINGS 时仍必须拒绝。
        val consistentSettingsDir = temporary.newFolder("consistent_missing_settings_section")
        File(consistentSettingsDir, "databases").mkdirs()
        File(consistentSettingsDir, "databases/message_mirror.db").writeBytes(bytes("db"))
        File(consistentSettingsDir, "settings.json").writeText("{}")
        val consistentSettingsArchive = temporary.newFile("no_settings_consistent_settings.ptbackup")
        zipDirectory(
            consistentSettingsDir,
            consistentSettingsArchive,
            rebuildManifest(
                consistentSettingsDir,
                schemaVersion = 2,
                sections = listOf(BackupSection.SMS),
            ),
        )
        val consistentSettingsError = assertFailure {
            core.inspect(consistentSettingsArchive, null, temporary.newFolder("reject_consistent_settings"))
        }
        assertEquals(BackupFailureReason.ENTRIES_MISMATCH, consistentSettingsError.reason)

        val consistentThemeDir = temporary.newFolder("consistent_missing_settings_theme")
        File(consistentThemeDir, "databases").mkdirs()
        File(consistentThemeDir, "databases/message_mirror.db").writeBytes(bytes("db"))
        File(consistentThemeDir, "theme").mkdirs()
        File(consistentThemeDir, "theme/unreferenced.webp").writeBytes(bytes("theme"))
        val consistentThemeArchive = temporary.newFile("no_settings_consistent_theme.ptbackup")
        zipDirectory(
            consistentThemeDir,
            consistentThemeArchive,
            rebuildManifest(
                consistentThemeDir,
                schemaVersion = 2,
                sections = listOf(BackupSection.SMS),
            ),
        )
        val consistentThemeError = assertFailure {
            core.inspect(consistentThemeArchive, null, temporary.newFolder("reject_consistent_theme"))
        }
        assertEquals(BackupFailureReason.ENTRIES_MISMATCH, consistentThemeError.reason)

        // 混合 RULES + SETTINGS 备份（含按容器契约的 databases/spam.db 合成条目；JVM 仅校验容器与设置流程，不测 SQLite）：
        // 先在共用入口完整选中 RULES + SETTINGS 时可见有效设置，再仅选 RULES 跳过设置校验且不触发 verifyStaged。
        val selectedLibrary = ThemeLibrary(
            activeThemeId = "theme_selected",
            installedThemes = listOf(
                InstalledTheme.builtin(),
                InstalledTheme(
                    id = "theme_selected",
                    displayName = "混合",
                    originalDisplayName = "混合",
                    installedAt = 3000L,
                ),
            ),
        ).normalized()
        val mixedSourceIndex = temporary.newFolder("mixed_source_index")
        val mixedSourceAssets = temporary.newFolder("mixed_source_assets")
        val mixedSourceDrafts = temporary.newFolder("mixed_source_drafts")
        persist(mixedSourceIndex, selectedLibrary)
        val mixedSourceRepo = repository(mixedSourceIndex, mixedSourceAssets, mixedSourceDrafts)
        assertTrue(mixedSourceRepo.ensureLoaded().isSuccess)

        val mixedDir = temporary.newFolder("mixed_rules_settings")
        File(mixedDir, "databases").mkdirs()
        File(mixedDir, "databases/spam.db").writeBytes(bytes("spam_db"))
        val mixedCodec = codec()
        val flow = BackupSettingsFlow(mixedCodec, validator)
        assertTrue(
            flow.exportIfSelected(
                directory = mixedDir,
                selectedSections = setOf(BackupSection.RULES, BackupSection.SETTINGS),
                repository = mixedSourceRepo,
                preferences = { testPortablePreferences() },
                includeNormal = { true },
                includeSpam = { false },
                includeArchived = { false },
                resolve = { null },
            ),
        )
        val mixedArchive = temporary.newFile("mixed_rules_settings.ptbackup")
        packageDirectory(
            mixedDir,
            mixedArchive,
            schemaVersion = 2,
            sections = listOf(BackupSection.RULES, BackupSection.SETTINGS),
        )
        val mixedPreview = temporary.newFolder("mixed_preview")
        val mixedManifest = core.inspect(mixedArchive, null, mixedPreview)
        assertTrue(File(mixedPreview, "databases/spam.db").isFile)
        assertTrue(File(mixedPreview, "settings.json").isFile)

        var fullVerifyCalls = 0
        val fullValidated = flow.prepareRestore(
            directory = mixedPreview,
            selectedSections = setOf(BackupSection.RULES, BackupSection.SETTINGS),
            manifest = mixedManifest,
            verifyStaged = {
                fullVerifyCalls++
                core.verifyStaged(mixedPreview, mixedManifest)
            },
        )
        assertEquals(1, fullVerifyCalls)
        assertNotNull(fullValidated)
        assertEquals(BackupThemeRestoreMode.REPLACE_LIBRARY, fullValidated!!.themeRestoreMode)
        assertEquals("theme_selected", fullValidated.settings.themeLibrary?.activeThemeId)

        var skippedVerifyCalls = 0
        val skippedValidated = flow.prepareRestore(
            directory = mixedPreview,
            selectedSections = setOf(BackupSection.RULES),
            manifest = mixedManifest,
            verifyStaged = {
                skippedVerifyCalls++
                fail("settings verify should not run when settings are not selected")
            },
        )
        assertEquals(0, skippedVerifyCalls)
        assertNull(skippedValidated)

        // 未选 SETTINGS 导出：向共用入口传入未加载且索引损坏的库，验证直接返回 false 且不触发 ensureLoaded()/写盘。
        val corruptIndex = temporary.newFolder("corrupt_target")
        File(corruptIndex, THEME_LIBRARY_FILE_NAME).writeText("{truncated")
        val corruptBytes = File(corruptIndex, THEME_LIBRARY_FILE_NAME).readBytes()
        val failingRepository = repository(corruptIndex, targetAssets, targetDrafts)
        val noSettingsExportDir = temporary.newFolder("no_settings_export_dir")
        assertFalse(
            flow.exportIfSelected(
                directory = noSettingsExportDir,
                selectedSections = setOf(BackupSection.RULES),
                repository = failingRepository,
                preferences = { error("preferences should not be read when settings are not selected") },
                includeNormal = { error("filters should not be read when settings are not selected") },
                includeSpam = { false },
                includeArchived = { false },
                resolve = { error("assets should not be resolved when settings are not selected") },
            ),
        )
        assertFalse(File(noSettingsExportDir, "settings.json").exists())
        assertFalse(File(noSettingsExportDir, "theme").exists())
        assertTrue(failingRepository.loadState.value is ThemeLibraryLoadState.Loading)
        assertArrayEquals(corruptBytes, File(corruptIndex, THEME_LIBRARY_FILE_NAME).readBytes())
    }

    @Test
    fun invalidPackagesRejectWholeRestoreWithoutTouchingLibrary() = runBlocking {
        val sourceLibrary = richSourceLibrary()
        writeAssets(sourceAssets, sourceLibrary.referencedAssets().map { it.assetId })
        persist(sourceIndex, sourceLibrary)
        val sourceRepository = repository(sourceIndex, sourceAssets, sourceDrafts)
        assertTrue(sourceRepository.ensureLoaded().isSuccess)
        val validDir = temporary.newFolder("invalid_source")
        val payloads = codec()
        payloads.exportAssets(validDir, sourceLibrary, assetResolver(sourceAssets))
        payloads.writeSettings(
            validDir,
            BackupSettings(
                version = 2,
                preferences = testPortablePreferences(),
                themeLibrary = sourceLibrary,
            ),
        )
        val targetLibrary = targetWithExistingTheme()
        persistTarget(targetLibrary)
        val targetRepository = repository(targetIndex, targetAssets, targetDrafts)
        assertTrue(targetRepository.ensureLoaded().isSuccess)
        val beforeLibrary = targetRepository.library.value
        val beforeIndex = File(targetIndex, THEME_LIBRARY_FILE_NAME).readBytes()
        val beforeAssets = assetSnapshot(targetAssets)

        val flow = BackupSettingsFlow(payloads, validator)

        fun assertRejected(
            expected: BackupFailureReason,
            build: (File) -> File,
        ) = runBlocking {
            val dir = temporary.newFolder("case_${UUID.randomUUID()}")
            validDir.copyRecursively(dir, overwrite = true)
            val archive = build(dir)
            val preview = temporary.newFolder("preview_${UUID.randomUUID()}")
            val error = assertFailure {
                val manifest = core.inspect(archive, null, preview)
                val validated = flow.prepareRestore(
                    directory = preview,
                    selectedSections = setOf(BackupSection.SETTINGS),
                    manifest = manifest,
                    verifyStaged = { core.verifyStaged(preview, manifest) },
                )
                flow.commitTheme(preview, requireNotNull(validated), targetRepository)
            }
            assertEquals(expected, error.reason)
            assertEquals(beforeLibrary, targetRepository.library.value)
            assertArrayEquals(beforeIndex, File(targetIndex, THEME_LIBRARY_FILE_NAME).readBytes())
            assertEquals(beforeAssets, assetSnapshot(targetAssets))
        }

        assertRejected(BackupFailureReason.INTEGRITY_FAILED) { dir ->
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            val image = File(dir, "theme/detail_author_light.webp")
            val bytes = image.readBytes()
            bytes[0] = (bytes[0].toInt() xor 1).toByte()
            image.writeBytes(bytes)
            zipDirectory(dir, temporary.newFile("wrong_sha.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.INTEGRITY_FAILED) { dir ->
            val baseManifest = rebuildManifest(dir, schemaVersion = 2)
            val wrongSizeEntries = baseManifest.entries.map { entry ->
                if (entry.name == "theme/detail_author_light.webp") {
                    entry.copy(size = entry.size - 1L)
                } else {
                    entry
                }
            }
            zipDirectory(
                dir,
                temporary.newFile("wrong_size.ptbackup"),
                baseManifest.copy(entries = wrongSizeEntries),
            )
        }
        assertRejected(BackupFailureReason.THEME_REFERENCE_MISMATCH) { dir ->
            File(dir, "theme/unreferenced.webp").writeBytes(bytes("extra"))
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("extra_image.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.THEME_REFERENCE_MISMATCH) { dir ->
            assertTrue(File(dir, "theme/detail_user.webp").delete())
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("missing_image.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.DISALLOWED_FILE) { dir ->
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            val badFile = File(dir, "theme/sub/bad.webp")
            badFile.parentFile!!.mkdirs()
            badFile.writeBytes(bytes("bad"))
            val badEntry = BackupEntry(
                name = "theme/sub/bad.webp",
                size = badFile.length(),
                sha256 = "0".repeat(64),
            )
            zipDirectory(
                dir,
                temporary.newFile("bad_path.ptbackup"),
                manifest.copy(entries = manifest.entries + badEntry),
            )
        }
        assertRejected(BackupFailureReason.UNSUPPORTED_FORMAT) { dir ->
            val manifest = rebuildManifest(dir, schemaVersion = 2).copy(schemaVersion = 3)
            zipDirectory(dir, temporary.newFile("unknown_version.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.SETTINGS_INVALID) { dir ->
            val settings = File(dir, "settings.json").readText()
                .replace(Regex("\"themeLibrary\"\\s*:"), "\"removedThemeLibrary\":")
            File(dir, "settings.json").writeText(settings)
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("missing_library.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.THEME_LIBRARY_INVALID) { dir ->
            File(dir, "settings.json").writeText(
                File(dir, "settings.json").readText().replace(
                    "\"assetId\":\"detail_user\"",
                    "\"assetId\":\"../escape\"",
                ),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("bad_ref.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.THEME_LIBRARY_INVALID) { dir ->
            val current = File(dir, "settings.json").readText()
            File(dir, "settings.json").writeText(
                current.replace("\"activeThemeId\":\"theme_a\"", "\"activeThemeId\":\"missing\""),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("lost_active.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.THEME_LIBRARY_UNSUPPORTED) { dir ->
            File(dir, "settings.json").writeText(
                File(dir, "settings.json").readText().replace("\"schemaVersion\":1", "\"schemaVersion\":99"),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("library_version.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.THEME_IMAGE_INVALID) { dir ->
            File(dir, "theme/detail_user.webp").writeBytes(byteArrayOf(0, 1, 2, 3))
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("bad_image.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.THEME_LIBRARY_INVALID) { dir ->
            val current = File(dir, "settings.json").readText()
            File(dir, "settings.json").writeText(
                current.replace("\"id\":\"theme_b\"", "\"id\":\"theme_a\""),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("duplicate_theme.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.THEME_LIBRARY_INVALID) { dir ->
            val current = File(dir, "settings.json").readText()
            File(dir, "settings.json").writeText(
                current.replace("\"displayName\":\"Pixel Text 默认\"", "\"displayName\":\"伪造内置\""),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("forged_builtin.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.THEME_LIBRARY_INVALID) { dir ->
            val current = File(dir, "settings.json").readText()
            File(dir, "settings.json").writeText(
                current.replace("\"assetId\":\"detail_user\"", "\"assetId\":\"draft:pending\""),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("draft_placeholder.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.SETTINGS_VERSION_MISMATCH) { dir ->
            val manifest = rebuildManifest(dir, schemaVersion = 1)
            zipDirectory(dir, temporary.newFile("mixed_settings.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.THEME_LIBRARY_INVALID) { dir ->
            val current = File(dir, "settings.json").readText()
            assertTrue(current.contains("\"sentBubbleColor\":{\"type\":\"CUSTOM_ARGB\",\"value\":\"#FF111111\"}"))
            File(dir, "settings.json").writeText(
                current.replace(
                    "\"sentBubbleColor\":{\"type\":\"CUSTOM_ARGB\",\"value\":\"#FF111111\"}",
                    "\"sentBubbleColor\":123",
                ),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("v2_color_number.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.THEME_LIBRARY_INVALID) { dir ->
            val current = File(dir, "settings.json").readText()
            File(dir, "settings.json").writeText(
                current.replace(
                    "\"sentBubbleColor\":{\"type\":\"CUSTOM_ARGB\",\"value\":\"#FF111111\"}",
                    "\"sentBubbleColor\":{}",
                ),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("v2_color_empty.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.THEME_LIBRARY_INVALID) { dir ->
            val current = File(dir, "settings.json").readText()
            assertTrue(current.contains("\"kind\":\"NONE\""))
            File(dir, "settings.json").writeText(
                current.replaceFirst("\"kind\":\"NONE\"", "\"kind\":\"NONE\",\"image\":\"bad\""),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("v2_none_image.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.THEME_LIBRARY_INVALID) { dir ->
            val current = File(dir, "settings.json").readText()
            assertTrue(current.contains("\"sentBubbleColor\":{\"kind\":\"INHERIT\"}"))
            File(dir, "settings.json").writeText(
                current.replaceFirst(
                    "\"sentBubbleColor\":{\"kind\":\"INHERIT\"}",
                    "\"sentBubbleColor\":{\"kind\":\"INHERIT\",\"reference\":\"bad\"}",
                ),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("v2_inherit_bad_ref.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.THEME_LIBRARY_INVALID) { dir ->
            val current = File(dir, "settings.json").readText()
            File(dir, "settings.json").writeText(
                current.replaceFirst(
                    "\"sentBubbleColor\":{\"kind\":\"INHERIT\"}",
                    "\"sentBubbleColor\":{}",
                ),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("v2_override_color_empty.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.THEME_LIBRARY_INVALID) { dir ->
            val current = File(dir, "settings.json").readText()
            assertTrue(current.contains("\"background\":{\"kind\":\"IMAGE\",\"image\":{\"assetId\":\"detail_user\"}}"))
            File(dir, "settings.json").writeText(
                current.replaceFirst(
                    "\"background\":{\"kind\":\"IMAGE\",\"image\":{\"assetId\":\"detail_user\"}}",
                    "\"background\":{}",
                ),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("v2_override_bg_empty.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.THEME_LIBRARY_INVALID) { dir ->
            val current = File(dir, "settings.json").readText()
            val marker = "\"id\":\"theme_a\""
            val idx = current.indexOf(marker)
            val origStart = current.indexOf("\"original\":{", idx)
            val overStart = current.indexOf(",\"overrides\":", origStart)
            File(dir, "settings.json").writeText(
                current.take(origStart) + "\"original\":{}" + current.substring(overStart),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("v2_empty_original.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.THEME_LIBRARY_INVALID) { dir ->
            val current = File(dir, "settings.json").readText()
            val idx = current.indexOf("\"id\":\"theme_a\"")
            val detailIdx = current.indexOf("\"detail\":{", idx)
            File(dir, "settings.json").writeText(
                current.replaceRange(detailIdx, detailIdx + "\"detail\":".length, "\"removedDetail\":"),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("v2_missing_detail.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.THEME_LIBRARY_INVALID) { dir ->
            val current = File(dir, "settings.json").readText()
            File(dir, "settings.json").writeText(
                current.replaceFirst("\"id\":\"builtin\"", "\"id\":\"builtin_renamed\""),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("v2_missing_builtin.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.THEME_LIBRARY_INVALID) { dir ->
            val current = File(dir, "settings.json").readText()
            File(dir, "settings.json").writeText(
                current.replaceFirst("\"source\":\"COPIED\"", "\"source\":\"BUILTIN\""),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("v2_forged_builtin_source.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.THEME_LIBRARY_INVALID) { dir ->
            val current = File(dir, "settings.json").readText()
            File(dir, "settings.json").writeText(
                current.replaceFirst("\"installedAt\":3000,", "\"installedAt\":1.5,"),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("v2_fractional_long.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.SETTINGS_INVALID) { dir ->
            val current = File(dir, "settings.json").readText()
            File(dir, "settings.json").writeText(
                current.replace("\"key\":\"auto_download_mms\"", "\"key\":\"unknown_key\""),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("illegal_preference.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.SETTINGS_INVALID) { dir ->
            val current = File(dir, "settings.json").readText()
            File(dir, "settings.json").writeText(
                current.replace("\"value\":\"Copy\"", "\"value\":\"过长的自定义快捷按钮名称\""),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("illegal_quick_action_label.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.SETTINGS_INVALID) { dir ->
            val current = File(dir, "settings.json").readText()
            File(dir, "settings.json").writeText(
                current.replaceFirst(
                    "\"version\":2,",
                    "\"version\":2,\"theme\":{\"schemaVersion\":1,\"conversationDetail\":{\"light\":{},\"dark\":{}}},",
                ),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("v2_mixed_top_level_theme.ptbackup"), manifest)
        }
        assertRejected(BackupFailureReason.SETTINGS_VERSION_MISMATCH) { dir ->
            File(dir, "settings.json").writeText(
                legacySettingsJson(
                    """{"schemaVersion":1,"conversationDetail":{"light":{},"dark":{}}}""",
                ),
            )
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            zipDirectory(dir, temporary.newFile("v2_manifest_v1_settings.ptbackup"), manifest)
        }

        suspend fun assertV1Rejected(
            expected: BackupFailureReason,
            settingsJson: String,
        ) {
            val dir = temporary.newFolder("v1_case_${UUID.randomUUID()}")
            File(dir, "settings.json").writeText(settingsJson)
            val archive = temporary.newFile("v1_case_${UUID.randomUUID()}.ptbackup")
            zipDirectory(dir, archive, rebuildManifest(dir, schemaVersion = 1))
            val preview = temporary.newFolder("v1_preview_${UUID.randomUUID()}")
            val error = assertFailure {
                val manifest = core.inspect(archive, null, preview)
                val validated = flow.prepareRestore(
                    directory = preview,
                    selectedSections = setOf(BackupSection.SETTINGS),
                    manifest = manifest,
                    verifyStaged = { core.verifyStaged(preview, manifest) },
                )
                flow.commitTheme(preview, requireNotNull(validated), targetRepository)
            }
            assertEquals(expected, error.reason)
            assertEquals(beforeLibrary, targetRepository.library.value)
            assertArrayEquals(beforeIndex, File(targetIndex, THEME_LIBRARY_FILE_NAME).readBytes())
            assertEquals(beforeAssets, assetSnapshot(targetAssets))
        }

        assertV1Rejected(
            BackupFailureReason.SETTINGS_INVALID,
            legacySettingsJson("""{"schemaVersion":1,"conversationDetail":{"light":{"sentBubbleColor":42}}}"""),
        )
        assertV1Rejected(
            BackupFailureReason.SETTINGS_INVALID,
            legacySettingsJson("""{"schemaVersion":1,"conversationDetail":{"light":{"sentBubbleColor":"red"}}}"""),
        )
        assertV1Rejected(
            BackupFailureReason.SETTINGS_INVALID,
            legacySettingsJson("""{"schemaVersion":1,"conversationDetail":{"light":{"sentBubbleColor":{"type":"BAD","value":"primary"}}}}"""),
        )
        assertV1Rejected(
            BackupFailureReason.SETTINGS_INVALID,
            legacySettingsJson("""{"schemaVersion":1,"conversationDetail":{"light":{"sentBubbleColor":{"type":"CUSTOM_ARGB","value":"red"}}}}"""),
        )
        assertV1Rejected(
            BackupFailureReason.SETTINGS_INVALID,
            legacySettingsJson("""{"schemaVersion":1,"conversationDetail":{"light":{"backgroundImage":"bad"}}}"""),
        )
        assertV1Rejected(
            BackupFailureReason.SETTINGS_INVALID,
            legacySettingsJson("""{"schemaVersion":1,"conversationDetail":{"light":{"backgroundImage":{}}}}"""),
        )
        assertV1Rejected(
            BackupFailureReason.SETTINGS_INVALID,
            legacySettingsJson("""{"schemaVersion":1,"conversationDetail":{"textScale":999.0}}"""),
        )
        assertV1Rejected(
            BackupFailureReason.SETTINGS_INVALID,
            legacySettingsJson("""{"schemaVersion":1,"conversationDetail":{"inputPlaceholder":"${"x".repeat(200)}"}}"""),
        )
        assertV1Rejected(
            BackupFailureReason.SETTINGS_INVALID,
            legacySettingsJson("""{"schemaVersion":1.9,"conversationDetail":{}}"""),
        )
        assertV1Rejected(
            BackupFailureReason.THEME_LIBRARY_UNSUPPORTED,
            legacySettingsJson("""{"schemaVersion":99,"conversationDetail":{}}"""),
        )
        // v1 设置顶层同时混入真正可解码的 v2 themeLibrary（含显式 version:1 与省略 version 两种写法），必须拒绝。
        val validV2SettingsText = File(validDir, "settings.json").readText()
        val validV2LibraryJson = validV2SettingsText.substringAfter("\"themeLibrary\":").substringBefore(",\"includeNormal\"")
        assertV1Rejected(
            BackupFailureReason.SETTINGS_INVALID,
            """{"preferences":${testPortablePreferencesJson()},"theme":{"schemaVersion":1,"conversationDetail":{}},"themeLibrary":$validV2LibraryJson,"includeNormal":true,"includeSpam":false,"includeArchived":false}""",
        )
        assertV1Rejected(
            BackupFailureReason.SETTINGS_INVALID,
            """{"version":1,"preferences":${testPortablePreferencesJson()},"theme":{"schemaVersion":1,"conversationDetail":{}},"themeLibrary":$validV2LibraryJson,"includeNormal":true,"includeSpam":false,"includeArchived":false}""",
        )

        // 未知扩展字段在 v1 与 v2 中均不阻断校验，且已知混装与未知扩展清晰区分。
        run {
            val v1ExtDir = temporary.newFolder("v1_ext")
            File(v1ExtDir, "settings.json").writeText(
                """{"futureTop":1,"preferences":${testPortablePreferencesJson()},"theme":{"schemaVersion":1,"futureThemeExt":{"k":"v"},"conversationDetail":{}},"includeNormal":true,"includeSpam":false,"includeArchived":false}""",
            )
            val v1ExtArchive = temporary.newFile("v1_ext.ptbackup")
            zipDirectory(v1ExtDir, v1ExtArchive, rebuildManifest(v1ExtDir, schemaVersion = 1))
            val v1ExtPreview = temporary.newFolder("v1_ext_preview")
            val v1ExtManifest = core.inspect(v1ExtArchive, null, v1ExtPreview)
            val v1ExtValidated = flow.prepareRestore(
                directory = v1ExtPreview,
                selectedSections = setOf(BackupSection.SETTINGS),
                manifest = v1ExtManifest,
                verifyStaged = { core.verifyStaged(v1ExtPreview, v1ExtManifest) },
            )!!
            assertEquals(BackupThemeRestoreMode.LEGACY_READING_ONLY, v1ExtValidated.themeRestoreMode)
        }

        // 有效包（含未知扩展字段）仍可校验，说明拒绝来自内容而不是无关格式错误。
        val validArchive = temporary.newFile("valid.ptbackup")
        val validExtDir = temporary.newFolder("valid_ext")
        validDir.copyRecursively(validExtDir, overwrite = true)
        File(validExtDir, "settings.json").writeText(
            validV2SettingsText.replaceFirst("{\"version\":2,", "{\"version\":2,\"futureExt\":{\"note\":\"ok\"},"),
        )
        zipDirectory(validExtDir, validArchive, rebuildManifest(validExtDir, schemaVersion = 2))
        val validPreview = temporary.newFolder("valid_preview")
        val manifest = core.inspect(validArchive, null, validPreview)
        assertEquals(2, manifest.schemaVersion)
        val validated = flow.prepareRestore(
            directory = validPreview,
            selectedSections = setOf(BackupSection.SETTINGS),
            manifest = manifest,
            verifyStaged = { core.verifyStaged(validPreview, manifest) },
        )!!
        assertEquals(BackupThemeRestoreMode.REPLACE_LIBRARY, validated.themeRestoreMode)
        assertEquals(beforeLibrary, targetRepository.library.value)
        val reopenedAfterRejections = repository(targetIndex, targetAssets, targetDrafts)
        assertTrue(reopenedAfterRejections.ensureLoaded().isSuccess)
        assertEquals(beforeLibrary, reopenedAfterRejections.library.value)
    }

    @Test
    fun stagedCorruptionBetweenPreviewAndRestoreKeepsLibrary() = runBlocking {
        val sourceLibrary = richSourceLibrary()
        writeAssets(sourceAssets, sourceLibrary.referencedAssets().map { it.assetId })
        val backupDir = temporary.newFolder("staged_source")
        val payloads = codec()
        payloads.exportAssets(backupDir, sourceLibrary, assetResolver(sourceAssets))
        payloads.writeSettings(
            backupDir,
            BackupSettings(version = 2, preferences = testPortablePreferences(), themeLibrary = sourceLibrary),
        )
        val archive = temporary.newFile("staged.ptbackup")
        packageDirectory(backupDir, archive, 2, listOf(BackupSection.SETTINGS))
        val flow = BackupSettingsFlow(payloads, validator)
        val targetLibrary = targetWithExistingTheme()
        persistTarget(targetLibrary)
        val targetRepository = repository(targetIndex, targetAssets, targetDrafts)
        assertTrue(targetRepository.ensureLoaded().isSuccess)
        val beforeIndex = File(targetIndex, THEME_LIBRARY_FILE_NAME).readBytes()
        val beforeAssets = assetSnapshot(targetAssets)

        // 合法图片头、等长改一个字节：必须由复验摘要在提交前拦截。
        val verifyPreview = temporary.newFolder("staged_verify_preview")
        val verifyManifest = core.inspect(archive, null, verifyPreview)
        val image = File(verifyPreview, "theme/detail_user.webp")
        val original = image.readBytes()
        original[4] = (original[4].toInt() xor 1).toByte()
        image.writeBytes(original)
        val error = assertFailure {
            core.verifyStaged(verifyPreview, verifyManifest)
        }
        assertEquals(BackupFailureReason.INTEGRITY_FAILED, error.reason)
        val prepareError = assertFailure {
            flow.prepareRestore(
                directory = verifyPreview,
                selectedSections = setOf(BackupSection.SETTINGS),
                manifest = verifyManifest,
                verifyStaged = { core.verifyStaged(verifyPreview, verifyManifest) },
            )
        }
        assertEquals(BackupFailureReason.INTEGRITY_FAILED, prepareError.reason)
        assertEquals(targetLibrary, targetRepository.library.value)
        assertArrayEquals(beforeIndex, File(targetIndex, THEME_LIBRARY_FILE_NAME).readBytes())
        assertEquals(beforeAssets, assetSnapshot(targetAssets))

        // 已通过预览校验后、提交复制时最后一张图损坏：前序发布图必须全部回滚。
        val commitPreview = temporary.newFolder("staged_commit_preview")
        val commitManifest = core.inspect(archive, null, commitPreview)
        val validated = flow.prepareRestore(
            directory = commitPreview,
            selectedSections = setOf(BackupSection.SETTINGS),
            manifest = commitManifest,
            verifyStaged = { core.verifyStaged(commitPreview, commitManifest) },
        )!!
        val last = sourceLibrary.referencedAssets().maxBy { it.assetId }
        val lastFile = File(commitPreview, "theme/${last.assetId}.webp")
        val lastBytes = lastFile.readBytes()
        lastBytes[4] = (lastBytes[4].toInt() xor 1).toByte()
        lastFile.writeBytes(lastBytes)
        val commitError = assertFailure {
            flow.commitTheme(commitPreview, validated, targetRepository)
        }
        assertEquals(BackupFailureReason.INTEGRITY_FAILED, commitError.reason)
        assertEquals(targetLibrary, targetRepository.library.value)
        assertArrayEquals(beforeIndex, File(targetIndex, THEME_LIBRARY_FILE_NAME).readBytes())
        assertEquals(beforeAssets, assetSnapshot(targetAssets))
        val reopened = repository(targetIndex, targetAssets, targetDrafts)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(targetLibrary, reopened.library.value)
    }

    @Test
    fun failedCommitRollsBackStagedAssetsAndKeepsLibrary() = runBlocking {
        val sourceLibrary = richSourceLibrary()
        writeAssets(sourceAssets, sourceLibrary.referencedAssets().map { it.assetId })
        val backupDir = temporary.newFolder("commit_source")
        val payloads = codec()
        payloads.exportAssets(backupDir, sourceLibrary, assetResolver(sourceAssets))
        payloads.writeSettings(
            backupDir,
            BackupSettings(version = 2, preferences = testPortablePreferences(), themeLibrary = sourceLibrary),
        )
        val archive = temporary.newFile("commit.ptbackup")
        packageDirectory(backupDir, archive, 2, listOf(BackupSection.SETTINGS))
        val preview = temporary.newFolder("commit_preview")
        val manifest = core.inspect(archive, null, preview)
        val flow = BackupSettingsFlow(payloads, validator)
        val validated = flow.prepareRestore(
            directory = preview,
            selectedSections = setOf(BackupSection.SETTINGS),
            manifest = manifest,
            verifyStaged = { core.verifyStaged(preview, manifest) },
        )!!

        val targetLibrary = targetWithExistingTheme()
        persistTarget(targetLibrary)
        val fs = FailingFileSystem()
        val targetRepository = repository(targetIndex, targetAssets, targetDrafts, fs = fs)
        assertTrue(targetRepository.ensureLoaded().isSuccess)
        val beforeIndex = File(targetIndex, THEME_LIBRARY_FILE_NAME).readBytes()
        val beforeAssets = assetSnapshot(targetAssets)
        fs.failMoveTarget = THEME_LIBRARY_FILE_NAME
        val result = payloads.restoreLibrary(preview, validated, targetRepository, validator)
        assertTrue(result.isFailure)
        assertEquals(1, fs.moveFailureHits)
        val failure = result.exceptionOrNull()
        assertTrue(failure is java.io.IOException)
        assertEquals("move failure", failure?.message)
        assertEquals(targetLibrary, targetRepository.library.value)
        assertArrayEquals(beforeIndex, File(targetIndex, THEME_LIBRARY_FILE_NAME).readBytes())
        assertEquals(beforeAssets, assetSnapshot(targetAssets))
        val reopened = repository(targetIndex, targetAssets, targetDrafts)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(targetLibrary, reopened.library.value)
        assertEquals(
            beforeAssets.getValue("existing_bg.webp"),
            assetSnapshot(targetAssets).getValue("existing_bg.webp"),
        )
    }

    @Test
    fun cancelledRestoreReclaimsStagedAssets() = runBlocking {
        val sourceLibrary = richSourceLibrary()
        writeAssets(sourceAssets, sourceLibrary.referencedAssets().map { it.assetId })
        val backupDir = temporary.newFolder("cancel_source")
        val payloads = codec()
        payloads.exportAssets(backupDir, sourceLibrary, assetResolver(sourceAssets))
        payloads.writeSettings(
            backupDir,
            BackupSettings(version = 2, preferences = testPortablePreferences(), themeLibrary = sourceLibrary),
        )
        val archive = temporary.newFile("cancel.ptbackup")
        packageDirectory(backupDir, archive, 2, listOf(BackupSection.SETTINGS))
        val preview = temporary.newFolder("cancel_preview")
        val manifest = core.inspect(archive, null, preview)
        val flow = BackupSettingsFlow(payloads, validator)
        val validated = flow.prepareRestore(
            directory = preview,
            selectedSections = setOf(BackupSection.SETTINGS),
            manifest = manifest,
            verifyStaged = { core.verifyStaged(preview, manifest) },
        )!!

        val targetLibrary = targetWithExistingTheme()
        persistTarget(targetLibrary)
        val fs = FailingFileSystem().apply {
            writeFailureAfter = 2
            writeFailure = CancellationException("cancelled during staging")
        }
        val targetRepository = repository(targetIndex, targetAssets, targetDrafts, fs = fs)
        assertTrue(targetRepository.ensureLoaded().isSuccess)
        val beforeIndex = File(targetIndex, THEME_LIBRARY_FILE_NAME).readBytes()
        val beforeAssets = assetSnapshot(targetAssets)
        try {
            flow.commitTheme(preview, validated, targetRepository)
            fail("restore should be cancelled")
        } catch (_: CancellationException) {
        }
        assertEquals(targetLibrary, targetRepository.library.value)
        assertArrayEquals(beforeIndex, File(targetIndex, THEME_LIBRARY_FILE_NAME).readBytes())
        assertEquals(beforeAssets, assetSnapshot(targetAssets))
    }

    @Test
    fun entryLimitsSeparateV1AndV2() = runBlocking {
        // v1 超过旧上限按条目原因拒绝，而不是被其他格式错误掩盖。
        val v1Dir = temporary.newFolder("v1_limit")
        File(v1Dir, "settings.json").writeText(
            legacySettingsJson(
                """
                {"schemaVersion":1,"conversationDetail":{}}
                """.trimIndent(),
            ),
        )
        File(v1Dir, "theme").mkdirs()
        repeat(MAX_BACKUP_ENTRIES_V1 - 2) { index ->
            File(v1Dir, "theme/extra_$index.webp").writeBytes(bytes("e$index"))
        }
        val v1Archive = temporary.newFile("v1_limit.ptbackup")
        packageDirectory(v1Dir, v1Archive, 1, listOf(BackupSection.SETTINGS))
        val v1Preview = temporary.newFolder("v1_limit_preview")
        val v1Manifest = core.inspect(v1Archive, null, v1Preview)
        assertEquals(MAX_BACKUP_ENTRIES_V1, v1Manifest.entries.size + 1)

        File(v1Dir, "theme/extra_overflow.webp").writeBytes(bytes("overflow"))
        val v1OverArchive = temporary.newFile("v1_over.ptbackup")
        zipDirectory(
            v1Dir,
            v1OverArchive,
            rebuildManifest(v1Dir, schemaVersion = 1, allowEntryOverflow = true),
        )
        val v1Over = assertFailure { core.inspect(v1OverArchive, null, temporary.newFolder("v1_over_preview")) }
        assertEquals(BackupFailureReason.TOO_MANY_ENTRIES, v1Over.reason)

        // v2 合法库超过 32 张图仍可打包并恢复；上限按 1024 条。
        val mediumLibrary = largeLibrary(40)
        writeAssets(sourceAssets, mediumLibrary.referencedAssets().map { it.assetId })
        val mediumDir = temporary.newFolder("v2_medium")
        val payloads = codec()
        payloads.exportAssets(mediumDir, mediumLibrary, assetResolver(sourceAssets))
        payloads.writeSettings(
            mediumDir,
            BackupSettings(version = 2, preferences = testPortablePreferences(), themeLibrary = mediumLibrary),
        )
        val mediumArchive = temporary.newFile("v2_medium.ptbackup")
        packageDirectory(mediumDir, mediumArchive, 2, listOf(BackupSection.SETTINGS))
        assertEquals(32, MAX_BACKUP_ENTRIES_V1)
        assertEquals(1024, MAX_BACKUP_ENTRIES_V2)
        val mediumPreview = temporary.newFolder("v2_medium_preview")
        val mediumManifest = core.inspect(mediumArchive, null, mediumPreview)
        assertTrue(mediumManifest.entries.size > MAX_BACKUP_ENTRIES_V1)
        val mediumFlow = BackupSettingsFlow(payloads, validator)
        val mediumValidated = mediumFlow.prepareRestore(
            directory = mediumPreview,
            selectedSections = setOf(BackupSection.SETTINGS),
            manifest = mediumManifest,
            verifyStaged = { core.verifyStaged(mediumPreview, mediumManifest) },
        )!!
        assertEquals(BackupThemeRestoreMode.REPLACE_LIBRARY, mediumValidated.themeRestoreMode)
        val mediumTarget = repository(targetIndex, targetAssets, targetDrafts)
        assertTrue(mediumTarget.ensureLoaded().isSuccess)
        mediumFlow.commitTheme(mediumPreview, mediumValidated, mediumTarget)
        val mediumReopened = repository(targetIndex, targetAssets, targetDrafts)
        assertTrue(mediumReopened.ensureLoaded().isSuccess)
        assertEquals(41, mediumReopened.library.value.installedThemes.size)

        val boundaryLibrary = largeLibrary(MAX_BACKUP_ENTRIES_V2 - 2)
        val boundaryAssets = temporary.newFolder("v2_boundary_assets")
        writeLargeAssets(boundaryAssets, MAX_BACKUP_ENTRIES_V2 - 2)
        val boundaryDir = temporary.newFolder("v2_boundary")
        payloads.exportAssets(boundaryDir, boundaryLibrary, assetResolver(boundaryAssets))
        payloads.writeSettings(
            boundaryDir,
            BackupSettings(version = 2, preferences = testPortablePreferences(), themeLibrary = boundaryLibrary),
        )
        val boundaryArchive = temporary.newFile("v2_boundary.ptbackup")
        packageDirectory(boundaryDir, boundaryArchive, 2, listOf(BackupSection.SETTINGS))
        val boundaryPreview = temporary.newFolder("v2_boundary_preview")
        val boundaryManifest = core.inspect(boundaryArchive, null, boundaryPreview)
        assertEquals(MAX_BACKUP_ENTRIES_V2, boundaryManifest.entries.size + 1)
        assertEquals(
            BackupThemeRestoreMode.REPLACE_LIBRARY,
            payloads.validate(boundaryPreview, 2, backupSettingsLimitFor(2), validator).themeRestoreMode,
        )

        val overLibrary = largeLibrary(MAX_BACKUP_ENTRIES_V2 - 1)
        val overAssets = temporary.newFolder("v2_over_assets")
        writeLargeAssets(overAssets, MAX_BACKUP_ENTRIES_V2 - 1)
        val overDir = temporary.newFolder("v2_over")
        payloads.exportAssets(overDir, overLibrary, assetResolver(overAssets))
        payloads.writeSettings(
            overDir,
            BackupSettings(version = 2, preferences = testPortablePreferences(), themeLibrary = overLibrary),
        )
        val overArchive = temporary.newFile("v2_over.ptbackup")
        val exportOverflow = assertFailure {
            packageDirectory(
                overDir,
                temporary.newFile("v2_over_export.ptbackup"),
                schemaVersion = 2,
                sections = listOf(BackupSection.SETTINGS),
                allowEntryOverflow = true,
            )
        }
        assertEquals(BackupFailureReason.TOO_MANY_ENTRIES, exportOverflow.reason)
        zipDirectory(
            overDir,
            overArchive,
            rebuildManifest(overDir, schemaVersion = 2, allowEntryOverflow = true),
        )
        val over = assertFailure { core.inspect(overArchive, null, temporary.newFolder("v2_over_preview")) }
        assertEquals(BackupFailureReason.TOO_MANY_ENTRIES, over.reason)
    }

    @Test
    fun settingsSizeLimitsByVersion() = runBlocking {
        val sourceLibrary = richSourceLibrary()
        writeAssets(sourceAssets, sourceLibrary.referencedAssets().map { it.assetId })
        val payloads = codec()
        suspend fun v2Dir(name: String, limit: Long, over: Boolean): File {
            val dir = temporary.newFolder(name)
            payloads.exportAssets(dir, sourceLibrary, assetResolver(sourceAssets))
            payloads.writeSettings(
                dir,
                BackupSettings(version = 2, preferences = testPortablePreferences(), themeLibrary = sourceLibrary),
            )
            padSettings(File(dir, "settings.json"), limit, over)
            return dir
        }
        val validDir = v2Dir("v2_size_ok", MAX_BACKUP_SETTINGS_BYTES_V2, over = false)
        val validArchive = temporary.newFile("v2_size_ok.ptbackup")
        packageDirectory(validDir, validArchive, 2, listOf(BackupSection.SETTINGS))
        val validPreview = temporary.newFolder("v2_size_ok_preview")
        val validManifest = core.inspect(validArchive, null, validPreview)
        assertEquals(MAX_BACKUP_SETTINGS_BYTES_V2, File(validPreview, "settings.json").length())
        BackupSettingsFlow(payloads, validator).prepareRestore(
            directory = validPreview,
            selectedSections = setOf(BackupSection.SETTINGS),
            manifest = validManifest,
            verifyStaged = { core.verifyStaged(validPreview, validManifest) },
        )

        val overDir = v2Dir("v2_size_over", MAX_BACKUP_SETTINGS_BYTES_V2, over = true)
        assertEquals(MAX_BACKUP_SETTINGS_BYTES_V2 + 1, File(overDir, "settings.json").length())
        val exportOver = assertFailure {
            packageDirectory(
                overDir,
                temporary.newFile("v2_size_over_export.ptbackup"),
                2,
                listOf(BackupSection.SETTINGS),
            )
        }
        assertEquals(BackupFailureReason.SIZE_LIMIT, exportOver.reason)
        val overArchive = temporary.newFile("v2_size_over.ptbackup")
        zipDirectory(overDir, overArchive, rebuildManifest(overDir, schemaVersion = 2))
        val over = assertFailure { core.inspect(overArchive, null, temporary.newFolder("v2_size_over_preview")) }
        assertEquals(BackupFailureReason.SIZE_LIMIT, over.reason)

        val v1ValidDir = temporary.newFolder("v1_size_ok")
        File(v1ValidDir, "settings.json").writeText(
            legacySettingsJson("""{"schemaVersion":1,"conversationDetail":{}}"""),
        )
        padSettings(File(v1ValidDir, "settings.json"), MAX_BACKUP_SETTINGS_BYTES_V1, over = false)
        assertEquals(MAX_BACKUP_SETTINGS_BYTES_V1, File(v1ValidDir, "settings.json").length())
        val v1ValidArchive = temporary.newFile("v1_size_ok.ptbackup")
        zipDirectory(v1ValidDir, v1ValidArchive, rebuildManifest(v1ValidDir, schemaVersion = 1))
        val v1ValidPreview = temporary.newFolder("v1_size_ok_preview")
        val v1ValidManifest = core.inspect(v1ValidArchive, null, v1ValidPreview)
        assertEquals(MAX_BACKUP_SETTINGS_BYTES_V1, File(v1ValidPreview, "settings.json").length())
        BackupSettingsFlow(payloads, validator).prepareRestore(
            directory = v1ValidPreview,
            selectedSections = setOf(BackupSection.SETTINGS),
            manifest = v1ValidManifest,
            verifyStaged = { core.verifyStaged(v1ValidPreview, v1ValidManifest) },
        )

        val v1Dir = temporary.newFolder("v1_size_over")
        File(v1Dir, "settings.json").writeText(
            legacySettingsJson("""{"schemaVersion":1,"conversationDetail":{}}"""),
        )
        padSettings(File(v1Dir, "settings.json"), MAX_BACKUP_SETTINGS_BYTES_V1, over = true)
        assertEquals(MAX_BACKUP_SETTINGS_BYTES_V1 + 1, File(v1Dir, "settings.json").length())
        val v1Archive = temporary.newFile("v1_size_over.ptbackup")
        zipDirectory(v1Dir, v1Archive, rebuildManifest(v1Dir, schemaVersion = 1))
        val v1Over = assertFailure { core.inspect(v1Archive, null, temporary.newFolder("v1_size_over_preview")) }
        assertEquals(BackupFailureReason.SIZE_LIMIT, v1Over.reason)
    }

    @Test
    fun singleImageSizeBoundary() = runBlocking {
        val library = singleImageLibrary()
        val dir = temporary.newFolder("image_boundary")
        File(dir, "theme/one_big.webp").parentFile!!.mkdirs()
        File(dir, "theme/one_big.webp").writeBytes(bigImage(MAX_BACKUP_THEME_IMAGE_BYTES))
        val payloads = codec()
        payloads.writeSettings(
            dir,
            BackupSettings(version = 2, preferences = testPortablePreferences(), themeLibrary = library),
        )
        val archive = temporary.newFile("image_ok.ptbackup")
        packageDirectory(dir, archive, 2, listOf(BackupSection.SETTINGS))
        val preview = temporary.newFolder("image_ok_preview")
        core.inspect(archive, null, preview)
        assertEquals(
            MAX_BACKUP_THEME_IMAGE_BYTES,
            File(preview, "theme/one_big.webp").length(),
        )
        assertEquals(
            BackupThemeRestoreMode.REPLACE_LIBRARY,
            payloads.validate(preview, 2, backupSettingsLimitFor(2), validator).themeRestoreMode,
        )

        val overDir = temporary.newFolder("image_over")
        File(overDir, "theme/one_big.webp").parentFile!!.mkdirs()
        File(overDir, "theme/one_big.webp").writeBytes(bigImage(MAX_BACKUP_THEME_IMAGE_BYTES + 1))
        payloads.writeSettings(
            overDir,
            BackupSettings(version = 2, preferences = testPortablePreferences(), themeLibrary = library),
        )
        val exportError = assertFailure {
            packageDirectory(
                overDir,
                temporary.newFile("image_over_export.ptbackup"),
                2,
                listOf(BackupSection.SETTINGS),
            )
        }
        assertEquals(BackupFailureReason.SIZE_LIMIT, exportError.reason)
        val overArchive = temporary.newFile("image_over.ptbackup")
        zipDirectory(overDir, overArchive, rebuildManifest(overDir, schemaVersion = 2))
        val over = assertFailure { core.inspect(overArchive, null, temporary.newFolder("image_over_preview")) }
        assertEquals(BackupFailureReason.SIZE_LIMIT, over.reason)

        val exportAssetOver = assertFailure {
            payloads.exportAssets(
                temporary.newFolder("asset_export_over"),
                library,
                { File(overDir, "theme/${it.assetId}.webp") },
            )
        }
        assertEquals(BackupFailureReason.THEME_IMAGE_INVALID, exportAssetOver.reason)

        val streamOver = assertFailure {
            core.copyLimited(ByteArrayInputStream(ByteArray(128)), ByteArrayOutputStream(), 127L)
        }
        assertEquals(BackupFailureReason.SIZE_LIMIT, streamOver.reason)
    }

    @Test
    fun encryptedBackupRequiresCorrectPassword() = runBlocking {
        val sourceLibrary = richSourceLibrary()
        writeAssets(sourceAssets, sourceLibrary.referencedAssets().map { it.assetId })
        val backupDir = temporary.newFolder("encrypted_source")
        val payloads = codec()
        payloads.exportAssets(backupDir, sourceLibrary, assetResolver(sourceAssets))
        payloads.writeSettings(
            backupDir,
            BackupSettings(version = 2, preferences = testPortablePreferences(), themeLibrary = sourceLibrary),
        )
        val archive = temporary.newFile("encrypted.ptbackup")
        packageDirectory(
            backupDir,
            archive,
            2,
            listOf(BackupSection.SETTINGS),
            password = "correct".toCharArray(),
        )
        val headers = ZipFile(archive).fileHeaders
        assertTrue(headers.isNotEmpty())
        headers.forEach { header ->
            assertTrue(header.isEncrypted)
            assertEquals(EncryptionMethod.AES, header.encryptionMethod)
            assertEquals(AesKeyStrength.KEY_STRENGTH_256, header.aesExtraDataRecord?.aesKeyStrength)
        }
        val preview = temporary.newFolder("encrypted_ok")
        val manifest = core.inspect(archive, "correct".toCharArray(), preview)
        assertEquals(2, manifest.schemaVersion)
        val flow = BackupSettingsFlow(payloads, validator)
        val validated = flow.prepareRestore(
            directory = preview,
            selectedSections = setOf(BackupSection.SETTINGS),
            manifest = manifest,
            verifyStaged = { core.verifyStaged(preview, manifest) },
        )!!
        assertEquals(BackupThemeRestoreMode.REPLACE_LIBRARY, validated.themeRestoreMode)
        sourceLibrary.referencedAssets().forEach { reference ->
            assertArrayEquals(
                File(sourceAssets, "${reference.assetId}.webp").readBytes(),
                File(preview, "theme/${reference.assetId}.webp").readBytes(),
            )
        }
        try {
            core.inspect(archive, "wrong".toCharArray(), temporary.newFolder("encrypted_wrong"))
            fail("wrong password should fail")
        } catch (_: ZipException) {
        }
        val missing = assertFailure { core.inspect(archive, null, temporary.newFolder("encrypted_missing")) }
        assertEquals(BackupFailureReason.ENCRYPTED_NEEDS_PASSWORD, missing.reason)
        val empty = assertFailure {
            core.inspect(archive, charArrayOf(), temporary.newFolder("encrypted_empty"))
        }
        assertEquals(BackupFailureReason.ENCRYPTED_NEEDS_PASSWORD, empty.reason)

        val mixed = temporary.newFile("mixed_encryption.ptbackup")
        ZipFile(mixed, "correct".toCharArray()).use { zip ->
            zip.addFile(
                File(backupDir, "manifest.json"),
                ZipParameters().apply { fileNameInZip = "manifest.json" },
            )
            zip.addFile(
                File(backupDir, "settings.json"),
                ZipParameters().apply {
                    fileNameInZip = "settings.json"
                    isEncryptFiles = true
                    encryptionMethod = net.lingala.zip4j.model.enums.EncryptionMethod.AES
                    aesKeyStrength = net.lingala.zip4j.model.enums.AesKeyStrength.KEY_STRENGTH_256
                },
            )
        }
        val mixedError = assertFailure {
            core.inspect(mixed, "correct".toCharArray(), temporary.newFolder("mixed_encryption_preview"))
        }
        assertEquals(BackupFailureReason.INVALID_OR_UNSUPPORTED, mixedError.reason)
    }

    @Test
    fun snapshotExportSurvivesConcurrentDelete() = runBlocking {
        val library = ThemeLibrary(
            activeThemeId = "theme_snap",
            installedThemes = listOf(
                InstalledTheme.builtin(),
                InstalledTheme(
                    id = "theme_snap",
                    displayName = "快照",
                    originalDisplayName = "快照",
                    installedAt = 200L,
                    original = ThemeVisuals(
                        detail = ConversationDetailVisuals(
                            backgrounds = ThemeBackgrounds(
                                light = ThemeBackground.image(ref("snap_bg")),
                            ),
                        ),
                    ),
                ),
            ),
        ).normalized()
        writeAssets(sourceAssets, listOf("snap_bg"))
        persist(sourceIndex, library)
        val repository = repository(sourceIndex, sourceAssets, sourceDrafts)
        assertTrue(repository.ensureLoaded().isSuccess)
        val snapshot = repository.acquireAssetSnapshot()
        assertTrue(repository.update { it.deleteTheme("theme_snap") }.isSuccess)
        assertTrue(File(sourceAssets, "snap_bg.webp").isFile)
        val dir = temporary.newFolder("snapshot_export")
        try {
            BackupSettingsFlow(codec(), validator).export(
                directory = dir,
                library = snapshot.library,
                preferences = testPortablePreferences(),
                includeNormal = true,
                includeSpam = false,
                includeArchived = false,
                resolve = assetResolver(sourceAssets),
            )
        } finally {
            snapshot.release()
        }
        assertArrayEquals(bytes("snap_bg"), File(dir, "theme/snap_bg.webp").readBytes())
        assertTrue(File(dir, "settings.json").isFile)
        assertFalse(File(sourceAssets, "snap_bg.webp").exists())
    }

    @Test
    fun corruptLocalLibraryBlocksSnapshotAndLeavesData() = runBlocking {
        File(sourceAssets, "existing_bg.webp").writeBytes(bytes("existing"))
        File(sourceIndex, THEME_LIBRARY_FILE_NAME).writeText("{truncated")
        val repository = repository(sourceIndex, sourceAssets, sourceDrafts)
        assertTrue(repository.ensureLoaded().isFailure)
        assertTrue(repository.loadState.value is ThemeLibraryLoadState.Failed)
        val outDir = temporary.newFolder("corrupt_export")
        val error = assertThrowsAny {
            BackupSettingsFlow(codec(), validator).exportFromRepository(
                directory = outDir,
                repository = repository,
                preferences = testPortablePreferences(),
                includeNormal = true,
                includeSpam = false,
                includeArchived = false,
                resolve = assetResolver(sourceAssets),
            )
        }
        assertTrue(error is IllegalStateException)
        assertEquals("{truncated", File(sourceIndex, THEME_LIBRARY_FILE_NAME).readText())
        assertArrayEquals(bytes("existing"), File(sourceAssets, "existing_bg.webp").readBytes())
        assertFalse(File(outDir, "settings.json").exists())
        assertFalse(File(outDir, "theme").exists())
    }

    @Test
    fun exportMissingAssetFailsWithoutWritingSettings() = runBlocking {
        val library = ThemeLibrary(
            installedThemes = listOf(
                InstalledTheme.builtin(),
                InstalledTheme(
                    id = "theme_one",
                    displayName = "存在",
                    originalDisplayName = "存在",
                    installedAt = 1L,
                    original = ThemeVisuals(
                        detail = ConversationDetailVisuals(
                            backgrounds = ThemeBackgrounds(
                                light = ThemeBackground.image(ref("one_big")),
                            ),
                        ),
                    ),
                ),
                InstalledTheme(
                    id = "theme_missing",
                    displayName = "缺失",
                    originalDisplayName = "缺失",
                    installedAt = 2L,
                    original = ThemeVisuals(
                        detail = ConversationDetailVisuals(
                            backgrounds = ThemeBackgrounds(
                                light = ThemeBackground.image(ref("zz_missing")),
                            ),
                        ),
                    ),
                ),
            ),
        ).normalized()
        File(sourceAssets, "one_big.webp").writeBytes(bytes("one_big"))
        persist(sourceIndex, library)
        val repository = repository(sourceIndex, sourceAssets, sourceDrafts)
        assertTrue(repository.ensureLoaded().isSuccess)
        val dir = temporary.newFolder("missing_asset")
        val error = assertFailure {
            BackupSettingsFlow(codec(), validator).exportFromRepository(
                directory = dir,
                repository = repository,
                preferences = testPortablePreferences(),
                includeNormal = true,
                includeSpam = false,
                includeArchived = false,
                resolve = assetResolver(sourceAssets),
            )
        }
        assertEquals(BackupFailureReason.THEME_IMAGE_MISSING, error.reason)
        assertFalse(File(dir, "settings.json").exists())
        assertFalse(File(dir, "theme/one_big.webp").exists())
        assertArrayEquals(bytes("one_big"), File(sourceAssets, "one_big.webp").readBytes())
        assertTrue(
            repository.update {
                it.deleteTheme("theme_one").deleteTheme("theme_missing")
            }.isSuccess,
        )
        assertFalse(File(sourceAssets, "one_big.webp").exists())
    }

    // ---- 合成数据与辅助 ----

    private fun richSourceLibrary(): ThemeLibrary {
        val shared = ref("detail_author_light")
        val themeA = InstalledTheme(
            id = "theme_a",
            displayName = "海边-我的",
            originalDisplayName = "海边",
            publicInfo = ThemePublicInfo(author = "作者", description = "简介", source = "来源"),
            source = ThemeSource.IMPORTED,
            installedAt = 3000L,
            revision = 7L,
            original = ThemeVisuals(
                colorSource = ThemeColorSource(
                    kind = ThemeColorSourceKind.FIXED_SEED,
                    paletteVersion = 2,
                    useSameSeed = false,
                    lightSeedColor = 0xFF112233.toInt(),
                    darkSeedColor = 0xFF445566.toInt(),
                ),
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(ref("global_light")),
                    dark = ThemeBackground.image(ref("global_dark")),
                    useSameBackgroundImage = true,
                    sharedBackgroundImageMode = ThemeMode.LIGHT,
                ),
                list = ConversationListVisuals(
                    light = ConversationListAppearance(rowBackgroundColor = custom("#FF010203")),
                    dark = ConversationListAppearance(rowBackgroundColor = custom("#FF020304")),
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(ref("list_light")),
                        dark = ThemeBackground.none(),
                    ),
                ),
                detail = ConversationDetailVisuals(
                    light = ConversationDetailColors(sentBubbleColor = custom("#FF111111")),
                    dark = ConversationDetailColors(receivedTextColor = role("primary")),
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(shared),
                        dark = ThemeBackground.image(ref("detail_author_dark")),
                        useSameBackgroundImage = true,
                        sharedBackgroundImageMode = ThemeMode.LIGHT,
                    ),
                    tintFromBackgroundImage = true,
                ),
            ),
            overrides = ThemeOverrides(
                globalBackground = ThemeBackgroundOverrides(
                    light = ThemeBackground.none(),
                ),
                list = ConversationListOverrides(
                    light = ConversationListAppearanceOverrides(
                        senderColor = ThemeColorSelection.custom(custom("#FF334455")),
                        background = ThemeBackground.image(ref("list_user")),
                    ),
                ),
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.image(ref("detail_user")),
                        sentBubbleColor = ThemeColorSelection.inherit(),
                    ),
                    dark = ConversationDetailAppearanceOverrides(
                        sentTextColor = ThemeColorSelection.custom(role("on_primary")),
                        background = ThemeBackground.none(),
                    ),
                ),
            ),
        )
        val themeB = InstalledTheme(
            id = "theme_b",
            displayName = "备用",
            originalDisplayName = "备用",
            source = ThemeSource.COPIED,
            installedAt = 2000L,
            revision = 1L,
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(shared),
                        dark = ThemeBackground.none(),
                    ),
                ),
            ),
        )
        return ThemeLibrary(
            activeThemeId = "theme_a",
            appearanceMode = ThemeModePreference.DARK,
            readingPreferences = ReadingPreferences(false, "写点什么", 1.35f),
            installedThemes = listOf(InstalledTheme.builtin(), themeA, themeB),
        ).normalized()
    }

    private fun targetWithExistingTheme(): ThemeLibrary = ThemeLibrary(
        activeThemeId = "theme_existing",
        appearanceMode = ThemeModePreference.LIGHT,
        readingPreferences = ReadingPreferences(true, "本机", 1.1f),
        installedThemes = listOf(
            InstalledTheme.builtin(),
            InstalledTheme(
                id = "theme_existing",
                displayName = "本机主题",
                originalDisplayName = "本机主题",
                source = ThemeSource.CREATED,
                installedAt = 100L,
                original = ThemeVisuals(
                    detail = ConversationDetailVisuals(
                        backgrounds = ThemeBackgrounds(
                            light = ThemeBackground.image(ref("existing_bg")),
                        ),
                    ),
                ),
            ),
        ),
    ).normalized()

    private fun singleImageLibrary(): ThemeLibrary = ThemeLibrary(
        installedThemes = listOf(
            InstalledTheme.builtin(),
            InstalledTheme(
                id = "theme_one",
                displayName = "一张",
                originalDisplayName = "一张",
                installedAt = 500L,
                original = ThemeVisuals(
                    detail = ConversationDetailVisuals(
                        backgrounds = ThemeBackgrounds(
                            light = ThemeBackground.image(ref("one_big")),
                        ),
                    ),
                ),
            ),
        ),
    ).normalized()

    private fun largeLibrary(themeCount: Int): ThemeLibrary {
        val themes = (0 until themeCount).map { index ->
            InstalledTheme(
                id = "theme_$index",
                displayName = "主题 $index",
                originalDisplayName = "主题 $index",
                source = ThemeSource.CREATED,
                installedAt = index.toLong(),
                original = ThemeVisuals(
                    detail = ConversationDetailVisuals(
                        backgrounds = ThemeBackgrounds(
                            light = ThemeBackground.image(ref("img_$index")),
                        ),
                    ),
                ),
            )
        }
        return ThemeLibrary(
            activeThemeId = "theme_0",
            installedThemes = listOf(InstalledTheme.builtin()) + themes,
        ).normalized()
    }

    private fun writeLargeAssets(dir: File, themeCount: Int) {
        repeat(themeCount) { index ->
            File(dir, "img_$index.webp").writeBytes(bytes("img_$index"))
        }
    }

    private fun writeAssets(dir: File, assetIds: List<String>) {
        assetIds.distinct().forEach { assetId ->
            File(dir, "$assetId.webp").writeBytes(bytes(assetId))
        }
    }

    private fun assetResolver(dir: File): (ThemeImageReference) -> File? =
        { reference -> File(dir, "${reference.assetId}.webp").takeIf { it.isFile } }

    private fun persistTarget(library: ThemeLibrary = targetWithExistingTheme()) {
        writeAssets(targetAssets, listOf("existing_bg"))
        persist(targetIndex, library)
    }

    private fun persist(index: File, library: ThemeLibrary) {
        assertTrue(
            ThemeLibraryStorage(
                rootDir = index,
                moshi = createThemeMoshi(),
                legacySource = null,
            ).persist(library).isSuccess,
        )
    }

    private fun repository(
        index: File,
        assets: File,
        drafts: File,
        dispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
        fs: ThemeFileSystem = DefaultThemeFileSystem,
    ): ThemeLibraryRepositoryImpl {
        val scope = CoroutineScope(SupervisorJob() + dispatcher).also { scopes += it }
        return ThemeLibraryRepositoryImpl(
            storage = ThemeLibraryStorage(
                rootDir = index,
                moshi = createThemeMoshi(),
                legacySource = null,
                fs = fs,
                newThemeId = { "created_test" },
                installedAt = { 5000L },
            ),
            assets = ThemeAssetStore(assetsDir = assets, draftsDir = drafts, fs = fs),
            scope = scope,
            ioDispatcher = dispatcher,
        )
    }

    private fun sceneScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Unconfined).also { scopes += it }

    private fun codec(): BackupThemeLibraryCodec = BackupThemeLibraryCodec(
        newThemeId = { "restored_${UUID.randomUUID()}" },
        installedAt = { 9000L },
    )

    private fun packageDirectory(
        directory: File,
        archive: File,
        schemaVersion: Int,
        sections: List<BackupSection>,
        password: CharArray? = null,
        allowEntryOverflow: Boolean = false,
    ) {
        runBlocking {
            val manifest = rebuildManifest(
                directory,
                schemaVersion = schemaVersion,
                sections = sections,
                allowEntryOverflow = allowEntryOverflow,
            )
            if (schemaVersion == 1 && BackupSection.SETTINGS in sections) {
                zipDirectory(directory, archive, manifest)
            } else {
                core.export(directory, manifest, archive, password)
            }
        }
    }

    private fun rebuildManifest(
        directory: File,
        schemaVersion: Int,
        sections: List<BackupSection> = listOf(BackupSection.SETTINGS),
        allowEntryOverflow: Boolean = false,
    ): BackupManifest = runBlocking {
        val files = directory.walkTopDown()
            .filter { it.isFile && it.name != "manifest.json" }
            .sortedBy { it.invariantSeparatorsPath }
            .toList()
        val entries = files.map {
            core.describe(it, it.relativeTo(directory).invariantSeparatorsPath)
        }
        if (!allowEntryOverflow) {
            assertTrue(entries.size + 1 <= backupEntryLimitFor(schemaVersion))
        }
        BackupManifest(
            schemaVersion = schemaVersion,
            appVersion = "test",
            createdAt = 1L,
            smsSyncedAt = null,
            sections = sections,
            smsCount = 0,
            entries = entries,
        )
    }

    private fun zipDirectory(
        directory: File,
        archive: File,
        manifest: BackupManifest,
        extraEntries: List<String> = emptyList(),
    ): File {
        File(directory, "manifest.json").writeText(
            com.squareup.moshi.Moshi.Builder().build()
                .adapter(BackupManifest::class.java)
                .toJson(manifest),
        )
        ZipFile(archive).use { zip ->
            (manifest.entries.map { it.name } + extraEntries + "manifest.json").forEach { name ->
                zip.addFile(
                    File(directory, name),
                    ZipParameters().apply { fileNameInZip = name },
                )
            }
        }
        return archive
    }

    private fun legacySettingsJson(themeJson: String): String {
        return """{"preferences":${testPortablePreferencesJson()},"theme":$themeJson,"includeNormal":true,"includeSpam":false,"includeArchived":false}"""
    }

    private fun padSettings(file: File, limit: Long, over: Boolean) {
        val text = file.readText()
        val baseBytes = text.toByteArray(Charsets.UTF_8).size.toLong()
        val target = limit + if (over) 1 else 0
        val overhead = "{\"padding\":\"\",".length
        val pad = (target - baseBytes + 1 - overhead).coerceAtLeast(1).toInt()
        file.writeText(text.replaceFirst("{", "{\"padding\":\"${"x".repeat(pad)}\","))
    }

    private fun bigImage(size: Long): ByteArray = ByteArray(size.toInt()).also {
        it[0] = 'I'.code.toByte()
        it[1] = 'M'.code.toByte()
        it[2] = 'G'.code.toByte()
        it[3] = '1'.code.toByte()
    }

    private fun mapAssetIds(
        source: ThemeLibrary,
        restored: ThemeLibrary,
    ): Map<String, ThemeImageReference> {
        val sourceThemes = source.installedThemes
            .filter { it.id != BUILTIN_THEME_ID }
            .sortedByDescending { it.installedAt }
        val restoredThemes = restored.installedThemes
            .filter { it.id != BUILTIN_THEME_ID }
            .sortedByDescending { it.installedAt }
        assertEquals(sourceThemes.size, restoredThemes.size)
        val result = mutableMapOf<String, ThemeImageReference>()
        sourceThemes.zip(restoredThemes).forEach { (old, new) ->
            mapVisuals(old.original, new.original, result)
            mapBackground(old.overrides.globalBackground.light, new.overrides.globalBackground.light, result)
            mapBackground(old.overrides.globalBackground.dark, new.overrides.globalBackground.dark, result)
            mapBackground(old.overrides.list.light.background, new.overrides.list.light.background, result)
            mapBackground(old.overrides.list.dark.background, new.overrides.list.dark.background, result)
            mapBackground(old.overrides.detail.light.background, new.overrides.detail.light.background, result)
            mapBackground(old.overrides.detail.dark.background, new.overrides.detail.dark.background, result)
        }
        return result
    }

    private fun mapVisuals(
        old: ThemeVisuals,
        new: ThemeVisuals,
        result: MutableMap<String, ThemeImageReference>,
    ) {
        mapBackground(old.globalBackground.light, new.globalBackground.light, result)
        mapBackground(old.globalBackground.dark, new.globalBackground.dark, result)
        mapBackground(old.list.backgrounds.light, new.list.backgrounds.light, result)
        mapBackground(old.list.backgrounds.dark, new.list.backgrounds.dark, result)
        mapBackground(old.detail.backgrounds.light, new.detail.backgrounds.light, result)
        mapBackground(old.detail.backgrounds.dark, new.detail.backgrounds.dark, result)
    }

    private fun mapBackground(
        old: ThemeBackground?,
        new: ThemeBackground?,
        result: MutableMap<String, ThemeImageReference>,
    ) {
        if (old?.kind == new?.kind && old?.image != null && new?.image != null) {
            result[old.image.assetId] = new.image
        }
    }

    private fun assertFailure(block: suspend () -> Unit): BackupFailure {
        try {
            runBlocking { block() }
        } catch (error: BackupFailure) {
            return error
        }
        fail("expected BackupFailure")
        error("unreachable")
    }

    private fun assertThrowsAny(block: suspend () -> Unit): Exception {
        try {
            runBlocking { block() }
        } catch (error: Exception) {
            return error
        }
        fail("expected exception")
        error("unreachable")
    }

    private fun ref(assetId: String): ThemeImageReference = ThemeImageReference(assetId)

    private fun bytes(tag: String): ByteArray = "IMG1$tag".toByteArray()

    private fun assetSnapshot(dir: File): Map<String, List<Byte>> =
        dir.listFiles().orEmpty().associate { it.name to it.readBytes().toList() }

    private fun custom(argb: String): ThemeColorReference =
        ThemeColorReference(ThemeColorType.CUSTOM_ARGB, argb)

    private fun role(value: String): ThemeColorReference =
        ThemeColorReference(ThemeColorType.MATERIAL_ROLE, value)

    private class FailingFileSystem : ThemeFileSystem {
        private val delegate = DefaultThemeFileSystem
        var failMoveTarget: String? = null
        var moveFailureHits: Int = 0
        var writeFailureAfter: Int = -1
        var writeFailure: Throwable? = null
        private var writes = 0

        override fun ensureDirectory(directory: File): Boolean = delegate.ensureDirectory(directory)
        override fun exists(file: File): Boolean = delegate.exists(file)
        override fun readBytes(file: File): ByteArray = delegate.readBytes(file)
        override fun writeBytes(file: File, bytes: ByteArray) {
            if (writeFailureAfter >= 0 && writes++ >= writeFailureAfter) {
                throw writeFailure ?: IllegalStateException("write failure")
            }
            delegate.writeBytes(file, bytes)
        }
        override fun copyFile(source: File, target: File) = delegate.copyFile(source, target)
        override fun moveAtomically(source: File, target: File) {
            if (failMoveTarget != null && target.name == failMoveTarget) {
                moveFailureHits++
                throw java.io.IOException("move failure")
            }
            delegate.moveAtomically(source, target)
        }
        override fun publishNoReplace(source: File, target: File) = delegate.publishNoReplace(source, target)
        override fun delete(file: File): Boolean = delegate.delete(file)
        override fun listFiles(directory: File): List<File> = delegate.listFiles(directory)
    }
}
