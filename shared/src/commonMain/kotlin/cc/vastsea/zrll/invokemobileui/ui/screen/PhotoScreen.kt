package cc.vastsea.zrll.invokemobileui.ui.screen

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import cc.vastsea.zrll.invokemobileui.invoke.ImageFile
import cc.vastsea.zrll.invokemobileui.invoke.connectionError
import cc.vastsea.zrll.invokemobileui.ui.component.FormMessage
import cc.vastsea.zrll.invokemobileui.ui.component.LocalPageInsets
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalGallery
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalGalleryPlatform
import cc.vastsea.zrll.invokemobileui.ui.navigation.WorkspaceScreen
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.basic.CircularProgressIndicator
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlin.math.min
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class PhotoScreen(
    private val name: String,
    private val width: Int,
    private val height: Int,
) : WorkspaceScreen {
    override val key: String get() = "photo:$name"
    override val title = "Image"

    @Composable
    override fun Content() {
        val state = LocalGallery.current
        val platform = LocalGalleryPlatform.current
        val scope = rememberCoroutineScope()
        var original by remember(state, name) { mutableStateOf<Pair<ImageFile, ImageBitmap>?>(null) }
        val thumbnail = remember(state, name) { state.cachedThumbnail(name) }
        var error by remember { mutableStateOf<String?>(null) }
        var message by remember { mutableStateOf<String?>(null) }
        var actionError by remember { mutableStateOf(false) }
        var loading by remember { mutableStateOf(true) }
        var exporting by remember { mutableStateOf(false) }
        var retry by remember { mutableStateOf(0) }
        LaunchedEffect(state, name, retry) {
            loading = true
            error = null
            try {
                original = state.original(name)
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                if (!state.handleUnauthorized(failure)) error = connectionError(failure)
            } finally {
                loading = false
            }
        }

        fun export(save: Boolean) {
            val file = original?.first ?: return
            if (exporting) return
            message = null
            actionError = false
            exporting = true
            scope.launch {
                try {
                    if (save) {
                        if (platform.saveImage(name, file)) message = "Image saved."
                    } else platform.shareImage(name, file)
                } catch (failure: CancellationException) {
                    throw failure
                } catch (failure: Exception) {
                    actionError = true
                    message = if (save) "Could not save the image. Check storage or photo access."
                    else "Could not open the share sheet."
                } finally {
                    exporting = false
                }
            }
        }

        Column(
            Modifier.fillMaxSize().padding(LocalPageInsets.current),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.weight(1f).fillMaxWidth().background(COUITheme.colorScheme.card),
                contentAlignment = Alignment.Center,
            ) {
                val image = original?.second ?: thumbnail
                if (image != null) ZoomableImage(image, name)
                if (loading && thumbnail == null) CircularProgressIndicator()
            }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("$width × $height", color = COUITheme.colorScheme.labelSecondary)
                error?.let {
                    FormMessage(it, error = true)
                    Button(onClick = { retry++ }) { Text("Retry original") }
                }
                if (loading && thumbnail != null) FormMessage("Loading original…", error = false)
                message?.let { FormMessage(it, error = actionError) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { export(true) },
                        enabled = original != null && !exporting,
                        modifier = Modifier.weight(1f),
                    ) { Text("Save image") }
                    Button(
                        onClick = { export(false) },
                        enabled = original != null && !exporting,
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        modifier = Modifier.weight(1f),
                    ) { Text(platform.shareLabel) }
                }
            }
        }
    }
}

@Composable
private fun ZoomableImage(image: ImageBitmap, description: String) {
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

    Box(
        Modifier.fillMaxSize().clipToBounds()
            .onSizeChanged {
                viewport = it
                scale = 1f
                translation = Offset.Zero
            }
            .pointerInput(image) {
                detectTransformGestures { centroid, pan, zoom, _ -> transform(centroid, pan, zoom) }
            }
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
                translationY = translation.y
            },
            contentScale = ContentScale.Fit,
        )
    }
}
