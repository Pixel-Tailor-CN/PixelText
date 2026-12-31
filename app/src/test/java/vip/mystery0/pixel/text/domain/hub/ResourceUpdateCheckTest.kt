package vip.mystery0.pixel.text.domain.hub

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ResourceUpdateCheckTest {
    private val update = ResourceUpdateDetail("m2", 20, "r3", 12, "notes")
    private val failure = IllegalStateException("offline")

    @Test fun skippedSourceNeverRequestsManifestAndDoesNotMaskFailure() = runBlocking {
        var requests = 0
        val summary = ResourceUpdateCheck.check(
            folding = false, installed = { false }, resources = { throw failure },
            profiles = { requests++; "unexpected" }, onFailure = { _, _ -> },
        )
        assertEquals(0, requests)
        assertTrue(summary.retry)
        assertFalse(summary.hasUpdate)
    }

    @Test fun installedProfileIsCheckedEvenWhenResourceCallThrows() = runBlocking {
        val summary = ResourceUpdateCheck.check(
            folding = false, installed = { true }, resources = { throw failure },
            profiles = { "p6" }, onFailure = { _, _ -> },
        )
        assertEquals("p6", summary.profileVersion)
        assertFalse(summary.retry)
    }

    @Test fun restoredFoldingChecksMissingProfilesAndKeepsSuccessfulNoContent() = runBlocking {
        var requests = 0
        val summary = ResourceUpdateCheck.check(
            folding = true, installed = { false }, resources = { null },
            profiles = { requests++; throw failure }, onFailure = { _, _ -> },
        )
        assertEquals(1, requests)
        assertFalse(summary.retry)
        assertFalse(summary.hasUpdate)
    }

    @Test fun installedLookupFailureSkipsNetworkAndReportsLocalSource() = runBlocking {
        val errors = mutableListOf<Pair<String, Exception>>()
        var calls = 0
        val summary = ResourceUpdateCheck.check(
            folding = false, installed = { throw failure }, resources = { update },
            profiles = { calls++; "unexpected" }, onFailure = { source, cause -> errors += source to cause },
        )
        assertEquals(listOf("local" to failure), errors)
        assertEquals(0, calls)
        assertEquals(update, summary.resources)
        assertNull(summary.profileVersion)
        assertFalse(summary.retry)
    }

    @Test fun bothManifestFailuresReportOriginalExceptionsAndRequireRetry() = runBlocking {
        val profileError = IllegalArgumentException("invalid")
        val errors = mutableListOf<Pair<String, Exception>>()
        val summary = ResourceUpdateCheck.check(
            folding = false, installed = { true }, resources = { throw failure },
            profiles = { throw profileError }, onFailure = { source, cause -> errors += source to cause },
        )
        assertEquals(2, errors.size)
        assertEquals(mapOf("resources" to failure, "profiles" to profileError), errors.toMap())
        assertTrue(summary.retry)
        assertFalse(summary.hasUpdate)
    }

    @Test fun cancellationIsNeverReportedAsAnUpdateFailure() {
        for (source in listOf("local", "resources", "profiles")) {
            val errors = mutableListOf<Exception>()
            val thrown = assertThrows(CancellationException::class.java) {
                runBlocking {
                    ResourceUpdateCheck.check(
                        folding = false,
                        installed = { if (source == "local") throw CancellationException(source) else true },
                        resources = { if (source == "resources") throw CancellationException(source) else update },
                        profiles = { if (source == "profiles") throw CancellationException(source) else null },
                        onFailure = { _, cause -> errors += cause },
                    )
                }
            }
            assertEquals(source, thrown.message)
            assertTrue(errors.isEmpty())
        }
    }

    @Test fun profilesAreOptInUntilInstalledOrNeededByFolding() {
        assertFalse(ResourceUpdateCheck.shouldCheckProfiles(false, false))
        assertTrue(ResourceUpdateCheck.shouldCheckProfiles(false, true))
        assertTrue(ResourceUpdateCheck.shouldCheckProfiles(true, false))
        assertTrue(ResourceUpdateCheck.shouldCheckProfiles(true, true))
    }

    @Test fun singleAndCombinedUpdatesRetainExactVersionsAndDestinations() {
        val rules = ResourceUpdateCheck.combine(Result.success(update), Result.success(null))
        assertTrue(rules.hasUpdate)
        assertEquals(update, rules.resources)
        assertNull(rules.profileVersion)
        val profiles = ResourceUpdateCheck.combine(Result.success(null), Result.success("p4"))
        assertTrue(profiles.hasUpdate)
        assertNull(profiles.resources)
        assertEquals("p4", profiles.profileVersion)
        val both = ResourceUpdateCheck.combine(Result.success(update), Result.success("p4"))
        assertEquals(update, both.resources)
        assertEquals("p4", both.profileVersion)
        assertFalse(both.retry)
    }

    @Test fun failedSourceCannotSuppressTheOtherUpdate() {
        val rules = ResourceUpdateCheck.combine(Result.success(update), Result.failure(failure))
        assertEquals(update, rules.resources)
        assertFalse(rules.retry)
        val profiles = ResourceUpdateCheck.combine(Result.failure(failure), Result.success("p5"))
        assertEquals("p5", profiles.profileVersion)
        assertFalse(profiles.retry)
    }

    @Test fun retryOnlyWhenEveryAttemptFailsAndSkipIsNotSuccess() {
        assertTrue(ResourceUpdateCheck.combine(Result.failure(failure), null).retry)
        assertTrue(ResourceUpdateCheck.combine(Result.failure(failure), Result.failure(failure)).retry)
        assertFalse(ResourceUpdateCheck.combine(Result.success(null), null).retry)
    }

    @Test fun noContentIsASuccessfulCheckWithNoNotification() {
        val noContent = Result.success(null)
        for (summary in listOf(
            ResourceUpdateCheck.combine(noContent, noContent),
            ResourceUpdateCheck.combine(Result.failure(failure), noContent),
            ResourceUpdateCheck.combine(noContent, Result.failure(failure)),
        )) {
            assertFalse(summary.retry)
            assertFalse(summary.hasUpdate)
        }
    }
}
