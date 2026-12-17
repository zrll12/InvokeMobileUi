package cc.vastsea.zrll.invokemobileui.ui.navigation

import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import cc.vastsea.zrll.invokemobileui.invoke.ConnectionState
import cc.vastsea.zrll.invokemobileui.invoke.GalleryState
import cc.vastsea.zrll.invokemobileui.invoke.InvokeApi
import cc.vastsea.zrll.invokemobileui.invoke.PlatformServices
import cc.vastsea.zrll.invokemobileui.invoke.ServerConnection
import cc.vastsea.zrll.invokemobileui.invoke.generation.GenerationCatalog
import cc.vastsea.zrll.invokemobileui.invoke.generation.GenerationForm
import cc.vastsea.zrll.invokemobileui.invoke.generation.GenerationQueue
import cc.vastsea.zrll.invokemobileui.ui.component.AppScaffold
import cc.vastsea.zrll.invokemobileui.ui.screen.PhotoScreen
import cc.vastsea.zrll.invokemobileui.ui.screen.ProjectSetupScreen
import cc.vastsea.zrll.invokemobileui.ui.tab.GalleryTab
import cc.vastsea.zrll.invokemobileui.ui.tab.GenerateTab
import cc.vastsea.zrll.invokemobileui.ui.tab.WorkspaceTab
import cc.vastsea.zrll.invokemobileui.ui.tab.WorkspaceTabBar
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.back
import invokemobileui.shared.generated.resources.refresh_gallery
import io.github.hristogochev.vortex.navigator.Navigator
import io.github.hristogochev.vortex.screen.CurrentScreen
import io.github.suqi8.coui.kmp.basic.FloatingActionButton
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.rememberTopAppBarState
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Back
import io.github.suqi8.coui.kmp.icon.extended.Refresh

@Composable
internal fun Workspace(
    api: InvokeApi,
    connection: ServerConnection,
    state: ConnectionState,
    platform: PlatformServices,
) {
    val scope = rememberCoroutineScope()
    val gallery = remember(api, connection, scope, platform) {
        GalleryState(api, connection, scope, platform) { state.expired(connection) }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val catalog = remember(gallery) { GenerationCatalog(api, connection) { state.expired(connection) } }
    val queues = remember(gallery) { mutableMapOf<String, GenerationQueue>() }
    val forms = remember(gallery) { mutableMapOf<String, GenerationForm>() }
    LaunchedEffect(gallery) { gallery.refresh() }
    LaunchedEffect(gallery, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (gallery.error != null && !gallery.loading) gallery.retry()
            catalog.refresh()
        }
    }
    val project = gallery.project

    CompositionLocalProvider(
        LocalGallery provides gallery,
        LocalServer provides connection,
        LocalConnectionState provides state,
        LocalGalleryPlatform provides platform,
    ) {
        if (project == null) {
            ProjectSetupScreen(gallery, state)
        } else key(gallery) {
            val queue = remember(project.id) {
                queues.getOrPut(project.id) {
                    GenerationQueue(api, connection, project.id, platform, scope) { state.expired(connection) }
                }
            }
            val form = remember(project.id) { forms.getOrPut(project.id, ::GenerationForm) }
            LaunchedEffect(queue, lifecycle) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { queue.poll() }
            }
            val (galleryGrid, galleryBar) = key(project.id, gallery.board?.id) {
                rememberLazyGridState() to rememberTopAppBarState()
            }
            CompositionLocalProvider(
                LocalGeneration provides GenerationWorkspace(project, form, queue, catalog),
                LocalGalleryGrid provides galleryGrid,
            ) {
                Navigator(screen = GenerateTab) { navigator ->
                    CurrentScreen(
                        navigator = navigator,
                        modifier = Modifier.fillMaxSize().background(Color.Black),
                    ) { displayedScreen ->
                        val screen = displayedScreen as WorkspaceScreen
                        if (screen is PhotoScreen) {
                            key(project.id) { screen.Content() }
                        } else {
                            AppScaffold(
                                title = stringResource(screen.title),
                                pageKey = screen.key,
                                blurTopBar = screen == GalleryTab,
                                topBarState = galleryBar.takeIf { screen == GalleryTab },
                                navigationIcon = {
                                    if (navigator.canPop) {
                                        IconButton(onClick = { navigator.pop() }) {
                                            Icon(COUIIcons.Back, contentDescription = stringResource(Res.string.back))
                                        }
                                    }
                                },
                                floatingActionButton = {
                                    if (screen == GalleryTab) {
                                        FloatingActionButton(onClick = gallery::refresh, enabled = !gallery.loading) {
                                            Icon(COUIIcons.Refresh, contentDescription = stringResource(Res.string.refresh_gallery))
                                        }
                                    }
                                },
                                bottomBar = {
                                    if (screen is WorkspaceTab) {
                                        WorkspaceTabBar(selectedTab = screen, onSelect = {
                                            if (screen != it) {
                                                navigator.current = it
                                                if (it == GalleryTab && !gallery.loading) gallery.refresh()
                                            }
                                        })
                                    }
                                },
                            ) {
                                key(project.id) { screen.Content() }
                            }
                        }
                    }
                }
            }
        }
    }
}
