package vip.mystery0.pixel.text.domain.service

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import vip.mystery0.pixel.text.data.repository.mirror.supplementRecipients
import org.junit.Test
import vip.mystery0.pixel.text.data.repository.mirror.resolveGroupRecipients
import vip.mystery0.pixel.text.data.repository.mirror.resolveMmsPeerAddress
import vip.mystery0.pixel.text.domain.model.ConversationModel

class ServiceMessageOverrideAddressKeyTest {
    @Test fun domesticFormatsShareOnePersistentKey() {
        listOf("13800000000", "+86 138-0000-0000", " 0086 (138) 0000 0000 ").forEach {
            assertEquals("13800000000", serviceMessageAddressKey(it))
        }
        assertEquals("10086", serviceMessageAddressKey("0086-10086"))
        assertEquals("01012345678", serviceMessageAddressKey("+86 (010) 1234 5678"))
    }

    @Test fun senderCaseIsStableAndInternationalPrefixesAreSignificant() {
        assertEquals("BANK42", serviceMessageAddressKey(" Bank-42 "))
        assertEquals("CMCC", serviceMessageAddressKey("cmCc"))
        assertEquals("+441234567890", serviceMessageAddressKey("+44 1234567890"))
        assertNotEquals(serviceMessageAddressKey("+441234567890"), serviceMessageAddressKey("441234567890"))
        assertNotEquals(serviceMessageAddressKey("8610086"), serviceMessageAddressKey("10086"))
    }

    @Test fun blankAndSeparatorOnlyAddressesCannotShareAnOverride() {
        listOf("", "   ", "() -", "+86", "0086", "#!").forEach { assertNull(it, serviceMessageAddressKey(it)) }
    }

    @Test fun unicodeAndMixedSendersKeepSignificantCharactersAndPrefixes() {
        assertEquals("张三", serviceMessageAddressKey(" 张 三 "))
        assertEquals("ÉCOLE", serviceMessageAddressKey("école"))
        assertEquals("+86AB1", serviceMessageAddressKey("+86 Ab-1"))
        assertEquals("0086AB1", serviceMessageAddressKey("0086 Ab-1"))
        assertNull(serviceMessageAddressKey(" INSERT-address-TOKEN "))
        assertNotEquals(serviceMessageAddressKey("AB1"), serviceMessageAddressKey("+86AB1"))
    }

    private fun conversation(id: Long, sender: String, recipients: List<String>? = null) =
        ConversationModel(id, sender, "", 0, groupRecipients = recipients)

    @Test fun membershipIsIndependentOfOrderFormattingDuplicatesAndLastSpeaker() {
        val members = listOf("13800000000", "13900000000", "école")
        val formatted = listOf("École", "0086 139-0000-0000", "+86 (138) 0000 0000",
            "13800000000", "insert-address-token", "")
        val key = requireNotNull(serviceMessageGroupAddressKey(members))
        assertEquals(key, serviceMessageGroupAddressKey(formatted))
        assertEquals(key, conversation(1, members.first(), members).overrideAddress)
        assertEquals(key, conversation(91, members.last(), formatted).overrideAddress)
        assertNotEquals(key, serviceMessageGroupAddressKey(members.dropLast(1)))
        assertEquals("13800000000", conversation(2, "+86 138-0000-0000").overrideAddress)
    }

    @Test fun singleAddressesAndAmbiguousSeparatorsCannotAliasAGroup() {
        val key = requireNotNull(serviceMessageGroupAddressKey(listOf("A,B", "C")))
        assertNotEquals(key, serviceMessageGroupAddressKey(listOf("A", "B,C")))
        for (address in listOf("A,B", "C", key, key.uppercase(), "group:A,B,C")) {
            assertNotEquals(key, conversation(5, address).overrideAddress)
        }
        assertNull(serviceMessageGroupAddressKey(emptyList()))
        assertNull(serviceMessageGroupAddressKey(listOf("10086", "+86 10086", "insert-address-token")))
        assertNull(conversation(5, "10086", emptyList()).overrideAddress)
    }

    @Test fun oneToOneServiceMmsKeepsSingleOverrideBeforeAndAfterThreadSync() {
        for (addresses in listOf(
            listOf(137 to "10086", 151 to "+8613800000000"),
            listOf(137 to "insert-address-token", 151 to "10086"),
            listOf(137 to "10086", 151 to "+8613800000000", 130 to "138-0000-0000",
                129 to "insert-address-token", 150 to "ignored"),
        )) {
            for (ids in listOf(emptySet(), setOf(7L))) {
                val recipients = resolveGroupRecipients(ids, emptyMap(), addresses)
                assertNull(recipients)
                val row = conversation(42, "10086", recipients)
                assertEquals("10086", row.overrideAddress)
                assertTrue(ServiceMessageClassifier.classify(row.address, isGroup = row.groupRecipients != null).isService)
            }
        }
    }

    @Test fun missingMmsFromUsesOnlyTheKnownSinglePeerNeverTheLocalTo() {
        val toLocal = listOf(151 to "+8613800000000")
        val canonical = mapOf(1L to "10086", 2L to "Alice")
        val single = setOf(1L)
        assertEquals("10086", resolveMmsPeerAddress(true, single, canonical, emptyList()))
        assertEquals("10086", resolveMmsPeerAddress(true, single, canonical, toLocal))
        assertNull(resolveMmsPeerAddress(true, emptySet(), canonical, toLocal))
        assertNull(resolveMmsPeerAddress(true, canonical.keys, canonical, toLocal))
        // 资料库要求精确匹配，地址行存在时保留原始格式。
        assertEquals("+86 10086", resolveMmsPeerAddress(true, single, canonical, toLocal + (137 to "+86 10086")))
        assertEquals("10086", resolveMmsPeerAddress(false, emptySet(), emptyMap(),
            listOf(137 to "insert-address-token", 151 to "10086")))
    }

    @Test fun incomingGroupWaitsForCanonicalPeersAndNeverIncludesLocalTo() {
        val local = "+8613800000000"
        val first = listOf(137 to "Alice", 151 to "Bob", 151 to local)
        val rotated = listOf(137 to "Bob", 151 to "Alice", 151 to local)
        val peers = mapOf(1L to "Alice", 2L to "Bob")
        val expected = requireNotNull(serviceMessageGroupAddressKey(peers.values))
        for (addresses in listOf(first, rotated)) {
            val pending = resolveGroupRecipients(emptySet(), emptyMap(), addresses)
            assertEquals(emptyList<String>(), pending)
            val row = conversation(42, addresses.first().second, pending)
            assertNull(row.overrideAddress)
            assertEquals(ServiceMessageSource.GROUP_CHAT,
                ServiceMessageClassifier.classify(row.address, isGroup = row.groupRecipients != null).source)
            for (canonical in listOf(peers, peers.mapKeys { it.key + 500L })) {
                val resolved = resolveGroupRecipients(canonical.keys, canonical, addresses)
                assertEquals(setOf("Alice", "Bob"), requireNotNull(resolved).toSet())
                assertEquals(expected, conversation(77, "Bob", resolved).overrideAddress)
            }
        }
    }

    @Test fun multipleDistinctRecipientsIncludingCcAndBccNeverCreateFallbackKeys() {
        for (role in listOf(151, 130, 129)) {
            val addresses = listOf(137 to "insert-address-token", 151 to "Alice", role to "Bob")
            assertEquals(emptyList<String>(), resolveGroupRecipients(emptySet(), emptyMap(), addresses))
            assertEquals(emptyList<String>(), resolveGroupRecipients(setOf(1L, 2L), mapOf(1L to "Alice"), addresses))
        }
    }

    @Test fun invalidOrDuplicateCanonicalMembersCannotCreateAKey() {
        val ids = setOf(1L, 2L, 3L)
        for (canonical in listOf(
            mapOf(1L to "Alice", 2L to "Bob", 3L to "insert-address-token"),
            mapOf(1L to "10086", 2L to "+86 10086", 3L to "008610086"),
        )) {
            assertEquals(emptyList<String>(), resolveGroupRecipients(ids, canonical, emptyList()))
        }
    }

    @Test fun partialCanonicalSyncDoesNotCreateATemporarySubgroupOrReplaceAKnownMember() {
        val known = mapOf(1L to "甲", 2L to "乙")
        val ids = setOf(1L, 2L, 3L)
        for (mms in listOf(
            listOf(137 to "甲", 151 to "乙"),
            listOf(137 to "甲", 151 to "丙", 130 to "丁"),
        )) {
            val group = resolveGroupRecipients(ids, known, mms)
            assertNull(conversation(1, "甲", group).overrideAddress)
        }
    }

    @Test fun incompleteGroupMustNotWriteAnOverrideForTheSpeaker() {
        val incomplete = resolveGroupRecipients(setOf(1L, 2L), mapOf(1L to "10086"),
            listOf(137 to "10086", 151 to "insert-address-token"))
        assertNull(conversation(1, "10086", incomplete).overrideAddress)
        assertNull(resolveGroupRecipients(emptySet(), emptyMap(),
            listOf(137 to "10086", 151 to "insert-address-token")))
    }

    @Test fun incrementalSyncFillsOnlyUnknownThreadsAndMissingPeerAddresses() = runBlocking {
        val requestedThreads = mutableListOf<Set<Long>>()
        val requestedPeers = mutableListOf<Set<Long>>()
        val complete = supplementRecipients(
            threadIds = setOf(8L, 9L, 10L),
            cached = mapOf(8L to setOf(1L, 2L), 10L to emptySet(), 99L to setOf(4L)),
            fetchThreads = { ids ->
                requestedThreads += ids
                mapOf(9L to setOf(2L, 3L), 10L to setOf(1L))
            },
            cachedCanonical = { ids ->
                assertEquals(setOf(1L, 2L, 3L), ids)
                setOf(1L)
            },
            fetchCanonical = { ids -> requestedPeers += ids; setOf(2L, 3L) },
        )
        assertTrue(complete)
        assertEquals(listOf(setOf(9L, 10L)), requestedThreads)
        assertEquals(listOf(setOf(2L, 3L)), requestedPeers)
    }

    @Test fun knownThreadsSkipProviderAndPartialResponsesRequireReconciliation() = runBlocking {
        val cached = mapOf(8L to setOf(1L, 2L))
        assertTrue(supplementRecipients(setOf(8L), cached,
            fetchThreads = { error("unexpected thread request") },
            cachedCanonical = { setOf(1L, 2L) },
            fetchCanonical = { error("unexpected canonical request") },
        ))
        assertFalse(supplementRecipients(setOf(8L), cached,
            fetchThreads = { error("unexpected thread request") },
            cachedCanonical = { emptySet() },
            fetchCanonical = { setOf(1L) },
        ))
        assertFalse(supplementRecipients(setOf(9L), cached,
            fetchThreads = { emptyMap() },
            cachedCanonical = { error("no addresses") },
            fetchCanonical = { error("no addresses") },
        ))
    }
}
