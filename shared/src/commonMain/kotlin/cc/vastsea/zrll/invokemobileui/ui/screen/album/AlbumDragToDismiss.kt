package cc.vastsea.zrll.invokemobileui.ui.screen.album

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class AlbumDismissDrag {
    var offset by mutableFloatStateOf(0f)
        internal set
    var input: Modifier = Modifier
        internal set
}

@Composable
internal fun albumDragToDismiss(canStart: () -> Boolean, onDismiss: () -> Unit): AlbumDismissDrag {
    val drag = remember { AlbumDismissDrag() }
    val scope = rememberCoroutineScope()
    val latestCanStart = rememberUpdatedState(canStart)
    val latestDismiss = rememberUpdatedState(onDismiss)
    drag.input = Modifier.pointerInput(drag) {
        var settle: Job? = null
        fun returnToRest(velocity: Float = 0f) {
            if (drag.offset == 0f) return
            settle?.cancel()
            settle = scope.launch {
                animate(
                    initialValue = drag.offset,
                    targetValue = 0f,
                    initialVelocity = velocity,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
                ) { value, _ -> drag.offset = value.coerceAtLeast(0f) }
            }
        }
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.type != PointerType.Touch || !latestCanStart.value()) return@awaitEachGesture
            settle?.cancel()
            val velocity = VelocityTracker()
            velocity.addPosition(down.uptimeMillis, down.position)
            var dragging = false
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null || change.isConsumed || event.changes.count { it.pressed } > 1 || !latestCanStart.value()) {
                    returnToRest()
                    break
                }
                velocity.addPosition(change.uptimeMillis, change.position)
                if (!change.pressed) {
                    val speed = velocity.calculateVelocity().y
                    val threshold = minOf(112.dp.toPx(), size.height * 0.24f)
                    if (dragging && drag.offset >= threshold / 3f && drag.offset + speed.coerceAtLeast(0f) * 0.10f >= threshold) {
                        latestDismiss.value()
                    } else {
                        returnToRest(speed)
                    }
                    break
                }
                if (!dragging) {
                    val movement = change.position - down.position
                    val slop = viewConfiguration.touchSlop
                    if (abs(movement.x) > slop && abs(movement.x) >= abs(movement.y) || movement.y < -slop) {
                        returnToRest()
                        break
                    }
                    if (movement.y <= slop) continue
                    dragging = true
                    drag.offset += movement.y - slop
                } else {
                    drag.offset = (drag.offset + change.positionChange().y).coerceAtLeast(0f)
                }
                change.consume()
            }
        }
    }
    return drag
}
