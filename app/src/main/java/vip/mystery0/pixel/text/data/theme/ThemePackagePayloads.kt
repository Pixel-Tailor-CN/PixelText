package vip.mystery0.pixel.text.data.theme

import com.squareup.moshi.JsonClass
import vip.mystery0.pixel.text.domain.theme.CURRENT_THEME_PACKAGE_MANIFEST_VERSION
import vip.mystery0.pixel.text.domain.theme.CURRENT_THEME_PACKAGE_THEME_VERSION
import vip.mystery0.pixel.text.domain.theme.DEFAULT_BUBBLE_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_BUBBLE_OPACITY
import vip.mystery0.pixel.text.domain.theme.DEFAULT_BUBBLE_TAIL_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_BUTTON_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_CARD_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_CONTAINER_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_CONVERSATION_LIST_ROW_BACKGROUND_OPACITY
import vip.mystery0.pixel.text.domain.theme.DEFAULT_INPUT_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_INPUT_OPACITY
import vip.mystery0.pixel.text.domain.theme.DEFAULT_LIST_CARD_CORNER_DP
import vip.mystery0.pixel.text.domain.theme.DEFAULT_META_BACKDROP_OPACITY
import vip.mystery0.pixel.text.domain.theme.DEFAULT_SMART_CARD_OPACITY
import vip.mystery0.pixel.text.domain.theme.DEFAULT_THEME_FONT_SCALE
import vip.mystery0.pixel.text.domain.theme.DEFAULT_THEME_LINE_HEIGHT_MULTIPLIER
import vip.mystery0.pixel.text.domain.theme.THEME_PACKAGE_FORMAT
import vip.mystery0.pixel.text.domain.theme.ThemeAvatarShape
import vip.mystery0.pixel.text.domain.theme.ThemeBackgroundKind
import vip.mystery0.pixel.text.domain.theme.ThemeBubbleStyle
import vip.mystery0.pixel.text.domain.theme.ThemeBubbleTailStyle
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorSourceKind
import vip.mystery0.pixel.text.domain.theme.ThemeContrastLevel
import vip.mystery0.pixel.text.domain.theme.ThemeDensity
import vip.mystery0.pixel.text.domain.theme.ThemeFabColorRole
import vip.mystery0.pixel.text.domain.theme.ThemeFabShape
import vip.mystery0.pixel.text.domain.theme.ThemeListDividerStyle
import vip.mystery0.pixel.text.domain.theme.ThemeListLayoutStyle
import vip.mystery0.pixel.text.domain.theme.ThemeMetaStyle
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.domain.theme.ThemePaletteStyle
import vip.mystery0.pixel.text.domain.theme.ThemeSmartCardStyle
import vip.mystery0.pixel.text.domain.theme.ThemeSurfaceBlend
import vip.mystery0.pixel.text.domain.theme.ThemeVisuals

/**
 * `.pttheme` 包内 `manifest.json` 的公开白名单 DTO（版本 1）。
 * 只包含包格式元信息、公开展示字段以及除自身以外全部条目的长度与 SHA-256。
 */
@JsonClass(generateAdapter = true)
internal data class ThemePackageManifest(
    val format: String = THEME_PACKAGE_FORMAT,
    val packageVersion: Int = CURRENT_THEME_PACKAGE_MANIFEST_VERSION,
    val name: String,
    val author: String? = null,
    val description: String? = null,
    val source: String? = null,
    val entries: List<ThemePackageEntry>,
)

@JsonClass(generateAdapter = true)
internal data class ThemePackageEntry(
    val path: String,
    val size: Long,
    val sha256: String,
)

/**
 * `.pttheme` 包内 `theme.json` 的公开白名单 DTO（版本 1）。
 * 独立于本机 `ThemeLibrary` 与 `ThemeConfiguration`，绝不包含本地 ID、别名、个人改动或个人阅读偏好。
 */
@JsonClass(generateAdapter = true)
internal data class ThemePackageDocument(
    val themeVersion: Int = CURRENT_THEME_PACKAGE_THEME_VERSION,
    val colorSource: ThemePackageColorSource = ThemePackageColorSource(),
    val shapes: ThemePackageShapes = ThemePackageShapes(),
    val typography: ThemePackageTypography = ThemePackageTypography(),
    val chrome: ThemePackageChrome = ThemePackageChrome(),
    val globalBackground: ThemePackageBackgrounds = ThemePackageBackgrounds.none(),
    val list: ThemePackageListVisuals = ThemePackageListVisuals(),
    val detail: ThemePackageDetailVisuals = ThemePackageDetailVisuals(),
)

@JsonClass(generateAdapter = true)
internal data class ThemePackageColorSource(
    val kind: ThemeColorSourceKind = ThemeColorSourceKind.SYSTEM_DYNAMIC,
    val paletteVersion: Int = 1,
    val paletteStyle: ThemePaletteStyle = ThemePaletteStyle.TONAL_SPOT,
    val contrastLevel: ThemeContrastLevel = ThemeContrastLevel.STANDARD,
    val amoledDark: Boolean = false,
    val useSameSeed: Boolean = true,
    val lightSeedColor: Int? = null,
    val darkSeedColor: Int? = null,
)

@JsonClass(generateAdapter = true)
internal data class ThemePackageShapes(
    val bubbleCornerDp: Float = DEFAULT_BUBBLE_CORNER_DP,
    val bubbleTailStyle: ThemeBubbleTailStyle = ThemeBubbleTailStyle.CORNER_TAIL,
    val bubbleTailCornerDp: Float = DEFAULT_BUBBLE_TAIL_CORNER_DP,
    val cardCornerDp: Float = DEFAULT_CARD_CORNER_DP,
    val inputCornerDp: Float = DEFAULT_INPUT_CORNER_DP,
    val containerCornerDp: Float = DEFAULT_CONTAINER_CORNER_DP,
    val buttonCornerDp: Float = DEFAULT_BUTTON_CORNER_DP,
    val avatarShape: ThemeAvatarShape = ThemeAvatarShape.CIRCLE,
)

@JsonClass(generateAdapter = true)
internal data class ThemePackageTypography(
    val fontScale: Float = DEFAULT_THEME_FONT_SCALE,
    val lineHeightMultiplier: Float = DEFAULT_THEME_LINE_HEIGHT_MULTIPLIER,
)

@JsonClass(generateAdapter = true)
internal data class ThemePackageChrome(
    val fabShape: ThemeFabShape = ThemeFabShape.ROUNDED,
    val fabColorRole: ThemeFabColorRole = ThemeFabColorRole.TERTIARY_CONTAINER,
    val surfaceBlend: ThemeSurfaceBlend = ThemeSurfaceBlend.STANDARD,
)

@JsonClass(generateAdapter = true)
internal data class ThemePackageBackgrounds(
    val light: ThemePackageBackground = ThemePackageBackground(),
    val dark: ThemePackageBackground = ThemePackageBackground(),
    val useSameBackgroundImage: Boolean = false,
    val sharedBackgroundImageMode: ThemeMode = ThemeMode.LIGHT,
) {
    companion object {
        fun none(): ThemePackageBackgrounds = ThemePackageBackgrounds(
            light = ThemePackageBackground(kind = ThemeBackgroundKind.NONE),
            dark = ThemePackageBackground(kind = ThemeBackgroundKind.NONE),
        )
    }
}

@JsonClass(generateAdapter = true)
internal data class ThemePackageBackground(
    val kind: ThemeBackgroundKind = ThemeBackgroundKind.INHERIT,
    val assetId: String? = null,
    val gradientStartColor: ThemeColorReference? = null,
    val gradientEndColor: ThemeColorReference? = null,
    val gradientAngle: Int = 135,
    val blurRadiusDp: Float = 0f,
    val scrimOpacity: Float = 0f,
)

@JsonClass(generateAdapter = true)
internal data class ThemePackageListVisuals(
    val light: ThemePackageListAppearance = ThemePackageListAppearance(),
    val dark: ThemePackageListAppearance = ThemePackageListAppearance(),
    val backgrounds: ThemePackageBackgrounds = ThemePackageBackgrounds(),
    val layoutStyle: ThemeListLayoutStyle = ThemeListLayoutStyle.EDGE_TO_EDGE,
    val cardCornerDp: Float = DEFAULT_LIST_CARD_CORNER_DP,
    val density: ThemeDensity = ThemeDensity.STANDARD,
    val dividerStyle: ThemeListDividerStyle = ThemeListDividerStyle.NONE,
)

@JsonClass(generateAdapter = true)
internal data class ThemePackageListAppearance(
    val rowBackgroundColor: ThemeColorReference? = null,
    val rowBackgroundOpacity: Float = DEFAULT_CONVERSATION_LIST_ROW_BACKGROUND_OPACITY,
    val senderColor: ThemeColorReference? = null,
    val summaryColor: ThemeColorReference? = null,
    val timestampColor: ThemeColorReference? = null,
    val unreadIndicatorColor: ThemeColorReference? = null,
    val selectedRowBackgroundColor: ThemeColorReference? = null,
)

@JsonClass(generateAdapter = true)
internal data class ThemePackageDetailVisuals(
    val light: ThemePackageDetailColors = ThemePackageDetailColors(),
    val dark: ThemePackageDetailColors = ThemePackageDetailColors(),
    val backgrounds: ThemePackageBackgrounds = ThemePackageBackgrounds(),
    val tintFromBackgroundImage: Boolean = false,
    val bubbleStyle: ThemeBubbleStyle = ThemeBubbleStyle.FILLED,
    val bubbleOpacity: Float = DEFAULT_BUBBLE_OPACITY,
    val bubbleDensity: ThemeDensity = ThemeDensity.STANDARD,
    val inputBorderEnabled: Boolean = false,
    val inputBackgroundOpacity: Float = DEFAULT_INPUT_OPACITY,
    val metaStyle: ThemeMetaStyle = ThemeMetaStyle.PLAIN,
    val metaBackdropOpacity: Float = DEFAULT_META_BACKDROP_OPACITY,
    val smartCardStyle: ThemeSmartCardStyle = ThemeSmartCardStyle.TINTED,
    val smartCardOpacity: Float = DEFAULT_SMART_CARD_OPACITY,
    val inputPlaceholder: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class ThemePackageDetailColors(
    val receivedTextColor: ThemeColorReference? = null,
    val sentTextColor: ThemeColorReference? = null,
    val receivedBubbleColor: ThemeColorReference? = null,
    val sentBubbleColor: ThemeColorReference? = null,
    val receivedBubbleBorderColor: ThemeColorReference? = null,
    val sentBubbleBorderColor: ThemeColorReference? = null,
    val linkColor: ThemeColorReference? = null,
    val metaTextColor: ThemeColorReference? = null,
    val inputBackgroundColor: ThemeColorReference? = null,
    val sendButtonColor: ThemeColorReference? = null,
)

/**
 * 指纹规范化结构载荷，由 Moshi 固定键序与 JSON 转义生成无歧义字节表达，
 * 消除字段值内合法 `|` 等分隔符引起的跨字段碰撞。
 */
@JsonClass(generateAdapter = true)
internal data class ThemePackageFingerprintPayload(
    val format: String,
    val packageVersion: Int,
    val themeVersion: Int,
    val name: String,
    val author: String?,
    val description: String?,
    val source: String?,
    val visuals: ThemeVisuals,
)
