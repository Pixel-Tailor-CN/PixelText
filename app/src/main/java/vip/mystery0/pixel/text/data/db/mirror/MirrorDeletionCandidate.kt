package vip.mystery0.pixel.text.data.db.mirror

/** 传输类型由查询限定。只有本地行、版本和系统 ID 全部一致才能删除。 */
data class MirrorDeletionCandidate(val localId: Long, val revision: Long, val sourceId: Long)

internal fun matchingDeletionCandidates(
    expected: List<MirrorDeletionCandidate>,
    current: List<MirrorDeletionCandidate>,
): List<MirrorDeletionCandidate> {
    val identities = expected.toHashSet()
    return current.filter { it in identities }
}
