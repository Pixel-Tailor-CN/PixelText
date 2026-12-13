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
            ResolvedThemeBackground(image("bg_global_l"), ThemeBackgroundOrigin.GLOBAL),
            inheritedVisuals.resolveBackground(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT),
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
        val blockedVisuals = blocked.findTheme("theme_a")!!.effectiveVisuals()
        assertEquals(
            ThemeBackground.none(),
            blockedVisuals.detail.backgrounds.effectiveBackground(ThemeMode.LIGHT),
        )
        assertEquals(
            ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE),
            blockedVisuals.resolveBackground(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT),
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
        assertEquals(
            ResolvedThemeBackground(image("bg_global_l"), ThemeBackgroundOrigin.GLOBAL),
            explicitTheme.effectiveVisuals()
                .resolveBackground(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT),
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
        assertEquals(
            ResolvedThemeBackground(image("bg_detail_author"), ThemeBackgroundOrigin.PAGE),
            restoredTheme.effectiveVisuals()
                .resolveBackground(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT),
        )
        assertFalse(restoredTheme.hasVisualOverrides)
        assertEquals(
            setOf(image("bg_global_l"), image("bg_detail_author")),
            restored.referencedAssets(),
        )
    }

    @Test
    fun globalBackgroundOverrideSupportsNoneAndImageButNotInherit() {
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

        val none = library.updateThemeOverrides("theme_a") { current ->
            current.copy(
                globalBackground = ThemeBackgroundOverrides(
                    light = ThemeBackground.none(),
                    dark = ThemeBackground.none(),
                ),
            )
        }
        val noneVisuals = none.findTheme("theme_a")!!.effectiveVisuals()
        assertEquals(
            ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE),
            noneVisuals.resolveBackground(ThemeBackgroundScope.GLOBAL, ThemeMode.LIGHT),
        )
        assertEquals(
            ThemeBackground.none(),
            noneVisuals.globalBackground.effectiveBackground(ThemeMode.LIGHT),
        )
        assertTrue(none.findTheme("theme_a")!!.hasVisualOverrides)
        assertEquals(
            setOf(image("bg_gl_orig"), image("bg_gd_orig")),
            none.referencedAssets(),
        )

        val custom = none.updateThemeOverrides("theme_a") { current ->
            current.copy(
                globalBackground = current.globalBackground.copy(
                    light = ThemeBackground.image(image("bg_gl_user")),
                    dark = null,
                ),
            )
        }
        val customVisuals = custom.findTheme("theme_a")!!.effectiveVisuals()
        assertEquals(
            ResolvedThemeBackground(image("bg_gl_user"), ThemeBackgroundOrigin.PAGE),
            customVisuals.resolveBackground(ThemeBackgroundScope.GLOBAL, ThemeMode.LIGHT),
        )
        assertEquals(
            ThemeBackground.image(image("bg_gd_orig")),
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

        val inheritNormalized = library.updateThemeOverrides("theme_a") { current ->
            current.copy(
                globalBackground = ThemeBackgroundOverrides(
                    light = ThemeBackground.inherit(),
                    dark = ThemeBackground.inherit(),
                ),
            )
        }.findTheme("theme_a")!!
        assertEquals(
            ThemeBackground.none(),
            inheritNormalized.overrides.globalBackground.light,
        )
        assertEquals(
            ThemeBackground.none(),
            inheritNormalized.overrides.globalBackground.dark,
        )
    }

    @Test
    fun listBackgroundDistinguishesInheritGlobalNoneAndOwnImage() {
        val author = installedTheme(
            id = "theme_a",
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(image("bg_global_l")),
                    dark = ThemeBackground.none(),
                ),
                list = ConversationListVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(image("bg_list_author")),
                        dark = ThemeBackground.inherit(),
                    ),
                ),
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.inherit(),
                        dark = ThemeBackground.inherit(),
                    ),
                ),
            ),
        )
        val library = libraryWith(author)

        assertEquals(
            ResolvedThemeBackground(image("bg_list_author"), ThemeBackgroundOrigin.PAGE),
            library.findTheme("theme_a")!!.effectiveVisuals()
                .resolveBackground(ThemeBackgroundScope.LIST, ThemeMode.LIGHT),
        )
        val inheritedList = library.updateThemeOverrides("theme_a") { current ->
            current.copy(
                list = current.list.copy(
                    light = current.list.light.copy(background = ThemeBackground.inherit()),
                ),
            )
        }
        assertEquals(
            ResolvedThemeBackground(image("bg_global_l"), ThemeBackgroundOrigin.GLOBAL),
            inheritedList.findTheme("theme_a")!!.effectiveVisuals()
                .resolveBackground(ThemeBackgroundScope.LIST, ThemeMode.LIGHT),
        )
        val inheritedDetail = inheritedList.findTheme("theme_a")!!.effectiveVisuals()
            .resolveBackground(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT)
        assertEquals(
            ResolvedThemeBackground(image("bg_global_l"), ThemeBackgroundOrigin.GLOBAL),
            inheritedDetail,
        )

        val listNone = inheritedList.updateThemeOverrides("theme_a") { current ->
            current.copy(
                list = current.list.copy(
                    light = current.list.light.copy(background = ThemeBackground.none()),
                ),
            )
        }
        assertEquals(
            ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE),
            listNone.findTheme("theme_a")!!.effectiveVisuals()
                .resolveBackground(ThemeBackgroundScope.LIST, ThemeMode.LIGHT),
        )
        assertEquals(
            ResolvedThemeBackground(image("bg_global_l"), ThemeBackgroundOrigin.GLOBAL),
            listNone.findTheme("theme_a")!!.effectiveVisuals()
                .resolveBackground(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT),
        )
        assertEquals(
            ThemeBackground.image(image("bg_global_l")),
            listNone.findTheme("theme_a")!!.effectiveVisuals().globalBackground
                .effectiveBackground(ThemeMode.LIGHT),
        )

        val listOwn = listNone.updateThemeOverrides("theme_a") { current ->
            current.copy(
                list = current.list.copy(
                    light = current.list.light.copy(
                        background = ThemeBackground.image(image("bg_list_user")),
                    ),
                ),
            )
        }
        assertEquals(
            ResolvedThemeBackground(image("bg_list_user"), ThemeBackgroundOrigin.PAGE),
            listOwn.findTheme("theme_a")!!.effectiveVisuals()
                .resolveBackground(ThemeBackgroundScope.LIST, ThemeMode.LIGHT),
        )
        assertEquals(
            setOf(image("bg_global_l"), image("bg_list_author"), image("bg_list_user")),
            listOwn.referencedAssets(),
        )

        val restored = listOwn.restoreListAppearance("theme_a", ThemeMode.LIGHT)
        assertEquals(
            ResolvedThemeBackground(image("bg_list_author"), ThemeBackgroundOrigin.PAGE),
            restored.findTheme("theme_a")!!.effectiveVisuals()
                .resolveBackground(ThemeBackgroundScope.LIST, ThemeMode.LIGHT),
        )
        assertEquals(
            ResolvedThemeBackground(image("bg_global_l"), ThemeBackgroundOrigin.GLOBAL),
            restored.findTheme("theme_a")!!.effectiveVisuals()
                .resolveBackground(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT),
        )
        assertEquals(
            setOf(image("bg_global_l"), image("bg_list_author")),
            restored.referencedAssets(),
        )
    }

    @Test
    fun listAppearanceOverridesKeepModesIndependentAndRestoreScoped() {
        val author = installedTheme(
            id = "theme_a",
            revision = 1L,
            original = ThemeVisuals(
                list = ConversationListVisuals(
                    light = ConversationListAppearance(
                        rowBackgroundColor = customColor("#FF101010"),
                        rowBackgroundOpacity = 0.86f,
                        senderColor = customColor("#FF111111"),
                        summaryColor = customColor("#FF222222"),
                        timestampColor = customColor("#FF333333"),
                        unreadIndicatorColor = customColor("#FF444444"),
                    ),
                    dark = ConversationListAppearance(
                        rowBackgroundColor = customColor("#FF505050"),
                        rowBackgroundOpacity = 0.7f,
                    ),
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(image("bg_list_l")),
                        dark = ThemeBackground.image(image("bg_list_d")),
                    ),
                ),
                detail = ConversationDetailVisuals(
                    light = ConversationDetailColors(
                        sentBubbleColor = customColor("#FF112233"),
                    ),
                ),
            ),
        )
        val library = libraryWith(author).updateThemeOverrides("theme_a") { current ->
            current.copy(
                list = current.list.copy(
                    light = ConversationListAppearanceOverrides(
                        rowBackgroundOpacity = 0.4f,
                        senderColor = ThemeColorSelection.inherit(),
                        background = ThemeBackground.none(),
                    ),
                    dark = ConversationListAppearanceOverrides(
                        summaryColor = ThemeColorSelection.custom(
                            customColor("#FF778899"),
                        ),
                    ),
                ),
            )
        }
        val overridden = library.findTheme("theme_a")!!.effectiveVisuals()
        assertEquals(0.4f, overridden.list.light.rowBackgroundOpacity)
        assertNull(overridden.list.light.senderColor)
        assertEquals(
            customColor("#FF101010"),
            overridden.list.light.rowBackgroundColor,
        )
        assertEquals(
            customColor("#FF778899"),
            overridden.list.dark.summaryColor,
        )
        assertEquals(
            ThemeBackground.none(),
            overridden.list.backgrounds.effectiveBackground(ThemeMode.LIGHT),
        )
        assertEquals(
            customColor("#FF112233"),
            overridden.detail.light.sentBubbleColor,
        )

        val restoredLight = library.restoreListAppearance("theme_a", ThemeMode.LIGHT)
        val afterLight = restoredLight.findTheme("theme_a")!!.effectiveVisuals()
        assertEquals(
            customColor("#FF111111"),
            afterLight.list.light.senderColor,
        )
        assertEquals(
            customColor("#FF778899"),
            afterLight.list.dark.summaryColor,
        )
        assertEquals(
            customColor("#FF112233"),
            afterLight.detail.light.sentBubbleColor,
        )
        assertEquals(3L, restoredLight.findTheme("theme_a")!!.revision)

        val fullyRestored = restoredLight.restoreOriginal("theme_a")
        val afterFull = fullyRestored.findTheme("theme_a")!!.effectiveVisuals()
        assertEquals(
            customColor("#FF111111"),
            afterFull.list.light.senderColor,
        )
        assertEquals(
            0.7f,
            afterFull.list.dark.rowBackgroundOpacity,
        )
        assertEquals(
            ThemeBackground.image(image("bg_list_l")),
            afterFull.list.backgrounds.effectiveBackground(ThemeMode.LIGHT),
        )
        assertEquals(4L, fullyRestored.findTheme("theme_a")!!.revision)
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
        assertEquals(
            customColor("#FF445566"),
            restoredSentVisuals.detail.light.inputBackgroundColor,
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
    fun colorSourceOverridesKeepSeedsAndRestoreModesIndependently() {
        val author = installedTheme(
            id = "theme_a",
            revision = 1L,
            original = ThemeVisuals(
                colorSource = ThemeColorSource(
                    kind = ThemeColorSourceKind.FIXED_SEED,
                    paletteVersion = 2,
                    useSameSeed = false,
                    lightSeedColor = 0xFF112233.toInt(),
                    darkSeedColor = 0xFF445566.toInt(),
                ),
            ),
        )
        val library = libraryWith(author).updateThemeOverrides("theme_a") { current ->
            current.copy(
                colorSource = ThemeColorSourceOverrides(
                    kind = ThemeColorSourceKind.SYSTEM_DYNAMIC,
                    lightSeedColor = 0xFF778899.toInt(),
                    darkSeedColor = 0xFFAABBCC.toInt(),
                ),
            )
        }
        val effective = library.findTheme("theme_a")!!.effectiveVisuals().colorSource
        assertEquals(ThemeColorSourceKind.SYSTEM_DYNAMIC, effective.kind)
        assertEquals(2, effective.paletteVersion)
        assertFalse(effective.useSameSeed)
        assertEquals(0xFF778899.toInt(), effective.lightSeedColor)
        assertEquals(0xFFAABBCC.toInt(), effective.darkSeedColor)
        assertEquals(0xFF778899.toInt(), effective.seedFor(ThemeMode.LIGHT))
        assertEquals(0xFFAABBCC.toInt(), effective.seedFor(ThemeMode.DARK))

        val restoredLight = library.restoreColorSeed("theme_a", ThemeMode.LIGHT)
        val afterLight = restoredLight.findTheme("theme_a")!!.effectiveVisuals().colorSource
        assertEquals(0xFF112233.toInt(), afterLight.lightSeedColor)
        assertEquals(0xFFAABBCC.toInt(), afterLight.darkSeedColor)
        assertEquals(ThemeColorSourceKind.SYSTEM_DYNAMIC, afterLight.kind)

        val restoredSource = restoredLight.restoreColorSource("theme_a")
        val afterSource = restoredSource.findTheme("theme_a")!!.effectiveVisuals().colorSource
        assertEquals(ThemeColorSourceKind.FIXED_SEED, afterSource.kind)
        assertEquals(0xFF112233.toInt(), afterSource.lightSeedColor)
        assertEquals(0xFF445566.toInt(), afterSource.darkSeedColor)

        val systemAuthor = installedTheme(
            id = "theme_b",
            original = ThemeVisuals(colorSource = ThemeColorSource()),
        )
        val fixedByUser = libraryWith(systemAuthor).updateThemeOverrides("theme_b") { current ->
            current.copy(
                colorSource = ThemeColorSourceOverrides(
                    kind = ThemeColorSourceKind.FIXED_SEED,
                    lightSeedColor = 0xFF0A0B0C.toInt(),
                ),
            )
        }
        assertEquals(
            ThemeColorSourceKind.FIXED_SEED,
            fixedByUser.findTheme("theme_b")!!.effectiveVisuals().colorSource.kind,
        )
        val restoredSystem = fixedByUser.restoreColorSource("theme_b")
        assertEquals(
            ThemeColorSourceKind.SYSTEM_DYNAMIC,
            restoredSystem.findTheme("theme_b")!!.effectiveVisuals().colorSource.kind,
        )
    }

    @Test
    fun normalizedColorSourceKeepsSeedsWhenKindOrSharingChanges() {
        val author = installedTheme(
            id = "theme_a",
            original = ThemeVisuals(
                colorSource = ThemeColorSource(
                    kind = ThemeColorSourceKind.SYSTEM_DYNAMIC,
                    paletteVersion = 0,
                    useSameSeed = false,
                    lightSeedColor = 0xFF010203.toInt(),
                    darkSeedColor = 0xFF040506.toInt(),
                ),
            ),
        )
        val normalizedTheme = libraryWith(author).normalized().findTheme("theme_a")!!
        assertEquals(
            ThemeColorSource(
                kind = ThemeColorSourceKind.SYSTEM_DYNAMIC,
                paletteVersion = 1,
                useSameSeed = false,
                lightSeedColor = 0xFF010203.toInt(),
                darkSeedColor = 0xFF040506.toInt(),
            ),
            normalizedTheme.original.colorSource,
        )

        val darkOnly = installedTheme(
            id = "theme_b",
            original = ThemeVisuals(
                colorSource = ThemeColorSource(
                    kind = ThemeColorSourceKind.FIXED_SEED,
                    paletteVersion = 3,
                    useSameSeed = true,
                    darkSeedColor = 0xFF070809.toInt(),
                ),
            ),
        )
        val darkOnlySource = libraryWith(author, darkOnly).normalized()
            .findTheme("theme_b")!!.original.colorSource
        assertEquals(ThemeColorSourceKind.FIXED_SEED, darkOnlySource.kind)
        assertEquals(0xFF070809.toInt(), darkOnlySource.seedFor(ThemeMode.LIGHT))
        assertEquals(0xFF070809.toInt(), darkOnlySource.seedFor(ThemeMode.DARK))

        val sharedSeed = ThemeColorSource(
            kind = ThemeColorSourceKind.FIXED_SEED,
            useSameSeed = true,
            lightSeedColor = 0xFF0A0B0C.toInt(),
        )
        assertEquals(0xFF0A0B0C.toInt(), sharedSeed.seedFor(ThemeMode.LIGHT))
        assertEquals(0xFF0A0B0C.toInt(), sharedSeed.seedFor(ThemeMode.DARK))
    }

    @Test
    fun colorSourceOverridesMergeLightAndDarkSeedsIndependently() {
        val baseOverrides = ThemeOverrides(
            colorSource = ThemeColorSourceOverrides(
                lightSeedColor = 0xFF111111.toInt(),
            ),
        )
        val base = ThemeLibrary(
            installedThemes = listOf(
                InstalledTheme.builtin(),
                installedTheme(
                    id = "theme_a",
                    revision = 2L,
                    overrides = baseOverrides,
                ),
            ),
        )
        val latest = base.updateThemeOverrides("theme_a") { current ->
            current.copy(
                colorSource = current.colorSource.copy(
                    darkSeedColor = 0xFF222222.toInt(),
                ),
            )
        }
        val draft = baseOverrides.copy(
            colorSource = baseOverrides.colorSource.copy(
                lightSeedColor = 0xFF333333.toInt(),
            ),
        )
        val merged = latest.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = baseOverrides,
            draftOverrides = draft,
        )
        assertTrue(merged is ThemeOverridesMergeResult.Merged)
        val mergedResult = merged as ThemeOverridesMergeResult.Merged
        val mergedColorSource = mergedResult.overrides.colorSource
        assertEquals(0xFF333333.toInt(), mergedColorSource.lightSeedColor)
        assertEquals(0xFF222222.toInt(), mergedColorSource.darkSeedColor)
        val mergedTheme = mergedResult.library.findTheme("theme_a")!!
        assertEquals(mergedColorSource, mergedTheme.overrides.colorSource)
        assertEquals(4L, mergedTheme.revision)

        val conflictLatest = base.updateThemeOverrides("theme_a") { current ->
            current.copy(
                colorSource = current.colorSource.copy(
                    lightSeedColor = 0xFF444444.toInt(),
                ),
            )
        }
        val conflict = conflictLatest.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = baseOverrides,
            draftOverrides = draft,
        )
        assertTrue(conflict is ThemeOverridesMergeResult.Conflict)
        assertEquals(
            setOf(ThemeOverrideField.COLOR_SOURCE_LIGHT_SEED),
            (conflict as ThemeOverridesMergeResult.Conflict).conflictingFields,
        )
        assertEquals(
            0xFF444444.toInt(),
            conflictLatest.findTheme("theme_a")!!.overrides.colorSource.lightSeedColor,
        )
    }

    @Test
    fun listSharedBackgroundPreservesHiddenSlotAndClosesBackToIndependent() {
        val author = installedTheme(
            id = "theme_a",
            original = ThemeVisuals(
                list = ConversationListVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(image("bg_list_l")),
                        dark = ThemeBackground.image(image("bg_list_d")),
                    ),
                ),
            ),
        )
        val shared = libraryWith(author).updateThemeOverrides("theme_a") { current ->
            current.copy(
                list = current.list.copy(
                    backgroundSharing = sharing(useSame = true, ThemeMode.LIGHT),
                ),
            )
        }
        val effective = shared.findTheme("theme_a")!!.effectiveVisuals()
        assertTrue(effective.list.backgrounds.useSameBackgroundImage)
        assertEquals(
            ThemeMode.LIGHT,
            effective.list.backgrounds.sharedBackgroundImageMode,
        )
        assertEquals(
            ThemeBackground.image(image("bg_list_l")),
            effective.list.backgrounds.light,
        )
        assertEquals(
            ThemeBackground.image(image("bg_list_d")),
            effective.list.backgrounds.dark,
        )
        assertEquals(
            ResolvedThemeBackground(image("bg_list_l"), ThemeBackgroundOrigin.PAGE),
            effective.resolveBackground(ThemeBackgroundScope.LIST, ThemeMode.LIGHT),
        )
        assertEquals(
            ResolvedThemeBackground(image("bg_list_l"), ThemeBackgroundOrigin.PAGE),
            effective.resolveBackground(ThemeBackgroundScope.LIST, ThemeMode.DARK),
        )
        assertEquals(
            setOf(image("bg_list_l"), image("bg_list_d")),
            shared.referencedAssets(),
        )

        val independent = shared.updateThemeOverrides("theme_a") { current ->
            current.copy(
                list = current.list.copy(
                    backgroundSharing = sharing(useSame = false, ThemeMode.LIGHT),
                ),
            )
        }
        val independentVisuals = independent.findTheme("theme_a")!!.effectiveVisuals()
        assertFalse(independentVisuals.list.backgrounds.useSameBackgroundImage)
        assertEquals(
            ResolvedThemeBackground(image("bg_list_d"), ThemeBackgroundOrigin.PAGE),
            independentVisuals.resolveBackground(ThemeBackgroundScope.LIST, ThemeMode.DARK),
        )
    }

    @Test
    fun normalizeGlobalBackgroundNeverKeepsInheritAsPersistedState() {
        val theme = installedTheme(
            id = "theme_a",
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.inherit(),
                    dark = ThemeBackground.inherit(),
                ),
            ),
        )
        val normalized = libraryWith(theme).normalized().findTheme("theme_a")!!
        assertEquals(
            ThemeBackground.none(),
            normalized.original.globalBackground.light,
        )
        assertEquals(
            ThemeBackground.none(),
            normalized.original.globalBackground.dark,
        )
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
        assertTrue(sharedVisuals.detail.backgrounds.useSameBackgroundImage)
        assertEquals(
            ThemeMode.LIGHT,
            sharedVisuals.detail.backgrounds.sharedBackgroundImageMode,
        )
        assertEquals(
            ThemeBackground.image(image("bg_l")),
            sharedVisuals.detail.backgrounds.light,
        )
        assertEquals(
            ThemeBackground.image(image("bg_d")),
            sharedVisuals.detail.backgrounds.dark,
        )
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
        val unsharedVisuals = unshared.findTheme("theme_a")!!.effectiveVisuals()
        assertFalse(unsharedVisuals.detail.backgrounds.useSameBackgroundImage)
        assertEquals(
            ThemeBackground.image(image("bg_d")),
            unsharedVisuals.detail.backgrounds.effectiveBackground(ThemeMode.DARK),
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
            publicInfo = ThemePublicInfo("作者", "简介", "来源"),
            original = ThemeVisuals(
                colorSource = ThemeColorSource(
                    kind = ThemeColorSourceKind.FIXED_SEED,
                    useSameSeed = false,
                    lightSeedColor = 0xFF0A0B0C.toInt(),
                    darkSeedColor = 0xFF0D0E0F.toInt(),
                ),
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(image("bg_global_author")),
                    dark = ThemeBackground.image(image("bg_global_author_dark")),
                ),
                list = ConversationListVisuals(
                    light = ConversationListAppearance(
                        senderColor = customColor("#FF101010"),
                    ),
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(image("bg_list_author")),
                        dark = ThemeBackground.image(image("bg_list_author_dark")),
                    ),
                ),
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
                colorSource = ThemeColorSourceOverrides(
                    lightSeedColor = 0xFF445566.toInt(),
                ),
                globalBackground = ThemeBackgroundOverrides(
                    light = ThemeBackground.image(image("bg_global_user")),
                ),
                list = ConversationListOverrides(
                    light = ConversationListAppearanceOverrides(
                        senderColor = ThemeColorSelection.inherit(),
                        background = ThemeBackground.image(image("bg_list_user")),
                    ),
                    backgroundSharing = sharing(useSame = true, ThemeMode.LIGHT),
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
        assertEquals(
            ThemeColorSelection.inherit(),
            afterLight.overrides.list.light.senderColor,
        )
        assertEquals(
            ThemeBackground.image(image("bg_list_user")),
            afterLight.overrides.list.light.background,
        )
        assertEquals(
            sharing(useSame = true, ThemeMode.LIGHT),
            afterLight.overrides.list.backgroundSharing,
        )
        assertEquals(
            0xFF445566.toInt(),
            afterLight.overrides.colorSource.lightSeedColor,
        )
        assertEquals(ThemePublicInfo("作者", "简介", "来源"), afterLight.publicInfo)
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
        assertEquals(ThemePublicInfo("作者", "简介", "来源"), afterFull.publicInfo)
        assertEquals(7L, afterFull.revision)
        assertEquals(library.readingPreferences, fullyRestored.readingPreferences)
        assertEquals(siblingBefore, fullyRestored.findTheme("theme_b"))
        val fullVisuals = afterFull.effectiveVisuals()
        assertEquals(
            customColor("#FF112233"),
            fullVisuals.detail.light.sentBubbleColor,
        )
        assertEquals(
            customColor("#FF101010"),
            fullVisuals.list.light.senderColor,
        )
        assertEquals(
            ThemeBackground.image(image("bg_list_author")),
            fullVisuals.list.backgrounds.light,
        )
        assertFalse(fullVisuals.list.backgrounds.useSameBackgroundImage)
        assertEquals(
            ThemeBackground.image(image("bg_global_author")),
            fullVisuals.globalBackground.light,
        )
        assertEquals(
            ThemeColorSourceKind.FIXED_SEED,
            fullVisuals.colorSource.kind,
        )
        assertEquals(0xFF0A0B0C.toInt(), fullVisuals.colorSource.lightSeedColor)
        assertEquals(0xFF0D0E0F.toInt(), fullVisuals.colorSource.darkSeedColor)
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
        assertEquals(
            ThemeOverridesMergeResult.ThemeNotEditable,
            library.mergeThemeOverrides(
                themeId = BUILTIN_THEME_ID,
                baseRevision = 0L,
                baseOverrides = ThemeOverrides(),
                draftOverrides = ThemeOverrides(),
            ),
        )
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
        val publicInfo = ThemePublicInfo(
            author = "作者",
            description = "简介",
            source = "原作来源",
        )
        val theme = installedTheme(
            id = "theme_a",
            displayName = "本地旧名",
            originalDisplayName = "公开原名",
            publicInfo = publicInfo,
            revision = 3L,
            overrides = overrides,
        )
        val library = libraryWith(theme)

        val renamed = library.renameTheme("theme_a", "本地新名")
        val renamedTheme = renamed.findTheme("theme_a")!!
        assertEquals("本地新名", renamedTheme.displayName)
        assertEquals("公开原名", renamedTheme.originalDisplayName)
        assertEquals(publicInfo, renamedTheme.publicInfo)
        assertEquals(overrides, renamedTheme.overrides)
        assertEquals(3L, renamedTheme.revision)

        val restored = renamed.restoreOriginal("theme_a").findTheme("theme_a")!!
        assertEquals("本地新名", restored.displayName)
        assertEquals("公开原名", restored.originalDisplayName)
        assertEquals(publicInfo, restored.publicInfo)
        assertFalse(restored.hasVisualOverrides)
        assertEquals(4L, restored.revision)
    }

    @Test
    fun renameRejectsBlankInputAndTruncatesAliasWithoutTouchingRevision() {
        val theme = installedTheme(
            id = "theme_a",
            displayName = "原名",
            originalDisplayName = "公开名",
            revision = 3L,
        )
        val library = libraryWith(theme)

        assertEquals(library, library.renameTheme("theme_a", ""))
        assertEquals(library, library.renameTheme("theme_a", " \u0000 "))
        assertEquals(library, library.renameTheme("theme_a", "原名"))

        val truncated = library.renameTheme("theme_a", "x".repeat(70))
        val renamed = truncated.findTheme("theme_a")!!
        assertEquals("x".repeat(64), renamed.displayName)
        assertEquals("公开名", renamed.originalDisplayName)
        assertEquals(3L, renamed.revision)
    }

    @Test
    fun withThemeOverridesNormalizesInvalidInputWithoutFakeRevision() {
        val theme = installedTheme(id = "theme_a", revision = 1L)
        val library = libraryWith(theme)

        val invalid = library.withThemeOverrides(
            themeId = "theme_a",
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        receivedTextColor = ThemeColorSelection.custom(
                            customColor("#GGGGGGGG"),
                        ),
                        background = ThemeBackground.image(image("sub/pic")),
                    ),
                ),
                list = ConversationListOverrides(
                    light = ConversationListAppearanceOverrides(
                        rowBackgroundOpacity = Float.NaN,
                    ),
                ),
            ),
        )
        val unchanged = invalid.findTheme("theme_a")!!
        assertTrue(unchanged.overrides.isEmpty())
        assertFalse(unchanged.hasVisualOverrides)
        assertEquals(1L, unchanged.revision)
        assertTrue(invalid.referencedAssets().isEmpty())

        val draftImage = image("draft_new")
        val draft = invalid.withThemeOverrides(
            themeId = "theme_a",
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.image(draftImage),
                    ),
                ),
            ),
        )
        assertEquals(
            ThemeBackground.image(draftImage),
            draft.findTheme("theme_a")!!.overrides.detail.light.background,
        )
        assertEquals(setOf(draftImage), draft.referencedAssets())
        assertEquals(2L, draft.findTheme("theme_a")!!.revision)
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
    fun duplicateSharedThemeDropsHiddenPersonalImagesAndKeepsSharingState() {
        val source = installedTheme(
            id = "theme_a",
            installedAt = 100L,
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(image("bg_global_l")),
                    dark = ThemeBackground.image(image("bg_global_d")),
                ),
                list = ConversationListVisuals(
                    light = ConversationListAppearance(
                        rowBackgroundOpacity = 0.6f,
                    ),
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(image("bg_list_l")),
                        dark = ThemeBackground.image(image("bg_list_d")),
                    ),
                ),
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(image("bg_detail_l")),
                        dark = ThemeBackground.image(image("bg_detail_d")),
                    ),
                ),
            ),
            overrides = ThemeOverrides(
                globalBackground = ThemeBackgroundOverrides(
                    dark = ThemeBackground.image(image("bg_global_hidden_personal")),
                    sharing = sharing(useSame = true, ThemeMode.LIGHT),
                ),
                list = ConversationListOverrides(
                    dark = ConversationListAppearanceOverrides(
                        background = ThemeBackground.image(image("bg_list_hidden_personal")),
                    ),
                    backgroundSharing = sharing(useSame = true, ThemeMode.LIGHT),
                ),
                detail = ConversationDetailOverrides(
                    dark = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.image(image("bg_detail_hidden_personal")),
                    ),
                    backgroundSharing = sharing(useSame = true, ThemeMode.LIGHT),
                ),
            ),
        )
        val library = libraryWith(source)

        val duplicated = library.duplicateTheme(
            themeId = "theme_a",
            newThemeId = "theme_copy",
            installedAt = 5000L,
            displayName = "副本",
        )
        val copied = duplicated.findTheme("theme_copy")!!

        assertTrue(copied.original.globalBackground.useSameBackgroundImage)
        assertEquals(
            ThemeMode.LIGHT,
            copied.original.globalBackground.sharedBackgroundImageMode,
        )
        assertEquals(
            ThemeBackground.image(image("bg_global_l")),
            copied.original.globalBackground.light,
        )
        assertEquals(
            ThemeBackground.image(image("bg_global_l")),
            copied.original.globalBackground.dark,
        )
        assertTrue(copied.original.list.backgrounds.useSameBackgroundImage)
        assertEquals(
            ThemeBackground.image(image("bg_list_l")),
            copied.original.list.backgrounds.light,
        )
        assertEquals(
            ThemeBackground.image(image("bg_list_l")),
            copied.original.list.backgrounds.dark,
        )
        assertTrue(copied.original.detail.backgrounds.useSameBackgroundImage)
        assertEquals(
            ThemeBackground.image(image("bg_detail_l")),
            copied.original.detail.backgrounds.dark,
        )
        assertEquals(
            setOf(image("bg_global_l"), image("bg_list_l"), image("bg_detail_l")),
            copied.referencedAssets(),
        )
        assertFalse(copied.hasVisualOverrides)

        val sourceAssets = library.referencedAssets()
        assertTrue(sourceAssets.contains(image("bg_global_hidden_personal")))
        assertTrue(sourceAssets.contains(image("bg_list_hidden_personal")))
        assertTrue(sourceAssets.contains(image("bg_detail_hidden_personal")))
        assertFalse(copied.referencedAssets().contains(image("bg_global_hidden_personal")))
        assertFalse(copied.referencedAssets().contains(image("bg_list_hidden_personal")))
        assertFalse(copied.referencedAssets().contains(image("bg_detail_hidden_personal")))
    }

    @Test
    fun duplicateRejectsReservedOrDuplicateIdsAndCanCopyBuiltin() {
        val source = installedTheme(id = "theme_a", installedAt = 100L)
        val library = libraryWith(source)

        assertEquals(library, library.duplicateTheme("theme_a", "builtin", 2L))
        assertEquals(library, library.duplicateTheme("theme_a", "theme_a", 2L))
        assertEquals(library, library.duplicateTheme("theme_a", " ", 2L))

        val copiedBuiltin = library.duplicateTheme(
            themeId = BUILTIN_THEME_ID,
            newThemeId = "theme_from_builtin",
            installedAt = 300L,
            displayName = "默认副本",
        ).findTheme("theme_from_builtin")!!
        assertEquals(ThemeSource.COPIED, copiedBuiltin.source)
        assertEquals("默认副本", copiedBuiltin.displayName)
        assertEquals(ThemeVisuals(), copiedBuiltin.original)
        assertFalse(copiedBuiltin.hasVisualOverrides)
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
                list = ConversationListVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(image("bg_list_orig")),
                        dark = ThemeBackground.image(image("bg_list_hidden")),
                    ),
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
                list = ConversationListVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.none(),
                        dark = ThemeBackground.image(image("bg_b_list_user")),
                    ),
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
                list = ConversationListOverrides(
                    light = ConversationListAppearanceOverrides(
                        background = ThemeBackground.none(),
                    ),
                    dark = ConversationListAppearanceOverrides(
                        background = ThemeBackground.image(image("bg_list_user")),
                    ),
                ),
                detail = ConversationDetailOverrides(
                    dark = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.image(image("bg_dd_user")),
                    ),
                ),
            ),
        ).withThemeOverrides(
            themeId = "theme_b",
            overrides = ThemeOverrides(
                list = ConversationListOverrides(
                    light = ConversationListAppearanceOverrides(
                        background = ThemeBackground.image(image("bg_b_list_override")),
                    ),
                    dark = ConversationListAppearanceOverrides(
                        background = ThemeBackground.image(image("bg_b_list_hidden_personal")),
                    ),
                    backgroundSharing = sharing(useSame = true, ThemeMode.LIGHT),
                ),
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.image(image("bg_b_detail_override")),
                    ),
                    dark = ConversationDetailAppearanceOverrides(
                        background = ThemeBackground.image(image("bg_b_detail_hidden_personal")),
                    ),
                    backgroundSharing = sharing(useSame = true, ThemeMode.LIGHT),
                ),
            ),
        )

        assertEquals(
            setOf(
                image("bg_gl_orig"),
                image("bg_gd_user"),
                image("bg_list_orig"),
                image("bg_list_hidden"),
                image("bg_list_user"),
                image("bg_b_list_user"),
                image("bg_b_list_override"),
                image("bg_b_list_hidden_personal"),
                image("bg_dl_orig"),
                image("bg_dd_orig"),
                image("bg_dd_user"),
                image("bg_b_ld_user"),
                image("bg_b_detail_override"),
                image("bg_b_detail_hidden_personal"),
            ),
            library.referencedAssets(),
        )
    }

    @Test
    fun mergePreservesConcurrentChanges() {
        val baseOverrides = ThemeOverrides(
            detail = ConversationDetailOverrides(
                light = ConversationDetailAppearanceOverrides(
                    sentBubbleColor = ThemeColorSelection.custom(
                        customColor("#FFAA0000"),
                    ),
                    receivedTextColor = ThemeColorSelection.custom(
                        customColor("#FF0000CC"),
                    ),
                ),
            ),
            list = ConversationListOverrides(
                light = ConversationListAppearanceOverrides(
                    senderColor = ThemeColorSelection.custom(
                        customColor("#FF00AA00"),
                    ),
                ),
            ),
        )
        val theme = installedTheme(
            id = "theme_a",
            revision = 2L,
            overrides = baseOverrides,
        )
        val base = ThemeLibrary(
            readingPreferences = ReadingPreferences(
                showSimInfo = false,
                textScale = 1.0f,
            ),
            installedThemes = listOf(InstalledTheme.builtin(), theme),
        )
        val latest = base.updateThemeOverrides("theme_a") { current ->
            current.copy(
                detail = current.detail.copy(
                    light = current.detail.light.copy(
                        sentTextColor = ThemeColorSelection.custom(
                            customColor("#FF0000DD"),
                        ),
                    ),
                ),
                list = current.list.copy(
                    light = current.list.light.copy(
                        senderColor = ThemeColorSelection.custom(
                            customColor("#FF00AA11"),
                        ),
                    ),
                ),
            )
        }.copy(
            readingPreferences = base.readingPreferences.copy(textScale = 1.45f),
        )
        val draft = baseOverrides.copy(
            detail = baseOverrides.detail.copy(
                light = baseOverrides.detail.light.copy(
                    sentBubbleColor = ThemeColorSelection.custom(
                        customColor("#FFAA1111"),
                    ),
                    receivedTextColor = null,
                    background = ThemeBackground.image(image("bg_draft_new")),
                ),
            ),
        )

        val result = latest.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = baseOverrides,
            draftOverrides = draft,
        )

        assertTrue(result is ThemeOverridesMergeResult.Merged)
        val merged = result as ThemeOverridesMergeResult.Merged
        assertEquals(
            ThemeColorSelection.custom(customColor("#FFAA1111")),
            merged.overrides.detail.light.sentBubbleColor,
        )
        assertNull(merged.overrides.detail.light.receivedTextColor)
        assertEquals(
            ThemeColorSelection.custom(customColor("#FF0000DD")),
            merged.overrides.detail.light.sentTextColor,
        )
        assertEquals(
            ThemeColorSelection.custom(customColor("#FF00AA11")),
            merged.overrides.list.light.senderColor,
        )
        assertEquals(
            ThemeBackground.image(image("bg_draft_new")),
            merged.overrides.detail.light.background,
        )
        assertEquals(
            setOf(image("bg_draft_new")),
            merged.library.referencedAssets(),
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
    fun mergeAtSameRevisionNormalizesDraftAndEquivalentSaveDoesNotBump() {
        val baseOverrides = ThemeOverrides(
            detail = ConversationDetailOverrides(
                dark = ConversationDetailAppearanceOverrides(
                    sentTextColor = ThemeColorSelection.custom(
                        customColor("#FF010203"),
                    ),
                ),
            ),
        )
        val base = ThemeLibrary(
            installedThemes = listOf(
                InstalledTheme.builtin(),
                installedTheme(
                    id = "theme_a",
                    revision = 2L,
                    overrides = baseOverrides,
                ),
            ),
        )
        val draft = baseOverrides.copy(
            list = ConversationListOverrides(
                light = ConversationListAppearanceOverrides(
                    rowBackgroundOpacity = Float.NaN,
                    senderColor = ThemeColorSelection.custom(
                        customColor("#FF112233"),
                    ),
                ),
            ),
            detail = baseOverrides.detail.copy(
                light = ConversationDetailAppearanceOverrides(
                    background = ThemeBackground.image(image("bg_same_revision")),
                ),
            ),
        )

        val first = base.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = baseOverrides,
            draftOverrides = draft,
        )
        assertTrue(first is ThemeOverridesMergeResult.Merged)
        val firstMerged = first as ThemeOverridesMergeResult.Merged
        val applied = firstMerged.library.findTheme("theme_a")!!
        assertEquals(3L, applied.revision)
        assertNull(applied.overrides.list.light.rowBackgroundOpacity)
        assertEquals(
            ThemeColorSelection.custom(customColor("#FF112233")),
            applied.overrides.list.light.senderColor,
        )
        assertEquals(
            ThemeBackground.image(image("bg_same_revision")),
            applied.overrides.detail.light.background,
        )
        assertEquals(baseOverrides.detail.dark, applied.overrides.detail.dark)
        assertTrue(firstMerged.library.referencedAssets().contains(image("bg_same_revision")))

        val second = firstMerged.library.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 3L,
            baseOverrides = firstMerged.overrides,
            draftOverrides = firstMerged.overrides,
        )
        assertTrue(second is ThemeOverridesMergeResult.Merged)
        val secondMerged = second as ThemeOverridesMergeResult.Merged
        assertEquals(3L, secondMerged.library.findTheme("theme_a")!!.revision)
        assertEquals(
            firstMerged.overrides,
            secondMerged.library.findTheme("theme_a")!!.overrides,
        )
    }

    @Test
    fun mergeClearingExistingOverrideAgainstConcurrentSameFieldConflicts() {
        val baseOverrides = ThemeOverrides(
            detail = ConversationDetailOverrides(
                light = ConversationDetailAppearanceOverrides(
                    receivedTextColor = ThemeColorSelection.custom(
                        customColor("#FF0000CC"),
                    ),
                ),
            ),
        )
        val base = ThemeLibrary(
            installedThemes = listOf(
                InstalledTheme.builtin(),
                installedTheme(
                    id = "theme_a",
                    revision = 2L,
                    overrides = baseOverrides,
                ),
            ),
        )
        val latest = base.updateThemeOverrides("theme_a") { current ->
            current.copy(
                detail = current.detail.copy(
                    light = current.detail.light.copy(
                        receivedTextColor = ThemeColorSelection.custom(
                            customColor("#FF0000DD"),
                        ),
                    ),
                ),
            )
        }
        val draft = baseOverrides.copy(
            detail = baseOverrides.detail.copy(
                light = baseOverrides.detail.light.copy(
                    receivedTextColor = null,
                ),
            ),
        )

        val result = latest.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = baseOverrides,
            draftOverrides = draft,
        )

        assertTrue(result is ThemeOverridesMergeResult.Conflict)
        assertEquals(
            setOf(ThemeOverrideField.DETAIL_LIGHT_RECEIVED_TEXT_COLOR),
            (result as ThemeOverridesMergeResult.Conflict).conflictingFields,
        )
        assertEquals(
            ThemeColorSelection.custom(customColor("#FF0000DD")),
            latest.findTheme("theme_a")!!.overrides.detail.light.receivedTextColor,
        )
        assertEquals(3L, latest.findTheme("theme_a")!!.revision)
    }

    @Test
    fun sameFieldConflictDoesNotOverwrite() {
        val baseOverrides = ThemeOverrides(
            detail = ConversationDetailOverrides(
                light = ConversationDetailAppearanceOverrides(
                    sentBubbleColor = ThemeColorSelection.custom(
                        materialColor(MaterialColorRole.PRIMARY),
                    ),
                ),
            ),
            list = ConversationListOverrides(
                light = ConversationListAppearanceOverrides(
                    rowBackgroundOpacity = 0.5f,
                ),
            ),
        )
        val base = ThemeLibrary(
            installedThemes = listOf(
                InstalledTheme.builtin(),
                installedTheme(
                    id = "theme_a",
                    revision = 2L,
                    overrides = baseOverrides,
                ),
            ),
        )
        val latest = base.updateThemeOverrides("theme_a") { current ->
            current.copy(
                detail = current.detail.copy(
                    light = current.detail.light.copy(
                        sentBubbleColor = ThemeColorSelection.custom(
                            customColor("#FF0000BB"),
                        ),
                        receivedTextColor = ThemeColorSelection.custom(
                            customColor("#FF040506"),
                        ),
                    ),
                ),
            )
        }
        val draft = baseOverrides.copy(
            detail = baseOverrides.detail.copy(
                light = baseOverrides.detail.light.copy(
                    sentBubbleColor = ThemeColorSelection.inherit(),
                    receivedTextColor = ThemeColorSelection.custom(
                        customColor("#FF040506"),
                    ),
                ),
            ),
        )

        val colorConflict = latest.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = baseOverrides,
            draftOverrides = draft,
        )
        assertTrue(colorConflict is ThemeOverridesMergeResult.Conflict)
        assertEquals(
            setOf(ThemeOverrideField.DETAIL_LIGHT_SENT_BUBBLE_COLOR),
            (colorConflict as ThemeOverridesMergeResult.Conflict).conflictingFields,
        )
        val untouchedColor = latest.findTheme("theme_a")!!
        assertEquals(
            ThemeColorSelection.custom(customColor("#FF0000BB")),
            untouchedColor.overrides.detail.light.sentBubbleColor,
        )
        assertEquals(
            ThemeColorSelection.custom(customColor("#FF040506")),
            untouchedColor.overrides.detail.light.receivedTextColor,
        )
        assertEquals(0.5f, untouchedColor.overrides.list.light.rowBackgroundOpacity)
        assertEquals(3L, untouchedColor.revision)

        val latestBackground = base.updateThemeOverrides("theme_a") { current ->
            current.copy(
                detail = current.detail.copy(
                    light = current.detail.light.copy(
                        background = ThemeBackground.none(),
                    ),
                ),
            )
        }
        val backgroundConflict = latestBackground.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = baseOverrides,
            draftOverrides = baseOverrides.copy(
                detail = baseOverrides.detail.copy(
                    light = baseOverrides.detail.light.copy(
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
        assertEquals(
            ThemeColorSelection.custom(materialColor(MaterialColorRole.PRIMARY)),
            latestBackground.findTheme("theme_a")!!.overrides.detail.light.sentBubbleColor,
        )
    }

    @Test
    fun sameValueChangesMergeWithoutConflict() {
        val baseOverrides = ThemeOverrides(
            detail = ConversationDetailOverrides(
                light = ConversationDetailAppearanceOverrides(
                    sentBubbleColor = ThemeColorSelection.custom(
                        customColor("#FF112233"),
                    ),
                ),
            ),
        )
        val base = ThemeLibrary(
            installedThemes = listOf(
                InstalledTheme.builtin(),
                installedTheme(
                    id = "theme_a",
                    revision = 2L,
                    overrides = baseOverrides,
                ),
            ),
        )
        val sameSelection = ThemeColorSelection.custom(customColor("#FF445566"))
        val latest = base.updateThemeOverrides("theme_a") { current ->
            current.copy(
                detail = current.detail.copy(
                    light = current.detail.light.copy(
                        sentBubbleColor = sameSelection,
                        sentTextColor = ThemeColorSelection.custom(
                            customColor("#FF778899"),
                        ),
                    ),
                ),
            )
        }
        val draft = baseOverrides.copy(
            detail = baseOverrides.detail.copy(
                light = baseOverrides.detail.light.copy(
                    sentBubbleColor = sameSelection,
                ),
            ),
        )

        val result = latest.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = baseOverrides,
            draftOverrides = draft,
        )

        assertTrue(result is ThemeOverridesMergeResult.Merged)
        val merged = result as ThemeOverridesMergeResult.Merged
        assertEquals(
            sameSelection,
            merged.overrides.detail.light.sentBubbleColor,
        )
        assertEquals(
            ThemeColorSelection.custom(customColor("#FF778899")),
            merged.overrides.detail.light.sentTextColor,
        )
        assertEquals(
            latest.findTheme("theme_a")!!.overrides,
            merged.library.findTheme("theme_a")!!.overrides,
        )
        assertEquals(3L, merged.library.findTheme("theme_a")!!.revision)
    }

    @Test
    fun mergeTargetDeletedOrActiveSwitchedDoesNotResurrectOrRetarget() {
        val baseOverrides = ThemeOverrides(
            detail = ConversationDetailOverrides(
                light = ConversationDetailAppearanceOverrides(
                    sentBubbleColor = ThemeColorSelection.custom(
                        customColor("#FF112233"),
                    ),
                ),
            ),
        )
        val theme = installedTheme(
            id = "theme_a",
            revision = 2L,
            overrides = baseOverrides,
        )
        val base = ThemeLibrary(
            activeThemeId = "theme_a",
            installedThemes = listOf(InstalledTheme.builtin(), theme),
        )
        val deleted = base.deleteTheme("theme_a")
        val draft = baseOverrides.copy(
            detail = baseOverrides.detail.copy(
                light = baseOverrides.detail.light.copy(
                    sentTextColor = ThemeColorSelection.custom(
                        customColor("#FF445566"),
                    ),
                ),
            ),
        )

        assertEquals(
            ThemeOverridesMergeResult.ThemeMissing,
            deleted.mergeThemeOverrides(
                themeId = "theme_a",
                baseRevision = 2L,
                baseOverrides = baseOverrides,
                draftOverrides = draft,
            ),
        )
        assertNull(deleted.findTheme("theme_a"))
        assertEquals(BUILTIN_THEME_ID, deleted.activeThemeId)
        assertEquals(InstalledTheme.builtin(), deleted.findTheme(BUILTIN_THEME_ID))

        val themeB = installedTheme(id = "theme_b", revision = 1L)
        val switched = ThemeLibrary(
            activeThemeId = "theme_a",
            installedThemes = listOf(InstalledTheme.builtin(), theme, themeB),
        ).updateThemeOverrides("theme_a") { current ->
            current.copy(
                detail = current.detail.copy(
                    light = current.detail.light.copy(
                        receivedTextColor = ThemeColorSelection.custom(
                            customColor("#FF0000CC"),
                        ),
                    ),
                ),
            )
        }.withActiveTheme("theme_b")
        val themeBBefore = switched.findTheme("theme_b")

        val merged = switched.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = baseOverrides,
            draftOverrides = draft,
        )

        assertTrue(merged is ThemeOverridesMergeResult.Merged)
        val mergedLibrary = (merged as ThemeOverridesMergeResult.Merged).library
        assertEquals("theme_b", mergedLibrary.activeThemeId)
        assertEquals(themeBBefore, mergedLibrary.findTheme("theme_b"))
        assertEquals(
            ThemeColorSelection.custom(customColor("#FF112233")),
            mergedLibrary.findTheme("theme_a")!!.overrides.detail.light.sentBubbleColor,
        )
        assertEquals(
            ThemeColorSelection.custom(customColor("#FF445566")),
            mergedLibrary.findTheme("theme_a")!!.overrides.detail.light.sentTextColor,
        )
        assertEquals(
            ThemeColorSelection.custom(customColor("#FF0000CC")),
            mergedLibrary.findTheme("theme_a")!!.overrides.detail.light.receivedTextColor,
        )
    }

    @Test
    fun sharedBackgroundToggleAndModeMergeAsOneGroup() {
        val baseOverrides = ThemeOverrides(
            detail = ConversationDetailOverrides(
                light = ConversationDetailAppearanceOverrides(
                    receivedTextColor = ThemeColorSelection.custom(
                        customColor("#FF010101"),
                    ),
                ),
            ),
            list = ConversationListOverrides(
                light = ConversationListAppearanceOverrides(
                    senderColor = ThemeColorSelection.custom(
                        customColor("#FF020202"),
                    ),
                ),
            ),
        )
        val base = ThemeLibrary(
            installedThemes = listOf(
                InstalledTheme.builtin(),
                installedTheme(
                    id = "theme_a",
                    revision = 2L,
                    overrides = baseOverrides,
                ),
            ),
        )
        val latestSharing = base.updateThemeOverrides("theme_a") { current ->
            current.copy(
                detail = current.detail.copy(
                    backgroundSharing = sharing(useSame = true, ThemeMode.DARK),
                ),
            )
        }
        val draftColor = baseOverrides.copy(
            detail = baseOverrides.detail.copy(
                light = baseOverrides.detail.light.copy(
                    sentBubbleColor = ThemeColorSelection.custom(
                        customColor("#FFAA0000"),
                    ),
                ),
            ),
        )
        val merged = latestSharing.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = baseOverrides,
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
        assertEquals(
            ThemeColorSelection.custom(customColor("#FF010101")),
            mergedOverrides.detail.light.receivedTextColor,
        )
        assertEquals(
            ThemeColorSelection.custom(customColor("#FF020202")),
            mergedOverrides.list.light.senderColor,
        )

        val latestColor = base.updateThemeOverrides("theme_a") { current ->
            current.copy(
                detail = current.detail.copy(
                    light = current.detail.light.copy(
                        sentBubbleColor = ThemeColorSelection.custom(
                            customColor("#FFAA0000"),
                        ),
                    ),
                ),
            )
        }
        val draftSharing = baseOverrides.copy(
            detail = baseOverrides.detail.copy(
                backgroundSharing = sharing(useSame = true, ThemeMode.DARK),
            ),
        )
        val mergedSharing = latestColor.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = baseOverrides,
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
        assertEquals(
            ThemeColorSelection.custom(customColor("#FF010101")),
            mergedSharingOverrides.detail.light.receivedTextColor,
        )

        val conflictLatest = base.updateThemeOverrides("theme_a") { current ->
            current.copy(
                detail = current.detail.copy(
                    backgroundSharing = sharing(useSame = true, ThemeMode.DARK),
                ),
            )
        }
        val conflictDraft = baseOverrides.copy(
            detail = baseOverrides.detail.copy(
                backgroundSharing = sharing(useSame = true, ThemeMode.LIGHT),
            ),
        )
        val conflict = conflictLatest.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = baseOverrides,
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
        assertEquals(
            ThemeColorSelection.custom(customColor("#FF010101")),
            conflictLatest.findTheme("theme_a")!!.overrides.detail.light.receivedTextColor,
        )

        val latestListSharing = base.updateThemeOverrides("theme_a") { current ->
            current.copy(
                list = current.list.copy(
                    backgroundSharing = sharing(useSame = true, ThemeMode.DARK),
                ),
            )
        }
        val draftListColor = baseOverrides.copy(
            list = baseOverrides.list.copy(
                light = baseOverrides.list.light.copy(
                    senderColor = ThemeColorSelection.custom(
                        customColor("#FF030303"),
                    ),
                ),
            ),
        )
        val mergedListSharing = latestListSharing.mergeThemeOverrides(
            themeId = "theme_a",
            baseRevision = 2L,
            baseOverrides = baseOverrides,
            draftOverrides = draftListColor,
        )
        assertTrue(mergedListSharing is ThemeOverridesMergeResult.Merged)
        val mergedListOverrides =
            (mergedListSharing as ThemeOverridesMergeResult.Merged).overrides
        assertEquals(
            sharing(useSame = true, ThemeMode.DARK),
            mergedListOverrides.list.backgroundSharing,
        )
        assertEquals(
            ThemeColorSelection.custom(customColor("#FF030303")),
            mergedListOverrides.list.light.senderColor,
        )
    }

    @Test
    fun moshiRoundTripsExplicitBackgroundAndColorStates() {
        val original = ThemeVisuals(
            colorSource = ThemeColorSource(
                kind = ThemeColorSourceKind.FIXED_SEED,
                paletteVersion = 2,
                useSameSeed = false,
                lightSeedColor = 0xFF336699.toInt(),
                darkSeedColor = 0xFF112233.toInt(),
            ),
            globalBackground = ThemeBackgrounds(
                light = ThemeBackground.image(image("global-light")),
                dark = ThemeBackground.image(image("global-dark")),
                useSameBackgroundImage = true,
                sharedBackgroundImageMode = ThemeMode.DARK,
            ),
            list = ConversationListVisuals(
                light = ConversationListAppearance(
                    rowBackgroundColor = customColor("#FF101010"),
                    rowBackgroundOpacity = 0.7f,
                    senderColor = customColor("#FF111111"),
                ),
                dark = ConversationListAppearance(
                    summaryColor = customColor("#FF222222"),
                ),
                backgrounds = ThemeBackgrounds(
                    light = ThemeBackground.image(image("list-light")),
                    dark = ThemeBackground.image(image("list-dark")),
                    useSameBackgroundImage = true,
                    sharedBackgroundImageMode = ThemeMode.DARK,
                ),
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
            colorSource = ThemeColorSourceOverrides(
                kind = ThemeColorSourceKind.SYSTEM_DYNAMIC,
                useSameSeed = ThemeToggleOverride.ON,
                lightSeedColor = 0xFF778899.toInt(),
            ),
            globalBackground = ThemeBackgroundOverrides(
                light = ThemeBackground.none(),
                dark = ThemeBackground.image(image("global-personal-dark")),
                sharing = sharing(useSame = true, ThemeMode.LIGHT),
            ),
            list = ConversationListOverrides(
                light = ConversationListAppearanceOverrides(
                    rowBackgroundColor = ThemeColorSelection.custom(
                        customColor("#FF334455"),
                    ),
                    rowBackgroundOpacity = 0.35f,
                    senderColor = ThemeColorSelection.inherit(),
                    background = ThemeBackground.none(),
                ),
                dark = ConversationListAppearanceOverrides(
                    summaryColor = ThemeColorSelection.custom(
                        customColor("#FF556677"),
                    ),
                ),
                backgroundSharing = sharing(useSame = false, ThemeMode.LIGHT),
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
        val publicInfo = ThemePublicInfo(
            author = "作者",
            description = "简介",
            source = "原作来源",
        )
        val theme = InstalledTheme(
            id = "persisted",
            displayName = "我的山茶",
            originalDisplayName = "山茶",
            publicInfo = publicInfo,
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
        assertEquals(publicInfo, decodedTheme.publicInfo)
        assertEquals(original, decodedTheme.original)
        val decodedOverrides = decodedTheme.overrides
        assertEquals(
            ThemeColorSourceOverrides(
                kind = ThemeColorSourceKind.SYSTEM_DYNAMIC,
                useSameSeed = ThemeToggleOverride.ON,
                lightSeedColor = 0xFF778899.toInt(),
            ),
            decodedOverrides.colorSource,
        )
        assertEquals(
            ThemeBackground.image(image("global-personal-dark")),
            decodedOverrides.globalBackground.dark,
        )
        assertEquals(
            ThemeBackground.none(),
            decodedOverrides.list.light.background,
        )
        assertEquals(
            0.35f,
            decodedOverrides.list.light.rowBackgroundOpacity,
        )
        assertEquals(
            ThemeBackground.image(image("personal-light")),
            decodedOverrides.detail.light.background,
        )
        assertEquals(ThemeBackground.none(), decodedOverrides.detail.dark.background)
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
        assertNull(decodedOverrides.detail.light.sentTextColor)
        assertEquals(
            ThemeColorSelection.custom(materialColor(MaterialColorRole.PRIMARY)),
            decodedOverrides.detail.dark.sentTextColor,
        )

        val effective = decodedTheme.effectiveVisuals()
        assertEquals(ThemeColorSourceKind.SYSTEM_DYNAMIC, effective.colorSource.kind)
        assertEquals(2, effective.colorSource.paletteVersion)
        assertTrue(effective.colorSource.useSameSeed)
        assertEquals(0xFF778899.toInt(), effective.colorSource.lightSeedColor)
        assertEquals(0xFF112233.toInt(), effective.colorSource.darkSeedColor)
        assertEquals(
            ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE),
            effective.resolveBackground(ThemeBackgroundScope.GLOBAL, ThemeMode.LIGHT),
        )
        assertEquals(
            ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE),
            effective.resolveBackground(ThemeBackgroundScope.GLOBAL, ThemeMode.DARK),
        )
        assertEquals(
            ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE),
            effective.resolveBackground(ThemeBackgroundScope.LIST, ThemeMode.LIGHT),
        )
        assertEquals(
            ResolvedThemeBackground(image("list-dark"), ThemeBackgroundOrigin.PAGE),
            effective.resolveBackground(ThemeBackgroundScope.LIST, ThemeMode.DARK),
        )
        assertEquals(
            ResolvedThemeBackground(image("personal-light"), ThemeBackgroundOrigin.PAGE),
            effective.resolveBackground(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT),
        )
        assertEquals(
            ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE),
            effective.resolveBackground(ThemeBackgroundScope.DETAIL, ThemeMode.DARK),
        )
        assertEquals(
            ThemeBackground.none(),
            effective.list.backgrounds.effectiveBackground(ThemeMode.LIGHT),
        )
        assertEquals(
            ThemeBackground.image(image("list-dark")),
            effective.list.backgrounds.effectiveBackground(ThemeMode.DARK),
        )
        assertEquals(0.35f, effective.list.light.rowBackgroundOpacity)
        assertEquals(
            customColor("#FF334455"),
            effective.list.light.rowBackgroundColor,
        )
        assertNull(effective.list.light.senderColor)
        assertEquals(
            customColor("#FF556677"),
            effective.list.dark.summaryColor,
        )
        assertEquals(
            customColor("#FF445566"),
            effective.detail.light.sentBubbleColor,
        )
        assertNull(effective.detail.light.receivedTextColor)
        assertFalse(effective.detail.tintFromBackgroundImage)
        assertEquals(
            setOf(
                image("global-light"),
                image("global-dark"),
                image("global-personal-dark"),
                image("list-light"),
                image("list-dark"),
                image("detail-light"),
                image("detail-dark"),
                image("personal-light"),
            ),
            decoded.referencedAssets(),
        )
    }

    @Test
    fun duplicateSharedInheritedBackgroundKeepsPerModeGlobalInheritance() {
        val source = installedTheme(
            id = "theme_a",
            installedAt = 100L,
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(image("day")),
                    dark = ThemeBackground.image(image("night")),
                ),
                list = ConversationListVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.inherit(),
                        dark = ThemeBackground.image(image("hidden-list")),
                    ),
                ),
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(image("hidden-detail")),
                        dark = ThemeBackground.inherit(),
                    ),
                ),
            ),
            overrides = ThemeOverrides(
                list = ConversationListOverrides(
                    backgroundSharing = sharing(useSame = true, ThemeMode.LIGHT),
                ),
                detail = ConversationDetailOverrides(
                    backgroundSharing = sharing(useSame = true, ThemeMode.DARK),
                ),
            ),
        )
        val library = libraryWith(source)

        val duplicated = library.duplicateTheme(
            themeId = "theme_a",
            newThemeId = "theme_copy",
            installedAt = 5000L,
            displayName = "副本",
        )
        val copied = duplicated.findTheme("theme_copy")!!
        val copiedVisuals = copied.effectiveVisuals()

        assertTrue(copied.original.list.backgrounds.useSameBackgroundImage)
        assertEquals(
            ThemeMode.LIGHT,
            copied.original.list.backgrounds.sharedBackgroundImageMode,
        )
        assertEquals(
            ThemeBackground.inherit(),
            copied.original.list.backgrounds.light,
        )
        assertEquals(
            ThemeBackground.inherit(),
            copied.original.list.backgrounds.dark,
        )
        assertEquals(
            ResolvedThemeBackground(image("day"), ThemeBackgroundOrigin.GLOBAL),
            copiedVisuals.resolveBackground(ThemeBackgroundScope.LIST, ThemeMode.LIGHT),
        )
        assertEquals(
            ResolvedThemeBackground(image("night"), ThemeBackgroundOrigin.GLOBAL),
            copiedVisuals.resolveBackground(ThemeBackgroundScope.LIST, ThemeMode.DARK),
        )

        assertTrue(copied.original.detail.backgrounds.useSameBackgroundImage)
        assertEquals(
            ThemeMode.DARK,
            copied.original.detail.backgrounds.sharedBackgroundImageMode,
        )
        assertEquals(
            ThemeBackground.inherit(),
            copied.original.detail.backgrounds.light,
        )
        assertEquals(
            ThemeBackground.inherit(),
            copied.original.detail.backgrounds.dark,
        )
        assertEquals(
            ResolvedThemeBackground(image("day"), ThemeBackgroundOrigin.GLOBAL),
            copiedVisuals.resolveBackground(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT),
        )
        assertEquals(
            ResolvedThemeBackground(image("night"), ThemeBackgroundOrigin.GLOBAL),
            copiedVisuals.resolveBackground(ThemeBackgroundScope.DETAIL, ThemeMode.DARK),
        )

        assertEquals(
            setOf(image("day"), image("night")),
            copied.referencedAssets(),
        )
        assertFalse(copied.referencedAssets().contains(image("hidden-list")))
        assertFalse(copied.referencedAssets().contains(image("hidden-detail")))
        assertTrue(library.referencedAssets().contains(image("hidden-list")))
        assertTrue(library.referencedAssets().contains(image("hidden-detail")))
    }

    @Test
    fun restoringLastColorSeedFallsBackToSystemColorAndCopyMatches() {
        val source = installedTheme(
            id = "theme_a",
            original = ThemeVisuals(colorSource = ThemeColorSource()),
            overrides = ThemeOverrides(
                colorSource = ThemeColorSourceOverrides(
                    kind = ThemeColorSourceKind.FIXED_SEED,
                    lightSeedColor = 0xFF112233.toInt(),
                ),
            ),
        )
        val library = libraryWith(source)
        assertEquals(
            ThemeColorSourceKind.FIXED_SEED,
            library.findTheme("theme_a")!!.effectiveVisuals().colorSource.kind,
        )

        val restored = library.restoreColorSeed("theme_a", ThemeMode.LIGHT)
        val restoredTheme = restored.findTheme("theme_a")!!
        val effective = restoredTheme.effectiveVisuals().colorSource
        assertEquals(ThemeColorSourceKind.SYSTEM_DYNAMIC, effective.kind)
        assertEquals(ThemeColorSourceKind.SYSTEM_DYNAMIC, restoredTheme.original.colorSource.kind)
        assertNull(effective.lightSeedColor)
        assertNull(effective.darkSeedColor)

        val adapter = moshi().adapter(ThemeLibrary::class.java)
        val reread = adapter.fromJson(adapter.toJson(restored))!!
        assertEquals(restored, reread)
        assertEquals(
            ThemeColorSourceKind.SYSTEM_DYNAMIC,
            reread.findTheme("theme_a")!!.effectiveVisuals().colorSource.kind,
        )

        val copied = restored.duplicateTheme(
            themeId = "theme_a",
            newThemeId = "theme_copy",
            installedAt = 6000L,
        ).findTheme("theme_copy")!!
        assertEquals(effective, copied.original.colorSource)

        val control = installedTheme(
            id = "theme_b",
            original = ThemeVisuals(colorSource = ThemeColorSource()),
            overrides = ThemeOverrides(
                colorSource = ThemeColorSourceOverrides(
                    kind = ThemeColorSourceKind.FIXED_SEED,
                    lightSeedColor = 0xFF112233.toInt(),
                    darkSeedColor = 0xFF445566.toInt(),
                ),
            ),
        )
        val controlRestored = libraryWith(control)
            .restoreColorSeed("theme_b", ThemeMode.LIGHT)
            .findTheme("theme_b")!!
            .effectiveVisuals()
            .colorSource
        assertEquals(ThemeColorSourceKind.FIXED_SEED, controlRestored.kind)
        assertNull(controlRestored.lightSeedColor)
        assertEquals(0xFF445566.toInt(), controlRestored.darkSeedColor)
    }

    @Test
    fun nonReservedThemeCannotDeclareBuiltinSource() {
        val forged = installedTheme(id = "custom").copy(source = ThemeSource.BUILTIN)
        assertThrows(IllegalArgumentException::class.java) {
            ThemeLibrary(installedThemes = listOf(forged)).normalized()
        }

        val adapter = moshi().adapter(ThemeLibrary::class.java)
        val decoded = adapter.fromJson(
            """
            {
              "schemaVersion": 1,
              "installedThemes": [
                {
                  "id": "custom",
                  "displayName": "伪造",
                  "source": "BUILTIN"
                }
              ]
            }
            """.trimIndent(),
        )!!
        assertThrows(IllegalArgumentException::class.java) {
            decoded.normalized()
        }

        val missingBuiltin = ThemeLibrary(
            installedThemes = listOf(installedTheme(id = "normal")),
        ).normalized()
        assertEquals(
            listOf(BUILTIN_THEME_ID, "normal"),
            missingBuiltin.installedThemes.map { it.id },
        )
    }

    @Test
    fun normalizeRejectsForgedBuiltinBeforeSanitizing() {
        val dirtyName = InstalledTheme.builtin().copy(
            displayName = "Pixel Text 默认\u0000",
            publicInfo = ThemePublicInfo(author = " \u0000 "),
        )
        assertThrows(IllegalArgumentException::class.java) {
            ThemeLibrary(installedThemes = listOf(dirtyName)).normalized()
        }

        val inheritedGlobal = InstalledTheme.builtin().copy(
            original = ThemeVisuals(globalBackground = ThemeBackgrounds()),
        )
        assertThrows(IllegalArgumentException::class.java) {
            ThemeLibrary(installedThemes = listOf(inheritedGlobal)).normalized()
        }

        val dirtyOverrides = InstalledTheme.builtin().copy(
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        receivedTextColor = ThemeColorSelection.custom(
                            customColor("#GGGGGGGG"),
                        ),
                        background = ThemeBackground.image(image("../evil")),
                    ),
                ),
            ),
        )
        assertThrows(IllegalArgumentException::class.java) {
            ThemeLibrary(installedThemes = listOf(dirtyOverrides)).normalized()
        }

        val validOverrides = InstalledTheme.builtin().copy(
            overrides = ThemeOverrides(
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        sentBubbleColor = ThemeColorSelection.custom(
                            customColor("#FF112233"),
                        ),
                    ),
                ),
            ),
        )
        assertThrows(IllegalArgumentException::class.java) {
            ThemeLibrary(installedThemes = listOf(validOverrides)).normalized()
        }

        val adapter = moshi().adapter(ThemeLibrary::class.java)
        val jsonForged = adapter.fromJson(
            """
            {
              "schemaVersion": 1,
              "installedThemes": [
                {
                  "id": "builtin",
                  "displayName": "Pixel Text 默认",
                  "source": "BUILTIN",
                  "original": {
                    "globalBackground": {}
                  }
                }
              ]
            }
            """.trimIndent(),
        )!!
        assertThrows(IllegalArgumentException::class.java) {
            jsonForged.normalized()
        }

        val validBuiltin = adapter.fromJson(
            """
            {
              "schemaVersion": 1,
              "installedThemes": [
                {
                  "id": "builtin",
                  "displayName": "Pixel Text 默认",
                  "source": "BUILTIN"
                }
              ]
            }
            """.trimIndent(),
        )!!
        assertEquals(
            listOf(BUILTIN_THEME_ID),
            validBuiltin.normalized().installedThemes.map { it.id },
        )
        assertEquals(
            InstalledTheme.builtin(),
            validBuiltin.normalized().findTheme(BUILTIN_THEME_ID),
        )
    }

    @Test
    fun effectiveVisualsDirectlyNormalizesGlobalColorAndOpacity() {
        val rawTheme = InstalledTheme(
            id = "theme_a",
            displayName = "直调",
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(),
                list = ConversationListVisuals(
                    light = ConversationListAppearance(rowBackgroundOpacity = 0.71f),
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.inherit(),
                        dark = ThemeBackground.inherit(),
                    ),
                ),
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.inherit(),
                        dark = ThemeBackground.inherit(),
                    ),
                ),
            ),
            overrides = ThemeOverrides(
                globalBackground = ThemeBackgroundOverrides(
                    light = ThemeBackground.inherit(),
                    dark = ThemeBackground.inherit(),
                ),
                colorSource = ThemeColorSourceOverrides(
                    kind = ThemeColorSourceKind.FIXED_SEED,
                ),
                list = ConversationListOverrides(
                    light = ConversationListAppearanceOverrides(
                        rowBackgroundOpacity = Float.NaN,
                    ),
                    backgroundSharing = sharing(useSame = true, ThemeMode.LIGHT),
                ),
            ),
        )
        val direct = rawTheme.effectiveVisuals()
        assertEquals(
            ThemeBackground.none(),
            direct.globalBackground.light,
        )
        assertEquals(
            ThemeBackground.none(),
            direct.globalBackground.dark,
        )
        assertEquals(
            ThemeBackground.inherit(),
            direct.list.backgrounds.light,
        )
        assertEquals(
            ThemeBackground.inherit(),
            direct.detail.backgrounds.light,
        )
        assertEquals(ThemeColorSourceKind.SYSTEM_DYNAMIC, direct.colorSource.kind)
        assertEquals(0.71f, direct.list.light.rowBackgroundOpacity)
        assertTrue(direct.list.backgrounds.useSameBackgroundImage)
        assertEquals(
            ThemeMode.LIGHT,
            direct.list.backgrounds.sharedBackgroundImageMode,
        )

        val viaNormalized = libraryWith(rawTheme).normalized()
            .findTheme("theme_a")!!.effectiveVisuals()
        assertEquals(ThemeBackground.none(), viaNormalized.globalBackground.light)
        assertEquals(ThemeBackground.none(), viaNormalized.globalBackground.dark)
        assertEquals(ThemeBackground.inherit(), viaNormalized.list.backgrounds.light)
        assertEquals(ThemeBackground.inherit(), viaNormalized.detail.backgrounds.light)
        assertEquals(ThemeColorSourceKind.SYSTEM_DYNAMIC, viaNormalized.colorSource.kind)
        assertEquals(0.71f, viaNormalized.list.light.rowBackgroundOpacity)
        assertTrue(viaNormalized.list.backgrounds.useSameBackgroundImage)
        assertEquals(
            ThemeMode.LIGHT,
            viaNormalized.list.backgrounds.sharedBackgroundImageMode,
        )

        val infiniteOpacity = rawTheme.copy(
            overrides = rawTheme.overrides.copy(
                list = rawTheme.overrides.list.copy(
                    light = ConversationListAppearanceOverrides(
                        rowBackgroundOpacity = Float.POSITIVE_INFINITY,
                    ),
                ),
            ),
        ).effectiveVisuals()
        assertEquals(0.71f, infiniteOpacity.list.light.rowBackgroundOpacity)

        val finiteOpacity = rawTheme.copy(
            overrides = rawTheme.overrides.copy(
                list = ConversationListOverrides(
                    light = ConversationListAppearanceOverrides(
                        rowBackgroundOpacity = 1.8f,
                    ),
                ),
            ),
        ).effectiveVisuals()
        assertEquals(1f, finiteOpacity.list.light.rowBackgroundOpacity)

        val invalidAuthorOpacity = rawTheme.copy(
            original = rawTheme.original.copy(
                list = rawTheme.original.list.copy(
                    light = ConversationListAppearance(rowBackgroundOpacity = Float.NaN),
                ),
            ),
            overrides = ThemeOverrides(),
        ).effectiveVisuals()
        assertEquals(
            DEFAULT_CONVERSATION_LIST_ROW_BACKGROUND_OPACITY,
            invalidAuthorOpacity.list.light.rowBackgroundOpacity,
        )

        val darkSeedControl = rawTheme.copy(
            overrides = ThemeOverrides(
                colorSource = ThemeColorSourceOverrides(
                    kind = ThemeColorSourceKind.FIXED_SEED,
                    darkSeedColor = 0xFF112233.toInt(),
                ),
            ),
        ).effectiveVisuals()
        assertEquals(ThemeColorSourceKind.FIXED_SEED, darkSeedControl.colorSource.kind)
        assertEquals(0xFF112233.toInt(), darkSeedControl.colorSource.darkSeedColor)

        val adapter = moshi().adapter(ThemeLibrary::class.java)
        val jsonGlobal = adapter.fromJson(
            """
            {
              "schemaVersion": 1,
              "installedThemes": [
                {
                  "id": "theme_json",
                  "displayName": "JSON",
                  "original": {
                    "globalBackground": {}
                  }
                }
              ]
            }
            """.trimIndent(),
        )!!.findTheme("theme_json")!!.effectiveVisuals()
        assertEquals(ThemeBackground.none(), jsonGlobal.globalBackground.light)
        assertEquals(ThemeBackground.none(), jsonGlobal.globalBackground.dark)
    }

    @Test
    fun duplicateSharedInheritAndNoneBackgroundsPreserveChoices() {
        val inherited = installedTheme(
            id = "theme_inherit",
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds.none(),
                list = ConversationListVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.inherit(),
                        dark = ThemeBackground.image(image("hidden-list")),
                    ),
                ),
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(image("hidden-detail")),
                        dark = ThemeBackground.inherit(),
                    ),
                ),
            ),
            overrides = ThemeOverrides(
                list = ConversationListOverrides(
                    backgroundSharing = sharing(useSame = true, ThemeMode.LIGHT),
                ),
                detail = ConversationDetailOverrides(
                    backgroundSharing = sharing(useSame = true, ThemeMode.DARK),
                ),
            ),
        )
        val inheritedCopy = libraryWith(inherited).duplicateTheme(
            themeId = "theme_inherit",
            newThemeId = "copy_inherit",
            installedAt = 100L,
        ).findTheme("copy_inherit")!!
        assertEquals(
            ThemeBackground.inherit(),
            inheritedCopy.original.list.backgrounds.light,
        )
        assertEquals(
            ThemeBackground.inherit(),
            inheritedCopy.original.list.backgrounds.dark,
        )
        assertEquals(
            ThemeBackground.inherit(),
            inheritedCopy.original.detail.backgrounds.light,
        )
        assertEquals(
            ThemeBackground.inherit(),
            inheritedCopy.original.detail.backgrounds.dark,
        )
        assertEquals(
            ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE),
            inheritedCopy.effectiveVisuals()
                .resolveBackground(ThemeBackgroundScope.LIST, ThemeMode.DARK),
        )
        assertEquals(setOf<ThemeImageReference>(), inheritedCopy.referencedAssets())
        assertFalse(inheritedCopy.referencedAssets().contains(image("hidden-list")))
        assertFalse(inheritedCopy.referencedAssets().contains(image("hidden-detail")))

        val none = installedTheme(
            id = "theme_none",
            original = ThemeVisuals(
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(image("day")),
                    dark = ThemeBackground.image(image("night")),
                ),
                list = ConversationListVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.none(),
                        dark = ThemeBackground.image(image("hidden-list-none")),
                    ),
                ),
                detail = ConversationDetailVisuals(
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(image("hidden-detail-none")),
                        dark = ThemeBackground.none(),
                    ),
                ),
            ),
            overrides = ThemeOverrides(
                list = ConversationListOverrides(
                    backgroundSharing = sharing(useSame = true, ThemeMode.LIGHT),
                ),
                detail = ConversationDetailOverrides(
                    backgroundSharing = sharing(useSame = true, ThemeMode.DARK),
                ),
            ),
        )
        val noneCopy = libraryWith(none).duplicateTheme(
            themeId = "theme_none",
            newThemeId = "copy_none",
            installedAt = 100L,
        ).findTheme("copy_none")!!
        assertEquals(ThemeBackground.none(), noneCopy.original.list.backgrounds.light)
        assertEquals(ThemeBackground.none(), noneCopy.original.list.backgrounds.dark)
        assertEquals(ThemeBackground.none(), noneCopy.original.detail.backgrounds.light)
        assertEquals(ThemeBackground.none(), noneCopy.original.detail.backgrounds.dark)
        assertEquals(
            ResolvedThemeBackground(null, ThemeBackgroundOrigin.NONE),
            noneCopy.effectiveVisuals()
                .resolveBackground(ThemeBackgroundScope.DETAIL, ThemeMode.LIGHT),
        )
        assertEquals(
            setOf(image("day"), image("night")),
            noneCopy.referencedAssets(),
        )
        assertFalse(noneCopy.referencedAssets().contains(image("hidden-list-none")))
        assertFalse(noneCopy.referencedAssets().contains(image("hidden-detail-none")))
    }

    @Test
    fun renameKeepsSupplementaryCodePointAtNameLimit() {
        val flower = "\uD83C\uDF3A"
        val alias = "x".repeat(63) + flower
        val library = libraryWith(installedTheme(id = "theme_a"))

        val renamed = library.renameTheme("theme_a", alias)
        val renamedTheme = renamed.findTheme("theme_a")!!
        assertEquals(alias, renamedTheme.displayName)
        assertEquals(64, renamedTheme.displayName.codePointCount(0, renamedTheme.displayName.length))

        val adapter = moshi().adapter(ThemeLibrary::class.java)
        assertEquals(renamed, adapter.fromJson(adapter.toJson(renamed)))

        val overLimit = library.renameTheme("theme_a", "x".repeat(64) + flower)
        assertEquals(
            "x".repeat(64),
            overLimit.findTheme("theme_a")!!.displayName,
        )
        val loneSurrogate = library.renameTheme("theme_a", "a\uD83Cb")
        assertEquals(
            "ab",
            loneSurrogate.findTheme("theme_a")!!.displayName,
        )
    }

    @Test
    fun publicTextAndReadingPlaceholderKeepSupplementaryCodePoints() {
        val flower = "\uD83C\uDF3A"
        val author = "x".repeat(63) + flower
        val description = "y".repeat(499) + flower
        val source = "z".repeat(255) + flower
        val placeholder = "p".repeat(39) + flower
        val theme = installedTheme(
            id = "theme_a",
            publicInfo = ThemePublicInfo(author, description, source),
        )
        val library = ThemeLibrary(
            readingPreferences = ReadingPreferences(inputPlaceholder = placeholder),
            installedThemes = listOf(InstalledTheme.builtin(), theme),
        ).normalized()
        val normalizedTheme = library.findTheme("theme_a")!!

        assertEquals(author, normalizedTheme.publicInfo.author)
        assertEquals(description, normalizedTheme.publicInfo.description)
        assertEquals(source, normalizedTheme.publicInfo.source)
        assertEquals(placeholder, library.readingPreferences.inputPlaceholder)

        val adapter = moshi().adapter(ThemeLibrary::class.java)
        assertEquals(library, adapter.fromJson(adapter.toJson(library)))

        val overLimit = ThemePublicInfo(
            author = "x".repeat(64) + flower,
            description = "y".repeat(500) + flower,
            source = "z".repeat(256) + flower,
        ).normalized()
        assertEquals("x".repeat(64), overLimit.author)
        assertEquals("y".repeat(500), overLimit.description)
        assertEquals("z".repeat(256), overLimit.source)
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
                  "id": "theme_good",
                  "displayName": "好主题",
                  "originalDisplayName": "好原名",
                  "publicInfo": {
                    "author": "作者",
                    "description": "简介",
                    "source": "来源"
                  },
                  "source": "CREATED",
                  "installedAt": 200,
                  "revision": 5,
                  "original": {
                    "globalBackground": {
                      "light": {
                        "kind": "IMAGE",
                        "image": {"assetId": "bg_good"}
                      },
                      "dark": {"kind": "NONE"}
                    },
                    "list": {
                      "light": {
                        "rowBackgroundColor": {
                          "type": "CUSTOM_ARGB",
                          "value": "#ff112233"
                        },
                        "rowBackgroundOpacity": 0.66
                      },
                      "backgrounds": {
                        "dark": {
                          "kind": "IMAGE",
                          "image": {"assetId": "bg_good_list"}
                        }
                      }
                    },
                    "detail": {
                      "light": {
                        "sentBubbleColor": {
                          "type": "CUSTOM_ARGB",
                          "value": "#ff445566"
                        }
                      }
                    }
                  },
                  "overrides": {
                    "detail": {
                      "dark": {
                        "sentTextColor": {
                          "kind": "CUSTOM",
                          "reference": {
                            "type": "MATERIAL_ROLE",
                            "value": "primary"
                          }
                        }
                      }
                    }
                  }
                },
                {
                  "id": "theme_bad",
                  "displayName": "坏\u0000主题",
                  "originalDisplayName": "原名",
                  "publicInfo": {
                    "author": "作者\u0000",
                    "description": " 简介 ",
                    "source": " 来源 "
                  },
                  "source": "CREATED",
                  "installedAt": 100,
                  "revision": 2,
                  "original": {
                    "globalBackground": {
                      "light": {
                        "kind": "IMAGE",
                        "image": {"assetId": "bg_bad_ok"}
                      },
                      "dark": {
                        "kind": "IMAGE",
                        "image": {"assetId": "sub/pic"}
                      }
                    },
                    "list": {
                      "light": {
                        "rowBackgroundColor": {
                          "type": "CUSTOM_ARGB",
                          "value": "#ff123456"
                        },
                        "rowBackgroundOpacity": 1.8
                      },
                      "backgrounds": {
                        "light": {
                          "kind": "IMAGE",
                          "image": {"assetId": "bg_list_bad_ok"}
                        },
                        "dark": {
                          "kind": "IMAGE",
                          "image": {"assetId": "sub/pic"}
                        }
                      }
                    },
                    "detail": {
                      "light": {
                        "sentBubbleColor": {
                          "type": "CUSTOM_ARGB",
                          "value": "#ff654321"
                        }
                      }
                    }
                  },
                  "overrides": {
                    "list": {
                      "light": {
                        "rowBackgroundColor": {
                          "kind": "CUSTOM",
                          "reference": {
                            "type": "CUSTOM_ARGB",
                            "value": "#ff998877"
                          }
                        },
                        "rowBackgroundOpacity": -0.2,
                        "background": {
                          "kind": "IMAGE",
                          "image": {"assetId": "sub/pic"}
                        }
                      }
                    },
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
            listOf(BUILTIN_THEME_ID, "theme_good", "theme_bad"),
            normalized.installedThemes.map { it.id },
        )
        assertEquals("theme_bad", normalized.activeThemeId)
        assertEquals(1.8f, normalized.readingPreferences.textScale)

        val good = normalized.findTheme("theme_good")!!
        assertEquals("好主题", good.displayName)
        assertEquals("好原名", good.originalDisplayName)
        assertEquals(
            ThemePublicInfo("作者", "简介", "来源"),
            good.publicInfo,
        )
        assertEquals(5L, good.revision)
        assertEquals(
            ThemeBackground.image(image("bg_good")),
            good.original.globalBackground.light,
        )
        assertEquals(
            customColor("#FF112233"),
            good.original.list.light.rowBackgroundColor,
        )
        assertEquals(0.66f, good.original.list.light.rowBackgroundOpacity)
        assertEquals(
            ThemeBackground.image(image("bg_good_list")),
            good.original.list.backgrounds.dark,
        )
        assertEquals(
            customColor("#FF445566"),
            good.original.detail.light.sentBubbleColor,
        )
        assertEquals(
            ThemeColorSelection.custom(materialColor(MaterialColorRole.PRIMARY)),
            good.overrides.detail.dark.sentTextColor,
        )

        val bad = normalized.findTheme("theme_bad")!!
        assertEquals("坏主题", bad.displayName)
        assertEquals("原名", bad.originalDisplayName)
        assertEquals(
            ThemePublicInfo("作者", "简介", "来源"),
            bad.publicInfo,
        )
        assertEquals(2L, bad.revision)
        assertEquals(
            ThemeBackground.image(image("bg_bad_ok")),
            bad.original.globalBackground.light,
        )
        assertEquals(
            ThemeBackground.none(),
            bad.original.globalBackground.dark,
        )
        assertEquals(
            customColor("#FF123456"),
            bad.original.list.light.rowBackgroundColor,
        )
        assertEquals(1f, bad.original.list.light.rowBackgroundOpacity)
        assertEquals(
            ThemeBackground.image(image("bg_list_bad_ok")),
            bad.original.list.backgrounds.light,
        )
        assertEquals(
            ThemeBackground.none(),
            bad.original.list.backgrounds.dark,
        )
        assertEquals(
            customColor("#FF654321"),
            bad.original.detail.light.sentBubbleColor,
        )
        assertEquals(
            ThemeColorSelection.custom(customColor("#FF998877")),
            bad.overrides.list.light.rowBackgroundColor,
        )
        assertEquals(0f, bad.overrides.list.light.rowBackgroundOpacity)
        assertNull(bad.overrides.list.light.background)
        assertNull(bad.overrides.detail.light.receivedTextColor)
        assertNull(bad.overrides.detail.light.background)
        assertEquals(
            setOf(
                image("bg_good"),
                image("bg_good_list"),
                image("bg_bad_ok"),
                image("bg_list_bad_ok"),
            ),
            normalized.referencedAssets(),
        )
    }

    @Test
    fun normalizeAddsMissingBuiltinAndRejectsInvalidOrForgedIds() {
        val theme = installedTheme(id = "theme_a", installedAt = 100L)
        val withoutBuiltin = ThemeLibrary(
            activeThemeId = "missing",
            installedThemes = listOf(theme),
        ).normalized()
        assertEquals(
            listOf(BUILTIN_THEME_ID, "theme_a"),
            withoutBuiltin.installedThemes.map { it.id },
        )
        assertEquals(BUILTIN_THEME_ID, withoutBuiltin.activeThemeId)
        assertEquals(theme, withoutBuiltin.findTheme("theme_a"))

        assertThrows(IllegalArgumentException::class.java) {
            ThemeLibrary(
                installedThemes = listOf(
                    InstalledTheme.builtin().copy(source = ThemeSource.CREATED),
                ),
            ).normalized()
        }
        assertThrows(IllegalArgumentException::class.java) {
            ThemeLibrary(
                installedThemes = listOf(theme, theme.copy(displayName = "重复")),
            ).normalized()
        }
        assertThrows(IllegalArgumentException::class.java) {
            ThemeLibrary(
                installedThemes = listOf(
                    InstalledTheme.builtin(),
                    theme.copy(id = " "),
                ),
            ).normalized()
        }
        assertThrows(IllegalArgumentException::class.java) {
            ThemeLibrary(
                installedThemes = listOf(
                    InstalledTheme.builtin().copy(
                        original = ThemeVisuals(
                            globalBackground = ThemeBackgrounds(
                                light = ThemeBackground.image(image("forged")),
                            ),
                        ),
                    ),
                ),
            ).normalized()
        }
    }

    private fun installedTheme(
        id: String,
        displayName: String = "主题 $id",
        originalDisplayName: String = displayName,
        publicInfo: ThemePublicInfo = ThemePublicInfo(),
        original: ThemeVisuals = ThemeVisuals(),
        overrides: ThemeOverrides = ThemeOverrides(),
        installedAt: Long = 0L,
        revision: Long = 0L,
    ): InstalledTheme = InstalledTheme(
        id = id,
        displayName = displayName,
        originalDisplayName = originalDisplayName,
        publicInfo = publicInfo,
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
