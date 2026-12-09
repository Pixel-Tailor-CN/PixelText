package vip.mystery0.pixel.text.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.koin.androidx.compose.koinViewModel
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.spam.learning.*
import vip.mystery0.pixel.text.ui.component.AppEmptyState
import vip.mystery0.pixel.text.util.AppStrings
import vip.mystery0.pixel.text.viewmodel.PersonalLearningViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun PersonalLearningScreen(
    onNavigateBack: () -> Unit,
    onContributeSample: (content: String, category: String) -> Unit = { _, _ -> },
    viewModel: PersonalLearningViewModel = koinViewModel(),
    onOpenLearningGuide: (() -> Unit)? = null,
) {
    val settings by viewModel.settings.collectAsState()
    val loadedSamples by viewModel.samples.collectAsState()
    val samples = loadedSamples.orEmpty()
    val state by viewModel.learningState.collectAsState()
    val error by viewModel.error.collectAsState()
    val updatingSample by viewModel.updatingSample.collectAsState()
    var enableConfirmation by rememberSaveable { mutableStateOf(false) }
    var detailSampleId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletionId by rememberSaveable { mutableStateOf<String?>(null) }
    var clearConfirmation by rememberSaveable { mutableStateOf(false) }
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_personal_learning_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.settings_action_back),
                        )
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(
                                Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.settings_action_more_options),
                            )
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                        ) {
                            if (samples.isNotEmpty() && onOpenLearningGuide != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.settings_learning_open_guide)) },
                                    onClick = {
                                        showMoreMenu = false
                                        onOpenLearningGuide()
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.settings_learning_clear_menu)) },
                                enabled = samples.isNotEmpty(),
                                onClick = {
                                    showMoreMenu = false
                                    clearConfirmation = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.settings_learning_about_menu)) },
                                onClick = {
                                    showMoreMenu = false
                                    showAboutDialog = true
                                },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "overview") {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Column {
                        LearningSwitch(settings.personalLearningEnabled) { enabled ->
                            if (enabled) enableConfirmation = true else viewModel.setEnabled(false)
                        }
                        state?.let { learningState ->
                            PersonalLearningStatusSection(
                                enabled = settings.personalLearningEnabled,
                                spamDetectionEnabled = settings.spamDetectionEnabled,
                                state = learningState,
                                onRetry = viewModel::retry,
                            )
                        }
                    }
                }
            }
            error?.let { message ->
                item(key = "error") {
                    Text(message, color = MaterialTheme.colorScheme.error)
                }
            }
            if (loadedSamples == null) {
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                if (samples.isEmpty()) {
                    item(key = "guide") { LearningSteps(onOpenLearningGuide) }
                }
                item(key = "records_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            stringResource(R.string.settings_learning_records_title),
                            modifier = Modifier.weight(1f).semantics { heading() },
                            style = MaterialTheme.typography.titleLarge,
                        )
                        if (samples.isNotEmpty()) {
                            Text(
                                stringResource(
                                    if (samples.size == 1) R.string.settings_learning_records_count_single
                                    else R.string.settings_learning_records_count_plural,
                                    samples.size,
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (samples.isEmpty()) {
                    item(key = "empty_records") {
                        AppEmptyState(text = stringResource(R.string.settings_learning_records_empty), compact = true)
                    }
                } else {
                    items(samples, key = { it.id }) { sample ->
                        LearningRecordCard(sample) { detailSampleId = sample.id }
                    }
                }
            }
        }
    }

    samples.firstOrNull { it.id == detailSampleId }?.let { sample ->
        LearningSampleDetailSheet(
            sample = sample,
            busy = updatingSample,
            error = error,
            onDismiss = { detailSampleId = null },
            onUpdateLabel = { newLabel ->
                viewModel.updateSampleLabel(sample.id, newLabel)
            },
            onContribute = {
                viewModel.prepareStoredSampleContribution(sample.id) { content, category ->
                    detailSampleId = null
                    onContributeSample(content, category)
                }
            },
            onRequestDelete = {
                detailSampleId = null
                deletionId = sample.id
            },
        )
    }

    if (enableConfirmation) {
        AlertDialog(
            onDismissRequest = { enableConfirmation = false },
            title = { Text(stringResource(R.string.settings_learning_enable_title)) },
            text = {
                Text(
                    stringResource(R.string.settings_learning_notice) +
                        if (!settings.spamDetectionEnabled) {
                            "\n\n" + stringResource(R.string.settings_learning_enable_also_model)
                        } else "",
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setEnabled(true)
                    enableConfirmation = false
                }) { Text(stringResource(R.string.settings_learning_enable_btn)) }
            },
            dismissButton = {
                TextButton(onClick = { enableConfirmation = false }) { Text(stringResource(R.string.settings_action_cancel)) }
            },
        )
    }

    samples.firstOrNull { it.id == deletionId }?.let { sample ->
        AlertDialog(
            onDismissRequest = { deletionId = null },
            title = { Text(stringResource(R.string.settings_learning_delete_title)) },
            text = {
                Text(
                    stringResource(R.string.settings_learning_delete_body) +
                        if (sample.linkedMessageCount > 1) {
                            "\n\n" + stringResource(R.string.settings_learning_delete_linked, sample.linkedMessageCount)
                        } else ""
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteSample(sample.id)
                    deletionId = null
                }) { Text(stringResource(R.string.settings_action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deletionId = null }) { Text(stringResource(R.string.settings_action_cancel)) }
            },
        )
    }

    if (clearConfirmation) {
        AlertDialog(
            onDismissRequest = { clearConfirmation = false },
            title = { Text(stringResource(R.string.settings_learning_clear_title)) },
            text = { Text(stringResource(R.string.settings_learning_clear_body)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clear()
                    clearConfirmation = false
                }) { Text(stringResource(R.string.settings_learning_clear_btn), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { clearConfirmation = false }) { Text(stringResource(R.string.settings_action_cancel)) }
            },
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text(stringResource(R.string.settings_learning_about_menu)) },
            text = { Text(stringResource(R.string.settings_learning_notice), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text(stringResource(R.string.settings_action_ok)) }
            },
        )
    }
}

@Composable
private fun LearningSwitch(enabled: Boolean, onToggle: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
            .toggleable(value = enabled, role = Role.Switch, onValueChange = onToggle),
        shape = MaterialTheme.shapes.extraLarge,
        color = if (enabled) colors.secondaryContainer else colors.surfaceContainerHigh,
        contentColor = if (enabled) colors.onSecondaryContainer else colors.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.settings_learning_master_switch), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.settings_learning_master_summary), style = MaterialTheme.typography.bodyMedium)
            }
            Switch(checked = enabled, onCheckedChange = null, modifier = Modifier.clearAndSetSemantics {})
        }
    }
}

@Composable
private fun PersonalLearningStatusSection(
    enabled: Boolean,
    spamDetectionEnabled: Boolean,
    state: LearningState,
    onRetry: () -> Unit,
) {
    val (title, explanation) = when {
        !enabled && state.sampleCount == 0 -> R.string.settings_learning_status_not_enabled to R.string.settings_learning_status_off_sub
        !enabled -> R.string.settings_learning_status_paused to R.string.settings_learning_status_paused_sub
        !spamDetectionEnabled -> R.string.settings_learning_status_model_off to R.string.settings_learning_status_model_off_sub
        state.sampleCount == 0 -> R.string.settings_learning_status_waiting to R.string.settings_learning_status_waiting_sub
        state.status == LearningStatus.APPLIED && state.hasActiveParameters -> R.string.settings_learning_status_active to null
        state.status == LearningStatus.APPLIED -> R.string.settings_learning_status_not_ready to R.string.settings_learning_status_not_ready_sub
        state.status == LearningStatus.RUNNING -> R.string.settings_learning_status_running to R.string.settings_learning_status_running_sub
        state.status == LearningStatus.FAILED -> R.string.settings_learning_status_failed to
            if (state.hasActiveParameters) R.string.settings_learning_status_failed_with_params else R.string.settings_learning_status_failed_no_params
        else -> R.string.settings_learning_status_pending to R.string.settings_learning_status_pending_sub
    }
    val canRetry = title == R.string.settings_learning_status_failed || title == R.string.settings_learning_status_not_ready
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when {
            title == R.string.settings_learning_status_running -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            canRetry -> Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            title == R.string.settings_learning_status_active -> Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            else -> Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(
                text = if (explanation != null) stringResource(explanation) else
                    pluralStringResource(R.plurals.settings_learning_applied_records, state.sampleCount, state.sampleCount),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (canRetry) {
                TextButton(onClick = onRetry) { Text(stringResource(R.string.settings_learning_retry_btn)) }
            }
        }
    }
}

@Composable
private fun LearningSteps(onOpenLearningGuide: (() -> Unit)?) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.settings_learning_guide_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            listOf(
                R.string.settings_learning_step_select,
                R.string.settings_learning_step_correct,
                R.string.settings_learning_step_save,
            ).forEachIndexed { index, step ->
                Row(
                    modifier = Modifier.semantics(mergeDescendants = true) {},
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Box(Modifier.defaultMinSize(minWidth = 28.dp, minHeight = 28.dp), contentAlignment = Alignment.Center) {
                            Text((index + 1).toString(), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    Text(stringResource(step), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (onOpenLearningGuide != null) {
                OutlinedButton(onClick = onOpenLearningGuide) {
                    Text(stringResource(R.string.settings_learning_open_guide))
                }
            }
        }
    }
}

@Composable
private fun LearningRecordCard(sample: LearningSample, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                LearningLabelBadge(sample.label)
                Text(
                    formatLearningSampleDate(sample.updatedAt),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(sample.text, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun LearningLabelBadge(label: LearningLabel) {
    val spam = label == LearningLabel.SPAM
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = if (spam) colors.errorContainer else colors.secondaryContainer,
        contentColor = if (spam) colors.onErrorContainer else colors.onSecondaryContainer,
    ) {
        Text(
            stringResource(if (spam) R.string.settings_learning_label_spam else R.string.settings_learning_label_normal),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun LearningSampleDetailSheet(
    sample: LearningSample,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onUpdateLabel: (LearningLabel) -> Unit,
    onContribute: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    var showMore by remember { mutableStateOf(false) }
    var editingLabel by rememberSaveable(sample.id) { mutableStateOf(false) }
    var selectedLabel by rememberSaveable(sample.id, sample.label) { mutableStateOf(sample.label) }
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.settings_learning_record_title),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        formatLearningSampleDetailTime(sample.updatedAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box {
                    IconButton(onClick = { showMore = true }, enabled = !busy) {
                        Icon(Icons.Rounded.MoreVert, stringResource(R.string.settings_learning_record_options_cd))
                    }
                    DropdownMenu(expanded = showMore, onDismissRequest = { showMore = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.settings_learning_delete_record), color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                showMore = false
                                onRequestDelete()
                            },
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.settings_action_close))
                }
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                SelectionContainer {
                    Text(sample.text, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }
            Surface(
                onClick = {
                    selectedLabel = sample.label
                    editingLabel = true
                },
                enabled = !busy,
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.settings_learning_msg_category), style = MaterialTheme.typography.titleMedium)
                        LearningLabelBadge(sample.label)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onContribute,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.settings_learning_contribute_btn)) }
                Text(
                    stringResource(R.string.settings_learning_contribute_review),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
    if (editingLabel) {
        AlertDialog(
            onDismissRequest = { editingLabel = false },
            title = { Text(stringResource(R.string.settings_learning_msg_category)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LearningLabelRadioGroup(
                        selectedLabel = selectedLabel,
                        enabled = true,
                        onSelect = { selectedLabel = it },
                    )
                    if (sample.linkedMessageCount > 1) {
                        Text(
                            stringResource(R.string.settings_learning_linked_update_note, sample.linkedMessageCount),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { onUpdateLabel(selectedLabel); editingLabel = false },
                    enabled = selectedLabel != sample.label,
                ) { Text(stringResource(R.string.settings_action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { editingLabel = false }) { Text(stringResource(R.string.settings_action_cancel)) }
            },
        )
    }
}

private fun formatLearningSampleDate(timestamp: Long): String {
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = timestamp }
    val sameYear = now.get(Calendar.YEAR) == target.get(Calendar.YEAR)
    val nowDay = now.get(Calendar.DAY_OF_YEAR)
    val targetDay = target.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && nowDay == targetDay -> AppStrings.get(R.string.settings_learning_date_today)
        sameYear && nowDay - targetDay == 1 -> AppStrings.get(R.string.settings_learning_date_yesterday)
        sameYear -> SimpleDateFormat(
            AppStrings.get(R.string.settings_learning_date_same_year_pattern),
            Locale.getDefault(),
        ).format(Date(timestamp))
        else -> SimpleDateFormat(
            AppStrings.get(R.string.settings_learning_date_other_year_pattern),
            Locale.getDefault(),
        ).format(Date(timestamp))
    }
}

private fun formatLearningSampleDetailTime(timestamp: Long): String {
    return SimpleDateFormat(
        AppStrings.get(R.string.settings_learning_detail_time_pattern),
        Locale.getDefault(),
    ).format(Date(timestamp))
}
