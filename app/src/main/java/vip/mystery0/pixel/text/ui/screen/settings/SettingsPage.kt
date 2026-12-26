package vip.mystery0.pixel.text.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.util.AppStrings

enum class SettingsCategory(
    @param:StringRes val titleRes: Int,
    val icon: ImageVector,
    val group: Int,
) {
    MESSAGES(R.string.settings_category_messages, Icons.Rounded.ChatBubbleOutline, 0),
    SPAM(R.string.settings_category_spam, Icons.Rounded.Shield, 0),
    DISPLAY(R.string.settings_category_display, Icons.Rounded.Palette, 0),
    RESOURCES(R.string.settings_category_resources, Icons.Rounded.Memory, 1),
    BACKUP(R.string.settings_category_backup, Icons.Rounded.UploadFile, 1),
    PERMISSIONS(R.string.settings_category_permissions, Icons.Rounded.Security, 2),
    ABOUT(R.string.settings_category_about, Icons.Rounded.Info, 2);

    val title: String
        get() = AppStrings.get(titleRes)
}

@Composable
fun SettingsPage(
    category: SettingsCategory?,
    wide: Boolean,
    sections: List<SettingsSection>,
    states: SaveableStateHolder,
    summary: (SettingsCategory) -> String,
    onSelect: (SettingsCategory) -> Unit,
    notice: String?,
    onNoticeClick: () -> Unit,
    modifier: Modifier = Modifier,
    categoryHeader: (@Composable () -> Unit)? = null,
) {
    Box(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize()) {
            if (wide || category == null) {
                states.SaveableStateProvider("home") {
                    CategoryList(
                        category, wide, summary, onSelect, notice, onNoticeClick,
                        if (wide) Modifier.width(320.dp) else Modifier.fillMaxSize(),
                    )
                }
            }
            if (wide) VerticalDivider()
            if (category != null) {
                states.SaveableStateProvider(category.name) {
                    val listState = rememberLazyListState()
                    LazyColumn(
                        modifier = Modifier.weight(1f), state = listState,
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    ) {
                        if (wide) {
                            item(key = "category_title", contentType = "heading") {
                                Text(stringResource(category.titleRes), Modifier.padding(top = 16.dp).semantics { heading() },
                                    style = MaterialTheme.typography.headlineSmall)
                            }
                        }
                        if (categoryHeader != null) {
                            item(key = "category_header", contentType = "banner") {
                                Box(Modifier.padding(top = 12.dp)) { categoryHeader() }
                            }
                        }
                        sections.forEach { section ->
                            if (section.title != null) {
                                item(key = section.key, contentType = "heading") {
                                    Text(
                                        section.title,
                                        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp)
                                            .semantics { heading() },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            section.rows.forEachIndexed { index, row ->
                                item(key = row.key, contentType = "setting") {
                                    val top = if (section.title == null && index == 0) 16.dp else 0.dp
                                    Box(Modifier.padding(top = top, bottom = if (index == section.rows.lastIndex) 0.dp else 2.dp)) {
                                        SettingsRowContainer(index == 0, index == section.rows.lastIndex, content = row.content)
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (wide) {
                Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) {
                    vip.mystery0.pixel.text.ui.component.AppEmptyState(text = stringResource(R.string.settings_select_category_empty))
                }
            }
        }
    }
}

@Composable
private fun CategoryList(
    selectedCategory: SettingsCategory?,
    wide: Boolean,
    summary: (SettingsCategory) -> String,
    onSelect: (SettingsCategory) -> Unit,
    notice: String?,
    onNoticeClick: () -> Unit,
    modifier: Modifier,
) {
    LazyColumn(
        modifier = modifier,
        state = rememberLazyListState(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        if (notice != null) {
            item(key = "notice") {
                SettingsRowContainer(first = true, last = true) {
                    SettingsPreference(
                        title = { Text(stringResource(R.string.settings_setup_notice_title)) }, summary = { Text(notice) },
                        icon = { Icon(Icons.Rounded.Security, null) }, onClick = onNoticeClick,
                        showChevron = !wide,
                    )
                }
            }
        }
        SettingsCategory.entries.groupBy { it.group }.forEach { (group, categories) ->
            item(key = group) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    categories.forEachIndexed { index, category ->
                        val active = wide && category == selectedCategory
                        Box(Modifier.semantics { selected = active }) {
                            SettingsRowContainer(index == 0, index == categories.lastIndex, active = active) {
                                val colors = MaterialTheme.colorScheme
                                SettingsPreference(
                                    title = {
                                        Text(stringResource(category.titleRes),
                                            color = if (active) colors.onSecondaryContainer else colors.onSurface)
                                    },
                                    summary = {
                                        Text(summary(category),
                                            color = if (active) colors.onSecondaryContainer else colors.onSurfaceVariant)
                                    },
                                    icon = {
                                        val (container, tint) = when {
                                            active -> colors.primary to colors.onPrimary
                                            group == 0 -> colors.primaryContainer to colors.onPrimaryContainer
                                            group == 1 -> colors.secondaryContainer to colors.onSecondaryContainer
                                            else -> colors.tertiaryContainer to colors.onTertiaryContainer
                                        }
                                        Box(Modifier.size(32.dp).background(container, CircleShape), contentAlignment = Alignment.Center) {
                                            Icon(category.icon, null, Modifier.size(22.dp), tint = tint)
                                        }
                                    },
                                    onClick = { onSelect(category) },
                                    showChevron = !wide,
                                    trailing = if (wide) ({
                                        if (active) Icon(Icons.Rounded.Check, stringResource(R.string.settings_current_category_cd),
                                            tint = colors.onSecondaryContainer)
                                    }) else null,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
