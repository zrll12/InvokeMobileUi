package cc.vastsea.zrll.invokemobileui.ui.tab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import cc.vastsea.zrll.invokemobileui.invoke.Board
import cc.vastsea.zrll.invokemobileui.invoke.Project
import cc.vastsea.zrll.invokemobileui.ui.component.FormMessage
import cc.vastsea.zrll.invokemobileui.ui.component.ImageCacheSettingsPanel
import cc.vastsea.zrll.invokemobileui.ui.component.LanguageSelect
import cc.vastsea.zrll.invokemobileui.ui.component.WorkspaceSelect
import cc.vastsea.zrll.invokemobileui.ui.component.pageContentPadding
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalConnectionState
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalGallery
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalServer
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.workspace
import invokemobileui.shared.generated.resources.project
import invokemobileui.shared.generated.resources.new_project
import invokemobileui.shared.generated.resources.new_board
import invokemobileui.shared.generated.resources.board
import invokemobileui.shared.generated.resources.connection
import invokemobileui.shared.generated.resources.disconnect
import invokemobileui.shared.generated.resources.invokeai_version
import invokemobileui.shared.generated.resources.image_cache
import invokemobileui.shared.generated.resources.server_address
import invokemobileui.shared.generated.resources.settings
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.preference.PreferenceCategory
import io.github.suqi8.coui.kmp.utils.rememberCOUIFlingBehavior

internal data object SettingsTab : WorkspaceTab {
    override val title get() = Res.string.settings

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
                PreferenceCategory(title = stringResource(Res.string.workspace))
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
                    CardListGroup {
                        item {
                            WorkspaceSelect(
                                title = stringResource(Res.string.project),
                                createTitle = stringResource(Res.string.new_project),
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
                                title = stringResource(Res.string.board),
                                createTitle = stringResource(Res.string.new_board),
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
                PreferenceCategory(title = stringResource(Res.string.connection))
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    CardListGroup {
                        item { BasicComponent(title = stringResource(Res.string.server_address), summary = server.address.value) }
                        item { BasicComponent(title = stringResource(Res.string.invokeai_version), summary = server.version) }
                        item { BasicComponent(title = stringResource(Res.string.disconnect), enabled = !connection.loading, onClick = connection::clear) }
                    }
                }
            }
            item(key = "cache") {
                PreferenceCategory(title = stringResource(Res.string.image_cache))
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    ImageCacheSettingsPanel(gallery)
                }
            }
            item(key = "language") {
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp)) {
                    LanguageSelect()
                }
            }
            (connection.error ?: gallery.selectionWarning)?.let { message ->
                item { Box(Modifier.padding(16.dp)) { FormMessage(message, error = true) } }
            }
        }
    }
}
