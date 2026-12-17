@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package cc.vastsea.zrll.invokemobileui.invoke

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDefaults
import platform.Foundation.create
import platform.Photos.PHAccessLevelAddOnly
import platform.Photos.PHAssetCreationRequest
import platform.Photos.PHAssetResourceCreationOptions
import platform.Photos.PHAssetResourceTypePhoto
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHPhotoLibrary
import kotlin.coroutines.resume

interface IosConnectionStorage {
    fun readConnection(): String?
    fun writeConnection(value: String): Boolean
    fun deleteConnection(): Boolean
    fun shareImage(filePath: String): Boolean
}

internal val LocalConnectionStorage = staticCompositionLocalOf<IosConnectionStorage> {
    error("iOS connection storage is required.")
}

@Composable
internal actual fun rememberPlatformServices(): PlatformServices {
    val storage = LocalConnectionStorage.current
    return remember(storage) { IosServices(storage) }
}

private class IosServices(private val storage: IosConnectionStorage) : PlatformServices {
    override fun readLanguage(): String? = NSUserDefaults.standardUserDefaults.stringForKey("app_language")

    override fun saveLanguage(tag: String) {
        NSUserDefaults.standardUserDefaults.setObject(tag, forKey = "app_language")
    }

    override suspend fun readGenerationQueue(key: String): String? =
        NSUserDefaults.standardUserDefaults.stringForKey("generation:$key")

    override suspend fun storeGenerationQueue(key: String, value: String) {
        val defaults = NSUserDefaults.standardUserDefaults
        defaults.setObject(value, forKey = "generation:$key")
        check(defaults.synchronize())
    }

    override suspend fun readWorkspace(address: ServerAddress): WorkspaceSelection? =
        NSUserDefaults.standardUserDefaults.stringForKey("workspace:${address.value}")?.let {
            invokeJson.decodeFromString<WorkspaceSelection>(it)
        }

    override suspend fun storeWorkspace(address: ServerAddress, selection: WorkspaceSelection) {
        NSUserDefaults.standardUserDefaults.setObject(invokeJson.encodeToString(selection), forKey = "workspace:${address.value}")
    }

    override suspend fun readConnection(): ServerConnection? = withContext(Dispatchers.Default) {
        storage.readConnection()?.let { invokeJson.decodeFromString<ServerConnection>(it) }
    }

    override suspend fun storeConnection(connection: ServerConnection) = withContext(Dispatchers.Default) {
        check(storage.writeConnection(invokeJson.encodeToString(connection)))
    }

    override suspend fun clearConnection() = withContext(Dispatchers.Default) {
        check(storage.deleteConnection())
    }

    override suspend fun saveImage(name: String, image: ImageFile): Boolean {
        val allowed = suspendCancellableCoroutine { continuation ->
            PHPhotoLibrary.requestAuthorizationForAccessLevel(PHAccessLevelAddOnly) { status ->
                if (continuation.isActive) {
                    continuation.resume(status == PHAuthorizationStatusAuthorized || status == PHAuthorizationStatusLimited)
                }
            }
        }
        check(allowed) { "Could not save to Photos. Check the app’s Photos access in Settings." }
        val data = withContext(Dispatchers.Default) { image.bytes.toData() }
        val fileName = exportName(name, image.mimeType)
        return suspendCancellableCoroutine { continuation ->
            PHPhotoLibrary.sharedPhotoLibrary().performChanges(
                changeBlock = {
                    val options = PHAssetResourceCreationOptions().apply { originalFilename = fileName }
                    PHAssetCreationRequest.creationRequestForAsset().addResourceWithType(
                        PHAssetResourceTypePhoto, data, options,
                    )
                },
                completionHandler = { success, _ ->
                    if (continuation.isActive) continuation.resume(success)
                },
            )
        }.also { check(it) { "Could not save to Photos. Check the app’s Photos access in Settings." } }
    }

    override suspend fun shareImage(name: String, image: ImageFile) {
        val path = withContext(Dispatchers.Default) {
            val directory = NSTemporaryDirectory() + "invoke-" + NSUUID().UUIDString
            val files = NSFileManager.defaultManager
            check(files.createDirectoryAtPath(directory, false, null, null))
            val path = "$directory/${exportName(name, image.mimeType)}"
            check(files.createFileAtPath(path, image.bytes.toData(), null))
            path
        }
        check(storage.shareImage(path))
    }
}

@OptIn(kotlinx.cinterop.BetaInteropApi::class)
private fun ByteArray.toData(): NSData = usePinned {
    NSData.create(bytes = it.addressOf(0), length = size.toULong())
}
