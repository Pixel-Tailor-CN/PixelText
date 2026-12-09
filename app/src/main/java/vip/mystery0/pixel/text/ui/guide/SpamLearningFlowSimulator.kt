package vip.mystery0.pixel.text.ui.guide

import androidx.annotation.StringRes
import vip.mystery0.pixel.text.R
import vip.mystery0.pixel.text.domain.settings.SpamAutoAction

/** 剧本只持有合成的发件方和正文，不读取用户的短信或规则。 */
enum class SpamGuideScenario(
    @param:StringRes val titleRes: Int,
    @param:StringRes val senderRes: Int,
    @param:StringRes val bodyRes: Int,
) {
    MISSED_PROMOTION(R.string.spam_guide_promotion, R.string.spam_guide_promotion_sender, R.string.spam_guide_promotion_body),
    MISFLAGGED_NOTICE(R.string.spam_guide_notice, R.string.spam_guide_notice_sender, R.string.spam_guide_notice_body),
    SHARED_SAMPLE(R.string.spam_guide_shared, R.string.spam_guide_shared_sender, R.string.spam_guide_shared_body),
    ALLOWLIST(R.string.spam_guide_allowlist, R.string.spam_guide_allowlist_sender, R.string.spam_guide_allowlist_body),
    KEYWORD(R.string.spam_guide_keyword, R.string.spam_guide_keyword_sender, R.string.spam_guide_keyword_body),
}

data class SpamGuideSettings(
    val modelEnabled: Boolean,
    val learningEnabled: Boolean,
    val muteSpam: Boolean,
    val corrected: Boolean,
    val contribute: Boolean,
    val autoAction: SpamAutoAction = SpamAutoAction.NONE,
)

enum class SpamGuideStepState(@param:StringRes val labelRes: Int) {
    CONTINUE(R.string.spam_guide_step_continue),
    ALLOW(R.string.spam_guide_step_allow),
    SPAM(R.string.spam_guide_step_spam),
    SKIPPED(R.string.spam_guide_step_skipped),
    FINISHED(R.string.spam_guide_step_finished),
}

data class SpamGuideStep(
    @param:StringRes val titleRes: Int,
    val state: SpamGuideStepState,
    @param:StringRes val detailRes: Int,
    val extraDetails: List<Int> = emptyList(),
)

data class SpamGuideResult(
    val steps: List<SpamGuideStep>,
    @param:StringRes val outcomeTitleRes: Int,
    @param:StringRes val outcomeDetailRes: Int,
    val isSpam: Boolean?,
    val decisiveStepIndex: Int,
)

/** 复现新短信的规则优先级；模型表现均为剧本设定，不运行真实推理、训练或上传。 */
object SpamLearningFlowSimulator {
    private enum class Decision(
        val isSpam: Boolean?,
        val gate: Int,
        @param:StringRes val explanation: Int,
    ) {
        WHITELIST(false, 0, R.string.spam_guide_white_match),
        KEYWORD(true, 1, R.string.spam_guide_keyword_match),
        CORRECTED_NOTICE(false, 2, R.string.spam_guide_notice_corrected),
        CORRECTED_SAMPLE(true, 2, R.string.spam_guide_shared_corrected),
        MODEL_OFF(null, 3, R.string.spam_guide_model_off),
        PUBLIC_MISSED(false, 2, R.string.spam_guide_public_missed),
        PUBLIC_FALSE_ALARM(true, 2, R.string.spam_guide_public_false_alarm),
        LEARNED_SPAM(true, 2, R.string.spam_guide_similar_learned),
    }

    fun evaluate(scenario: SpamGuideScenario, settings: SpamGuideSettings): SpamGuideResult {
        // 已经保存的原短信纠正可以直接采用；相似的新短信仍须由当前启用的模型判断。
        val decision = when {
            scenario == SpamGuideScenario.ALLOWLIST -> Decision.WHITELIST
            scenario == SpamGuideScenario.KEYWORD -> Decision.KEYWORD
            scenario == SpamGuideScenario.MISFLAGGED_NOTICE && settings.corrected -> Decision.CORRECTED_NOTICE
            scenario == SpamGuideScenario.SHARED_SAMPLE && settings.corrected -> Decision.CORRECTED_SAMPLE
            !settings.modelEnabled -> Decision.MODEL_OFF
            scenario == SpamGuideScenario.MISFLAGGED_NOTICE -> Decision.PUBLIC_FALSE_ALARM
            settings.corrected && settings.learningEnabled -> Decision.LEARNED_SPAM
            else -> Decision.PUBLIC_MISSED
        }
        val whitelist = if (decision == Decision.WHITELIST) {
            SpamGuideStep(R.string.spam_guide_gate_whitelist, SpamGuideStepState.ALLOW, decision.explanation)
        } else {
            SpamGuideStep(R.string.spam_guide_gate_whitelist, SpamGuideStepState.CONTINUE, R.string.spam_guide_white_miss)
        }
        val keyword = when (decision) {
            Decision.WHITELIST -> SpamGuideStep(R.string.spam_guide_gate_keyword, SpamGuideStepState.SKIPPED, R.string.spam_guide_white_skips)
            Decision.KEYWORD -> SpamGuideStep(
                R.string.spam_guide_gate_keyword, SpamGuideStepState.SPAM,
                if (settings.corrected) R.string.spam_guide_keyword_over_correction else decision.explanation,
            )
            else -> SpamGuideStep(R.string.spam_guide_gate_keyword, SpamGuideStepState.CONTINUE, R.string.spam_guide_keyword_miss)
        }
        val model = modelStep(decision, settings)
        val handling = handlingSummary(decision, settings)
        val finalStep = SpamGuideStep(
            R.string.spam_guide_gate_handling,
            SpamGuideStepState.FINISHED,
            handling,
            contributionSteps(scenario, settings),
        )
        val title = when (decision.isSpam) {
            true -> R.string.spam_guide_outcome_spam
            false -> R.string.spam_guide_outcome_normal
            null -> R.string.spam_guide_outcome_unrated
        }
        return SpamGuideResult(
            steps = listOf(whitelist, keyword, model, finalStep),
            outcomeTitleRes = title,
            outcomeDetailRes = if (scenario == SpamGuideScenario.SHARED_SAMPLE && settings.corrected && settings.contribute) {
                R.string.spam_guide_outcome_share
            } else {
                handling
            },
            isSpam = decision.isSpam,
            decisiveStepIndex = decision.gate,
        )
    }

    private fun modelStep(decision: Decision, settings: SpamGuideSettings): SpamGuideStep {
        val details = when {
            decision == Decision.CORRECTED_NOTICE -> listOf(
                if (settings.modelEnabled && settings.learningEnabled) R.string.spam_guide_similar_notice
                else R.string.spam_guide_similar_paused,
            )
            decision == Decision.PUBLIC_MISSED && settings.corrected -> listOf(R.string.spam_guide_similar_paused)
            else -> emptyList()
        }
        val explanation = when (decision) {
            Decision.WHITELIST -> R.string.spam_guide_white_skips
            Decision.KEYWORD -> R.string.spam_guide_keyword_skips
            else -> decision.explanation
        }
        val state = when {
            decision.gate < 2 || decision == Decision.MODEL_OFF -> SpamGuideStepState.SKIPPED
            decision.isSpam == true -> SpamGuideStepState.SPAM
            else -> SpamGuideStepState.ALLOW
        }
        return SpamGuideStep(R.string.spam_guide_gate_model, state, explanation, details)
    }

    @StringRes
    private fun handlingSummary(decision: Decision, settings: SpamGuideSettings): Int = when {
        decision == Decision.CORRECTED_NOTICE -> R.string.spam_guide_handling_corrected_notice
        decision == Decision.CORRECTED_SAMPLE -> R.string.spam_guide_handling_corrected_sample
        decision.isSpam == null -> R.string.spam_guide_handling_unrated
        decision.isSpam == false -> R.string.spam_guide_handling_normal
        !settings.muteSpam -> R.string.spam_guide_handling_notify
        else -> when (settings.autoAction) {
            SpamAutoAction.NONE -> R.string.spam_guide_handling_silent
            SpamAutoAction.MARK_READ -> R.string.spam_guide_handling_read
            SpamAutoAction.DELETE -> R.string.spam_guide_handling_delete
        }
    }

    private fun contributionSteps(scenario: SpamGuideScenario, settings: SpamGuideSettings): List<Int> = when {
        !settings.corrected && (settings.contribute || scenario == SpamGuideScenario.SHARED_SAMPLE) ->
            listOf(R.string.spam_guide_share_needs_correction)
        !settings.corrected -> emptyList()
        !settings.contribute -> listOf(R.string.spam_guide_share_local_only)
        scenario == SpamGuideScenario.SHARED_SAMPLE -> listOf(
            R.string.spam_guide_share_redact,
            R.string.spam_guide_share_review,
            R.string.spam_guide_share_update,
        )
        else -> listOf(R.string.spam_guide_share_optional)
    }
}
