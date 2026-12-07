package cc.vastsea.zrll.invokemobileui.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cc.vastsea.zrll.invokemobileui.invoke.ConnectionState
import cc.vastsea.zrll.invokemobileui.invoke.GalleryState
import cc.vastsea.zrll.invokemobileui.invoke.Project
import cc.vastsea.zrll.invokemobileui.ui.component.AppScaffold
import cc.vastsea.zrll.invokemobileui.ui.component.FormMessage
import cc.vastsea.zrll.invokemobileui.ui.component.GalleryNotice
import cc.vastsea.zrll.invokemobileui.ui.component.WorkspaceSelect
import cc.vastsea.zrll.invokemobileui.ui.component.pageContentPadding
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.utils.rememberCOUIFlingBehavior

@Composable
internal fun ProjectSetupScreen(gallery: GalleryState, connection: ConnectionState) {
    AppScaffold("Choose a project") {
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
                        title = "Project",
                        createTitle = "New project",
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
                item(key = "loading") { GalleryNotice("Loading projects…", busy = true) }
            }
            gallery.error?.let { message ->
                item(key = "error") { GalleryNotice(message, gallery::retry) }
            }
            item(key = "disconnect") {
                Card(Modifier.fillMaxWidth()) {
                    BasicComponent(title = "Disconnect", enabled = !connection.loading, onClick = connection::clear)
                }
            }
            connection.error?.let { message ->
                item(key = "connection-error") { FormMessage(message, error = true) }
            }
        }
    }
}
