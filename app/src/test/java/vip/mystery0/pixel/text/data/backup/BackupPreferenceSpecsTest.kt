package vip.mystery0.pixel.text.data.backup

import org.junit.Assert.*
import org.junit.Test

class BackupPreferenceSpecsTest {
    private val fold = "service_messages_fold_enabled"
    private val collapsed = "service_messages_collapsed_to_menu"
    private val keys = setOf(fold, collapsed)
    private fun export(values: Map<String, Any> = emptyMap()) =
        exportPortablePreferences(values) { "Action" }

    private fun validate(entries: List<PortablePreference>) {
        validatePortablePreferences(
            entries.map { mapOf("key" to it.key, "type" to it.type, "value" to it.value) },
            entries,
        )
    }

    @Test fun exportUsesBooleanDefaultsAndNeverExportsPromptHistory() {
        val defaults = export(mapOf("home_visits" to 5, "first_shown_at" to 3L, "dismissed" to true))
        assertEquals(keys, defaults.filter { it.key in keys }.map { it.key }.toSet())
        for (key in keys) assertEquals(PortablePreference(key, "boolean", "false"), defaults.single { it.key == key })
        assertFalse(defaults.any { it.key in setOf("home_visits", "first_shown_at", "dismissed") })
        validate(defaults)
    }

    @Test fun independentValuesSurviveExportAndValidation() {
        for (enabled in listOf(false, true)) {
            val entries = export(mapOf(fold to enabled, collapsed to !enabled))
            assertEquals(enabled.toString(), entries.single { it.key == fold }.value)
            assertEquals((!enabled).toString(), entries.single { it.key == collapsed }.value)
            validate(entries)
        }
    }

    @Test fun oldBackupMayOmitBothSettingsButStillRequiresExistingKeys() {
        val old = export().filterNot { it.key in keys }
        validate(old)
        val failure = assertThrows(BackupFailure::class.java) {
            validate(old.filterNot { it.key == "smart_card_enabled" })
        }
        assertEquals(BackupFailureReason.SETTINGS_INVALID, failure.reason)
    }

    @Test fun localPromptHistoryCannotBeInjectedIntoPortableSettings() {
        val failure = assertThrows(BackupFailure::class.java) {
            validate(export() + PortablePreference("home_visits", "int", "2"))
        }
        assertEquals(BackupFailureReason.SETTINGS_INVALID, failure.reason)
    }

    @Test fun malformedTypeValueAndDuplicateKeyAreRejected() {
        val good = export()
        for (key in keys) {
            val item = good.single { it.key == key }
            for (bad in listOf(good - item + item.copy(type = "string"),
                good - item + item.copy(value = "1"), good + item)) {
                val failure = assertThrows(BackupFailure::class.java) { validate(bad) }
                assertEquals(BackupFailureReason.SETTINGS_INVALID, failure.reason)
            }
        }
    }
}
