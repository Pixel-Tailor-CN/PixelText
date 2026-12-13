package vip.mystery0.pixel.text.data.theme

import java.io.File
import java.util.UUID
import vip.mystery0.pixel.text.domain.theme.ThemeImageDraft
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.isValidPersistedThemeAssetId

/**
 * 主题图片文件核心：正式图与草稿分目录存放，正式图只通过同目录临时文件原子发布。
 * 不依赖 Android，产品与 JVM 测试共用同一实现。
 */
internal class ThemeAssetStore(
    val assetsDir: File,
    val draftsDir: File,
    private val fs: ThemeFileSystem = DefaultThemeFileSystem,
    private val newAssetId: () -> String = { "theme_${UUID.randomUUID()}" },
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
) {
    /** 已发布但尚未被某个索引版本确认的正式图，回收时视为仍在发布流程中。 */
    private val pendingPublished = linkedSetOf<ThemeImageReference>()

    /** 本进程内仍被编辑会话持有的草稿，过期清理不得删除。 */
    private val activeDrafts = linkedSetOf<String>()

    @Synchronized
    fun registerDraft(draftId: String) {
        if (isValidPersistedThemeAssetId(draftId)) {
            activeDrafts += draftId
        }
    }

    @Synchronized
    fun unregisterDraft(draftId: String) {
        activeDrafts -= draftId
    }

    fun resolve(reference: ThemeImageReference): File? {
        val assetId = reference.assetId
        if (!isValidPersistedThemeAssetId(assetId)) {
            return null
        }
        return resolveInside(assetsDir, assetFileName(assetId), mustExist = true)
    }

    fun resolve(draft: ThemeImageDraft): File? {
        val draftId = draft.draftId
        if (!isValidPersistedThemeAssetId(draftId)) {
            return null
        }
        return resolveInside(draftsDir, draftFileName(draftId), mustExist = true)
    }

    /** Android 解码写入草稿时使用；目录与文件名校验和正式读取一致。 */
    fun draftFileForWrite(draftId: String): File? {
        if (!isValidPersistedThemeAssetId(draftId)) {
            return null
        }
        return resolveInside(draftsDir, draftFileName(draftId), mustExist = false)
    }

    fun publishDraft(draft: ThemeImageDraft): Result<ThemeImageReference> {
        val source = resolve(draft)
            ?: return Result.failure(IllegalArgumentException("theme draft missing"))
        return stageFile(source)
    }

    @Synchronized
    fun stageFile(source: File): Result<ThemeImageReference> {
        if (!source.isFile) {
            return Result.failure(IllegalArgumentException("theme asset source missing"))
        }
        val assetId = nextAvailableAssetId()
            ?: return Result.failure(IllegalStateException("theme asset id exhausted"))
        val target = File(assetsDir, assetFileName(assetId))
        val temp = File(assetsDir, "$assetId.tmp-${UUID.randomUUID()}.webp")
        return try {
            fs.copyFile(source, temp)
            fs.publishNoReplace(temp, target)
            val reference = ThemeImageReference(assetId = assetId)
            pendingPublished += reference
            Result.success(reference)
        } catch (error: Throwable) {
            // 只删除本事务的临时文件；失败或碰撞时绝不删除可能属于他人的目标文件。
            fs.delete(temp)
            Result.failure(error)
        }
    }

    @Synchronized
    fun stageBytes(bytes: ByteArray): Result<ThemeImageReference> {
        val assetId = nextAvailableAssetId()
            ?: return Result.failure(IllegalStateException("theme asset id exhausted"))
        val target = File(assetsDir, assetFileName(assetId))
        val temp = File(assetsDir, "$assetId.tmp-${UUID.randomUUID()}.webp")
        return try {
            fs.writeBytes(temp, bytes)
            fs.publishNoReplace(temp, target)
            val reference = ThemeImageReference(assetId = assetId)
            pendingPublished += reference
            Result.success(reference)
        } catch (error: Throwable) {
            // 只删除本事务的临时文件；失败或碰撞时绝不删除可能属于他人的目标文件。
            fs.delete(temp)
            Result.failure(error)
        }
    }

    /** 索引提交后，库引用接管这些图片的保活责任。 */
    @Synchronized
    fun confirmReferenced(references: Set<ThemeImageReference>) {
        pendingPublished -= references
    }

    /** 是否为本次进程内尚未由索引确认的发布图。 */
    @Synchronized
    fun isPendingPublished(reference: ThemeImageReference): Boolean =
        reference in pendingPublished

    @Synchronized
    fun releasePending(references: Set<ThemeImageReference>) {
        pendingPublished -= references
    }

    @Synchronized
    fun deleteAsset(reference: ThemeImageReference): Boolean {
        pendingPublished -= reference
        val file = resolve(reference) ?: return true
        return fs.delete(file)
    }

    fun discardDraft(draft: ThemeImageDraft): Boolean {
        unregisterDraft(draft.draftId)
        val file = resolve(draft) ?: return true
        return fs.delete(file)
    }

    @Synchronized
    fun cleanStaleDrafts(maxAgeMillis: Long) {
        val cutoff = nowMillis() - maxAgeMillis
        fs.listFiles(draftsDir).forEach { file ->
            if (!file.isFile) {
                return@forEach
            }
            val draftId = file.name.draftFileIdOrNull() ?: return@forEach
            if (draftId in activeDrafts) {
                return@forEach
            }
            val lastModified = file.lastModified()
            if (lastModified in 1 until cutoff) {
                fs.delete(file)
            }
        }
    }

    /**
     * 删除不再被主题库或快照持有、且确由本仓库发布的正式图片与遗留临时文件。
     * 非本目录约定命名的文件保持不动；发布中的图片与快照一起保活。
     */
    @Synchronized
    fun collectGarbage(protectedReferences: Set<ThemeImageReference>): Int {
        val protectedIds = (protectedReferences + pendingPublished)
            .map { it.assetId }
            .filter(::isValidPersistedThemeAssetId)
            .toSet()
        var deleted = 0
        fs.listFiles(assetsDir).forEach { file ->
            if (!file.isFile) {
                return@forEach
            }
            val name = file.name
            if (name.isOwnedTemporaryAsset()) {
                if (fs.delete(file)) {
                    deleted++
                }
                return@forEach
            }
            if (!name.endsWith(ASSET_SUFFIX)) {
                return@forEach
            }
            val assetId = name.removeSuffix(ASSET_SUFFIX)
            if (!isValidPersistedThemeAssetId(assetId)) {
                return@forEach
            }
            if (assetId !in protectedIds && fs.delete(file)) {
                deleted++
            }
        }
        return deleted
    }

    private fun nextAvailableAssetId(): String? {
        repeat(MAX_ID_ATTEMPTS) {
            val assetId = newAssetId()
            if (!isValidPersistedThemeAssetId(assetId)) {
                return null
            }
            if (!fs.exists(File(assetsDir, assetFileName(assetId)))) {
                return assetId
            }
        }
        return null
    }

    private fun resolveInside(
        directory: File,
        fileName: String,
        mustExist: Boolean,
    ): File? {
        if (fileName.isEmpty() || fileName.contains('/') || fileName.contains('\\')) {
            return null
        }
        if (fileName.contains("..")) {
            return null
        }
        if (!mustExist) {
            fs.ensureDirectory(directory)
        }
        val expectedDir = try {
            directory.canonicalFile
        } catch (_: Exception) {
            return null
        }
        val candidate = try {
            File(expectedDir, fileName).canonicalFile
        } catch (_: Exception) {
            return null
        }
        if (candidate.parentFile != expectedDir) {
            return null
        }
        if (mustExist && (!candidate.exists() || !candidate.isFile)) {
            return null
        }
        return candidate
    }

    private fun draftFileName(draftId: String): String = "$DRAFT_PREFIX$draftId.webp"

    private fun assetFileName(assetId: String): String = "$assetId$ASSET_SUFFIX"

    private fun String.draftFileIdOrNull(): String? {
        if (!startsWith(DRAFT_PREFIX) || !endsWith(ASSET_SUFFIX)) {
            return null
        }
        val draftId = removePrefix(DRAFT_PREFIX).removeSuffix(ASSET_SUFFIX)
        return draftId.takeIf(::isValidPersistedThemeAssetId)
    }

    /** 仅匹配本仓库生成的 `<assetId>.tmp-<uuid>.webp`，外部相似文件保持不动。 */
    private fun String.isOwnedTemporaryAsset(): Boolean =
        OWNED_TEMP_PATTERN.matches(this)

    internal companion object {
        const val DRAFT_PREFIX = "draft_"
        const val ASSET_SUFFIX = ".webp"
        const val STALE_DRAFT_AGE_MILLIS = 24L * 60 * 60 * 1000
        private const val MAX_ID_ATTEMPTS = 5
        private val OWNED_TEMP_PATTERN =
            Regex("[A-Za-z0-9_-]+\\.tmp-[0-9a-fA-F-]{36}\\.webp")
    }
}
