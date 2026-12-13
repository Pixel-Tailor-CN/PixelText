package vip.mystery0.pixel.text.domain.theme

import java.io.File
import kotlinx.coroutines.flow.StateFlow

/** 主题库读取失败原因；均为可重试状态，修复磁盘或版本后再次加载。 */
enum class ThemeLibraryLoadFailure {
    /** 索引损坏、缺必要字段或存在非法组合。 */
    CORRUPT,

    /** 索引或迁移来源的版本超出当前支持范围。 */
    UNSUPPORTED_VERSION,

    /** 文件系统读取或迁移写入失败。 */
    IO,
}

/** 主题库加载状态，读取失败时禁止写入与资源回收，界面暂用内置只读外观。 */
sealed interface ThemeLibraryLoadState {
    data object Loading : ThemeLibraryLoadState

    data class Ready(val library: ThemeLibrary) : ThemeLibraryLoadState

    data class Failed(val failure: ThemeLibraryLoadFailure) : ThemeLibraryLoadState
}

/**
 * 一次提交中发布正式图片的窄接口。
 *
 * 图片发布先于索引提交；提交失败时由仓库回滚本次新增图片，提交成功后所有权移交主题库。
 * 备份导入与主题包安装复用同一接口，不另设测试分支。
 */
interface ThemeAssetStaging {
    /** 本次已发布但尚未随索引提交的正式图片。 */
    val published: Set<ThemeImageReference>

    suspend fun publish(sourceFile: File): Result<ThemeImageReference>

    suspend fun publish(bytes: ByteArray): Result<ThemeImageReference>
}

/**
 * 导图、备份或分享期间锁定主题库引用集合，回收线程不得删除这些图片。
 * 释放后若已无任何库引用或快照持有，文件会在下一次回收时删除。
 */
interface ThemeAssetSnapshot {
    val library: ThemeLibrary
    val references: Set<ThemeImageReference>

    suspend fun release()
}

/**
 * 主题库唯一写入来源。
 *
 * [library] 在读取成功前使用内置默认库；[update] 固定对最新库执行变换并原子提交索引，
 * 调用后即进入不可取消的提交边界。读取失败时 [update] 返回失败，避免覆盖原始数据。
 */
interface ThemeLibraryRepository {
    val library: StateFlow<ThemeLibrary>
    val loadState: StateFlow<ThemeLibraryLoadState>

    /** 启动后台加载；重复调用无副作用。 */
    fun start()

    /** 等待加载完成；已成功时直接返回当前库，失败时保留失败态。 */
    suspend fun ensureLoaded(): Result<ThemeLibrary>

    /** 修复磁盘或版本后重试读取。 */
    suspend fun retryLoad(): Result<ThemeLibrary>

    suspend fun update(transform: (ThemeLibrary) -> ThemeLibrary): Result<Unit>

    /**
     * 先发布本次新增正式资源，再对最新库做变换并提交索引。
     * 任一阶段失败都会回滚本次新增资源；提交成功后不再因调用方取消删除资源。
     * [onCommitted] 在提交成功且仍持有提交锁时回调；结果与最新库等价、未重写索引的成功提交
     * 同样回调。调用方据此把最终投影的正式图保护交给现有持有者，此时外部删除尚未能进入提交边界。
     */
    suspend fun updateWithAssets(
        prepare: suspend (ThemeAssetStaging) -> Unit,
        transform: (ThemeLibrary) -> ThemeLibrary,
        onCommitted: suspend (ThemeLibrary) -> Unit = {},
    ): Result<Unit>

    suspend fun acquireAssetSnapshot(): ThemeAssetSnapshot

    suspend fun <T> withAssetSnapshot(block: suspend (ThemeAssetSnapshot) -> T): T

    /**
     * 释放本次事务发布但未进入主题库的正式图。
     * 仅删除未被库引用、快照锁定或仍在其他提交中准备的图片。
     */
    suspend fun discardUnpublishedAssets(references: Set<ThemeImageReference>): Result<Unit>
}
