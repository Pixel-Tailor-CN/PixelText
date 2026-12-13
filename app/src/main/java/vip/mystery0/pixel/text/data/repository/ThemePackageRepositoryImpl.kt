package vip.mystery0.pixel.text.data.repository

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import vip.mystery0.pixel.text.data.theme.ThemePackageCodec
import vip.mystery0.pixel.text.data.theme.ThemePackageImageProcessor
import vip.mystery0.pixel.text.data.theme.ThemePackageImageResult
import vip.mystery0.pixel.text.data.theme.ThemePackageInspected
import vip.mystery0.pixel.text.data.theme.ThemePackageManifest
import vip.mystery0.pixel.text.data.theme.ThemePackageStagedAsset
import vip.mystery0.pixel.text.data.theme.ThemePackageWebpScanner
import vip.mystery0.pixel.text.data.theme.ThemePackageWritePayload
import vip.mystery0.pixel.text.data.theme.remapImages
import vip.mystery0.pixel.text.data.theme.toPackageDocument
import vip.mystery0.pixel.text.domain.theme.BUILTIN_THEME_ID
import vip.mystery0.pixel.text.domain.theme.CURRENT_THEME_PACKAGE_MANIFEST_VERSION
import vip.mystery0.pixel.text.domain.theme.CURRENT_THEME_PACKAGE_PALETTE_VERSION
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_PACKAGE_BACKGROUND_IMAGES
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_PACKAGE_BACKGROUND_IMAGE_BYTES
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_PACKAGE_BACKGROUND_IMAGE_EDGE
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_PACKAGE_PREVIEW_IMAGE_BYTES
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_PACKAGE_PREVIEW_IMAGE_EDGE
import vip.mystery0.pixel.text.domain.theme.THEME_PACKAGE_FORMAT
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeAssetSnapshot
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryRepository
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeOverrides
import vip.mystery0.pixel.text.domain.theme.ThemePackageAssetSlot
import vip.mystery0.pixel.text.domain.theme.ThemePackageAssetSummary
import vip.mystery0.pixel.text.domain.theme.ThemePackageDuplicateMatch
import vip.mystery0.pixel.text.domain.theme.ThemePackageException
import vip.mystery0.pixel.text.domain.theme.ThemePackageExportRequest
import vip.mystery0.pixel.text.domain.theme.ThemePackageExportSession
import vip.mystery0.pixel.text.domain.theme.ThemePackageExportVariant
import vip.mystery0.pixel.text.domain.theme.ThemePackageFailureReason
import vip.mystery0.pixel.text.domain.theme.ThemePackageImportCommitResult
import vip.mystery0.pixel.text.domain.theme.ThemePackageImportSession
import vip.mystery0.pixel.text.domain.theme.ThemePackageInstallMode
import vip.mystery0.pixel.text.domain.theme.ThemePackagePublicMetadata
import vip.mystery0.pixel.text.domain.theme.ThemePackageRepository
import vip.mystery0.pixel.text.domain.theme.ThemePublicInfo
import vip.mystery0.pixel.text.domain.theme.ThemeSource
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.buildThemePackageProvenance
import vip.mystery0.pixel.text.domain.theme.effectiveVisuals
import vip.mystery0.pixel.text.domain.theme.isValidPersistedThemeAssetId
import vip.mystery0.pixel.text.domain.theme.normalized
import vip.mystery0.pixel.text.domain.theme.orderedInstalledThemes
import vip.mystery0.pixel.text.domain.theme.suggestNonConflictingThemeDisplayName
import vip.mystery0.pixel.text.domain.theme.themePackageRequire
import vip.mystery0.pixel.text.domain.theme.validateThemePackageAuthor
import vip.mystery0.pixel.text.domain.theme.validateThemePackageDescription
import vip.mystery0.pixel.text.domain.theme.validateThemePackageName
import vip.mystery0.pixel.text.domain.theme.validateThemePackageSource

/**
 * `.pttheme` 离线主题包仓库实现：
 * - 隔离每笔导入与导出工作目录，取消或失败自动清理暂存；
 * - 导出使用 [ThemeLibraryRepository.acquireAssetSnapshot] 锁定快照并在会话内冻结选定版本与净图；
 * - 安装通过 [ThemeLibraryRepository.updateWithAssets] 原子变换最新库，绝不自行删除正式图。
 */
internal class ThemePackageRepositoryImpl(
    private val libraryRepository: ThemeLibraryRepository,
    private val assetRepository: ThemeAssetRepository,
    private val codec: ThemePackageCodec,
    private val imageProcessor: ThemePackageImageProcessor,
    private val workDir: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val newThemeId: () -> String = { "imported_${UUID.randomUUID()}" },
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
) : ThemePackageRepository {
    private val logger = Logger.getLogger("ThemePackageRepository")
    private val activeSessionDirs = mutableSetOf<String>()
    private val canonicalAssetDigestCache = ConcurrentHashMap<CanonicalAssetDigestKey, String>()

    private data class CanonicalAssetDigestKey(
        val assetId: String,
        val fileLength: Long,
        val lastModified: Long,
    )

    @Synchronized
    private fun registerSessionDir(dirName: String) {
        activeSessionDirs += dirName
    }

    @Synchronized
    private fun unregisterSessionDir(dirName: String) {
        activeSessionDirs -= dirName
    }

    @Synchronized
    private fun isSessionDirActive(dirName: String): Boolean = dirName in activeSessionDirs

    override suspend fun prepareImport(
        openInputStream: suspend () -> InputStream?,
    ): Result<ThemePackageImportSession> {
        val sessionId = "import_${UUID.randomUUID()}"
        val sessionDir = File(workDir, sessionId)
        registerSessionDir(sessionId)
        return try {
            withContext(ioDispatcher) {
                workDir.mkdirs()
                val inspected = codec.inspectStream(openInputStream, sessionDir)
                val library = libraryRepository.ensureLoaded().getOrElse { error ->
                    throw ThemePackageException(
                        ThemePackageFailureReason.IO_ERROR,
                        "theme library not ready",
                        cause = error,
                    )
                }
                buildImportSession(sessionId, sessionDir, inspected, library)
            }.let { Result.success(it) }
        } catch (error: CancellationException) {
            withContext(ioDispatcher + NonCancellable) {
                cleanupSessionDir(sessionId, sessionDir)
            }
            throw error
        } catch (error: Throwable) {
            withContext(ioDispatcher + NonCancellable) {
                cleanupSessionDir(sessionId, sessionDir)
            }
            val mapped = error.toThemePackageException(ThemePackageFailureReason.CORRUPT_ARCHIVE)
            logger.warning("theme package import prepare failed reason=${mapped.reason}")
            Result.failure(mapped)
        }
    }

    override suspend fun prepareImport(file: File): Result<ThemePackageImportSession> =
        prepareImport {
            if (!file.isFile) {
                null
            } else {
                file.inputStream()
            }
        }

    override suspend fun install(
        session: ThemePackageImportSession,
        displayName: String,
        mode: ThemePackageInstallMode,
        allowDuplicateCopy: Boolean,
    ): ThemePackageImportCommitResult {
        val impl = session as? ImportSessionImpl
            ?: return failedResult(ThemePackageFailureReason.SESSION_RELEASED, "unknown import session")
        if (impl.isReleased) {
            return failedResult(ThemePackageFailureReason.SESSION_RELEASED, "import session already released")
        }

        val cleanName = try {
            validateThemePackageName(displayName)
        } catch (error: ThemePackageException) {
            return ThemePackageImportCommitResult.Failed(error.reason, error)
        }

        return impl.actionMutex.withLock {
            if (impl.isReleased) {
                return@withLock failedResult(ThemePackageFailureReason.SESSION_RELEASED, "import session already released")
            }
            try {
                withContext(ioDispatcher) {
                    codec.verifyStagedAssets(impl.inspected.stagedAssets)
                }

                val remapped = linkedMapOf<ThemeImageReference, ThemeImageReference>()
                var committedId: String? = null

                val commitResult = libraryRepository.updateWithAssets(
                    prepare = { staging ->
                        for (asset in impl.inspected.stagedAssets.sortedBy { it.logicalId }) {
                            currentCoroutineContext().ensureActive()
                            val publishedRef = staging.publish(asset.file).getOrThrow()
                            remapped[ThemeImageReference(asset.logicalId)] = publishedRef
                        }
                    },
                    transform = { latest ->
                        val currentDuplicate = findDuplicateMatch(latest, impl.fingerprint)
                        val expectedMatch = impl.duplicateMatch
                        if (expectedMatch == null && currentDuplicate != null) {
                            throw ThemePackageException(
                                ThemePackageFailureReason.CONCURRENT_STATE_CONFLICT,
                                "package already installed concurrently",
                            )
                        }
                        if (expectedMatch != null) {
                            if (!allowDuplicateCopy || latest.findTheme(expectedMatch.themeId) == null) {
                                throw ThemePackageException(
                                    ThemePackageFailureReason.CONCURRENT_STATE_CONFLICT,
                                    "duplicate installation state changed",
                                )
                            }
                        }

                        val assignedId = allocateUniqueThemeId(latest)
                        committedId = assignedId
                        val mappedOriginal = impl.inspected.previewVisuals.remapImages { logicalRef ->
                            remapped[logicalRef] ?: throw ThemePackageException(
                                ThemePackageFailureReason.MISSING_ASSET,
                                "missing published asset mapping",
                            )
                        }
                        val installedTheme = InstalledTheme(
                            id = assignedId,
                            displayName = cleanName,
                            originalDisplayName = impl.metadata.name,
                            publicInfo = impl.metadata.publicInfo,
                            source = ThemeSource.IMPORTED,
                            installedAt = nowMillis(),
                            revision = 0L,
                            original = mappedOriginal,
                            overrides = ThemeOverrides(),
                        )
                        val updatedThemes = orderedInstalledThemes(latest.installedThemes + installedTheme)
                        latest.copy(
                            activeThemeId = if (mode == ThemePackageInstallMode.INSTALL_AND_ACTIVATE) {
                                assignedId
                            } else {
                                latest.activeThemeId
                            },
                            installedThemes = updatedThemes,
                        )
                    },
                )

                commitResult.fold(
                    onSuccess = {
                        withContext(ioDispatcher + NonCancellable) {
                            impl.releaseLocked()
                        }
                        ThemePackageImportCommitResult.Installed(
                            themeId = requireNotNull(committedId),
                            displayName = cleanName,
                            activated = mode == ThemePackageInstallMode.INSTALL_AND_ACTIVATE,
                        )
                    },
                    onFailure = { error ->
                        val mapped = error.toThemePackageException(ThemePackageFailureReason.IO_ERROR)
                        logger.warning("theme package install commit failed reason=${mapped.reason}")
                        ThemePackageImportCommitResult.Failed(mapped.reason, mapped)
                    },
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                val mapped = error.toThemePackageException(ThemePackageFailureReason.IO_ERROR)
                logger.warning("theme package install failed reason=${mapped.reason}")
                ThemePackageImportCommitResult.Failed(mapped.reason, mapped)
            }
        }
    }

    override suspend fun switchToExisting(
        session: ThemePackageImportSession,
    ): ThemePackageImportCommitResult {
        val impl = session as? ImportSessionImpl
            ?: return failedResult(ThemePackageFailureReason.SESSION_RELEASED, "unknown import session")
        if (impl.isReleased) {
            return failedResult(ThemePackageFailureReason.SESSION_RELEASED, "import session already released")
        }
        val expected = impl.duplicateMatch
            ?: return failedResult(
                ThemePackageFailureReason.CONCURRENT_STATE_CONFLICT,
                "no duplicate match associated with session",
            )

        return impl.actionMutex.withLock {
            if (impl.isReleased) {
                return@withLock failedResult(ThemePackageFailureReason.SESSION_RELEASED, "import session already released")
            }
            var resolvedDisplayName = expected.displayName
            val result = libraryRepository.update { latest ->
                val target = latest.findTheme(expected.themeId)
                    ?: throw ThemePackageException(
                        ThemePackageFailureReason.TARGET_NOT_FOUND_OR_NOT_EXPORTABLE,
                        "matched theme no longer exists",
                    )
                resolvedDisplayName = target.displayName
                latest.withActiveTheme(target.id)
            }
            result.fold(
                onSuccess = {
                    withContext(ioDispatcher + NonCancellable) {
                        impl.releaseLocked()
                    }
                    ThemePackageImportCommitResult.SwitchedExisting(
                        themeId = expected.themeId,
                        displayName = resolvedDisplayName,
                    )
                },
                onFailure = { error ->
                    val mapped = error.toThemePackageException(ThemePackageFailureReason.IO_ERROR)
                    logger.warning("theme package switch existing failed reason=${mapped.reason}")
                    ThemePackageImportCommitResult.Failed(mapped.reason, mapped)
                },
            )
        }
    }

    override suspend fun prepareExport(
        request: ThemePackageExportRequest,
        previewImageBytes: ByteArray?,
    ): Result<ThemePackageExportSession> {
        val sessionId = "export_${UUID.randomUUID()}"
        val sessionDir = File(workDir, sessionId)
        var snapshot: ThemeAssetSnapshot? = null
        registerSessionDir(sessionId)
        return try {
            withContext(ioDispatcher) {
                workDir.mkdirs()
                val acquired = libraryRepository.acquireAssetSnapshot()
                snapshot = acquired
                val theme = acquired.library.findTheme(request.themeId)
                if (theme == null || theme.id == BUILTIN_THEME_ID) {
                    throw ThemePackageException(
                        ThemePackageFailureReason.TARGET_NOT_FOUND_OR_NOT_EXPORTABLE,
                        "theme not found or not exportable",
                    )
                }
                if (request.expectedRevision != null && theme.revision != request.expectedRevision) {
                    throw ThemePackageException(
                        ThemePackageFailureReason.CONCURRENT_STATE_CONFLICT,
                        "theme revision changed",
                    )
                }

                val variant: ThemePackageExportVariant
                val exportName: String
                val exportAuthor: String?
                val exportDescription: String?
                val exportSource: String?
                val rawVisuals: ThemeVisuals

                when (request) {
                    is ThemePackageExportRequest.Original -> {
                        variant = ThemePackageExportVariant.ORIGINAL
                        exportName = validateThemePackageName(theme.originalDisplayName)
                        exportAuthor = validateThemePackageAuthor(theme.publicInfo.author)
                        exportDescription = validateThemePackageDescription(theme.publicInfo.description)
                        exportSource = validateThemePackageSource(theme.publicInfo.source)
                        rawVisuals = theme.original
                    }
                    is ThemePackageExportRequest.Personal -> {
                        variant = ThemePackageExportVariant.PERSONAL
                        exportName = validateThemePackageName(request.name)
                        exportAuthor = validateThemePackageAuthor(request.author)
                        exportDescription = validateThemePackageDescription(request.description)
                        exportSource = validateThemePackageSource(buildThemePackageProvenance(theme))
                        rawVisuals = theme.effectiveVisuals()
                    }
                }

                val exportVisuals = rawVisuals.normalized().toIndependentOriginal()
                themePackageRequire(
                    exportVisuals.colorSource.paletteVersion == CURRENT_THEME_PACKAGE_PALETTE_VERSION,
                    ThemePackageFailureReason.UNSUPPORTED_VERSION,
                ) { "unsupported color palette version" }
                val slotReferences = collectVisibleSlotReferences(exportVisuals)

                val missingSlots = linkedSetOf<ThemePackageAssetSlot>()
                val resolvedSourceByRef = linkedMapOf<ThemeImageReference, File>()
                for ((slot, ref) in slotReferences) {
                    val file = assetRepository.resolve(ref)
                    if (file == null || !file.isFile) {
                        missingSlots += slot
                    } else {
                        resolvedSourceByRef[ref] = file
                    }
                }
                if (missingSlots.isNotEmpty()) {
                    throw ThemePackageException(
                        reason = ThemePackageFailureReason.MISSING_ASSET,
                        message = "missing exported background asset",
                        missingSlots = missingSlots,
                    )
                }

                sessionDir.mkdirs()
                val cleanAssetsDir = File(sessionDir, "clean_assets").apply { mkdirs() }
                val tempCleanDir = File(sessionDir, "tmp").apply { mkdirs() }

                val shaToLogicalId = linkedMapOf<String, String>()
                val refToLogicalId = linkedMapOf<ThemeImageReference, String>()
                val cleanFileByLogicalId = linkedMapOf<String, File>()
                val dimensionsByLogicalId = linkedMapOf<String, Pair<Int, Int>>()
                val slotsByLogicalId = linkedMapOf<String, MutableSet<ThemePackageAssetSlot>>()
                var assetSeq = 0

                for ((slot, ref) in slotReferences) {
                    currentCoroutineContext().ensureActive()
                    var logicalId = refToLogicalId[ref]
                    if (logicalId == null) {
                        val sourceFile = resolvedSourceByRef.getValue(ref)
                        val candidateOut = File(tempCleanDir, "probe_${UUID.randomUUID()}.webp")
                        val processed = when (
                            val res = imageProcessor.processImage(
                                inputFile = sourceFile,
                                outputFile = candidateOut,
                                maxBytes = MAX_THEME_PACKAGE_BACKGROUND_IMAGE_BYTES,
                                maxEdgePx = MAX_THEME_PACKAGE_BACKGROUND_IMAGE_EDGE,
                            )
                        ) {
                            is ThemePackageImageResult.Valid -> res
                            ThemePackageImageResult.SizeLimitExceeded,
                            is ThemePackageImageResult.DimensionsExceeded,
                            -> throw ThemePackageException(ThemePackageFailureReason.LIMIT_EXCEEDED)
                            ThemePackageImageResult.AnimatedNotAllowed,
                            ThemePackageImageResult.InvalidOrUnsupported,
                            -> throw ThemePackageException(ThemePackageFailureReason.INVALID_OR_ANIMATED_IMAGE)
                        }
                        val cleanSha = ThemePackageCodec.sha256(processed.file)
                        rememberCanonicalAssetSha256(ref, sourceFile, cleanSha)
                        val existingLogical = shaToLogicalId[cleanSha]
                        if (existingLogical != null) {
                            candidateOut.delete()
                            logicalId = existingLogical
                        } else {
                            assetSeq++
                            if (assetSeq > MAX_THEME_PACKAGE_BACKGROUND_IMAGES) {
                                candidateOut.delete()
                                throw ThemePackageException(ThemePackageFailureReason.LIMIT_EXCEEDED)
                            }
                            logicalId = "bg_$assetSeq"
                            val finalAssetFile = File(cleanAssetsDir, "$logicalId.webp")
                            if (!candidateOut.renameTo(finalAssetFile)) {
                                candidateOut.copyTo(finalAssetFile, overwrite = true)
                                candidateOut.delete()
                            }
                            shaToLogicalId[cleanSha] = logicalId
                            cleanFileByLogicalId[logicalId] = finalAssetFile
                            dimensionsByLogicalId[logicalId] = processed.width to processed.height
                        }
                        refToLogicalId[ref] = logicalId
                    }
                    slotsByLogicalId.getOrPut(logicalId) { linkedSetOf() }.add(slot)
                }

                val previewFile = previewImageBytes?.let { bytes ->
                    if (bytes.isEmpty() || bytes.size.toLong() > MAX_THEME_PACKAGE_PREVIEW_IMAGE_BYTES) {
                        throw ThemePackageException(
                            if (bytes.size.toLong() > MAX_THEME_PACKAGE_PREVIEW_IMAGE_BYTES) {
                                ThemePackageFailureReason.LIMIT_EXCEEDED
                            } else {
                                ThemePackageFailureReason.INVALID_OR_ANIMATED_IMAGE
                            },
                        )
                    }
                    val rawPreview = File(tempCleanDir, "preview_raw.webp").apply { writeBytes(bytes) }
                    val cleanPreview = File(sessionDir, "preview.webp")
                    val res = imageProcessor.processImage(
                        inputFile = rawPreview,
                        outputFile = cleanPreview,
                        maxBytes = MAX_THEME_PACKAGE_PREVIEW_IMAGE_BYTES,
                        maxEdgePx = MAX_THEME_PACKAGE_PREVIEW_IMAGE_EDGE,
                    )
                    rawPreview.delete()
                    when (res) {
                        is ThemePackageImageResult.Valid -> cleanPreview
                        ThemePackageImageResult.SizeLimitExceeded,
                        is ThemePackageImageResult.DimensionsExceeded,
                        -> throw ThemePackageException(ThemePackageFailureReason.LIMIT_EXCEEDED)
                        ThemePackageImageResult.AnimatedNotAllowed,
                        ThemePackageImageResult.InvalidOrUnsupported,
                        -> throw ThemePackageException(ThemePackageFailureReason.INVALID_OR_ANIMATED_IMAGE)
                    }
                }
                tempCleanDir.deleteRecursively()

                val document = exportVisuals.toPackageDocument { ref ->
                    refToLogicalId.getValue(ref)
                }
                val manifest = ThemePackageManifest(
                    format = THEME_PACKAGE_FORMAT,
                    packageVersion = CURRENT_THEME_PACKAGE_MANIFEST_VERSION,
                    name = exportName,
                    author = exportAuthor,
                    description = exportDescription,
                    source = exportSource,
                    entries = emptyList(),
                )
                val writePayload = ThemePackageWritePayload(
                    manifest = manifest,
                    document = document,
                    assetsByLogicalId = cleanFileByLogicalId,
                    previewFile = previewFile,
                )

                // 确认阶段一次生成并冻结最终归档与各工作资产摘要，写出前核对全部摘要防漂移或篡改
                val frozenArchiveFile = File(sessionDir, "frozen_package.pttheme")
                val estimatedBytes = codec.write(writePayload, frozenArchiveFile)
                val frozenArchiveSha256 = ThemePackageCodec.sha256(frozenArchiveFile)
                val frozenAssetDigests = cleanFileByLogicalId.mapValues { (_, file) ->
                    file.length() to ThemePackageCodec.sha256(file)
                }
                val frozenPreviewDigest = previewFile?.let { file ->
                    file.length() to ThemePackageCodec.sha256(file)
                }

                val assetSummaries = cleanFileByLogicalId.keys.sorted().map { id ->
                    val file = cleanFileByLogicalId.getValue(id)
                    val (w, h) = dimensionsByLogicalId.getValue(id)
                    ThemePackageAssetSummary(
                        logicalId = id,
                        sizeBytes = file.length(),
                        width = w,
                        height = h,
                        slots = slotsByLogicalId.getValue(id).toSet(),
                    )
                }
                val metadata = ThemePackagePublicMetadata(
                    name = exportName,
                    publicInfo = ThemePublicInfo(
                        author = exportAuthor,
                        description = exportDescription,
                        source = exportSource,
                    ),
                    assetCount = assetSummaries.size,
                    packageSizeBytes = estimatedBytes,
                )

                ExportSessionImpl(
                    sessionId = sessionId,
                    sessionDir = sessionDir,
                    cleanAssetsDir = cleanAssetsDir,
                    snapshot = acquired,
                    targetThemeId = theme.id,
                    targetRevision = theme.revision,
                    variant = variant,
                    metadata = metadata,
                    assetSummaries = assetSummaries,
                    estimatedPackageSizeBytes = estimatedBytes,
                    frozenArchiveFile = frozenArchiveFile,
                    frozenArchiveSize = estimatedBytes,
                    frozenArchiveSha256 = frozenArchiveSha256,
                    frozenAssetsByLogicalId = cleanFileByLogicalId,
                    frozenAssetDigests = frozenAssetDigests,
                    frozenPreviewFile = previewFile,
                    frozenPreviewDigest = frozenPreviewDigest,
                )
            }.let { Result.success(it) }
        } catch (error: CancellationException) {
            withContext(ioDispatcher + NonCancellable) {
                snapshot?.release()
                cleanupSessionDir(sessionId, sessionDir)
            }
            throw error
        } catch (error: Throwable) {
            withContext(ioDispatcher + NonCancellable) {
                snapshot?.release()
                cleanupSessionDir(sessionId, sessionDir)
            }
            val mapped = error.toThemePackageException(ThemePackageFailureReason.IO_ERROR)
            logger.warning("theme package export prepare failed reason=${mapped.reason}")
            Result.failure(mapped)
        }
    }

    override suspend fun cleanStaleWork() {
        withContext(ioDispatcher) {
            if (!workDir.isDirectory) return@withContext
            workDir.listFiles().orEmpty().forEach { entry ->
                if (!isSessionDirActive(entry.name)) {
                    entry.deleteRecursively()
                }
            }
        }
    }

    private fun buildImportSession(
        sessionId: String,
        sessionDir: File,
        inspected: ThemePackageInspected,
        library: ThemeLibrary,
    ): ImportSessionImpl {
        val duplicateMatch = findDuplicateMatch(library, inspected.fingerprint)
        val existingDisplayNames = library.installedThemes.map { it.displayName }
        val suggestedName = suggestNonConflictingThemeDisplayName(
            baseName = inspected.metadata.name,
            existingDisplayNames = existingDisplayNames,
            forceSuffix = false,
        )
        val summaries = inspected.stagedAssets.map { asset ->
            ThemePackageAssetSummary(
                logicalId = asset.logicalId,
                sizeBytes = asset.sizeBytes,
                width = asset.width,
                height = asset.height,
                slots = asset.slots,
            )
        }
        return ImportSessionImpl(
            sessionId = sessionId,
            sessionDir = sessionDir,
            cleanAssetsDir = File(sessionDir, "clean_assets"),
            inspected = inspected,
            duplicateMatch = duplicateMatch,
            suggestedDisplayName = suggestedName,
            assetSummaries = summaries,
        )
    }

    private fun findDuplicateMatch(
        library: ThemeLibrary,
        targetFingerprint: String,
    ): ThemePackageDuplicateMatch? {
        for (theme in library.installedThemes) {
            if (theme.id == BUILTIN_THEME_ID) continue
            val existingFingerprint = computeInstalledOriginalFingerprint(theme) ?: continue
            if (existingFingerprint == targetFingerprint) {
                return ThemePackageDuplicateMatch(
                    themeId = theme.id,
                    displayName = theme.displayName,
                    originalDisplayName = theme.originalDisplayName,
                    hasVisualOverrides = theme.hasVisualOverrides,
                    isActive = library.activeThemeId == theme.id,
                )
            }
        }
        return null
    }

    private fun computeInstalledOriginalFingerprint(theme: InstalledTheme): String? {
        val normalizedOriginal = theme.original.normalized().toIndependentOriginal()
        val refs = normalizedOriginal.referencedAssets()
        val shaByRef = linkedMapOf<ThemeImageReference, String>()
        for (ref in refs) {
            val file = assetRepository.resolve(ref) ?: return null
            if (!file.isFile) return null
            shaByRef[ref] = computeCanonicalAssetSha256(ref, file) ?: return null
        }
        return runCatching {
            codec.computeFingerprint(
                name = theme.originalDisplayName,
                publicInfo = theme.publicInfo,
                originalVisuals = normalizedOriginal,
                assetSha256ByRef = shaByRef,
            )
        }.getOrNull()
    }

    private fun rememberCanonicalAssetSha256(
        ref: ThemeImageReference,
        sourceFile: File,
        cleanSha: String,
    ) {
        if (!sourceFile.isFile) return
        val key = CanonicalAssetDigestKey(ref.assetId, sourceFile.length(), sourceFile.lastModified())
        if (canonicalAssetDigestCache.size >= MAX_DIGEST_CACHE_ENTRIES) {
            canonicalAssetDigestCache.clear()
        }
        canonicalAssetDigestCache[key] = cleanSha
    }

    private fun computeCanonicalAssetSha256(
        ref: ThemeImageReference,
        file: File,
    ): String? {
        val key = CanonicalAssetDigestKey(ref.assetId, file.length(), file.lastModified())
        canonicalAssetDigestCache[key]?.let { return it }

        val scan = ThemePackageWebpScanner.scan(file)
        val digest = if (scan.isWebp && scan.isWellFormed && !scan.isAnimated && scan.isCleanStaticWebp) {
            ThemePackageCodec.sha256(file)
        } else {
            workDir.mkdirs()
            val probeName = "fp_probe_${UUID.randomUUID()}"
            val probeDir = File(workDir, probeName)
            registerSessionDir(probeName)
            try {
                probeDir.mkdirs()
                val cleaned = File(probeDir, "clean.webp")
                val res = imageProcessor.processImage(
                    inputFile = file,
                    outputFile = cleaned,
                    maxBytes = MAX_THEME_PACKAGE_BACKGROUND_IMAGE_BYTES,
                    maxEdgePx = MAX_THEME_PACKAGE_BACKGROUND_IMAGE_EDGE,
                )
                if (res !is ThemePackageImageResult.Valid) {
                    return null
                }
                ThemePackageCodec.sha256(res.file)
            } finally {
                unregisterSessionDir(probeName)
                probeDir.deleteRecursively()
            }
        }
        if (canonicalAssetDigestCache.size >= MAX_DIGEST_CACHE_ENTRIES) {
            canonicalAssetDigestCache.clear()
        }
        canonicalAssetDigestCache[key] = digest
        return digest
    }

    private fun collectVisibleSlotReferences(
        visuals: ThemeVisuals,
    ): List<Pair<ThemePackageAssetSlot, ThemeImageReference>> {
        val result = mutableListOf<Pair<ThemePackageAssetSlot, ThemeImageReference>>()
        fun add(slot: ThemePackageAssetSlot, bg: ThemeBackground) {
            if (bg.kind == ThemeBackgroundKind.IMAGE) {
                bg.image?.let { result += slot to it }
            }
        }
        fun effective(bgs: ThemeBackgrounds, mode: ThemeMode): ThemeBackground =
            bgs.effectiveBackground(mode)

        add(ThemePackageAssetSlot.GLOBAL_LIGHT, effective(visuals.globalBackground, ThemeMode.LIGHT))
        add(ThemePackageAssetSlot.GLOBAL_DARK, effective(visuals.globalBackground, ThemeMode.DARK))
        add(ThemePackageAssetSlot.LIST_LIGHT, effective(visuals.list.backgrounds, ThemeMode.LIGHT))
        add(ThemePackageAssetSlot.LIST_DARK, effective(visuals.list.backgrounds, ThemeMode.DARK))
        add(ThemePackageAssetSlot.DETAIL_LIGHT, effective(visuals.detail.backgrounds, ThemeMode.LIGHT))
        add(ThemePackageAssetSlot.DETAIL_DARK, effective(visuals.detail.backgrounds, ThemeMode.DARK))
        return result
    }

    private fun allocateUniqueThemeId(library: ThemeLibrary): String {
        val existingIds = library.installedThemes.map { it.id }.toSet()
        repeat(MAX_ID_ATTEMPTS) {
            val candidate = newThemeId().trim()
            if (candidate.isNotBlank() &&
                candidate != BUILTIN_THEME_ID &&
                candidate !in existingIds
            ) {
                return candidate
            }
        }
        throw ThemePackageException(
            ThemePackageFailureReason.IO_ERROR,
            "failed to allocate unique theme id",
        )
    }

    private fun cleanupSessionDir(sessionId: String, sessionDir: File) {
        unregisterSessionDir(sessionId)
        sessionDir.deleteRecursively()
    }

    private fun failedResult(
        reason: ThemePackageFailureReason,
        message: String,
    ): ThemePackageImportCommitResult.Failed =
        ThemePackageImportCommitResult.Failed(
            reason = reason,
            exception = ThemePackageException(reason, message),
        )

    private inner class ImportSessionImpl(
        override val sessionId: String,
        private val sessionDir: File,
        private val cleanAssetsDir: File,
        val inspected: ThemePackageInspected,
        override val duplicateMatch: ThemePackageDuplicateMatch?,
        override val suggestedDisplayName: String,
        override val assetSummaries: List<ThemePackageAssetSummary>,
    ) : ThemePackageImportSession {
        private val released = AtomicBoolean(false)
        private val allowedAssetIds = inspected.stagedAssets.map { it.logicalId }.toSet()
        val actionMutex = Mutex()

        override val metadata: ThemePackagePublicMetadata = inspected.metadata
        override val previewVisuals: ThemeVisuals = inspected.previewVisuals
        override val fingerprint: String = inspected.fingerprint
        override val isReleased: Boolean get() = released.get()

        override fun resolveAsset(reference: ThemeImageReference): File? {
            if (released.get()) return null
            val id = reference.assetId
            if (!isValidPersistedThemeAssetId(id) || id !in allowedAssetIds) {
                return null
            }
            return resolveInside(cleanAssetsDir, "$id.webp")
        }

        override suspend fun release() {
            withContext(NonCancellable) {
                actionMutex.withLock {
                    releaseLocked()
                }
            }
        }

        suspend fun releaseLocked() {
            if (released.compareAndSet(false, true)) {
                withContext(ioDispatcher + NonCancellable) {
                    cleanupSessionDir(sessionId, sessionDir)
                }
            }
        }
    }

    private inner class ExportSessionImpl(
        override val sessionId: String,
        private val sessionDir: File,
        private val cleanAssetsDir: File,
        private val snapshot: ThemeAssetSnapshot,
        override val targetThemeId: String,
        override val targetRevision: Long,
        override val variant: ThemePackageExportVariant,
        override val metadata: ThemePackagePublicMetadata,
        override val assetSummaries: List<ThemePackageAssetSummary>,
        override val estimatedPackageSizeBytes: Long,
        private val frozenArchiveFile: File,
        private val frozenArchiveSize: Long,
        private val frozenArchiveSha256: String,
        private val frozenAssetsByLogicalId: Map<String, File>,
        private val frozenAssetDigests: Map<String, Pair<Long, String>>,
        private val frozenPreviewFile: File?,
        private val frozenPreviewDigest: Pair<Long, String>?,
    ) : ThemePackageExportSession {
        private val released = AtomicBoolean(false)
        private val allowedIds = frozenAssetsByLogicalId.keys
        private val writeMutex = Mutex()

        override val isReleased: Boolean get() = released.get()

        override fun resolveAsset(logicalId: String): File? {
            if (released.get()) return null
            if (!isValidPersistedThemeAssetId(logicalId) || logicalId !in allowedIds) {
                return null
            }
            return resolveInside(cleanAssetsDir, "$logicalId.webp")
        }

        override suspend fun writeTo(output: OutputStream): Result<Long> {
            if (released.get()) {
                return Result.failure(ThemePackageException(ThemePackageFailureReason.SESSION_RELEASED))
            }
            return writeMutex.withLock {
                if (released.get()) {
                    return@withLock Result.failure(
                        ThemePackageException(ThemePackageFailureReason.SESSION_RELEASED),
                    )
                }
                try {
                    val bytes = withContext(ioDispatcher) {
                        verifyFrozenIntegrity()
                        codec.copyArchiveToStream(frozenArchiveFile, output, frozenArchiveSize)
                    }
                    Result.success(bytes)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    val mapped = error.toThemePackageException(ThemePackageFailureReason.IO_ERROR)
                    logger.warning("theme package export stream failed reason=${mapped.reason}")
                    Result.failure(mapped)
                }
            }
        }

        override suspend fun writeToFile(targetFile: File): Result<Long> {
            if (released.get()) {
                return Result.failure(ThemePackageException(ThemePackageFailureReason.SESSION_RELEASED))
            }
            return writeMutex.withLock {
                if (released.get()) {
                    return@withLock Result.failure(
                        ThemePackageException(ThemePackageFailureReason.SESSION_RELEASED),
                    )
                }
                try {
                    val bytes = withContext(ioDispatcher) {
                        verifyFrozenIntegrity()
                        codec.publishArchiveAtomically(
                            sourceArchive = frozenArchiveFile,
                            targetFile = targetFile,
                            expectedSize = frozenArchiveSize,
                            expectedSha256 = frozenArchiveSha256,
                        )
                    }
                    Result.success(bytes)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    val mapped = error.toThemePackageException(ThemePackageFailureReason.IO_ERROR)
                    logger.warning("theme package export file failed reason=${mapped.reason}")
                    Result.failure(mapped)
                }
            }
        }

        private fun verifyFrozenIntegrity() {
            for ((logicalId, expected) in frozenAssetDigests) {
                val assetFile = frozenAssetsByLogicalId[logicalId]
                themePackageRequire(
                    assetFile != null &&
                        assetFile.isFile &&
                        assetFile.length() == expected.first &&
                        ThemePackageCodec.sha256(assetFile) == expected.second,
                    ThemePackageFailureReason.INTEGRITY_CHECK_FAILED,
                ) { "confirmed export asset changed or missing" }
            }
            frozenPreviewDigest?.let { expected ->
                val preview = frozenPreviewFile
                themePackageRequire(
                    preview != null &&
                        preview.isFile &&
                        preview.length() == expected.first &&
                        ThemePackageCodec.sha256(preview) == expected.second,
                    ThemePackageFailureReason.INTEGRITY_CHECK_FAILED,
                ) { "confirmed preview image changed or missing" }
            }
            themePackageRequire(
                frozenArchiveFile.isFile &&
                    frozenArchiveFile.length() == frozenArchiveSize &&
                    ThemePackageCodec.sha256(frozenArchiveFile) == frozenArchiveSha256,
                ThemePackageFailureReason.INTEGRITY_CHECK_FAILED,
            ) { "frozen export archive changed or missing" }
        }

        override suspend fun release() {
            withContext(NonCancellable) {
                writeMutex.withLock {
                    if (released.compareAndSet(false, true)) {
                        withContext(ioDispatcher + NonCancellable) {
                            try {
                                snapshot.release()
                            } finally {
                                cleanupSessionDir(sessionId, sessionDir)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun resolveInside(directory: File, fileName: String): File? {
        if (fileName.isEmpty() || fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) {
            return null
        }
        val expectedDir = runCatching { directory.canonicalFile }.getOrNull() ?: return null
        val candidate = runCatching { File(expectedDir, fileName).canonicalFile }.getOrNull() ?: return null
        if (candidate.parentFile != expectedDir) return null
        if (!candidate.isFile) return null
        return candidate
    }

    private companion object {
        const val MAX_ID_ATTEMPTS = 8
        const val MAX_DIGEST_CACHE_ENTRIES = 256
    }
}

private fun Throwable.toThemePackageException(
    defaultReason: ThemePackageFailureReason,
): ThemePackageException {
    if (this is ThemePackageException) return this
    return ThemePackageException(
        reason = defaultReason,
        message = message ?: defaultReason.name,
        cause = this,
    )
}
