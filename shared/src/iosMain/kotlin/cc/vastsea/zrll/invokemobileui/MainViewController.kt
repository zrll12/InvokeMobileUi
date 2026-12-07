package cc.vastsea.zrll.invokemobileui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.window.ComposeUIViewController
import cc.vastsea.zrll.invokemobileui.invoke.IosConnectionStorage
import cc.vastsea.zrll.invokemobileui.invoke.LocalConnectionStorage

fun MainViewController(storage: IosConnectionStorage) = ComposeUIViewController {
    CompositionLocalProvider(LocalConnectionStorage provides storage) {
        App()
    }
}
