package vip.mystery0.pixel.text.domain.theme

import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * 已通过隔离校验的离线主题包导入预览会话。
 *
 * 会话持有独立隔离暂存目录与净化后的静态背景图片；在调用 [release] 或成功提交安装/切换之前
 * 一直保持有效，确保预览渲染期间可安全解析会话私有资产而不污染正式主题库。
 * 退出导入页或取消操作时必须显式调用 [release]。
 */
interface ThemePackageImportSession {
    val sessionId: String
    val metadata: ThemePackagePublicMetadata
    val previewVisuals: ThemeVisuals
    val assetSummaries: List<ThemePackageAssetSummary>
    val duplicateMatch: ThemePackageDuplicateMatch?
    val suggestedDisplayName: String
    val fingerprint: String
    val isReleased: Boolean

    /** 仅解析属于本预览会话的受控逻辑资产文件，绝不返回正式库图或外部路径。 */
    fun resolveAsset(reference: ThemeImageReference): File?

    /** 幂等释放会话并彻底清理其隔离暂存目录。 */
    suspend fun release()
}

/**
 * 冻结选定版本与正式图快照的离线主题包导出会话。
 *
 * 在 [ThemePackageRepository.prepareExport] 时即锁定主题库资产快照、校验全部所需图片并冻结
 * 导出载荷，保证确认页展示的缩略图、公开信息与最终 [writeTo] / [writeToFile] 写出的内容完全一致，
 * 防止确认期间并发编辑或删除导致意外泄漏或写盘失败。
 * 完成保存或分享后（或取消确认面板时）应显式调用 [release] 释放快照与临时目录。
 */
interface ThemePackageExportSession {
    val sessionId: String
    val targetThemeId: String
    val targetRevision: Long
    val variant: ThemePackageExportVariant
    val metadata: ThemePackagePublicMetadata
    val assetSummaries: List<ThemePackageAssetSummary>
    val estimatedPackageSizeBytes: Long
    val isReleased: Boolean

    /** 解析本导出会话内已冻结的静态图片文件，供确认页缩略图渲染。 */
    fun resolveAsset(logicalId: String): File?

    /**
     * 将冻结并校验完好的一致主题包写出到外部输出流（如 SAF 文档流），受包大小上限约束。
     * 写出前再次校验已确认工作资源与冻结归档完整性；普通外部流不具备原子替换能力，
     * 若中途写入失败（如 `IOException`），由调用方负责清理新建外部文档，本会话保留以供重试。
     */
    suspend fun writeTo(output: OutputStream): Result<Long>

    /**
     * 将冻结并校验完好的一致主题包同目录原子发布到目标私有文件（如系统分享缓存目录）。
     * 写出前再次校验已确认工作资源与冻结归档完整性；原子移动失败时保留已有目标且不降级覆盖。
     */
    suspend fun writeToFile(targetFile: File): Result<Long>

    /** 幂等释放资产快照并清理导出工作目录。 */
    suspend fun release()
}

sealed interface ThemePackageImportCommitResult {
    data class Installed(
        val themeId: String,
        val displayName: String,
        val activated: Boolean,
    ) : ThemePackageImportCommitResult

    data class SwitchedExisting(
        val themeId: String,
        val displayName: String,
    ) : ThemePackageImportCommitResult

    data class Failed(
        val reason: ThemePackageFailureReason,
        val exception: ThemePackageException,
    ) : ThemePackageImportCommitResult
}

/**
 * `.pttheme` 离线主题包的预检、安装、重复切换与双版本导出仓库契约。
 */
interface ThemePackageRepository {
    /**
     * 从受限输入流读取并校验主题包，返回可供本机渲染预览的隔离会话。
     * 校验失败或协程取消自动删除暂存目录，绝不修改主题库。
     */
    suspend fun prepareImport(
        openInputStream: suspend () -> InputStream?,
    ): Result<ThemePackageImportSession>

    suspend fun prepareImport(file: File): Result<ThemePackageImportSession>

    /**
     * 安装预览会话中的主题（全新主题或显式另存副本）。
     * 安装前复验会话暂存文件，并在主题库原子事务中核对并发重复状态变化；
     * 成功安装后自动释放 [session]，失败或取消时保留会话以便重试或显式释放。
     */
    suspend fun install(
        session: ThemePackageImportSession,
        displayName: String = session.suggestedDisplayName,
        mode: ThemePackageInstallMode = ThemePackageInstallMode.INSTALL_ONLY,
        allowDuplicateCopy: Boolean = false,
    ): ThemePackageImportCommitResult

    /**
     * 重复导入相同原版时切换到已有本地条目，保留其个人定制、别名与阅读偏好。
     * 若目标条目已被并发删除，拒绝静默重定向并返回失败。
     * 成功切换后自动释放 [session]。
     */
    suspend fun switchToExisting(
        session: ThemePackageImportSession,
    ): ThemePackageImportCommitResult

    /**
     * 按选定版本准备导出会话，校验公开字段、收起共图隐藏槽并锁定资产快照。
     * 缺图直接阻断并返回缺失槽位；目标缺失或修订并发变化时拒绝静默导出。
     */
    suspend fun prepareExport(
        request: ThemePackageExportRequest,
        previewImageBytes: ByteArray? = null,
    ): Result<ThemePackageExportSession>

    /**
     * 安全清理进程异常中断后遗留在工作目录的非活动会话暂存。
     */
    suspend fun cleanStaleWork()
}
