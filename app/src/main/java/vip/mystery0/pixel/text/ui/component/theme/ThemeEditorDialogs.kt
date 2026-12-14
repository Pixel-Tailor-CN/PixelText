package vip.mystery0.pixel.text.ui.component.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material.icons.rounded.SyncProblem
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_AUTHOR_LENGTH
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_DESCRIPTION_LENGTH
import vip.mystery0.pixel.text.domain.theme.MAX_THEME_DISPLAY_NAME_LENGTH
import vip.mystery0.pixel.text.domain.theme.ThemeSaveConflictField
import vip.mystery0.pixel.text.domain.theme.ThemeTextValidationError
import vip.mystery0.pixel.text.domain.theme.validateThemeDisplayName
import vip.mystery0.pixel.text.domain.theme.validateThemeMetadata
import vip.mystery0.pixel.text.ui.screen.theme.codePointCountCompat
import vip.mystery0.pixel.text.ui.screen.theme.textValidationErrorMessageRes
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorConflictState
import vip.mystery0.pixel.text.viewmodel.theme.ThemeEditorErrorReason

@Composable
fun ThemeHighContrastBanner(
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ThemeSegmentedSelector(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    groupDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    usePrimaryForSelected: Boolean = false,
) {
    val fontScale = LocalDensity.current.fontScale
    val selectedContainer = if (usePrimaryForSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val selectedContent = if (usePrimaryForSelected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val useFlow = fontScale >= 1.3f || maxWidth < 300.dp
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = groupDescription },
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            if (useFlow) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    options.forEach { (option, label) ->
                        SegmentedOptionPill(
                            label = label,
                            isSelected = option == selected,
                            enabled = enabled,
                            selectedContainer = selectedContainer,
                            selectedContent = selectedContent,
                            onClick = { onSelect(option) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    options.forEach { (option, label) ->
                        SegmentedOptionPill(
                            label = label,
                            isSelected = option == selected,
                            enabled = enabled,
                            selectedContainer = selectedContainer,
                            selectedContent = selectedContent,
                            onClick = { onSelect(option) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SegmentedOptionPill(
    label: String,
    isSelected: Boolean,
    enabled: Boolean,
    selectedContainer: Color,
    selectedContent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor by animateColorAsState(
        targetValue = when {
            !isSelected -> Color.Transparent
            enabled -> selectedContainer
            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
        },
        animationSpec = tween(ThemeShowcaseDefaults.CONTROL_ANIMATION_MILLIS),
        label = "segPillContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            isSelected -> selectedContent
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(ThemeShowcaseDefaults.CONTROL_ANIMATION_MILLIS),
        label = "segPillContent",
    )

    Box(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(13.dp))
            .selectable(
                selected = isSelected,
                enabled = enabled,
                role = Role.Tab,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 36.dp),
            shape = RoundedCornerShape(13.dp),
            color = containerColor,
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = contentColor,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

internal class MetadataFocusRequest(val reason: ThemeEditorErrorReason)

/** 仅在字段完成布局后滚到该字段，再交给输入法处理焦点。重复提交会携带新的请求。 */
@Composable
internal fun Modifier.focusOnValidationError(request: MetadataFocusRequest?): Modifier {
    val focus = remember { FocusRequester() }
    val position = remember { BringIntoViewRequester() }
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(request, placed) {
        if (request != null && placed) {
            position.bringIntoView()
            focus.requestFocus()
            position.bringIntoView()
        }
    }
    return this.focusRequester(focus).bringIntoViewRequester(position)
        .onGloballyPositioned { placed = it.isAttached }
}

@Composable
fun ThemeRenameDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var input by rememberSaveable(initialName) { mutableStateOf(initialName) }
    var submitAttempted by rememberSaveable { mutableStateOf(false) }
    val validation = validateThemeDisplayName(input)
    val errorText = if (submitAttempted && validation.error != null) {
        stringResource(textValidationErrorMessageRes(validation.error))
    } else {
        null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null) },
        title = { Text(stringResource(R.string.theme_rename_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text(stringResource(R.string.theme_rename_label)) },
                    singleLine = true,
                    isError = errorText != null,
                    supportingText = {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(errorText.orEmpty())
                            Text("${input.trim().codePointCountCompat()}/$MAX_THEME_DISPLAY_NAME_LENGTH")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    submitAttempted = true
                    val validName = validation.normalizedName
                    if (validation.isValid && validName != null) {
                        onConfirm(validName)
                    }
                },
            ) {
                Text(stringResource(R.string.settings_action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_action_cancel))
            }
        },
    )
}

@Composable
fun ThemeRestoreOriginalConfirmDialog(
    themeName: String,
    confirmBody: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.RestartAlt, contentDescription = null) },
        title = { Text(stringResource(R.string.theme_restore_confirm_title)) },
        text = { Text(confirmBody, modifier = Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(stringResource(R.string.theme_action_restore_original))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_action_cancel))
            }
        },
    )
}

@Composable
fun ThemeDeleteConfirmDialog(
    themeName: String,
    isActive: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Rounded.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = { Text(stringResource(R.string.theme_delete_confirm_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.theme_delete_confirm_body, themeName))
                if (isActive) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.theme_delete_active_extra),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(stringResource(R.string.theme_action_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_action_cancel))
            }
        },
    )
}

/**
 * 标准 Material 3 未保存退出确认弹窗：顶部语义图标 + 清晰正文 + 底部主次分明的操作栏。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeUnsavedExitDialog(
    canSaveDirectly: Boolean,
    onSaveAndExit: () -> Unit,
    onDiscardAndExit: () -> Unit,
    onKeepEditing: () -> Unit,
    unsavedCount: Int = 0,
) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Save,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(stringResource(R.string.theme_unsaved_title)) },
        text = {
            Text(
                text = if (unsavedCount > 0) {
                    stringResource(R.string.theme_unsaved_body_count, unsavedCount)
                } else {
                    stringResource(R.string.theme_unsaved_body)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(
                    onClick = onDiscardAndExit,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(stringResource(R.string.theme_unsaved_discard))
                }
                TextButton(onClick = onKeepEditing) {
                    Text(stringResource(R.string.theme_unsaved_keep_editing))
                }
                if (canSaveDirectly) {
                    Button(onClick = onSaveAndExit) {
                        Text(stringResource(R.string.theme_unsaved_save_exit))
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeSaveConflictDialog(
    conflict: ThemeEditorConflictState,
    canReload: Boolean,
    onReloadLatest: () -> Unit,
    onSaveAsNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    val hasReadingConflict = conflict.conflictingFields.any { it is ThemeSaveConflictField.Reading }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.SyncProblem,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(stringResource(R.string.theme_conflict_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.theme_conflict_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (hasReadingConflict) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.theme_conflict_reading_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.settings_action_cancel))
                }
                if (canReload) {
                    TextButton(onClick = onReloadLatest) {
                        Text(stringResource(R.string.theme_conflict_reload))
                    }
                }
                Button(onClick = onSaveAsNew) {
                    Text(stringResource(R.string.theme_conflict_save_copy))
                }
            }
        },
    )
}

@Composable
fun ThemeTargetDeletedDialog(
    onSaveAsNew: () -> Unit,
    onDiscardAndExit: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {},
        icon = {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = { Text(stringResource(R.string.theme_deleted_elsewhere_title)) },
        text = {
            Text(
                text = stringResource(R.string.theme_deleted_elsewhere_body),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(onClick = onSaveAsNew) {
                Text(stringResource(R.string.theme_conflict_save_copy))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDiscardAndExit,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) {
                Text(stringResource(R.string.theme_deleted_elsewhere_discard))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeSaveAsNewDialog(
    initialName: String,
    initialAuthor: String = "",
    initialDescription: String = "",
    suggestedDuplicateName: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (name: String, author: String, description: String, applyTheme: Boolean) -> Unit,
) {
    var name by rememberSaveable(initialName) { mutableStateOf(initialName) }
    var author by rememberSaveable(initialAuthor) { mutableStateOf(initialAuthor) }
    var description by rememberSaveable(initialDescription) { mutableStateOf(initialDescription) }
    var applyImmediately by rememberSaveable { mutableStateOf(true) }
    var submitAttempted by rememberSaveable { mutableStateOf(false) }

    val validation = validateThemeMetadata(name, author, description)
    val nameErr = if (submitAttempted) validation.nameError else null
    val authorErr = if (submitAttempted) validation.authorError else null
    val descErr = if (submitAttempted) validation.descriptionError else null
    var focusRequest by remember { mutableStateOf<MetadataFocusRequest?>(null) }

    fun submit() {
        submitAttempted = true
        val field = when {
            validation.nameError != null -> ThemeEditorErrorReason.INVALID_NAME
            validation.authorError != null -> ThemeEditorErrorReason.INVALID_AUTHOR
            validation.descriptionError != null -> ThemeEditorErrorReason.INVALID_DESCRIPTION
            else -> null
        }
        if (field == null) {
            onConfirm(name, author, description, applyImmediately)
        } else {
            focusRequest = MetadataFocusRequest(field)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.SaveAs, contentDescription = null) },
        title = { Text(stringResource(R.string.theme_editor_save_as_new_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.theme_field_name)) },
                    singleLine = true,
                    isError = nameErr != null,
                    supportingText = {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(nameErr?.let { stringResource(textValidationErrorMessageRes(it)) }.orEmpty())
                            Text("${name.trim().codePointCountCompat()}/$MAX_THEME_DISPLAY_NAME_LENGTH")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                        .focusOnValidationError(focusRequest?.takeIf { it.reason == ThemeEditorErrorReason.INVALID_NAME }),
                )
                if (suggestedDuplicateName != null && name.trim().isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.theme_name_duplicate_hint, suggestedDuplicateName),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { name = suggestedDuplicateName }) {
                                Text(stringResource(R.string.theme_action_apply_suggestion))
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text(stringResource(R.string.theme_field_author)) },
                    singleLine = true,
                    isError = authorErr != null,
                    supportingText = {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                authorErr?.let {
                                    stringResource(
                                        if (it == ThemeTextValidationError.TOO_LONG) R.string.theme_error_author_too_long
                                        else textValidationErrorMessageRes(it),
                                    )
                                }.orEmpty(),
                            )
                            Text("${author.trim().codePointCountCompat()}/$MAX_THEME_AUTHOR_LENGTH")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                        .focusOnValidationError(focusRequest?.takeIf { it.reason == ThemeEditorErrorReason.INVALID_AUTHOR }),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.theme_field_description)) },
                    minLines = 2,
                    maxLines = 4,
                    isError = descErr != null,
                    supportingText = {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                descErr?.let {
                                    stringResource(
                                        if (it == ThemeTextValidationError.TOO_LONG) R.string.theme_error_description_too_long
                                        else textValidationErrorMessageRes(it),
                                    )
                                }.orEmpty(),
                            )
                            Text("${description.trim().codePointCountCompat()}/$MAX_THEME_DESCRIPTION_LENGTH")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                        .focusOnValidationError(focusRequest?.takeIf { it.reason == ThemeEditorErrorReason.INVALID_DESCRIPTION }),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { applyImmediately = !applyImmediately }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = applyImmediately,
                        onCheckedChange = { applyImmediately = it },
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.theme_save_apply_immediately),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = ::submit) {
                Text(
                    stringResource(
                        if (applyImmediately) R.string.theme_action_save_and_apply
                        else R.string.theme_action_save_only,
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_action_cancel))
            }
        },
    )
}
