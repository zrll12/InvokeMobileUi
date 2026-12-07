package cc.vastsea.zrll.invokemobileui.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import cc.vastsea.zrll.invokemobileui.invoke.ConnectionState
import cc.vastsea.zrll.invokemobileui.invoke.GalleryState
import cc.vastsea.zrll.invokemobileui.invoke.InvokeApi
import cc.vastsea.zrll.invokemobileui.invoke.PlatformServices
import cc.vastsea.zrll.invokemobileui.invoke.ServerConnection
import cc.vastsea.zrll.invokemobileui.ui.component.AppScaffold
import cc.vastsea.zrll.invokemobileui.ui.screen.ProjectSetupScreen
import cc.vastsea.zrll.invokemobileui.ui.tab.GalleryTab
import cc.vastsea.zrll.invokemobileui.ui.tab.WorkspaceTab
import cc.vastsea.zrll.invokemobileui.ui.tab.WorkspaceTabBar
import io.github.hristogochev.vortex.navigator.Navigator
import io.github.hristogochev.vortex.screen.CurrentScreenNoTransitions
import io.github.suqi8.coui.kmp.basic.FloatingActionButton
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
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
    LaunchedEffect(gallery) { gallery.refresh() }

    CompositionLocalProvider(
        LocalGallery provides gallery,
        LocalServer provides connection,
        LocalConnectionState provides state,
        LocalGalleryPlatform provides platform,
    ) {
        if (gallery.project == null) {
            ProjectSetupScreen(gallery, state)
        } else key(gallery) {
            Navigator(screen = GalleryTab) { navigator ->
                val screen = navigator.current as WorkspaceScreen
                AppScaffold(
                    title = screen.title,
                    pageKey = screen.key,
                    blurTopBar = screen == GalleryTab,
                    navigationIcon = {
                        if (navigator.canPop) {
                            IconButton(onClick = { navigator.pop() }) {
                                Icon(COUIIcons.Back, contentDescription = "Back")
                            }
                        }
                    },
                    floatingActionButton = {
                        if (screen == GalleryTab) {
                            FloatingActionButton(onClick = gallery::refresh, enabled = !gallery.loading) {
                                Icon(COUIIcons.Refresh, contentDescription = "Refresh gallery")
                            }
                        }
                    },
                    bottomBar = {
                        if (screen is WorkspaceTab) {
                            WorkspaceTabBar(selectedTab = screen, onSelect = { navigator.current = it })
                        }
                    },
                ) {
                    CurrentScreenNoTransitions(navigator)
                }
            }
        }
    }
}
