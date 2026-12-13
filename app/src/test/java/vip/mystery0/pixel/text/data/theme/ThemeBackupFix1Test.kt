package vip.mystery0.pixel.text.data.theme

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import vip.mystery0.pixel.text.data.backup.BackupArchiveCore
import vip.mystery0.pixel.text.data.backup.BackupFailure
import vip.mystery0.pixel.text.data.backup.BackupFailureReason
import vip.mystery0.pixel.text.data.backup.BackupManifest
import vip.mystery0.pixel.text.data.backup.BackupSettings
import vip.mystery0.pixel.text.data.backup.BackupSettingsFlow
import vip.mystery0.pixel.text.data.backup.BackupThemeLibraryCodec
import vip.mystery0.pixel.text.data.backup.ThemeBackupImageValidator
import vip.mystery0.pixel.text.data.backup.backupSettingsLimitFor
import vip.mystery0.pixel.text.data.db.SenderWhitelistRuleEntity
import vip.mystery0.pixel.text.data.repository.ThemeLibraryRepositoryImpl
import vip.mystery0.pixel.text.data.repository.planBackupRuleMerge
import vip.mystery0.pixel.text.domain.backup.BackupOperationState
import vip.mystery0.pixel.text.domain.backup.BackupPhase
import vip.mystery0.pixel.text.domain.backup.BackupSection
import vip.mystery0.pixel.text.domain.backup.BackupSummary
import vip.mystery0.pixel.text.domain.backup.BackupThemeRestoreMode
import vip.mystery0.pixel.text.domain.spam.SenderWhitelistMatcher
import vip.mystery0.pixel.text.domain.spam.WhitelistRuleType
import vip.mystery0.pixel.text.domain.theme.BUILTIN_THEME_ID
import vip.mystery0.pixel.text.domain.theme.ConversationDetailColors
import vip.mystery0.pixel.text.domain.theme.ConversationDetailVisuals
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorType
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeModePreference
import vip.mystery0.pixel.text.domain.theme.ThemePublicInfo
import vip.mystery0.pixel.text.domain.theme.ThemeSource
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.normalized
import vip.mystery0.pixel.text.ui.screen.BackupRestoreModal
import vip.mystery0.pixel.text.ui.screen.hasSmsRestoreDetails
import vip.mystery0.pixel.text.ui.screen.resolveBackupModal

/**
 * 任务 2B 第一轮整改的先行红测：在 af5b8bb 上只调用既有入口，
 * 证明宽松校验会接受坏 v1/v2、空原版和丢失 Long 精度。
 * 生产修复后本文件转为回归测试。
 */
class ThemeBackupFix1Test {

    @get:Rule
    val temporary = TemporaryFolder()

    private lateinit var targetIndex: File
    private lateinit var targetAssets: File
    private lateinit var targetDrafts: File
    private val scopes = mutableListOf<kotlinx.coroutines.CoroutineScope>()
    private val core = BackupArchiveCore()
    private val validator = ThemeBackupImageValidator { file ->
        val bytes = file.readBytes()
        bytes.size >= 4 && bytes[0] == 'I'.code.toByte() &&
            bytes[1] == 'M'.code.toByte() && bytes[2] == 'G'.code.toByte() &&
            bytes[3] == '1'.code.toByte()
    }
    private val rawMapAdapter = Moshi.Builder().build().adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java),
    )

    private fun initialTargetLibrary(): ThemeLibrary = ThemeLibrary(
        activeThemeId = "local_theme",
        appearanceMode = ThemeModePreference.LIGHT,
        installedThemes = listOf(
            InstalledTheme.builtin(),
            InstalledTheme(
                id = "local_theme",
                displayName = "本机",
                originalDisplayName = "本机",
                installedAt = 1L,
                original = ThemeVisuals(
                    detail = ConversationDetailVisuals(
                        backgrounds = ThemeBackgrounds(
                            light = ThemeBackground.image(ThemeImageReference("existing_bg")),
                        ),
                    ),
                ),
            ),
        ),
    ).normalized()

    @Before
    fun setUp() {
        targetIndex = temporary.newFolder("target_library")
        targetAssets = temporary.newFolder("target_assets")
        targetDrafts = temporary.newFolder("target_drafts")
        File(targetAssets, "existing_bg.webp").writeBytes(bytes("existing"))
        persist(targetIndex, initialTargetLibrary())
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
        scopes.clear()
    }

    @Test
    fun legacyBackupRejectsMalformedFieldsInsteadOfNormalizingThem() = runBlocking {
        // 先验证真实合法的旧版基线（含未知扩展字段）能够正常校验并迁移，避免后续用例因无关结构错误而误杀。
        run {
            val validTheme = parseMutableMap(baseLegacyThemeJson()).apply {
                this["futureExtension"] = mutableMapOf<String, Any?>("note" to "ok")
            }
            val validSettings = legacySettingsMap(validTheme).apply {
                this["futureTopLevel"] = 1L
            }
            val dir = temporary.newFolder("legacy_valid_baseline")
            File(dir, "settings.json").writeText(rawMapAdapter.toJson(validSettings))
            val archive = temporary.newFile("legacy_valid_baseline.ptbackup")
            zipV1(dir, archive)
            val preview = temporary.newFolder("legacy_valid_baseline_preview")
            core.inspect(archive, null, preview)
            val codec = codec()
            val validated = codec.validate(preview, 1, backupSettingsLimitFor(1), validator)
            assertEquals(BackupThemeRestoreMode.LEGACY_MIGRATE_THEME, validated.themeRestoreMode)
        }

        val cases = linkedMapOf<String, Pair<BackupFailureReason, (MutableMap<String, Any?>) -> Unit>>(
            "color-number" to (BackupFailureReason.SETTINGS_INVALID to { settings ->
                legacyLight(settingsTheme(settings))["sentBubbleColor"] = 42L
            }),
            "color-unknown-type" to (BackupFailureReason.SETTINGS_INVALID to { settings ->
                legacyLight(settingsTheme(settings))["sentBubbleColor"] = mutableMapOf(
                    "type" to "FUTURE",
                    "value" to "#FF112233",
                )
            }),
            "color-bad-argb" to (BackupFailureReason.SETTINGS_INVALID to { settings ->
                legacyLight(settingsTheme(settings))["sentBubbleColor"] = mutableMapOf(
                    "type" to "CUSTOM_ARGB",
                    "value" to "#123",
                )
            }),
            "image-string" to (BackupFailureReason.SETTINGS_INVALID to { settings ->
                legacyLight(settingsTheme(settings))["backgroundImage"] = "not_an_object"
            }),
            "image-empty-object" to (BackupFailureReason.SETTINGS_INVALID to { settings ->
                legacyLight(settingsTheme(settings))["backgroundImage"] = mutableMapOf<String, Any?>()
            }),
            "scale-too-large" to (BackupFailureReason.SETTINGS_INVALID to { settings ->
                legacyModule(settingsTheme(settings))["textScale"] = 999.0
            }),
            "placeholder-too-long" to (BackupFailureReason.SETTINGS_INVALID to { settings ->
                legacyModule(settingsTheme(settings))["inputPlaceholder"] = "x".repeat(200)
            }),
            "float-schema" to (BackupFailureReason.SETTINGS_INVALID to { settings ->
                settingsTheme(settings)["schemaVersion"] = 1.9
            }),
            "missing-schema" to (BackupFailureReason.SETTINGS_INVALID to { settings ->
                settingsTheme(settings).remove("schemaVersion")
            }),
            "unsupported-schema" to (BackupFailureReason.THEME_LIBRARY_UNSUPPORTED to { settings ->
                settingsTheme(settings)["schemaVersion"] = 99L
            }),
            "mixed-library" to (BackupFailureReason.SETTINGS_INVALID to { settings ->
                settings["themeLibrary"] = rawSettings(libraryWithTheme())["themeLibrary"]
            }),
        )
        val caseFailures = mutableListOf<String>()
        cases.forEach { (name, entry) ->
            val (expectedReason, mutate) = entry
            val theme = parseMutableMap(baseLegacyThemeJson())
            val settings = legacySettingsMap(theme)
            mutate(settings)
            val dir = temporary.newFolder("legacy_${UUID.randomUUID()}")
            File(dir, "settings.json").writeText(rawMapAdapter.toJson(settings))
            val archive = temporary.newFile("legacy_${UUID.randomUUID()}.ptbackup")
            zipV1(dir, archive)
            val preview = temporary.newFolder("legacy_preview_${UUID.randomUUID()}")
            val manifest = core.inspect(archive, null, preview)
            val caseIndex = temporary.newFolder("legacy_idx_${UUID.randomUUID()}")
            val caseAssets = temporary.newFolder("legacy_assets_${UUID.randomUUID()}")
            val caseDrafts = temporary.newFolder("legacy_drafts_${UUID.randomUUID()}")
            File(caseAssets, "existing_bg.webp").writeBytes(bytes("existing"))
            persist(caseIndex, initialTargetLibrary())
            val caseRepo = repository(caseIndex, caseAssets, caseDrafts)
            assertTrue(caseRepo.ensureLoaded().isSuccess)
            val before = caseRepo.library.value
            val beforeIndex = File(caseIndex, THEME_LIBRARY_FILE_NAME).readBytes()
            val beforeAssetBytes = File(caseAssets, "existing_bg.webp").readBytes()
            val beforeAssetNames = caseAssets.listFiles().orEmpty().map { it.name }.sorted()
            val flow = BackupSettingsFlow(codec(), validator)
            var stage = "validate"
            val failure = try {
                val validated = flow.prepareRestore(preview, setOf(BackupSection.SETTINGS), manifest) {
                    core.verifyStaged(preview, manifest)
                }!!
                stage = "commit"
                flow.commitTheme(preview, validated, caseRepo)
                null
            } catch (error: BackupFailure) {
                error
            }
            val intact = before == caseRepo.library.value &&
                beforeIndex.contentEquals(File(caseIndex, THEME_LIBRARY_FILE_NAME).readBytes()) &&
                beforeAssetBytes.contentEquals(File(caseAssets, "existing_bg.webp").readBytes()) &&
                beforeAssetNames == caseAssets.listFiles().orEmpty().map { it.name }.sorted()
            if (stage != "validate" || failure == null) {
                caseFailures += "$name: expected validate failure $expectedReason, stage=$stage reason=${failure?.reason} intact=$intact"
            } else if (failure.reason != expectedReason) {
                caseFailures += "$name: expected $expectedReason at validate, got ${failure.reason} intact=$intact"
            } else if (!intact) {
                caseFailures += "$name: target library or assets mutated despite $expectedReason"
            }
        }
        assertTrue("legacy validate failures: $caseFailures", caseFailures.isEmpty())
    }

    @Test
    fun v2BackupRejectsFieldsSwallowedByLooseAdapters() = runBlocking {
        val baseLibrary = libraryWithTheme()
        val validWithPublicInfo = baseLibrary.copy(
            installedThemes = baseLibrary.installedThemes.map { item ->
                if (item.id == "theme_a") {
                    item.copy(
                        publicInfo = ThemePublicInfo(
                            author = "19",
                            description = "合法描述",
                            source = "合法来源",
                        ),
                    )
                } else {
                    item
                }
            },
        ).normalized()
        // 先验证完整合法的 v2 基线（含字符串 "19"、内置空 publicInfo、个人层缺失 opacity 继承及未知扩展字段）
        // 能够通过预览校验与完整恢复，确保后续负例只因目标缺陷在预览校验阶段被拒。
        run {
            val validRoot = rawSettings(validWithPublicInfo).apply {
                this["futureExtension"] = mutableMapOf<String, Any?>("flag" to true)
                library(this)["futureLibraryField"] = "vnext"
                @Suppress("UNCHECKED_CAST")
                (theme(this)["publicInfo"] as MutableMap<String, Any?>)["futurePublicField"] = 42L
            }
            val dir = temporary.newFolder("v2_valid_baseline")
            File(dir, "settings.json").writeText(rawMapAdapter.toJson(validRoot))
            val archive = temporary.newFile("v2_valid_baseline.ptbackup")
            zipV2(dir, archive)
            val preview = temporary.newFolder("v2_valid_baseline_preview")
            val manifest = core.inspect(archive, null, preview)
            val flow = BackupSettingsFlow(codec(), validator)
            val validated = flow.validate(preview, manifest)
            assertEquals(BackupThemeRestoreMode.REPLACE_LIBRARY, validated.themeRestoreMode)
            assertEquals(
                "19",
                validated.settings.themeLibrary?.findTheme("theme_a")?.publicInfo?.author,
            )
            val controlScope = kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
                .also { scopes += it }
            val controlRepo = ThemeLibraryRepositoryImpl(
                storage = ThemeLibraryStorage(
                    rootDir = temporary.newFolder("v2_valid_ctrl_index"),
                    moshi = createThemeMoshi(),
                    legacySource = null,
                ),
                assets = ThemeAssetStore(
                    assetsDir = temporary.newFolder("v2_valid_ctrl_assets"),
                    draftsDir = temporary.newFolder("v2_valid_ctrl_drafts"),
                ),
                scope = controlScope,
                ioDispatcher = Dispatchers.Unconfined,
            )
            assertTrue(controlRepo.ensureLoaded().isSuccess)
            flow.commitTheme(preview, validated, controlRepo)
            assertEquals("19", controlRepo.library.value.activeTheme().publicInfo.author)
        }

        val cases = linkedMapOf<String, Pair<BackupFailureReason, (MutableMap<String, Any?>) -> Unit>>(
            "color-number" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                theme(root).detailColor()["sentBubbleColor"] = 123L
            }),
            "color-empty-object" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                theme(root).detailColor()["sentBubbleColor"] = mutableMapOf<String, Any?>()
            }),
            "none-background-bad-image" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                theme(root).background("light")["image"] = "bad"
            }),
            "inherit-color-bad-reference" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                theme(root).detailOverride("light")["sentBubbleColor"] =
                    mutableMapOf<String, Any?>("kind" to "INHERIT", "reference" to "bad")
            }),
            "override-empty-detail-background" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                theme(root).detailOverride("light")["background"] = mutableMapOf<String, Any?>()
            }),
            "override-empty-detail-color" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                theme(root).detailOverride("light")["sentBubbleColor"] = mutableMapOf<String, Any?>()
            }),
            "override-empty-list-background" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                theme(root).listOverride("light")["background"] = mutableMapOf<String, Any?>()
            }),
            "override-empty-list-color" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                theme(root).listOverride("light")["rowBackgroundColor"] = mutableMapOf<String, Any?>()
            }),
            "publicinfo-author-number" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                theme(root)["publicInfo"] = mutableMapOf<String, Any?>("author" to 19L)
            }),
            "publicinfo-description-number" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                theme(root)["publicInfo"] = mutableMapOf<String, Any?>("description" to 123L)
            }),
            "publicinfo-source-number" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                theme(root)["publicInfo"] = mutableMapOf<String, Any?>("source" to 33L)
            }),
            "list-light-row-opacity-missing" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                theme(root).listOriginal("light").remove("rowBackgroundOpacity")
            }),
            "list-dark-row-opacity-missing" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                theme(root).listOriginal("dark").remove("rowBackgroundOpacity")
            }),
            "list-light-row-opacity-null" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                theme(root).listOriginal("light")["rowBackgroundOpacity"] = null
            }),
            "list-dark-row-opacity-string" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                theme(root).listOriginal("dark")["rowBackgroundOpacity"] = "0.3"
            }),
            "empty-original" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                theme(root)["original"] = mutableMapOf<String, Any?>()
            }),
            "missing-detail" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                (theme(root)["original"] as MutableMap<*, *>).remove("detail")
            }),
            "missing-builtin" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                val themes = library(root)["installedThemes"] as MutableList<Any?>
                themes.removeAt(0)
            }),
            "forged-builtin" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                val themes = library(root)["installedThemes"] as MutableList<Any?>
                @Suppress("UNCHECKED_CAST")
                (themes[0] as MutableMap<String, Any?>)["displayName"] = "伪内置"
            }),
            "forged-builtin-source" to (BackupFailureReason.THEME_LIBRARY_INVALID to { root ->
                theme(root)["source"] = "BUILTIN"
            }),
            "illegal-preference" to (BackupFailureReason.SETTINGS_INVALID to { root ->
                val prefs = root["preferences"] as MutableList<Any?>
                @Suppress("UNCHECKED_CAST")
                (prefs[0] as MutableMap<String, Any?>)["key"] = "unknown_key"
            }),
            "float-settings-version" to (BackupFailureReason.SETTINGS_INVALID to { root ->
                root["version"] = 2.0
            }),
            "mixed-theme" to (BackupFailureReason.SETTINGS_INVALID to { root ->
                root["theme"] = parseMutableMap(baseLegacyThemeJson())
            }),
        )
        val caseFailures = mutableListOf<String>()
        cases.forEach { (name, entry) ->
            val (expectedReason, mutate) = entry
            val root = rawSettings(baseLibrary)
            mutate(root)
            val dir = temporary.newFolder("v2_${UUID.randomUUID()}")
            val settingsJson = if (name == "list-light-row-opacity-null") {
                val serialized = rawMapAdapter.serializeNulls().toJson(root)
                val reparsed = parseMutableMap(serialized)
                val reparsedLight = theme(reparsed).listOriginal("light")
                assertTrue(
                    "explicit null rowBackgroundOpacity must be present in JSON",
                    reparsedLight.containsKey("rowBackgroundOpacity") &&
                        reparsedLight["rowBackgroundOpacity"] == null,
                )
                serialized
            } else {
                rawMapAdapter.toJson(root)
            }
            File(dir, "settings.json").writeText(settingsJson)
            val archive = temporary.newFile("v2_${UUID.randomUUID()}.ptbackup")
            zipV2(dir, archive)
            val preview = temporary.newFolder("v2_preview_${UUID.randomUUID()}")
            val manifest = core.inspect(archive, null, preview)
            val caseIndex = temporary.newFolder("v2_idx_${UUID.randomUUID()}")
            val caseAssets = temporary.newFolder("v2_assets_${UUID.randomUUID()}")
            val caseDrafts = temporary.newFolder("v2_drafts_${UUID.randomUUID()}")
            File(caseAssets, "existing_bg.webp").writeBytes(bytes("existing"))
            persist(caseIndex, initialTargetLibrary())
            val caseRepo = repository(caseIndex, caseAssets, caseDrafts)
            assertTrue(caseRepo.ensureLoaded().isSuccess)
            val before = caseRepo.library.value
            val beforeIndex = File(caseIndex, THEME_LIBRARY_FILE_NAME).readBytes()
            val beforeAssetBytes = File(caseAssets, "existing_bg.webp").readBytes()
            val beforeAssetNames = caseAssets.listFiles().orEmpty().map { it.name }.sorted()
            val flow = BackupSettingsFlow(codec(), validator)
            var stage = "validate"
            val failure = try {
                val validated = flow.prepareRestore(preview, setOf(BackupSection.SETTINGS), manifest) {
                    core.verifyStaged(preview, manifest)
                }!!
                stage = "commit"
                flow.commitTheme(preview, validated, caseRepo)
                null
            } catch (error: BackupFailure) {
                error
            }
            val intact = before == caseRepo.library.value &&
                beforeIndex.contentEquals(File(caseIndex, THEME_LIBRARY_FILE_NAME).readBytes()) &&
                beforeAssetBytes.contentEquals(File(caseAssets, "existing_bg.webp").readBytes()) &&
                beforeAssetNames == caseAssets.listFiles().orEmpty().map { it.name }.sorted()
            if (stage != "validate" || failure == null) {
                caseFailures += "$name: expected validate failure $expectedReason, stage=$stage reason=${failure?.reason} intact=$intact"
            } else if (failure.reason != expectedReason) {
                caseFailures += "$name: expected $expectedReason at validate, got ${failure.reason} intact=$intact"
            } else if (!intact) {
                caseFailures += "$name: target library or assets mutated despite $expectedReason"
            }
        }
        assertTrue("v2 validate failures: $caseFailures", caseFailures.isEmpty())
    }

    @Test
    fun v2BackupRejectsEmptyOriginalWithoutTouchingTarget() = runBlocking {
        val root = rawSettings(libraryWithTheme())
        theme(root)["original"] = mutableMapOf<String, Any?>()
        val dir = temporary.newFolder("empty_original")
        File(dir, "settings.json").writeText(rawMapAdapter.toJson(root))
        val archive = temporary.newFile("empty_original.ptbackup")
        zipV2(dir, archive)
        val preview = temporary.newFolder("empty_original_preview")
        core.inspect(archive, null, preview)
        val repository = repository()
        assertTrue(repository.ensureLoaded().isSuccess)
        val before = repository.library.value
        val beforeIndex = File(targetIndex, THEME_LIBRARY_FILE_NAME).readBytes()
        val beforeAssets = targetAssets.listFiles()!!.associate { it.name to it.readBytes().toList() }
        try {
            val codec = codec()
            val validated = codec.validate(preview, 2, backupSettingsLimitFor(2), validator)
            codec.restoreLibrary(preview, validated, repository, validator).getOrThrow()
            fail("empty original backup was accepted")
        } catch (error: BackupFailure) {
            assertEquals(BackupFailureReason.THEME_LIBRARY_INVALID, error.reason)
        }
        assertEquals(before, repository.library.value)
        assertArrayEquals(beforeIndex, File(targetIndex, THEME_LIBRARY_FILE_NAME).readBytes())
        assertEquals(beforeAssets, targetAssets.listFiles()!!.associate { it.name to it.readBytes().toList() })
    }

    @Test
    fun v2BackupRestoreKeepsLongInstalledAt() = runBlocking {
        val precise = 9_007_199_254_740_993L
        val library = libraryWithTheme().let { base ->
            base.copy(
                installedThemes = base.installedThemes.map {
                    if (it.id == "theme_a") it.copy(installedAt = precise, revision = precise) else it
                },
            ).normalized()
        }
        val dir = temporary.newFolder("long_backup")
        val codec = codec()
        codec.writeSettings(
            dir,
            BackupSettings(
                version = 2,
                preferences = testPortablePreferences(),
                themeLibrary = library,
            ),
        )
        val archive = temporary.newFile("long.ptbackup")
        zipV2(dir, archive)
        val preview = temporary.newFolder("long_preview")
        core.inspect(archive, null, preview)
        val validated = codec.validate(preview, 2, backupSettingsLimitFor(2), validator)
        val repository = repository()
        assertTrue(codec.restoreLibrary(preview, validated, repository, validator).isSuccess)
        val reopened = repository()
        assertTrue(reopened.ensureLoaded().isSuccess)
        val restoredTheme = reopened.library.value.installedThemes.single { it.id != BUILTIN_THEME_ID }
        assertEquals(precise, restoredTheme.installedAt)
        assertEquals(precise, restoredTheme.revision)
    }

    @Test
    fun localIndexKeepsLongRevisionAndInstalledAt() {
        val precise = 9_007_199_254_740_993L
        val library = ThemeLibrary(
            installedThemes = listOf(
                InstalledTheme.builtin(),
                InstalledTheme(
                    id = "theme_long",
                    displayName = "长整数",
                    originalDisplayName = "长整数",
                    source = ThemeSource.CREATED,
                    installedAt = precise,
                    revision = precise,
                ),
            ),
        ).normalized()
        persist(targetIndex, library)
        val storage = ThemeLibraryStorage(
            rootDir = targetIndex,
            moshi = createThemeMoshi(),
            legacySource = null,
        )
        val loaded = (storage.load() as ThemeStorageLoadResult.Success).library
        val theme = loaded.findTheme("theme_long")!!
        assertEquals(precise, theme.installedAt)
        assertEquals(precise, theme.revision)
    }

    @Test
    fun backupModalResolutionPrioritizesErrorOverInterruptedAndCompleted() {
        val errorWhileProtected = BackupOperationState(
            phase = BackupPhase.FAILED,
            errorMessage = "权限缺失",
            restoreProtected = true,
        )
        assertEquals(
            BackupRestoreModal.ERROR,
            resolveBackupModal(errorWhileProtected, showInterruptedDialog = true),
        )
        val afterErrorCleared = errorWhileProtected.copy(errorMessage = null)
        assertEquals(
            BackupRestoreModal.INTERRUPTED,
            resolveBackupModal(afterErrorCleared, showInterruptedDialog = true),
        )
        assertEquals(
            BackupRestoreModal.NONE,
            resolveBackupModal(afterErrorCleared, showInterruptedDialog = false),
        )
        assertEquals(
            BackupRestoreModal.NONE,
            resolveBackupModal(
                BackupOperationState(phase = BackupPhase.RESTORING, restoreProtected = true),
                showInterruptedDialog = true,
            ),
        )
        assertEquals(
            BackupRestoreModal.COMPLETED,
            resolveBackupModal(
                BackupOperationState(phase = BackupPhase.COMPLETED, restoreProtected = false),
                showInterruptedDialog = false,
            ),
        )
    }

    @Test
    fun backupSummarySmsDetailsDistinguishesNoSmsFromInterruptedSmsProgress() {
        assertEquals(
            false,
            BackupSummary(
                completedSections = setOf(BackupSection.RULES, BackupSection.SETTINGS),
            ).hasSmsRestoreDetails(),
        )
        assertEquals(
            true,
            BackupSummary(
                completedSections = setOf(BackupSection.SMS),
            ).hasSmsRestoreDetails(),
        )
        assertEquals(
            true,
            BackupSummary(
                remaining = 5L,
                completedSections = setOf(BackupSection.RULES),
            ).hasSmsRestoreDetails(),
        )
        assertEquals(
            true,
            BackupSummary(inserted = 3L).hasSmsRestoreDetails(),
        )
        assertEquals(
            true,
            BackupSummary(existing = 1L).hasSmsRestoreDetails(),
        )
        assertEquals(
            true,
            BackupSummary(failed = 1L).hasSmsRestoreDetails(),
        )
        assertEquals(
            true,
            BackupSummary(convertedOutgoing = 1L).hasSmsRestoreDetails(),
        )
        assertEquals(
            true,
            BackupSummary(skippedAssociations = 1L).hasSmsRestoreDetails(),
        )
    }

    @Test
    fun backupRuleMergePlanDeduplicatesValidatesAndEnforcesLimit() {
        val existing = listOf(
            SenderWhitelistRuleEntity(1L, WhitelistRuleType.EXACT.name, "10086", 1L),
        )
        val incoming = listOf(
            SenderWhitelistRuleEntity(0L, WhitelistRuleType.EXACT.name, "10086", 2L),
            SenderWhitelistRuleEntity(0L, WhitelistRuleType.EXACT.name, "95588", 2L),
            SenderWhitelistRuleEntity(0L, WhitelistRuleType.EXACT.name, "95588", 3L),
            SenderWhitelistRuleEntity(0L, WhitelistRuleType.REGEX.name, "^1069.*$", 4L),
        )
        val plan = planBackupRuleMerge(existing, incoming) { "limit" }
        assertEquals(listOf("95588", "^1069.*$"), plan.additions.map { it.value })

        try {
            planBackupRuleMerge(
                existing,
                listOf(SenderWhitelistRuleEntity(0L, WhitelistRuleType.REGEX.name, "[", 5L)),
            ) { "limit" }
            fail("invalid regex rule should fail")
        } catch (_: IllegalArgumentException) {
        }

        val fullExisting = (1..SenderWhitelistMatcher.MAX_RULES).map { index ->
            SenderWhitelistRuleEntity(index.toLong(), WhitelistRuleType.EXACT.name, "1000$index", 1L)
        }
        val duplicateOnly = planBackupRuleMerge(
            fullExisting,
            listOf(SenderWhitelistRuleEntity(0L, WhitelistRuleType.EXACT.name, "10001", 2L)),
        ) { "limit" }
        assertTrue(duplicateOnly.additions.isEmpty())

        try {
            planBackupRuleMerge(
                fullExisting,
                listOf(SenderWhitelistRuleEntity(0L, WhitelistRuleType.EXACT.name, "999999", 2L)),
            ) { "exceeded" }
            fail("rule limit overflow should fail")
        } catch (error: IllegalArgumentException) {
            assertEquals("exceeded", error.message)
        }
    }

    private fun repository(
        index: File = targetIndex,
        assets: File = targetAssets,
        drafts: File = targetDrafts,
    ): ThemeLibraryRepositoryImpl {
        val scope = kotlinx.coroutines.CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            .also { scopes += it }
        return ThemeLibraryRepositoryImpl(
            storage = ThemeLibraryStorage(
                rootDir = index,
                moshi = createThemeMoshi(),
                legacySource = null,
            ),
            assets = ThemeAssetStore(assetsDir = assets, draftsDir = drafts),
            scope = scope,
            ioDispatcher = Dispatchers.Unconfined,
        )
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

    private fun codec(): BackupThemeLibraryCodec = BackupThemeLibraryCodec(
        newThemeId = { "restored_${UUID.randomUUID()}" },
        installedAt = { 9000L },
    )

    private fun libraryWithTheme(): ThemeLibrary = ThemeLibrary(
        activeThemeId = "theme_a",
        readingPreferences = ReadingPreferences(false, "写点什么", 1.35f),
        installedThemes = listOf(
            InstalledTheme.builtin(),
            InstalledTheme(
                id = "theme_a",
                displayName = "主题 A",
                originalDisplayName = "主题 A",
                source = ThemeSource.CREATED,
                installedAt = 2L,
                revision = 1L,
                original = ThemeVisuals(
                    detail = ConversationDetailVisuals(
                        light = ConversationDetailColors(
                            sentBubbleColor = ThemeColorReference(
                                ThemeColorType.CUSTOM_ARGB,
                                "#FF112233",
                            ),
                        ),
                        backgrounds = ThemeBackgrounds(
                            light = ThemeBackground.none(),
                            dark = ThemeBackground.none(),
                        ),
                    ),
                ),
            ),
        ),
    ).normalized()

    @Suppress("UNCHECKED_CAST")
    private fun parseMutableMap(json: String): MutableMap<String, Any?> =
        deepMutableCopy(parseJsonObjectPreservingLongs(json)) as MutableMap<String, Any?>

    private fun deepMutableCopy(value: Any?): Any? = when (value) {
        is Map<*, *> -> LinkedHashMap<String, Any?>(value.size).apply {
            for ((k, v) in value) {
                put(k as String, deepMutableCopy(v))
            }
        }
        is List<*> -> value.mapTo(mutableListOf()) { deepMutableCopy(it) }
        else -> value
    }

    private fun rawSettings(library: ThemeLibrary): MutableMap<String, Any?> =
        parseMutableMap(
            Moshi.Builder()
                .add(vip.mystery0.pixel.text.domain.theme.ThemeColorReferenceAdapter.FACTORY)
                .add(vip.mystery0.pixel.text.domain.theme.ThemeImageReferenceAdapter.FACTORY)
                .build()
                .adapter(BackupSettings::class.java)
                .toJson(
                    BackupSettings(
                        version = 2,
                        preferences = testPortablePreferences(),
                        themeLibrary = library,
                    ),
                ),
        )

    private fun settingsTheme(settings: MutableMap<String, Any?>): MutableMap<String, Any?> =
        settings["theme"] as MutableMap<String, Any?>

    private fun library(root: MutableMap<String, Any?>): MutableMap<String, Any?> =
        root["themeLibrary"] as MutableMap<String, Any?>

    private fun theme(root: MutableMap<String, Any?>): MutableMap<String, Any?> =
        (library(root)["installedThemes"] as MutableList<Any?>)[1] as MutableMap<String, Any?>

    private fun MutableMap<*, *>.detailColor(): MutableMap<String, Any?> =
        (((this["original"] as MutableMap<String, Any?>)["detail"]
            as MutableMap<String, Any?>)["light"] as MutableMap<String, Any?>)

    private fun MutableMap<*, *>.detailOverride(mode: String): MutableMap<String, Any?> =
        (((this["overrides"] as MutableMap<String, Any?>)["detail"]
            as MutableMap<String, Any?>)[mode] as MutableMap<String, Any?>)

    private fun MutableMap<*, *>.listOverride(mode: String): MutableMap<String, Any?> =
        (((this["overrides"] as MutableMap<String, Any?>)["list"]
            as MutableMap<String, Any?>)[mode] as MutableMap<String, Any?>)

    private fun MutableMap<*, *>.listOriginal(mode: String): MutableMap<String, Any?> =
        (((this["original"] as MutableMap<String, Any?>)["list"]
            as MutableMap<String, Any?>)[mode] as MutableMap<String, Any?>)

    private fun MutableMap<*, *>.background(mode: String): MutableMap<String, Any?> =
        ((((this["original"] as MutableMap<String, Any?>)["detail"]
            as MutableMap<String, Any?>)["backgrounds"] as MutableMap<String, Any?>)[mode]
            as MutableMap<String, Any?>)

    private fun baseLegacyThemeJson(): String = """
        {
          "schemaVersion": 1,
          "conversationDetail": {
            "light": {
              "sentBubbleColor": {"type": "CUSTOM_ARGB", "value": "#ff112233"},
              "backgroundImage": null
            },
            "dark": {},
            "useSameBackgroundImage": false,
            "sharedBackgroundImageMode": "LIGHT",
            "generateColorsFromBackgroundImage": false,
            "showSimInfo": true,
            "inputPlaceholder": "",
            "textScale": 1.0
          }
        }
    """.trimIndent()

    private fun legacyModule(root: MutableMap<String, Any?>): MutableMap<String, Any?> =
        root["conversationDetail"] as MutableMap<String, Any?>

    private fun legacyLight(root: MutableMap<String, Any?>): MutableMap<String, Any?> =
        legacyModule(root)["light"] as MutableMap<String, Any?>

    private fun legacySettingsMap(theme: MutableMap<String, Any?>): MutableMap<String, Any?> {
        val prefs = testPortablePreferences().map {
            mutableMapOf<String, Any?>("key" to it.key, "type" to it.type, "value" to it.value)
        }.toMutableList()
        return mutableMapOf(
            "preferences" to prefs,
            "theme" to theme,
            "includeNormal" to true,
            "includeSpam" to false,
            "includeArchived" to false,
        )
    }

    private fun zipV1(directory: File, archive: File) {
        val manifest = manifest(directory, 1)
        File(directory, "manifest.json").writeText(manifestJson(manifest))
        ZipFile(archive).use { zip ->
            (manifest.entries.map { it.name } + "manifest.json").forEach { name ->
                zip.addFile(File(directory, name), ZipParameters().apply { fileNameInZip = name })
            }
        }
    }

    private fun zipV2(directory: File, archive: File) {
        val manifest = manifest(directory, 2)
        File(directory, "manifest.json").writeText(manifestJson(manifest))
        ZipFile(archive).use { zip ->
            (manifest.entries.map { it.name } + "manifest.json").forEach { name ->
                zip.addFile(File(directory, name), ZipParameters().apply { fileNameInZip = name })
            }
        }
    }

    private fun manifest(directory: File, schemaVersion: Int): BackupManifest = runBlocking {
        val entries = directory.walkTopDown()
            .filter { it.isFile && it.name != "manifest.json" }
            .sortedBy { it.invariantSeparatorsPath }
            .toList()
            .map { core.describe(it, it.relativeTo(directory).invariantSeparatorsPath) }
        BackupManifest(
            schemaVersion = schemaVersion,
            appVersion = "test",
            createdAt = 1L,
            smsSyncedAt = null,
            sections = listOf(BackupSection.SETTINGS),
            smsCount = 0,
            entries = entries,
        )
    }

    private fun manifestJson(manifest: BackupManifest): String =
        Moshi.Builder().build().adapter(BackupManifest::class.java).toJson(manifest)

    private fun bytes(tag: String): ByteArray = "IMG1$tag".toByteArray()
}
