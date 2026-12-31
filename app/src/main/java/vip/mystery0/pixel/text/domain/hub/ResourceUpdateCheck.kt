package vip.mystery0.pixel.text.domain.hub

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

data class CombinedResourceUpdateSummary(
    val resources: ResourceUpdateDetail?,
    val profileVersion: String?,
    val retry: Boolean,
) {
    val hasUpdate get() = resources != null || profileVersion != null
}

object ResourceUpdateCheck {
    suspend fun check(
        folding: Boolean,
        installed: suspend () -> Boolean,
        resources: suspend () -> ResourceUpdateDetail?,
        profiles: suspend () -> String?,
        onFailure: (String, Exception) -> Unit,
    ): CombinedResourceUpdateSummary = coroutineScope {
        suspend fun <T> attempt(source: String, block: suspend () -> T): Result<T> = try {
            Result.success(block())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            onFailure(source, error)
            Result.failure(error)
        }

        val offline = async { attempt("resources", resources) }
        val sender = async {
            val local = if (folding) false else attempt("local", installed)
                .getOrElse { return@async Result.failure<String?>(it) }
            if (shouldCheckProfiles(local, folding)) attempt("profiles", profiles) else null
        }
        combine(offline.await(), sender.await())
    }

    fun shouldCheckProfiles(installed: Boolean, folding: Boolean) = installed || folding

    // 空 Result 表示跳过；成功且值为空表示 204 或没有可用更新。
    fun combine(
        resources: Result<ResourceUpdateDetail?>,
        profiles: Result<String?>?,
    ) = CombinedResourceUpdateSummary(
        resources.getOrNull(), profiles?.getOrNull(),
        resources.isFailure && profiles?.isSuccess != true,
    )
}
