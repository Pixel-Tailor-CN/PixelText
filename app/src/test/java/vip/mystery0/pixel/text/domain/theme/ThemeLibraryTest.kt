package vip.mystery0.pixel.text.domain.theme

import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeLibraryTest {

    @Test
    fun restoreOriginalAfterExplicitNone() {
        val author = installedTheme(
            id = "theme_a",
            revision = 2L,
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(image("bg_global_l")),
                    dark = ThemeBackground.none(),
                ),
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(image("bg_author_a")),
                        dark = ThemeBackground.image(image("bg_author_dark")),
                    ),
                ),
            ),
        )
        val library = libraryWith(author).withThemeOverrides(
            themeId = "theme_a",
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.none(),
                    ),
                    dark = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.image(image("bg_user_b")),
                    ),
                ),
            ),
        )

        val current = library.findTheme("theme_a")!!
        val overridden = current.effectiveVisuals()
        assertEquals(
            ThemeBackground.none(),
            overridden.detail.backgrounds.effectiveBackground(ThemeMode.LIGHT),
        )
        assertEquals(
            ThemeBackground.image(image("bg_user_b")),
            overridden.detail.backgrounds.effectiveBackground(ThemeMode.DARK),
        )
        assertTrue(current.hasVisualOverrides)
        assertEquals(3L, current.revision)
        assertEquals(
            setOf(
                image("bg_global_l"),
                image("bg_author_a"),
                image("bg_author_dark"),
                image("bg_user_b"),
            ),
            library.referencedAssets(),
        )
        assertEquals(
            ThemeBackground.image(image("bg_author_a")),
            current.original.detail.backgrounds.light,
        )

        val restored = library.restoreDetailAppearance("theme_a", ThemeMode.LIGHT)
        val restoredTheme = restored.findTheme("theme_a")!!
        val restoredVisuals = restoredTheme.effectiveVisuals()
        assertEquals(
            ThemeBackground.image(image("bg_author_a")),
            restoredVisuals.detail.backgrounds.effectiveBackground(ThemeMode.LIGHT),
        )
        assertEquals(
            ThemeBackground.image(image("bg_user_b")),
            restoredVisuals.detail.backgrounds.effectiveBackground(ThemeMode.DARK),
        )
        assertTrue(restoredTheme.hasVisualOverrides)
        assertEquals(4L, restoredTheme.revision)
        assertEquals(
            ThemeBackground.image(image("bg_author_a")),
            restoredTheme.original.detail.backgrounds.light,
        )
        assertEquals(
            ThemeBackground.image(image("bg_author_dark")),
            restoredTheme.original.detail.backgrounds.dark,
        )
        assertEquals(
            setOf(
                image("bg_global_l"),
                image("bg_author_a"),
                image("bg_author_dark"),
                image("bg_user_b"),
            ),
            restored.referencedAssets(),
        )
    }

    @Test
    fun backgroundExplicitNoneBlocksGlobalButExplicitInheritUsesGlobal() {
        val inheritedTheme = installedTheme(
            id = "theme_a",
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(image("bg_global_l")),
                    dark = ThemeBackground.none(),
                ),
            ),
        )
        val inheritedLibrary = libraryWith(inheritedTheme)
        val inheritedVisuals = inheritedLibrary.findTheme("theme_a")!!.effectiveVisuals()
        assertEquals(
            ThemeBackground.inherit(),
            inheritedVisuals.detail.backgrounds.effectiveBackground(ThemeMode.LIGHT),
        )
        assertEquals(
            ThemeBackground.image(image("bg_global_l")),
            inheritedVisuals.globalBackground.effectiveBackground(ThemeMode.LIGHT),
        )

        val blocked = inheritedLibrary.withThemeOverrides(
            themeId = "theme_a",
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.none(),
                    ),
                ),
            ),
        )
        assertEquals(
            ThemeBackground.none(),
            blocked.findTheme("theme_a")!!.effectiveVisuals()
                .detail.backgrounds.effectiveBackground(ThemeMode.LIGHT),
        )
        assertEquals(
            setOf(image("bg_global_l")),
            blocked.referencedAssets(),
        )

        val authorImageTheme = installedTheme(
            id = "theme_b",
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(image("bg_global_l")),
                    dark = ThemeBackground.none(),
                ),
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(image("bg_detail_author")),
                        dark = ThemeBackground.none(),
                    ),
                ),
            ),
        )
        val explicitInherit = libraryWith(authorImageTheme).withThemeOverrides(
            themeId = "theme_b",
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.inherit(),
                    ),
                ),
            ),
        )
        val explicitTheme = explicitInherit.findTheme("theme_b")!!
        assertEquals(
            ThemeBackground.inherit(),
            explicitTheme.effectiveVisuals().detail.backgrounds
                .effectiveBackground(ThemeMode.LIGHT),
        )
        assertTrue(explicitTheme.hasVisualOverrides)
        assertEquals(
            setOf(image("bg_global_l"), image("bg_detail_author")),
            explicitInherit.referencedAssets(),
        )

        val restored = explicitInherit.restoreDetailAppearance("theme_b", ThemeMode.LIGHT)
        val restoredTheme = restored.findTheme("theme_b")!!
        assertEquals(
            ThemeBackground.image(image("bg_detail_author")),
            restoredTheme.effectiveVisuals().detail.backgrounds
                .effectiveBackground(ThemeMode.LIGHT),
        )
        assertFalse(restoredTheme.hasVisualOverrides)
        assertEquals(
            setOf(image("bg_global_l"), image("bg_detail_author")),
            restored.referencedAssets(),
        )
    }

    @Test
    fun globalBackgroundOverrideDistinguishesNoneInheritAndImage() {
        val author = installedTheme(
            id = "theme_a",
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(image("bg_gl_orig")),
                    dark = ThemeBackground.image(image("bg_gd_orig")),
                ),
            ),
        )
        val library = libraryWith(author)

        val noneAndInherit = library.withThemeOverrides(
            themeId = "theme_a",
            overrides = ThemeOverrides(
                globalBackground = ThemeBackgroundOverrides(
                    light = ThemeBackground.none(),
                    dark = ThemeBackground.inherit(),
                ),
            ),
        )
        val noneVisuals = noneAndInherit.findTheme("theme_a")!!.effectiveVisuals()
        assertEquals(
            ThemeBackground.none(),
            noneVisuals.globalBackground.effectiveBackground(ThemeMode.LIGHT),
        )
        assertEquals(
            ThemeBackground.inherit(),
            noneVisuals.globalBackground.effectiveBackground(ThemeMode.DARK),
        )
        assertTrue(noneAndInherit.findTheme("theme_a")!!.hasVisualOverrides)
        assertEquals(
            setOf(image("bg_gl_orig"), image("bg_gd_orig")),
            noneAndInherit.referencedAssets(),
        )

        val custom = noneAndInherit.withThemeOverrides(
            themeId = "theme_a",
            overrides = ThemeOverrides(
                globalBackground = ThemeBackgroundOverrides(
                    light = ThemeBackground.image(image("bg_gl_user")),
                    dark = ThemeBackground.inherit(),
                ),
            ),
        )
        val customVisuals = custom.findTheme("theme_a")!!.effectiveVisuals()
        assertEquals(
            ThemeBackground.image(image("bg_gl_user")),
            customVisuals.globalBackground.effectiveBackground(ThemeMode.LIGHT),
        )
        assertEquals(
            ThemeBackground.inherit(),
            customVisuals.globalBackground.effectiveBackground(ThemeMode.DARK),
        )
        assertEquals(
            setOf(
                image("bg_gl_orig"),
                image("bg_gd_orig"),
                image("bg_gl_user"),
            ),
            custom.referencedAssets(),
        )
    }

    @Test
    fun colorOverrideThreeStatesUnchangedFollowGlobalAndCustomValue() {
        val author = installedTheme(
            id = "theme_a",
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    light = ConversationDetailColors(
                        sentBubbleColor = customColor("#FF112233"),
                        receivedTextColor = materialColor(MaterialColorRole.PRIMARY),
                    ),
                ),
            ),
        )
        val library = libraryWith(author).withThemeOverrides(
            themeId = "theme_a",
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        sentBubbleColor = ThemeColorSelection.inherit(),
                        inputBackgroundColor = ThemeColorSelection.custom(
                            customColor("#FF445566"),
                        ),
                    ),
                ),
            ),
        )

        val theme = library.findTheme("theme_a")!!
        val effective = theme.effectiveVisuals()
        assertNull(effective.detail.light.sentBubbleColor)
        assertEquals(
            materialColor(MaterialColorRole.PRIMARY),
            effective.detail.light.receivedTextColor,
        )
        assertEquals(
            customColor("#FF445566"),
            effective.detail.light.inputBackgroundColor,
        )
        assertTrue(theme.hasVisualOverrides)
        assertEquals(
            customColor("#FF112233"),
            theme.original.detail.light.sentBubbleColor,
        )

        val restoredSent = library.withThemeOverrides(
            themeId = "theme_a",
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        inputBackgroundColor = ThemeColorSelection.custom(
                            customColor("#FF445566"),
                        ),
                    ),
                ),
            ),
        ).findTheme("theme_a")!!
        val restoredSentVisuals = restoredSent.effectiveVisuals()
        assertEquals(
            customColor("#FF112233"),
            restoredSentVisuals.detail.light.sentBubbleColor,
        )
        assertTrue(restoredSent.hasVisualOverrides)

        val restoredAll = library.withThemeOverrides(
            themeId = "theme_a",
            overrides = ThemeOverrides(),
        ).findTheme("theme_a")!!
        val restoredAllVisuals = restoredAll.effectiveVisuals()
        assertNull(restoredAllVisuals.detail.light.inputBackgroundColor)
        assertEquals(
            customColor("#FF112233"),
            restoredAllVisuals.detail.light.sentBubbleColor,
        )
        assertFalse(restoredAll.hasVisualOverrides)
    }

    @Test
    fun crossModeSharedBackgroundPreservesHiddenModeAssetAndRespectsOverride() {
        val independent = installedTheme(
            id = "theme_a",
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(image("bg_l")),
                        dark = ThemeBackground.image(image("bg_d")),
                    ),
                ),
            ),
        )
        val sharedByUser = libraryWith(independent).withThemeOverrides(
            themeId = "theme_a",
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    backgroundSharing = sharing(useSame = true, ThemeMode.LIGHT),
                ),
            ),
        )
        val sharedVisuals = sharedByUser.findTheme("theme_a")!!.effectiveVisuals()
        assertEquals(
            ThemeBackground.image(image("bg_l")),
            sharedVisuals.detail.backgrounds.effectiveBackground(ThemeMode.LIGHT),
        )
        assertEquals(
            ThemeBackground.image(image("bg_l")),
            sharedVisuals.detail.backgrounds.effectiveBackground(ThemeMode.DARK),
        )
        assertEquals(
            setOf(image("bg_l"), image("bg_d")),
            sharedByUser.referencedAssets(),
        )

        val unshared = sharedByUser.withThemeOverrides("theme_a", ThemeOverrides())
        assertEquals(
            ThemeBackground.image(image("bg_d")),
            unshared.findTheme("theme_a")!!.effectiveVisuals()
                .detail.backgrounds.effectiveBackground(ThemeMode.DARK),
        )

        val sharedByAuthor = installedTheme(
            id = "theme_b",
            displayName = "山茶-我的",
            originalDisplayName = "山茶",
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(image("bg_author_l")),
                        dark = ThemeBackground.image(image("bg_author_dark")),
                        useSameBackgroundImage = true,
                        sharedBackgroundImageMode = ThemeMode.LIGHT,
                    ),
                ),
            ),
        )
        val custom = libraryWith(sharedByAuthor).withThemeOverrides(
            themeId = "theme_b",
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    backgroundSharing = sharing(useSame = false, ThemeMode.LIGHT),
                    dark = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.image(image("bg_user_d")),
                    ),
                ),
            ),
        )
        val customVisuals = custom.findTheme("theme_b")!!.effectiveVisuals()
        assertEquals(
            ThemeBackground.image(image("bg_author_l")),
            customVisuals.detail.backgrounds.effectiveBackground(ThemeMode.LIGHT),
        )
        assertEquals(
            ThemeBackground.image(image("bg_user_d")),
            customVisuals.detail.backgrounds.effectiveBackground(ThemeMode.DARK),
        )
        assertEquals(
            setOf(
                image("bg_author_l"),
                image("bg_author_dark"),
                image("bg_user_d"),
            ),
            custom.referencedAssets(),
        )

        val restored = custom.restoreOriginal("theme_b")
        val restoredTheme = restored.findTheme("theme_b")!!
        assertEquals(
            ThemeBackground.image(image("bg_author_l")),
            restoredTheme.effectiveVisuals().detail.backgrounds
                .effectiveBackground(ThemeMode.LIGHT),
        )
        assertEquals(
            ThemeBackground.image(image("bg_author_l")),
            restoredTheme.effectiveVisuals().detail.backgrounds
                .effectiveBackground(ThemeMode.DARK),
        )
        assertEquals(
            setOf(image("bg_author_l"), image("bg_author_dark")),
            restored.referencedAssets(),
        )
        assertEquals("山茶-我的", restoredTheme.displayName)
        assertEquals("山茶", restoredTheme.originalDisplayName)
    }

    @Test
    fun scopedResetByPageModeAndFullRestorePreserveAliasAndReadingPrefs() {
        val author = installedTheme(
            id = "theme_a",
            displayName = "山茶-我的",
            originalDisplayName = "山茶",
            revision = 4L,
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    light = ConversationDetailColors(
                        sentBubbleColor = customColor("#FF112233"),
                    ),
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(image("bg_author_l")),
                        dark = ThemeBackground.image(image("bg_author_dark")),
                    ),
                ),
            ),
        )
        val sibling = installedTheme(
            id = "theme_b",
            revision = 1L,
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    light = ConversationDetailColors(
                        sentBubbleColor = customColor("#FF778899"),
                    ),
                ),
            ),
        )
        val library = ThemeLibrary(
            activeThemeId = "theme_a",
            readingPreferences = ReadingPreferences(
                showSimInfo = false,
                inputPlaceholder = "写点什么",
                textScale = 1.35f,
            ),
            installedThemes = listOf(InstalledTheme.builtin(), author, sibling),
        ).withThemeOverrides(
            themeId = "theme_a",
            overrides = ThemeOverrides(
                globalBackground = ThemeBackgroundOverrides(
                    light = ThemeBackground.image(image("bg_global_user")),
                ),
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        sentBubbleColor = ThemeColorSelection.inherit(),
                        background = ThemeBackground.image(image("bg_light_user")),
                    ),
                    dark = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.none(),
                    ),
                ),
            ),
        )
        val siblingBefore = library.findTheme("theme_b")

        val lightRestored = library.restoreDetailAppearance("theme_a", ThemeMode.LIGHT)
        val afterLight = lightRestored.findTheme("theme_a")!!
        assertEquals(
            customColor("#FF112233"),
            afterLight.effectiveVisuals().detail.light.sentBubbleColor,
        )
        assertEquals(
            ThemeBackground.image(image("bg_author_l")),
            afterLight.effectiveVisuals().detail.backgrounds
                .effectiveBackground(ThemeMode.LIGHT),
        )
        assertEquals(
            ThemeBackground.none(),
            afterLight.overrides.detail.dark.background,
        )
        assertEquals(
            ThemeBackground.image(image("bg_global_user")),
            afterLight.overrides.globalBackground.light,
        )
        assertEquals("山茶-我的", afterLight.displayName)
        assertEquals("山茶", afterLight.originalDisplayName)
        assertEquals(6L, afterLight.revision)
        assertEquals(library.readingPreferences, lightRestored.readingPreferences)
        assertEquals(siblingBefore, lightRestored.findTheme("theme_b"))

        val fullyRestored = lightRestored.restoreOriginal("theme_a")
        val afterFull = fullyRestored.findTheme("theme_a")!!
        assertFalse(afterFull.hasVisualOverrides)
        assertEquals("山茶-我的", afterFull.displayName)
        assertEquals("山茶", afterFull.originalDisplayName)
        assertEquals(7L, afterFull.revision)
        assertEquals(library.readingPreferences, fullyRestored.readingPreferences)
        assertEquals(siblingBefore, fullyRestored.findTheme("theme_b"))
        assertEquals(
            customColor("#FF112233"),
            afterFull.effectiveVisuals().detail.light.sentBubbleColor,
        )
    }

    @Test
    fun switchKeepsOverridesAndIgnoresSameActiveTheme() {
        val overrides = ThemeOverrides(
            detail = ConversationDetailOverrides(
                dark = ConversationDetailAppearanceOverrides(
                    background = ThemeBackground.none(),
                ),
            ),
        )
        val themeA = installedTheme(
            id = "theme_a",
            displayName = "山茶-我的",
            originalDisplayName = "山茶",
            revision = 3L,
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        dark = ThemeBackground.image(image("night")),
                    ),
                ),
            ),
            overrides = overrides,
        )
        val themeB = installedTheme(id = "theme_b", revision = 1L)
        val library = ThemeLibrary(
            activeThemeId = "theme_a",
            appearanceMode = ThemeModePreference.DARK,
            readingPreferences = ReadingPreferences(textScale = 1.25f),
            installedThemes = listOf(InstalledTheme.builtin(), themeA, themeB),
        )
        val themeABefore = library.findTheme("theme_a")

        val switched = library.withActiveTheme("theme_b")
        assertEquals("theme_b", switched.activeThemeId)
        assertEquals(themeA, switched.findTheme("theme_a"))
        assertEquals(ThemeModePreference.DARK, switched.appearanceMode)
        assertEquals(1.25f, switched.readingPreferences.textScale)
        assertEquals(
            listOf(BUILTIN_THEME_ID, "theme_a", "theme_b"),
            switched.installedThemes.map { it.id },
        )
        assertEquals(switched, switched.withActiveTheme("theme_b"))

        val back = switched.withActiveTheme("theme_a")
        assertEquals("theme_a", back.activeThemeId)
        assertEquals(themeABefore, back.findTheme("theme_a"))
        assertEquals(overrides, back.findTheme("theme_a")!!.overrides)
        assertEquals(3L, back.findTheme("theme_a")!!.revision)
        assertEquals(back, back.withActiveTheme("unknown_id"))
        assertEquals("theme_a", back.withActiveTheme("unknown_id").activeThemeId)
    }

    @Test
    fun deleteActiveFallsBackToBuiltinAndPreservesSharedAssets() {
        val active = installedTheme(
            id = "theme_a",
            installedAt = 200L,
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(image("bg_only_a")),
                    dark = ThemeBackground.none(),
                ),
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(image("bg_shared")),
                        dark = ThemeBackground.none(),
                    ),
                ),
            ),
        )
        val other = installedTheme(
            id = "theme_b",
            installedAt = 100L,
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(image("bg_shared")),
                    dark = ThemeBackground.none(),
                ),
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.none(),
                        dark = ThemeBackground.image(image("bg_only_b")),
                    ),
                ),
            ),
        )
        val library = ThemeLibrary(
            activeThemeId = "theme_a",
            readingPreferences = ReadingPreferences(textScale = 1.5f),
            installedThemes = listOf(InstalledTheme.builtin(), active, other),
        )

        val deletedActive = library.deleteTheme("theme_a")
        assertEquals(BUILTIN_THEME_ID, deletedActive.activeThemeId)
        assertEquals(BUILTIN_THEME_ID, deletedActive.activeTheme().id)
        assertNull(deletedActive.findTheme("theme_a"))
        assertEquals(other, deletedActive.findTheme("theme_b"))
        assertEquals(library.readingPreferences, deletedActive.readingPreferences)
        assertEquals(
            setOf(image("bg_shared"), image("bg_only_b")),
            deletedActive.referencedAssets(),
        )

        val deletedInactive = library.deleteTheme("theme_b")
        assertEquals("theme_a", deletedInactive.activeThemeId)
        assertEquals(active, deletedInactive.findTheme("theme_a"))
        assertEquals(
            setOf(image("bg_only_a"), image("bg_shared")),
            deletedInactive.referencedAssets(),
        )
    }

    @Test
    fun builtinThemeCannotBeDeletedRenamedOrDirectlyMutatedAndStaysFirst() {
        val oldTheme = installedTheme(id = "theme_old", installedAt = 1000L)
        val newTheme = installedTheme(id = "theme_new", installedAt = 2000L)
        val library = ThemeLibrary(
            installedThemes = listOf(oldTheme, InstalledTheme.builtin(), newTheme),
        ).normalized()

        assertEquals(
            listOf(BUILTIN_THEME_ID, "theme_new", "theme_old"),
            library.installedThemes.map { it.id },
        )
        assertEquals(library, library.deleteTheme(BUILTIN_THEME_ID))
        assertEquals(library, library.renameTheme(BUILTIN_THEME_ID, "改名内置"))
        assertEquals(
            library,
            library.withThemeOverrides(
                themeId = BUILTIN_THEME_ID,
                overrides = ThemeOverrides(
                    globalBackground = ThemeBackgroundOverrides(
                        light = ThemeBackground.none(),
                    ),
                ),
            ),
        )
        val builtin = library.findTheme(BUILTIN_THEME_ID)!!
        assertEquals(BUILTIN_THEME_DISPLAY_NAME, builtin.displayName)
        assertEquals(BUILTIN_THEME_DISPLAY_NAME, builtin.originalDisplayName)
        assertEquals(ThemeSource.BUILTIN, builtin.source)
        assertFalse(builtin.hasVisualOverrides)
    }

    @Test
    fun renameChangesOnlyLocalAliasAndSurvivesFullRestore() {
        val overrides = ThemeOverrides(
            detail = ConversationDetailOverrides(
                light = ConversationDetailAppearanceOverrides(
                    background = ThemeBackground.none(),
                ),
            ),
        )
        val theme = installedTheme(
            id = "theme_a",
            displayName = "本地旧名",
            originalDisplayName = "公开原名",
            revision = 3L,
            overrides = overrides,
        )
        val library = libraryWith(theme)

        val renamed = library.renameTheme("theme_a", "本地新名")
        val renamedTheme = renamed.findTheme("theme_a")!!
        assertEquals("本地新名", renamedTheme.displayName)
        assertEquals("公开原名", renamedTheme.originalDisplayName)
        assertEquals(overrides, renamedTheme.overrides)
        assertEquals(3L, renamedTheme.revision)

        val restored = renamed.restoreOriginal("theme_a").findTheme("theme_a")!!
        assertEquals("本地新名", restored.displayName)
        assertEquals("公开原名", restored.originalDisplayName)
        assertFalse(restored.hasVisualOverrides)
        assertEquals(4L, restored.revision)
    }

    @Test
    fun duplicateThemeFlattensEffectiveVisualsIntoIndependentCleanOriginal() {
        val source = installedTheme(
            id = "theme_a",
            displayName = "改名A",
            originalDisplayName = "山茶",
            installedAt = 100L,
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    light = ConversationDetailColors(
                        sentBubbleColor = customColor("#FF111111"),
                    ),
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(image("bg_author")),
                        dark = ThemeBackground.none(),
                    ),
                ),
            ),
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        sentBubbleColor = ThemeColorSelection.inherit(),
                        background = ThemeBackground.image(image("bg_user")),
                    ),
                ),
            ),
        )
        val library = libraryWith(source)

        val duplicated = library.duplicateTheme(
            themeId = "theme_a",
            newThemeId = "theme_copy",
            installedAt = 5000L,
            displayName = "改名A 副本",
        )
        val copied = duplicated.findTheme("theme_copy")!!
        assertEquals("改名A 副本", copied.displayName)
        assertEquals("改名A 副本", copied.originalDisplayName)
        assertEquals(5000L, copied.installedAt)
        assertEquals(0L, copied.revision)
        assertEquals(ThemeSource.COPIED, copied.source)
        assertFalse(copied.hasVisualOverrides)
        assertEquals(
            ThemeBackground.image(image("bg_user")),
            copied.original.detail.backgrounds.light,
        )
        assertNull(copied.original.detail.light.sentBubbleColor)
        assertEquals(source, duplicated.findTheme("theme_a"))
        assertEquals(BUILTIN_THEME_ID, duplicated.activeThemeId)
        assertEquals(
            listOf(BUILTIN_THEME_ID, "theme_copy", "theme_a"),
            duplicated.installedThemes.map { it.id },
        )
        assertEquals(
            setOf(image("bg_author"), image("bg_user")),
            duplicated.referencedAssets(),
        )

        val afterDelete = duplicated.deleteTheme("theme_copy")
        assertEquals(source, afterDelete.findTheme("theme_a"))
        assertEquals(
            setOf(image("bg_author"), image("bg_user")),
            afterDelete.referencedAssets(),
        )
    }

    @Test
    fun referencedAssetsCollectsOriginalOverridesAndHiddenImagesAcrossLibrary() {
        val active = installedTheme(
            id = "theme_a",
            installedAt = 200L,
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(image("bg_gl_orig")),
                    dark = ThemeBackground.image(image("bg_gd_user")),
                ),
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(image("bg_dl_orig")),
                        dark = ThemeBackground.image(image("bg_dd_orig")),
                        useSameBackgroundImage = true,
                        sharedBackgroundImageMode = ThemeMode.LIGHT,
                    ),
                ),
            ),
        )
        val inactive = installedTheme(
            id = "theme_b",
            installedAt = 100L,
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.none(),
                    dark = ThemeBackground.image(image("bg_b_ld_user")),
                ),
            ),
        )
        val library = ThemeLibrary(
            activeThemeId = "theme_a",
            installedThemes = listOf(InstalledTheme.builtin(), active, inactive),
        ).withThemeOverrides(
            themeId = "theme_a",
            overrides = ThemeOverrides(
                globalBackground = ThemeBackgroundOverrides(
                    light = ThemeBackground.none(),
                ),
                detail = ConversationDetailOverrides(
                    dark = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.image(image("bg_dd_user")),
                    ),
                ),
            ),
        )

        assertEquals(
            setOf(
                image("bg_gl_orig"),
                image("bg_gd_user"),
                image("bg_dl_orig"),
                image("bg_dd_orig"),
                image("bg_dd_user"),
                image("bg_b_ld_user"),
            ),
            library.referencedAssets(),
        )
    }

    @Test
    fun mergePreservesConcurrentChanges() {
        val theme = installedTheme(id = "theme_a", revision = 2L)
        val base = ThemeLibrary(
            readingPreferences = ReadingPreferences(
                showSimInfo = false,
                textScale = 1.0f,
            ),
            installedThemes = listOf(InstalledTheme.builtin(), theme),
        )
        val latest = base.withThemeOverrides(
            themeId = "theme_a",
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        receivedTextColor = ThemeColorSelection.custom(
                            customColor("#FF0000CC"),
                        ),
                    ),
                ),
            ),
        ).copy(
            readingPreferences = base.readingPreferences.copy(textScale = 1.45f),
        )
        val draft = ThemeOverrides(
            detail = ConversationDetailOverrides(
                light = ConversationDetailAppearanceOverrides(
                    sentBubbleColor = ThemeColorSelection.custom(
                        customColor("#FFAA0000"),
                    ),
                ),
            ),
        )

        val result = latest.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = ThemeOverrides(),
            draftOverrides = draft,
        )

        assertTrue(result is ThemeOverridesMergeResult.Merged)
        val merged = result as ThemeOverridesMergeResult.Merged
        assertEquals(
            ThemeColorSelection.custom(customColor("#FFAA0000")),
            merged.overrides.detail.light.sentBubbleColor,
        )
        assertEquals(
            ThemeColorSelection.custom(customColor("#FF0000CC")),
            merged.overrides.detail.light.receivedTextColor,
        )
        val mergedTheme = merged.library.findTheme("theme_a")!!
        assertEquals(merged.overrides, mergedTheme.overrides)
        assertEquals(4L, mergedTheme.revision)
        assertEquals("主题 theme_a", mergedTheme.displayName)
        assertEquals(1.45f, merged.library.readingPreferences.textScale)
        assertFalse(merged.library.readingPreferences.showSimInfo)
        assertEquals(BUILTIN_THEME_ID, merged.library.activeThemeId)
    }

    @Test
    fun sameFieldConflictDoesNotOverwrite() {
        val theme = installedTheme(id = "theme_a", revision = 2L)
        val base = ThemeLibrary(installedThemes = listOf(InstalledTheme.builtin(), theme))
        val latest = base.withThemeOverrides(
            themeId = "theme_a",
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        sentBubbleColor = ThemeColorSelection.custom(
                            materialColor(MaterialColorRole.PRIMARY),
                        ),
                    ),
                ),
            ),
        )
        val draft = ThemeOverrides(
            detail = ConversationDetailOverrides(
                light = ConversationDetailAppearanceOverrides(
                    sentBubbleColor = ThemeColorSelection.custom(
                        customColor("#FF010203"),
                    ),
                    receivedTextColor = ThemeColorSelection.custom(
                        customColor("#FF040506"),
                    ),
                ),
            ),
        )

        val colorConflict = latest.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = ThemeOverrides(),
            draftOverrides = draft,
        )
        assertTrue(colorConflict is ThemeOverridesMergeResult.Conflict)
        assertEquals(
            setOf(ThemeOverrideField.DETAIL_LIGHT_SENT_BUBBLE_COLOR),
            (colorConflict as ThemeOverridesMergeResult.Conflict).conflictingFields,
        )
        val untouchedColor = latest.findTheme("theme_a")!!
        assertEquals(
            ThemeColorSelection.custom(materialColor(MaterialColorRole.PRIMARY)),
            untouchedColor.overrides.detail.light.sentBubbleColor,
        )
        assertNull(untouchedColor.overrides.detail.light.receivedTextColor)
        assertEquals(3L, untouchedColor.revision)

        val latestBackground = base.withThemeOverrides(
            themeId = "theme_a",
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.none(),
                    ),
                ),
            ),
        )
        val backgroundConflict = latestBackground.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = ThemeOverrides(),
            draftOverrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.image(image("bg_concurrent")),
                    ),
                ),
            ),
        )
        assertTrue(backgroundConflict is ThemeOverridesMergeResult.Conflict)
        assertEquals(
            setOf(ThemeOverrideField.DETAIL_LIGHT_BACKGROUND),
            (backgroundConflict as ThemeOverridesMergeResult.Conflict).conflictingFields,
        )
        assertEquals(
            ThemeBackground.none(),
            latestBackground.findTheme("theme_a")!!.overrides.detail.light.background,
        )
    }

    @Test
    fun sameValueChangesMergeWithoutConflict() {
        val theme = installedTheme(id = "theme_a", revision = 2L)
        val base = ThemeLibrary(installedThemes = listOf(InstalledTheme.builtin(), theme))
        val sameSelection = ThemeColorSelection.custom(customColor("#FF445566"))
        val latest = base.withThemeOverrides(
            themeId = "theme_a",
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        sentBubbleColor = sameSelection,
                    ),
                ),
            ),
        )
        val draft = ThemeOverrides(
            detail = ConversationDetailOverrides(
                light = ConversationDetailAppearanceOverrides(
                    sentBubbleColor = sameSelection,
                ),
            ),
        )

        val result = latest.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = ThemeOverrides(),
            draftOverrides = draft,
        )

        assertTrue(result is ThemeOverridesMergeResult.Merged)
        val merged = result as ThemeOverridesMergeResult.Merged
        assertEquals(
            sameSelection,
            merged.library.findTheme("theme_a")!!.overrides.detail.light.sentBubbleColor,
        )
    }

    @Test
    fun mergeTargetDeletedOrActiveSwitchedDoesNotResurrectOrRetarget() {
        val theme = installedTheme(id = "theme_a", revision = 2L)
        val base = ThemeLibrary(
            activeThemeId = "theme_a",
            installedThemes = listOf(InstalledTheme.builtin(), theme),
        )
        val deleted = base.deleteTheme("theme_a")

        assertEquals(
            ThemeOverridesMergeResult.ThemeMissing,
            deleted.mergeThemeOverrides(
                themeId = "theme_a",
                baseRevision = 2L,
                baseOverrides = ThemeOverrides(),
                draftOverrides = ThemeOverrides(),
            ),
        )
        assertNull(deleted.findTheme("theme_a"))
        assertEquals(BUILTIN_THEME_ID, deleted.activeThemeId)
        assertEquals(InstalledTheme.builtin(), deleted.findTheme(BUILTIN_THEME_ID))

        val themeB = installedTheme(id = "theme_b", revision = 1L)
        val switched = ThemeLibrary(
            activeThemeId = "theme_a",
            installedThemes = listOf(InstalledTheme.builtin(), theme, themeB),
        ).withThemeOverrides(
            themeId = "theme_a",
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        receivedTextColor = ThemeColorSelection.custom(
                            customColor("#FF0000CC"),
                        ),
                    ),
                ),
            ),
        ).withActiveTheme("theme_b")
        val themeBBefore = switched.findTheme("theme_b")

        val merged = switched.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = ThemeOverrides(),
            draftOverrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        sentBubbleColor = ThemeColorSelection.custom(
                            customColor("#FFAA0000"),
                        ),
                    ),
                ),
            ),
        )

        assertTrue(merged is ThemeOverridesMergeResult.Merged)
        val mergedLibrary = (merged as ThemeOverridesMergeResult.Merged).library
        assertEquals("theme_b", mergedLibrary.activeThemeId)
        assertEquals(themeBBefore, mergedLibrary.findTheme("theme_b"))
        assertEquals(
            ThemeColorSelection.custom(customColor("#FFAA0000")),
            mergedLibrary.findTheme("theme_a")!!.overrides.detail.light.sentBubbleColor,
        )
        assertEquals(
            ThemeColorSelection.custom(customColor("#FF0000CC")),
            mergedLibrary.findTheme("theme_a")!!.overrides.detail.light.receivedTextColor,
        )
    }

    @Test
    fun sharedBackgroundToggleAndModeMergeAsOneGroup() {
        val theme = installedTheme(id = "theme_a", revision = 2L)
        val base = ThemeLibrary(installedThemes = listOf(InstalledTheme.builtin(), theme))
        val latestSharing = base.withThemeOverrides(
            themeId = "theme_a",
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    backgroundSharing = sharing(useSame = true, ThemeMode.DARK),
                ),
            ),
        )
        val draftColor = ThemeOverrides(
            detail = ConversationDetailOverrides(
                light = ConversationDetailAppearanceOverrides(
                    sentBubbleColor = ThemeColorSelection.custom(
                        customColor("#FFAA0000"),
                    ),
                ),
            ),
        )
        val merged = latestSharing.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = ThemeOverrides(),
            draftOverrides = draftColor,
        )
        assertTrue(merged is ThemeOverridesMergeResult.Merged)
        val mergedOverrides = (merged as ThemeOverridesMergeResult.Merged).overrides
        assertEquals(
            sharing(useSame = true, ThemeMode.DARK),
            mergedOverrides.detail.backgroundSharing,
        )
        assertEquals(
            ThemeColorSelection.custom(customColor("#FFAA0000")),
            mergedOverrides.detail.light.sentBubbleColor,
        )

        val latestColor = base.withThemeOverrides(
            themeId = "theme_a",
            overrides = draftColor,
        )
        val draftSharing = ThemeOverrides(
            detail = ConversationDetailOverrides(
                backgroundSharing = sharing(useSame = true, ThemeMode.DARK),
            ),
        )
        val mergedSharing = latestColor.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = ThemeOverrides(),
            draftOverrides = draftSharing,
        )
        assertTrue(mergedSharing is ThemeOverridesMergeResult.Merged)
        val mergedSharingOverrides =
            (mergedSharing as ThemeOverridesMergeResult.Merged).overrides
        assertEquals(
            sharing(useSame = true, ThemeMode.DARK),
            mergedSharingOverrides.detail.backgroundSharing,
        )
        assertEquals(
            ThemeColorSelection.custom(customColor("#FFAA0000")),
            mergedSharingOverrides.detail.light.sentBubbleColor,
        )

        val conflictLatest = base.withThemeOverrides(
            themeId = "theme_a",
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    backgroundSharing = sharing(useSame = true, ThemeMode.DARK),
                ),
            ),
        )
        val conflictDraft = ThemeOverrides(
            detail = ConversationDetailOverrides(
                backgroundSharing = sharing(useSame = true, ThemeMode.LIGHT),
            ),
        )
        val conflict = conflictLatest.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = ThemeOverrides(),
            draftOverrides = conflictDraft,
        )
        assertTrue(conflict is ThemeOverridesMergeResult.Conflict)
        assertEquals(
            setOf(ThemeOverrideField.DETAIL_BACKGROUND_SHARING),
            (conflict as ThemeOverridesMergeResult.Conflict).conflictingFields,
        )
        assertEquals(
            sharing(useSame = true, ThemeMode.DARK),
            conflictLatest.findTheme("theme_a")!!.overrides.detail.backgroundSharing,
        )
    }

    @Test
    fun moshiRoundTripsExplicitBackgroundAndColorStates() {
        val original = ThemeVisuals(
            colorSource = ThemeColorSource(
                kind = ThemeColorSourceKind.FIXED_SEED,
                paletteVersion = 2,
                lightSeedColor = 0xFF336699.toInt(),
                darkSeedColor = 0xFF112233.toInt(),
            ),
            globalBackground = ThemeBackgrounds(
                light = ThemeBackground.image(image("global-light")),
                dark = ThemeBackground.image(image("global-dark")),
                useSameBackgroundImage = true,
                sharedBackgroundImageMode = ThemeMode.DARK,
            ),
            detail = ConversationDetailVisuals(
                light = ConversationDetailColors(
                    receivedTextColor = materialColor(MaterialColorRole.ON_SURFACE),
                    sentBubbleColor = customColor("#FF102030"),
                ),
                dark = ConversationDetailColors(
                    sentTextColor = customColor("#FF203040"),
                ),
                backgrounds = ThemeBackgrounds(
                    light = ThemeBackground.image(image("detail-light")),
                    dark = ThemeBackground.image(image("detail-dark")),
                    useSameBackgroundImage = true,
                    sharedBackgroundImageMode = ThemeMode.LIGHT,
                ),
                tintFromBackgroundImage = true,
            ),
        )
        val overrides = ThemeOverrides(
            globalBackground = ThemeBackgroundOverrides(
                light = ThemeBackground.none(),
                dark = ThemeBackground.inherit(),
                sharing = sharing(useSame = true, ThemeMode.LIGHT),
            ),
            detail = ConversationDetailOverrides(
                light = ConversationDetailAppearanceOverrides(
                    receivedTextColor = ThemeColorSelection.inherit(),
                    sentBubbleColor = ThemeColorSelection.custom(
                        customColor("#FF445566"),
                    ),
                    background = ThemeBackground.image(image("personal-light")),
                ),
                dark = ConversationDetailAppearanceOverrides(
                    sentTextColor = ThemeColorSelection.custom(
                        materialColor(MaterialColorRole.PRIMARY),
                    ),
                    background = ThemeBackground.none(),
                ),
                backgroundSharing = sharing(useSame = false, ThemeMode.LIGHT),
                tintFromBackgroundImage = ThemeToggleOverride.OFF,
            ),
        )
        val theme = InstalledTheme(
            id = "persisted",
            displayName = "我的山茶",
            originalDisplayName = "山茶",
            source = ThemeSource.IMPORTED,
            installedAt = 1234L,
            revision = 7L,
            original = original,
            overrides = overrides,
        )
        val library = ThemeLibrary(
            activeThemeId = "persisted",
            appearanceMode = ThemeModePreference.DARK,
            readingPreferences = ReadingPreferences(
                showSimInfo = false,
                inputPlaceholder = "问候",
                textScale = 1.35f,
            ),
            installedThemes = listOf(InstalledTheme.builtin(), theme),
        )

        val adapter = moshi().adapter(ThemeLibrary::class.java)
        val decoded = adapter.fromJson(adapter.toJson(library))!!

        assertEquals(library, decoded)
        val decodedTheme = decoded.findTheme("persisted")!!
        assertEquals("我的山茶", decodedTheme.displayName)
        assertEquals("山茶", decodedTheme.originalDisplayName)
        assertEquals(original, decodedTheme.original)
        assertEquals(
            ThemeColorSource(
                kind = ThemeColorSourceKind.FIXED_SEED,
                paletteVersion = 2,
                lightSeedColor = 0xFF336699.toInt(),
                darkSeedColor = 0xFF112233.toInt(),
            ),
            decodedTheme.original.colorSource,
        )
        val decodedOverrides = decodedTheme.overrides
        assertEquals(ThemeBackground.none(), decodedOverrides.globalBackground.light)
        assertEquals(ThemeBackground.inherit(), decodedOverrides.globalBackground.dark)
        assertEquals(
            sharing(useSame = true, ThemeMode.LIGHT),
            decodedOverrides.globalBackground.sharing,
        )
        assertEquals(
            ThemeBackground.image(image("personal-light")),
            decodedOverrides.detail.light.background,
        )
        assertEquals(ThemeBackground.none(), decodedOverrides.detail.dark.background)
        assertEquals(
            sharing(useSame = false, ThemeMode.LIGHT),
            decodedOverrides.detail.backgroundSharing,
        )
        assertEquals(
            ThemeToggleOverride.OFF,
            decodedOverrides.detail.tintFromBackgroundImage,
        )
        assertEquals(
            ThemeColorSelection.inherit(),
            decodedOverrides.detail.light.receivedTextColor,
        )
        assertEquals(
            ThemeColorSelection.custom(customColor("#FF445566")),
            decodedOverrides.detail.light.sentBubbleColor,
        )
        assertEquals(
            ThemeColorSelection.custom(materialColor(MaterialColorRole.PRIMARY)),
            decodedOverrides.detail.dark.sentTextColor,
        )
        assertEquals(
            theme.effectiveVisuals(),
            decodedTheme.effectiveVisuals(),
        )
        assertEquals(
            setOf(
                image("global-light"),
                image("global-dark"),
                image("detail-light"),
                image("detail-dark"),
                image("personal-light"),
            ),
            decoded.referencedAssets(),
        )
    }

    @Test
    fun normalizeRejectsUnsupportedSchemaBeforeFallback() {
        val unsupported = ThemeLibrary(schemaVersion = 999)
        assertThrows(IllegalArgumentException::class.java) {
            unsupported.normalized()
        }

        val adapter = moshi().adapter(ThemeLibrary::class.java)
        val decoded = adapter.fromJson(
            """
            {
              "schemaVersion": 999
            }
            """.trimIndent(),
        )!!
        assertThrows(IllegalArgumentException::class.java) {
            decoded.normalized()
        }
    }

    @Test
    fun normalizeCorruptLibraryFieldsLocallyWithoutLosingOtherThemes() {
        val adapter = moshi().adapter(ThemeLibrary::class.java)
        val decoded = adapter.fromJson(
            """
            {
              "schemaVersion": 1,
              "activeThemeId": "theme_bad",
              "readingPreferences": {"textScale": 9.5},
              "installedThemes": [
                {
                  "id": "builtin",
                  "displayName": "Pixel Text 默认",
                  "source": "BUILTIN"
                },
                {
                  "id": "theme_bad",
                  "displayName": "坏\u0000主题",
                  "originalDisplayName": "原名",
                  "source": "CREATED",
                  "installedAt": 100,
                  "revision": 2,
                  "original": {
                    "globalBackground": {
                      "light": {
                        "kind": "IMAGE",
                        "image": {"assetId": "sub/pic"}
                      }
                    }
                  },
                  "overrides": {
                    "detail": {
                      "light": {
                        "receivedTextColor": {
                          "kind": "CUSTOM",
                          "reference": {
                            "type": "CUSTOM_ARGB",
                            "value": "#GGGGGGGG"
                          }
                        },
                        "background": {
                          "kind": "IMAGE",
                          "image": {"assetId": "sub/pic"}
                        }
                      }
                    }
                  }
                }
              ]
            }
            """.trimIndent(),
        )!!

        val normalized = decoded.normalized()
        assertEquals(
            listOf(BUILTIN_THEME_ID, "theme_bad"),
            normalized.installedThemes.map { it.id },
        )
        assertEquals("theme_bad", normalized.activeThemeId)
        assertEquals(1.8f, normalized.readingPreferences.textScale)
        val theme = normalized.findTheme("theme_bad")!!
        assertEquals("坏主题", theme.displayName)
        assertEquals("原名", theme.originalDisplayName)
        assertEquals(2L, theme.revision)
        assertEquals(
            ThemeBackground.none(),
            theme.original.globalBackground.light,
        )
        assertNull(theme.overrides.detail.light.receivedTextColor)
        assertNull(theme.overrides.detail.light.background)
        assertTrue(normalized.referencedAssets().isEmpty())
    }

    private fun installedTheme(
        id: String,
        displayName: String = "主题 $id",
        originalDisplayName: String = displayName,
        original: ThemeVisuals = ThemeVisuals(),
        overrides: ThemeOverrides = ThemeOverrides(),
        installedAt: Long = 0L,
        revision: Long = 0L,
    ): InstalledTheme = InstalledTheme(
        id = id,
        displayName = displayName,
        originalDisplayName = originalDisplayName,
        source = ThemeSource.CREATED,
        installedAt = installedAt,
        revision = revision,
        original = original,
        overrides = overrides,
    )

    private fun libraryWith(vararg themes: InstalledTheme): ThemeLibrary =
        ThemeLibrary(installedThemes = listOf(InstalledTheme.builtin()) + themes)

    private fun sharing(
        useSame: Boolean,
        mode: ThemeMode,
    ): ThemeBackgroundSharingOverride = ThemeBackgroundSharingOverride(
        useSameBackgroundImage = useSame,
        sharedBackgroundImageMode = mode,
    )

    private fun moshi(): Moshi = Moshi.Builder()
        .add(ThemeColorReferenceAdapter.FACTORY)
        .add(ThemeImageReferenceAdapter.FACTORY)
        .build()

    private fun image(assetId: String): ThemeImageReference = ThemeImageReference(assetId)

    private fun customColor(value: String): ThemeColorReference = ThemeColorReference(
        type = ThemeColorType.CUSTOM_ARGB,
        value = value,
    )

    private fun materialColor(role: MaterialColorRole): ThemeColorReference =
        ThemeColorReference(
            type = ThemeColorType.MATERIAL_ROLE,
            value = role.storageValue,
        )
}
