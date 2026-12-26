package vip.mystery0.pixel.text.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material3.MotionScheme
import vip.mystery0.pixel.text.domain.settings.NavigationTransitionStyle

// NavHost 的转场回调不在组合阶段，直接使用与应用主题一致的 Expressive 方案。
private val motion = MotionScheme.expressive()
private const val SLIDE_DURATION_MS = 300

internal fun navigationEnterTransition(style: NavigationTransitionStyle): EnterTransition =
    when (style) {
        NavigationTransitionStyle.DEFAULT -> slideInHorizontally(motion.defaultSpatialSpec()) { it }
        NavigationTransitionStyle.SLIDE -> slideInHorizontally(
            tween(SLIDE_DURATION_MS, easing = FastOutSlowInEasing)
        ) { it }
        NavigationTransitionStyle.FADE -> fadeIn(motion.defaultEffectsSpec())
        NavigationTransitionStyle.NONE -> EnterTransition.None
    }

// 只动画上层页面，下层保持全屏且不透明，直到上层完全覆盖。
internal fun AnimatedContentTransitionScope<*>.navigationExitTransition(
    style: NavigationTransitionStyle,
): ExitTransition = when (style) {
    NavigationTransitionStyle.DEFAULT, NavigationTransitionStyle.FADE ->
        ExitTransition.KeepUntilTransitionsFinished
    NavigationTransitionStyle.SLIDE -> slideOutHorizontally(
        tween(SLIDE_DURATION_MS, easing = FastOutSlowInEasing)
    ) { -it }
    NavigationTransitionStyle.NONE -> ExitTransition.None
}

internal fun navigationPopEnterTransition(style: NavigationTransitionStyle): EnterTransition =
    when (style) {
        NavigationTransitionStyle.SLIDE -> slideInHorizontally(
            tween(SLIDE_DURATION_MS, easing = FastOutSlowInEasing)
        ) { -it }
        else -> EnterTransition.None
    }

internal fun navigationPopExitTransition(style: NavigationTransitionStyle): ExitTransition =
    when (style) {
        NavigationTransitionStyle.DEFAULT -> slideOutHorizontally(motion.defaultSpatialSpec()) { it }
        NavigationTransitionStyle.SLIDE -> slideOutHorizontally(
            tween(SLIDE_DURATION_MS, easing = FastOutSlowInEasing)
        ) { it }
        NavigationTransitionStyle.FADE -> fadeOut(motion.defaultEffectsSpec())
        NavigationTransitionStyle.NONE -> ExitTransition.None
    }
