package cc.vastsea.zrll.invokemobileui.ui.navigation

import androidx.compose.runtime.staticCompositionLocalOf
import cc.vastsea.zrll.invokemobileui.invoke.ConnectionState
import cc.vastsea.zrll.invokemobileui.invoke.GalleryState
import cc.vastsea.zrll.invokemobileui.invoke.PlatformServices
import cc.vastsea.zrll.invokemobileui.invoke.ServerConnection

internal val LocalGallery = staticCompositionLocalOf<GalleryState> { error("Gallery is unavailable.") }
internal val LocalServer = staticCompositionLocalOf<ServerConnection> { error("Server is unavailable.") }
internal val LocalConnectionState = staticCompositionLocalOf<ConnectionState> { error("Connection state is unavailable.") }
internal val LocalGalleryPlatform = staticCompositionLocalOf<PlatformServices> { error("Platform services are unavailable.") }
