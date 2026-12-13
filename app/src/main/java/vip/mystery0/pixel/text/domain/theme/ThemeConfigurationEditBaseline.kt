package vip.mystery0.pixel.text.domain.theme

/**
 * 旧详情编辑器当前展示的基线及其正式图保护。
 *
 * 只有草稿仍等于 [base]（用户已撤回全部本地改动）时才允许把基线切到库里的新投影。
 * 切换统一走仓库交接：仓库先锁定新快照再替换旧快照，成功后才返回；页面据此展示与
 * 快照一致的投影，草稿变脏或目标已删除时保留原基线，不产生无保护的展示。
 */
class ThemeConfigurationEditBaseline internal constructor(
    private val repository: ThemeConfigurationRepository,
    val session: ThemeConfigurationEditSession,
) {
    var base: ThemeConfiguration = session.configuration
        private set

    val target: ThemeConfigurationEditTarget get() = session.target

    val configuration: ThemeConfiguration get() = session.configuration

    /** 草稿已回落到旧基线且库已有新投影；此时才自动切换基线。 */
    fun shouldAdopt(
        draft: ThemeConfiguration,
        persisted: ThemeConfiguration,
        isReady: Boolean,
        isSaving: Boolean,
    ): Boolean {
        return isReady && !isSaving && draft == base && base != persisted
    }

    /**
     * 把基线切到库里的最新投影。
     *
     * [canAdopt] 在交接边界内再次确认草稿仍等于基线且页面仍可编辑；[onAdopted] 在改绑成功后、
     * 旧快照释放前收到同一份受保护投影，页面据此同步展示。失败或被拒绝时返回 null 并保留原保护。
     */
    suspend fun adoptLatest(
        canAdopt: () -> Boolean,
        onAdopted: (ThemeConfiguration) -> Unit = {},
    ): ThemeConfiguration? {
        val result = repository.refreshEditSession(
            session = session,
            themeId = session.target.themeId,
            canAdopt = canAdopt,
            onAdopted = { configuration ->
                base = configuration
                onAdopted(configuration)
            },
        )
        if (result.isFailure) {
            return null
        }
        return session.configuration
    }

    /** 保存成功后仓库已在提交内交接会话，这里只同步页面基线。 */
    fun acceptLatest() {
        base = session.configuration
    }

    /** 页面退出或放弃编辑时释放当前保护。 */
    suspend fun release() {
        repository.releaseEditSession(session)
    }
}
