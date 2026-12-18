package cc.vastsea.zrll.invokemobileui.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.ColorSchemeMode
import io.github.suqi8.coui.kmp.theme.ThemeController
import androidx.compose.ui.unit.dp
import cc.vastsea.zrll.invokemobileui.invoke.GalleryImage
import cc.vastsea.zrll.invokemobileui.invoke.GalleryImageMetadata
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalWorkspaceTabs
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalGallery
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalGeneration
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalGalleryPlatform
import cc.vastsea.zrll.invokemobileui.ui.navigation.WorkspaceScreen
import cc.vastsea.zrll.invokemobileui.ui.screen.album.*
import cc.vastsea.zrll.invokemobileui.ui.tab.GenerateTab
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.image
import io.github.hristogochev.vortex.navigator.LocalNavigator
import io.github.hristogochev.vortex.transitions.SlideTransition
import io.github.suqi8.coui.kmp.basic.Scaffold
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class PhotoScreen(
    private val name: String,
    private val width: Int,
    private val height: Int,
    private val boardId: String? = null,
) : WorkspaceScreen {
    override val key: String get() = "photo:$name"
    override val title get() = Res.string.image
    override val onAppearTransition get() = SlideTransition.Horizontal.Appear
    override val onDisappearTransition get() = SlideTransition.Horizontal.Disappear

    @Composable
    override fun Content() {
        LocalGalleryPlatform.current.AlbumSystemBars()
        val gallery = LocalGallery.current
        val form = LocalGeneration.current.form
        val navigator = checkNotNull(LocalNavigator.current)
        val tabs = LocalWorkspaceTabs.current
        val inAlbum = boardId != null && gallery.board?.id == boardId
        val photos = remember(inAlbum, gallery.images) {
            if (inAlbum && gallery.images.any { it.name == name }) gallery.images
            else listOf(GalleryImage(name, width, height))
        }
        val pager = rememberPagerState(initialPage = photos.indexOfFirst { it.name == name }.coerceAtLeast(0)) { photos.size }
        val current = pager.settledPage.coerceIn(photos.indices)
        val scope = rememberCoroutineScope()
        LaunchedEffect(inAlbum, current, photos.size, gallery.loading) {
            if (inAlbum && current >= photos.lastIndex - 2 && gallery.error == null) gallery.nextPage()
        }
        var canExport by remember(photos[current].name) { mutableStateOf(false) }
        val export = remember(photos[current].name) { AlbumExport() }
        val photo = photos[current]
        var showInfo by remember(photo.name) { mutableStateOf(false) }
        val metadata = key(gallery, photo.name) {
            val result by produceState<GalleryImageMetadata?>(null) {
                value = try {
                    gallery.metadata(photo.name)
                } catch (failure: CancellationException) {
                    throw failure
                } catch (failure: Exception) {
                    gallery.handleUnauthorized(failure)
                    null
                }
            }
            result
        }
        COUITheme(controller = remember { ThemeController(ColorSchemeMode.Dark) }) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.Black,
            ) {
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                    Column(
                        Modifier.fillMaxSize(),
                    ) {
                        AlbumHeader(photos[current], current, photos.size, gallery.board?.name.takeIf { inAlbum }) { navigator.pop() }
                        HorizontalPager(
                            state = pager,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            key = { photos[it].name },
                        ) { index ->
                            val photo = photos[index]
                            if (index == current) {
                                AlbumPhoto(photo.name, onDismiss = { navigator.pop() }) { ready, open ->
                                    SideEffect {
                                        canExport = ready
                                        export.action = open
                                    }
                                }
                            } else {
                                AlbumPreview(photo.name, Modifier.fillMaxSize())
                            }
                        }
                        if (photos.size > 1) {
                            AlbumFilmstrip(photos, current) { index -> scope.launch { pager.scrollToPage(index) } }
                        }
                        AlbumActions(
                            enabled = canExport && !pager.isScrollInProgress,
                            hasInfo = metadata != null,
                            onInfo = { showInfo = true },
                            export = { save -> export.action(save) },
                        )
                        if (metadata != null) {
                            AlbumInfoOverlay(photo, metadata, showInfo, onDismiss = { showInfo = false }) { prompt ->
                                form.importPrompt(
                                    prompt,
                                    photo.width,
                                    photo.height,
                                    metadata.steps,
                                    metadata.seed,
                                )
                                showInfo = false
                                navigator.popAll()
                                tabs.select(GenerateTab)
                            }
                        }
                    }
                }
            }
        }
    }
}

private class AlbumExport(var action: (Boolean) -> Unit = {})
