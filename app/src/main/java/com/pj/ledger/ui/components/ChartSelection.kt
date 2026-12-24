package com.pj.ledger.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

internal class ChartSelections {
    val values = mutableSetOf<MutableState<String?>>()
}

internal val LocalChartSelections = staticCompositionLocalOf<ChartSelections?> { null }

@Composable
internal fun rememberChartSelection(): MutableState<String?> {
    val scope = LocalChartSelections.current
    val selection = remember { mutableStateOf<String?>(null) }
    DisposableEffect(scope) {
        scope?.values?.add(selection)
        onDispose { scope?.values?.remove(selection) }
    }
    return selection
}

/** Observe a completed tap before children handle it. The tapped chart can set its new
 * selection during the main pass. Never consume events or clear during a drag or scroll.
 */
internal fun Modifier.dismissChartsOnTap(scope: ChartSelections) = pointerInput(scope) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val origin = down.position
        do {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
            if (change.id != down.id || (change.position - origin).getDistance() > viewConfiguration.touchSlop) break
            if (!change.pressed) {
                scope.values.forEach { it.value = null }
                break
            }
        } while (true)
    }
}
