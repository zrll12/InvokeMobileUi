package cc.vastsea.zrll.invokemobileui.ui.navigation

import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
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
import cc.vastsea.zrll.invokemobileui.ui.tab.WorkspaceTabBar
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.back
import io.github.hristogochev.vortex.navigator.Navigator
import io.github.hristogochev.vortex.screen.CurrentScreen
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Back
import io.github.suqi8.coui.kmp.shader.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.theme.COUITheme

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
            val galleryGrid = key(project.id, gallery.board?.id) { rememberLazyGridState() }
            val tabIndex = rememberSaveable { mutableIntStateOf(0) }
            val tabs = remember(tabIndex) { WorkspaceTabSelection(tabIndex) }
            CompositionLocalProvider(
                LocalGeneration provides GenerationWorkspace(project, form, queue, catalog),
                LocalGalleryGrid provides galleryGrid,
                LocalWorkspaceTabs provides tabs,
            ) {
                Navigator(screen = WorkspaceHome) { navigator ->
                    val atHome = navigator.current == WorkspaceHome
                    val backdropColor = COUITheme.colorScheme.backgroundWithCard
                    val backdrop = if (isRuntimeShaderSupported()) {
                        rememberLayerBackdrop {
                            drawRect(backdropColor)
                            drawContent()
                        }
                    } else null
                    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                    Box(Modifier.fillMaxSize()) {
                        CurrentScreen(
                            navigator = navigator,
                            modifier = Modifier.fillMaxSize()
                                .background(Color.Black)
                                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
                        ) { displayedScreen ->
                            if (displayedScreen is PhotoScreen || displayedScreen == WorkspaceHome) {
                                key(project.id) { displayedScreen.Content() }
                            } else {
                                val screen = displayedScreen as WorkspaceScreen
                                AppScaffold(
                                    title = stringResource(screen.title),
                                    pageKey = screen.key,
                                    navigationIcon = {
                                        if (navigator.canPop) {
                                            IconButton(onClick = { navigator.pop() }) {
                                                Icon(COUIIcons.Back, contentDescription = stringResource(Res.string.back))
                                            }
                                        }
                                    },
                                ) {
                                    key(project.id) { screen.Content() }
                                }
                            }
                        }
                        WorkspaceTabBar(
                            selectedTab = tabs.selected,
                            visible = atHome && !keyboardVisible,
                            backdrop = backdrop,
                            modifier = Modifier.align(Alignment.BottomCenter),
                            onSelect = { tab ->
                                if (navigator.current == WorkspaceHome && tabs.selected != tab) {
                                    tabs.select(tab)
                                    if (tab == GalleryTab && !gallery.loading) gallery.refresh()
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
