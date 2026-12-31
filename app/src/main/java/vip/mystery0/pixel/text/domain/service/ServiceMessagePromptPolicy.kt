package vip.mystery0.pixel.text.domain.service

data class ServiceMessagePromptState(
    val homeVisits: Int = 0,
    val firstShownAt: Long = 0,
    val dismissed: Boolean = false,
) {
    val valid get() = homeVisits >= 0 && firstShownAt >= 0 && (firstShownAt == 0L || homeVisits >= 2)
}

data class ServiceMessageCandidates(
    val candidateCount: Int,
    val personalCount: Int,
    val recentCandidateCount: Int,
    val recentPersonalCount: Int,
)

object ServiceMessagePromptPolicy {
    const val LIFETIME = 7L * 24 * 60 * 60 * 1000

    fun eligible(
        state: ServiceMessagePromptState,
        counts: ServiceMessageCandidates,
        now: Long,
        enabled: Boolean,
        ready: Boolean,
        blocked: Boolean,
    ): Boolean {
        if (!state.valid || state.dismissed || enabled || !ready || blocked || state.homeVisits < 2) return false
        if (now <= 0 || state.firstShownAt > now) return false
        if (state.firstShownAt > 0 && now - state.firstShownAt >= LIFETIME) return false
        return with(counts) {
            candidateCount >= 12 || (candidateCount >= 8 && personalCount >= 1) ||
                (recentCandidateCount >= 6 && recentPersonalCount >= 1)
        }
    }
}
