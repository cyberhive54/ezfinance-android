package com.ezfinance.app.ui.navigation

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Scroll position as one monotonic value: item index dominates pixel offset. */
fun scrollTotal(firstVisibleItemIndex: Int, firstVisibleItemScrollOffsetPx: Int): Long =
    firstVisibleItemIndex.toLong() * 10_000_000L + firstVisibleItemScrollOffsetPx.toLong()

data class ChromeScroll(
    val hidden: Boolean = false,
    val upwardPx: Int = 0,
    val downwardPx: Int = 0,
)

/**
 * Pure dock-visibility reducer with two-way hysteresis: hide only after
 * roughly [hideThresholdPx] of upward travel (toward the end of the list) and
 * show again only after roughly the same downward travel (or at the list top).
 * Small reversals mid-fling never flicker the dock.
 */
fun nextChromeScroll(
    previous: ChromeScroll,
    previousTotal: Long,
    total: Long,
    hideThresholdPx: Int,
): ChromeScroll {
    if (total <= 0L) return ChromeScroll()
    val delta = total - previousTotal
    val threshold = hideThresholdPx.coerceAtLeast(1).toLong()
    return when {
        delta < 0L -> {
            if (!previous.hidden) {
                ChromeScroll()
            } else {
                val downward = previous.downwardPx.toLong() - delta
                if (downward >= threshold) {
                    ChromeScroll()
                } else {
                    ChromeScroll(
                        hidden = true,
                        upwardPx = previous.upwardPx,
                        downwardPx = if (downward > Int.MAX_VALUE) Int.MAX_VALUE else downward.toInt(),
                    )
                }
            }
        }
        delta == 0L -> previous
        else -> {
            if (previous.hidden) {
                ChromeScroll(hidden = true, upwardPx = previous.upwardPx, downwardPx = 0)
            } else {
                val upward = previous.upwardPx + delta
                ChromeScroll(
                    hidden = upward >= threshold,
                    upwardPx = if (upward > Int.MAX_VALUE) Int.MAX_VALUE else upward.toInt(),
                    downwardPx = 0,
                )
            }
        }
    }
}

/**
 * Per-screen chrome registration, hoisted into the scaffold: the visible
 * screen registers its main [LazyListState] (dock collapse derives from it).
 * Registration is identity-guarded so re-composition with the same value
 * does not loop. (The contextual page FAB was removed entirely — the dock
 * centre + is the only add affordance now.)
 */
class ScrollChromeState {
    var listState by mutableStateOf<LazyListState?>(null)
        private set

    fun registerList(state: LazyListState) {
        if (listState !== state) listState = state
    }
}

val LocalScrollChrome = compositionLocalOf<ScrollChromeState?> { null }

/** Registers the calling screen's list state with the scaffold. */
@Composable
fun RegisterScrollChrome(listState: LazyListState) {
    val chrome = LocalScrollChrome.current ?: return
    androidx.compose.runtime.SideEffect {
        chrome.registerList(listState)
    }
}
