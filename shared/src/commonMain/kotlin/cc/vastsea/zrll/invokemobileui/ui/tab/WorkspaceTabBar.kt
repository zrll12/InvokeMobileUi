package cc.vastsea.zrll.invokemobileui.ui.tab

import androidx.compose.runtime.Composable
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import cc.vastsea.zrll.invokemobileui.ui.navigation.WorkspaceScreen
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBar
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarItem
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Create
import io.github.suqi8.coui.kmp.icon.extended.ListView
import io.github.suqi8.coui.kmp.icon.extended.Settings
import io.github.suqi8.coui.kmp.icon.extended.GridView
import io.github.suqi8.coui.kmp.icon.extended.GridViewFill
import io.github.suqi8.coui.kmp.icon.extended.SettingsFill
import io.github.suqi8.coui.kmp.icon.extended.Notes
import io.github.suqi8.coui.kmp.icon.extended.NotesFill
import io.github.hristogochev.vortex.transitions.FadeTransition

internal sealed interface WorkspaceTab : WorkspaceScreen {
    override val onAppearTransition get() = FadeTransition
    override val onDisappearTransition get() = FadeTransition
}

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
            icon = if (selectedTab == QueueTab) COUIIcons.NotesFill else COUIIcons.Notes,
            label = stringResource(QueueTab.title),
        )
        FloatingNavigationBarItem(
            selected = selectedTab == GalleryTab,
            onClick = { onSelect(GalleryTab) },
            icon = if (selectedTab == GalleryTab) COUIIcons.GridViewFill else COUIIcons.GridView,
            label = stringResource(GalleryTab.title),
        )
        FloatingNavigationBarItem(
            selected = selectedTab == SettingsTab,
            onClick = { onSelect(SettingsTab) },
            icon = if (selectedTab == SettingsTab) COUIIcons.SettingsFill else COUIIcons.Settings,
            label = stringResource(SettingsTab.title),
        )
    }
}
