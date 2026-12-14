package vip.mystery0.pixel.text.data.theme

import com.squareup.moshi.JsonDataException
import com.squareup.moshi.Moshi
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.FileHeader
import net.lingala.zip4j.model.enums.EncryptionMethod
import vip.mystery0.pixel.text.domain.theme.CURRENT_THEME_PACKAGE_MANIFEST_VERSION
import vip.mystery0.pixel.text.domain.theme.CURRENT_THEME_PACKAGE_PALETTE_VERSION
import vip.mystery0.pixel.text.domain.theme.CURRENT_THEME_PACKAGE_THEME_VERSION
import vip.mystery0.pixel.text.domain.theme.ConversationDetailColors
import vip.mystery0.pixel.text.domain.theme.ConversationDetailVisuals
import vip.mystery0.pixel.text.domain.theme.ConversationListAppearance
import vip.mystery0.pixel.text.domain.theme.ConversationListVisuals
import vip.mystery0.pixel.text.domain.theme.DEFAULT_CONVERSATION_LIST_ROW_BACKGROUND_OPACITY
import vip.mystery0.pixel.text.domain.theme.MAX_BUBBLE_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_BUBBLE_OPACITY
import vip.mystery0.pixel.text.domain.theme.MAX_BUBBLE_TAIL_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_BUTTON_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_CARD_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_CONTAINER_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_CONVERSATION_INPUT_PLACEHOLDER_LENGTH
import vip.mystery0.pixel.text.domain.theme.MAX_INPUT_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_INPUT_OPACITY
import vip.mystery0.pixel.text.domain.theme.MAX_LIST_CARD_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MAX_META_BACKDROP_OPACITY
import vip.mystery0.pixel.text.domain.theme.MAX_SMART_CARD_OPACITY
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_BLUR_RADIUS_DP
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_FONT_SCALE
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_LINE_HEIGHT_MULTIPLIER
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_PACKAGE_BACKGROUND_IMAGES
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_PACKAGE_BACKGROUND_IMAGE_BYTES
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_PACKAGE_BACKGROUND_IMAGE_EDGE
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_PACKAGE_BYTES
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_PACKAGE_ENTRIES
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_PACKAGE_JSON_BYTES
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_PACKAGE_PREVIEW_IMAGE_BYTES
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_PACKAGE_PREVIEW_IMAGE_EDGE
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_PACKAGE_UNCOMPRESSED_BYTES
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_SCRIM_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_BUBBLE_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_BUBBLE_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_BUBBLE_TAIL_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_BUTTON_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_CARD_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_CONTAINER_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_INPUT_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_INPUT_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_LIST_CARD_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.MIN_META_BACKDROP_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_SMART_CARD_OPACITY
import vip.mystery0.pixel.text.domain.theme.MIN_THEME_BLUR_RADIUS_DP
import vip.mystery0.pixel.text.domain.theme.MIN_THEME_FONT_SCALE
import vip.mystery0.pixel.text.domain.theme.MIN_THEME_LINE_HEIGHT_MULTIPLIER
import vip.mystery0.pixel.text.domain.theme.MIN_THEME_SCRIM_OPACITY
import vip.mystery0.pixel.text.domain.theme.MaterialColorRole
import vip.mystery0.pixel.text.domain.theme.THEME_PACKAGE_ASSETS_DIR
import vip.mystery0.pixel.text.domain.theme.THEME_PACKAGE_FORMAT
import vip.mystery0.pixel.text.domain.theme.THEME_PACKAGE_MANIFEST_ENTRY
import vip.mystery0.pixel.text.domain.theme.THEME_PACKAGE_PREVIEW_ENTRY
import vip.mystery0.pixel.text.domain.theme.THEME_PACKAGE_THEME_ENTRY
import vip.mystery0.pixel.text.domain.theme.ThemeAvatarShape
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeBubbleStyle
import vip.mystery0.pixel.text.domain.theme.ThemeBubbleTailStyle
import vip.mystery0.pixel.text.domain.theme.ThemeChrome
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorSource
import vip.mystery0.pixel.text.domain.theme.ThemeColorSourceKind
import vip.mystery0.pixel.text.domain.theme.ThemeColorType
import vip.mystery0.pixel.text.domain.theme.ThemeContrastLevel
import vip.mystery0.pixel.text.domain.theme.ThemeDensity
import vip.mystery0.pixel.text.domain.theme.ThemeFabColorRole
import vip.mystery0.pixel.text.domain.theme.ThemeFabShape
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeListDividerStyle
import vip.mystery0.pixel.text.domain.theme.ThemeListLayoutStyle
import vip.mystery0.pixel.text.domain.theme.ThemeMetaStyle
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemePackageAssetSlot
import vip.mystery0.pixel.text.domain.theme.ThemePackageException
import vip.mystery0.pixel.text.domain.theme.ThemePackageFailureReason
import vip.mystery0.pixel.text.domain.theme.ThemePackagePublicMetadata
import vip.mystery0.pixel.text.domain.theme.ThemePaletteStyle
import vip.mystery0.pixel.text.domain.theme.ThemePublicInfo
import vip.mystery0.pixel.text.domain.theme.ThemeShapes
import vip.mystery0.pixel.text.domain.theme.ThemeSmartCardStyle
import vip.mystery0.pixel.text.domain.theme.ThemeSurfaceBlend
import vip.mystery0.pixel.text.domain.theme.ThemeTypography
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.isValidPersistedThemeAssetId
import vip.mystery0.pixel.text.domain.theme.normalizeThemeInputPlaceholder
import vip.mystery0.pixel.text.domain.theme.normalized
import vip.mystery0.pixel.text.domain.theme.normalizedOrNull
import vip.mystery0.pixel.text.domain.theme.themePackageRequire
import vip.mystery0.pixel.text.domain.theme.validateThemePackageAuthor
import vip.mystery0.pixel.text.domain.theme.validateThemePackageDescription
import vip.mystery0.pixel.text.domain.theme.validateThemePackageName
import vip.mystery0.pixel.text.domain.theme.validateThemePackagePublicText
import vip.mystery0.pixel.text.domain.theme.validateThemePackageSource

internal data class ThemePackageStagedAsset(
    val logicalId: String,
    val file: File,
    val sizeBytes: Long,
    val sha256: String,
    val width: Int,
    val height: Int,
    val slots: Set<ThemePackageAssetSlot>,
)

internal data class ThemePackageInspected(
    val manifest: ThemePackageManifest,
    val document: ThemePackageDocument,
    val metadata: ThemePackagePublicMetadata,
    val previewVisuals: ThemeVisuals,
    val stagedAssets: List<ThemePackageStagedAsset>,
    val fingerprint: String,
)

internal data class ThemePackageWritePayload(
    val manifest: ThemePackageManifest,
    val document: ThemePackageDocument,
    val assetsByLogicalId: Map<String, File>,
    val previewFile: File? = null,
)

/**
 * `.pttheme` 离线主题包编解码与容器校验核心。
 *
 * 严格执行普通 ZIP、路径/软链/加密/嵌套/重复键白名单校验，独立校验大小与 SHA-256，
 * 受限读取后再通过 [ThemePackageImageProcessor] 探针与真实解码净化图片。
 */
internal class ThemePackageCodec(
    private val imageProcessor: ThemePackageImageProcessor,
    private val moshi: Moshi = createStrictThemeMoshi(),
    private val storageCheck: ThemePackageStorageCheck = DefaultThemePackageStorageCheck,
    private val fileSystem: ThemeFileSystem = DefaultThemeFileSystem,
) {
    private val manifestAdapter = moshi.adapter(ThemePackageManifest::class.java)
    private val documentAdapter = moshi.adapter(ThemePackageDocument::class.java)
    private val fingerprintAdapter = moshi.adapter(ThemePackageFingerprintPayload::class.java).serializeNulls()

    /**
     * 容器条目清单白名单与数量上限校验，由 [inspect] 与 [writeToStream] 共同调用。
     */
    fun validateContainerEntries(entryPaths: List<String>) {
        themePackageRequire(entryPaths.isNotEmpty(), ThemePackageFailureReason.MANIFEST_OR_THEME_MISSING)
        val seen = linkedSetOf<String>()
        var assetCount = 0
        for (path in entryPaths) {
            themePackageRequire(
                !isUnsafeZipPath(path),
                ThemePackageFailureReason.DISALLOWED_ENTRY_PATH,
            ) { "unsafe entry path" }
            themePackageRequire(
                seen.add(path),
                ThemePackageFailureReason.DISALLOWED_OR_DUPLICATE_ENTRY,
            ) { "duplicate entry path" }
            themePackageRequire(
                isWhitelistedEntryPath(path),
                ThemePackageFailureReason.DISALLOWED_OR_DUPLICATE_ENTRY,
            ) { "entry path not in whitelist" }
            if (path.startsWith("$THEME_PACKAGE_ASSETS_DIR/")) {
                assetCount++
                themePackageRequire(
                    assetCount <= MAX_THEME_PACKAGE_BACKGROUND_IMAGES,
                    ThemePackageFailureReason.LIMIT_EXCEEDED,
                ) { "too many background images in package" }
            }
        }
        themePackageRequire(
            seen.size <= MAX_THEME_PACKAGE_ENTRIES,
            ThemePackageFailureReason.LIMIT_EXCEEDED,
        )
        themePackageRequire(
            THEME_PACKAGE_MANIFEST_ENTRY in seen && THEME_PACKAGE_THEME_ENTRY in seen,
            ThemePackageFailureReason.MANIFEST_OR_THEME_MISSING,
        )
    }

    suspend fun inspectStream(
        openInputStream: suspend () -> InputStream?,
        sessionDir: File,
    ): ThemePackageInspected {
        sessionDir.mkdirs()
        storageCheck.ensureAvailableSpace(sessionDir, 64L * 1024L)
        val archiveFile = File(sessionDir, "incoming.pttheme")
        try {
            val stream = openInputStream()
                ?: throw ThemePackageException(
                    ThemePackageFailureReason.IO_ERROR,
                    "failed to open package input stream",
                )
            val copying = AtomicBoolean(true)
            coroutineScope {
                val closeWatcher = launch(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
                    try {
                        awaitCancellation()
                    } catch (error: CancellationException) {
                        if (copying.get()) {
                            runCatching { stream.close() }
                        }
                        throw error
                    }
                }
                try {
                    stream.use { input ->
                        FileOutputStream(archiveFile).use { output ->
                            copyLimited(input, output, MAX_THEME_PACKAGE_BYTES)
                        }
                    }
                } finally {
                    copying.set(false)
                    closeWatcher.cancel()
                }
            }
            return inspect(archiveFile, sessionDir)
        } finally {
            archiveFile.delete()
        }
    }

    suspend fun inspect(
        inputFile: File,
        sessionDir: File,
    ): ThemePackageInspected {
        themePackageRequire(inputFile.isFile, ThemePackageFailureReason.IO_ERROR) {
            "package file missing"
        }
        val packageSizeBytes = inputFile.length()
        themePackageRequire(
            packageSizeBytes in 1L..MAX_THEME_PACKAGE_BYTES,
            if (packageSizeBytes > MAX_THEME_PACKAGE_BYTES) {
                ThemePackageFailureReason.LIMIT_EXCEEDED
            } else {
                ThemePackageFailureReason.CORRUPT_ARCHIVE
            },
        )

        sessionDir.mkdirs()
        val rawDir = File(sessionDir, "raw").apply { mkdirs() }
        val cleanDir = File(sessionDir, "clean_assets").apply { mkdirs() }

        try {
            val stagedAssets = mutableListOf<ThemePackageStagedAsset>()
            val manifest: ThemePackageManifest
            val document: ThemePackageDocument
            val previewVisuals: ThemeVisuals
            val cleanShaByLogicalRef = linkedMapOf<ThemeImageReference, String>()

            openZipFile(inputFile).use { zip ->
                val headers = readHeadersChecked(zip)
                val headerByPath = headers.associateBy { it.fileName }
                val manifestHeader = headerByPath[THEME_PACKAGE_MANIFEST_ENTRY]
                    ?: throw ThemePackageException(ThemePackageFailureReason.MANIFEST_OR_THEME_MISSING)
                val themeHeader = headerByPath[THEME_PACKAGE_THEME_ENTRY]
                    ?: throw ThemePackageException(ThemePackageFailureReason.MANIFEST_OR_THEME_MISSING)

                var totalUncompressed = 0L

                // 1. 先受限读取并严格校验 manifest.json
                val manifestBytes = extractEntryToBytes(
                    zip = zip,
                    header = manifestHeader,
                    limit = MAX_THEME_PACKAGE_JSON_BYTES,
                )
                totalUncompressed += manifestBytes.size
                themePackageRequire(
                    totalUncompressed <= MAX_THEME_PACKAGE_UNCOMPRESSED_BYTES,
                    ThemePackageFailureReason.LIMIT_EXCEEDED,
                )
                manifest = decodeAndValidateManifest(manifestBytes)

                // 核对 manifest.entries 与 ZIP 条目集合严格一致（排除 manifest.json 自身）
                val manifestEntryByPath = manifest.entries.associateBy { it.path }
                val zipNonManifestPaths = headers
                    .map { it.fileName }
                    .filterNot { it == THEME_PACKAGE_MANIFEST_ENTRY }
                    .toSet()
                themePackageRequire(
                    manifestEntryByPath.keys == zipNonManifestPaths,
                    ThemePackageFailureReason.ENTRIES_MISMATCH,
                )

                // 2. 受限读取、校验摘要并严格解码 theme.json
                val themeRemainingBudget = minOf(
                    MAX_THEME_PACKAGE_JSON_BYTES,
                    MAX_THEME_PACKAGE_UNCOMPRESSED_BYTES - totalUncompressed,
                )
                val themeBytes = extractEntryToBytes(
                    zip = zip,
                    header = themeHeader,
                    limit = themeRemainingBudget,
                )
                totalUncompressed += themeBytes.size
                verifyIntegrity(
                    actualSize = themeBytes.size.toLong(),
                    actualSha256 = sha256(themeBytes),
                    expected = manifestEntryByPath.getValue(THEME_PACKAGE_THEME_ENTRY),
                )
                document = decodeAndValidateDocument(themeBytes)

                // 3. 核对 theme.json 实际引用集合与 ZIP/manifest 资产条目严格一致
                val allDeclaredAssetIds = document.allDeclaredAssetIds()
                val visibleSlotMap = document.visibleAssetSlots()
                val zipAssetIds = headers
                    .mapNotNull { it.fileName.assetIdOrNull() }
                    .toSet()

                val missingDeclared = allDeclaredAssetIds - zipAssetIds
                themePackageRequire(
                    missingDeclared.isEmpty(),
                    ThemePackageFailureReason.MISSING_ASSET,
                ) { "missing referenced asset in package" }

                val missingVisible = visibleSlotMap.keys - zipAssetIds
                themePackageRequire(
                    missingVisible.isEmpty(),
                    ThemePackageFailureReason.MISSING_ASSET,
                ) { "missing visible asset in package" }

                val unreferencedInZip = zipAssetIds - visibleSlotMap.keys
                themePackageRequire(
                    unreferencedInZip.isEmpty(),
                    ThemePackageFailureReason.ENTRIES_MISMATCH,
                ) { "unreferenced asset present in package" }

                // 4. 若含可选 preview.webp，独立受限提取并真实校验（仅校验，不信任用于预览渲染）
                headerByPath[THEME_PACKAGE_PREVIEW_ENTRY]?.let { previewHeader ->
                    val budget = minOf(
                        MAX_THEME_PACKAGE_PREVIEW_IMAGE_BYTES,
                        MAX_THEME_PACKAGE_UNCOMPRESSED_BYTES - totalUncompressed,
                    )
                    storageCheck.ensureAvailableSpace(rawDir, budget.coerceAtLeast(1024L))
                    val rawPreview = File(rawDir, "preview_raw.webp")
                    val cleanPreview = File(rawDir, "preview_clean.webp")
                    val written = extractEntryToFile(zip, previewHeader, rawPreview, budget)
                    totalUncompressed += written
                    verifyIntegrity(
                        actualSize = written,
                        actualSha256 = sha256(rawPreview),
                        expected = manifestEntryByPath.getValue(THEME_PACKAGE_PREVIEW_ENTRY),
                    )
                    processImageChecked(
                        inputFile = rawPreview,
                        outputFile = cleanPreview,
                        maxBytes = MAX_THEME_PACKAGE_PREVIEW_IMAGE_BYTES,
                        maxEdgePx = MAX_THEME_PACKAGE_PREVIEW_IMAGE_EDGE,
                    )
                    rawPreview.delete()
                    cleanPreview.delete()
                }

                // 5. 逐个受限提取、校验摘要并净化全部实际用到的静态背景图
                for (logicalId in visibleSlotMap.keys.sorted()) {
                    currentCoroutineContext().ensureActive()
                    val entryPath = assetEntryPath(logicalId)
                    val assetHeader = headerByPath.getValue(entryPath)
                    val budget = minOf(
                        MAX_THEME_PACKAGE_BACKGROUND_IMAGE_BYTES,
                        MAX_THEME_PACKAGE_UNCOMPRESSED_BYTES - totalUncompressed,
                    )
                    val declaredOrEstimated = assetHeader.uncompressedSize
                        .takeIf { it > 0L }
                        ?.coerceAtMost(MAX_THEME_PACKAGE_BACKGROUND_IMAGE_BYTES)
                        ?: 64L * 1024L
                    storageCheck.ensureAvailableSpace(rawDir, declaredOrEstimated)

                    val rawAsset = File(rawDir, "$logicalId.raw.webp")
                    val written = extractEntryToFile(zip, assetHeader, rawAsset, budget)
                    totalUncompressed += written
                    verifyIntegrity(
                        actualSize = written,
                        actualSha256 = sha256(rawAsset),
                        expected = manifestEntryByPath.getValue(entryPath),
                    )
                    val cleanAsset = File(cleanDir, "$logicalId.webp")
                    val processed = processImageChecked(
                        inputFile = rawAsset,
                        outputFile = cleanAsset,
                        maxBytes = MAX_THEME_PACKAGE_BACKGROUND_IMAGE_BYTES,
                        maxEdgePx = MAX_THEME_PACKAGE_BACKGROUND_IMAGE_EDGE,
                    )
                    rawAsset.delete()

                    val cleanSize = cleanAsset.length()
                    val cleanSha = sha256(cleanAsset)
                    cleanShaByLogicalRef[ThemeImageReference(logicalId)] = cleanSha
                    stagedAssets += ThemePackageStagedAsset(
                        logicalId = logicalId,
                        file = cleanAsset,
                        sizeBytes = cleanSize,
                        sha256 = cleanSha,
                        width = processed.width,
                        height = processed.height,
                        slots = visibleSlotMap.getValue(logicalId),
                    )
                }
            }

            previewVisuals = document.toThemeVisuals().normalized().toIndependentOriginal()
            val publicInfo = ThemePublicInfo(
                author = manifest.author,
                description = manifest.description,
                source = manifest.source,
            )
            val fingerprint = computeFingerprint(
                name = manifest.name,
                publicInfo = publicInfo,
                originalVisuals = previewVisuals,
                assetSha256ByRef = cleanShaByLogicalRef,
            )
            val metadata = ThemePackagePublicMetadata(
                name = manifest.name,
                publicInfo = publicInfo,
                assetCount = stagedAssets.size,
                packageSizeBytes = packageSizeBytes,
            )
            return ThemePackageInspected(
                manifest = manifest,
                document = document,
                metadata = metadata,
                previewVisuals = previewVisuals,
                stagedAssets = stagedAssets,
                fingerprint = fingerprint,
            )
        } finally {
            rawDir.deleteRecursively()
        }
    }

    /** 安装前复验会话暂存的干净静态图，确保未遭外部篡改、截断或删除。 */
    suspend fun verifyStagedAssets(stagedAssets: List<ThemePackageStagedAsset>) {
        themePackageRequire(
            stagedAssets.size <= MAX_THEME_PACKAGE_BACKGROUND_IMAGES,
            ThemePackageFailureReason.LIMIT_EXCEEDED,
        )
        for (asset in stagedAssets) {
            currentCoroutineContext().ensureActive()
            themePackageRequire(
                asset.file.isFile && asset.file.length() == asset.sizeBytes,
                ThemePackageFailureReason.INTEGRITY_CHECK_FAILED,
            ) { "staged asset size mismatch" }
            themePackageRequire(
                asset.sizeBytes in 1L..MAX_THEME_PACKAGE_BACKGROUND_IMAGE_BYTES,
                ThemePackageFailureReason.LIMIT_EXCEEDED,
            )
            themePackageRequire(
                sha256(asset.file) == asset.sha256,
                ThemePackageFailureReason.INTEGRITY_CHECK_FAILED,
            ) { "staged asset digest mismatch" }
        }
    }

    suspend fun write(
        payload: ThemePackageWritePayload,
        outputFile: File,
    ): Long {
        val parent = outputFile.parentFile
            ?: throw ThemePackageException(ThemePackageFailureReason.IO_ERROR, "missing parent directory")
        fileSystem.ensureDirectory(parent)
        storageCheck.ensureAvailableSpace(parent, 64L * 1024L)
        val tempFile = File(parent, "${outputFile.name}.tmp-${UUID.randomUUID()}")
        try {
            val written = FileOutputStream(tempFile).use { out ->
                val bytes = writeToStream(payload, parent, out)
                out.flush()
                out.fd.sync()
                bytes
            }
            try {
                fileSystem.moveAtomically(tempFile, outputFile)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                throw ThemePackageException(
                    ThemePackageFailureReason.IO_ERROR,
                    "atomic publish failed",
                    cause = error,
                )
            }
            return written
        } finally {
            fileSystem.delete(tempFile)
        }
    }

    /** 将已验证并冻结的归档文件直接复制到外部输出流，写入字节受预期长度约束。 */
    suspend fun copyArchiveToStream(
        sourceArchive: File,
        output: OutputStream,
        expectedSize: Long,
    ): Long {
        themePackageRequire(
            sourceArchive.isFile && sourceArchive.length() == expectedSize,
            ThemePackageFailureReason.INTEGRITY_CHECK_FAILED,
        )
        themePackageRequire(
            expectedSize in 1L..MAX_THEME_PACKAGE_BYTES,
            ThemePackageFailureReason.LIMIT_EXCEEDED,
        )
        val written = FileInputStream(sourceArchive).use { input ->
            copyLimited(input, output, expectedSize)
        }
        themePackageRequire(written == expectedSize, ThemePackageFailureReason.INTEGRITY_CHECK_FAILED) {
            "archive size changed during stream copy"
        }
        return written
    }

    /** 将已验证并冻结的归档文件同目录原子发布到目标私有文件；原子移动失败不降级覆盖原目标。 */
    suspend fun publishArchiveAtomically(
        sourceArchive: File,
        targetFile: File,
        expectedSize: Long,
        expectedSha256: String,
    ): Long {
        val parent = targetFile.parentFile
            ?: throw ThemePackageException(ThemePackageFailureReason.IO_ERROR, "missing parent directory")
        fileSystem.ensureDirectory(parent)
        storageCheck.ensureAvailableSpace(parent, expectedSize)
        val tempFile = File(parent, "${targetFile.name}.tmp-${UUID.randomUUID()}")
        try {
            val written = FileInputStream(sourceArchive).use { input ->
                FileOutputStream(tempFile).use { out ->
                    val copied = copyLimited(input, out, expectedSize)
                    out.flush()
                    out.fd.sync()
                    copied
                }
            }
            themePackageRequire(
                written == expectedSize && tempFile.length() == expectedSize && sha256(tempFile) == expectedSha256,
                ThemePackageFailureReason.INTEGRITY_CHECK_FAILED,
            )
            try {
                fileSystem.moveAtomically(tempFile, targetFile)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                throw ThemePackageException(
                    ThemePackageFailureReason.IO_ERROR,
                    "atomic publish failed",
                    cause = error,
                )
            }
            return written
        } finally {
            fileSystem.delete(tempFile)
        }
    }

    suspend fun writeToStream(
        payload: ThemePackageWritePayload,
        stagingDir: File,
        output: OutputStream,
    ): Long {
        val manifest = payload.manifest
        val document = payload.document

        themePackageRequire(
            manifest.format == THEME_PACKAGE_FORMAT &&
                manifest.packageVersion == CURRENT_THEME_PACKAGE_MANIFEST_VERSION &&
                document.themeVersion == CURRENT_THEME_PACKAGE_THEME_VERSION &&
                document.colorSource.paletteVersion == CURRENT_THEME_PACKAGE_PALETTE_VERSION,
            ThemePackageFailureReason.UNSUPPORTED_VERSION,
        )
        validateThemePackageName(manifest.name)
        validateThemePackageAuthor(manifest.author)
        validateThemePackageDescription(manifest.description)
        validateThemePackageSource(manifest.source)

        val visibleSlots = document.visibleAssetSlots()
        themePackageRequire(
            visibleSlots.keys == payload.assetsByLogicalId.keys &&
                document.allDeclaredAssetIds() == payload.assetsByLogicalId.keys,
            ThemePackageFailureReason.ENTRIES_MISMATCH,
        )
        themePackageRequire(
            payload.assetsByLogicalId.size <= MAX_THEME_PACKAGE_BACKGROUND_IMAGES,
            ThemePackageFailureReason.LIMIT_EXCEEDED,
        )

        val themeJsonBytes = documentAdapter.toJson(document).toByteArray(StandardCharsets.UTF_8)
        themePackageRequire(
            themeJsonBytes.size.toLong() <= MAX_THEME_PACKAGE_JSON_BYTES,
            ThemePackageFailureReason.LIMIT_EXCEEDED,
        )

        val rebuiltEntries = mutableListOf<ThemePackageEntry>()
        rebuiltEntries += ThemePackageEntry(
            path = THEME_PACKAGE_THEME_ENTRY,
            size = themeJsonBytes.size.toLong(),
            sha256 = sha256(themeJsonBytes),
        )
        var totalUncompressed = themeJsonBytes.size.toLong()

        for (logicalId in payload.assetsByLogicalId.keys.sorted()) {
            currentCoroutineContext().ensureActive()
            val file = payload.assetsByLogicalId.getValue(logicalId)
            themePackageRequire(file.isFile, ThemePackageFailureReason.MISSING_ASSET)
            val length = file.length()
            themePackageRequire(
                length in 1L..MAX_THEME_PACKAGE_BACKGROUND_IMAGE_BYTES,
                ThemePackageFailureReason.LIMIT_EXCEEDED,
            )
            totalUncompressed += length
            themePackageRequire(
                totalUncompressed <= MAX_THEME_PACKAGE_UNCOMPRESSED_BYTES,
                ThemePackageFailureReason.LIMIT_EXCEEDED,
            )
            rebuiltEntries += ThemePackageEntry(
                path = assetEntryPath(logicalId),
                size = length,
                sha256 = sha256(file),
            )
        }

        payload.previewFile?.let { preview ->
            themePackageRequire(preview.isFile, ThemePackageFailureReason.INVALID_OR_ANIMATED_IMAGE)
            val length = preview.length()
            themePackageRequire(
                length in 1L..MAX_THEME_PACKAGE_PREVIEW_IMAGE_BYTES,
                ThemePackageFailureReason.LIMIT_EXCEEDED,
            )
            totalUncompressed += length
            themePackageRequire(
                totalUncompressed <= MAX_THEME_PACKAGE_UNCOMPRESSED_BYTES,
                ThemePackageFailureReason.LIMIT_EXCEEDED,
            )
            rebuiltEntries += ThemePackageEntry(
                path = THEME_PACKAGE_PREVIEW_ENTRY,
                size = length,
                sha256 = sha256(preview),
            )
        }

        val finalManifest = manifest.copy(entries = rebuiltEntries)
        val manifestBytes = manifestAdapter.toJson(finalManifest).toByteArray(StandardCharsets.UTF_8)
        themePackageRequire(
            manifestBytes.size.toLong() <= MAX_THEME_PACKAGE_JSON_BYTES,
            ThemePackageFailureReason.LIMIT_EXCEEDED,
        )
        totalUncompressed += manifestBytes.size.toLong()
        themePackageRequire(
            totalUncompressed <= MAX_THEME_PACKAGE_UNCOMPRESSED_BYTES,
            ThemePackageFailureReason.LIMIT_EXCEEDED,
        )

        val containerPaths = listOf(THEME_PACKAGE_MANIFEST_ENTRY) + rebuiltEntries.map { it.path }
        validateContainerEntries(containerPaths)

        storageCheck.ensureAvailableSpace(stagingDir, 64L * 1024L)
        val countingOut = LimitedCountingOutputStream(output, MAX_THEME_PACKAGE_BYTES)
        ZipOutputStream(NonClosingOutputStream(countingOut)).use { zipOut ->
            writeZipBytesEntry(zipOut, THEME_PACKAGE_MANIFEST_ENTRY, manifestBytes)
            writeZipBytesEntry(zipOut, THEME_PACKAGE_THEME_ENTRY, themeJsonBytes)
            for (logicalId in payload.assetsByLogicalId.keys.sorted()) {
                currentCoroutineContext().ensureActive()
                writeZipFileEntry(
                    zipOut = zipOut,
                    path = assetEntryPath(logicalId),
                    file = payload.assetsByLogicalId.getValue(logicalId),
                )
            }
            payload.previewFile?.let { preview ->
                writeZipFileEntry(zipOut, THEME_PACKAGE_PREVIEW_ENTRY, preview)
            }
        }
        return countingOut.bytesWritten
    }

    /**
     * 按规范化的作者公开信息、原版视觉与净图 SHA-256 计算稳定内容指纹。
     * 忽略本机 ID、别名、个人编辑、preview.webp、ZIP 压缩时间与包内逻辑资产文件名。
     */
    fun computeFingerprint(
        name: String,
        publicInfo: ThemePublicInfo,
        originalVisuals: ThemeVisuals,
        assetSha256ByRef: Map<ThemeImageReference, String>,
    ): String {
        val cleanName = validateThemePackageName(name)
        val cleanInfo = ThemePublicInfo(
            author = validateThemePackageAuthor(publicInfo.author),
            description = validateThemePackageDescription(publicInfo.description),
            source = validateThemePackageSource(publicInfo.source),
        )
        val independent = originalVisuals.normalized().toIndependentOriginal()
        val canonicalVisuals = independent.remapImages { ref ->
            val sha = assetSha256ByRef[ref]
                ?: throw ThemePackageException(ThemePackageFailureReason.MISSING_ASSET)
            ThemeImageReference("sha256_$sha")
        }.canonicalizeForFingerprint()

        val canonicalPayloadJson = fingerprintAdapter.toJson(
            ThemePackageFingerprintPayload(
                format = THEME_PACKAGE_FORMAT,
                packageVersion = CURRENT_THEME_PACKAGE_MANIFEST_VERSION,
                themeVersion = CURRENT_THEME_PACKAGE_THEME_VERSION,
                name = cleanName,
                author = cleanInfo.author,
                description = cleanInfo.description,
                source = cleanInfo.source,
                visuals = canonicalVisuals,
            ),
        )
        return sha256(canonicalPayloadJson.toByteArray(StandardCharsets.UTF_8))
    }

    private fun openZipFile(file: File): ZipFile {
        return try {
            val zip = ZipFile(file)
            if (!zip.isValidZipFile) {
                zip.close()
                throw ThemePackageException(ThemePackageFailureReason.CORRUPT_ARCHIVE, "invalid zip file")
            }
            zip
        } catch (error: CancellationException) {
            throw error
        } catch (error: ThemePackageException) {
            throw error
        } catch (error: ZipException) {
            throw ThemePackageException(
                ThemePackageFailureReason.CORRUPT_ARCHIVE,
                "corrupt zip archive",
                cause = error,
            )
        } catch (error: Throwable) {
            throw ThemePackageException(
                ThemePackageFailureReason.IO_ERROR,
                "failed to open zip archive",
                cause = error,
            )
        }
    }

    private fun readHeadersChecked(zip: ZipFile): List<FileHeader> {
        val headers = try {
            zip.fileHeaders
        } catch (error: ZipException) {
            throw ThemePackageException(
                ThemePackageFailureReason.CORRUPT_ARCHIVE,
                "corrupt zip central directory",
                cause = error,
            )
        }
        themePackageRequire(headers.isNotEmpty(), ThemePackageFailureReason.MANIFEST_OR_THEME_MISSING)
        for (header in headers) {
            themePackageRequire(
                !header.isEncrypted && header.encryptionMethod == EncryptionMethod.NONE,
                ThemePackageFailureReason.ENCRYPTED_ARCHIVE_NOT_SUPPORTED,
            ) { "encrypted zip entries are not supported" }
            themePackageRequire(
                !header.isDirectory && !isSymlinkOrSpecialPosixFile(header),
                ThemePackageFailureReason.DISALLOWED_ENTRY_PATH,
            ) { "directories or symlinks are not allowed" }
        }
        validateContainerEntries(headers.map { it.fileName })
        return headers
    }

    private fun isSymlinkOrSpecialPosixFile(header: FileHeader): Boolean {
        val attrs = header.externalFileAttributes ?: return false
        if (attrs.size < 4) return false
        val unixMode = (attrs[2].toInt() and 0xFF) or ((attrs[3].toInt() and 0xFF) shl 8)
        val fileType = unixMode and 0xF000
        if (fileType == 0xA000) return true // POSIX symlink
        return fileType != 0 && fileType != 0x8000
    }

    private suspend fun extractEntryToBytes(
        zip: ZipFile,
        header: FileHeader,
        limit: Long,
    ): ByteArray {
        if (header.uncompressedSize > limit) {
            throw ThemePackageException(ThemePackageFailureReason.LIMIT_EXCEEDED)
        }
        val out = ByteArrayOutputStream()
        try {
            zip.getInputStream(header).use { input ->
                copyLimited(input, out, limit)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: ThemePackageException) {
            throw error
        } catch (error: ZipException) {
            throw ThemePackageException(
                ThemePackageFailureReason.CORRUPT_ARCHIVE,
                "corrupt zip entry stream",
                cause = error,
            )
        } catch (error: EOFException) {
            throw ThemePackageException(
                ThemePackageFailureReason.CORRUPT_ARCHIVE,
                "truncated zip entry",
                cause = error,
            )
        } catch (error: Throwable) {
            throw ThemePackageException(
                ThemePackageFailureReason.CORRUPT_ARCHIVE,
                "failed to extract entry",
                cause = error,
            )
        }
        return out.toByteArray()
    }

    private suspend fun extractEntryToFile(
        zip: ZipFile,
        header: FileHeader,
        target: File,
        limit: Long,
    ): Long {
        if (header.uncompressedSize > limit) {
            throw ThemePackageException(ThemePackageFailureReason.LIMIT_EXCEEDED)
        }
        return try {
            zip.getInputStream(header).use { input ->
                val out = try {
                    FileOutputStream(target)
                } catch (error: IOException) {
                    throw ThemePackageException(
                        ThemePackageFailureReason.IO_ERROR,
                        "failed to open target file",
                        cause = error,
                    )
                }
                val ioMappedOut = object : OutputStream() {
                    override fun write(b: Int) {
                        try {
                            out.write(b)
                        } catch (error: IOException) {
                            throw ThemePackageException(
                                ThemePackageFailureReason.IO_ERROR,
                                "failed to write entry file",
                                cause = error,
                            )
                        }
                    }

                    override fun write(b: ByteArray, off: Int, len: Int) {
                        try {
                            out.write(b, off, len)
                        } catch (error: IOException) {
                            throw ThemePackageException(
                                ThemePackageFailureReason.IO_ERROR,
                                "failed to write entry file",
                                cause = error,
                            )
                        }
                    }

                    override fun flush() {
                        try {
                            out.flush()
                        } catch (error: IOException) {
                            throw ThemePackageException(
                                ThemePackageFailureReason.IO_ERROR,
                                "failed to flush entry file",
                                cause = error,
                            )
                        }
                    }

                    override fun close() {
                        out.close()
                    }
                }
                ioMappedOut.use { stream ->
                    copyLimited(input, stream, limit)
                }
            }
        } catch (error: CancellationException) {
            target.delete()
            throw error
        } catch (error: ThemePackageException) {
            target.delete()
            throw error
        } catch (error: ZipException) {
            target.delete()
            throw ThemePackageException(
                ThemePackageFailureReason.CORRUPT_ARCHIVE,
                "corrupt zip entry stream",
                cause = error,
            )
        } catch (error: EOFException) {
            target.delete()
            throw ThemePackageException(
                ThemePackageFailureReason.CORRUPT_ARCHIVE,
                "truncated zip entry",
                cause = error,
            )
        } catch (error: Throwable) {
            target.delete()
            throw ThemePackageException(
                ThemePackageFailureReason.CORRUPT_ARCHIVE,
                "failed to extract entry file",
                cause = error,
            )
        }
    }

    private fun processImageChecked(
        inputFile: File,
        outputFile: File,
        maxBytes: Long,
        maxEdgePx: Int,
    ): ThemePackageImageResult.Valid {
        return when (val result = imageProcessor.processImage(inputFile, outputFile, maxBytes, maxEdgePx)) {
            is ThemePackageImageResult.Valid -> result
            ThemePackageImageResult.SizeLimitExceeded,
            is ThemePackageImageResult.DimensionsExceeded,
            -> throw ThemePackageException(ThemePackageFailureReason.LIMIT_EXCEEDED)
            ThemePackageImageResult.AnimatedNotAllowed,
            ThemePackageImageResult.InvalidOrUnsupported,
            -> throw ThemePackageException(ThemePackageFailureReason.INVALID_OR_ANIMATED_IMAGE)
        }
    }

    private fun verifyIntegrity(
        actualSize: Long,
        actualSha256: String,
        expected: ThemePackageEntry,
    ) {
        themePackageRequire(
            actualSize == expected.size && actualSha256 == expected.sha256,
            ThemePackageFailureReason.INTEGRITY_CHECK_FAILED,
        ) { "entry size or sha256 mismatch" }
    }

    private fun decodeAndValidateManifest(bytes: ByteArray): ThemePackageManifest {
        val text = decodeUtf8Strict(bytes)
        val root = try {
            parseJsonObjectPreservingLongs(text)
        } catch (error: JsonDataException) {
            throw ThemePackageException(
                ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
                "invalid manifest json",
                cause = error,
            )
        } catch (error: Throwable) {
            throw ThemePackageException(
                ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
                "invalid manifest json",
                cause = error,
            )
        }

        val format = root["format"] as? String
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "missing format")
        themePackageRequire(
            format == THEME_PACKAGE_FORMAT,
            ThemePackageFailureReason.UNSUPPORTED_VERSION,
        ) { "unsupported package format" }

        val versionLong = root["packageVersion"].strictLongOrNull()
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "invalid packageVersion")
        themePackageRequire(
            versionLong == CURRENT_THEME_PACKAGE_MANIFEST_VERSION.toLong(),
            ThemePackageFailureReason.UNSUPPORTED_VERSION,
        ) { "unsupported package version" }

        val rawName = root["name"] as? String
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "missing name")
        val name = validateThemePackageName(rawName)

        val rawAuthor = root["author"]
        if (rawAuthor != null && rawAuthor !is String) {
            throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "invalid author")
        }
        val author = validateThemePackageAuthor(rawAuthor)

        val rawDescription = root["description"]
        if (rawDescription != null && rawDescription !is String) {
            throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "invalid description")
        }
        val description = validateThemePackageDescription(rawDescription)

        val rawSource = root["source"]
        if (rawSource != null && rawSource !is String) {
            throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "invalid source")
        }
        val source = validateThemePackageSource(rawSource)

        val rawEntries = root["entries"] as? List<*>
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "missing entries")
        themePackageRequire(rawEntries.isNotEmpty(), ThemePackageFailureReason.ENTRIES_MISMATCH)

        val parsedEntries = mutableListOf<ThemePackageEntry>()
        val seenPaths = linkedSetOf<String>()
        var assetEntryCount = 0
        for (item in rawEntries) {
            val map = item as? Map<*, *>
                ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "invalid entry item")
            val path = map["path"] as? String
                ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "missing entry path")
            val size = map["size"].strictLongOrNull()
                ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "invalid entry size")
            themePackageRequire(size >= 0L, ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
            val sha = map["sha256"] as? String
                ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "missing entry sha256")
            themePackageRequire(
                SHA256_HEX_REGEX.matches(sha),
                ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
            ) { "invalid sha256 format" }

            themePackageRequire(
                path != THEME_PACKAGE_MANIFEST_ENTRY,
                ThemePackageFailureReason.ENTRIES_MISMATCH,
            ) { "manifest must not list itself" }
            themePackageRequire(
                !isUnsafeZipPath(path),
                ThemePackageFailureReason.DISALLOWED_ENTRY_PATH,
            )
            themePackageRequire(
                isWhitelistedEntryPath(path),
                ThemePackageFailureReason.ENTRIES_MISMATCH,
            )
            themePackageRequire(
                seenPaths.add(path),
                ThemePackageFailureReason.ENTRIES_MISMATCH,
            ) { "duplicate manifest entry" }
            if (path.startsWith("$THEME_PACKAGE_ASSETS_DIR/")) {
                assetEntryCount++
                themePackageRequire(
                    assetEntryCount <= MAX_THEME_PACKAGE_BACKGROUND_IMAGES,
                    ThemePackageFailureReason.LIMIT_EXCEEDED,
                )
            }
            parsedEntries += ThemePackageEntry(path = path, size = size, sha256 = sha)
        }
        themePackageRequire(
            THEME_PACKAGE_THEME_ENTRY in seenPaths,
            ThemePackageFailureReason.ENTRIES_MISMATCH,
        )

        return ThemePackageManifest(
            format = format,
            packageVersion = CURRENT_THEME_PACKAGE_MANIFEST_VERSION,
            name = name,
            author = author,
            description = description,
            source = source,
            entries = parsedEntries,
        )
    }

    private fun decodeAndValidateDocument(bytes: ByteArray): ThemePackageDocument {
        val text = decodeUtf8Strict(bytes)
        val root = try {
            parseJsonObjectPreservingLongs(text)
        } catch (error: Throwable) {
            throw ThemePackageException(
                ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
                "invalid theme json",
                cause = error,
            )
        }

        val themeVersion = root["themeVersion"].strictLongOrNull()
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "invalid themeVersion")
        themePackageRequire(
            themeVersion == CURRENT_THEME_PACKAGE_THEME_VERSION.toLong(),
            ThemePackageFailureReason.UNSUPPORTED_VERSION,
        ) { "unsupported theme version" }

        val colorSourceMap = root["colorSource"] as? Map<*, *>
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "missing colorSource")
        validateColorSourceMap(colorSourceMap)

        root["shapes"]?.let {
            val map = it as? Map<*, *>
                ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "invalid shapes")
            validateShapesMap(map)
        }
        root["typography"]?.let {
            val map = it as? Map<*, *>
                ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "invalid typography")
            validateTypographyMap(map)
        }
        root["chrome"]?.let {
            val map = it as? Map<*, *>
                ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "invalid chrome")
            validateChromeMap(map)
        }

        val globalBgMap = root["globalBackground"] as? Map<*, *>
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "missing globalBackground")
        validateBackgroundsMap(globalBgMap, allowInherit = false)

        val listMap = root["list"] as? Map<*, *>
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "missing list")
        validateListMap(listMap)

        val detailMap = root["detail"] as? Map<*, *>
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "missing detail")
        validateDetailMap(detailMap)

        val decoded = try {
            documentAdapter.fromJson(text)
        } catch (error: Throwable) {
            throw ThemePackageException(
                ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
                "failed to decode theme document",
                cause = error,
            )
        } ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON, "null theme document")

        themePackageRequire(
            decoded.themeVersion == CURRENT_THEME_PACKAGE_THEME_VERSION &&
                decoded.colorSource.paletteVersion == CURRENT_THEME_PACKAGE_PALETTE_VERSION,
            ThemePackageFailureReason.UNSUPPORTED_VERSION,
        )
        return decoded
    }

    private fun validateColorSourceMap(map: Map<*, *>) {
        val kindStr = map["kind"] as? String
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        val kind = ThemeColorSourceKind.entries.firstOrNull { it.name == kindStr }
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        val paletteVersion = map["paletteVersion"].strictIntOrNull()
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        themePackageRequire(paletteVersion >= 1, ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        themePackageRequire(
            paletteVersion == CURRENT_THEME_PACKAGE_PALETTE_VERSION,
            ThemePackageFailureReason.UNSUPPORTED_VERSION,
        ) { "unsupported color palette version" }
        themePackageRequire(map["useSameSeed"] is Boolean, ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        validateOptionalEnum(map["paletteStyle"], ThemePaletteStyle.entries)
        validateOptionalEnum(map["contrastLevel"], ThemeContrastLevel.entries)
        map["amoledDark"]?.let {
            themePackageRequire(it is Boolean, ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        }

        val lightSeed = map["lightSeedColor"]
        val darkSeed = map["darkSeedColor"]
        if (lightSeed != null && lightSeed.strictIntOrNull() == null) {
            throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        }
        if (darkSeed != null && darkSeed.strictIntOrNull() == null) {
            throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        }
        if (kind == ThemeColorSourceKind.FIXED_SEED) {
            themePackageRequire(
                lightSeed != null || darkSeed != null,
                ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
            ) { "FIXED_SEED requires at least one seed color" }
        }
    }

    private fun validateBackgroundsMap(map: Map<*, *>, allowInherit: Boolean) {
        val light = map["light"] as? Map<*, *>
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        val dark = map["dark"] as? Map<*, *>
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        validateBackgroundMap(light, allowInherit)
        validateBackgroundMap(dark, allowInherit)
        themePackageRequire(
            map["useSameBackgroundImage"] is Boolean,
            ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
        )
        val modeStr = map["sharedBackgroundImageMode"] as? String
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        themePackageRequire(
            ThemeMode.entries.any { it.name == modeStr },
            ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
        )
    }

    private fun validateBackgroundMap(map: Map<*, *>, allowInherit: Boolean) {
        val kindStr = map["kind"] as? String
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        val kind = ThemeBackgroundKind.entries.firstOrNull { it.name == kindStr }
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        if (!allowInherit && kind == ThemeBackgroundKind.INHERIT) {
            throw ThemePackageException(
                ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
                "global background must not be INHERIT",
            )
        }
        val assetId = map["assetId"]
        val startColor = map["gradientStartColor"]
        val endColor = map["gradientEndColor"]
        validateOptionalFloatRange(map["blurRadiusDp"], MIN_THEME_BLUR_RADIUS_DP.toDouble(), MAX_THEME_BLUR_RADIUS_DP.toDouble())
        validateOptionalFloatRange(map["scrimOpacity"], MIN_THEME_SCRIM_OPACITY.toDouble(), MAX_THEME_SCRIM_OPACITY.toDouble())
        map["gradientAngle"]?.let {
            val angle = it.strictIntOrNull()
                ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
            themePackageRequire(angle in -360..720, ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        }
        when (kind) {
            ThemeBackgroundKind.IMAGE -> {
                val id = assetId as? String
                    ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
                themePackageRequire(
                    isValidPersistedThemeAssetId(id),
                    ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
                )
            }
            ThemeBackgroundKind.GRADIENT -> {
                themePackageRequire(assetId == null, ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
                validateColorMap(startColor)
                if (endColor != null) validateColorMap(endColor)
            }
            ThemeBackgroundKind.INHERIT,
            ThemeBackgroundKind.NONE,
            -> {
                themePackageRequire(assetId == null, ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
            }
        }
    }

    private fun validateShapesMap(map: Map<*, *>) {
        validateOptionalFloatRange(map["bubbleCornerDp"], MIN_BUBBLE_CORNER_DP.toDouble(), MAX_BUBBLE_CORNER_DP.toDouble())
        validateOptionalEnum(map["bubbleTailStyle"], ThemeBubbleTailStyle.entries)
        validateOptionalFloatRange(map["bubbleTailCornerDp"], MIN_BUBBLE_TAIL_CORNER_DP.toDouble(), MAX_BUBBLE_TAIL_CORNER_DP.toDouble())
        validateOptionalFloatRange(map["cardCornerDp"], MIN_CARD_CORNER_DP.toDouble(), MAX_CARD_CORNER_DP.toDouble())
        validateOptionalFloatRange(map["inputCornerDp"], MIN_INPUT_CORNER_DP.toDouble(), MAX_INPUT_CORNER_DP.toDouble())
        validateOptionalFloatRange(map["containerCornerDp"], MIN_CONTAINER_CORNER_DP.toDouble(), MAX_CONTAINER_CORNER_DP.toDouble())
        validateOptionalFloatRange(map["buttonCornerDp"], MIN_BUTTON_CORNER_DP.toDouble(), MAX_BUTTON_CORNER_DP.toDouble())
        validateOptionalEnum(map["avatarShape"], ThemeAvatarShape.entries)
    }

    private fun validateTypographyMap(map: Map<*, *>) {
        validateOptionalFloatRange(map["fontScale"], MIN_THEME_FONT_SCALE.toDouble(), MAX_THEME_FONT_SCALE.toDouble())
        validateOptionalFloatRange(map["lineHeightMultiplier"], MIN_THEME_LINE_HEIGHT_MULTIPLIER.toDouble(), MAX_THEME_LINE_HEIGHT_MULTIPLIER.toDouble())
    }

    private fun validateChromeMap(map: Map<*, *>) {
        validateOptionalEnum(map["fabShape"], ThemeFabShape.entries)
        validateOptionalEnum(map["fabColorRole"], ThemeFabColorRole.entries)
        validateOptionalEnum(map["surfaceBlend"], ThemeSurfaceBlend.entries)
    }

    private fun <E : Enum<E>> validateOptionalEnum(raw: Any?, entries: List<E>) {
        if (raw == null) return
        val name = raw as? String
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        themePackageRequire(entries.any { it.name == name }, ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
    }

    private fun validateOptionalFloatRange(raw: Any?, min: Double, max: Double) {
        if (raw == null) return
        val number = raw as? Number
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        val d = number.toDouble()
        themePackageRequire(d.isFinite() && d in min..max, ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
    }

    private fun validateListMap(map: Map<*, *>) {
        val light = map["light"] as? Map<*, *>
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        val dark = map["dark"] as? Map<*, *>
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        validateListAppearanceMap(light)
        validateListAppearanceMap(dark)
        val backgrounds = map["backgrounds"] as? Map<*, *>
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        validateBackgroundsMap(backgrounds, allowInherit = true)
        validateOptionalEnum(map["layoutStyle"], ThemeListLayoutStyle.entries)
        validateOptionalFloatRange(map["cardCornerDp"], MIN_LIST_CARD_CORNER_DP.toDouble(), MAX_LIST_CARD_CORNER_DP.toDouble())
        validateOptionalEnum(map["density"], ThemeDensity.entries)
        validateOptionalEnum(map["dividerStyle"], ThemeListDividerStyle.entries)
    }

    private fun validateListAppearanceMap(map: Map<*, *>) {
        if (map.containsKey("rowBackgroundOpacity") && map["rowBackgroundOpacity"] != null) {
            val number = map["rowBackgroundOpacity"] as? Number
                ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
            val d = number.toDouble()
            themePackageRequire(
                d.isFinite() && d in 0.0..1.0,
                ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
            ) { "rowBackgroundOpacity out of range" }
        }
        LIST_COLOR_KEYS.forEach { key ->
            if (map.containsKey(key) && map[key] != null) {
                validateColorMap(map[key])
            }
        }
    }

    private fun validateDetailMap(map: Map<*, *>) {
        val light = map["light"] as? Map<*, *>
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        val dark = map["dark"] as? Map<*, *>
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        validateDetailAppearanceMap(light)
        validateDetailAppearanceMap(dark)
        val backgrounds = map["backgrounds"] as? Map<*, *>
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        validateBackgroundsMap(backgrounds, allowInherit = true)
        themePackageRequire(
            map["tintFromBackgroundImage"] is Boolean,
            ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
        )
        validateOptionalEnum(map["bubbleStyle"], ThemeBubbleStyle.entries)
        validateOptionalFloatRange(map["bubbleOpacity"], MIN_BUBBLE_OPACITY.toDouble(), MAX_BUBBLE_OPACITY.toDouble())
        validateOptionalEnum(map["bubbleDensity"], ThemeDensity.entries)
        map["inputBorderEnabled"]?.let {
            themePackageRequire(it is Boolean, ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        }
        validateOptionalFloatRange(map["inputBackgroundOpacity"], MIN_INPUT_OPACITY.toDouble(), MAX_INPUT_OPACITY.toDouble())
        validateOptionalEnum(map["metaStyle"], ThemeMetaStyle.entries)
        validateOptionalFloatRange(map["metaBackdropOpacity"], MIN_META_BACKDROP_OPACITY.toDouble(), MAX_META_BACKDROP_OPACITY.toDouble())
        validateOptionalEnum(map["smartCardStyle"], ThemeSmartCardStyle.entries)
        validateOptionalFloatRange(map["smartCardOpacity"], MIN_SMART_CARD_OPACITY.toDouble(), MAX_SMART_CARD_OPACITY.toDouble())
        map["inputPlaceholder"]?.let {
            val raw = it as? String
                ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
            validateThemePackagePublicText(
                raw = raw,
                maxCodePoints = MAX_CONVERSATION_INPUT_PLACEHOLDER_LENGTH,
                required = false,
                fieldName = "inputPlaceholder",
            )
        }
    }

    private fun validateDetailAppearanceMap(map: Map<*, *>) {
        DETAIL_COLOR_KEYS.forEach { key ->
            if (map.containsKey(key) && map[key] != null) {
                validateColorMap(map[key])
            }
        }
    }

    private fun validateColorMap(value: Any?) {
        val map = value as? Map<*, *>
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        val typeStr = map["type"] as? String
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        val type = ThemeColorType.entries.firstOrNull { it.name == typeStr }
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        val rawVal = map["value"] as? String
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        val normalized = ThemeColorReference(type, rawVal).normalizedOrNull()
            ?: throw ThemePackageException(ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON)
        if (type == ThemeColorType.MATERIAL_ROLE) {
            themePackageRequire(
                MaterialColorRole.fromStorageValue(normalized.value) != null,
                ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
            )
        }
    }

    private fun decodeUtf8Strict(bytes: ByteArray): String {
        return try {
            StandardCharsets.UTF_8
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (error: Throwable) {
            throw ThemePackageException(
                ThemePackageFailureReason.INVALID_SCHEMA_OR_JSON,
                "invalid utf-8 json",
                cause = error,
            )
        }
    }

    private suspend fun copyLimited(
        input: InputStream,
        output: OutputStream,
        limit: Long,
    ): Long {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val read = try {
                input.read(buffer)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                currentCoroutineContext().ensureActive()
                throw error
            }
            currentCoroutineContext().ensureActive()
            if (read < 0) break
            total += read
            themePackageRequire(total <= limit, ThemePackageFailureReason.LIMIT_EXCEEDED) {
                "stream exceeds byte limit=$limit"
            }
            output.write(buffer, 0, read)
        }
        return total
    }

    private fun writeZipBytesEntry(
        zipOut: ZipOutputStream,
        path: String,
        bytes: ByteArray,
    ) {
        val entry = ZipEntry(path)
        zipOut.putNextEntry(entry)
        zipOut.write(bytes)
        zipOut.closeEntry()
    }

    private suspend fun writeZipFileEntry(
        zipOut: ZipOutputStream,
        path: String,
        file: File,
    ) {
        val entry = ZipEntry(path)
        zipOut.putNextEntry(entry)
        FileInputStream(file).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = input.read(buffer)
                if (read < 0) break
                zipOut.write(buffer, 0, read)
            }
        }
        zipOut.closeEntry()
    }

    private class LimitedCountingOutputStream(
        private val delegate: OutputStream,
        private val limit: Long,
    ) : OutputStream() {
        var bytesWritten: Long = 0L
            private set

        override fun write(b: Int) {
            bytesWritten++
            themePackageRequire(bytesWritten <= limit, ThemePackageFailureReason.LIMIT_EXCEEDED)
            delegate.write(b)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            bytesWritten += len
            themePackageRequire(bytesWritten <= limit, ThemePackageFailureReason.LIMIT_EXCEEDED)
            delegate.write(b, off, len)
        }

        override fun flush() {
            delegate.flush()
        }
    }

    private class NonClosingOutputStream(
        private val delegate: OutputStream,
    ) : OutputStream() {
        override fun write(b: Int) = delegate.write(b)
        override fun write(b: ByteArray, off: Int, len: Int) = delegate.write(b, off, len)
        override fun flush() = delegate.flush()
        override fun close() = delegate.flush()
    }

    companion object {
        private val ASSET_ENTRY_REGEX = Regex("^assets/[a-zA-Z0-9_-]+\\.webp$")
        private val SHA256_HEX_REGEX = Regex("^[0-9a-f]{64}$")
        private val LIST_COLOR_KEYS = listOf(
            "rowBackgroundColor",
            "senderColor",
            "summaryColor",
            "timestampColor",
            "unreadIndicatorColor",
            "selectedRowBackgroundColor",
        )
        private val DETAIL_COLOR_KEYS = listOf(
            "receivedTextColor",
            "sentTextColor",
            "receivedBubbleColor",
            "sentBubbleColor",
            "receivedBubbleBorderColor",
            "sentBubbleBorderColor",
            "linkColor",
            "metaTextColor",
            "inputBackgroundColor",
            "sendButtonColor",
        )

        fun assetEntryPath(logicalId: String): String = "$THEME_PACKAGE_ASSETS_DIR/$logicalId.webp"

        private fun String.assetIdOrNull(): String? {
            if (!ASSET_ENTRY_REGEX.matches(this)) return null
            return removePrefix("$THEME_PACKAGE_ASSETS_DIR/").removeSuffix(".webp")
        }

        private fun isUnsafeZipPath(path: String): Boolean {
            if (path.isEmpty()) return true
            if (path.startsWith("/") || path.endsWith("/")) return true
            if (path.contains('\\') || path.contains('\u0000')) return true
            if (path.split('/').any { it == ".." || it == "." || it.isEmpty() }) return true
            return false
        }

        private fun isWhitelistedEntryPath(path: String): Boolean =
            path == THEME_PACKAGE_MANIFEST_ENTRY ||
                path == THEME_PACKAGE_THEME_ENTRY ||
                path == THEME_PACKAGE_PREVIEW_ENTRY ||
                ASSET_ENTRY_REGEX.matches(path)

        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}

private fun Any?.strictLongOrNull(): Long? = when (this) {
    is Long -> this
    is Int -> toLong()
    is Short -> toLong()
    is Byte -> toLong()
    else -> null
}

private fun Any?.strictIntOrNull(): Int? {
    val value = strictLongOrNull() ?: return null
    return if (value in Int.MIN_VALUE..Int.MAX_VALUE) value.toInt() else null
}

private fun ThemePackageDocument.allDeclaredAssetIds(): Set<String> = buildSet {
    fun addBg(bg: ThemePackageBackground) {
        if (bg.kind == ThemeBackgroundKind.IMAGE) {
            bg.assetId?.let(::add)
        }
    }
    addBg(globalBackground.light)
    addBg(globalBackground.dark)
    addBg(list.backgrounds.light)
    addBg(list.backgrounds.dark)
    addBg(detail.backgrounds.light)
    addBg(detail.backgrounds.dark)
}

private fun ThemePackageDocument.visibleAssetSlots(): Map<String, MutableSet<ThemePackageAssetSlot>> {
    val result = linkedMapOf<String, MutableSet<ThemePackageAssetSlot>>()
    fun record(bg: ThemePackageBackground, slot: ThemePackageAssetSlot) {
        if (bg.kind == ThemeBackgroundKind.IMAGE) {
            val id = bg.assetId ?: return
            result.getOrPut(id) { linkedSetOf() }.add(slot)
        }
    }
    fun visibleFor(bgs: ThemePackageBackgrounds, mode: ThemeMode): ThemePackageBackground {
        return if (!bgs.useSameBackgroundImage) {
            if (mode == ThemeMode.LIGHT) bgs.light else bgs.dark
        } else {
            if (bgs.sharedBackgroundImageMode == ThemeMode.LIGHT) bgs.light else bgs.dark
        }
    }
    record(visibleFor(globalBackground, ThemeMode.LIGHT), ThemePackageAssetSlot.GLOBAL_LIGHT)
    record(visibleFor(globalBackground, ThemeMode.DARK), ThemePackageAssetSlot.GLOBAL_DARK)
    record(visibleFor(list.backgrounds, ThemeMode.LIGHT), ThemePackageAssetSlot.LIST_LIGHT)
    record(visibleFor(list.backgrounds, ThemeMode.DARK), ThemePackageAssetSlot.LIST_DARK)
    record(visibleFor(detail.backgrounds, ThemeMode.LIGHT), ThemePackageAssetSlot.DETAIL_LIGHT)
    record(visibleFor(detail.backgrounds, ThemeMode.DARK), ThemePackageAssetSlot.DETAIL_DARK)
    return result
}

internal fun ThemePackageDocument.toThemeVisuals(): ThemeVisuals = ThemeVisuals(
    colorSource = ThemeColorSource(
        kind = colorSource.kind,
        paletteVersion = colorSource.paletteVersion,
        paletteStyle = colorSource.paletteStyle,
        contrastLevel = colorSource.contrastLevel,
        amoledDark = colorSource.amoledDark,
        useSameSeed = colorSource.useSameSeed,
        lightSeedColor = colorSource.lightSeedColor,
        darkSeedColor = colorSource.darkSeedColor,
    ),
    shapes = ThemeShapes(
        bubbleCornerDp = shapes.bubbleCornerDp,
        bubbleTailStyle = shapes.bubbleTailStyle,
        bubbleTailCornerDp = shapes.bubbleTailCornerDp,
        cardCornerDp = shapes.cardCornerDp,
        inputCornerDp = shapes.inputCornerDp,
        containerCornerDp = shapes.containerCornerDp,
        buttonCornerDp = shapes.buttonCornerDp,
        avatarShape = shapes.avatarShape,
    ),
    typography = ThemeTypography(
        fontScale = typography.fontScale,
        lineHeightMultiplier = typography.lineHeightMultiplier,
    ),
    chrome = ThemeChrome(
        fabShape = chrome.fabShape,
        fabColorRole = chrome.fabColorRole,
        surfaceBlend = chrome.surfaceBlend,
    ),
    globalBackground = globalBackground.toDomain(),
    list = ConversationListVisuals(
        light = list.light.toDomain(),
        dark = list.dark.toDomain(),
        backgrounds = list.backgrounds.toDomain(),
        layoutStyle = list.layoutStyle,
        cardCornerDp = list.cardCornerDp,
        density = list.density,
        dividerStyle = list.dividerStyle,
    ),
    detail = ConversationDetailVisuals(
        light = detail.light.toDomain(),
        dark = detail.dark.toDomain(),
        backgrounds = detail.backgrounds.toDomain(),
        tintFromBackgroundImage = detail.tintFromBackgroundImage,
        bubbleStyle = detail.bubbleStyle,
        bubbleOpacity = detail.bubbleOpacity,
        bubbleDensity = detail.bubbleDensity,
        inputBorderEnabled = detail.inputBorderEnabled,
        inputBackgroundOpacity = detail.inputBackgroundOpacity,
        metaStyle = detail.metaStyle,
        metaBackdropOpacity = detail.metaBackdropOpacity,
        smartCardStyle = detail.smartCardStyle,
        smartCardOpacity = detail.smartCardOpacity,
        inputPlaceholder = normalizeThemeInputPlaceholder(detail.inputPlaceholder),
    ),
)

private fun ThemePackageBackgrounds.toDomain(): ThemeBackgrounds = ThemeBackgrounds(
    light = light.toDomain(),
    dark = dark.toDomain(),
    useSameBackgroundImage = useSameBackgroundImage,
    sharedBackgroundImageMode = sharedBackgroundImageMode,
)

private fun ThemePackageBackground.toDomain(): ThemeBackground = when (kind) {
    ThemeBackgroundKind.INHERIT -> ThemeBackground.inherit()
    ThemeBackgroundKind.NONE -> ThemeBackground.none()
    ThemeBackgroundKind.IMAGE -> ThemeBackground.image(
        reference = ThemeImageReference(requireNotNull(assetId)),
        blurRadiusDp = blurRadiusDp,
        scrimOpacity = scrimOpacity,
    )
    ThemeBackgroundKind.GRADIENT -> ThemeBackground.gradient(
        startColor = requireNotNull(gradientStartColor.normalizedOrNull()),
        endColor = gradientEndColor.normalizedOrNull(),
        angle = gradientAngle,
        scrimOpacity = scrimOpacity,
    )
}

private fun ThemePackageListAppearance.toDomain(): ConversationListAppearance = ConversationListAppearance(
    rowBackgroundColor = rowBackgroundColor.normalizedOrNull(),
    rowBackgroundOpacity = rowBackgroundOpacity
        .takeIf { it.isFinite() }
        ?.coerceIn(0f, 1f)
        ?: DEFAULT_CONVERSATION_LIST_ROW_BACKGROUND_OPACITY,
    senderColor = senderColor.normalizedOrNull(),
    summaryColor = summaryColor.normalizedOrNull(),
    timestampColor = timestampColor.normalizedOrNull(),
    unreadIndicatorColor = unreadIndicatorColor.normalizedOrNull(),
    selectedRowBackgroundColor = selectedRowBackgroundColor.normalizedOrNull(),
)

private fun ThemePackageDetailColors.toDomain(): ConversationDetailColors = ConversationDetailColors(
    receivedTextColor = receivedTextColor.normalizedOrNull(),
    sentTextColor = sentTextColor.normalizedOrNull(),
    receivedBubbleColor = receivedBubbleColor.normalizedOrNull(),
    sentBubbleColor = sentBubbleColor.normalizedOrNull(),
    receivedBubbleBorderColor = receivedBubbleBorderColor.normalizedOrNull(),
    sentBubbleBorderColor = sentBubbleBorderColor.normalizedOrNull(),
    linkColor = linkColor.normalizedOrNull(),
    metaTextColor = metaTextColor.normalizedOrNull(),
    inputBackgroundColor = inputBackgroundColor.normalizedOrNull(),
    sendButtonColor = sendButtonColor.normalizedOrNull(),
)

internal fun ThemeVisuals.toPackageDocument(
    logicalIdMapper: (ThemeImageReference) -> String,
): ThemePackageDocument {
    val clean = normalized().toIndependentOriginal()
    return ThemePackageDocument(
        themeVersion = CURRENT_THEME_PACKAGE_THEME_VERSION,
        colorSource = ThemePackageColorSource(
            kind = clean.colorSource.kind,
            paletteVersion = clean.colorSource.paletteVersion,
            paletteStyle = clean.colorSource.paletteStyle,
            contrastLevel = clean.colorSource.contrastLevel,
            amoledDark = clean.colorSource.amoledDark,
            useSameSeed = clean.colorSource.useSameSeed,
            lightSeedColor = clean.colorSource.lightSeedColor,
            darkSeedColor = clean.colorSource.darkSeedColor,
        ),
        shapes = ThemePackageShapes(
            bubbleCornerDp = clean.shapes.bubbleCornerDp,
            bubbleTailStyle = clean.shapes.bubbleTailStyle,
            bubbleTailCornerDp = clean.shapes.bubbleTailCornerDp,
            cardCornerDp = clean.shapes.cardCornerDp,
            inputCornerDp = clean.shapes.inputCornerDp,
            containerCornerDp = clean.shapes.containerCornerDp,
            buttonCornerDp = clean.shapes.buttonCornerDp,
            avatarShape = clean.shapes.avatarShape,
        ),
        typography = ThemePackageTypography(
            fontScale = clean.typography.fontScale,
            lineHeightMultiplier = clean.typography.lineHeightMultiplier,
        ),
        chrome = ThemePackageChrome(
            fabShape = clean.chrome.fabShape,
            fabColorRole = clean.chrome.fabColorRole,
            surfaceBlend = clean.chrome.surfaceBlend,
        ),
        globalBackground = clean.globalBackground.toPackageDto(logicalIdMapper),
        list = ThemePackageListVisuals(
            light = clean.list.light.toPackageDto(),
            dark = clean.list.dark.toPackageDto(),
            backgrounds = clean.list.backgrounds.toPackageDto(logicalIdMapper),
            layoutStyle = clean.list.layoutStyle,
            cardCornerDp = clean.list.cardCornerDp,
            density = clean.list.density,
            dividerStyle = clean.list.dividerStyle,
        ),
        detail = ThemePackageDetailVisuals(
            light = clean.detail.light.toPackageDto(),
            dark = clean.detail.dark.toPackageDto(),
            backgrounds = clean.detail.backgrounds.toPackageDto(logicalIdMapper),
            tintFromBackgroundImage = clean.detail.tintFromBackgroundImage,
            bubbleStyle = clean.detail.bubbleStyle,
            bubbleOpacity = clean.detail.bubbleOpacity,
            bubbleDensity = clean.detail.bubbleDensity,
            inputBorderEnabled = clean.detail.inputBorderEnabled,
            inputBackgroundOpacity = clean.detail.inputBackgroundOpacity,
            metaStyle = clean.detail.metaStyle,
            metaBackdropOpacity = clean.detail.metaBackdropOpacity,
            smartCardStyle = clean.detail.smartCardStyle,
            smartCardOpacity = clean.detail.smartCardOpacity,
            inputPlaceholder = clean.detail.inputPlaceholder,
        ),
    )
}

private fun ThemeBackgrounds.toPackageDto(
    logicalIdMapper: (ThemeImageReference) -> String,
): ThemePackageBackgrounds = ThemePackageBackgrounds(
    light = light.toPackageDto(logicalIdMapper),
    dark = dark.toPackageDto(logicalIdMapper),
    useSameBackgroundImage = useSameBackgroundImage,
    sharedBackgroundImageMode = sharedBackgroundImageMode,
)

private fun ThemeBackground.toPackageDto(
    logicalIdMapper: (ThemeImageReference) -> String,
): ThemePackageBackground = when (kind) {
    ThemeBackgroundKind.INHERIT -> ThemePackageBackground(kind = ThemeBackgroundKind.INHERIT)
    ThemeBackgroundKind.NONE -> ThemePackageBackground(kind = ThemeBackgroundKind.NONE)
    ThemeBackgroundKind.IMAGE -> ThemePackageBackground(
        kind = ThemeBackgroundKind.IMAGE,
        assetId = logicalIdMapper(requireNotNull(image)),
        blurRadiusDp = blurRadiusDp,
        scrimOpacity = scrimOpacity,
    )
    ThemeBackgroundKind.GRADIENT -> ThemePackageBackground(
        kind = ThemeBackgroundKind.GRADIENT,
        gradientStartColor = gradientStartColor.normalizedOrNull(),
        gradientEndColor = gradientEndColor.normalizedOrNull(),
        gradientAngle = gradientAngle,
        scrimOpacity = scrimOpacity,
    )
}

private fun ConversationListAppearance.toPackageDto(): ThemePackageListAppearance = ThemePackageListAppearance(
    rowBackgroundColor = rowBackgroundColor.normalizedOrNull(),
    rowBackgroundOpacity = rowBackgroundOpacity
        .takeIf { it.isFinite() }
        ?.coerceIn(0f, 1f)
        ?: DEFAULT_CONVERSATION_LIST_ROW_BACKGROUND_OPACITY,
    senderColor = senderColor.normalizedOrNull(),
    summaryColor = summaryColor.normalizedOrNull(),
    timestampColor = timestampColor.normalizedOrNull(),
    unreadIndicatorColor = unreadIndicatorColor.normalizedOrNull(),
    selectedRowBackgroundColor = selectedRowBackgroundColor.normalizedOrNull(),
)

private fun ConversationDetailColors.toPackageDto(): ThemePackageDetailColors = ThemePackageDetailColors(
    receivedTextColor = receivedTextColor.normalizedOrNull(),
    sentTextColor = sentTextColor.normalizedOrNull(),
    receivedBubbleColor = receivedBubbleColor.normalizedOrNull(),
    sentBubbleColor = sentBubbleColor.normalizedOrNull(),
    receivedBubbleBorderColor = receivedBubbleBorderColor.normalizedOrNull(),
    sentBubbleBorderColor = sentBubbleBorderColor.normalizedOrNull(),
    linkColor = linkColor.normalizedOrNull(),
    metaTextColor = metaTextColor.normalizedOrNull(),
    inputBackgroundColor = inputBackgroundColor.normalizedOrNull(),
    sendButtonColor = sendButtonColor.normalizedOrNull(),
)

internal fun ThemeVisuals.remapImages(
    remap: (ThemeImageReference) -> ThemeImageReference,
): ThemeVisuals = copy(
    globalBackground = globalBackground.remapImages(remap),
    list = list.copy(backgrounds = list.backgrounds.remapImages(remap)),
    detail = detail.copy(backgrounds = detail.backgrounds.remapImages(remap)),
)

private fun ThemeBackgrounds.remapImages(
    remap: (ThemeImageReference) -> ThemeImageReference,
): ThemeBackgrounds = copy(
    light = light.remapImage(remap),
    dark = dark.remapImage(remap),
)

private fun ThemeBackground.remapImage(
    remap: (ThemeImageReference) -> ThemeImageReference,
): ThemeBackground {
    if (kind != ThemeBackgroundKind.IMAGE) return this
    val ref = image ?: return ThemeBackground.none()
    return copy(image = remap(ref))
}

private fun ThemeVisuals.canonicalizeForFingerprint(): ThemeVisuals = copy(
    list = list.copy(
        light = list.light.copy(
            rowBackgroundOpacity = if (list.light.rowBackgroundOpacity == 0f) 0f else list.light.rowBackgroundOpacity,
        ),
        dark = darkCanonicalListOpacity(list.dark),
    ),
)

private fun darkCanonicalListOpacity(appearance: ConversationListAppearance): ConversationListAppearance =
    appearance.copy(
        rowBackgroundOpacity = if (appearance.rowBackgroundOpacity == 0f) 0f else appearance.rowBackgroundOpacity,
    )
