package vip.mystery0.pixel.text.data.backup

import com.squareup.moshi.Moshi
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import vip.mystery0.pixel.text.data.theme.ThemeLibraryDecodeResult
import vip.mystery0.pixel.text.data.theme.createStrictThemeMoshi
import vip.mystery0.pixel.text.data.theme.decodeThemeLibraryValue
import vip.mystery0.pixel.text.data.theme.parseJsonObjectPreservingLongs
import vip.mystery0.pixel.text.data.theme.toJsonCompatibleMap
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
import vip.mystery0.pixel.text.domain.theme.isValidPersistedThemeAssetId
import vip.mystery0.pixel.text.domain.theme.normalized
import vip.mystery0.pixel.text.domain.theme.orderedInstalledThemes
import vip.mystery0.pixel.text.domain.theme.toInitialLibrary

/** 窄图片校验边界：Android 实现真实解码，JVM 测试可注入受控样本校验。 */
internal fun interface ThemeBackupImageValidator {
    fun isValid(file: File): Boolean
}

/**
 * 应用手动备份设置区的主题载荷：完整库、资产、版本校验与恢复映射。
 * 不依赖 Android，产品路径与 JVM 测试共用同一实现。
 */
internal class BackupThemeLibraryCodec(
    private val moshi: Moshi = createStrictThemeMoshi(),
    private val newThemeId: () -> String = { "restored_${UUID.randomUUID()}" },
    private val installedAt: () -> Long = { System.currentTimeMillis() },
) {
    private val settingsAdapter = moshi.adapter(BackupSettings::class.java)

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
    suspend fun exportAssets(
        directory: File,
        library: ThemeLibrary,
        resolve: (ThemeImageReference) -> File?,
    ) {
        var total = 0L
        val copiedTargets = mutableListOf<File>()
        try {
            library.referencedAssets()
                .sortedBy { it.assetId }
                .forEach { reference ->
                    currentCoroutineContext().ensureActive()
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
                    total += source.length()
                    backupFailureRequire(
                        total <= MAX_BACKUP_BYTES,
                        BackupFailureReason.SIZE_LIMIT,
                    )
                    val target = File(directory, "theme/${reference.assetId}.webp")
                    target.parentFile?.mkdirs()
                    source.copyTo(target, overwrite = false)
                    copiedTargets += target
                }
        } catch (error: Throwable) {
            copiedTargets.forEach { runCatching { it.delete() } }
            val themeDir = File(directory, "theme")
            if (themeDir.isDirectory && themeDir.listFiles().isNullOrEmpty()) {
                runCatching { themeDir.delete() }
            }
            throw error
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
        themeEntries: List<BackupEntry> = emptyList(),
    ): ValidatedBackupSettings {
        val file = File(directory, "settings.json")
        backupFailureRequire(file.isFile, BackupFailureReason.SETTINGS_INVALID)
        backupFailureRequire(file.length() <= settingsLimit, BackupFailureReason.SIZE_LIMIT)
        val text = file.readText()
        val root = try {
            parseJsonObjectPreservingLongs(text)
        } catch (_: Exception) {
            null
        } ?: throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)

        val version = readVersion(root)
        backupFailureRequire(
            version == expectedVersion,
            BackupFailureReason.SETTINGS_VERSION_MISMATCH,
        )
        val settings = try {
            settingsAdapter.fromJson(text)
        } catch (_: Exception) {
            null
        } ?: throw BackupFailure(
            if (version == CURRENT_BACKUP_SCHEMA_VERSION_WITH_SETTINGS) {
                BackupFailureReason.THEME_LIBRARY_INVALID
            } else {
                BackupFailureReason.SETTINGS_INVALID
            },
        )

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
        val assets = verifyThemeEntries(directory, themeEntries)
        return ValidatedBackupSettings(settings, mode, assets)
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
        val schemaVersion = themeMap["schemaVersion"].backupIntOrNull()
            ?: throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)
        backupFailureRequire(
            schemaVersion == CURRENT_THEME_SCHEMA_VERSION,
            BackupFailureReason.THEME_LIBRARY_UNSUPPORTED,
        )
        val module = themeMap["conversationDetail"] as? Map<*, *>
            ?: throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)
        validateLegacyModuleShape(module)
        val config = settings.theme
            ?: throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)
        val normalized = runCatching { config.normalized() }.getOrNull()
            ?: throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)
        backupFailureRequire(
            normalized == config,
            BackupFailureReason.SETTINGS_INVALID,
        )
        val migrated = try {
            normalized.toInitialLibrary(id = "backup_probe", installedAt = 0L)
        } catch (_: Exception) {
            throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)
        }
        val expected = migrated.referencedAssets().map { it.assetId }.toSet()
        verifyAssets(directory, expected, imageValidator)
        return if (runCatching { config.hasVisualCustomization() }.getOrDefault(false)) {
            BackupThemeRestoreMode.LEGACY_MIGRATE_THEME
        } else {
            BackupThemeRestoreMode.LEGACY_READING_ONLY
        }
    }

    private fun validateLegacyModuleShape(module: Map<*, *>) {
        module["light"]?.let {
            backupFailureRequire(it is Map<*, *>, BackupFailureReason.SETTINGS_INVALID)
        }
        module["dark"]?.let {
            backupFailureRequire(it is Map<*, *>, BackupFailureReason.SETTINGS_INVALID)
        }
        module["useSameBackgroundImage"]?.let {
            backupFailureRequire(it is Boolean, BackupFailureReason.SETTINGS_INVALID)
        }
        module["sharedBackgroundImageMode"]?.let {
            backupFailureRequire(it is String, BackupFailureReason.SETTINGS_INVALID)
        }
        module["generateColorsFromBackgroundImage"]?.let {
            backupFailureRequire(it is Boolean, BackupFailureReason.SETTINGS_INVALID)
        }
        module["showSimInfo"]?.let {
            backupFailureRequire(it is Boolean, BackupFailureReason.SETTINGS_INVALID)
        }
        module["inputPlaceholder"]?.let {
            backupFailureRequire(it is String, BackupFailureReason.SETTINGS_INVALID)
        }
        module["textScale"]?.let {
            backupFailureRequire(
                it.backupFiniteDoubleOrNull() != null,
                BackupFailureReason.SETTINGS_INVALID,
            )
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
        val decoded = when (
            val result = decodeThemeLibraryValue(libraryMap, moshi, strictStructure = true)
        ) {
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
        verifyAssets(directory, expected, imageValidator)
        return BackupThemeRestoreMode.REPLACE_LIBRARY
    }

    private fun readVersion(root: Map<String, Any?>): Int {
        val raw = root["version"] ?: return CURRENT_BACKUP_SCHEMA_VERSION_WITHOUT_SETTINGS
        val version = raw.backupIntOrNull()
            ?: throw BackupFailure(BackupFailureReason.SETTINGS_INVALID)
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

    /** 记录并复核清单中的主题图摘要；恢复复制时再次按同一摘要校验字节。 */
    private fun verifyThemeEntries(
        directory: File,
        entries: List<BackupEntry>,
    ): Map<String, BackupEntry> {
        if (entries.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, BackupEntry>()
        entries.forEach { entry ->
            backupFailureRequire(
                entry.name.startsWith("theme/") && entry.name.endsWith(".webp"),
                BackupFailureReason.ENTRIES_MISMATCH,
            )
            val assetId = entry.name.removePrefix("theme/").removeSuffix(".webp")
            backupFailureRequire(
                isValidPersistedThemeAssetId(assetId),
                BackupFailureReason.THEME_REFERENCE_MISMATCH,
            )
            val file = File(directory, entry.name)
            backupFailureRequire(
                file.isFile && file.length() == entry.size &&
                    sha256(file.readBytes()) == entry.sha256,
                BackupFailureReason.INTEGRITY_FAILED,
            )
            result[assetId] = entry
        }
        backupFailureRequire(
            result.keys.size == entries.size,
            BackupFailureReason.ENTRIES_MISMATCH,
        )
        return result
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
        val backupThemeIds = backupLibrary.installedThemes.map { it.id }.toSet()
        val references = backupLibrary.referencedAssets().sortedBy { it.assetId }
        val remapped = linkedMapOf<ThemeImageReference, ThemeImageReference>()
        val generatedIds = linkedSetOf<String>()
        return repository.updateWithAssets(
            prepare = { staging ->
                references.forEach { reference ->
                    currentCoroutineContext().ensureActive()
                    val source = File(directory, "theme/${reference.assetId}.webp")
                    backupFailureRequire(source.isFile, BackupFailureReason.THEME_IMAGE_MISSING)
                    backupFailureRequire(
                        source.length() in 1..MAX_BACKUP_THEME_IMAGE_BYTES,
                        BackupFailureReason.THEME_IMAGE_INVALID,
                    )
                    backupFailureRequire(
                        runCatching { imageValidator.isValid(source) }.getOrDefault(false),
                        BackupFailureReason.THEME_IMAGE_INVALID,
                    )
                    val bytes = source.readBytes()
                    backupFailureRequire(
                        bytes.size.toLong() in 1..MAX_BACKUP_THEME_IMAGE_BYTES,
                        BackupFailureReason.THEME_IMAGE_INVALID,
                    )
                    validated.themeAssets[reference.assetId]?.let { expected ->
                        backupFailureRequire(
                            bytes.size.toLong() == expected.size && sha256(bytes) == expected.sha256,
                            BackupFailureReason.INTEGRITY_FAILED,
                        )
                    }
                    remapped[reference] = staging.publish(bytes).getOrThrow()
                }
            },
            transform = { latest ->
                try {
                    val existingIds = latest.installedThemes.map { it.id }.toSet() + backupThemeIds
                    if (legacy) {
                        mergeLegacyRestore(
                            latest = latest,
                            migrated = requireNotNull(migrated),
                            newThemeId = {
                                nextUniqueThemeId(existingIds + generatedIds)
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
                                nextUniqueThemeId(existingIds + generatedIds)
                                    .also { generatedIds += it }
                            },
                            remap = { reference ->
                                remapped[reference]
                                    ?: throw BackupFailure(BackupFailureReason.THEME_REFERENCE_MISMATCH)
                            },
                        )
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: BackupFailure) {
                    throw error
                } catch (_: Exception) {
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
    val used = buildSet {
        addAll(latest.installedThemes.map { it.id })
        addAll(backup.installedThemes.map { it.id })
        add(BUILTIN_THEME_ID)
    }.toMutableSet()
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

private fun Any?.backupIntOrNull(): Int? {
    val value = when (this) {
        is Long -> this
        is Int -> toLong()
        else -> return null
    }
    if (value < Int.MIN_VALUE || value > Int.MAX_VALUE) {
        return null
    }
    return value.toInt()
}

private fun Any?.backupFiniteDoubleOrNull(): Double? {
    val number = this as? Number ?: return null
    return number.toDouble().takeIf { it.isFinite() }
}

private fun sha256(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { "%02x".format(it) }
