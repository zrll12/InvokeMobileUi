package cc.vastsea.zrll.invokemobileui.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import cc.vastsea.zrll.invokemobileui.ui.component.AppScaffold
import cc.vastsea.zrll.invokemobileui.ui.tab.GalleryTab
import cc.vastsea.zrll.invokemobileui.ui.tab.WorkspaceTab
import cc.vastsea.zrll.invokemobileui.ui.tab.WorkspaceTabBarSpace
import cc.vastsea.zrll.invokemobileui.ui.tab.workspaceTabs
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.refresh_gallery
import io.github.hristogochev.vortex.screen.Screen
import io.github.suqi8.coui.kmp.basic.FloatingActionButton
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.rememberTopAppBarState
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Refresh

internal class WorkspaceTabSelection(private val index: MutableIntState) {
    val selectedIndex get() = index.intValue
    val selected get() = workspaceTabs[selectedIndex]

    fun select(tab: WorkspaceTab) {
        index.intValue = workspaceTabs.indexOf(tab)
    }
}

internal val LocalWorkspaceTabs = staticCompositionLocalOf<WorkspaceTabSelection> {
    error("Workspace tabs are unavailable.")
}

internal data object WorkspaceHome : Screen {
    @Composable
    override fun Content() {
        val tabs = LocalWorkspaceTabs.current
        val gallery = LocalGallery.current
        val projectId = LocalGeneration.current.project.id
        val galleryBar = key(projectId, gallery.board?.id) { rememberTopAppBarState() }
        val pages = remember { MutableTransitionState(tabs.selectedIndex) }
        val transition = rememberTransition(pages, label = "Workspace tabs")

        // Keep only the latest request while the current pair of pages finishes sliding.
        LaunchedEffect(tabs, pages) {
            snapshotFlow { pages.isIdle to tabs.selectedIndex }.collect { (idle, selected) ->
                if (idle) pages.targetState = selected
            }
        }

        transition.AnimatedContent(
            transitionSpec = {
                val direction = if (targetState > initialState) 1 else -1
                slideInHorizontally(tween(220)) { direction * it } togetherWith
                    slideOutHorizontally(tween(220)) { -direction * it }
            },
        ) { index ->
            val tab = workspaceTabs[index]
            val isGallery = tab == GalleryTab
            AppScaffold(
                title = stringResource(tab.title),
                pageKey = tab.key,
                blurTopBar = isGallery,
                topBarState = galleryBar.takeIf { isGallery },
                floatingActionButton = {
                    if (isGallery) {
                        FloatingActionButton(onClick = gallery::refresh, enabled = !gallery.loading) {
                            Icon(COUIIcons.Refresh, contentDescription = stringResource(Res.string.refresh_gallery))
                        }
                    }
                },
                bottomBar = { WorkspaceTabBarSpace() },
            ) {
                key(projectId) { tab.Content() }
            }
        }
    }
}
