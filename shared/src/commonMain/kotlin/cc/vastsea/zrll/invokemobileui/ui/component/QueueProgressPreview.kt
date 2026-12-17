package cc.vastsea.zrll.invokemobileui.ui.component

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import cc.vastsea.zrll.invokemobileui.invoke.generation.QueueProgress
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.queue_generation_percent
import invokemobileui.shared.generated.resources.queue_generation_preview
import io.github.suqi8.coui.kmp.basic.IntentSlider
import io.github.suqi8.coui.kmp.basic.LinearProgressIndicator
import io.github.suqi8.coui.kmp.basic.Text
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun QueueProgressPreview(progress: QueueProgress?) {
    val fraction = progress?.fraction
    val message = progress?.message.orEmpty()
    if (message.isNotBlank()) Text(message)
    if (fraction == null) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    } else {
        AnimatedQueueProgress(fraction)
    }

    val frame = progress?.image ?: return
    val preview by produceState<ImageBitmap?>(null, frame) {
        value = withContext(Dispatchers.Default) { frame.decode() }
    }
    preview?.let {
        Image(
            bitmap = it,
            contentDescription = stringResource(Res.string.queue_generation_preview),
            modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp),
            contentScale = ContentScale.Fit,
        )
    }
}

private val QueueProgressAnimation = tween<Float>(
    durationMillis = 150,
    easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f),
)

@Composable
private fun AnimatedQueueProgress(fraction: Float) {
    val displayFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = QueueProgressAnimation,
        label = "Queue generation progress",
    )
    Text(stringResource(Res.string.queue_generation_percent, (displayFraction * 100).roundToInt()))
    IntentSlider(
        value = displayFraction,
        onValueChange = {},
        modifier = Modifier.fillMaxWidth(),
        enabled = false,
        horizontalPadding = 0.dp,
    )
}
