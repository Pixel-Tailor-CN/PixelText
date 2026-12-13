package vip.mystery0.pixel.text.data.theme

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
import net.lingala.zip4j.model.ZipParameters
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
import vip.mystery0.pixel.text.data.backup.BackupThemeLibraryCodec
import vip.mystery0.pixel.text.data.backup.MAX_BACKUP_ENTRIES_V1
import vip.mystery0.pixel.text.data.backup.MAX_BACKUP_ENTRIES_V2
import vip.mystery0.pixel.text.data.backup.MAX_BACKUP_SETTINGS_BYTES_V1
import vip.mystery0.pixel.text.data.backup.MAX_BACKUP_SETTINGS_BYTES_V2
import vip.mystery0.pixel.text.data.backup.MAX_BACKUP_THEME_IMAGE_BYTES
import vip.mystery0.pixel.text.data.backup.PORTABLE_PREFERENCE_SPECS
import vip.mystery0.pixel.text.data.backup.ThemeBackupImageValidator
import vip.mystery0.pixel.text.data.backup.backupEntryLimitFor
import vip.mystery0.pixel.text.data.backup.backupSettingsLimitFor
import vip.mystery0.pixel.text.data.repository.ThemeConfigurationRepositoryImpl
import vip.mystery0.pixel.text.data.repository.ThemeLibraryRepositoryImpl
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
        val snapshot = sourceRepository.acquireAssetSnapshot()
        val payloads = codec()
        try {
            payloads.exportAssets(backupDir, snapshot.library, assetResolver(sourceAssets))
            payloads.writeSettings(
                backupDir,
                BackupSettings(
                    version = 2,
                    preferences = PORTABLE_PREFERENCE_SPECS,
                    themeLibrary = snapshot.library,
                    includeNormal = true,
                    includeSpam = false,
                    includeArchived = true,
                ),
            )
        } finally {
            snapshot.release()
        }
        val archive = temporary.newFile("full.ptbackup")
        packageDirectory(backupDir, archive, schemaVersion = 2, sections = listOf(BackupSection.SETTINGS))
        val preview = temporary.newFolder("full_preview")
        val manifest = core.inspect(archive, null, preview)
        core.verifyStaged(preview, manifest)
        assertEquals(2, manifest.schemaVersion)
        assertEquals(setOf(BackupSection.SETTINGS), manifest.sections.toSet())
        assertEquals(
            sourceLibrary.referencedAssets().size + 1,
            manifest.entries.size,
        )

        val targetLibrary = ThemeLibrary(
            activeThemeId = "theme_existing",
            appearanceMode = ThemeModePreference.LIGHT,
            readingPreferences = ReadingPreferences(showSimInfo = true, inputPlaceholder = "本机", textScale = 1.1f),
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
        writeAssets(targetAssets, listOf("existing_bg"))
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
        assertTrue(File(targetAssets, "existing_bg.webp").isFile)

        val validated = payloads.validate(
            preview,
            2,
            backupSettingsLimitFor(2),
            validator,
        )
        assertEquals(BackupThemeRestoreMode.REPLACE_LIBRARY, validated.themeRestoreMode)
        val result = payloads.restoreLibrary(preview, validated, targetRepository, validator)
        assertTrue(result.isSuccess)

        val restored = targetRepository.library.value
        assertEquals(ThemeModePreference.DARK, restored.appearanceMode)
        assertEquals(ReadingPreferences(showSimInfo = false, inputPlaceholder = "写点什么", textScale = 1.35f), restored.readingPreferences)
        assertEquals(1, restored.installedThemes.count { it.id == BUILTIN_THEME_ID })
        assertEquals(sourceLibrary.installedThemes.size, restored.installedThemes.size)
        assertNull(restored.findTheme("theme_existing"))
        assertNull(restored.findTheme("theme_a"))
        assertNull(restored.findTheme("theme_b"))
        val restoredActive = restored.activeTheme()
        val sourceActive = sourceLibrary.activeTheme()
        assertEquals(sourceActive.displayName, restoredActive.displayName)
        assertEquals(sourceActive.originalDisplayName, restoredActive.originalDisplayName)
        assertEquals(sourceActive.publicInfo, restoredActive.publicInfo)
        assertEquals(sourceActive.source, restoredActive.source)
        assertEquals(sourceActive.installedAt, restoredActive.installedAt)
        assertEquals(sourceActive.revision, restoredActive.revision)
        assertNotEquals(sourceActive.id, restoredActive.id)
        assertEquals(sourceActive.effectiveVisuals().colorSource, restoredActive.effectiveVisuals().colorSource)
        val restoredVisuals = restoredActive.effectiveVisuals()
        assertNotNull(restoredActive.original.detail.backgrounds.dark.image)
        assertEquals(ThemeBackgroundKind.NONE, restoredVisuals.globalBackground.light.kind)
        assertEquals(ThemeBackgroundKind.IMAGE, restoredVisuals.detail.backgrounds.light.kind)
        assertNotNull(restoredVisuals.detail.backgrounds.light.image)
        val restoredInactive = restored.installedThemes.single { it.installedAt == 2000L }
        val sourceInactive = sourceLibrary.findTheme("theme_b")!!
        assertEquals(sourceInactive.displayName, restoredInactive.displayName)
        assertEquals(sourceInactive.source, restoredInactive.source)
        assertEquals(
            restoredActive.original.detail.backgrounds.light.image,
            restoredInactive.original.detail.backgrounds.light.image,
        )
        assertEquals(
            ref("detail_author_light"),
            sourceActive.original.detail.backgrounds.light.image,
        )
        assertEquals(
            ref("detail_author_dark"),
            sourceActive.original.detail.backgrounds.dark.image,
        )
        assertEquals(
            sourceActive.effectiveVisuals().detail.backgrounds.useSameBackgroundImage,
            restoredActive.effectiveVisuals().detail.backgrounds.useSameBackgroundImage,
        )
        assertEquals(
            sourceActive.effectiveVisuals().detail.backgrounds.sharedBackgroundImageMode,
            restoredActive.effectiveVisuals().detail.backgrounds.sharedBackgroundImageMode,
        )
        assertEquals(
            sourceActive.effectiveVisuals().detail.backgrounds.light.kind,
            restoredActive.effectiveVisuals().detail.backgrounds.light.kind,
        )
        assertNotEquals(
            "theme_a",
            restoredActive.id,
        )
        assertEquals(sourceLibrary.installedThemes.size, restored.installedThemes.size)
        assertTrue(
            restored.installedThemes.all {
                it.id == BUILTIN_THEME_ID || it.id.startsWith("restored_")
            },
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

        // 打开中的旧编辑会话不能绑定新安装项。
        assertEquals(oldId, session.target.themeId)
        val saved = facade.saveForTarget(session.target, session.configuration) { session.configuration }
        assertTrue(saved is ThemeConfigurationSaveResult.TargetMissing)
        assertNull(restored.findTheme(oldId))

        // 已提交结果在磁盘重开后仍可用。
        val reopened = repository(targetIndex, targetAssets, targetDrafts)
        assertTrue(reopened.ensureLoaded().isSuccess)
        assertEquals(restored, reopened.library.value)
        val reopenedActive = reopened.library.value.activeTheme()
        assertEquals(restored.activeThemeId, reopenedActive.id)
        assertEquals(restoredActive.effectiveVisuals(), reopenedActive.effectiveVisuals())
        oldRefs.forEach { old ->
            val new = oldToNew.getValue(old.assetId)
            assertTrue(File(targetAssets, "${new.assetId}.webp").isFile)
        }
        facade.releaseEditSession(session)
    }

    @Test
    fun legacyBackupPreservesOtherInstalls() = runBlocking {
        val targetLibrary = targetWithExistingTheme()
        persistTarget(targetLibrary)
        val targetRepository = repository(targetIndex, targetAssets, targetDrafts)
        assertTrue(targetRepository.ensureLoaded().isSuccess)
        val beforeOther = targetLibrary.findTheme("theme_existing")!!
        val beforeAppearance = targetLibrary.appearanceMode

        val backupDir = temporary.newFolder("legacy_backup")
        val settings = temporary.newFolder("legacy_settings")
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
        val settingsJson = legacySettingsJson(themeJson)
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
        val validated = payloads.validate(preview, 1, backupSettingsLimitFor(1), validator)
        assertEquals(BackupThemeRestoreMode.LEGACY_MIGRATE_THEME, validated.themeRestoreMode)
        assertTrue(payloads.restoreLegacy(preview, validated, targetRepository, validator).isSuccess)

        val restored = targetRepository.library.value
        assertEquals(beforeAppearance, restored.appearanceMode)
        assertEquals(beforeOther, restored.findTheme("theme_existing"))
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
        assertTrue(File(targetAssets, "existing_bg.webp").isFile)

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
        assertTrue(File(targetAssets, "existing_bg.webp").isFile)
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
                preferences = PORTABLE_PREFERENCE_SPECS,
                themeLibrary = sourceLibrary,
            ),
        )
        val targetLibrary = targetWithExistingTheme()
        persistTarget(targetLibrary)
        val targetRepository = repository(targetIndex, targetAssets, targetDrafts)
        assertTrue(targetRepository.ensureLoaded().isSuccess)
        val beforeLibrary = targetRepository.library.value
        val beforeIndex = File(targetIndex, THEME_LIBRARY_FILE_NAME).readBytes()
        val beforeAssets = targetAssets.listFiles()!!.map { it.name to it.readBytes().contentHashCode() }.toSet()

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
                core.verifyStaged(preview, manifest)
                payloads.validate(preview, manifest.schemaVersion, backupSettingsLimitFor(manifest.schemaVersion), validator)
            }
            assertEquals(expected, error.reason)
            assertEquals(beforeLibrary, targetRepository.library.value)
            assertArrayEquals(beforeIndex, File(targetIndex, THEME_LIBRARY_FILE_NAME).readBytes())
            assertEquals(beforeAssets, targetAssets.listFiles()!!.map { it.name to it.readBytes().contentHashCode() }.toSet())
        }

        assertRejected(BackupFailureReason.INTEGRITY_FAILED) { dir ->
            val manifest = rebuildManifest(dir, schemaVersion = 2)
            File(dir, "theme/detail_author_light.webp").writeBytes(bytes("changed"))
            zipDirectory(dir, temporary.newFile("wrong_sha.ptbackup"), manifest)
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
        assertRejected(BackupFailureReason.THEME_REFERENCE_MISMATCH) { dir ->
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
        assertRejected(BackupFailureReason.THEME_REFERENCE_MISMATCH) { dir ->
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

        // 有效包仍可校验，说明拒绝来自内容而不是无关格式错误。
        val validArchive = temporary.newFile("valid.ptbackup")
        zipDirectory(validDir, validArchive, rebuildManifest(validDir, schemaVersion = 2))
        val validPreview = temporary.newFolder("valid_preview")
        val manifest = core.inspect(validArchive, null, validPreview)
        assertEquals(2, manifest.schemaVersion)
        val validated = payloads.validate(validPreview, 2, backupSettingsLimitFor(2), validator)
        assertEquals(BackupThemeRestoreMode.REPLACE_LIBRARY, validated.themeRestoreMode)
        assertEquals(beforeLibrary, targetRepository.library.value)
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
            BackupSettings(version = 2, preferences = PORTABLE_PREFERENCE_SPECS, themeLibrary = sourceLibrary),
        )
        val archive = temporary.newFile("staged.ptbackup")
        packageDirectory(backupDir, archive, 2, listOf(BackupSection.SETTINGS))
        val preview = temporary.newFolder("staged_preview")
        val manifest = core.inspect(archive, null, preview)
        val validated = payloads.validate(preview, 2, backupSettingsLimitFor(2), validator)
        File(preview, "theme/detail_user.webp").writeBytes(byteArrayOf(0, 1, 2, 3))
        val targetLibrary = targetWithExistingTheme()
        persistTarget(targetLibrary)
        val targetRepository = repository(targetIndex, targetAssets, targetDrafts)
        assertTrue(targetRepository.ensureLoaded().isSuccess)
        val error = assertFailure { core.verifyStaged(preview, manifest) }
        assertEquals(BackupFailureReason.INTEGRITY_FAILED, error.reason)
        // 校验失败不进入提交，本机库与旧图保持。
        assertEquals(targetLibrary, targetRepository.library.value)
        assertTrue(File(targetAssets, "existing_bg.webp").isFile)
        assertFalse(payloads.restoreLibrary(preview, validated, targetRepository, validator).isSuccess)
        assertEquals(targetLibrary, targetRepository.library.value)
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
            BackupSettings(version = 2, preferences = PORTABLE_PREFERENCE_SPECS, themeLibrary = sourceLibrary),
        )
        val archive = temporary.newFile("commit.ptbackup")
        packageDirectory(backupDir, archive, 2, listOf(BackupSection.SETTINGS))
        val preview = temporary.newFolder("commit_preview")
        core.inspect(archive, null, preview)
        val validated = payloads.validate(preview, 2, backupSettingsLimitFor(2), validator)

        val targetLibrary = targetWithExistingTheme()
        persistTarget(targetLibrary)
        val fs = FailingFileSystem()
        val targetRepository = repository(targetIndex, targetAssets, targetDrafts, fs = fs)
        assertTrue(targetRepository.ensureLoaded().isSuccess)
        val beforeIndex = File(targetIndex, THEME_LIBRARY_FILE_NAME).readBytes()
        val beforeAssets = targetAssets.listFiles()!!.map { it.name }.toSet()
        fs.failMoveTarget = THEME_LIBRARY_FILE_NAME
        val result = payloads.restoreLibrary(preview, validated, targetRepository, validator)
        assertTrue(result.isFailure)
        assertEquals(targetLibrary, targetRepository.library.value)
        assertArrayEquals(beforeIndex, File(targetIndex, THEME_LIBRARY_FILE_NAME).readBytes())
        assertEquals(beforeAssets, targetAssets.listFiles()!!.map { it.name }.toSet())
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
            BackupSettings(version = 2, preferences = PORTABLE_PREFERENCE_SPECS, themeLibrary = sourceLibrary),
        )
        val archive = temporary.newFile("cancel.ptbackup")
        packageDirectory(backupDir, archive, 2, listOf(BackupSection.SETTINGS))
        val preview = temporary.newFolder("cancel_preview")
        core.inspect(archive, null, preview)
        val validated = payloads.validate(preview, 2, backupSettingsLimitFor(2), validator)

        val targetLibrary = targetWithExistingTheme()
        persistTarget(targetLibrary)
        val fs = FailingFileSystem().apply {
            copyFailureAfter = 2
            copyFailure = CancellationException("cancelled during staging")
        }
        val targetRepository = repository(targetIndex, targetAssets, targetDrafts, fs = fs)
        assertTrue(targetRepository.ensureLoaded().isSuccess)
        val beforeAssets = targetAssets.listFiles()!!.map { it.name }.toSet()
        try {
            payloads.restoreLibrary(preview, validated, targetRepository, validator)
            fail("restore should be cancelled")
        } catch (_: CancellationException) {
        }
        assertEquals(targetLibrary, targetRepository.library.value)
        assertEquals(beforeAssets, targetAssets.listFiles()!!.map { it.name }.toSet())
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
            BackupSettings(version = 2, preferences = PORTABLE_PREFERENCE_SPECS, themeLibrary = mediumLibrary),
        )
        val mediumArchive = temporary.newFile("v2_medium.ptbackup")
        packageDirectory(mediumDir, mediumArchive, 2, listOf(BackupSection.SETTINGS))
        val mediumPreview = temporary.newFolder("v2_medium_preview")
        val mediumManifest = core.inspect(mediumArchive, null, mediumPreview)
        assertTrue(mediumManifest.entries.size > MAX_BACKUP_ENTRIES_V1)
        assertEquals(BackupThemeRestoreMode.REPLACE_LIBRARY,
            payloads.validate(mediumPreview, 2, backupSettingsLimitFor(2), validator).themeRestoreMode)

        val boundaryLibrary = largeLibrary(MAX_BACKUP_ENTRIES_V2 - 2)
        val boundaryAssets = temporary.newFolder("v2_boundary_assets")
        writeLargeAssets(boundaryAssets, MAX_BACKUP_ENTRIES_V2 - 2)
        val boundaryDir = temporary.newFolder("v2_boundary")
        payloads.exportAssets(boundaryDir, boundaryLibrary, assetResolver(boundaryAssets))
        payloads.writeSettings(
            boundaryDir,
            BackupSettings(version = 2, preferences = PORTABLE_PREFERENCE_SPECS, themeLibrary = boundaryLibrary),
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
            BackupSettings(version = 2, preferences = PORTABLE_PREFERENCE_SPECS, themeLibrary = overLibrary),
        )
        val overArchive = temporary.newFile("v2_over.ptbackup")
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
        fun v2Dir(name: String, limit: Long, over: Boolean): File {
            val dir = temporary.newFolder(name)
            payloads.exportAssets(dir, sourceLibrary, assetResolver(sourceAssets))
            payloads.writeSettings(
                dir,
                BackupSettings(version = 2, preferences = PORTABLE_PREFERENCE_SPECS, themeLibrary = sourceLibrary),
            )
            padSettings(File(dir, "settings.json"), limit, over)
            return dir
        }
        val validDir = v2Dir("v2_size_ok", MAX_BACKUP_SETTINGS_BYTES_V2, over = false)
        val validArchive = temporary.newFile("v2_size_ok.ptbackup")
        packageDirectory(validDir, validArchive, 2, listOf(BackupSection.SETTINGS))
        val validPreview = temporary.newFolder("v2_size_ok_preview")
        core.inspect(validArchive, null, validPreview)
        assertTrue(File(validPreview, "settings.json").length() <= MAX_BACKUP_SETTINGS_BYTES_V2)
        payloads.validate(validPreview, 2, backupSettingsLimitFor(2), validator)

        val overDir = v2Dir("v2_size_over", MAX_BACKUP_SETTINGS_BYTES_V2, over = true)
        val overArchive = temporary.newFile("v2_size_over.ptbackup")
        zipDirectory(overDir, overArchive, rebuildManifest(overDir, schemaVersion = 2))
        val over = assertFailure { core.inspect(overArchive, null, temporary.newFolder("v2_size_over_preview")) }
        assertEquals(BackupFailureReason.SIZE_LIMIT, over.reason)

        val v1Dir = temporary.newFolder("v1_size_over")
        File(v1Dir, "settings.json").writeText(
            legacySettingsJson("""{"schemaVersion":1,"conversationDetail":{}}"""),
        )
        padSettings(File(v1Dir, "settings.json"), MAX_BACKUP_SETTINGS_BYTES_V1, over = true)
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
            BackupSettings(version = 2, preferences = PORTABLE_PREFERENCE_SPECS, themeLibrary = library),
        )
        val archive = temporary.newFile("image_ok.ptbackup")
        packageDirectory(dir, archive, 2, listOf(BackupSection.SETTINGS))
        val preview = temporary.newFolder("image_ok_preview")
        core.inspect(archive, null, preview)
        assertEquals(
            BackupThemeRestoreMode.REPLACE_LIBRARY,
            payloads.validate(preview, 2, backupSettingsLimitFor(2), validator).themeRestoreMode,
        )

        val overDir = temporary.newFolder("image_over")
        File(overDir, "theme/one_big.webp").parentFile!!.mkdirs()
        File(overDir, "theme/one_big.webp").writeBytes(bigImage(MAX_BACKUP_THEME_IMAGE_BYTES + 1))
        payloads.writeSettings(
            overDir,
            BackupSettings(version = 2, preferences = PORTABLE_PREFERENCE_SPECS, themeLibrary = library),
        )
        val overArchive = temporary.newFile("image_over.ptbackup")
        packageDirectory(overDir, overArchive, 2, listOf(BackupSection.SETTINGS))
        val over = assertFailure { core.inspect(overArchive, null, temporary.newFolder("image_over_preview")) }
        assertEquals(BackupFailureReason.SIZE_LIMIT, over.reason)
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
            BackupSettings(version = 2, preferences = PORTABLE_PREFERENCE_SPECS, themeLibrary = sourceLibrary),
        )
        val archive = temporary.newFile("encrypted.ptbackup")
        packageDirectory(
            backupDir,
            archive,
            2,
            listOf(BackupSection.SETTINGS),
            password = "correct".toCharArray(),
        )
        val preview = temporary.newFolder("encrypted_ok")
        val manifest = core.inspect(archive, "correct".toCharArray(), preview)
        assertEquals(2, manifest.schemaVersion)
        var wrongRejected = false
        try {
            core.inspect(archive, "wrong".toCharArray(), temporary.newFolder("encrypted_wrong"))
        } catch (_: Exception) {
            wrongRejected = true
        }
        assertTrue(wrongRejected)
        val missing = assertFailure { core.inspect(archive, null, temporary.newFolder("encrypted_missing")) }
        assertEquals(BackupFailureReason.ENCRYPTED_NEEDS_PASSWORD, missing.reason)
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
        codec().exportAssets(dir, snapshot.library, assetResolver(sourceAssets))
        assertArrayEquals(bytes("snap_bg"), File(dir, "theme/snap_bg.webp").readBytes())
        snapshot.release()
        assertFalse(File(sourceAssets, "snap_bg.webp").exists())
    }

    @Test
    fun corruptLocalLibraryBlocksSnapshotAndLeavesData() = runBlocking {
        File(sourceIndex, THEME_LIBRARY_FILE_NAME).writeText("{truncated")
        val repository = repository(sourceIndex, sourceAssets, sourceDrafts)
        assertTrue(repository.ensureLoaded().isFailure)
        assertTrue(repository.loadState.value is ThemeLibraryLoadState.Failed)
        var snapshotBlocked = false
        try {
            repository.acquireAssetSnapshot()
        } catch (_: Exception) {
            snapshotBlocked = true
        }
        assertTrue(snapshotBlocked)
        assertFalse(File(temporary.root, "settings.json").exists())
        assertTrue(File(sourceIndex, THEME_LIBRARY_FILE_NAME).isFile)
    }

    @Test
    fun exportMissingAssetFailsWithoutWritingSettings() = runBlocking {
        val library = singleImageLibrary()
        persist(sourceIndex, library)
        val repository = repository(sourceIndex, sourceAssets, sourceDrafts)
        assertTrue(repository.ensureLoaded().isSuccess)
        val dir = temporary.newFolder("missing_asset")
        val snapshot = repository.acquireAssetSnapshot()
        try {
            val error = assertFailure {
                codec().exportAssets(dir, snapshot.library, assetResolver(sourceAssets))
            }
            assertEquals(BackupFailureReason.THEME_IMAGE_MISSING, error.reason)
            assertFalse(File(dir, "settings.json").exists())
        } finally {
            snapshot.release()
        }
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
                        background = ThemeBackground.image(ref("list_user")),
                    ),
                ),
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.image(ref("detail_user")),
                        sentBubbleColor = ThemeColorSelection.inherit(),
                    ),
                    dark = ConversationDetailAppearanceOverrides(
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
        withManifest: Boolean,
    ): File = zipDirectory(
        directory,
        archive,
        rebuildManifest(directory, schemaVersion = 2),
    )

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
        val moshi = com.squareup.moshi.Moshi.Builder().build()
        val prefs = moshi.adapter<List<vip.mystery0.pixel.text.data.backup.PortablePreference>>(
            com.squareup.moshi.Types.newParameterizedType(
                List::class.java,
                vip.mystery0.pixel.text.data.backup.PortablePreference::class.java,
            ),
        ).toJson(PORTABLE_PREFERENCE_SPECS)
        return """{"preferences":$prefs,"theme":$themeJson,"includeNormal":true,"includeSpam":false,"includeArchived":false}"""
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

    private fun ref(assetId: String): ThemeImageReference = ThemeImageReference(assetId)

    private fun bytes(tag: String): ByteArray = "IMG1$tag".toByteArray()

    private fun custom(argb: String): ThemeColorReference =
        ThemeColorReference(ThemeColorType.CUSTOM_ARGB, argb)

    private fun role(value: String): ThemeColorReference =
        ThemeColorReference(ThemeColorType.MATERIAL_ROLE, value)

    private class FailingFileSystem : ThemeFileSystem {
        private val delegate = DefaultThemeFileSystem
        var failMoveTarget: String? = null
        var copyFailureAfter: Int = -1
        var copyFailure: Throwable? = null
        private var copies = 0

        override fun ensureDirectory(directory: File): Boolean = delegate.ensureDirectory(directory)
        override fun exists(file: File): Boolean = delegate.exists(file)
        override fun readBytes(file: File): ByteArray = delegate.readBytes(file)
        override fun writeBytes(file: File, bytes: ByteArray) = delegate.writeBytes(file, bytes)
        override fun copyFile(source: File, target: File) {
            if (copyFailureAfter >= 0 && copies++ >= copyFailureAfter) {
                throw copyFailure ?: IllegalStateException("copy failure")
            }
            delegate.copyFile(source, target)
        }
        override fun moveAtomically(source: File, target: File) {
            if (failMoveTarget != null && target.name == failMoveTarget) {
                throw java.io.IOException("move failure")
            }
            delegate.moveAtomically(source, target)
        }
        override fun publishNoReplace(source: File, target: File) = delegate.publishNoReplace(source, target)
        override fun delete(file: File): Boolean = delegate.delete(file)
        override fun listFiles(directory: File): List<File> = delegate.listFiles(directory)
    }
}
