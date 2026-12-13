package vip.mystery0.pixel.text.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vip.mystery0.pixel.text.data.theme.toLegacyConfiguration
import vip.mystery0.pixel.text.domain.settings.ConversationSwipeAction
import vip.mystery0.pixel.text.domain.theme.ConversationDetailAppearanceOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailColors
import vip.mystery0.pixel.text.domain.theme.ConversationDetailOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationDetailVisuals
import vip.mystery0.pixel.text.domain.theme.ConversationListAppearance
import vip.mystery0.pixel.text.domain.theme.ConversationListAppearanceOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationListOverrides
import vip.mystery0.pixel.text.domain.theme.ConversationListVisuals
import vip.mystery0.pixel.text.domain.theme.InstalledTheme
import vip.mystery0.pixel.text.domain.theme.ReadingPreferences
import vip.mystery0.pixel.text.domain.theme.ThemeBackground
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundOrigin
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundSharingOverride
import vip.mystery0.pixel.text.domain.theme.ThemeBackgrounds
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorSelection
import vip.mystery0.pixel.text.domain.theme.ThemeColorSource
import vip.mystery0.pixel.text.domain.theme.ThemeColorSourceKind
import vip.mystery0.pixel.text.domain.theme.ThemeColorType
import vip.mystery0.pixel.text.domain.theme.ThemeConfiguration
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeLibrary
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemeModePreference
import vip.mystery0.pixel.text.domain.theme.ThemeOverrides
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals
import vip.mystery0.pixel.text.domain.theme.effectiveVisuals

class ThemeResolverTest {

    @Test
    fun resolveDefaultConversationDetailStyleWithoutAndroidContext() {
        val scheme = probeLightScheme()

        val style = resolveConversationDetailStyle(
            configuration = ThemeConfiguration(),
            mode = ThemeMode.LIGHT,
            colorScheme = scheme,
            highTextContrastEnabled = false,
        )

        assertEquals(scheme.onSurface, style.originalMessage.receivedTextColor)
        assertEquals(scheme.onSurface, style.originalMessage.sentTextColor)
        assertEquals(scheme.surfaceContainerHigh, style.originalMessage.receivedBubbleColor)
        assertEquals(scheme.surfaceContainerHigh, style.originalMessage.sentBubbleColor)
        assertEquals(scheme.surfaceContainer, style.inputArea.backgroundColor)
        assertEquals("", style.inputPlaceholder)
        assertFalse(style.customizationSuppressed)
    }

    @Test
    fun forcedDarkAndForcedLightIgnoreSystemMode() {
        assertEquals(
            ThemeMode.DARK,
            resolveThemeMode(ThemeModePreference.DARK, systemDark = false),
        )
        assertEquals(
            ThemeMode.LIGHT,
            resolveThemeMode(ThemeModePreference.LIGHT, systemDark = true),
        )
        assertEquals(
            ThemeMode.DARK,
            resolveThemeMode(ThemeModePreference.FOLLOW_SYSTEM, systemDark = true),
        )
        assertEquals(
            ThemeMode.LIGHT,
            resolveThemeMode(ThemeModePreference.FOLLOW_SYSTEM, systemDark = false),
        )

        val theme = InstalledTheme(
            id = "theme_modes",
            displayName = "Modes",
            original = ThemeVisuals(
                colorSource = ThemeColorSource(
                    kind = ThemeColorSourceKind.FIXED_SEED,
                    useSameSeed = false,
                    lightSeedColor = SEED_BLUE,
                    darkSeedColor = SEED_RED,
                ),
                detail = ConversationDetailVisuals(
                    light = ConversationDetailColors(
                        sentBubbleColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF224466"),
                    ),
                    dark = ConversationDetailColors(
                        sentBubbleColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF664422"),
                    ),
                ),
            ),
        )
        val forcedDarkLibrary = ThemeLibrary(
            activeThemeId = "theme_modes",
            appearanceMode = ThemeModePreference.DARK,
            installedThemes = listOf(InstalledTheme.builtin(), theme),
        )
        val darkResolved = resolveThemeRenderState(
            library = forcedDarkLibrary,
            systemDark = false,
            systemColorScheme = probeDarkScheme(),
            highTextContrastEnabled = false,
        )
        assertEquals(ThemeMode.DARK, darkResolved.mode)
        assertEquals(Color(0xFF664422), darkResolved.detailStyle.originalMessage.sentBubbleColor)
        assertTrue(darkResolved.globalColorScheme.surface.luminance() < 0.25f)

        val forcedLightLibrary = forcedDarkLibrary.copy(appearanceMode = ThemeModePreference.LIGHT)
        val lightResolved = resolveThemeRenderState(
            library = forcedLightLibrary,
            systemDark = true,
            systemColorScheme = probeLightScheme(),
            highTextContrastEnabled = false,
        )
        assertEquals(ThemeMode.LIGHT, lightResolved.mode)
        assertEquals(Color(0xFF224466), lightResolved.detailStyle.originalMessage.sentBubbleColor)
        assertTrue(lightResolved.globalColorScheme.surface.luminance() > 0.75f)
    }

    @Test
    fun generateMaterialColorSchemeProducesDeterministicDistinctLightAndDarkRoles() {
        val sentinel = Color(0xFFFF00FF)
        val sentinelFallback = allRolesMagentaScheme(sentinel)

        val blueLight = generateMaterialColorScheme(SEED_BLUE, ThemeMode.LIGHT, sentinelFallback)
        val blueDark = generateMaterialColorScheme(SEED_BLUE, ThemeMode.DARK, sentinelFallback)
        val redLight = generateMaterialColorScheme(SEED_RED, ThemeMode.LIGHT, sentinelFallback)
        val redDark = generateMaterialColorScheme(SEED_RED, ThemeMode.DARK, sentinelFallback)

        // 哨兵探针：确保 48 个角色无一遗漏，没有任何角色残留品红占位色。
        listOf(blueLight, blueDark, redLight, redDark).forEach { generated ->
            allSchemeRoles(generated).forEach { (roleName, color) ->
                assertNotEquals("role $roleName must not retain sentinel fallback", sentinel, color)
            }
        }

        // 明暗不变量与对比度保障
        assertTrue(blueLight.surface.luminance() > blueDark.surface.luminance())
        assertTrue(blueLight.background.luminance() > blueDark.background.luminance())
        assertTrue(blueLight.onSurface.luminance() < blueDark.onSurface.luminance())
        assertTrue(redLight.surface.luminance() > redDark.surface.luminance())

        listOf(blueLight, blueDark, redLight, redDark).forEach { scheme ->
            assertTrue(contrastRatio(scheme.onPrimary, scheme.primary) >= 4.5f)
            assertTrue(contrastRatio(scheme.onPrimaryContainer, scheme.primaryContainer) >= 4.5f)
            assertTrue(contrastRatio(scheme.onSecondary, scheme.secondary) >= 4.5f)
            assertTrue(contrastRatio(scheme.onSecondaryContainer, scheme.secondaryContainer) >= 4.5f)
            assertTrue(contrastRatio(scheme.onSurface, scheme.surface) >= 4.5f)
            assertTrue(contrastRatio(scheme.onError, scheme.error) >= 4.5f)
        }

        // 不同种子生成不同色系，蓝色主色偏蓝、红色主色偏红
        assertNotEquals(blueLight.primary, redLight.primary)
        assertNotEquals(blueLight.primaryContainer, redLight.primaryContainer)
        assertNotEquals(blueDark.primary, redDark.primary)
        assertTrue(blueLight.primary.blue > blueLight.primary.red)
        assertTrue(redLight.primary.red > redLight.primary.blue)

        // 确定性重复调用全部 48 角色一致
        assertColorSchemeEquals(
            blueLight,
            generateMaterialColorScheme(SEED_BLUE, ThemeMode.LIGHT, probeDarkScheme()),
        )
        assertColorSchemeEquals(
            redDark,
            generateMaterialColorScheme(SEED_RED, ThemeMode.DARK, probeLightScheme()),
        )

        // 独立常量校验（Material Color Utilities 1.14.0 SchemeTonalSpot 固定种子参考值）
        assertEquals(0xFF435E91.toInt(), blueLight.primary.toArgb())
        assertEquals(0xFFFFFFFF.toInt(), blueLight.onPrimary.toArgb())
        assertEquals(0xFFD8E2FF.toInt(), blueLight.primaryContainer.toArgb())
        assertEquals(0xFF2A4678.toInt(), blueLight.onPrimaryContainer.toArgb())
        assertEquals(0xFFF9F9FF.toInt(), blueLight.surface.toArgb())
        assertEquals(0xFF1A1B20.toInt(), blueLight.onSurface.toArgb())

        assertEquals(0xFFADC7FF.toInt(), blueDark.primary.toArgb())
        assertEquals(0xFF0F2F60.toInt(), blueDark.onPrimary.toArgb())
        assertEquals(0xFF2A4678.toInt(), blueDark.primaryContainer.toArgb())
        assertEquals(0xFFD8E2FF.toInt(), blueDark.onPrimaryContainer.toArgb())
        assertEquals(0xFF111318.toInt(), blueDark.surface.toArgb())
        assertEquals(0xFFE2E2E9.toInt(), blueDark.onSurface.toArgb())
    }

    @Test
    fun separatedAndSharedSeedsAndSystemColorChangesBehaveAsSpecified() {
        val sharedSeedVisuals = ThemeVisuals(
            colorSource = ThemeColorSource(
                kind = ThemeColorSourceKind.FIXED_SEED,
                useSameSeed = true,
                lightSeedColor = SEED_BLUE,
                darkSeedColor = SEED_RED,
            ),
        )
        val sharedLight = resolveGlobalColorScheme(
            visuals = sharedSeedVisuals,
            mode = ThemeMode.LIGHT,
            systemColorScheme = probeLightScheme(),
            highTextContrastEnabled = false,
        )
        val sharedDark = resolveGlobalColorScheme(
            visuals = sharedSeedVisuals,
            mode = ThemeMode.DARK,
            systemColorScheme = probeDarkScheme(),
            highTextContrastEnabled = false,
        )
        // 共用种子时暗黑也使用 lightSeedColor (BLUE)
        assertTrue(sharedLight.primary.blue > sharedLight.primary.red)
        assertTrue(sharedDark.primary.blue > sharedDark.primary.red)

        val separatedSeedVisuals = sharedSeedVisuals.copy(
            colorSource = sharedSeedVisuals.colorSource.copy(useSameSeed = false),
        )
        val separatedDark = resolveGlobalColorScheme(
            visuals = separatedSeedVisuals,
            mode = ThemeMode.DARK,
            systemColorScheme = probeDarkScheme(),
            highTextContrastEnabled = false,
        )
        // 分离种子时暗黑切到 darkSeedColor (RED)
        assertTrue(separatedDark.primary.red > separatedDark.primary.blue)
        assertNotEquals(sharedDark.primary, separatedDark.primary)

        // 系统动态色主题持续跟随系统颜色变化；固定种子主题不受系统壁纸色变化影响
        val systemA = probeLightScheme(primary = Color(0xFF006D3B), surfaceContainerHigh = Color(0xFFE2EBE4))
        val systemB = probeLightScheme(primary = Color(0xFF8B3DFF), surfaceContainerHigh = Color(0xFFEFE3FF))

        val dynamicStateA = resolveThemeRenderState(
            visuals = ThemeVisuals(),
            readingPreferences = ReadingPreferences(),
            mode = ThemeMode.LIGHT,
            systemColorScheme = systemA,
            highTextContrastEnabled = false,
        )
        val dynamicStateB = resolveThemeRenderState(
            visuals = ThemeVisuals(),
            readingPreferences = ReadingPreferences(),
            mode = ThemeMode.LIGHT,
            systemColorScheme = systemB,
            highTextContrastEnabled = false,
        )
        assertEquals(Color(0xFF006D3B), dynamicStateA.globalColorScheme.primary)
        assertEquals(Color(0xFF8B3DFF), dynamicStateB.globalColorScheme.primary)
        assertEquals(Color(0xFFE2EBE4), dynamicStateA.detailStyle.originalMessage.receivedBubbleColor)
        assertEquals(Color(0xFFEFE3FF), dynamicStateB.detailStyle.originalMessage.receivedBubbleColor)

        val fixedStateA = resolveThemeRenderState(
            visuals = sharedSeedVisuals,
            readingPreferences = ReadingPreferences(),
            mode = ThemeMode.LIGHT,
            systemColorScheme = systemA,
            highTextContrastEnabled = false,
        )
        val fixedStateB = resolveThemeRenderState(
            visuals = sharedSeedVisuals,
            readingPreferences = ReadingPreferences(),
            mode = ThemeMode.LIGHT,
            systemColorScheme = systemB,
            highTextContrastEnabled = false,
        )
        assertColorSchemeEquals(fixedStateA.globalColorScheme, fixedStateB.globalColorScheme)
    }

    @Test
    fun explicitInheritNoneSharedBackgroundAndMissingAssetFallback() {
        val bgGlobalLight = ThemeImageReference("bg_gl")
        val bgGlobalDark = ThemeImageReference("bg_gd")
        val bgDetailLight = ThemeImageReference("bg_dl")
        val bgDetailHiddenDark = ThemeImageReference("bg_dd_hidden")

        val visuals = ThemeVisuals(
            globalBackground = ThemeBackgrounds(
                light = ThemeBackground.image(bgGlobalLight),
                dark = ThemeBackground.image(bgGlobalDark),
            ),
            list = ConversationListVisuals(
                light = ConversationListAppearance(rowBackgroundOpacity = 0.72f),
                dark = ConversationListAppearance(rowBackgroundOpacity = 0.68f),
                backgrounds = ThemeBackgrounds(
                    light = ThemeBackground.inherit(),
                    dark = ThemeBackground.none(),
                ),
            ),
            detail = ConversationDetailVisuals(
                backgrounds = ThemeBackgrounds(
                    light = ThemeBackground.image(bgDetailLight),
                    dark = ThemeBackground.image(bgDetailHiddenDark),
                    useSameBackgroundImage = true,
                    sharedBackgroundImageMode = ThemeMode.LIGHT,
                ),
            ),
        )

        val allAvailable = resolveThemeRenderState(
            visuals = visuals,
            readingPreferences = ReadingPreferences(),
            mode = ThemeMode.LIGHT,
            systemColorScheme = probeLightScheme(),
            highTextContrastEnabled = false,
        )
        assertEquals(bgGlobalLight, allAvailable.listStyle.background.image)
        assertEquals(ThemeBackgroundOrigin.GLOBAL, allAvailable.listStyle.background.origin)
        assertTrue(allAvailable.listStyle.hasBackgroundImage)
        assertEquals(0.72f, allAvailable.listStyle.rowBackgroundOpacity, 0.001f)
        assertEquals(184, allAvailable.listStyle.rowBackgroundColor.toArgb() ushr 24)
        assertEquals(bgDetailLight, allAvailable.detailStyle.background.image)
        assertEquals(ThemeBackgroundOrigin.PAGE, allAvailable.detailStyle.background.origin)

        // 暗黑模式：列表显式无图（屏蔽 global dark 图），详情共图显示 light 图（隐藏 bg_dd_hidden）
        val darkAllAvailable = resolveThemeRenderState(
            visuals = visuals,
            readingPreferences = ReadingPreferences(),
            mode = ThemeMode.DARK,
            systemColorScheme = probeDarkScheme(),
            highTextContrastEnabled = false,
        )
        assertNull(darkAllAvailable.listStyle.background.image)
        assertEquals(ThemeBackgroundOrigin.NONE, darkAllAvailable.listStyle.background.origin)
        assertFalse(darkAllAvailable.listStyle.hasBackgroundImage)
        assertEquals(1f, darkAllAvailable.listStyle.rowBackgroundOpacity, 0.001f)
        assertEquals(1f, darkAllAvailable.listStyle.rowBackgroundColor.alpha, 0.001f)
        assertEquals(bgDetailLight, darkAllAvailable.detailStyle.background.image)

        // 缺图回退：列表继承全局图但全局图文件缺失 -> 列表退回无图且行底色保持安全不透明
        val missingAssets = resolveThemeRenderState(
            visuals = visuals,
            readingPreferences = ReadingPreferences(),
            mode = ThemeMode.LIGHT,
            systemColorScheme = probeLightScheme(),
            highTextContrastEnabled = false,
            isAssetAvailable = { ref -> ref != bgGlobalLight && ref != bgDetailLight },
        )
        assertNull(missingAssets.listStyle.background.image)
        assertEquals(ThemeBackgroundOrigin.NONE, missingAssets.listStyle.background.origin)
        assertFalse(missingAssets.listStyle.hasBackgroundImage)
        assertEquals(1f, missingAssets.listStyle.rowBackgroundOpacity, 0.001f)
        assertEquals(1f, missingAssets.listStyle.rowBackgroundColor.alpha, 0.001f)
        assertNull(missingAssets.detailStyle.background.image)
        assertEquals(ThemeBackgroundOrigin.NONE, missingAssets.detailStyle.background.origin)
    }

    @Test
    fun detailSeedOverridesGlobalOnlyInDetailAndFallsBackOnMissingAsset() {
        val bgDetail = ThemeImageReference("bg_detail")
        val visuals = ThemeVisuals(
            colorSource = ThemeColorSource(
                kind = ThemeColorSourceKind.FIXED_SEED,
                lightSeedColor = SEED_BLUE,
            ),
            globalBackground = ThemeBackgrounds(
                light = ThemeBackground.image(ThemeImageReference("bg_global")),
                dark = ThemeBackground.none(),
            ),
            detail = ConversationDetailVisuals(
                backgrounds = ThemeBackgrounds(
                    light = ThemeBackground.image(bgDetail),
                    dark = ThemeBackground.none(),
                ),
                tintFromBackgroundImage = true,
            ),
        )

        val withDetailTint = resolveThemeRenderState(
            visuals = visuals,
            readingPreferences = ReadingPreferences(),
            mode = ThemeMode.LIGHT,
            systemColorScheme = probeLightScheme(),
            highTextContrastEnabled = false,
            detailBackgroundSeedColor = SEED_GREEN,
        )
        // 全局/列表保持蓝色种子，仅详情页采用背景提取的绿色种子
        assertTrue(withDetailTint.globalColorScheme.primary.blue > withDetailTint.globalColorScheme.primary.red)
        assertTrue(withDetailTint.detailColorScheme.primary.green > withDetailTint.detailColorScheme.primary.blue)
        assertNotEquals(withDetailTint.globalColorScheme.primary, withDetailTint.detailColorScheme.primary)
        assertEquals(withDetailTint.globalColorScheme.onSurface, withDetailTint.listStyle.senderColor)
        assertEquals(withDetailTint.detailColorScheme.surfaceContainerHigh, withDetailTint.detailStyle.originalMessage.receivedBubbleColor)

        // 背景缺失时，即使传入了旧的局部取色种子，也必须回退到全局色系
        val missingDetailAsset = resolveThemeRenderState(
            visuals = visuals,
            readingPreferences = ReadingPreferences(),
            mode = ThemeMode.LIGHT,
            systemColorScheme = probeLightScheme(),
            highTextContrastEnabled = false,
            detailBackgroundSeedColor = SEED_GREEN,
            isAssetAvailable = { ref -> ref != bgDetail },
        )
        assertNull(missingDetailAsset.detailStyle.background.image)
        assertColorSchemeEquals(missingDetailAsset.globalColorScheme, missingDetailAsset.detailColorScheme)

        // 显式无图时，同样回退到全局色系
        val explicitNoneDetail = visuals.copy(
            detail = visuals.detail.copy(
                backgrounds = ThemeBackgrounds.none(),
            ),
        )
        val noneDetailState = resolveThemeRenderState(
            visuals = explicitNoneDetail,
            readingPreferences = ReadingPreferences(),
            mode = ThemeMode.LIGHT,
            systemColorScheme = probeLightScheme(),
            highTextContrastEnabled = false,
            detailBackgroundSeedColor = SEED_GREEN,
        )
        assertNull(noneDetailState.detailStyle.background.image)
        assertColorSchemeEquals(noneDetailState.globalColorScheme, noneDetailState.detailColorScheme)

        // 取色结果为空（失败或纯透明图）时回退全局色系
        val nullSeedState = resolveThemeRenderState(
            visuals = visuals,
            readingPreferences = ReadingPreferences(),
            mode = ThemeMode.LIGHT,
            systemColorScheme = probeLightScheme(),
            highTextContrastEnabled = false,
            detailBackgroundSeedColor = null,
        )
        assertEquals(bgDetail, nullSeedState.detailStyle.background.image)
        assertColorSchemeEquals(nullSeedState.globalColorScheme, nullSeedState.detailColorScheme)

        // 未开启背景取色时，即使传入旧种子也必须忽略并保持全局色系
        val disabledTintVisuals = visuals.copy(
            detail = visuals.detail.copy(tintFromBackgroundImage = false),
        )
        val disabledTintState = resolveThemeRenderState(
            visuals = disabledTintVisuals,
            readingPreferences = ReadingPreferences(),
            mode = ThemeMode.LIGHT,
            systemColorScheme = probeLightScheme(),
            highTextContrastEnabled = false,
            detailBackgroundSeedColor = SEED_GREEN,
        )
        assertEquals(bgDetail, disabledTintState.detailStyle.background.image)
        assertColorSchemeEquals(disabledTintState.globalColorScheme, disabledTintState.detailColorScheme)

        // 详情显式继承全局背景并开启取色时，允许局部取色仅在详情生效
        val inheritDetailVisuals = visuals.copy(
            detail = visuals.detail.copy(
                backgrounds = ThemeBackgrounds(
                    light = ThemeBackground.inherit(),
                    dark = ThemeBackground.none(),
                ),
                tintFromBackgroundImage = true,
            ),
        )
        val inheritTintState = resolveThemeRenderState(
            visuals = inheritDetailVisuals,
            readingPreferences = ReadingPreferences(),
            mode = ThemeMode.LIGHT,
            systemColorScheme = probeLightScheme(),
            highTextContrastEnabled = false,
            detailBackgroundSeedColor = SEED_GREEN,
        )
        assertEquals(ThemeImageReference("bg_global"), inheritTintState.detailStyle.background.image)
        assertEquals(ThemeBackgroundOrigin.GLOBAL, inheritTintState.detailStyle.background.origin)
        assertTrue(inheritTintState.detailColorScheme.primary.green > inheritTintState.detailColorScheme.primary.blue)
        assertNotEquals(inheritTintState.globalColorScheme.primary, inheritTintState.detailColorScheme.primary)
    }

    @Test
    fun highContrastSuppressesCustomizationsAndRestoresWhenDisabled() {
        val bgGlobal = ThemeImageReference("bg_hc_global")
        val bgList = ThemeImageReference("bg_hc_list")
        val bgDetail = ThemeImageReference("bg_hc_detail")
        val theme = InstalledTheme(
            id = "theme_hc",
            displayName = "Camellia",
            original = ThemeVisuals(
                colorSource = ThemeColorSource(
                    kind = ThemeColorSourceKind.FIXED_SEED,
                    lightSeedColor = SEED_RED,
                ),
                globalBackground = ThemeBackgrounds(light = ThemeBackground.image(bgGlobal)),
                list = ConversationListVisuals(
                    light = ConversationListAppearance(
                        rowBackgroundColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF223344"),
                        rowBackgroundOpacity = 0.65f,
                        senderColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF556677"),
                        summaryColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF778899"),
                        timestampColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF8899AA"),
                        unreadIndicatorColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF99AABB"),
                    ),
                    backgrounds = ThemeBackgrounds(light = ThemeBackground.image(bgList)),
                ),
                detail = ConversationDetailVisuals(
                    light = ConversationDetailColors(
                        receivedTextColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF111111"),
                        sentTextColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF222222"),
                        receivedBubbleColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FFEEEEEE"),
                        sentBubbleColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FFDDDDDD"),
                        inputBackgroundColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FFCCCCCC"),
                    ),
                    backgrounds = ThemeBackgrounds(light = ThemeBackground.image(bgDetail)),
                    tintFromBackgroundImage = true,
                ),
            ),
        )
        val reading = ReadingPreferences(
            showSimInfo = false,
            inputPlaceholder = "输入私密提示",
            textScale = 1.45f,
        )
        val library = ThemeLibrary(
            activeThemeId = "theme_hc",
            appearanceMode = ThemeModePreference.LIGHT,
            readingPreferences = reading,
            installedThemes = listOf(InstalledTheme.builtin(), theme),
        )
        val systemScheme = probeLightScheme(
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF000000),
            primary = Color(0xFF003399),
        )

        val suppressed = resolveThemeRenderState(
            library = library,
            systemDark = false,
            systemColorScheme = systemScheme,
            highTextContrastEnabled = true,
            detailBackgroundSeedColor = SEED_GREEN,
        )
        assertColorSchemeEquals(systemScheme, suppressed.globalColorScheme)
        assertColorSchemeEquals(systemScheme, suppressed.detailColorScheme)
        assertTrue(suppressed.highTextContrastEnabled)
        assertTrue(suppressed.listStyle.customizationSuppressed)
        assertTrue(suppressed.detailStyle.customizationSuppressed)
        assertNull(suppressed.listStyle.background.image)
        assertFalse(suppressed.listStyle.hasBackgroundImage)
        assertEquals(1f, suppressed.listStyle.rowBackgroundOpacity, 0.001f)
        assertEquals(systemScheme.surface, suppressed.listStyle.rowBackgroundColor)
        assertEquals(systemScheme.onSurface, suppressed.listStyle.senderColor)
        assertEquals(systemScheme.onSurface, suppressed.listStyle.unreadSummaryColor)
        assertEquals(systemScheme.onSurface, suppressed.listStyle.readSummaryColor)
        assertEquals(systemScheme.primary, suppressed.listStyle.unreadTimestampColor)
        assertEquals(systemScheme.onSurface, suppressed.listStyle.readTimestampColor)
        assertEquals(systemScheme.error, suppressed.listStyle.unreadIndicatorColor)
        assertNull(suppressed.detailStyle.background.image)
        assertEquals(systemScheme.onSurface, suppressed.detailStyle.originalMessage.receivedTextColor)
        assertEquals(systemScheme.onSurface, suppressed.detailStyle.originalMessage.sentTextColor)
        assertEquals(systemScheme.surface, suppressed.detailStyle.originalMessage.receivedBubbleColor)
        assertEquals(systemScheme.surface, suppressed.detailStyle.originalMessage.sentBubbleColor)
        assertEquals(systemScheme.surface, suppressed.detailStyle.inputArea.backgroundColor)
        // 阅读偏好必须继续生效
        assertFalse(suppressed.detailStyle.showSimInfo)
        assertEquals("输入私密提示", suppressed.detailStyle.inputPlaceholder)
        assertEquals(1.45f, suppressed.detailStyle.textScale, 0.001f)

        // 关闭高对比度后全部定制自动恢复，底层库配置完整未变
        val restored = resolveThemeRenderState(
            library = library,
            systemDark = false,
            systemColorScheme = systemScheme,
            highTextContrastEnabled = false,
            detailBackgroundSeedColor = SEED_GREEN,
        )
        assertFalse(restored.highTextContrastEnabled)
        assertFalse(restored.listStyle.customizationSuppressed)
        assertFalse(restored.detailStyle.customizationSuppressed)
        assertEquals(bgList, restored.listStyle.background.image)
        assertEquals(0.65f, restored.listStyle.rowBackgroundOpacity, 0.001f)
        assertEquals(Color(0xFF556677), restored.listStyle.senderColor)
        assertEquals(Color(0xFF778899), restored.listStyle.unreadSummaryColor)
        assertEquals(Color(0xFF778899), restored.listStyle.readSummaryColor)
        assertEquals(Color(0xFF8899AA), restored.listStyle.unreadTimestampColor)
        assertEquals(Color(0xFF8899AA), restored.listStyle.readTimestampColor)
        assertEquals(Color(0xFF99AABB), restored.listStyle.unreadIndicatorColor)
        assertEquals(bgDetail, restored.detailStyle.background.image)
        assertEquals(Color(0xFF111111), restored.detailStyle.originalMessage.receivedTextColor)
        assertEquals(Color(0xFF222222), restored.detailStyle.originalMessage.sentTextColor)
        assertEquals(Color(0xFFEEEEEE), restored.detailStyle.originalMessage.receivedBubbleColor)
        assertEquals(Color(0xFFDDDDDD), restored.detailStyle.originalMessage.sentBubbleColor)
        assertEquals(Color(0xFFCCCCCC), restored.detailStyle.inputArea.backgroundColor)
        assertTrue(restored.detailColorScheme.primary.green > restored.detailColorScheme.primary.blue)
        assertTrue(restored.globalColorScheme.primary.red > restored.globalColorScheme.primary.blue)
    }

    @Test
    fun readingPreferencesDecoupledAcrossThemeSwitchAndSyntheticPreview() {
        val reading = ReadingPreferences(
            showSimInfo = false,
            inputPlaceholder = "私人自定义提示",
            textScale = 1.55f,
        )
        val themeA = InstalledTheme(
            id = "theme_a",
            displayName = "A",
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    light = ConversationDetailColors(
                        sentBubbleColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF112233"),
                    ),
                ),
            ),
        )
        val themeB = InstalledTheme(
            id = "theme_b",
            displayName = "B",
            original = ThemeVisuals(
                detail = ConversationDetailVisuals(
                    light = ConversationDetailColors(
                        sentBubbleColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF445566"),
                    ),
                ),
            ),
        )
        val libraryA = ThemeLibrary(
            activeThemeId = "theme_a",
            readingPreferences = reading,
            installedThemes = listOf(InstalledTheme.builtin(), themeA, themeB),
        )
        val libraryB = libraryA.withActiveTheme("theme_b")

        val stateA = resolveThemeRenderState(
            library = libraryA,
            systemDark = false,
            systemColorScheme = probeLightScheme(),
            highTextContrastEnabled = false,
        )
        val stateB = resolveThemeRenderState(
            library = libraryB,
            systemDark = false,
            systemColorScheme = probeLightScheme(),
            highTextContrastEnabled = false,
        )

        assertEquals(Color(0xFF112233), stateA.detailStyle.originalMessage.sentBubbleColor)
        assertEquals(Color(0xFF445566), stateB.detailStyle.originalMessage.sentBubbleColor)
        assertFalse(stateA.detailStyle.showSimInfo)
        assertFalse(stateB.detailStyle.showSimInfo)
        assertEquals("私人自定义提示", stateA.detailStyle.inputPlaceholder)
        assertEquals("私人自定义提示", stateB.detailStyle.inputPlaceholder)
        assertEquals(1.55f, stateA.detailStyle.textScale, 0.001f)
        assertEquals(1.55f, stateB.detailStyle.textScale, 0.001f)

        // 显式传入默认 ReadingPreferences() 时解析结果使用默认偏好值，不继承 library 的私人提示与缩放
        val syntheticDefaultPreview = resolveThemeRenderState(
            visuals = themeB.effectiveVisuals(),
            readingPreferences = ReadingPreferences(),
            mode = ThemeMode.LIGHT,
            systemColorScheme = probeLightScheme(),
            highTextContrastEnabled = false,
            defaultInputPlaceholder = "Type a message…",
        )
        assertTrue(syntheticDefaultPreview.detailStyle.showSimInfo)
        assertEquals("Type a message…", syntheticDefaultPreview.detailStyle.inputPlaceholder)
        assertEquals(1.0f, syntheticDefaultPreview.detailStyle.textScale, 0.001f)
    }

    @Test
    fun listStyleSafeOpaqueWithoutImageAndSwipeLayerNeverOccludesOrBleedsThrough() {
        val bgList = ThemeImageReference("bg_list")
        val scheme = probeLightScheme(
            surface = Color(0xFFFCFCFF),
            secondaryContainer = Color(0xFFD7E3F7),
            onSecondaryContainer = Color(0xFF101C2B),
            primaryContainer = Color(0xFFD6E3FF),
            onPrimaryContainer = Color(0xFF001B3E),
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
        )

        val withBgVisuals = ThemeVisuals(
            list = ConversationListVisuals(
                light = ConversationListAppearance(
                    rowBackgroundColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FFF0F4F8"),
                    rowBackgroundOpacity = 0.80f,
                    senderColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF102030"),
                    summaryColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF304050"),
                    timestampColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF506070"),
                    unreadIndicatorColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FFD32F2F"),
                ),
                backgrounds = ThemeBackgrounds(light = ThemeBackground.image(bgList)),
            ),
        )
        val withBgStyle = resolveConversationListStyle(
            visuals = withBgVisuals,
            mode = ThemeMode.LIGHT,
            colorScheme = scheme,
            highTextContrastEnabled = false,
        )
        assertTrue(withBgStyle.hasBackgroundImage)
        assertEquals(0.80f, withBgStyle.rowBackgroundOpacity, 0.001f)
        assertEquals(204, withBgStyle.rowBackgroundColor.toArgb() ushr 24)
        assertEquals(1f, withBgStyle.opaqueRowBackgroundColor.alpha, 0.001f)
        assertEquals(Color(0xFFF0F4F8), withBgStyle.opaqueRowBackgroundColor)
        assertEquals(Color(0xFF102030), withBgStyle.senderColor)
        assertEquals(Color(0xFF304050), withBgStyle.unreadSummaryColor)
        assertEquals(Color(0xFF304050), withBgStyle.readSummaryColor)
        assertEquals(Color(0xFF506070), withBgStyle.unreadTimestampColor)
        assertEquals(Color(0xFF506070), withBgStyle.readTimestampColor)
        assertEquals(scheme.secondaryContainer, withBgStyle.selectedRowBackgroundColor)
        assertEquals(1f, withBgStyle.selectedRowBackgroundColor.alpha, 0.001f)
        assertEquals(scheme.onSecondaryContainer, withBgStyle.selectedRowContentColor)
        assertEquals(Color(0xFFD32F2F), withBgStyle.unreadIndicatorColor)

        // 静止态与阈值边界：offset < 1f 时背景完全透明（不遮挡壁纸），前景保持 0.80f (204) 半透明底色
        val subThresholdSwipe = resolveConversationSwipeLayerSpec(
            swipeOffsetPx = 0.5f,
            action = ConversationSwipeAction.DELETE,
            colorScheme = scheme,
            listStyle = withBgStyle,
            rampStartPx = 8f,
            rampEndPx = 40f,
        )
        assertFalse(subThresholdSwipe.isSwiping)
        assertFalse(subThresholdSwipe.drawBackground)
        assertEquals(Color.Transparent, subThresholdSwipe.containerColor)
        assertEquals(204, subThresholdSwipe.foregroundRowColor.toArgb() ushr 24)

        val boundarySwipe = resolveConversationSwipeLayerSpec(
            swipeOffsetPx = 1f,
            action = ConversationSwipeAction.DELETE,
            colorScheme = scheme,
            listStyle = withBgStyle,
            rampStartPx = 8f,
            rampEndPx = 40f,
        )
        assertTrue(boundarySwipe.isSwiping)
        assertTrue(boundarySwipe.drawBackground)
        assertEquals(0, boundarySwipe.containerColor.toArgb() ushr 24)
        assertEquals(withBgStyle.opaqueRowBackgroundColor, boundarySwipe.foregroundRowColor)

        // 负方向 DELETE：仅露出区绘制容器色，且前景行临时变为不透明实色打底
        val activeDeleteSwipe = resolveConversationSwipeLayerSpec(
            swipeOffsetPx = -48f,
            action = ConversationSwipeAction.DELETE,
            colorScheme = scheme,
            listStyle = withBgStyle,
            rampStartPx = 8f,
            rampEndPx = 40f,
        )
        assertTrue(activeDeleteSwipe.isSwiping)
        assertTrue(activeDeleteSwipe.drawBackground)
        assertEquals(48f, activeDeleteSwipe.exposedWidthPx, 0.001f)
        assertEquals(scheme.errorContainer, activeDeleteSwipe.containerColor)
        assertEquals(scheme.onErrorContainer, activeDeleteSwipe.contentColor)
        assertEquals(1f, activeDeleteSwipe.foregroundRowColor.alpha, 0.001f)
        assertEquals(withBgStyle.opaqueRowBackgroundColor, activeDeleteSwipe.foregroundRowColor)

        // 正方向 ARCHIVE 与 TOGGLE_READ 中段 ramp 对照，以及 NONE 动作关闭背景绘制
        val activeArchiveSwipe = resolveConversationSwipeLayerSpec(
            swipeOffsetPx = 56f,
            action = ConversationSwipeAction.ARCHIVE,
            colorScheme = scheme,
            listStyle = withBgStyle,
            rampStartPx = 8f,
            rampEndPx = 40f,
        )
        assertTrue(activeArchiveSwipe.isSwiping)
        assertTrue(activeArchiveSwipe.drawBackground)
        assertEquals(56f, activeArchiveSwipe.exposedWidthPx, 0.001f)
        assertEquals(scheme.primaryContainer, activeArchiveSwipe.containerColor)
        assertEquals(scheme.onPrimaryContainer, activeArchiveSwipe.contentColor)
        assertEquals(withBgStyle.opaqueRowBackgroundColor, activeArchiveSwipe.foregroundRowColor)

        val midRampToggleRead = resolveConversationSwipeLayerSpec(
            swipeOffsetPx = 24f,
            action = ConversationSwipeAction.TOGGLE_READ,
            colorScheme = scheme,
            listStyle = withBgStyle,
            rampStartPx = 8f,
            rampEndPx = 40f,
        )
        assertTrue(midRampToggleRead.drawBackground)
        assertEquals(128, midRampToggleRead.containerColor.toArgb() ushr 24)
        assertEquals(128, midRampToggleRead.contentColor.toArgb() ushr 24)
        assertEquals(withBgStyle.opaqueRowBackgroundColor, midRampToggleRead.foregroundRowColor)

        val noneActionSwipe = resolveConversationSwipeLayerSpec(
            swipeOffsetPx = 32f,
            action = ConversationSwipeAction.NONE,
            colorScheme = scheme,
            listStyle = withBgStyle,
            rampStartPx = 8f,
            rampEndPx = 40f,
        )
        assertFalse(noneActionSwipe.isSwiping)
        assertFalse(noneActionSwipe.drawBackground)
        assertEquals(Color.Transparent, noneActionSwipe.containerColor)
        assertEquals(204, noneActionSwipe.foregroundRowColor.toArgb() ushr 24)

        // 无图时（即使主题配置了 0.80f 或半透明行色），行底色强制安全不透明
        val noBgVisuals = withBgVisuals.copy(
            list = withBgVisuals.list.copy(
                light = withBgVisuals.list.light.copy(
                    rowBackgroundColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#80F0F4F8"),
                    rowBackgroundOpacity = 0.80f,
                ),
                backgrounds = ThemeBackgrounds.none(),
            ),
        )
        val noBgStyle = resolveConversationListStyle(
            visuals = noBgVisuals,
            mode = ThemeMode.LIGHT,
            colorScheme = scheme,
            highTextContrastEnabled = false,
        )
        assertFalse(noBgStyle.hasBackgroundImage)
        assertEquals(1f, noBgStyle.rowBackgroundOpacity, 0.001f)
        assertEquals(1f, noBgStyle.rowBackgroundColor.alpha, 0.001f)
    }

    @Test
    fun pickerDefaultColorsMatchEffectiveRenderedDetailStyle() {
        // 探针：确保 surfaceVariant 与 surfaceContainerHigh / surfaceContainer 明显不同，杀死旧不一致回归
        val probeScheme = probeLightScheme(
            onSurface = Color(0xFF112233),
            surfaceVariant = Color(0xFFAA1122),
            surfaceContainerHigh = Color(0xFF334455),
            surfaceContainer = Color(0xFF667788),
        )

        val pickerDefaults = resolveConversationDetailDefaultColors(
            colorScheme = probeScheme,
            highTextContrastEnabled = false,
        )
        val renderedStyle = resolveConversationDetailStyle(
            visuals = ThemeVisuals(),
            readingPreferences = ReadingPreferences(),
            mode = ThemeMode.LIGHT,
            colorScheme = probeScheme,
            highTextContrastEnabled = false,
        )

        assertEquals(Color(0xFF334455), pickerDefaults.bubbleColor)
        assertEquals(Color(0xFF667788), pickerDefaults.inputBackgroundColor)
        assertEquals(Color(0xFF112233), pickerDefaults.textColor)
        assertEquals(pickerDefaults.textColor, renderedStyle.originalMessage.receivedTextColor)
        assertEquals(pickerDefaults.textColor, renderedStyle.originalMessage.sentTextColor)
        assertEquals(pickerDefaults.bubbleColor, renderedStyle.originalMessage.receivedBubbleColor)
        assertEquals(pickerDefaults.bubbleColor, renderedStyle.originalMessage.sentBubbleColor)
        assertEquals(pickerDefaults.inputBackgroundColor, renderedStyle.inputArea.backgroundColor)
    }

    @Test
    fun effectiveVisualsAndRenderStateResolveOverridesInLightAndDarkAndMatchLegacyDetail() {
        val bgGlobalLight = ThemeImageReference("bg_sync_global_light")
        val bgGlobalDark = ThemeImageReference("bg_sync_global_dark")
        val bgDetailLight = ThemeImageReference("bg_sync_detail_light")
        val bgDetailHiddenDark = ThemeImageReference("bg_sync_detail_dark_hidden")
        val theme = InstalledTheme(
            id = "theme_sync",
            displayName = "Sync",
            original = ThemeVisuals(
                colorSource = ThemeColorSource(
                    kind = ThemeColorSourceKind.FIXED_SEED,
                    useSameSeed = false,
                    lightSeedColor = SEED_BLUE,
                    darkSeedColor = SEED_RED,
                ),
                globalBackground = ThemeBackgrounds(
                    light = ThemeBackground.image(bgGlobalLight),
                    dark = ThemeBackground.image(bgGlobalDark),
                ),
                list = ConversationListVisuals(
                    light = ConversationListAppearance(
                        rowBackgroundOpacity = 0.72f,
                        senderColor = ThemeColorReference(ThemeColorType.MATERIAL_ROLE, "primary"),
                        summaryColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FFAAAAAA"),
                    ),
                    dark = ConversationListAppearance(
                        rowBackgroundOpacity = 0.65f,
                        senderColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FFCCCCCC"),
                    ),
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.inherit(),
                        dark = ThemeBackground.inherit(),
                    ),
                ),
                detail = ConversationDetailVisuals(
                    light = ConversationDetailColors(
                        sentBubbleColor = ThemeColorReference(ThemeColorType.MATERIAL_ROLE, "primary_container"),
                    ),
                    dark = ConversationDetailColors(
                        receivedTextColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF223344"),
                        sentTextColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FFEFEFEF"),
                    ),
                    backgrounds = ThemeBackgrounds(
                        light = ThemeBackground.image(bgDetailLight),
                        dark = ThemeBackground.image(bgDetailHiddenDark),
                    ),
                    tintFromBackgroundImage = true,
                ),
            ),
            overrides = ThemeOverrides(
                list = ConversationListOverrides(
                    light = ConversationListAppearanceOverrides(
                        rowBackgroundOpacity = 0.80f,
                        summaryColor = ThemeColorSelection.custom(
                            ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#FF334455"),
                        ),
                    ),
                ),
                detail = ConversationDetailOverrides(
                    light = ConversationDetailAppearanceOverrides(
                        sentBubbleColor = ThemeColorSelection.inherit(),
                    ),
                    backgroundSharing = ThemeBackgroundSharingOverride(
                        useSameBackgroundImage = true,
                        sharedBackgroundImageMode = ThemeMode.LIGHT,
                    ),
                ),
            ),
        )
        val reading = ReadingPreferences(
            showSimInfo = false,
            inputPlaceholder = "草稿一致",
            textScale = 1.2f,
        )
        val lightLibrary = ThemeLibrary(
            activeThemeId = "theme_sync",
            appearanceMode = ThemeModePreference.LIGHT,
            readingPreferences = reading,
            installedThemes = listOf(InstalledTheme.builtin(), theme),
        )
        val lightSystem = probeLightScheme()
        val lightPersisted = resolveThemeRenderState(
            library = lightLibrary,
            systemDark = true,
            systemColorScheme = lightSystem,
            highTextContrastEnabled = false,
            detailBackgroundSeedColor = SEED_GREEN,
            defaultInputPlaceholder = "Type a message…",
        )
        val lightDraft = resolveThemeRenderState(
            visuals = theme.effectiveVisuals(),
            readingPreferences = reading,
            mode = ThemeMode.LIGHT,
            systemColorScheme = lightSystem,
            highTextContrastEnabled = false,
            detailBackgroundSeedColor = SEED_GREEN,
            defaultInputPlaceholder = "Type a message…",
        )
        // 日间模式独立断言：强亮忽略 systemDark、全局蓝色种子、详情绿色背景取色、个人摘要与不透明度覆盖作者、详情 inherit 覆盖掉 primary_container
        assertEquals(ThemeMode.LIGHT, lightPersisted.mode)
        assertEquals(Color(0xFF435E91), lightPersisted.globalColorScheme.primary)
        assertTrue(lightPersisted.detailColorScheme.primary.green > lightPersisted.detailColorScheme.primary.blue)
        assertNotEquals(lightPersisted.globalColorScheme.primary, lightPersisted.detailColorScheme.primary)
        assertEquals(bgGlobalLight, lightPersisted.listStyle.background.image)
        assertEquals(ThemeBackgroundOrigin.GLOBAL, lightPersisted.listStyle.background.origin)
        assertEquals(0.80f, lightPersisted.listStyle.rowBackgroundOpacity, 0.001f)
        assertEquals(204, lightPersisted.listStyle.rowBackgroundColor.toArgb() ushr 24)
        assertEquals(Color(0xFF435E91), lightPersisted.listStyle.senderColor)
        assertEquals(Color(0xFF334455), lightPersisted.listStyle.unreadSummaryColor)
        assertEquals(Color(0xFF334455), lightPersisted.listStyle.readSummaryColor)
        assertEquals(bgDetailLight, lightPersisted.detailStyle.background.image)
        assertEquals(ThemeBackgroundOrigin.PAGE, lightPersisted.detailStyle.background.origin)
        assertEquals(
            lightPersisted.detailColorScheme.surfaceContainerHigh,
            lightPersisted.detailStyle.originalMessage.sentBubbleColor,
        )
        assertFalse(lightPersisted.detailStyle.showSimInfo)
        assertEquals("草稿一致", lightPersisted.detailStyle.inputPlaceholder)
        assertEquals(1.2f, lightPersisted.detailStyle.textScale, 0.001f)
        assertColorSchemeEquals(lightPersisted.globalColorScheme, lightDraft.globalColorScheme)
        assertColorSchemeEquals(lightPersisted.detailColorScheme, lightDraft.detailColorScheme)
        assertEquals(lightPersisted.listStyle, lightDraft.listStyle)
        assertEquals(lightPersisted.detailStyle, lightDraft.detailStyle)

        // 对照旧编辑器投影入口（toLegacyConfiguration）在日间模式下解析详情完全一致
        val lightLegacyDetail = resolveConversationDetailStyle(
            configuration = lightLibrary.toLegacyConfiguration(),
            mode = ThemeMode.LIGHT,
            colorScheme = lightPersisted.detailColorScheme,
            highTextContrastEnabled = false,
            defaultInputPlaceholder = "Type a message…",
        )
        assertEquals(lightPersisted.detailStyle, lightLegacyDetail)

        // 暗黑模式独立断言：全局与列表切到暗黑、红色暗黑种子、列表继承暗黑全局图、详情共用日间共享图、暗黑专用文字色生效
        val darkLibrary = lightLibrary.copy(appearanceMode = ThemeModePreference.DARK)
        val darkSystem = probeDarkScheme()
        val darkPersisted = resolveThemeRenderState(
            library = darkLibrary,
            systemDark = false,
            systemColorScheme = darkSystem,
            highTextContrastEnabled = false,
            detailBackgroundSeedColor = SEED_GREEN,
            defaultInputPlaceholder = "Type a message…",
        )
        val darkDraft = resolveThemeRenderState(
            visuals = theme.effectiveVisuals(),
            readingPreferences = reading,
            mode = ThemeMode.DARK,
            systemColorScheme = darkSystem,
            highTextContrastEnabled = false,
            detailBackgroundSeedColor = SEED_GREEN,
            defaultInputPlaceholder = "Type a message…",
        )
        assertEquals(ThemeMode.DARK, darkPersisted.mode)
        assertTrue(darkPersisted.globalColorScheme.primary.red > darkPersisted.globalColorScheme.primary.blue)
        assertTrue(darkPersisted.detailColorScheme.primary.green > darkPersisted.detailColorScheme.primary.blue)
        assertEquals(bgGlobalDark, darkPersisted.listStyle.background.image)
        assertEquals(ThemeBackgroundOrigin.GLOBAL, darkPersisted.listStyle.background.origin)
        assertEquals(0.65f, darkPersisted.listStyle.rowBackgroundOpacity, 0.001f)
        assertEquals(Color(0xFFCCCCCC), darkPersisted.listStyle.senderColor)
        assertEquals(bgDetailLight, darkPersisted.detailStyle.background.image)
        assertEquals(ThemeBackgroundOrigin.PAGE, darkPersisted.detailStyle.background.origin)
        assertEquals(Color(0xFF223344), darkPersisted.detailStyle.originalMessage.receivedTextColor)
        assertEquals(Color(0xFFEFEFEF), darkPersisted.detailStyle.originalMessage.sentTextColor)
        assertFalse(darkPersisted.detailStyle.showSimInfo)
        assertEquals("草稿一致", darkPersisted.detailStyle.inputPlaceholder)
        assertEquals(1.2f, darkPersisted.detailStyle.textScale, 0.001f)
        assertColorSchemeEquals(darkPersisted.globalColorScheme, darkDraft.globalColorScheme)
        assertColorSchemeEquals(darkPersisted.detailColorScheme, darkDraft.detailColorScheme)
        assertEquals(darkPersisted.listStyle, darkDraft.listStyle)
        assertEquals(darkPersisted.detailStyle, darkDraft.detailStyle)

        val darkLegacyDetail = resolveConversationDetailStyle(
            configuration = darkLibrary.toLegacyConfiguration(),
            mode = ThemeMode.DARK,
            colorScheme = darkPersisted.detailColorScheme,
            highTextContrastEnabled = false,
            defaultInputPlaceholder = "Type a message…",
        )
        assertEquals(darkPersisted.detailStyle, darkLegacyDetail)
    }

    @Test
    fun invalidColorReferencesFallbackAndContrastHelpersWorkAccurately() {
        val scheme = probeLightScheme(
            onSurface = Color(0xFF101214),
            surfaceContainerHigh = Color(0xFFE0E4EA),
            surfaceContainer = Color(0xFFECEFF4),
        )
        val invalidVisuals = ThemeVisuals(
            detail = ConversationDetailVisuals(
                light = ConversationDetailColors(
                    receivedTextColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "#123"),
                    sentTextColor = ThemeColorReference(ThemeColorType.MATERIAL_ROLE, "nonexistent_role"),
                    receivedBubbleColor = ThemeColorReference(ThemeColorType.CUSTOM_ARGB, "not_hex"),
                ),
            ),
        )
        val resolved = resolveConversationDetailStyle(
            visuals = invalidVisuals,
            readingPreferences = ReadingPreferences(),
            mode = ThemeMode.LIGHT,
            colorScheme = scheme,
            highTextContrastEnabled = false,
        )
        assertEquals(scheme.onSurface, resolved.originalMessage.receivedTextColor)
        assertEquals(scheme.onSurface, resolved.originalMessage.sentTextColor)
        assertEquals(scheme.surfaceContainerHigh, resolved.originalMessage.receivedBubbleColor)

        // 半透明前景在白色底上合成后的对比度应位于精确理论区间 (约 3.98)
        val semiBlackOnWhite = contrastRatio(Color.Black.copy(alpha = 0.5f), Color.White)
        assertTrue(semiBlackOnWhite in 3.9f..4.1f)

        // 低对比度链接自动回退到正文色，高对比度保留首选链接色
        assertEquals(
            Color.White,
            readableLinkColor(
                preferred = Color(0xFF202020),
                textColor = Color.White,
                backgroundColor = Color(0xFF181818),
            ),
        )
        assertEquals(
            Color(0xFF90CAF9),
            readableLinkColor(
                preferred = Color(0xFF90CAF9),
                textColor = Color.White,
                backgroundColor = Color(0xFF121212),
            ),
        )
    }

    private fun assertColorSchemeEquals(expected: ColorScheme, actual: ColorScheme) {
        val expectedRoles = allSchemeRoles(expected)
        val actualRoles = allSchemeRoles(actual)
        assertEquals(expectedRoles.size, actualRoles.size)
        expectedRoles.zip(actualRoles).forEach { (exp, act) ->
            assertEquals("role ${exp.first} mismatch", exp.second, act.second)
        }
    }

    private fun probeLightScheme(
        primary: Color = Color(0xFF1A73E8),
        onSurface: Color = Color(0xFF1B1C1E),
        surface: Color = Color(0xFFFDFBFF),
        surfaceVariant: Color = Color(0xFFE1E2EC),
        surfaceContainerHigh: Color = Color(0xFFE7E8EE),
        surfaceContainer: Color = Color(0xFFEDEFF5),
        secondaryContainer: Color = Color(0xFFD7E3F7),
        onSecondaryContainer: Color = Color(0xFF101C2B),
        primaryContainer: Color = Color(0xFFD6E3FF),
        onPrimaryContainer: Color = Color(0xFF001B3E),
        errorContainer: Color = Color(0xFFFFDAD6),
        onErrorContainer: Color = Color(0xFF410002),
    ): ColorScheme = lightColorScheme(
        primary = primary,
        onSurface = onSurface,
        surface = surface,
        surfaceVariant = surfaceVariant,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainer = surfaceContainer,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
    )

    private fun probeDarkScheme(): ColorScheme = darkColorScheme(
        primary = Color(0xFFA8C7FA),
        onSurface = Color(0xFFE3E2E6),
        surface = Color(0xFF111318),
        surfaceVariant = Color(0xFF44474E),
        surfaceContainerHigh = Color(0xFF282A2F),
        surfaceContainer = Color(0xFF1E2025),
    )

    private fun allRolesMagentaScheme(sentinel: Color): ColorScheme = ColorScheme(
        primary = sentinel,
        onPrimary = sentinel,
        primaryContainer = sentinel,
        onPrimaryContainer = sentinel,
        inversePrimary = sentinel,
        secondary = sentinel,
        onSecondary = sentinel,
        secondaryContainer = sentinel,
        onSecondaryContainer = sentinel,
        tertiary = sentinel,
        onTertiary = sentinel,
        tertiaryContainer = sentinel,
        onTertiaryContainer = sentinel,
        background = sentinel,
        onBackground = sentinel,
        surface = sentinel,
        onSurface = sentinel,
        surfaceVariant = sentinel,
        onSurfaceVariant = sentinel,
        surfaceTint = sentinel,
        inverseSurface = sentinel,
        inverseOnSurface = sentinel,
        error = sentinel,
        onError = sentinel,
        errorContainer = sentinel,
        onErrorContainer = sentinel,
        outline = sentinel,
        outlineVariant = sentinel,
        scrim = sentinel,
        surfaceBright = sentinel,
        surfaceDim = sentinel,
        surfaceContainer = sentinel,
        surfaceContainerHigh = sentinel,
        surfaceContainerHighest = sentinel,
        surfaceContainerLow = sentinel,
        surfaceContainerLowest = sentinel,
        primaryFixed = sentinel,
        primaryFixedDim = sentinel,
        onPrimaryFixed = sentinel,
        onPrimaryFixedVariant = sentinel,
        secondaryFixed = sentinel,
        secondaryFixedDim = sentinel,
        onSecondaryFixed = sentinel,
        onSecondaryFixedVariant = sentinel,
        tertiaryFixed = sentinel,
        tertiaryFixedDim = sentinel,
        onTertiaryFixed = sentinel,
        onTertiaryFixedVariant = sentinel,
    )

    private fun allSchemeRoles(scheme: ColorScheme): List<Pair<String, Color>> = listOf(
        "primary" to scheme.primary,
        "onPrimary" to scheme.onPrimary,
        "primaryContainer" to scheme.primaryContainer,
        "onPrimaryContainer" to scheme.onPrimaryContainer,
        "inversePrimary" to scheme.inversePrimary,
        "secondary" to scheme.secondary,
        "onSecondary" to scheme.onSecondary,
        "secondaryContainer" to scheme.secondaryContainer,
        "onSecondaryContainer" to scheme.onSecondaryContainer,
        "tertiary" to scheme.tertiary,
        "onTertiary" to scheme.onTertiary,
        "tertiaryContainer" to scheme.tertiaryContainer,
        "onTertiaryContainer" to scheme.onTertiaryContainer,
        "background" to scheme.background,
        "onBackground" to scheme.onBackground,
        "surface" to scheme.surface,
        "onSurface" to scheme.onSurface,
        "surfaceVariant" to scheme.surfaceVariant,
        "onSurfaceVariant" to scheme.onSurfaceVariant,
        "surfaceTint" to scheme.surfaceTint,
        "inverseSurface" to scheme.inverseSurface,
        "inverseOnSurface" to scheme.inverseOnSurface,
        "error" to scheme.error,
        "onError" to scheme.onError,
        "errorContainer" to scheme.errorContainer,
        "onErrorContainer" to scheme.onErrorContainer,
        "outline" to scheme.outline,
        "outlineVariant" to scheme.outlineVariant,
        "scrim" to scheme.scrim,
        "surfaceBright" to scheme.surfaceBright,
        "surfaceDim" to scheme.surfaceDim,
        "surfaceContainer" to scheme.surfaceContainer,
        "surfaceContainerHigh" to scheme.surfaceContainerHigh,
        "surfaceContainerHighest" to scheme.surfaceContainerHighest,
        "surfaceContainerLow" to scheme.surfaceContainerLow,
        "surfaceContainerLowest" to scheme.surfaceContainerLowest,
        "primaryFixed" to scheme.primaryFixed,
        "primaryFixedDim" to scheme.primaryFixedDim,
        "onPrimaryFixed" to scheme.onPrimaryFixed,
        "onPrimaryFixedVariant" to scheme.onPrimaryFixedVariant,
        "secondaryFixed" to scheme.secondaryFixed,
        "secondaryFixedDim" to scheme.secondaryFixedDim,
        "onSecondaryFixed" to scheme.onSecondaryFixed,
        "onSecondaryFixedVariant" to scheme.onSecondaryFixedVariant,
        "tertiaryFixed" to scheme.tertiaryFixed,
        "tertiaryFixedDim" to scheme.tertiaryFixedDim,
        "onTertiaryFixed" to scheme.onTertiaryFixed,
        "onTertiaryFixedVariant" to scheme.onTertiaryFixedVariant,
    )

    private companion object {
        private const val SEED_BLUE = 0xFF1A73E8.toInt()
        private const val SEED_RED = 0xFFB3261E.toInt()
        private const val SEED_GREEN = 0xFF2E7D32.toInt()
    }
}
