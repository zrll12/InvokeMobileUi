package cc.vastsea.zrll.invokemobileui.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cc.vastsea.zrll.invokemobileui.i18n.UiMessage
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import cc.vastsea.zrll.invokemobileui.invoke.ConnectionState
import cc.vastsea.zrll.invokemobileui.invoke.GalleryState
import cc.vastsea.zrll.invokemobileui.invoke.Project
import cc.vastsea.zrll.invokemobileui.ui.component.AppScaffold
import cc.vastsea.zrll.invokemobileui.ui.component.FormMessage
import cc.vastsea.zrll.invokemobileui.ui.component.GalleryNotice
import cc.vastsea.zrll.invokemobileui.ui.component.WorkspaceSelect
import cc.vastsea.zrll.invokemobileui.ui.component.pageContentPadding
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.choose_project
import invokemobileui.shared.generated.resources.disconnect
import invokemobileui.shared.generated.resources.loading_projects
import invokemobileui.shared.generated.resources.new_project
import invokemobileui.shared.generated.resources.project
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.utils.rememberCOUIFlingBehavior

@Composable
internal fun ProjectSetupScreen(gallery: GalleryState, connection: ConnectionState) {
    AppScaffold(stringResource(Res.string.choose_project)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = pageContentPadding(),
            flingBehavior = rememberCOUIFlingBehavior(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Keep the selection row composed while creating the first project, so the modal stays open.
            item(key = "project") {
                Card(Modifier.fillMaxWidth()) {
                    WorkspaceSelect(
                        title = stringResource(Res.string.project),
                        createTitle = stringResource(Res.string.new_project),
                        items = gallery.projects,
                        current = gallery.project,
                        nameOf = Project::name,
                        enabled = !gallery.loading && gallery.error == null,
                        onSelect = gallery::selectProject,
                        onCreate = gallery::createProject,
                    )
                }
            }
            if (gallery.loading && gallery.projects.isEmpty()) {
                item(key = "loading") { GalleryNotice(UiMessage(Res.string.loading_projects), busy = true) }
            }
            gallery.error?.let { message ->
                item(key = "error") { GalleryNotice(message, gallery::retry) }
            }
            item(key = "disconnect") {
                Card(Modifier.fillMaxWidth()) {
                    BasicComponent(title = stringResource(Res.string.disconnect), enabled = !connection.loading, onClick = connection::clear)
                }
            }
            connection.error?.let { message ->
                item(key = "connection-error") { FormMessage(message, error = true) }
            }
        }
    }
}
