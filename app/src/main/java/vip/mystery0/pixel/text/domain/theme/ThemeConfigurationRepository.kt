package vip.mystery0.pixel.text.domain.theme

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** 旧详情编辑器需要显式区分的冲突字段。 */
enum class ThemeConfigurationEditField {
    SHOW_SIM_INFO,
    INPUT_PLACEHOLDER,
    TEXT_SCALE,
    LIGHT_RECEIVED_TEXT_COLOR,
    LIGHT_SENT_TEXT_COLOR,
    LIGHT_RECEIVED_BUBBLE_COLOR,
    LIGHT_SENT_BUBBLE_COLOR,
    LIGHT_INPUT_BACKGROUND_COLOR,
    LIGHT_BACKGROUND,
    DARK_RECEIVED_TEXT_COLOR,
    DARK_SENT_TEXT_COLOR,
    DARK_RECEIVED_BUBBLE_COLOR,
    DARK_SENT_BUBBLE_COLOR,
    DARK_INPUT_BACKGROUND_COLOR,
    DARK_BACKGROUND,
    BACKGROUND_SHARING,
    TINT_FROM_BACKGROUND_IMAGE,
}

/** 编辑器打开的安装项与起始修订；保存时必须按该目标写回，不能改用当前活动项。 */
data class ThemeConfigurationEditTarget(
    val themeId: String,
    val revision: Long,
)

/** 同一份库快照里的目标与投影基线，避免加载占位值变成编辑起点。 */
data class ThemeConfigurationEditSession(
    val target: ThemeConfigurationEditTarget,
    val configuration: ThemeConfiguration,
    /** 编辑期间锁定目标主题仍引用的正式图，最后持有者释放后才可回收。 */
    val assetSnapshot: ThemeAssetSnapshot,
)

sealed interface ThemeConfigurationSaveResult {
    data class Saved(
        val target: ThemeConfigurationEditTarget,
        val configuration: ThemeConfiguration,
    ) : ThemeConfigurationSaveResult

    data class Conflict(
        val conflictingFields: Set<ThemeConfigurationEditField>,
    ) : ThemeConfigurationSaveResult

    data class TargetMissing(val themeId: String) : ThemeConfigurationSaveResult

    data class Failed(val error: Throwable) : ThemeConfigurationSaveResult
}

interface ThemeConfigurationRepository {
    val configuration: StateFlow<ThemeConfiguration>

    /** 等待真实库加载；失败态不自动重试。 */
    suspend fun ensureLoaded(): Result<Unit>

    /** 从同一份库快照捕获指定安装项；themeId 为空时使用当前活动项。 */
    suspend fun captureEditSession(themeId: String? = null): Result<ThemeConfigurationEditSession>

    /** 先取得新目标的完整资源保护，再释放旧会话；交接期间不出现无保护空窗。 */
    suspend fun refreshEditSession(
        session: ThemeConfigurationEditSession,
        themeId: String,
    ): Result<ThemeConfigurationEditSession>

    /** 观察指定安装项的投影；目标被删除时发射 null。 */
    fun observeTheme(themeId: String): Flow<ThemeConfiguration?>

    /** 释放编辑会话持有的正式图保护并等待回收完成。 */
    suspend fun releaseEditSession(session: ThemeConfigurationEditSession)

    /** 在仓库应用作用域释放编辑会话，供 ViewModel 清除时调用。 */
    fun releaseEditSessionAsync(session: ThemeConfigurationEditSession)

    /**
     * 按打开时的安装项与基线保存旧详情草稿。
     *
     * [prepare] 在正式提交前发布本次草稿图片；冲突、目标删除或失败时由仓库回滚。
     * 返回成功后以真实投影更新编辑器基线。
     */
    suspend fun saveForTarget(
        target: ThemeConfigurationEditTarget,
        base: ThemeConfiguration,
        prepare: suspend (ThemeAssetStaging) -> ThemeConfiguration,
    ): ThemeConfigurationSaveResult

    /**
     * Persists [configuration].
     *
     * Once invoked, the write is non-cancellable: cancellation of the caller job does not
     * abort mutex acquisition or disk commit. Failed commits leave [configuration] unchanged.
     */
    suspend fun save(configuration: ThemeConfiguration): Result<Unit>

    /**
     * Applies [transform] to the latest configuration and persists the result under a mutex.
     *
     * Once invoked, the transaction is non-cancellable with the same guarantee as [save].
     * Failed commits leave [configuration] unchanged.
     */
    suspend fun update(
        transform: (ThemeConfiguration) -> ThemeConfiguration,
    ): Result<Unit>
}
