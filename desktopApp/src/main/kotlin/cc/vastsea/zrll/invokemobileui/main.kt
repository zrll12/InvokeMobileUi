package cc.vastsea.zrll.invokemobileui

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "InvokeMobileUi",
    ) {
        App()
    }
}
