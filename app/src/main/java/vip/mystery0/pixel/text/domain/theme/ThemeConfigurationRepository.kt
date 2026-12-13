package vip.mystery0.pixel.text.domain.theme

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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

/**
 * 编辑器持有的可交接会话，也是当前快照的唯一释放责任人。
 *
 * 仓库在不可取消边界内用 [adoptOrRelease] 或 [takeSnapshotForRelease] 原子替换/交出其
 * 中的正式图保护。因此调用方即使在交接返回时被取消，交接后的快照仍有明确持有者，
 * 不会因为拿不到返回值而滞留。
 */
class ThemeConfigurationEditSession internal constructor(
    target: ThemeConfigurationEditTarget,
    configuration: ThemeConfiguration,
    snapshot: ThemeAssetSnapshot,
) {
    internal val mutex = Mutex()

    @Volatile
    internal var released: Boolean = false
        private set

    @Volatile
    private var currentTarget: ThemeConfigurationEditTarget = target

    @Volatile
    private var currentConfiguration: ThemeConfiguration = configuration

    private var currentSnapshot: ThemeAssetSnapshot? = snapshot

    val target: ThemeConfigurationEditTarget get() = currentTarget

    val configuration: ThemeConfiguration get() = currentConfiguration

    /** 编辑期间锁定目标主题仍引用的正式图，最后持有者释放后才可回收。 */
    val assetSnapshot: ThemeAssetSnapshot
        get() = currentSnapshot ?: error("theme edit session already released")

    /**
     * 用 [snapshot] 替换当前保护，返回应在锁外释放的旧快照。
     * 会话已释放或 [canAdopt] 拒绝时返回传入的新快照，由调用方释放。
     */
    internal suspend fun adoptOrRelease(
        newTarget: ThemeConfigurationEditTarget,
        newConfiguration: ThemeConfiguration,
        snapshot: ThemeAssetSnapshot,
        canAdopt: () -> Boolean,
    ): ThemeSnapshotHandover {
        var adopted = false
        var release: ThemeAssetSnapshot? = null
        mutex.withLock {
            if (released || !runCatching(canAdopt).getOrDefault(false)) {
                release = snapshot
            } else {
                release = currentSnapshot
                currentSnapshot = snapshot
                currentTarget = newTarget
                currentConfiguration = newConfiguration
                adopted = true
            }
        }
        return ThemeSnapshotHandover(adopted = adopted, snapshotToRelease = release)
    }

    /** 标记会话已释放并交出当前快照；并发或重复调用只交出一次。 */
    internal suspend fun takeSnapshotForRelease(): ThemeAssetSnapshot? {
        var release: ThemeAssetSnapshot? = null
        mutex.withLock {
            if (!released) {
                released = true
                release = currentSnapshot
                currentSnapshot = null
            }
        }
        return release
    }
}

internal class ThemeSnapshotHandover(
    val adopted: Boolean,
    val snapshotToRelease: ThemeAssetSnapshot?,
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

    /**
     * 先取得新目标的完整资源保护，再原子替换会话中的旧保护。
     *
     * [canAdopt] 在交接边界内再次确认仍允许改绑（例如草稿未变脏）；拒绝时保留旧保护并返回失败。
     * 改绑成功后立即回调 [onAdopted]，让页面在旧快照释放前展示同一份受保护投影；该回调
     * 不应主动挂起，避免与用户编辑交错。调用方在返回时被取消也不会丢失新快照：它已经属于 [session]。
     */
    suspend fun refreshEditSession(
        session: ThemeConfigurationEditSession,
        themeId: String,
        canAdopt: () -> Boolean = { true },
        onAdopted: (ThemeConfiguration) -> Unit = {},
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
     * [session] 非空时，提交在释放提交锁前把保存目标的最终投影与正式图保护移交给该会话，
     * 关闭索引可见到编辑会话接管之间的删除空窗；结果与最新库等价的成功保存同样交接，
     * 只是不重写索引、不增加修订。保存另一目标时绝不改绑当前活动主题。
     * 返回成功后以真实投影更新编辑器基线。
     */
    suspend fun saveForTarget(
        target: ThemeConfigurationEditTarget,
        base: ThemeConfiguration,
        session: ThemeConfigurationEditSession? = null,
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
