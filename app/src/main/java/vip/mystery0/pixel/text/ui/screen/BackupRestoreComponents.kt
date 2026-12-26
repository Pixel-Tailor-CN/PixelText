package vip.mystery0.pixel.text.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.backup.BackupOperationState
import vip.mystery0.pixel.text.domain.backup.BackupPhase
import vip.mystery0.pixel.text.domain.backup.BackupSection
import vip.mystery0.pixel.text.domain.backup.BackupSummary

internal enum class BackupRestoreModal { NONE, ERROR, INTERRUPTED, COMPLETED }

/** 仅当存在明确非空错误、可处理中断或完成态时返回一个互斥弹窗，优先向用户呈现失败原因。 */
internal fun resolveBackupModal(
    state: BackupOperationState,
    showInterruptedDialog: Boolean,
): BackupRestoreModal = when {
    !state.errorMessage.isNullOrEmpty() -> BackupRestoreModal.ERROR
    showInterruptedDialog &&
        state.restoreProtected &&
        !state.busy &&
        state.phase != BackupPhase.COMPLETED -> BackupRestoreModal.INTERRUPTED
    state.phase == BackupPhase.COMPLETED &&
        !state.busy &&
        !state.restoreProtected -> BackupRestoreModal.COMPLETED
    else -> BackupRestoreModal.NONE
}

/** 未勾选短信完成恢复时不展示零计数；中断时只要有任意短信进度或计数仍保留展示。 */
internal fun BackupSummary.hasSmsRestoreDetails(): Boolean =
    BackupSection.SMS in completedSections ||
        inserted > 0 ||
        existing > 0 ||
        failed > 0 ||
        remaining > 0 ||
        convertedOutgoing > 0 ||
        skippedAssociations > 0

/** 备份页的任务分组与预览容器，仅负责呈现。 */
@Composable
internal fun BackupTaskCard(
    title: String,
    cornerRadius: Dp = 24.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        colors = CardDefaults.cardColors(
            containerColor = if (cornerRadius == 28.dp) MaterialTheme.colorScheme.surfaceContainerHigh
            else MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
internal fun BackupSectionSelection(
    sections: List<BackupSection>,
    selection: Set<BackupSection>,
    onSelectionChange: (Set<BackupSection>) -> Unit,
    supportingText: @Composable (BackupSection) -> String? = { null },
) {
    Column {
        sections.forEach { section ->
            val note = supportingText(section)
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
                    value = section in selection,
                    role = Role.Checkbox,
                    onValueChange = { selected ->
                        onSelectionChange(if (selected) selection + section else selection - section)
                    },
                ).padding(vertical = if (note == null) 0.dp else 8.dp),
                verticalAlignment = if (note == null) Alignment.CenterVertically else Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Checkbox(
                    checked = section in selection,
                    onCheckedChange = null,
                    modifier = if (note == null) {
                        Modifier.clearAndSetSemantics {}
                    } else {
                        Modifier.padding(top = 2.dp).clearAndSetSemantics {}
                    },
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(section.label, style = MaterialTheme.typography.bodyLarge)
                    if (note != null) {
                        Text(
                            note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun BackupPasswordField(
    password: String,
    onPasswordChange: (String) -> Unit,
    label: String? = null,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
) {
    var visible by remember { mutableStateOf(false) }
    val resolvedLabel = label ?: stringResource(R.string.settings_backup_password_label)
    OutlinedTextField(
        value = password,
        onValueChange = onPasswordChange,
        label = { Text(resolvedLabel) },
        isError = isError,
        supportingText = supportingText,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = stringResource(
                        if (visible) R.string.settings_backup_hide_password else R.string.settings_backup_show_password,
                    ),
                )
            }
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun BackupResultDetails(result: BackupSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (result.hasSmsRestoreDetails()) {
            Text(
                stringResource(R.string.settings_backup_result_counts, result.inserted, result.existing),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                stringResource(R.string.settings_backup_result_errors, result.failed, result.remaining),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                stringResource(R.string.settings_backup_result_outgoing, result.convertedOutgoing, result.skippedAssociations),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (result.completedSections.isNotEmpty()) {
            Text(
                stringResource(
                    R.string.settings_backup_result_completed,
                    result.completedSections.joinToString { it.label },
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
