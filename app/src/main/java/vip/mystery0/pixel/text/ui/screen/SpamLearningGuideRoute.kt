package vip.mystery0.pixel.text.ui.screen

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import org.koin.androidx.compose.koinViewModel
import vip.mystery0.pixel.text.ui.guide.SpamGuideSettings
import vip.mystery0.pixel.text.viewmodel.SpamLearningGuideViewModel

@Composable
internal fun SpamLearningGuideScreen(
    onNavigateBack: () -> Unit,
    viewModel: SpamLearningGuideViewModel = koinViewModel(),
) {
    val settings by viewModel.settings.collectAsState()
    val applying by viewModel.applying.collectAsState()
    val real = SpamGuideSettings(
        modelEnabled = settings.spamDetectionEnabled,
        learningEnabled = settings.personalLearningEnabled,
        muteSpam = settings.muteSpamNotificationsEnabled,
        corrected = false,
        contribute = false,
        autoAction = settings.spamAutoAction,
    )
    // 未试调的选项始终跟随手机；某项真实设置变化时，只重置这一项的预览。
    var model by rememberSaveable(real.modelEnabled) { mutableStateOf<Boolean?>(null) }
    var learning by rememberSaveable(real.learningEnabled) { mutableStateOf<Boolean?>(null) }
    var mute by rememberSaveable(real.muteSpam) { mutableStateOf<Boolean?>(null) }
    var corrected by rememberSaveable { mutableStateOf(false) }
    var contribute by rememberSaveable { mutableStateOf(false) }
    val sandbox = real.copy(
        modelEnabled = learning == true || (model ?: real.modelEnabled),
        learningEnabled = learning ?: real.learningEnabled,
        muteSpam = mute ?: real.muteSpam,
        corrected = corrected,
        contribute = contribute,
    )
    val context = LocalContext.current
    LaunchedEffect(viewModel, context) {
        viewModel.results.collect { messageRes ->
            Toast.makeText(context, messageRes, Toast.LENGTH_SHORT).show()
        }
    }
    SpamLearningGuideContent(
        currentConfig = real,
        sandboxConfig = sandbox,
        applying = applying,
        onSandboxChange = { next ->
            val turningLearningOn = next.learningEnabled && !sandbox.learningEnabled
            val nextModel = next.modelEnabled || turningLearningOn
            // 首次开启学习时需要模型。若用户撤回这次模型变更，也撤回待开启的学习。
            val nextLearning = next.learningEnabled && (nextModel || real.learningEnabled)
            model = nextModel.takeIf { it != real.modelEnabled }
            learning = nextLearning.takeIf { it != real.learningEnabled }
            mute = next.muteSpam.takeIf { it != real.muteSpam }
            corrected = next.corrected
            contribute = next.contribute
        },
        onRestore = {
            model = null
            learning = null
            mute = null
        },
        onApply = { viewModel.apply(model, learning, mute) },
        onNavigateBack = onNavigateBack,
    )
}
