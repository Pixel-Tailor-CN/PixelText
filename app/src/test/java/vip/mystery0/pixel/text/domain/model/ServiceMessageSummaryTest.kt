package vip.mystery0.pixel.text.domain.model

import org.junit.Assert.*
import org.junit.Test
import vip.mystery0.pixel.text.domain.service.ServiceMessageCandidates
import vip.mystery0.pixel.text.domain.service.ServiceMessageClassifier
import vip.mystery0.pixel.text.domain.service.ServiceMessageOverride

class ServiceMessageSummaryTest {
    private val personal = ConversationModel(3, "13800000000", "personal", 500, unreadCount = 42)
    private val latest = ConversationModel(8, "10086", "latest", 400, "Carrier", 4, isMms = true, isService = true)
    private val earlier = ConversationModel(2, "95588", "earlier", 300, unreadCount = 6, isService = true)
    private val read = ConversationModel(9, "CMCC", "read", 100, isService = true)
    private val rows = listOf(personal, latest, earlier, read)

    @Test fun emptyInboxHasNoCandidatesOrBadgeAndKeepsOnlyTheEnabledMenuEntry() {
        for (enabled in listOf(false, true)) for (collapsed in listOf(false, true)) {
            val page = partitionConversations(emptyList(), enabled, collapsed)
            assertTrue(page.personalConversations.isEmpty())
            assertTrue(page.serviceConversations.isEmpty())
            assertNull(page.serviceSummary)
            assertEquals(0, page.serviceUnreadCount)
            assertFalse(page.showServiceEntryAtTop)
            assertEquals(enabled, page.showServiceEntryInMenu)
            assertEquals(ServiceMessageCandidates(0, 0, 0, 0), page.candidates)
        }
    }

    @Test fun pinnedSummaryUsesOnlyLatestServiceMetadataAndAllServiceUnreadCounts() {
        val page = partitionConversations(rows, enabled = true, collapsed = false)
        assertTrue(page.showServiceEntryAtTop)
        assertFalse(page.showServiceEntryInMenu)
        assertEquals(listOf(personal), page.personalConversations)
        assertEquals(listOf(latest, earlier, read), page.serviceConversations)
        val summary = requireNotNull(page.serviceSummary)
        assertEquals(3, summary.conversationCount)
        assertEquals(10, summary.unreadCount)
        assertEquals(400L, summary.latestTimestamp)
        assertEquals("Carrier", summary.latestDisplayName)
        assertEquals("latest", summary.latestSnippet)
        assertTrue(summary.latestIsMms)
    }

    @Test fun collapsedAndEmptyGroupsUseMenuButDisabledModeKeepsOriginalOrder() {
        val collapsed = partitionConversations(rows, true, true)
        assertFalse(collapsed.showServiceEntryAtTop)
        assertTrue(collapsed.showServiceEntryInMenu)
        assertEquals(10, collapsed.serviceUnreadCount)
        val empty = partitionConversations(listOf(personal), true, false)
        assertNull(empty.serviceSummary)
        assertFalse(empty.showServiceEntryAtTop)
        assertTrue(empty.showServiceEntryInMenu)
        val disabled = partitionConversations(rows, false, true)
        assertEquals(rows, disabled.personalConversations)
        assertTrue(disabled.serviceConversations.isEmpty())
        assertFalse(disabled.showServiceEntryInMenu)
        assertFalse(disabled.showServiceEntryAtTop)
        assertEquals(3, disabled.candidates.candidateCount)
    }

    @Test fun onlyFirstTwentyConversationsCountTowardsRecentThreshold() {
        val input = (1..21).map {
            (if (it <= 5 || it == 21) earlier else personal).copy(threadId = it.toLong(), timestamp = 22L - it)
        }
        val counts = partitionConversations(input, false, false).candidates
        assertEquals(6, counts.candidateCount)
        assertEquals(5, counts.recentCandidateCount)
        assertEquals(15, counts.recentPersonalCount)
    }

    @Test fun manualMoveAndRemovalSwitchMembershipAndFallbackToAddress() {
        fun ConversationModel.move(target: ServiceMessageOverride) =
            copy(isService = ServiceMessageClassifier.classify(address, target).isService)
        val page = partitionConversations(listOf(personal.move(ServiceMessageOverride.SERVICE),
            latest.move(ServiceMessageOverride.PERSONAL)), true, false)
        assertEquals(listOf(8L), page.personalConversations.map { it.threadId })
        assertEquals(setOf(3L), page.serviceSummary?.threadIds)
        assertEquals("13800000000", page.serviceSummary?.latestDisplayName)
    }

    @Test fun readAndClearHaveDifferentFixedScopesWithoutPersonalThreads() {
        val input = rows.toMutableList()
        val summary = requireNotNull(partitionConversations(input, true, false).serviceSummary)
        input.add(latest.copy(threadId = 77))
        assertEquals(setOf(8L, 2L), summary.readTargets(null))
        assertEquals(setOf(8L, 2L, 9L), summary.deleteTargets(null))
        val staleSelection = setOf(3L, 8L, 9L, 77L)
        assertEquals(setOf(8L), summary.readTargets(staleSelection))
        assertEquals(setOf(8L, 9L), summary.deleteTargets(staleSelection))
        assertTrue(summary.deleteTargets(emptySet()).isEmpty())
    }

    @Test fun clearExcludesNewArrivalsReassignedIdsAndNoLongerVisibleMessages() {
        val sms = ServiceMessageId(8, 40, 15)
        val mms = ServiceMessageId(8, 41, -15)
        val moved = ServiceMessageId(2, 42, 16)
        val archived = ServiceMessageId(9, 43, 17)
        val confirmed = ServiceDeletionSnapshot(setOf(sms, mms, moved, archived))
        val current = ServiceDeletionSnapshot(setOf(sms, mms, moved.copy(threadId = 3),
            archived.copy(localId = 50), ServiceMessageId(8, 51, 18), ServiceMessageId(77, 52, 19)))
        assertEquals(setOf(8L, 2L, 9L), confirmed.threadIds)
        assertEquals(4, confirmed.messageCount)
        assertEquals(setOf(15L, -15L), confirmed.remaining(current))
        assertTrue(confirmed.remaining(ServiceDeletionSnapshot(emptySet())).isEmpty())
    }
}
