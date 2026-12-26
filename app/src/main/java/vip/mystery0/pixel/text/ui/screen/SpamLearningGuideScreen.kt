package vip.mystery0.pixel.text.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ModelTraining
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.launch
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.settings.SpamAutoAction
import vip.mystery0.pixel.text.ui.guide.SpamGuideResult
import vip.mystery0.pixel.text.ui.guide.SpamGuideScenario
import vip.mystery0.pixel.text.ui.guide.SpamGuideSettings
import vip.mystery0.pixel.text.ui.guide.SpamGuideStep
import vip.mystery0.pixel.text.ui.guide.SpamGuideStepState
import vip.mystery0.pixel.text.ui.guide.SpamLearningFlowSimulator

@Composable
internal fun SpamLearningGuideContent(
    currentConfig: SpamGuideSettings,
    sandboxConfig: SpamGuideSettings,
    applying: Boolean,
    onSandboxChange: (SpamGuideSettings) -> Unit,
    onRestore: () -> Unit,
    onApply: () -> Unit,
    onNavigateBack: () -> Unit,
) {
    var scenario by rememberSaveable { mutableStateOf(SpamGuideScenario.MISSED_PROMOTION) }
    var replay by remember { mutableIntStateOf(0) }
    val settingsChanged = currentConfig.modelEnabled != sandboxConfig.modelEnabled ||
        currentConfig.learningEnabled != sandboxConfig.learningEnabled ||
        currentConfig.muteSpam != sandboxConfig.muteSpam
    val result = remember(scenario, sandboxConfig) { SpamLearningFlowSimulator.evaluate(scenario, sandboxConfig) }
    var focusedStep by rememberSaveable(scenario) { mutableStateOf<Int?>(null) }
    val expandedStep = focusedStep ?:
        if (scenario == SpamGuideScenario.SHARED_SAMPLE) result.steps.lastIndex else result.decisiveStepIndex
    // 页面驱动整条轨道，滚出可见范围后再返回不会重新播放。系统关闭动画时直接到达终点。
    val progress = remember(scenario, sandboxConfig, replay) { Animatable(0f) }
    LaunchedEffect(progress) {
        progress.animateTo(result.steps.size.toFloat(), tween(result.steps.size * 350, easing = LinearEasing))
    }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.spam_guide_ui_title)) },
            navigationIcon = {
                IconButton(onClick = onNavigateBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.settings_action_back))
                }
            },
        )
    }) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(insets),
            state = list,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "intro") { GuideIntro(settingsChanged) }
            item(key = "examples") {
                GuideExamples(scenario, enabled = !applying) { selected ->
                    if (selected != scenario) {
                        scenario = selected
                        onSandboxChange(
                            sandboxConfig.copy(
                                corrected = selected == SpamGuideScenario.MISFLAGGED_NOTICE ||
                                    selected == SpamGuideScenario.SHARED_SAMPLE,
                                contribute = selected == SpamGuideScenario.SHARED_SAMPLE,
                            ),
                        )
                    }
                }
            }
            item(key = "settings") {
                GuideControls(
                    config = sandboxConfig,
                    scenario = scenario,
                    changed = settingsChanged,
                    willEnableAutoDelete = !currentConfig.muteSpam && sandboxConfig.muteSpam &&
                        currentConfig.autoAction == SpamAutoAction.DELETE,
                    applying = applying,
                    onChange = onSandboxChange,
                    onRestore = onRestore,
                    onApply = onApply,
                )
            }
            item(key = "pipeline") {
                GuidePipeline(
                    config = sandboxConfig,
                    result = result,
                    progress = { progress.value },
                    expandedStep = expandedStep,
                    onStepSelected = { focusedStep = if (expandedStep == it) -1 else it },
                    onReplay = { replay++ },
                    applying = applying,
                    settingsChanged = settingsChanged,
                    onTryLearning = {
                        onSandboxChange(sandboxConfig.copy(modelEnabled = true, learningEnabled = true, corrected = true))
                    },
                    onReviewSettings = { scope.launch { list.animateScrollToItem(SETTINGS_ITEM_INDEX) } },
                )
            }
        }
    }
}

private const val SETTINGS_ITEM_INDEX = 2

@Composable
private fun GuideIntro(settingsChanged: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainerLow, contentColor = colors.onSurface) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painterResource(R.drawable.ill_spam_learning_guide), contentDescription = null,
                modifier = Modifier.fillMaxWidth().aspectRatio(3f),
            )
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = CircleShape,
                color = if (settingsChanged) colors.tertiaryContainer else colors.primaryContainer,
                contentColor = if (settingsChanged) colors.onTertiaryContainer else colors.onPrimaryContainer,
            ) {
                Text(
                    stringResource(if (settingsChanged) R.string.spam_guide_ui_editing else R.string.spam_guide_ui_synced),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Text(
                stringResource(R.string.spam_guide_ui_intro),
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun GuideHeading(text: String) {
    Text(text, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun GuideExamples(scenario: SpamGuideScenario, enabled: Boolean, onSelect: (SpamGuideScenario) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GuideHeading(stringResource(R.string.spam_guide_ui_scenarios))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (item in SpamGuideScenario.entries) {
                val selected = scenario == item
                FilterChip(
                    selected = selected,
                    onClick = { onSelect(item) },
                    label = { Text(stringResource(item.titleRes)) },
                    leadingIcon = if (selected) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    enabled = enabled,
                )
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = colors.secondaryContainer, contentColor = colors.onSecondaryContainer,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(scenario.senderRes), style = MaterialTheme.typography.labelLarge)
                Text(stringResource(scenario.bodyRes), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun GuideControls(
    config: SpamGuideSettings,
    scenario: SpamGuideScenario,
    changed: Boolean,
    willEnableAutoDelete: Boolean,
    applying: Boolean,
    onChange: (SpamGuideSettings) -> Unit,
    onRestore: () -> Unit,
    onApply: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerLow, contentColor = colors.onSurface) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            GuideHeading(stringResource(R.string.spam_guide_ui_controls))
            Text(
                stringResource(R.string.spam_guide_ui_controls_hint),
                Modifier.padding(top = 4.dp, bottom = 8.dp),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
            )
            GuideSwitch(stringResource(R.string.spam_guide_ui_model), config.modelEnabled, !applying) {
                onChange(config.copy(modelEnabled = it))
            }
            GuideSwitch(stringResource(R.string.spam_guide_ui_learning), config.learningEnabled, !applying) {
                onChange(config.copy(learningEnabled = it))
            }
            GuideSwitch(stringResource(R.string.settings_mute_spam_title), config.muteSpam, !applying) {
                onChange(config.copy(muteSpam = it))
            }
            Text(
                stringResource(R.string.spam_guide_ui_demo_only),
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant,
            )
            val correctionLabel = if (scenario == SpamGuideScenario.MISSED_PROMOTION) {
                R.string.spam_guide_ui_correction
            } else {
                R.string.spam_guide_ui_corrected_this_sms
            }
            GuideSwitch(stringResource(correctionLabel), config.corrected, !applying) {
                onChange(config.copy(corrected = it, contribute = it && config.contribute))
            }
            GuideSwitch(stringResource(R.string.spam_guide_ui_contribute), config.contribute, !applying) {
                onChange(config.copy(contribute = it, corrected = it || config.corrected))
            }
            if (willEnableAutoDelete) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = colors.errorContainer, contentColor = colors.onErrorContainer,
                ) {
                    Text(
                        stringResource(R.string.spam_guide_ui_auto_delete),
                        Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            AnimatedVisibility(visible = changed) {
                FlowRow(
                    modifier = Modifier.padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Button(onClick = onApply, enabled = !applying) {
                        Text(stringResource(if (applying) R.string.settings_app_identity_applying else R.string.spam_guide_ui_apply))
                    }
                    OutlinedButton(onClick = onRestore, enabled = !applying) {
                        Text(stringResource(R.string.spam_guide_ui_restore))
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideSwitch(title: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().toggleable(
            value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange,
        ).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun GuidePipeline(
    config: SpamGuideSettings,
    result: SpamGuideResult,
    progress: () -> Float,
    expandedStep: Int,
    onStepSelected: (Int) -> Unit,
    onReplay: () -> Unit,
    applying: Boolean,
    settingsChanged: Boolean,
    onTryLearning: () -> Unit,
    onReviewSettings: () -> Unit,
) {
    val completed by remember(progress) { derivedStateOf { progress().toInt() } }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { GuideHeading(stringResource(R.string.spam_guide_ui_pipeline)) }
            TextButton(onClick = onReplay) {
                Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.spam_guide_ui_replay), Modifier.padding(start = 6.dp))
            }
        }
        for ((index, step) in result.steps.withIndex()) {
            GuideStep(
                index = index, step = step,
                completed = index < completed, current = index == completed,
                decisive = index == result.decisiveStepIndex && index < completed,
                progress = { (progress() - index).coerceIn(0f, 1f) },
                last = index == result.steps.lastIndex, expanded = expandedStep == index,
                onToggle = { onStepSelected(index) },
            )
        }
        // 隐藏期间只测量不放置，保留实际高度，也不暴露尚不可用的按钮。
        val finished = completed >= result.steps.size
        val outcomeAlpha by animateFloatAsState(
            targetValue = if (finished) 1f else 0f,
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "GuideOutcomeAlpha",
        )
        Box(Modifier.layout { measurable, constraints ->
            val card = measurable.measure(constraints)
            layout(card.width, card.height) {
                if (finished) card.placeRelativeWithLayer(0, 0) { alpha = outcomeAlpha }
            }
        }) {
            GuideOutcome(
                result = result,
                enabled = !applying,
                canTryLearning = !config.learningEnabled || !config.modelEnabled,
                settingsChanged = settingsChanged,
                onTryLearning = onTryLearning,
                onReviewSettings = onReviewSettings,
            )
        }
    }
}

@Composable
private fun GuideStep(
    index: Int,
    step: SpamGuideStep,
    completed: Boolean,
    current: Boolean,
    decisive: Boolean,
    progress: () -> Float,
    last: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val (nodeColor, nodeText) = when {
        !completed || step.state == SpamGuideStepState.SKIPPED -> colors.surfaceContainerHighest to colors.onSurfaceVariant
        step.state == SpamGuideStepState.SPAM -> colors.errorContainer to colors.onErrorContainer
        step.state == SpamGuideStepState.ALLOW -> colors.secondaryContainer to colors.onSecondaryContainer
        else -> colors.primaryContainer to colors.onPrimaryContainer
    }
    val (badgeColor, badgeText) = when {
        !decisive -> nodeColor to nodeText
        step.state == SpamGuideStepState.SPAM -> colors.error to colors.onError
        step.state == SpamGuideStepState.ALLOW -> colors.secondary to colors.onSecondary
        else -> colors.primary to colors.onPrimary
    }
    val expandLabel = stringResource(if (expanded) R.string.spam_guide_ui_collapse else R.string.spam_guide_ui_expand)
    val expandedState = stringResource(if (expanded) R.string.spam_guide_ui_expanded else R.string.spam_guide_ui_collapsed)
    val icon = when (index) {
        0 -> Icons.Rounded.VerifiedUser
        1 -> Icons.Rounded.Search
        2 -> Icons.Rounded.ModelTraining
        else -> Icons.Rounded.Notifications
    }
    Row(
        modifier = Modifier.fillMaxWidth().drawBehind {
            if (!last) {
                val x = if (layoutDirection == LayoutDirection.Ltr) 18.dp.toPx() else size.width - 18.dp.toPx()
                val from = Offset(x, 18.dp.toPx())
                val endY = size.height + 18.dp.toPx()
                drawLine(colors.outlineVariant, from, Offset(x, endY), 2.dp.toPx(), StrokeCap.Round)
                drawLine(colors.primary, from, Offset(x, from.y + (endY - from.y) * progress()), 2.dp.toPx(), StrokeCap.Round)
            }
        },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(36.dp).drawBehind {
                if (current) {
                    val pulse = 1f - abs(progress() * 2f - 1f)
                    drawCircle(colors.primary, 15.dp.toPx() + 2.dp.toPx() * pulse, style = Stroke(2.dp.toPx()))
                }
            },
            contentAlignment = Alignment.Center,
        ) {
            Surface(shape = CircleShape, color = nodeColor, contentColor = nodeText) {
                Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
        Surface(
            modifier = Modifier.weight(1f).padding(bottom = 10.dp),
            shape = MaterialTheme.shapes.large,
            color = if (decisive) nodeColor else colors.surfaceContainerLow,
            contentColor = if (decisive) nodeText else colors.onSurface,
            border = when {
                decisive -> BorderStroke(1.dp, nodeText)
                current -> BorderStroke(1.dp, colors.primary)
                else -> null
            },
        ) {
            Column(modifier = Modifier.animateContentSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clickable(role = Role.Button, onClickLabel = expandLabel, onClick = onToggle)
                        .semantics { stateDescription = expandedState }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(step.titleRes), style = MaterialTheme.typography.titleSmall)
                        Surface(shape = MaterialTheme.shapes.small, color = badgeColor, contentColor = badgeText) {
                            val badge = when {
                                completed -> step.state.labelRes
                                current -> R.string.spam_guide_ui_running
                                else -> R.string.spam_guide_ui_pending
                            }
                            Text(stringResource(badge), Modifier.padding(horizontal = 7.dp, vertical = 3.dp), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                }
                if (expanded) {
                    Column(
                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(stringResource(step.detailRes), style = MaterialTheme.typography.bodyMedium)
                        for (detail in step.extraDetails) {
                            Text(stringResource(detail), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideOutcome(
    result: SpamGuideResult,
    enabled: Boolean,
    canTryLearning: Boolean,
    settingsChanged: Boolean,
    onTryLearning: () -> Unit,
    onReviewSettings: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val (background, foreground) = when (result.isSpam) {
        true -> colors.errorContainer to colors.onErrorContainer
        false -> colors.secondaryContainer to colors.onSecondaryContainer
        null -> colors.surfaceContainerHigh to colors.onSurface
    }
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
        color = background, contentColor = foreground,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(if (result.isSpam == true) Icons.Rounded.Block else Icons.Rounded.ChatBubbleOutline, contentDescription = null)
            GuideHeading(stringResource(result.outcomeTitleRes))
            Text(stringResource(result.outcomeDetailRes), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.spam_guide_ui_learning_privacy), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.spam_guide_ui_shared_benefit), style = MaterialTheme.typography.bodyMedium)
            if (canTryLearning) {
                Button(onClick = onTryLearning, enabled = enabled) { Text(stringResource(R.string.spam_guide_ui_enable_cta)) }
            }
            if (settingsChanged) {
                OutlinedButton(onClick = onReviewSettings, enabled = enabled) {
                    Text(stringResource(R.string.spam_guide_ui_settings_cta), color = foreground)
                }
            }
        }
    }
}
