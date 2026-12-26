package vip.mystery0.pixel.text.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sign

/**
 * 累计列表的同方向微小滚动，达到阈值后再通知调用方。
 */
@Composable
fun ObserveListScrollDirection(
    listState: LazyListState,
    reverseLayout: Boolean = false,
    onScrollDirectionChanged: (isScrollingDown: Boolean) -> Unit,
) {
    val currentOnScrollDirectionChanged by rememberUpdatedState(onScrollDirectionChanged)
    val threshold = with(LocalDensity.current) { 16.dp.roundToPx() }
    LaunchedEffect(listState, threshold, reverseLayout) {
        var previousIndex = listState.firstVisibleItemIndex
        var previousOffset = listState.firstVisibleItemScrollOffset
        var previousSize = 0
        var accumulatedDelta = 0
        snapshotFlow {
            Triple(listState.isScrollInProgress, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        }.collect { (scrolling, index, offset) ->
            // 吸顶项会固定在视口边缘，使用实际滚动位置和跨过的行高累计位移。
            val layout = listState.layoutInfo
            val size = (layout.visibleItemsInfo.find { it.index == index }?.size ?: 0) +
                layout.mainAxisItemSpacing
            val delta = when (index - previousIndex) {
                0 -> offset - previousOffset
                1 -> previousSize - previousOffset + offset
                -1 -> offset - size - previousOffset
                else -> (index - previousIndex).sign * threshold
            }
            previousIndex = index
            previousOffset = offset
            previousSize = size
            if (!scrolling) {
                accumulatedDelta = 0
            } else if (delta != 0) {
                if (delta.sign != accumulatedDelta.sign) accumulatedDelta = 0
                accumulatedDelta += delta
                if (abs(accumulatedDelta) >= threshold) {
                    currentOnScrollDirectionChanged((accumulatedDelta > 0) != reverseLayout)
                    accumulatedDelta = 0
                }
            }
        }
    }
}
