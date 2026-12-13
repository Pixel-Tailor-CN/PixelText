package vip.mystery0.pixel.text.domain.theme

import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeMigrationTest {

    @Test
    fun legacyReadingOnlyKeepsDefault() {
        val legacy = parseLegacy(
            """
            {
              "schemaVersion": 1,
              "conversationDetail": {
                "showSimInfo": false,
                "inputPlaceholder": "  回复短信  ",
                "textScale": 1.4
              }
            }
            """.trimIndent(),
        )

        val library = legacy.toInitialLibrary(
            id = "migrated_1",
            installedAt = 1000L,
        )

        assertFalse(legacy.hasVisualCustomization())
        assertEquals(listOf(BUILTIN_THEME_ID), library.installedThemes.map { it.id })
        assertEquals(BUILTIN_THEME_ID, library.activeThemeId)
        assertEquals(ThemeModePreference.FOLLOW_SYSTEM, library.appearanceMode)
        assertEquals(
            ReadingPreferences(
                showSimInfo = false,
                inputPlaceholder = "回复短信",
                textScale = 1.4f,
            ),
            library.readingPreferences,
        )
        assertTrue(library.referencedAssets().isEmpty())
    }

    @Test
    fun legacyVisualConfigMigratesToActiveInstalledThemeAndPreservesHiddenAssets() {
        val legacy = parseLegacy(
            """
            {
              "schemaVersion": 1,
              "conversationDetail": {
                "light": {
                  "sentBubbleColor": {
                    "type": "CUSTOM_ARGB",
                    "value": "#ff123456"
                  },
                  "backgroundImage": {"assetId": "bg_v1_l"}
                },
                "dark": {
                  "receivedTextColor": {
                    "type": "MATERIAL_ROLE",
                    "value": "primary"
                  },
                  "backgroundImage": {"assetId": "bg_v1_d"}
                },
                "useSameBackgroundImage": true,
                "sharedBackgroundImageMode": "LIGHT",
                "generateColorsFromBackgroundImage": true,
                "showSimInfo": false,
                "inputPlaceholder": "快捷输入",
                "textScale": 1.25
              }
            }
            """.trimIndent(),
        )

        assertTrue(legacy.hasVisualCustomization())
        val library = legacy.toInitialLibrary(
            id = "migrated_1",
            installedAt = 1000L,
        )

        assertEquals(
            listOf(BUILTIN_THEME_ID, "migrated_1"),
            library.installedThemes.map { it.id },
        )
        assertEquals("migrated_1", library.activeThemeId)
        val theme = library.findTheme("migrated_1")!!
        assertEquals(ThemeSource.MIGRATED, theme.source)
        assertEquals(MIGRATED_THEME_DISPLAY_NAME, theme.displayName)
        assertEquals(MIGRATED_THEME_DISPLAY_NAME, theme.originalDisplayName)
        assertEquals(1000L, theme.installedAt)
        assertEquals(0L, theme.revision)
        assertFalse(theme.hasVisualOverrides)
        assertEquals(ThemePublicInfo(), theme.publicInfo)

        val visuals = theme.original
        assertEquals(
            ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF123456"),
            visuals.detail.light.sentBubbleColor,
        )
        assertEquals(
            ThemeColorReference(ThemeColorType.MATERIAL_ROLE, "primary"),
            visuals.detail.dark.receivedTextColor,
        )
        assertNull(visuals.detail.light.receivedTextColor)
        assertEquals(
            ThemeColorSource(
                kind = ThemeColorSourceKind.SYSTEM_DYNAMIC,
                paletteVersion = 1,
            ),
            visuals.colorSource,
        )
        assertEquals(ThemeBackgrounds.none(), visuals.globalBackground)
        assertEquals(
            ThemeBackground.inherit(),
            visuals.list.backgrounds.light,
        )
        assertEquals(
            DEFAULT_CONVERSATION_LIST_ROW_BACKGROUND_OPACITY,
            visuals.list.light.rowBackgroundOpacity,
        )
        assertEquals(
            ThemeBackground.image(ThemeImageReference("bg_v1_l")),
            visuals.detail.backgrounds.light,
        )
        assertEquals(
            ThemeBackground.image(ThemeImageReference("bg_v1_d")),
            visuals.detail.backgrounds.dark,
        )
        assertTrue(visuals.detail.backgrounds.useSameBackgroundImage)
        assertEquals(
            ThemeMode.LIGHT,
            visuals.detail.backgrounds.sharedBackgroundImageMode,
        )
        assertTrue(visuals.detail.tintFromBackgroundImage)
        assertEquals(
            ReadingPreferences(
                showSimInfo = false,
                inputPlaceholder = "快捷输入",
                textScale = 1.25f,
            ),
            library.readingPreferences,
        )
        assertEquals(
            setOf(
                ThemeImageReference("bg_v1_l"),
                ThemeImageReference("bg_v1_d"),
            ),
            library.referencedAssets(),
        )

        val adapter = libraryAdapter()
        val json = adapter.toJson(library)
        val reread = adapter.fromJson(json)!!
        assertEquals(library, reread)
        assertEquals(
            listOf(BUILTIN_THEME_ID, "migrated_1"),
            reread.installedThemes.map { it.id },
        )
        assertEquals("migrated_1", reread.activeThemeId)
    }

    @Test
    fun legacyDefaultBackgroundStaysNone() {
        val legacy = parseLegacy(
            """
            {
              "schemaVersion": 1,
              "conversationDetail": {
                "light": {
                  "sentTextColor": {
                    "type": "CUSTOM_ARGB",
                    "value": "#ffabcdef"
                  }
                }
              }
            }
            """.trimIndent(),
        )

        val library = legacy.toInitialLibrary(id = "migrated", installedAt = 1L)
        val theme = library.findTheme("migrated")!!

        assertEquals(
            ThemeBackground.none(),
            theme.original.detail.backgrounds.light,
        )
        assertEquals(
            ThemeBackground.none(),
            theme.original.detail.backgrounds.dark,
        )
    }

    @Test
    fun legacyMalformedFieldsFallBackLocallyAndClampValues() {
        val legacy = parseLegacy(
            """
            {
              "schemaVersion": 1,
              "conversationDetail": {
                "light": {
                  "sentBubbleColor": {
                    "type": "CUSTOM_ARGB",
                    "value": "#ff11aa22"
                  },
                  "receivedBubbleColor": {
                    "type": "FUTURE_TYPE",
                    "value": "#FF000000"
                  },
                  "sentTextColor": {
                    "type": "CUSTOM_ARGB",
                    "value": "#123"
                  },
                  "backgroundImage": {"assetId": "bg_ok_1"}
                },
                "dark": {
                  "sentTextColor": {
                    "type": "MATERIAL_ROLE",
                    "value": "unknown_role"
                  },
                  "inputBackgroundColor": 42,
                  "backgroundImage": {"assetId": "../escape"}
                },
                "textScale": 9.5,
                "inputPlaceholder": "  ${"x".repeat(55)}  "
              }
            }
            """.trimIndent(),
        )

        val library = legacy.toInitialLibrary(id = "migrated", installedAt = 2L)
        val theme = library.findTheme("migrated")!!
        val detail = theme.original.detail

        assertEquals(
            ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF11AA22"),
            detail.light.sentBubbleColor,
        )
        assertNull(detail.light.receivedBubbleColor)
        assertNull(detail.light.sentTextColor)
        assertEquals(
            ThemeBackground.image(ThemeImageReference("bg_ok_1")),
            detail.backgrounds.light,
        )
        assertNull(detail.dark.sentTextColor)
        assertNull(detail.dark.inputBackgroundColor)
        assertEquals(ThemeBackground.none(), detail.backgrounds.dark)
        assertEquals(
            setOf(ThemeImageReference("bg_ok_1")),
            library.referencedAssets(),
        )
        assertEquals(1.8f, library.readingPreferences.textScale)
        assertEquals("x".repeat(40), library.readingPreferences.inputPlaceholder)

        val lowScale = parseLegacy(
            """
            {
              "schemaVersion": 1,
              "conversationDetail": {"textScale": 0.1}
            }
            """.trimIndent(),
        ).toInitialLibrary(id = "low", installedAt = 3L)
        assertEquals(0.85f, lowScale.readingPreferences.textScale)

        val nonFinite = ThemeConfiguration(
            conversationDetail = ConversationDetailThemeModule(
                textScale = Float.NaN,
            ),
        ).toInitialLibrary(id = "nan", installedAt = 4L)
        assertEquals(DEFAULT_CONVERSATION_DETAIL_TEXT_SCALE, nonFinite.readingPreferences.textScale)
        assertEquals(listOf(BUILTIN_THEME_ID), nonFinite.installedThemes.map { it.id })

        val infinite = ThemeConfiguration(
            conversationDetail = ConversationDetailThemeModule(
                textScale = Float.POSITIVE_INFINITY,
                inputPlaceholder = "   ",
            ),
        ).toInitialLibrary(id = "infinite", installedAt = 5L)
        assertEquals(DEFAULT_CONVERSATION_DETAIL_TEXT_SCALE, infinite.readingPreferences.textScale)
        assertEquals("", infinite.readingPreferences.inputPlaceholder)
    }

    @Test
    fun legacyPlaceholderKeepsSupplementaryCodePointAtLimit() {
        val flower = "\uD83C\uDF3A"
        val atLimit = "x".repeat(39) + flower
        val overLimit = "x".repeat(40) + flower
        val atLimitConfig = parseLegacy(
            """
            {
              "schemaVersion": 1,
              "conversationDetail": {
                "inputPlaceholder": "$atLimit"
              }
            }
            """.trimIndent(),
        )
        assertEquals(
            atLimit,
            atLimitConfig.toInitialLibrary(id = "at-limit", installedAt = 1L)
                .readingPreferences.inputPlaceholder,
        )

        val overLimitConfig = parseLegacy(
            """
            {
              "schemaVersion": 1,
              "conversationDetail": {
                "inputPlaceholder": "$overLimit"
              }
            }
            """.trimIndent(),
        )
        assertEquals(
            "x".repeat(40),
            overLimitConfig.toInitialLibrary(id = "over-limit", installedAt = 2L)
                .readingPreferences.inputPlaceholder,
        )
    }

    @Test
    fun legacyInitialLibraryRejectsBlankOrReservedId() {
        val legacy = parseLegacy(
            """
            {
              "schemaVersion": 1,
              "conversationDetail": {
                "textScale": 1.2
              }
            }
            """.trimIndent(),
        )

        assertThrows(IllegalArgumentException::class.java) {
            legacy.toInitialLibrary(id = " ", installedAt = 1L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            legacy.toInitialLibrary(id = BUILTIN_THEME_ID, installedAt = 1L)
        }
    }

    @Test
    fun legacyUnsupportedSchemaVersionIsRejectedExplicitly() {
        listOf(99, 0).forEach { version ->
            val legacy = parseLegacy(
                """
                {
                  "schemaVersion": $version,
                  "conversationDetail": {
                    "light": {
                      "sentBubbleColor": {
                        "type": "CUSTOM_ARGB",
                        "value": "#ff123456"
                      }
                    }
                  }
                }
                """.trimIndent(),
            )

            assertThrows(IllegalArgumentException::class.java) {
                legacy.toInitialLibrary(id = "migrated", installedAt = 1L)
            }
            assertThrows(IllegalArgumentException::class.java) {
                legacy.hasVisualCustomization()
            }
        }
    }

    @Test
    fun legacyOnlyTintFlagCreatesThemeButResidualSharedModeDoesNot() {
        val tintOnly = parseLegacy(
            """
            {
              "schemaVersion": 1,
              "conversationDetail": {
                "generateColorsFromBackgroundImage": true
              }
            }
            """.trimIndent(),
        )
        assertTrue(tintOnly.hasVisualCustomization())
        val tintLibrary = tintOnly.toInitialLibrary(id = "tint", installedAt = 1L)
        val tintTheme = tintLibrary.findTheme("tint")!!
        assertTrue(tintTheme.original.detail.tintFromBackgroundImage)
        assertEquals(
            ThemeBackground.none(),
            tintTheme.original.detail.backgrounds.light,
        )
        assertEquals("tint", tintLibrary.activeThemeId)

        val residualMode = parseLegacy(
            """
            {
              "schemaVersion": 1,
              "conversationDetail": {
                "useSameBackgroundImage": false,
                "sharedBackgroundImageMode": "DARK"
              }
            }
            """.trimIndent(),
        )
        assertFalse(residualMode.hasVisualCustomization())
        val residualLibrary = residualMode.toInitialLibrary(id = "residual", installedAt = 1L)
        assertEquals(listOf(BUILTIN_THEME_ID), residualLibrary.installedThemes.map { it.id })
        assertEquals(BUILTIN_THEME_ID, residualLibrary.activeThemeId)
    }

    private fun parseLegacy(json: String): ThemeConfiguration {
        val adapter = moshi().adapter(ThemeConfiguration::class.java)
        return checkNotNull(adapter.fromJson(json))
    }

    private fun libraryAdapter(): JsonAdapter<ThemeLibrary> =
        moshi().adapter(ThemeLibrary::class.java)

    private fun moshi(): Moshi = Moshi.Builder()
        .add(ThemeColorReferenceAdapter.FACTORY)
        .add(ThemeImageReferenceAdapter.FACTORY)
        .build()
}
