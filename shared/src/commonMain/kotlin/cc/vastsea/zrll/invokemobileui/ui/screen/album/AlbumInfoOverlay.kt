package cc.vastsea.zrll.invokemobileui.ui.screen.album

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import cc.vastsea.zrll.invokemobileui.invoke.GalleryImage
import cc.vastsea.zrll.invokemobileui.invoke.GalleryImageMetadata
import invokemobileui.shared.generated.resources.*
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.overlay.OverlayDialog
import io.github.suqi8.coui.kmp.theme.COUITheme

@Composable
internal fun AlbumInfoOverlay(
    photo: GalleryImage,
    details: GalleryImageMetadata,
    show: Boolean,
    onDismiss: () -> Unit,
    onImport: (String) -> Unit,
) {
    val prompt = details.positivePrompt
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    OverlayDialog(
        show = show,
        title = stringResource(Res.string.album_image_details),
        onDismissRequest = onDismiss,
        customContent = {
            SelectionContainer {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = minOf(380.dp, windowHeight * 0.48f))
                        .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AlbumInfoField(stringResource(Res.string.album_file_name), photo.name)
                    AlbumInfoField(stringResource(Res.string.album_size), stringResource(Res.string.image_dimensions, photo.width, photo.height))
                    details.model?.let { AlbumInfoField(stringResource(Res.string.generation_model), it) }
                    details.steps?.let { AlbumInfoField(stringResource(Res.string.album_steps), it) }
                    details.seed?.let { AlbumInfoField(stringResource(Res.string.album_seed), it) }
                    prompt?.let { AlbumInfoField(stringResource(Res.string.generation_prompt), it) }
                    details.negativePrompt?.let { AlbumInfoField(stringResource(Res.string.album_negative_prompt), it) }
                    if (prompt == null) {
                        Text(stringResource(Res.string.album_no_prompt), color = COUITheme.colorScheme.labelSecondary)
                    }
                }
            }
        },
    ) {
        DialogButtonBar(
            negative = DialogButtonBarAction(text = stringResource(Res.string.album_close), onClick = onDismiss),
            positive = DialogButtonBarAction(
                text = stringResource(Res.string.album_import_prompt), enabled = prompt != null, recommended = true,
                onClick = { prompt?.let(onImport) },
            ),
        )
    }
}

@Composable
private fun AlbumInfoField(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, color = COUITheme.colorScheme.labelSecondary)
        Text(value)
    }
}
