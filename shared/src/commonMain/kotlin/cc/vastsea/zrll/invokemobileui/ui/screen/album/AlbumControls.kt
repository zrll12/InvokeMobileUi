package cc.vastsea.zrll.invokemobileui.ui.screen.album

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import cc.vastsea.zrll.invokemobileui.invoke.GalleryImage
import cc.vastsea.zrll.invokemobileui.invoke.GalleryState
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalGallery
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalGalleryPlatform
import invokemobileui.shared.generated.resources.*
import io.github.suqi8.coui.kmp.basic.FloatingToolbar
import io.github.suqi8.coui.kmp.basic.FloatingToolbarDefaults
import io.github.suqi8.coui.kmp.basic.FloatingToolbarItem
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Back
import io.github.suqi8.coui.kmp.icon.extended.Download
import io.github.suqi8.coui.kmp.icon.extended.Share
import io.github.suqi8.coui.kmp.icon.extended.Info
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.CancellationException

@Composable
internal fun AlbumHeader(photo: GalleryImage, index: Int, count: Int, boardName: String?, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(COUIIcons.Back, contentDescription = stringResource(Res.string.back))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(boardName ?: stringResource(Res.string.image), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val dimensions = stringResource(Res.string.image_dimensions, photo.width, photo.height)
            val position = if (count > 1) stringResource(Res.string.album_photo_position, index + 1, count) else null
            Text(listOfNotNull(position, dimensions).joinToString(" · "), color = COUITheme.colorScheme.labelSecondary)
        }
    }
}

@Composable
internal fun AlbumFilmstrip(photos: List<GalleryImage>, selected: Int, onSelect: (Int) -> Unit) {
    val strip = rememberLazyListState(initialFirstVisibleItemIndex = (selected - 2).coerceAtLeast(0))
    LaunchedEffect(selected) {
        if (strip.layoutInfo.visibleItemsInfo.none { it.index == selected }) {
            strip.scrollToItem((selected - 2).coerceAtLeast(0))
        }
    }
    LazyRow(
        state = strip,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(photos, key = { _, photo -> photo.name }) { index, photo ->
            val active = selected == index
            val shape = RoundedCornerShape(9.dp)
            Box(
                Modifier.size(52.dp).clip(shape)
                    .border(2.dp, if (active) Color(0xFFD3DEFF) else Color.Transparent, shape)
                    .semantics { this.selected = active }
                    .clickable(role = Role.Button) { onSelect(index) }
                    .padding(3.dp),
            ) {
                AlbumPreview(
                    photo.name, Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).background(Color(0xFF272930)),
                    crop = true,
                    description = stringResource(Res.string.album_photo_position, index + 1, photos.size),
                )
            }
        }
    }
}

@Composable
internal fun AlbumPreview(name: String, modifier: Modifier, crop: Boolean = false, description: String? = null) {
    val bitmap = albumThumbnail(LocalGallery.current, name)
    Box(modifier, contentAlignment = Alignment.Center) {
        bitmap?.let {
            Image(it, contentDescription = description, modifier = Modifier.fillMaxSize(),
                contentScale = if (crop) ContentScale.Crop else ContentScale.Fit)
        }
    }
}

@Composable
internal fun albumThumbnail(gallery: GalleryState, name: String): ImageBitmap? = key(gallery, name) {
    val bitmap by produceState<ImageBitmap?>(null, gallery, name) {
        try {
            value = gallery.thumbnail(name)
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            gallery.handleUnauthorized(failure)
        }
    }
    bitmap
}

@Composable
internal fun AlbumActions(
    enabled: Boolean,
    hasInfo: Boolean,
    onInfo: () -> Unit,
    export: (Boolean) -> Unit,
) {
    val shareLabel = stringResource(LocalGalleryPlatform.current.shareLabel)
    val saveLabel = stringResource(Res.string.save_image)
    val infoLabel = stringResource(Res.string.album_info)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compactMargin = FloatingToolbarDefaults.HorizontalOutSidePaddingCompact
        val sideMargin = FloatingToolbarDefaults.horizontalOutSidePadding(maxWidth)
        val infoWidth = FloatingToolbarDefaults.ItemMinWidth
        val sideClearance = sideMargin + infoWidth + FloatingToolbarDefaults.MinGroupSpacing
        // The centered toolbar already pads both edges, so reserve only the remaining clearance.
        val actionsWidth = (maxWidth - (sideClearance - compactMargin) * 2).coerceAtLeast(0.dp)
        FloatingToolbar(
            modifier = Modifier.align(Alignment.Center).width(actionsWidth),
            items = listOf(
                FloatingToolbarItem(
                    key = "share", icon = COUIIcons.Share, title = shareLabel,
                    enabled = enabled, onClick = { export(false) },
                ),
                FloatingToolbarItem(
                    key = "save", icon = COUIIcons.Download, title = saveLabel,
                    enabled = enabled, onClick = { export(true) },
                ),
            ),
            defaultWindowInsetsPadding = false,
        )
        // Keep COUI's group state alive so it scales the info capsule in and out.
        FloatingToolbar(
            modifier = Modifier.align(Alignment.CenterEnd)
                .padding(end = sideMargin - compactMargin)
                .width(infoWidth + compactMargin * 2),
            items = if (hasInfo) listOf(
                FloatingToolbarItem(
                    key = "info", icon = COUIIcons.Info, title = infoLabel, onClick = onInfo,
                ),
            ) else emptyList(),
            defaultWindowInsetsPadding = false,
        )
    }
}
