package cc.vastsea.zrll.invokemobileui.ui.screen.album

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlin.math.min

@Composable
internal fun ZoomableImage(image: ImageBitmap, description: String, onDismiss: () -> Unit) {
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableStateOf(1f) }
    var translation by remember { mutableStateOf(Offset.Zero) }

    fun transform(centroid: Offset, pan: Offset, zoomChange: Float) {
        if (viewport.width == 0 || viewport.height == 0) return
        val nextScale = (scale * zoomChange).coerceIn(1f, 5f)
        val center = Offset(viewport.width / 2f, viewport.height / 2f)
        val relative = centroid - center
        val updated = relative + (translation - relative) * (nextScale / scale) + pan
        val fitted = min(viewport.width.toFloat() / image.width, viewport.height.toFloat() / image.height)
        val limitX = ((image.width * fitted * nextScale - viewport.width) / 2f).coerceAtLeast(0f)
        val limitY = ((image.height * fitted * nextScale - viewport.height) / 2f).coerceAtLeast(0f)
        scale = nextScale
        translation = Offset(updated.x.coerceIn(-limitX, limitX), updated.y.coerceIn(-limitY, limitY))
    }

    val transformState = rememberTransformableState { centroid, zoom, pan, _ ->
        val focus = if (centroid.isSpecified) centroid else Offset(viewport.width / 2f, viewport.height / 2f)
        transform(focus, pan, zoom)
    }
    val dismissGesture = albumDragToDismiss(canStart = { scale == 1f }, onDismiss)
    Box(
        Modifier.fillMaxSize().clipToBounds()
            .onSizeChanged {
                viewport = it
                scale = 1f
                translation = Offset.Zero
            }
            .transformable(transformState, canPan = { scale > 1f }, lockRotationOnZoomPan = true)
            .then(dismissGesture.input)
            .pointerInput(image) {
                detectTapGestures(onDoubleTap = { position ->
                    transform(position, Offset.Zero, (if (scale > 1f) 1f else 2.5f) / scale)
                })
            },
    ) {
        Image(
            image, contentDescription = description,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = translation.x
                translationY = translation.y + dismissGesture.offset
            },
            contentScale = ContentScale.Fit,
        )
    }
}
