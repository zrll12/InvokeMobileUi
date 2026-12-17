package cc.vastsea.zrll.invokemobileui.ui.screen.album

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.ui.unit.dp
import cc.vastsea.zrll.invokemobileui.i18n.UiMessage
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import cc.vastsea.zrll.invokemobileui.invoke.ImageFile
import cc.vastsea.zrll.invokemobileui.invoke.connectionError
import cc.vastsea.zrll.invokemobileui.ui.component.FormMessage
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalGallery
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalGalleryPlatform
import invokemobileui.shared.generated.resources.*
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.CircularProgressIndicator
import io.github.suqi8.coui.kmp.basic.Text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun AlbumPhoto(name: String, onDismiss: () -> Unit, onExportState: @Composable (Boolean, (Boolean) -> Unit) -> Unit) {
    val state = LocalGallery.current
    val platform = LocalGalleryPlatform.current
    val scope = rememberCoroutineScope()
    var original by remember(state, name) { mutableStateOf<Pair<ImageFile, ImageBitmap>?>(null) }
    val thumbnail = albumThumbnail(state, name)
    var error by remember { mutableStateOf<UiMessage?>(null) }
    var message by remember { mutableStateOf<UiMessage?>(null) }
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
                    if (platform.saveImage(name, file)) message = UiMessage(Res.string.image_saved)
                } else platform.shareImage(name, file)
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                actionError = true
                message = if (save) UiMessage(Res.string.save_image_error)
                else UiMessage(Res.string.share_image_error)
            } finally {
                exporting = false
            }
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val image = original?.second ?: thumbnail
        if (image != null) ZoomableImage(image, name, onDismiss)
        if (loading && thumbnail == null) CircularProgressIndicator()
        if (error != null || message != null) {
            Column(
                Modifier.align(Alignment.BottomCenter).padding(16.dp).background(Color(0xFF202128)).padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                error?.let {
                    FormMessage(it, error = true)
                    Button(onClick = { retry++ }) { Text(stringResource(Res.string.retry_original)) }
                }
                message?.let { FormMessage(it, error = actionError) }
            }
        }
        if (loading && thumbnail != null) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp), size = 20.dp)
        }
    }
    onExportState(original != null && !exporting, ::export)
}
