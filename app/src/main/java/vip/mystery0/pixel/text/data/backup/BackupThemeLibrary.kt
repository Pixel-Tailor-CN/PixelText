package vip.mystery0.pixel.text.data.backup

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.io.File
import java.util.UUID
import vip.mystery0.pixel.text.data.theme.createThemeMoshi
import vip.mystery0.pixel.text.data.theme.decodeThemeLibraryValue
import vip.mystery0.pixel.text.data.theme.ThemeLibraryDecodeResult
import vip.mystery0.pixel.text.domain.backup.BackupThemeRestoreMode
import vip.mystery0.pixel.text.domain.theme.BUILTIN_THEME_ID
import vip.mystery0.pixel.text.domain.theme.CURRENT_THEME_SCHEMA_VERSION
import vip.mystery0.pixel.text.domain.theme.ConversationDetailOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailVisuals
import vip.mystery0.pixel.text.domain.theme.ConversationListOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationListVisuals
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundOverrides
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeConfiguration
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryLoadFailure
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryRepository
import vip.mystery0.pixel.text.domain.theme.ThemeOverrides
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.hasVisualCustomization
import vip.mystery0.pixel.text.domain.theme.normalized
import vip.mystery0.pixel.text.domain.theme.orderedInstalledThemes
import vip.mystery0.pixel.text.domain.theme.toInitialLibrary
import vip.mystery0.pixel.text.domain.theme.normalizedOrNull
import vip.mystery0.pixel.text.domain.theme.isValidPersistedThemeAssetId

/** 窄图片校验边界：Android 实现真实解码，JVM 测试可注入受控样本校验。 */
internal fun interface ThemeBackupImageValidator {
    fun isValid(file: File): Boolean
}

/**
 * 应用手动备份设置区的主题载荷：完整库、资产、版本校验与恢复映射。
 * 不依赖 Android，产品路径与 JVM 测试共用同一实现。
 */
internal class BackupThemeLibraryCodec(
    private val moshi: Moshi = createThemeMoshi(),
    private val newThemeId: () -> String = { "restored_${UUID.randomUUID()}" },
    private val installedAt: () -> Long = { System.currentTimeMillis() },
) {
    private val settingsAdapter = moshi.adapter(BackupSettings::class.java)
    private val legacyAdapter = moshi.adapter(ThemeConfiguration::class.java)
    private val colorAdapter = moshi.adapter(ThemeColorReference::class.java)
    private val rawMapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java),
    )

    /** 写 v2 设置；版本、库规范性与大小在此再次校验。 */
    fun writeSettings(directory: File, settings: BackupSettings) {
        backupFailureRequire(
            settings.version == CURRENT_BACKUP_SCHEMA_VERSION_WITH_SETTINGS,
            BackupFailureReason.SETTINGS_VERSION_MISMATCH,
        )
        backupFailureRequire(
            settings.theme == null && settings.themeLibrary != null,
            BackupFailureReason.SETTINGS_INVALID,
        )
        val library = requireNotNull(settings.themeLibrary)
        val canonical = runCatching { library.normalized() }.getOrNull()
        backupFailureRequire(
            canonical != null && canonical == library,
            BackupFailureReason.THEME_LIBRARY_INVALID,
        )
        val bytes = settingsAdapter.toJson(settings).toByteArray(Charsets.UTF_8)
        backupFailureRequire(
            bytes.size.toLong() <= MAX_BACKUP_SETTINGS_BYTES_V2,
            BackupFailureReason.SIZE_LIMIT,
        )
        File(directory, "settings.json").writeBytes(bytes)
    }

    /**
     * 按受保护快照复制所有被引用图片，同一资产只写一次。
     * 原版、个人改动、显式无图屏蔽的原图与共图隐藏槽位都在引用集合内。
     */
    fun exportAssets(
        directory: File,
        library: ThemeLibrary,
        resolve: (ThemeImageReference) -> File?,
    ) {
        library.referencedAssets()
            .sortedBy { it.assetId }
            .forEach { reference ->
                backupFailureRequire(
                    isValidPersistedThemeAssetId(reference.assetId),
                    BackupFailureReason.THEME_REFERENCE_MISMATCH,
                )
                val source = resolve(reference)
                    ?: throw BackupFailure(BackupFailureReason.THEME_IMAGE_MISSING)
                backupFailureRequire(source.isFile, BackupFailureReason.THEME_IMAGE_MISSING)
                backupFailureRequire(
                    source.length() in 1..MAX_BACKUP_THEME_IMAGE_BYTES,
                    BackupFailureReason.THEME_IMAGE_INVALID,
                )
                val target = File(directory, "theme/${reference.assetId}.webp")
                target.parentFile?.mkdirs()
                source.copyTo(target, overwrite = false)
            }
    }

    /**
     * 严格校验设置载荷与图片集合。先看版本结构，再解码领域模型；
     * 非法引用不能被宽松适配器清成默认值后通过。
     */
    fun validate(
        directory: File,
        expectedVersion: Int,
        settingsLimit: Long,
        imageValidator: ThemeBackupImageValidator,
    ): ValidatedBackupSettings {
        val file = File(directory, "settings.json")
        backupFailureRequire(file.isFile, BackupFailureReason.SETTINGS_INVALID)
        backupFailureRequire(file.length() <= settingsLimit, BackupFailureReason.SIZE_LIMIT)
        val root = try {
            rawMapAdapter.fromJson(file.readText())
        } catch (_: Throwable) {
            null
        } ?: throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)

        val version = readVersion(root)
        backupFailureRequire(
            version == expectedVersion,
            BackupFailureReason.SETTINGS_VERSION_MISMATCH,
        )
        val settings = try {
            settingsAdapter.fromJsonValue(root)
        } catch (_: Throwable) {
            null
        } ?: throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)

        backupFailureRequire(root["includeNormal"] is Boolean, BackupFailureReason.SETTINGS_INVALID)
        backupFailureRequire(root["includeSpam"] is Boolean, BackupFailureReason.SETTINGS_INVALID)
        backupFailureRequire(root["includeArchived"] is Boolean, BackupFailureReason.SETTINGS_INVALID)
        validatePortablePreferences(root["preferences"], settings.preferences)

        val mode = when (version) {
            CURRENT_BACKUP_SCHEMA_VERSION_WITHOUT_SETTINGS ->
                validateLegacy(directory, root, settings, imageValidator)
            CURRENT_BACKUP_SCHEMA_VERSION_WITH_SETTINGS ->
                validateLibrary(directory, root, settings, imageValidator)
            else -> throw BackupFailure(BackupFailureReason.SETTINGS_VERSION_MISMATCH)
        }
        return ValidatedBackupSettings(settings, mode)
    }

    private fun validateLegacy(
        directory: File,
        root: Map<String, Any?>,
        settings: BackupSettings,
        imageValidator: ThemeBackupImageValidator,
    ): BackupThemeRestoreMode {
        backupFailureRequire(
            root["themeLibrary"] == null,
            BackupFailureReason.SETTINGS_INVALID,
        )
        val themeMap = root["theme"] as? Map<*, *>
            ?: throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)
        val schemaVersion = themeMap["schemaVersion"] as? Number
        backupFailureRequire(
            schemaVersion?.toInt() == CURRENT_THEME_SCHEMA_VERSION,
            BackupFailureReason.THEME_LIBRARY_UNSUPPORTED,
        )
        backupFailureRequire(
            themeMap["conversationDetail"] is Map<*, *>,
            BackupFailureReason.SETTINGS_INVALID,
        )
        val config = try {
            legacyAdapter.fromJsonValue(themeMap)
        } catch (_: Throwable) {
            null
        } ?: throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)
        val normalized = runCatching { config.normalized() }.getOrNull()
            ?: throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)
        backupFailureRequire(
            settings.theme == config,
            BackupFailureReason.SETTINGS_INVALID,
        )
        val collected = linkedSetOf<String>()
        collectReferences(themeMap, collected, strictColors = false)
        val migrated = try {
            normalized.toInitialLibrary(id = "backup_probe", installedAt = 0L)
        } catch (_: Throwable) {
            throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)
        }
        val expected = migrated.referencedAssets().map { it.assetId }.toSet()
        backupFailureRequire(
            collected == expected,
            BackupFailureReason.THEME_REFERENCE_MISMATCH,
        )
        verifyAssets(directory, expected, imageValidator)
        return if (runCatching { config.hasVisualCustomization() }.getOrDefault(false)) {
            BackupThemeRestoreMode.LEGACY_MIGRATE_THEME
        } else {
            BackupThemeRestoreMode.LEGACY_READING_ONLY
        }
    }

    private fun validateLibrary(
        directory: File,
        root: Map<String, Any?>,
        settings: BackupSettings,
        imageValidator: ThemeBackupImageValidator,
    ): BackupThemeRestoreMode {
        backupFailureRequire(root["theme"] == null, BackupFailureReason.SETTINGS_INVALID)
        val libraryMap = root["themeLibrary"] as? Map<*, *>
            ?: throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)
        val activeId = libraryMap["activeThemeId"] as? String
            ?: throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)
        val themeMaps = libraryMap["installedThemes"] as? List<*>
            ?: throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)
        backupFailureRequire(
            themeMaps.any { (it as? Map<*, *>)?.get("id") == activeId },
            BackupFailureReason.THEME_LIBRARY_INVALID,
        )
        val collected = linkedSetOf<String>()
        collectReferences(libraryMap, collected, strictColors = true)
        val decoded = when (val result = decodeThemeLibraryValue(libraryMap, moshi)) {
            is ThemeLibraryDecodeResult.Success -> result
            is ThemeLibraryDecodeResult.Failure -> throw BackupFailure(
                if (result.failure == ThemeLibraryLoadFailure.UNSUPPORTED_VERSION) {
                    BackupFailureReason.THEME_LIBRARY_UNSUPPORTED
                } else {
                    BackupFailureReason.THEME_LIBRARY_INVALID
                },
            )
        }
        backupFailureRequire(
            decoded.canonical && decoded.library == settings.themeLibrary,
            BackupFailureReason.THEME_LIBRARY_INVALID,
        )
        val expected = decoded.library.referencedAssets().map { it.assetId }.toSet()
        backupFailureRequire(
            collected == expected,
            BackupFailureReason.THEME_REFERENCE_MISMATCH,
        )
        verifyAssets(directory, expected, imageValidator)
        return BackupThemeRestoreMode.REPLACE_LIBRARY
    }

    private fun readVersion(root: Map<String, Any?>): Int {
        val raw = root["version"] ?: return CURRENT_BACKUP_SCHEMA_VERSION_WITHOUT_SETTINGS
        val number = raw as? Number
            ?: throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)
        val value = number.toDouble()
        backupFailureRequire(
            value.isFinite() && value % 1.0 == 0.0 &&
                value >= Int.MIN_VALUE.toDouble() && value <= Int.MAX_VALUE.toDouble(),
            BackupFailureReason.SETTINGS_INVALID,
        )
        val version = value.toInt()
        if (version != CURRENT_BACKUP_SCHEMA_VERSION_WITHOUT_SETTINGS &&
            version != CURRENT_BACKUP_SCHEMA_VERSION_WITH_SETTINGS
        ) {
            throw BackupFailure(BackupFailureReason.SETTINGS_VERSION_MISMATCH)
        }
        return version
    }

    /** 逐个检查实际 theme 文件与规范引用集合完全一致。 */
    private fun verifyAssets(
        directory: File,
        expectedIds: Set<String>,
        imageValidator: ThemeBackupImageValidator,
    ) {
        val themeDir = File(directory, "theme")
        backupFailureRequire(
            !themeDir.exists() || themeDir.isDirectory,
            BackupFailureReason.THEME_IMAGE_MISSING,
        )
        val actual = themeDir.walkTopDown()
            .filter { it.isFile }
            .map { it.relativeTo(directory).invariantSeparatorsPath }
            .toSet()
        val expected = expectedIds.map { "theme/$it.webp" }.toSet()
        backupFailureRequire(actual == expected, BackupFailureReason.THEME_REFERENCE_MISMATCH)
        expectedIds.forEach { assetId ->
            val image = File(directory, "theme/$assetId.webp")
            backupFailureRequire(
                image.isFile && image.length() in 1..MAX_BACKUP_THEME_IMAGE_BYTES,
                BackupFailureReason.THEME_IMAGE_INVALID,
            )
            backupFailureRequire(
                runCatching { imageValidator.isValid(image) }.getOrDefault(false),
                BackupFailureReason.THEME_IMAGE_INVALID,
            )
        }
    }

    /**
     * 收集原始 JSON 中的图片与颜色引用，确保适配器没有把非法值静默清空。
     */
    private fun collectReferences(
        node: Any?,
        assetIds: MutableSet<String>,
        strictColors: Boolean,
    ) {
        when (node) {
            is Map<*, *> -> {
                if (node.containsKey("assetId")) {
                    val assetId = node["assetId"]
                    backupFailureRequire(
                        assetId is String && isValidPersistedThemeAssetId(assetId),
                        BackupFailureReason.THEME_REFERENCE_MISMATCH,
                    )
                    assetIds += assetId as String
                }
                if (node["kind"] == ThemeBackgroundKind.IMAGE.name) {
                    backupFailureRequire(
                        node["image"] is Map<*, *>,
                        BackupFailureReason.THEME_REFERENCE_MISMATCH,
                    )
                }
                if (strictColors && node.containsKey("type")) {
                    val reference = runCatching { colorAdapter.fromJsonValue(node) }.getOrNull()
                    backupFailureRequire(
                        reference != null && reference.normalizedOrNull() != null,
                        BackupFailureReason.THEME_LIBRARY_INVALID,
                    )
                }
                node.values.forEach { collectReferences(it, assetIds, strictColors) }
            }
            is List<*> -> node.forEach { collectReferences(it, assetIds, strictColors) }
        }
    }

    /**
     * 恢复 v2：保留唯一内置项，重新分配其他安装 ID 与全部资源 ID，
     * 验证完成后再经 [ThemeLibraryRepository.updateWithAssets] 原子替换。
     */
    suspend fun restoreLibrary(
        directory: File,
        validated: ValidatedBackupSettings,
        repository: ThemeLibraryRepository,
        imageValidator: ThemeBackupImageValidator,
    ) = restore(
        directory = directory,
        validated = validated,
        repository = repository,
        imageValidator = imageValidator,
        legacy = false,
    )

    /** 恢复 v1：按真实迁移规则生成并启用主题，保留本机其他安装与外观模式。 */
    suspend fun restoreLegacy(
        directory: File,
        validated: ValidatedBackupSettings,
        repository: ThemeLibraryRepository,
        imageValidator: ThemeBackupImageValidator,
    ) = restore(
        directory = directory,
        validated = validated,
        repository = repository,
        imageValidator = imageValidator,
        legacy = true,
    )

    private suspend fun restore(
        directory: File,
        validated: ValidatedBackupSettings,
        repository: ThemeLibraryRepository,
        imageValidator: ThemeBackupImageValidator,
        legacy: Boolean,
    ): Result<Unit> {
        val settings = validated.settings
        val migrated = if (legacy) {
            val config = settings.theme
                ?: return Result.failure(BackupFailure(BackupFailureReason.SETTINGS_INVALID))
            runCatching { config.toInitialLibrary(nextUniqueThemeId(emptySet()), installedAt()) }
                .getOrElse {
                    return Result.failure(BackupFailure(BackupFailureReason.SETTINGS_INVALID))
                }
        } else {
            null
        }
        val backupLibrary = if (legacy) migrated!! else {
            settings.themeLibrary
                ?: return Result.failure(BackupFailure(BackupFailureReason.SETTINGS_INVALID))
        }
        val references = backupLibrary.referencedAssets().sortedBy { it.assetId }
        val remapped = linkedMapOf<ThemeImageReference, ThemeImageReference>()
        val generatedIds = linkedSetOf<String>()
        return repository.updateWithAssets(
            prepare = { staging ->
                references.forEach { reference ->
                    val source = File(directory, "theme/${reference.assetId}.webp")
                    backupFailureRequire(source.isFile, BackupFailureReason.THEME_IMAGE_MISSING)
                    backupFailureRequire(
                        runCatching { imageValidator.isValid(source) }.getOrDefault(false),
                        BackupFailureReason.THEME_IMAGE_INVALID,
                    )
                    remapped[reference] = staging.publish(source).getOrThrow()
                }
            },
            transform = { latest ->
                try {
                    if (legacy) {
                        mergeLegacyRestore(
                            latest = latest,
                            migrated = requireNotNull(migrated),
                            newThemeId = {
                                nextUniqueThemeId(latest.installedThemes.map { it.id }.toSet() + generatedIds)
                                    .also { generatedIds += it }
                            },
                            remap = { reference ->
                                remapped[reference]
                                    ?: throw BackupFailure(BackupFailureReason.THEME_REFERENCE_MISMATCH)
                            },
                        )
                    } else {
                        remapRestoredLibrary(
                            backup = backupLibrary,
                            latest = latest,
                            newThemeId = {
                                nextUniqueThemeId(latest.installedThemes.map { it.id }.toSet() + generatedIds)
                                    .also { generatedIds += it }
                            },
                            remap = { reference ->
                                remapped[reference]
                                    ?: throw BackupFailure(BackupFailureReason.THEME_REFERENCE_MISMATCH)
                            },
                        )
                    }
                } catch (error: BackupFailure) {
                    throw error
                } catch (_: Throwable) {
                    throw BackupFailure(BackupFailureReason.THEME_LIBRARY_INVALID)
                }.normalized()
            },
        )
    }

    private fun nextUniqueThemeId(existing: Set<String>): String {
        repeat(MAX_ID_ATTEMPTS) {
            val candidate = newThemeId()
            if (candidate.isNotBlank() &&
                candidate != BUILTIN_THEME_ID &&
                candidate !in existing
            ) {
                return candidate
            }
        }
        throw BackupFailure(BackupFailureReason.THEME_LIBRARY_INVALID)
    }

    private companion object {
        const val MAX_ID_ATTEMPTS = 8
    }
}

/** v2 恢复：保留内置项，其余安装项与所有槽位引用全部映射到新 ID。 */
internal fun remapRestoredLibrary(
    backup: ThemeLibrary,
    latest: ThemeLibrary,
    newThemeId: () -> String,
    remap: (ThemeImageReference) -> ThemeImageReference,
): ThemeLibrary {
    val used = latest.installedThemes.map { it.id }.toMutableSet()
    val ids = mutableMapOf<String, String>()
    val themes = backup.installedThemes.map { theme ->
        if (theme.id == BUILTIN_THEME_ID) {
            theme
        } else {
            var candidate = newThemeId()
            var attempts = 0
            while (candidate.isBlank() || candidate == BUILTIN_THEME_ID || candidate in used) {
                if (++attempts >= 8) {
                    throw BackupFailure(BackupFailureReason.THEME_LIBRARY_INVALID)
                }
                candidate = newThemeId()
            }
            used += candidate
            ids[theme.id] = candidate
            theme.copy(
                id = candidate,
                original = theme.original.remapAssets(remap),
                overrides = theme.overrides.remapAssets(remap),
            )
        }
    }
    val active = if (backup.activeThemeId == BUILTIN_THEME_ID) {
        BUILTIN_THEME_ID
    } else {
        ids[backup.activeThemeId]
            ?: throw BackupFailure(BackupFailureReason.THEME_LIBRARY_INVALID)
    }
    return backup.copy(activeThemeId = active, installedThemes = themes)
}

/** v1 恢复：只新增并启用迁移主题，保留本机其他安装、图片和外观模式。 */
internal fun mergeLegacyRestore(
    latest: ThemeLibrary,
    migrated: ThemeLibrary,
    newThemeId: () -> String,
    remap: (ThemeImageReference) -> ThemeImageReference,
): ThemeLibrary {
    val withReading = latest.copy(readingPreferences = migrated.readingPreferences)
    val migratedTheme = migrated.installedThemes.firstOrNull { it.id != BUILTIN_THEME_ID }
        ?: return withReading.copy(activeThemeId = BUILTIN_THEME_ID)
    val used = latest.installedThemes.map { it.id }.toMutableSet()
    var themeId = migratedTheme.id
    var attempts = 0
    while (themeId.isBlank() || themeId == BUILTIN_THEME_ID || themeId in used) {
        if (++attempts >= 8) {
            throw BackupFailure(BackupFailureReason.THEME_LIBRARY_INVALID)
        }
        themeId = newThemeId()
    }
    val remappedTheme = migratedTheme.copy(
        id = themeId,
        original = migratedTheme.original.remapAssets(remap),
        overrides = migratedTheme.overrides.remapAssets(remap),
    )
    if (latest.findTheme(remappedTheme.id) != null || remappedTheme.id == BUILTIN_THEME_ID) {
        throw BackupFailure(BackupFailureReason.THEME_LIBRARY_INVALID)
    }
    return withReading.copy(
        activeThemeId = remappedTheme.id,
        installedThemes = orderedInstalledThemes(latest.installedThemes + remappedTheme),
    )
}

private fun ThemeVisuals.remapAssets(
    remap: (ThemeImageReference) -> ThemeImageReference,
): ThemeVisuals = copy(
    globalBackground = globalBackground.remapAssets(remap),
    list = ConversationListVisuals(
        light = list.light,
        dark = list.dark,
        backgrounds = list.backgrounds.remapAssets(remap),
    ),
    detail = ConversationDetailVisuals(
        light = detail.light,
        dark = detail.dark,
        backgrounds = detail.backgrounds.remapAssets(remap),
        tintFromBackgroundImage = detail.tintFromBackgroundImage,
    ),
)

private fun ThemeOverrides.remapAssets(
    remap: (ThemeImageReference) -> ThemeImageReference,
): ThemeOverrides = copy(
    globalBackground = ThemeBackgroundOverrides(
        light = globalBackground.light.remapAssetsOrNull(remap),
        dark = globalBackground.dark.remapAssetsOrNull(remap),
        sharing = globalBackground.sharing,
    ),
    list = ConversationListOverrides(
        light = list.light.copy(
            background = list.light.background.remapAssetsOrNull(remap),
        ),
        dark = list.dark.copy(
            background = list.dark.background.remapAssetsOrNull(remap),
        ),
        backgroundSharing = list.backgroundSharing,
    ),
    detail = ConversationDetailOverrides(
        light = detail.light.copy(
            background = detail.light.background.remapAssetsOrNull(remap),
        ),
        dark = detail.dark.copy(
            background = detail.dark.background.remapAssetsOrNull(remap),
        ),
        backgroundSharing = detail.backgroundSharing,
        tintFromBackgroundImage = detail.tintFromBackgroundImage,
    ),
)

private fun ThemeBackgrounds.remapAssets(
    remap: (ThemeImageReference) -> ThemeImageReference,
): ThemeBackgrounds = copy(
    light = light.remapAssets(remap),
    dark = dark.remapAssets(remap),
)

private fun ThemeBackground.remapAssets(
    remap: (ThemeImageReference) -> ThemeImageReference,
): ThemeBackground {
    if (kind != ThemeBackgroundKind.IMAGE) {
        return this
    }
    val currentImage = image ?: return this
    return copy(image = remap(currentImage))
}

private fun ThemeBackground?.remapAssetsOrNull(
    remap: (ThemeImageReference) -> ThemeImageReference,
): ThemeBackground? = this?.remapAssets(remap)
