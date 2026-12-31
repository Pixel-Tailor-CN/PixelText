package vip.mystery0.pixel.text.viewmodel

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import vip.mystery0.pixel.text.data.repository.SenderProfileInstallResult
import vip.mystery0.pixel.text.data.repository.SenderProfileUpdateAvailability
import vip.mystery0.pixel.text.domain.model.SenderProfileManifest
import vip.mystery0.pixel.text.domain.model.SenderProfileUpdateInfo

class ServiceMessageEnableCoordinatorTest {
    private class Fixture(scope: CoroutineScope) {
        val manifest = SenderProfileManifest("v2", 1, "digest", 123, "local", "", 1, null)
        var version: suspend () -> String? = { null }
        var check: suspend () -> SenderProfileUpdateAvailability = {
            SenderProfileUpdateAvailability.Available(SenderProfileUpdateInfo("v2", 123, ""), manifest)
        }
        var install: suspend ((String, Float) -> Unit) -> SenderProfileInstallResult = {
            SenderProfileInstallResult.Success("v2")
        }
        var lookups = 0
        var checks = 0
        val installs = mutableListOf<SenderProfileManifest>()
        var dismissed = 0
        var enabled = 0
        val coordinator = ServiceMessageEnableCoordinator(
            scope = CoroutineScope(scope.coroutineContext + Dispatchers.Unconfined),
            currentVersion = { lookups++; version() },
            checkUpdate = { checks++; check() },
            install = { input, report -> installs += input; install(report) },
            dismissPrompt = { dismissed++ },
            enableFolding = { enabled++ },
            checkingLabel = { "checking" },
            failureLabel = { "failed" },
        )
        val state get() = coordinator.state.value

        fun assertDisabled() {
            assertEquals(0, enabled)
            assertEquals(0, dismissed)
        }
    }

    @Test fun existingProfileEnablesOnceWithoutDialogEvenDuringSuspendedLookup() = runBlocking {
        val f = Fixture(this)
        val version = CompletableDeferred<String>()
        f.version = { version.await() }
        val states = mutableListOf<EnableState>()
        val observer = launch(Dispatchers.Unconfined) { f.coordinator.state.toList(states) }
        try {
            f.coordinator.enable()
            f.coordinator.enable(true)
            assertEquals(1, f.lookups)
            assertEquals(EnableState.Idle, f.state)
            f.assertDisabled()
            version.complete("v1")
            assertEquals(listOf(EnableState.Idle), states)
            assertEquals(0, f.checks)
            assertTrue(f.installs.isEmpty())
            assertEquals(1, f.enabled)
            assertEquals(1, f.dismissed)
        } finally {
            observer.cancel()
        }
    }

    @Test fun missingProfileRequiresConfirmationAndCancelKeepsRecommendation() = runBlocking {
        val f = Fixture(this)
        f.coordinator.enable()
        assertEquals(EnableState.Confirm, f.state)
        f.coordinator.cancel()
        assertEquals(EnableState.Idle, f.state)
        assertEquals(0, f.checks)
        assertTrue(f.installs.isEmpty())
        f.assertDisabled()
    }

    @Test fun cancellingDuringConfirmationLookupDiscardsALateLocalResult() = runBlocking {
        val f = Fixture(this)
        f.coordinator.enable()
        val version = CompletableDeferred<String>()
        f.version = { withContext(NonCancellable) { version.await() } }
        f.coordinator.enable(true)
        assertEquals(EnableState.Confirm, f.state)
        f.coordinator.cancel()
        version.complete("v2")
        assertEquals(EnableState.Idle, f.state)
        f.assertDisabled()
        assertEquals(0, f.checks)
    }

    @Test fun lateCancelledLookupCannotDismissANewerDownload() = runBlocking {
        val f = Fixture(this)
        val lookup = CompletableDeferred<String>()
        val download = CompletableDeferred<Unit>()
        f.version = { withContext(NonCancellable) { lookup.await() } }
        f.coordinator.enable()
        f.coordinator.cancel()
        f.version = { null }
        f.check = { download.await(); SenderProfileUpdateAvailability.NoUpdate("unpublished") }
        f.coordinator.enable(true)
        lookup.complete("v1")
        assertEquals(EnableState.Busy("checking"), f.state)
        download.complete(Unit)
        assertEquals(EnableState.Error("unpublished"), f.state)
        f.assertDisabled()
    }

    @Test fun profileInstalledWhileConfirmingSkipsDownload() = runBlocking {
        val f = Fixture(this)
        f.coordinator.enable()
        assertEquals(EnableState.Confirm, f.state)
        f.version = { "v2" }
        f.coordinator.enable(true)
        assertEquals(EnableState.Idle, f.state)
        assertEquals(0, f.checks)
        assertTrue(f.installs.isEmpty())
        assertEquals(1, f.enabled)
        assertEquals(1, f.dismissed)
    }

    @Test fun noContentAndNetworkFailureShowErrorsThatCanBeDismissed() = runBlocking {
        val f = Fixture(this)
        f.check = { SenderProfileUpdateAvailability.NoUpdate("unpublished") }
        f.coordinator.enable(true)
        assertEquals(EnableState.Error("unpublished"), f.state)
        f.assertDisabled()
        f.coordinator.cancel()
        assertEquals(EnableState.Idle, f.state)
        f.check = { error("offline") }
        f.coordinator.enable(true)
        assertEquals(EnableState.Error("failed"), f.state)
        assertEquals(2, f.checks)
        assertTrue(f.installs.isEmpty())
        f.assertDisabled()
        f.coordinator.cancel()
        assertEquals(EnableState.Idle, f.state)
    }

    @Test fun failedVerificationAfterProgressNeverEnablesOrDismisses() = runBlocking {
        val f = Fixture(this)
        val finish = CompletableDeferred<Unit>()
        f.install = { report ->
            report("verifying", 0.75f)
            finish.await()
            SenderProfileInstallResult.Failure("invalid")
        }
        f.coordinator.enable(true)
        assertEquals(EnableState.Busy("verifying", 0.75f), f.state)
        f.assertDisabled()
        finish.complete(Unit)
        assertEquals(EnableState.Error("invalid"), f.state)
        f.assertDisabled()
    }

    @Test fun busyCheckAndInstallIgnoreRepeatAndCancelThenCommitOnce() = runBlocking {
        val f = Fixture(this)
        val check = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val available = f.check
        f.check = { check.await(); available() }
        f.install = { report ->
            report("downloading", 0.5f)
            finish.await()
            SenderProfileInstallResult.Success("v2")
        }
        f.coordinator.enable()
        f.coordinator.enable(true)
        f.coordinator.cancel()
        f.coordinator.enable(true)
        assertEquals(EnableState.Busy("checking"), f.state)
        f.assertDisabled()
        check.complete(Unit)
        f.coordinator.enable()
        f.coordinator.cancel()
        assertEquals(EnableState.Busy("downloading", 0.5f), f.state)
        f.assertDisabled()
        finish.complete(Unit)
        assertEquals(EnableState.Idle, f.state)
        assertEquals(2, f.lookups)
        assertEquals(1, f.checks)
        assertEquals(listOf(f.manifest), f.installs)
        assertEquals(1, f.dismissed)
        assertEquals(1, f.enabled)
    }
}
