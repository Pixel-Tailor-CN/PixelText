package vip.mystery0.pixel.text

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import vip.mystery0.pixel.text.domain.repository.EngagementPromptRepository
import vip.mystery0.pixel.text.domain.support.EngagementPromptPolicy
import java.time.LocalDate
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import vip.mystery0.pixel.text.ui.AppNavigation
import vip.mystery0.pixel.text.ui.ConversationDeepLink
import vip.mystery0.pixel.text.ui.SettingsDeepLink
import vip.mystery0.pixel.text.ui.theme.PixelTextAppTheme
import vip.mystery0.pixel.text.util.AppLocaleManager

class MainActivity : ComponentActivity() {
    private val engagementRepository: EngagementPromptRepository by inject()
    private var engagementSessionJob: Job? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrapBaseContext(newBase))
    }

    companion object {
        const val EXTRA_THREAD_ID = "extra_thread_id"
        const val EXTRA_ADDRESS = "extra_address"
        const val EXTRA_IS_SPAM = "extra_is_spam"
        const val EXTRA_OPEN_SETTINGS = "extra_open_settings"
        const val EXTRA_TRIGGER_SENDER_PROFILE_UPDATE_CHECK = "extra_trigger_sender_profile_update_check"
        const val EXTRA_TRIGGER_RESOURCE_UPDATE_CHECK =
            "extra_trigger_resource_update_check"
    }

    // 跨 onCreate / onNewIntent 共享的"待打开会话"状态
    private var pendingDeepLink by mutableStateOf<ConversationDeepLink?>(null)
    private var pendingSettingsDeepLink by mutableStateOf<SettingsDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // 配置变化或进程恢复由导航保存状态接管，不能重放已消费的启动跳转。
        if (savedInstanceState == null) {
            pendingDeepLink = parseDeepLink(intent)
            pendingSettingsDeepLink = parseSettingsDeepLink(intent)
        }

        setContent {
            PixelTextAppTheme {
                AppNavigation(
                    pendingDeepLink = pendingDeepLink,
                    onDeepLinkConsumed = { pendingDeepLink = null },
                    pendingSettingsDeepLink = pendingSettingsDeepLink,
                    onSettingsDeepLinkConsumed = { pendingSettingsDeepLink = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // 应用已在前台时，通过覆盖 intent 唤起新的 deep link
        setIntent(intent)
        parseDeepLink(intent)?.let { pendingDeepLink = it }
        parseSettingsDeepLink(intent)?.let { pendingSettingsDeepLink = it }
    }

    override fun onResume() {
        super.onResume()
        engagementSessionJob?.cancel()
        engagementSessionJob = lifecycleScope.launch {
            engagementRepository.noteForegroundStarted(System.currentTimeMillis())
            delay(EngagementPromptPolicy.MIN_SESSION_MILLIS)
            engagementRepository.recordQualifiedSession(System.currentTimeMillis(), LocalDate.now().toEpochDay())
        }
    }

    override fun onPause() {
        engagementSessionJob?.cancel()
        super.onPause()
    }

    private fun parseDeepLink(intent: Intent?): ConversationDeepLink? {
        if (intent == null) return null
        val threadId = intent.getLongExtra(EXTRA_THREAD_ID, -1L)
        val address = intent.getStringExtra(EXTRA_ADDRESS).orEmpty()
        // threadId 为 0 表示未分配，地址为空则无法跳转
        if (threadId <= 0L || address.isBlank()) return null
        return ConversationDeepLink(
            threadId = threadId,
            address = address,
            isSpam = intent.getBooleanExtra(EXTRA_IS_SPAM, false),
        )
    }

    private fun parseSettingsDeepLink(intent: Intent?): SettingsDeepLink? {
        if (intent?.getBooleanExtra(EXTRA_OPEN_SETTINGS, false) != true) return null
        return SettingsDeepLink(
            triggerSenderProfileUpdateCheck = intent.getBooleanExtra(EXTRA_TRIGGER_SENDER_PROFILE_UPDATE_CHECK, false),
            triggerResourceUpdateCheck =
                intent.getBooleanExtra(EXTRA_TRIGGER_RESOURCE_UPDATE_CHECK, false),
            requestId = System.nanoTime()
        )
    }
}
