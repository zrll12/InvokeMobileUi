package cc.vastsea.zrll.invokemobileui.ui.navigation

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.staticCompositionLocalOf
import cc.vastsea.zrll.invokemobileui.invoke.ConnectionState
import cc.vastsea.zrll.invokemobileui.invoke.GalleryState
import cc.vastsea.zrll.invokemobileui.invoke.Project
import cc.vastsea.zrll.invokemobileui.invoke.PlatformServices
import cc.vastsea.zrll.invokemobileui.invoke.ServerConnection
import cc.vastsea.zrll.invokemobileui.invoke.generation.GenerationCatalog
import cc.vastsea.zrll.invokemobileui.invoke.generation.GenerationQueue
import cc.vastsea.zrll.invokemobileui.invoke.generation.GenerationForm

internal val LocalGallery = staticCompositionLocalOf<GalleryState> { error("Gallery is unavailable.") }
internal val LocalGalleryGrid = staticCompositionLocalOf<LazyGridState> { error("Gallery grid is unavailable.") }
internal val LocalServer = staticCompositionLocalOf<ServerConnection> { error("Server is unavailable.") }
internal val LocalConnectionState = staticCompositionLocalOf<ConnectionState> { error("Connection state is unavailable.") }
internal val LocalGalleryPlatform = staticCompositionLocalOf<PlatformServices> { error("Platform services are unavailable.") }


internal data class GenerationWorkspace(
    val project: Project,
    val form: GenerationForm,
    val queue: GenerationQueue,
    val catalog: GenerationCatalog,
)

internal val LocalGeneration = staticCompositionLocalOf<GenerationWorkspace> { error("Generation is unavailable.") }
