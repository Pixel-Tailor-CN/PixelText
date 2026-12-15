package vip.mystery0.pixel.text.ui.component.theme

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.theme.ThemeImageReference
import vip.mystery0.pixel.text.domain.theme.ThemeMode
import vip.mystery0.pixel.text.ui.screen.theme.ThemeCompareChangeKind
import vip.mystery0.pixel.text.ui.screen.theme.ThemeCompareDiffEntry
import vip.mystery0.pixel.text.ui.screen.theme.ThemeCompareField
import vip.mystery0.pixel.text.ui.screen.theme.ThemeWindowWidthClass
import vip.mystery0.pixel.text.ui.screen.theme.computeThemeCompareChanges
import vip.mystery0.pixel.text.ui.screen.theme.resolveThemeWindowWidthClass
import vip.mystery0.pixel.text.viewmodel.theme.ThemeCompareState
import java.io.File

private enum class CompareSide {
    ORIGINAL,
    PERSONAL,
}

@Composable
fun ThemeCompareOriginalOverlay(
    compare: ThemeCompareState,
    initialMode: ThemeMode,
    highTextContrastEnabled: Boolean,
    assetScope: Any,
    resolveAssetFile: suspend (ThemeImageReference) -> File?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = true, onBack = onClose)

    var selectedSide by rememberSaveable(compare.themeId) { mutableStateOf(CompareSide.ORIGINAL) }
    var previewPage by rememberSaveable(compare.themeId) {
        mutableStateOf(ThemeShowcasePage.CONVERSATION_LIST)
    }
    var previewMode by rememberSaveable(compare.themeId) { mutableStateOf(initialMode) }

    val diffEntries = remember(compare.originalVisuals, compare.effectiveVisuals, compare.overrides) {
        computeThemeCompareChanges(
            original = compare.originalVisuals,
            effective = compare.effectiveVisuals,
            overrides = compare.overrides,
        )
    }

    val capturedAssets = compare.assetFiles
    val capturedThemeId = compare.themeId
    val revisionKey = remember(capturedThemeId, capturedAssets) {
        capturedThemeId to capturedAssets.keys
    }
    val resolveFile: (ThemeImageReference) -> File? = remember(capturedThemeId, capturedAssets, resolveAssetFile) {
        { ref -> capturedAssets[ref] ?: runBlocking { resolveAssetFile(ref) } }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.settings_action_close),
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.theme_compare_title, compare.displayName),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0.dp),
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            val widthClass = resolveThemeWindowWidthClass(maxWidth.value)
            val horizontalPadding = when (widthClass) {
                ThemeWindowWidthClass.COMPACT -> 16.dp
                ThemeWindowWidthClass.MEDIUM -> 24.dp
                ThemeWindowWidthClass.EXPANDED -> 20.dp
            }
            val contentModifier = if (widthClass == ThemeWindowWidthClass.MEDIUM) {
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
            } else {
                Modifier.fillMaxWidth()
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    horizontal = horizontalPadding,
                    vertical = 12.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item(key = "compare_banner") {
                    Surface(
                        modifier = contentModifier,
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.theme_compare_banner),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }

                if (highTextContrastEnabled) {
                    item(key = "compare_hc_banner") {
                        ThemeHighContrastBanner(
                            text = stringResource(R.string.theme_editor_high_contrast_banner),
                            modifier = contentModifier,
                        )
                    }
                }

                if (widthClass == ThemeWindowWidthClass.EXPANDED) {
                    item(key = "compare_side_by_side") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            CompareSideCard(
                                title = stringResource(R.string.theme_compare_original),
                                subtitle = compare.publicInfo.author
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let { stringResource(R.string.theme_compare_author, it) }
                                    ?: stringResource(R.string.theme_compare_no_author),
                                isPersonalSide = false,
                                visuals = compare.originalVisuals,
                                mode = previewMode,
                                page = previewPage,
                                highTextContrastEnabled = highTextContrastEnabled,
                                assetScope = assetScope,
                                revisionKey = "orig" to revisionKey,
                                resolveFile = resolveFile,
                                modifier = Modifier.weight(1f),
                            )
                            CompareSideCard(
                                title = stringResource(R.string.theme_compare_personal),
                                subtitle = if (diffEntries.isEmpty()) {
                                    stringResource(R.string.theme_compare_no_edits)
                                } else {
                                    pluralStringResource(R.plurals.theme_compare_edit_count, diffEntries.size, diffEntries.size)
                                },
                                isPersonalSide = true,
                                visuals = compare.effectiveVisuals,
                                mode = previewMode,
                                page = previewPage,
                                highTextContrastEnabled = highTextContrastEnabled,
                                assetScope = assetScope,
                                revisionKey = "mine" to revisionKey,
                                resolveFile = resolveFile,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    item(key = "compare_wide_controls") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ThemeSegmentedSelector(
                                options = listOf(
                                    ThemeShowcasePage.CONVERSATION_LIST to stringResource(R.string.theme_showcase_tab_list),
                                    ThemeShowcasePage.CONVERSATION_DETAIL to stringResource(R.string.theme_showcase_tab_detail),
                                    ThemeShowcasePage.VERIFICATION_CODE to stringResource(R.string.theme_showcase_tab_otp),
                                ),
                                selected = previewPage,
                                onSelect = { previewPage = it },
                                groupDescription = stringResource(R.string.theme_showcase_cd_page_group),
                                modifier = Modifier.weight(1.7f),
                            )
                            ThemeSegmentedSelector(
                                options = listOf(
                                    ThemeMode.LIGHT to stringResource(R.string.theme_mode_light),
                                    ThemeMode.DARK to stringResource(R.string.theme_mode_dark),
                                ),
                                selected = previewMode,
                                onSelect = { previewMode = it },
                                groupDescription = stringResource(R.string.theme_showcase_cd_mode_group),
                                usePrimaryForSelected = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                } else {
                    item(key = "compare_side_toggle") {
                        ThemeSegmentedSelector(
                            options = listOf(
                                CompareSide.ORIGINAL to stringResource(R.string.theme_compare_original),
                                CompareSide.PERSONAL to stringResource(R.string.theme_compare_personal),
                            ),
                            selected = selectedSide,
                            onSelect = { selectedSide = it },
                            groupDescription = stringResource(R.string.theme_action_view_original),
                            usePrimaryForSelected = true,
                            modifier = contentModifier,
                        )
                    }

                    item(key = "compare_narrow_showcase") {
                        val activeVisuals = when (selectedSide) {
                            CompareSide.ORIGINAL -> compare.originalVisuals
                            CompareSide.PERSONAL -> compare.effectiveVisuals
                        }
                        val sideSubtitle = when (selectedSide) {
                            CompareSide.ORIGINAL -> compare.publicInfo.author
                                ?.takeIf { it.isNotBlank() }
                                ?.let { stringResource(R.string.theme_compare_author, it) }
                                ?: stringResource(R.string.theme_compare_no_author)
                            CompareSide.PERSONAL -> if (diffEntries.isEmpty()) {
                                stringResource(R.string.theme_compare_no_edits)
                            } else {
                                pluralStringResource(R.plurals.theme_compare_edit_count, diffEntries.size, diffEntries.size)
                            }
                        }
                        Column(
                            modifier = contentModifier,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = sideSubtitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            ThemeShowcase(
                                visuals = activeVisuals,
                                mode = previewMode,
                                highTextContrastEnabled = highTextContrastEnabled,
                                assetScope = assetScope,
                                resolveFile = resolveFile,
                                revisionKey = selectedSide to revisionKey,
                                page = previewPage,
                                onPageChange = { previewPage = it },
                                onModeChange = { previewMode = it },
                            )
                        }
                    }
                }

                item(key = "compare_diff_header") {
                    Text(
                        text = stringResource(R.string.theme_compare_diff_summary_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        modifier = contentModifier.padding(top = 4.dp),
                    )
                }

                if (diffEntries.isEmpty()) {
                    item(key = "compare_no_edits") {
                        Surface(
                            modifier = contentModifier,
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Text(
                                text = stringResource(R.string.theme_compare_no_edits),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else {
                    items(
                        items = diffEntries,
                        key = { "${it.section}_${it.mode}_${it.field}" },
                    ) { entry ->
                        CompareDiffRow(
                            entry = entry,
                            modifier = contentModifier,
                        )
                    }
                }

                item(key = "compare_nav_spacer") {
                    Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            }
        }
    }
}

@Composable
private fun CompareSideCard(
    title: String,
    subtitle: String,
    isPersonalSide: Boolean,
    visuals: vip.mystery0.pixel.text.domain.theme.ThemeVisuals,
    mode: ThemeMode,
    page: ThemeShowcasePage,
    highTextContrastEnabled: Boolean,
    assetScope: Any,
    revisionKey: Any?,
    resolveFile: (ThemeImageReference) -> File?,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (isPersonalSide) 2.dp else 1.dp,
            color = if (isPersonalSide) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isPersonalSide) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isPersonalSide) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            ThemeShowcase(
                visuals = visuals,
                mode = mode,
                highTextContrastEnabled = highTextContrastEnabled,
                assetScope = assetScope,
                resolveFile = resolveFile,
                revisionKey = revisionKey,
                page = page,
                showPageSelector = false,
                modifier = Modifier.height(228.dp),
            )
        }
    }
}

@Composable
private fun CompareDiffRow(
    entry: ThemeCompareDiffEntry,
    modifier: Modifier = Modifier,
) {
    val fieldLabel = stringResource(entry.field.labelRes())
    val changeLabel = stringResource(entry.changeKind.labelRes())
    val text = if (entry.mode != null) {
        val modeLabel = stringResource(
            if (entry.mode == ThemeMode.LIGHT) R.string.theme_mode_light else R.string.theme_mode_dark,
        )
        stringResource(R.string.theme_compare_diff_item_mode, fieldLabel, modeLabel, changeLabel)
    } else {
        stringResource(R.string.theme_compare_diff_item_shared, fieldLabel, changeLabel)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

@StringRes
private fun ThemeCompareField.labelRes(): Int = when (this) {
    ThemeCompareField.COLOR_SOURCE -> R.string.theme_compare_field_color_source
    ThemeCompareField.PALETTE_STYLE -> R.string.theme_palette_style_title
    ThemeCompareField.CONTRAST_LEVEL -> R.string.theme_contrast_level_title
    ThemeCompareField.AMOLED_DARK -> R.string.theme_amoled_dark_title
    ThemeCompareField.COLOR_SHARED -> R.string.theme_compare_field_color_shared
    ThemeCompareField.LIGHT_SEED,
    ThemeCompareField.DARK_SEED,
    -> R.string.theme_compare_field_seed_color
    ThemeCompareField.SHAPES_CORNERS -> R.string.theme_element_corners_section
    ThemeCompareField.TYPOGRAPHY -> R.string.theme_typography_section
    ThemeCompareField.CHROME -> R.string.theme_chrome_section
    ThemeCompareField.GLOBAL_BACKGROUND -> R.string.theme_compare_field_global_bg
    ThemeCompareField.GLOBAL_BACKGROUND_SHARING,
    ThemeCompareField.LIST_BACKGROUND_SHARING,
    ThemeCompareField.DETAIL_BACKGROUND_SHARING,
    -> R.string.theme_compare_field_bg_sharing
    ThemeCompareField.LIST_LAYOUT -> R.string.theme_list_layout_section
    ThemeCompareField.LIST_BACKGROUND -> R.string.theme_compare_field_list_bg
    ThemeCompareField.LIST_ROW_BACKGROUND -> R.string.theme_compare_field_list_row_bg
    ThemeCompareField.LIST_ROW_OPACITY -> R.string.theme_compare_field_list_row_opacity
    ThemeCompareField.LIST_SENDER -> R.string.theme_compare_field_list_sender
    ThemeCompareField.LIST_SUMMARY -> R.string.theme_compare_field_list_summary
    ThemeCompareField.LIST_TIME -> R.string.theme_compare_field_list_time
    ThemeCompareField.LIST_UNREAD -> R.string.theme_compare_field_list_unread
    ThemeCompareField.LIST_SELECTED_ROW -> R.string.theme_list_selected_row_color
    ThemeCompareField.DETAIL_BACKGROUND -> R.string.theme_compare_field_detail_bg
    ThemeCompareField.DETAIL_TINT_FROM_BG -> R.string.theme_compare_field_detail_tint
    ThemeCompareField.DETAIL_BUBBLE_STYLE -> R.string.theme_bubble_style_section
    ThemeCompareField.DETAIL_SMART_CARD -> R.string.theme_smart_card_section
    ThemeCompareField.DETAIL_PLACEHOLDER -> R.string.theme_detail_input_placeholder_title
    ThemeCompareField.DETAIL_RECEIVED_TEXT -> R.string.theme_compare_field_detail_received_text
    ThemeCompareField.DETAIL_SENT_TEXT -> R.string.theme_compare_field_detail_sent_text
    ThemeCompareField.DETAIL_RECEIVED_BUBBLE -> R.string.theme_compare_field_detail_received_bubble
    ThemeCompareField.DETAIL_SENT_BUBBLE -> R.string.theme_compare_field_detail_sent_bubble
    ThemeCompareField.DETAIL_INPUT_BACKGROUND -> R.string.theme_compare_field_detail_input_bg
}

@StringRes
private fun ThemeCompareChangeKind.labelRes(): Int = when (this) {
    ThemeCompareChangeKind.MODIFIED -> R.string.theme_badge_modified
    ThemeCompareChangeKind.INHERIT_GLOBAL -> R.string.theme_badge_modified_inherit
    ThemeCompareChangeKind.NO_IMAGE -> R.string.theme_badge_modified_none
}
