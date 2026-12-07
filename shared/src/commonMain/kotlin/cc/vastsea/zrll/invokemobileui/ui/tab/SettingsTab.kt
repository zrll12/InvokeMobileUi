package cc.vastsea.zrll.invokemobileui.ui.tab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cc.vastsea.zrll.invokemobileui.invoke.Board
import cc.vastsea.zrll.invokemobileui.invoke.Project
import cc.vastsea.zrll.invokemobileui.ui.component.FormMessage
import cc.vastsea.zrll.invokemobileui.ui.component.WorkspaceSelect
import cc.vastsea.zrll.invokemobileui.ui.component.pageContentPadding
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalConnectionState
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalGallery
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalServer
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.preference.PreferenceCategory
import io.github.suqi8.coui.kmp.utils.rememberCOUIFlingBehavior

internal data object SettingsTab : WorkspaceTab {
    override val title = "Settings"

    @Composable
    override fun Content() {
        val server = LocalServer.current
        val connection = LocalConnectionState.current
        val gallery = LocalGallery.current
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = pageContentPadding(horizontal = 0.dp),
            flingBehavior = rememberCOUIFlingBehavior(),
        ) {
            item(key = "workspace") {
                PreferenceCategory(title = "Workspace")
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
                    CardListGroup {
                        item {
                            WorkspaceSelect(
                                title = "Project",
                                createTitle = "New project",
                                items = gallery.projects,
                                current = gallery.project,
                                nameOf = Project::name,
                                enabled = !gallery.loading,
                                onSelect = gallery::selectProject,
                                onCreate = gallery::createProject,
                            )
                        }
                        item {
                            WorkspaceSelect(
                                title = "Board",
                                createTitle = "New board",
                                items = gallery.boards,
                                current = gallery.board,
                                nameOf = Board::name,
                                enabled = gallery.project != null && !gallery.loading,
                                onSelect = gallery::selectBoard,
                                onCreate = gallery::createBoard,
                            )
                        }
                    }
                }
            }
            item(key = "server") {
                PreferenceCategory(title = "Connection")
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    CardListGroup {
                        item { BasicComponent(title = "Server address", summary = server.address.value) }
                        item { BasicComponent(title = "InvokeAI version", summary = server.version) }
                        item { BasicComponent(title = "Disconnect", enabled = !connection.loading, onClick = connection::clear) }
                    }
                }
            }
            (connection.error ?: gallery.selectionWarning)?.let { message ->
                item { Box(Modifier.padding(16.dp)) { FormMessage(message, error = true) } }
            }
        }
    }
}
