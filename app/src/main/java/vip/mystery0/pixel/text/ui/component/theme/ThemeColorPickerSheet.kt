package vip.mystery0.pixel.text.ui.component.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.theme.MaterialColorRole
import vip.mystery0.pixel.text.domain.theme.ThemeColorInput
import vip.mystery0.pixel.text.domain.theme.ThemeColorReference
import vip.mystery0.pixel.text.domain.theme.ThemeColorType
import vip.mystery0.pixel.text.ui.screen.theme.ThemeColorPickerOptionKind
import vip.mystery0.pixel.text.ui.screen.theme.buildColorPickerConfirmInput
import vip.mystery0.pixel.text.ui.screen.theme.resolveInitialColorPickerSelection
import vip.mystery0.pixel.text.ui.theme.contrastRatio
import vip.mystery0.pixel.text.ui.theme.resolve
import vip.mystery0.pixel.text.ui.theme.resolveOr
import vip.mystery0.pixel.text.util.AppStrings
import vip.mystery0.pixel.text.viewmodel.theme.ThemeColorFieldStatus
import java.util.Locale

private const val MIN_RECOMMENDED_CONTRAST = 4.5f

val CuratedThemeSeedColors: List<Int> = listOf(
    0xFF6750A4.toInt(), // M3 Violet
    0xFF9A3F5B.toInt(), // Camellia Rose
    0xFF00695C.toInt(), // Mint Teal
    0xFF1565C0.toInt(), // Ocean Blue
    0xFFB25E09.toInt(), // Sunset Amber
    0xFF3F6836.toInt(), // Forest Green
    0xFF7D5260.toInt(), // Mauve
    0xFF455A64.toInt(), // Slate
    0xFFAD1457.toInt(), // Berry Pink
)

/**
 * Parses theme HEX input.
 * Accepts `#RRGGBB` (alpha becomes `FF`) and `#AARRGGBB`. Invalid input returns null.
 */
fun parseThemeHexColor(value: String): Color? {
    val trimmed = value.trim()
    if (!trimmed.startsWith("#")) {
        return null
    }
    val hex = trimmed.substring(1)
    val normalized = when (hex.length) {
        6 -> "FF$hex"
        8 -> hex
        else -> return null
    }
    if (normalized.any { !it.isHexDigit() }) {
        return null
    }
    val argb = normalized.toLongOrNull(16) ?: return null
    return Color(argb.toInt())
}

/** Formats a Compose [Color] as standardized `#AARRGGBB`. */
fun Color.toThemeHex(): String {
    val argb = toArgb().toLong() and 0xFFFFFFFFL
    return "#%08X".format(Locale.US, argb)
}

/** Returns HSV components as `[hue 0..360, saturation 0..1, value 0..1]`. */
fun Color.toHsv(): FloatArray {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(toArgb(), hsv)
    return hsv
}

fun colorFromHsv(hue: Float, saturation: Float, value: Float): Color {
    val colorInt = android.graphics.Color.HSVToColor(
        floatArrayOf(
            hue.coerceIn(0f, 360f),
            saturation.coerceIn(0f, 1f),
            value.coerceIn(0f, 1f),
        ),
    )
    return Color(colorInt)
}

/**
 * 旧版三态选色器，保留给未移除的旧详情定制页面调用。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeColorPickerSheet(
    title: String,
    current: ThemeColorReference?,
    colorScheme: ColorScheme,
    comparisonBackground: Color,
    officialDefault: Color,
    onDismiss: () -> Unit,
    onConfirm: (ThemeColorReference?) -> Unit,
    selectedActsAsBackground: Boolean = false,
) {
    val initialKind = when (current?.type) {
        null -> ThemeColorPickerOptionKind.FOLLOW_GLOBAL
        ThemeColorType.MATERIAL_ROLE -> ThemeColorPickerOptionKind.MATERIAL_ROLE
        ThemeColorType.CUSTOM_ARGB -> ThemeColorPickerOptionKind.CUSTOM
    }
    val initialRole = current
        ?.takeIf { it.type == ThemeColorType.MATERIAL_ROLE }
        ?.let { MaterialColorRole.fromStorageValue(it.value) }
    val initialResolved = current.resolveOr(colorScheme, officialDefault)

    ThemeColorPickerSheetContent(
        title = title,
        initialKind = initialKind,
        initialRole = initialRole,
        initialResolvedColor = initialResolved,
        showAuthorOriginalOption = false,
        authorOriginalColor = null,
        followGlobalLabel = stringResource(R.string.settings_color_use_builtin),
        followGlobalSupporting = "",
        followGlobalPreviewLabel = stringResource(R.string.settings_color_preview_builtin),
        colorScheme = colorScheme,
        comparisonBackground = comparisonBackground,
        globalDefault = officialDefault,
        selectedActsAsBackground = selectedActsAsBackground,
        onDismiss = onDismiss,
        onConfirmSelection = { kind, role, customColor ->
            val ref = when (kind) {
                ThemeColorPickerOptionKind.AUTHOR_ORIGINAL,
                ThemeColorPickerOptionKind.FOLLOW_GLOBAL,
                -> null
                ThemeColorPickerOptionKind.MATERIAL_ROLE -> role?.let {
                    ThemeColorReference(ThemeColorType.MATERIAL_ROLE, it.storageValue)
                }
                ThemeColorPickerOptionKind.CUSTOM -> customColor?.let {
                    ThemeColorReference(ThemeColorType.CUSTOM_ARGB, it.toThemeHex())
                }
            }
            if (kind == ThemeColorPickerOptionKind.FOLLOW_GLOBAL || ref != null) {
                onConfirm(ref)
            }
        },
    )
}

/**
 * 新版四态选色器（使用作者原版 / 跟随全局 / Material 3 颜色角色 / 自定义 ARGB）。
 */
@Composable
fun ThemeColorPickerSheet(
    title: String,
    status: ThemeColorFieldStatus,
    colorScheme: ColorScheme,
    comparisonBackground: Color,
    globalDefault: Color,
    onDismiss: () -> Unit,
    onConfirm: (ThemeColorInput) -> Unit,
    selectedActsAsBackground: Boolean = false,
) {
    val initial = remember(status) { resolveInitialColorPickerSelection(status) }
    val authorColor = remember(status.author, colorScheme, globalDefault) {
        status.author?.resolveOr(colorScheme, globalDefault)
    }
    val initialResolved = remember(status, colorScheme, globalDefault) {
        status.effective.resolveOr(colorScheme, globalDefault)
    }

    ThemeColorPickerSheetContent(
        title = title,
        initialKind = initial.kind,
        initialRole = initial.role,
        initialResolvedColor = initialResolved,
        showAuthorOriginalOption = initial.showAuthorOriginalOption,
        authorOriginalColor = authorColor,
        followGlobalLabel = stringResource(R.string.theme_color_follow_global),
        followGlobalSupporting = stringResource(R.string.theme_color_follow_global_sub),
        followGlobalPreviewLabel = stringResource(R.string.theme_color_preview_follow_global),
        colorScheme = colorScheme,
        comparisonBackground = comparisonBackground,
        globalDefault = globalDefault,
        selectedActsAsBackground = selectedActsAsBackground,
        onDismiss = onDismiss,
        onConfirmSelection = { kind, role, customColor ->
            val input = buildColorPickerConfirmInput(
                kind = kind,
                role = role,
                customArgb = customColor?.toThemeHex(),
            ) ?: return@ThemeColorPickerSheetContent
            onConfirm(input)
        },
    )
}

/**
 * 种子色选择弹窗：9 个精选主色 + 自定义 HSV/HEX 选色。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ThemeSeedColorPickerSheet(
    title: String,
    initialSeedColor: Int?,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val startingColor = remember(initialSeedColor) {
        initialSeedColor?.let { Color(it) } ?: Color(CuratedThemeSeedColors.first())
    }
    val initialHsv = remember(startingColor) { startingColor.toHsv() }
    var hue by remember(startingColor) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember(startingColor) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(startingColor) { mutableFloatStateOf(initialHsv[2]) }
    var hexInput by remember(startingColor) { mutableStateOf(startingColor.toThemeHex()) }
    var hexEdited by remember(startingColor) { mutableStateOf(false) }

    val hsvColor = colorFromHsv(hue, saturation, value)
    LaunchedEffect(hsvColor, hexEdited) {
        if (!hexEdited) {
            hexInput = hsvColor.toThemeHex()
        }
    }
    val parsedHex = parseThemeHexColor(hexInput)
    val effectiveColor = if (hexEdited) parsedHex else hsvColor

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CuratedThemeSeedColors.forEach { presetArgb ->
                    val presetColor = Color(presetArgb)
                    val isSelected = effectiveColor?.toArgb() == presetArgb
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(presetColor)
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = CircleShape,
                            )
                            .semantics {
                                selected = isSelected
                                contentDescription = presetColor.toThemeHex()
                            }
                            .clickable {
                                val hsv = presetColor.toHsv()
                                hue = hsv[0]
                                saturation = hsv[1]
                                value = hsv[2]
                                hexEdited = false
                                hexInput = presetColor.toThemeHex()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = if (presetColor.luminance() > 0.5f) Color.Black else Color.White,
                            )
                        }
                    }
                }
            }

            SaturationValuePicker(
                hue = hue,
                saturation = saturation,
                value = value,
                onChange = { nextSaturation, nextValue ->
                    hexEdited = false
                    saturation = nextSaturation
                    value = nextValue
                },
            )

            HueBar(
                hue = hue,
                onChange = { nextHue ->
                    hexEdited = false
                    hue = nextHue
                },
            )

            OutlinedTextField(
                value = hexInput,
                onValueChange = { input ->
                    hexInput = input
                    hexEdited = true
                    parseThemeHexColor(input)?.let { parsed ->
                        val hsv = parsed.toHsv()
                        hue = hsv[0]
                        saturation = hsv[1]
                        value = hsv[2]
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.settings_color_hex_label)) },
                placeholder = { Text("#AARRGGBB") },
                singleLine = true,
                isError = parsedHex == null,
                supportingText = {
                    Text(
                        if (parsedHex == null) {
                            stringResource(R.string.settings_color_hex_error)
                        } else {
                            stringResource(R.string.settings_color_hex_hint)
                        },
                    )
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = FontFamily.Monospace,
                ),
            )

            HorizontalDivider()

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.settings_action_cancel))
                }
                Button(
                    onClick = {
                        effectiveColor?.let { onConfirm(it.copy(alpha = 1f).toArgb()) }
                    },
                    enabled = effectiveColor != null,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.settings_action_confirm))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeColorPickerSheetContent(
    title: String,
    initialKind: ThemeColorPickerOptionKind,
    initialRole: MaterialColorRole?,
    initialResolvedColor: Color,
    showAuthorOriginalOption: Boolean,
    authorOriginalColor: Color?,
    followGlobalLabel: String,
    followGlobalSupporting: String,
    followGlobalPreviewLabel: String,
    colorScheme: ColorScheme,
    comparisonBackground: Color,
    globalDefault: Color,
    selectedActsAsBackground: Boolean,
    onDismiss: () -> Unit,
    onConfirmSelection: (ThemeColorPickerOptionKind, MaterialColorRole?, Color?) -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val initialHsv = remember(initialResolvedColor) { initialResolvedColor.toHsv() }

    var source by remember(initialKind) { mutableStateOf(initialKind) }
    var selectedRole by remember(initialRole) { mutableStateOf(initialRole) }
    var hue by remember(initialResolvedColor) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember(initialResolvedColor) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(initialResolvedColor) { mutableFloatStateOf(initialHsv[2]) }
    var customAlpha by remember(initialResolvedColor) {
        mutableFloatStateOf(initialResolvedColor.alpha.coerceIn(0f, 1f))
    }
    var hexInput by remember(initialResolvedColor) {
        mutableStateOf(initialResolvedColor.toThemeHex())
    }
    var hexEdited by remember(initialKind, initialResolvedColor) { mutableStateOf(false) }

    val customColor = colorFromHsv(hue, saturation, value).copy(alpha = customAlpha)
    val parsedHex = parseThemeHexColor(hexInput)
    val selectedColor: Color? = when (source) {
        ThemeColorPickerOptionKind.AUTHOR_ORIGINAL -> authorOriginalColor
        ThemeColorPickerOptionKind.FOLLOW_GLOBAL -> null
        ThemeColorPickerOptionKind.MATERIAL_ROLE -> selectedRole?.resolve(colorScheme)
        ThemeColorPickerOptionKind.CUSTOM -> if (hexEdited) parsedHex else customColor
    }

    LaunchedEffect(customColor, source, hexEdited) {
        if (source == ThemeColorPickerOptionKind.CUSTOM && !hexEdited) {
            hexInput = customColor.toThemeHex()
        }
    }

    val confirmEnabled = when (source) {
        ThemeColorPickerOptionKind.AUTHOR_ORIGINAL -> showAuthorOriginalOption
        ThemeColorPickerOptionKind.FOLLOW_GLOBAL -> true
        ThemeColorPickerOptionKind.MATERIAL_ROLE -> selectedRole != null
        ThemeColorPickerOptionKind.CUSTOM -> parsedHex != null
    }
    val previewColor = selectedColor ?: globalDefault
    val previewForeground = if (selectedActsAsBackground) comparisonBackground else previewColor
    val previewBackground = if (selectedActsAsBackground) previewColor else comparisonBackground
    val ratio = contrastRatio(previewForeground, previewBackground)
    val lowContrast = ratio < MIN_RECOMMENDED_CONTRAST

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            val pinPreview = maxHeight >= 520.dp && LocalDensity.current.fontScale < 1.3f
            val header: @Composable () -> Unit = {
                Text(text = title, style = MaterialTheme.typography.titleLarge)
                ColorCombinationPreview(
                    foreground = previewForeground,
                    background = previewBackground,
                    contrastRatio = ratio,
                    lowContrast = lowContrast,
                    usingDefault = source == ThemeColorPickerOptionKind.FOLLOW_GLOBAL,
                    defaultLabel = followGlobalPreviewLabel,
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (pinPreview) header()
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                ) {
                    if (!pinPreview) item(key = "preview") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { header() }
                    }
                    if (showAuthorOriginalOption && authorOriginalColor != null) {
                        item(key = "author_original") {
                            SourceRow(
                                selected = source == ThemeColorPickerOptionKind.AUTHOR_ORIGINAL,
                                title = stringResource(R.string.theme_color_use_original),
                                supporting = stringResource(R.string.theme_color_use_original_sub),
                                swatch = authorOriginalColor,
                                onClick = {
                                    source = ThemeColorPickerOptionKind.AUTHOR_ORIGINAL
                                    selectedRole = null
                                    hexEdited = false
                                },
                            )
                        }
                    }

                    item(key = "follow_global") {
                        SourceRow(
                            selected = source == ThemeColorPickerOptionKind.FOLLOW_GLOBAL,
                            title = followGlobalLabel,
                            supporting = followGlobalSupporting,
                            swatch = globalDefault,
                            onClick = {
                                source = ThemeColorPickerOptionKind.FOLLOW_GLOBAL
                                selectedRole = null
                                hexEdited = false
                            },
                        )
                    }

                    item(key = "material_header") {
                        Text(
                            text = stringResource(R.string.settings_color_material_roles_header),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                        )
                    }

                    items(
                        items = MaterialColorRole.entries,
                        key = { it.storageValue },
                    ) { role ->
                        val roleColor = role.resolve(colorScheme)
                        SourceRow(
                            selected = source == ThemeColorPickerOptionKind.MATERIAL_ROLE &&
                                selectedRole == role,
                            title = role.displayName(),
                            supporting = "",
                            swatch = roleColor,
                            onClick = {
                                source = ThemeColorPickerOptionKind.MATERIAL_ROLE
                                selectedRole = role
                                hexEdited = false
                                val hsv = roleColor.toHsv()
                                hue = hsv[0]
                                saturation = hsv[1]
                                value = hsv[2]
                                customAlpha = roleColor.alpha
                                hexInput = roleColor.toThemeHex()
                            },
                        )
                    }

                    item(key = "custom_header") {
                        Text(
                            text = stringResource(R.string.settings_color_custom_header),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                        )
                    }

                    item(key = "hsv_picker") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SaturationValuePicker(
                                hue = hue,
                                saturation = saturation,
                                value = value,
                                onChange = { nextSaturation, nextValue ->
                                    source = ThemeColorPickerOptionKind.CUSTOM
                                    hexEdited = false
                                    saturation = nextSaturation
                                    value = nextValue
                                },
                            )
                            HueBar(
                                hue = hue,
                                onChange = { nextHue ->
                                    source = ThemeColorPickerOptionKind.CUSTOM
                                    hexEdited = false
                                    hue = nextHue
                                },
                            )
                            OutlinedTextField(
                                value = hexInput,
                                onValueChange = { input ->
                                    hexInput = input
                                    hexEdited = true
                                    source = ThemeColorPickerOptionKind.CUSTOM
                                    val parsed = parseThemeHexColor(input)
                                    if (parsed != null) {
                                        val hsv = parsed.toHsv()
                                        hue = hsv[0]
                                        saturation = hsv[1]
                                        value = hsv[2]
                                        customAlpha = parsed.alpha
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.settings_color_hex_label)) },
                                placeholder = { Text("#AARRGGBB") },
                                singleLine = true,
                                isError = source == ThemeColorPickerOptionKind.CUSTOM && parsedHex == null,
                                supportingText = {
                                    Text(
                                        if (source == ThemeColorPickerOptionKind.CUSTOM && parsedHex == null) {
                                            stringResource(R.string.settings_color_hex_error)
                                        } else {
                                            stringResource(R.string.settings_color_hex_hint)
                                        },
                                    )
                                },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                            )
                        }
                    }
                }

                HorizontalDivider()

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.settings_action_cancel))
                    }
                    Button(
                        onClick = {
                            onConfirmSelection(source, selectedRole, selectedColor)
                        },
                        enabled = confirmEnabled,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.settings_action_confirm))
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorCombinationPreview(
    foreground: Color,
    background: Color,
    contrastRatio: Float,
    lowContrast: Boolean,
    usingDefault: Boolean,
    defaultLabel: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(background)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(16.dp),
            )
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(foreground)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(12.dp),
                ),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (usingDefault) {
                    defaultLabel
                } else {
                    stringResource(R.string.settings_color_preview_text)
                },
                color = foreground,
                style = MaterialTheme.typography.titleMedium,
            )
            val ratioLabel = stringResource(
                R.string.settings_color_contrast_ratio,
                "%.1f".format(Locale.US, contrastRatio),
            )
            Text(
                text = ratioLabel,
                color = foreground.copy(alpha = 0.85f),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (lowContrast) {
                Text(
                    text = stringResource(R.string.settings_color_contrast_warning),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun SourceRow(
    selected: Boolean,
    title: String,
    supporting: String,
    swatch: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
        )
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(swatch)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    shape = CircleShape,
                ),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (supporting.isNotBlank()) {
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SaturationValuePicker(
    hue: Float,
    saturation: Float,
    value: Float,
    onChange: (saturation: Float, value: Float) -> Unit,
) {
    val hueColor = colorFromHsv(hue, 1f, 1f)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(168.dp)
            .clip(RoundedCornerShape(12.dp))
            .pointerInput(hue) {
                detectTapGestures { offset ->
                    val nextSaturation = (offset.x / size.width).coerceIn(0f, 1f)
                    val nextValue = 1f - (offset.y / size.height).coerceIn(0f, 1f)
                    onChange(nextSaturation, nextValue)
                }
            }
            .pointerInput(hue) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val nextSaturation = (change.position.x / size.width).coerceIn(0f, 1f)
                    val nextValue = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                    onChange(nextSaturation, nextValue)
                }
            },
    ) {
        drawRect(Brush.horizontalGradient(listOf(Color.White, hueColor)))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
        val indicator = Offset(
            x = saturation * size.width,
            y = (1f - value) * size.height,
        )
        drawCircle(
            color = Color.White,
            radius = 10.dp.toPx(),
            center = indicator,
        )
        drawCircle(
            color = colorFromHsv(hue, saturation, value),
            radius = 7.dp.toPx(),
            center = indicator,
        )
    }
}

@Composable
private fun HueBar(
    hue: Float,
    onChange: (Float) -> Unit,
) {
    val colors = remember {
        listOf(
            Color.Red,
            Color.Yellow,
            Color.Green,
            Color.Cyan,
            Color.Blue,
            Color.Magenta,
            Color.Red,
        )
    }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val nextHue = ((offset.x / size.width) * 360f).coerceIn(0f, 360f)
                    onChange(nextHue)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val nextHue = ((change.position.x / size.width) * 360f).coerceIn(0f, 360f)
                    onChange(nextHue)
                }
            },
    ) {
        drawRect(Brush.horizontalGradient(colors))
        val x = (hue / 360f) * size.width
        drawCircle(
            color = Color.White,
            radius = 12.dp.toPx(),
            center = Offset(x, size.height / 2f),
        )
        drawCircle(
            color = colorFromHsv(hue, 1f, 1f),
            radius = 8.dp.toPx(),
            center = Offset(x, size.height / 2f),
        )
    }
}

internal fun MaterialColorRole.displayName(): String {
    val resId = when (this) {
        MaterialColorRole.PRIMARY -> R.string.settings_color_role_primary
        MaterialColorRole.ON_PRIMARY -> R.string.settings_color_role_on_primary
        MaterialColorRole.PRIMARY_CONTAINER -> R.string.settings_color_role_primary_container
        MaterialColorRole.ON_PRIMARY_CONTAINER -> R.string.settings_color_role_on_primary_container
        MaterialColorRole.SECONDARY -> R.string.settings_color_role_secondary
        MaterialColorRole.ON_SECONDARY -> R.string.settings_color_role_on_secondary
        MaterialColorRole.SECONDARY_CONTAINER -> R.string.settings_color_role_secondary_container
        MaterialColorRole.ON_SECONDARY_CONTAINER -> R.string.settings_color_role_on_secondary_container
        MaterialColorRole.TERTIARY -> R.string.settings_color_role_tertiary
        MaterialColorRole.ON_TERTIARY -> R.string.settings_color_role_on_tertiary
        MaterialColorRole.TERTIARY_CONTAINER -> R.string.settings_color_role_tertiary_container
        MaterialColorRole.ON_TERTIARY_CONTAINER -> R.string.settings_color_role_on_tertiary_container
        MaterialColorRole.SURFACE -> R.string.settings_color_role_surface
        MaterialColorRole.ON_SURFACE -> R.string.settings_color_role_on_surface
        MaterialColorRole.SURFACE_VARIANT -> R.string.settings_color_role_surface_variant
        MaterialColorRole.ON_SURFACE_VARIANT -> R.string.settings_color_role_on_surface_variant
        MaterialColorRole.ERROR -> R.string.settings_color_role_error
        MaterialColorRole.ON_ERROR -> R.string.settings_color_role_on_error
        MaterialColorRole.ERROR_CONTAINER -> R.string.settings_color_role_error_container
        MaterialColorRole.ON_ERROR_CONTAINER -> R.string.settings_color_role_on_error_container
        MaterialColorRole.INVERSE_SURFACE -> R.string.settings_color_role_inverse_surface
        MaterialColorRole.INVERSE_ON_SURFACE -> R.string.settings_color_role_inverse_on_surface
    }
    return AppStrings.get(resId)
}

private fun Char.isHexDigit(): Boolean {
    return this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
}
