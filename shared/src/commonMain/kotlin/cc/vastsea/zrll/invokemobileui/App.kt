package cc.vastsea.zrll.invokemobileui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import io.github.hristogochev.vortex.navigator.Navigator
import io.github.hristogochev.vortex.tab.CurrentTabNoTransitions
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBar
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarItem
import io.github.suqi8.coui.kmp.basic.Scaffold
import io.github.suqi8.coui.kmp.basic.TopAppBar
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.ColorSchemeMode
import io.github.suqi8.coui.kmp.theme.ThemeController

private val appTabs = listOf(HomeTab, AboutTab)

@Composable
@Preview
fun App() {
    val themeController = remember { ThemeController(ColorSchemeMode.System) }
    COUITheme(controller = themeController) {
        Navigator(screen = HomeTab) { navigator ->
            val currentTab = navigator.current as AppTab
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                topBar = { TopAppBar(title = currentTab.title) },
                bottomBar = {
                    FloatingNavigationBar {
                        appTabs.forEach { tab ->
                            FloatingNavigationBarItem(
                                selected = currentTab.key == tab.key,
                                onClick = { navigator.current = tab },
                                icon = tab.icon,
                                label = tab.label,
                            )
                        }
                    }
                },
            ) { contentPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(contentPadding)
                        .consumeWindowInsets(contentPadding),
                ) {
                    CurrentTabNoTransitions(navigator)
                }
            }
        }
    }
}
