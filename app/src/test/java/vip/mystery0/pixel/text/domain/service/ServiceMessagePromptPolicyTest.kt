package vip.mystery0.pixel.text.domain.service

import org.junit.Assert.*
import org.junit.Test

class ServiceMessagePromptPolicyTest {
    private val ready = ServiceMessagePromptState(homeVisits = 2)
    private fun eligible(
        state: ServiceMessagePromptState = ready,
        counts: ServiceMessageCandidates = ServiceMessageCandidates(8, 17, 5, 15),
        now: Long = 1000L,
        enabled: Boolean = false,
        loaded: Boolean = true,
        blocked: Boolean = false,
    ) = ServiceMessagePromptPolicy.eligible(state, counts, now, enabled, loaded, blocked)

    @Test fun globalAndRecentThresholdsAreIndependent() {
        assertFalse(eligible(counts = ServiceMessageCandidates(7, 18, 5, 15)))
        assertTrue(eligible(counts = ServiceMessageCandidates(8, 17, 5, 15)))
        assertFalse(eligible(counts = ServiceMessageCandidates(6, 5, 6, 0)))
        assertTrue(eligible(counts = ServiceMessageCandidates(6, 14, 6, 14)))
        assertTrue(eligible(counts = ServiceMessageCandidates(6, 1, 6, 1)))
        assertFalse(eligible(counts = ServiceMessageCandidates(5, 1, 5, 1)))
    }

    @Test fun allServiceInboxRequiresTwelve() {
        assertFalse(eligible(counts = ServiceMessageCandidates(11, 0, 11, 0)))
        assertTrue(eligible(counts = ServiceMessageCandidates(12, 0, 12, 0)))
    }

    @Test fun requiresSecondVisitAndUnobstructedReadyInbox() {
        assertFalse(eligible(ready.copy(homeVisits = 1)))
        assertTrue(eligible())
        assertFalse(eligible(enabled = true))
        assertFalse(eligible(ready.copy(dismissed = true)))
        assertFalse(eligible(loaded = false))
        assertFalse(eligible(blocked = true))
    }

    @Test fun expiryStartsAtFirstRealImpressionAndIncludesDaySeven() {
        val deadline = 1000L + 604800000L
        val shown = ready.copy(firstShownAt = 1000)
        assertTrue(eligible(now = deadline + 1))
        assertTrue(eligible(shown, now = 1000L))
        assertTrue(eligible(shown, now = deadline - 1))
        assertFalse(eligible(shown, now = deadline))
        assertFalse(eligible(shown, now = deadline + 1))
    }

    @Test fun corruptOrFutureStateFailsClosed() {
        assertFalse(eligible(ready.copy(homeVisits = -1)))
        assertFalse(eligible(ready.copy(firstShownAt = -1)))
        assertFalse(eligible(ready.copy(firstShownAt = 1001)))
        assertFalse(eligible(now = 0))
    }
}
