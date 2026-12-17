package cc.vastsea.zrll.invokemobileui.ui.tab

import androidx.compose.runtime.Composable
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import cc.vastsea.zrll.invokemobileui.ui.navigation.WorkspaceScreen
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBar
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarItem
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Photos
import io.github.suqi8.coui.kmp.icon.extended.Create
import io.github.suqi8.coui.kmp.icon.extended.ListView
import io.github.suqi8.coui.kmp.icon.extended.Settings

internal sealed interface WorkspaceTab : WorkspaceScreen

@Composable
internal fun WorkspaceTabBar(
    selectedTab: WorkspaceTab,
    onSelect: (WorkspaceTab) -> Unit,
) {
    FloatingNavigationBar {
        FloatingNavigationBarItem(
            selected = selectedTab == GenerateTab,
            onClick = { onSelect(GenerateTab) },
            icon = COUIIcons.Create,
            label = stringResource(GenerateTab.title),
        )
        FloatingNavigationBarItem(
            selected = selectedTab == QueueTab,
            onClick = { onSelect(QueueTab) },
            icon = COUIIcons.ListView,
            label = stringResource(QueueTab.title),
        )
        FloatingNavigationBarItem(
            selected = selectedTab == GalleryTab,
            onClick = { onSelect(GalleryTab) },
            icon = COUIIcons.Photos,
            label = stringResource(GalleryTab.title),
        )
        FloatingNavigationBarItem(
            selected = selectedTab == SettingsTab,
            onClick = { onSelect(SettingsTab) },
            icon = COUIIcons.Settings,
            label = stringResource(SettingsTab.title),
        )
    }
}
