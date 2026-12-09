package vip.mystery0.pixel.text.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.spam.learning.LearningLabel
import vip.mystery0.pixel.text.viewmodel.LearningRuleConflict
import vip.mystery0.pixel.text.viewmodel.PersonalLearningViewModel

@Composable
internal fun PersonalLearningDialog(
    viewModel: PersonalLearningViewModel,
    onOpenWhitelist: () -> Unit = {},
    onOpenKeywords: () -> Unit = {},
) {
    val interaction by viewModel.interaction.collectAsState()
    val message = interaction.message ?: return
    val settings by viewModel.settings.collectAsState()
    val enableLearning = !settings.personalLearningEnabled
    val enableModel = !settings.spamDetectionEnabled
    val busy = interaction.busy
    val latestBusy = rememberUpdatedState(busy)
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        confirmValueChange = remember {
            { target -> target != SheetValue.Hidden || !latestBusy.value }
        },
    )
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = viewModel::dismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.settings_learning_dialog_title), style = MaterialTheme.typography.headlineSmall)
            var expanded by rememberSaveable(message.id) { mutableStateOf(false) }
            var overflows by remember(message.id) { mutableStateOf(false) }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = colors.surfaceContainerHigh,
                contentColor = colors.onSurface,
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = message.content.ifBlank { stringResource(R.string.settings_learning_no_text) },
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = if (expanded) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
                    )
                    if (overflows || expanded) {
                        TextButton(onClick = { expanded = !expanded }) {
                            Text(stringResource(if (expanded) R.string.settings_learning_collapse else R.string.settings_learning_expand))
                        }
                    }
                    if (interaction.linkedMessageCount > 1) {
                        Text(
                            stringResource(R.string.settings_learning_linked_save_note, interaction.linkedMessageCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
            if (message.content.isNotBlank()) {
                LearningLabelRadioGroup(interaction.selectedLabel, !busy, viewModel::selectLabel)
            }

            if ((enableLearning || enableModel) && message.content.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (enableLearning) {
                        Text(
                            stringResource(R.string.settings_learning_first_enable_title),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            stringResource(R.string.settings_learning_first_enable_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    if (enableModel) {
                        Text(
                            stringResource(R.string.settings_learning_first_enable_also_model),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }

            interaction.ruleConflict?.let { conflict ->
                val isWhitelist = conflict == LearningRuleConflict.WHITELIST
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = colors.tertiaryContainer,
                    contentColor = colors.onTertiaryContainer,
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            stringResource(if (isWhitelist) R.string.settings_learning_conflict_whitelist else R.string.settings_learning_conflict_keyword),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(
                            onClick = {
                                viewModel.dismiss()
                                if (isWhitelist) onOpenWhitelist() else onOpenKeywords()
                            },
                            enabled = !busy,
                        ) {
                            Text(
                                stringResource(if (isWhitelist) R.string.settings_learning_view_whitelist else R.string.settings_learning_view_rules),
                                color = colors.onTertiaryContainer,
                            )
                        }
                    }
                }
            }

            if (message.content.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = colors.surfaceContainerHigh,
                    contentColor = colors.onSurface,
                ) {
                    Row(
                        modifier = Modifier.toggleable(
                            value = interaction.contributeSample,
                            enabled = !busy,
                            role = Role.Checkbox,
                            onValueChange = viewModel::setContributeSample,
                        ).padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Checkbox(checked = interaction.contributeSample, onCheckedChange = null, enabled = !busy)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(stringResource(R.string.settings_learning_contribute_checkbox), style = MaterialTheme.typography.titleSmall)
                            Text(
                                stringResource(R.string.conv_learning_contribution_purpose),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                stringResource(
                                    if (interaction.contributeSample) R.string.settings_learning_contribute_on_hint
                                    else R.string.settings_learning_contribute_off_hint,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            interaction.error?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodyMedium) }
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            if (message.content.isBlank()) {
                Button(onClick = viewModel::dismiss, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.settings_action_ok))
                }
            } else {
                Button(
                    onClick = viewModel::saveSelection,
                    enabled = interaction.selectedLabel != null && !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    val action = when {
                        enableLearning && enableModel -> R.string.settings_learning_enable_both_and_save
                        enableLearning -> R.string.settings_learning_enable_and_save
                        enableModel -> R.string.settings_learning_enable_model_and_save
                        else -> R.string.settings_learning_save_correction
                    }
                    Text(stringResource(action))
                }
                TextButton(onClick = viewModel::dismiss, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.settings_action_cancel))
                }
            }
        }
    }
}

@Composable
internal fun LearningLabelRadioGroup(
    selectedLabel: LearningLabel?,
    enabled: Boolean,
    onSelect: (LearningLabel) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LearningLabelCard(
            label = LearningLabel.NORMAL,
            title = stringResource(R.string.settings_learning_label_normal),
            subtitle = stringResource(R.string.settings_learning_normal_desc),
            icon = Icons.Rounded.ChatBubbleOutline,
            selected = selectedLabel == LearningLabel.NORMAL,
            enabled = enabled,
            onSelect = onSelect,
        )
        LearningLabelCard(
            label = LearningLabel.SPAM,
            title = stringResource(R.string.settings_learning_label_spam),
            subtitle = stringResource(R.string.settings_learning_spam_desc),
            icon = Icons.Rounded.Block,
            selected = selectedLabel == LearningLabel.SPAM,
            enabled = enabled,
            onSelect = onSelect,
        )
    }
}

@Composable
private fun LearningLabelCard(
    label: LearningLabel,
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    onSelect: (LearningLabel) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when {
        !selected -> colors.surfaceContainerHigh to colors.onSurface
        label == LearningLabel.NORMAL -> colors.secondaryContainer to colors.onSecondaryContainer
        else -> colors.errorContainer to colors.onErrorContainer
    }
    Surface(shape = MaterialTheme.shapes.large, color = container, contentColor = content) {
        Row(
            modifier = Modifier.fillMaxWidth().selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = { onSelect(label) },
            ).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, contentDescription = null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = if (selected) content else colors.onSurfaceVariant)
            }
            RadioButton(
                selected = selected,
                onClick = null,
                enabled = enabled,
                colors = RadioButtonDefaults.colors(selectedColor = content),
            )
        }
    }
}
