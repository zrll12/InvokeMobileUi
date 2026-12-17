package cc.vastsea.zrll.invokemobileui.invoke

import androidx.compose.runtime.Composable
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.share

internal interface PlatformServices {
    val shareLabel get() = Res.string.share
    @Composable
    fun AlbumSystemBars() = Unit
    fun readLanguage(): String?
    fun saveLanguage(tag: String)
    val supportsPersistentLogin: Boolean get() = true
    suspend fun readConnection(): ServerConnection?
    suspend fun storeConnection(connection: ServerConnection)
    suspend fun clearConnection()
    suspend fun readGenerationQueue(key: String): String?
    suspend fun storeGenerationQueue(key: String, value: String)
    suspend fun readWorkspace(address: ServerAddress): WorkspaceSelection?
    suspend fun storeWorkspace(address: ServerAddress, selection: WorkspaceSelection)
    suspend fun allowConnection(address: ServerAddress): Boolean = true
    suspend fun saveImage(name: String, image: ImageFile): Boolean
    suspend fun shareImage(name: String, image: ImageFile)
}

@Composable
internal expect fun rememberPlatformServices(): PlatformServices

internal fun exportName(name: String, mimeType: String): String {
    val stem = name.substringBeforeLast(".").map { character ->
        if (character.isLetterOrDigit() || character in "-_") character else '_'
    }.joinToString("").take(96).ifBlank { "invoke-image" }
    val extension = when (mimeType) {
        "image/webp" -> "webp"
        "image/jpeg" -> "jpg"
        "image/gif" -> "gif"
        else -> "png"
    }
    return "$stem.$extension"
}
