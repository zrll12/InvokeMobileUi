package cc.vastsea.zrll.invokemobileui.ui.tab

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import cc.vastsea.zrll.invokemobileui.i18n.UiMessage
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import cc.vastsea.zrll.invokemobileui.invoke.GalleryState
import cc.vastsea.zrll.invokemobileui.ui.component.FormMessage
import cc.vastsea.zrll.invokemobileui.ui.component.GalleryNotice
import cc.vastsea.zrll.invokemobileui.ui.component.pageContentPadding
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalGallery
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalGalleryGrid
import cc.vastsea.zrll.invokemobileui.ui.screen.PhotoScreen
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.empty_board
import invokemobileui.shared.generated.resources.gallery
import invokemobileui.shared.generated.resources.loading_gallery
import invokemobileui.shared.generated.resources.no_boards
import invokemobileui.shared.generated.resources.open_image
import invokemobileui.shared.generated.resources.retry
import io.github.hristogochev.vortex.navigator.LocalNavigator
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.CircularProgressIndicator
import io.github.suqi8.coui.kmp.basic.FloatingActionButtonDefaults
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Photos
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.rememberCOUIFlingBehavior
import kotlinx.coroutines.CancellationException

internal data object GalleryTab : WorkspaceTab {
    override val title get() = Res.string.gallery

    @Composable
    override fun Content() {
        val state = LocalGallery.current
        val navigator = checkNotNull(LocalNavigator.current)
        key(state.board?.id) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(148.dp),
                state = LocalGalleryGrid.current,
                modifier = Modifier.fillMaxSize(),
                contentPadding = pageContentPadding(bottom = FloatingActionButtonDefaults.MinHeight + 24.dp),
                flingBehavior = rememberCOUIFlingBehavior(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (state.images.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        when {
                            state.loading -> GalleryNotice(UiMessage(Res.string.loading_gallery), busy = true)
                            state.error != null -> GalleryNotice(checkNotNull(state.error), state::retry)
                            state.board == null -> GalleryNotice(UiMessage(Res.string.no_boards))
                            else -> GalleryNotice(UiMessage(Res.string.empty_board))
                        }
                    }
                } else {
                    items(state.images, key = { it.name }) { image ->
                        Thumbnail(state, image.name) {
                            navigator.push(PhotoScreen(image.name, image.width, image.height, state.board?.id))
                        }
                    }
                    if (state.hasMore || state.loading || state.error != null) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            val error = state.error
                            LaunchedEffect(state.images.size, state.hasMore, state.loading, error) {
                                if (error == null) state.nextPage()
                            }
                            Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                if (error != null) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        FormMessage(error, error = true)
                                        Button(onClick = state::retry) { Text(stringResource(Res.string.retry)) }
                                    }
                                } else if (state.loading) CircularProgressIndicator(size = 24.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Thumbnail(state: GalleryState, name: String, open: () -> Unit) {
    val image by produceState<ImageBitmap?>(null, state, name) {
        try {
            value = state.thumbnail(name)
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            state.handleUnauthorized(failure)
        }
    }
    Box(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp))
            .background(COUITheme.colorScheme.card)
            .clickable(onClickLabel = stringResource(Res.string.open_image), role = Role.Button, onClick = open),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = image
        if (bitmap != null) Image(bitmap, contentDescription = name, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(COUIIcons.Photos, contentDescription = name, tint = COUITheme.colorScheme.labelSecondary)
    }
}
