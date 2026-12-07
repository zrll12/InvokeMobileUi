package cc.vastsea.zrll.invokemobileui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import cc.vastsea.zrll.invokemobileui.invoke.ConnectionState
import cc.vastsea.zrll.invokemobileui.invoke.InvokeApi
import cc.vastsea.zrll.invokemobileui.invoke.createHttpClient
import cc.vastsea.zrll.invokemobileui.invoke.rememberPlatformServices
import cc.vastsea.zrll.invokemobileui.ui.navigation.Workspace
import cc.vastsea.zrll.invokemobileui.ui.screen.ConnectionScreen
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.ColorSchemeMode
import io.github.suqi8.coui.kmp.theme.ThemeController

@Composable
fun App() {
    val platform = rememberPlatformServices()
    val scope = rememberCoroutineScope()
    val client = remember { createHttpClient() }
    val api = remember(client) { InvokeApi(client) }
    val state = remember(api, platform, scope) { ConnectionState(api, platform, scope) }
    val theme = remember { ThemeController(ColorSchemeMode.System) }
    DisposableEffect(client) { onDispose { client.close() } }
    LaunchedEffect(state) { state.restore() }

    COUITheme(controller = theme) {
        val active = state.connection
        if (active == null) {
            ConnectionScreen(state)
        } else {
            Workspace(api, active, state, platform)
        }
    }
}
