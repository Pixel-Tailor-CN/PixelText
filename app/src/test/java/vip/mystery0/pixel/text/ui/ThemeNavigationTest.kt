package vip.mystery0.pixel.text.ui

import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import vip.mystery0.pixel.text.domain.theme.BUILTIN_THEME_ID
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.ThemeEditorSection
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryLoadFailure
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryLoadState
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorLaunchSpec

class ThemeNavigationTest {
    @Test
    fun editKeepsExactIdAndSectionAndDoesNotBecomeTemplateCreation() {
        val id = "安装/ +?&=#%2F"
        for (section in ThemeEditorSection.entries) {
            val edit = ThemeEditorLaunchSpec.EditInstalled(id, section)
            assertEquals(edit, roundTrip(edit))
        }
        val copy = ThemeEditorLaunchSpec.CreateFromExisting(id)
        assertEquals(copy, roundTrip(copy))
        val builtin = ThemeEditorLaunchSpec.EditInstalled(BUILTIN_THEME_ID, ThemeEditorSection.DETAIL)
        assertEquals(builtin, roundTrip(builtin))
    }

    @Test
    fun optionalSeedPreservesZeroAndSignedArgb() {
        for (seed in listOf(null, 0, 0xff3377bb.toInt(), Int.MIN_VALUE, Int.MAX_VALUE)) {
            val spec = ThemeEditorLaunchSpec.CreateFromColor(seed)
            assertEquals(spec, roundTrip(spec))
        }
    }

    @Test
    fun imageRouteAlwaysStartsWithAnEmptyPickerSession() {
        val empty = ThemeEditorLaunchSpec.CreateFromImage()
        val supplied = ThemeEditorLaunchSpec.CreateFromImage("content://example.invalid/private")
        assertEquals(themeEditorRoute(empty), themeEditorRoute(supplied))
        assertFalse(themeEditorRoute(supplied).contains("private"))
        assertEquals(empty, roundTrip(supplied))
    }

    @Test
    fun missingOrInvalidArgumentsNeverOpenAnotherTheme() {
        assertNull(themeEditorLaunchSpec("edit", null, "detail", null))
        assertNull(themeEditorLaunchSpec("existing", "", null, null))
        assertNull(themeEditorLaunchSpec("edit", "%%", "detail", null))
        assertNull(themeEditorLaunchSpec("color", null, null, "2147483648"))
        assertNull(themeEditorLaunchSpec("unknown", null, null, null))
        val id = URI(themeEditorRoute(ThemeEditorLaunchSpec.EditInstalled("one")))
            .query.split('&').single { it.startsWith("id=") }.substringAfter('=')
        assertNull(themeEditorLaunchSpec("edit", id, "other", null))
        assertEquals(ThemeEditorLaunchSpec.EditInstalled("one"), themeEditorLaunchSpec("edit", id, null, null))
    }

    @Test
    fun legacyRouteWaitsForReadyAndPinsTheFirstActiveInstallation() {
        val loading = ThemeLibraryLoadState.Loading
        val failed = ThemeLibraryLoadState.Failed(ThemeLibraryLoadFailure.IO)
        assertNull(legacyDetailLaunchSpec(null, loading))
        assertNull(legacyDetailLaunchSpec(null, failed))
        val library = ThemeLibrary(
            activeThemeId = "one",
            installedThemes = listOf(InstalledTheme.builtin(), InstalledTheme("one", "本地别名")),
        )
        val initial = legacyDetailLaunchSpec(null, ThemeLibraryLoadState.Ready(library))
        assertEquals(ThemeEditorLaunchSpec.EditInstalled("one", ThemeEditorSection.DETAIL), initial)
        val switched = ThemeLibraryLoadState.Ready(library.withActiveTheme(BUILTIN_THEME_ID))
        val bound = requireNotNull(initial).themeId
        assertEquals(initial, legacyDetailLaunchSpec(bound, switched))
        assertEquals(initial, legacyDetailLaunchSpec(bound, failed))
        assertEquals(ThemeEditorLaunchSpec.EditInstalled(BUILTIN_THEME_ID, ThemeEditorSection.DETAIL),
            legacyDetailLaunchSpec(null, switched))
    }

    private fun roundTrip(spec: ThemeEditorLaunchSpec): ThemeEditorLaunchSpec? {
        val route = URI(themeEditorRoute(spec))
        assertEquals("themes/editor", route.path.substringBeforeLast('/'))
        val args = route.rawQuery?.split('&').orEmpty().associate {
            it.substringBefore('=') to it.substringAfter('=')
        }
        return themeEditorLaunchSpec(route.path.substringAfterLast('/'), args["id"], args["section"], args["seed"])
    }
}
