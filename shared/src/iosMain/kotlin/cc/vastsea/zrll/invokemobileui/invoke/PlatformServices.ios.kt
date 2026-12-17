@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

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
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.create
import platform.Photos.PHAccessLevelAddOnly
import platform.Photos.PHAssetCreationRequest
import platform.Photos.PHAssetResourceCreationOptions
import platform.Photos.PHAssetResourceTypePhoto
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHPhotoLibrary
import kotlin.coroutines.resume
import platform.posix.memcpy
import platform.posix.time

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

    override suspend fun readImageCache(key: String): ImageFile? = withContext(Dispatchers.Default) {
        val path = imageCachePath(key)
        val files = NSFileManager.defaultManager
        if (!files.fileExistsAtPath(path) || !files.fileExistsAtPath("$path.type")) return@withContext null
        val data = NSData.create(contentsOfFile = path) ?: return@withContext null
        val mime = NSData.create(contentsOfFile = "$path.type")?.toByteArray()?.decodeToString() ?: return@withContext null
        ImageFile(data.toByteArray(), mime)
    }

    override suspend fun storeImageCache(key: String, image: ImageFile) = withContext(Dispatchers.Default) {
        val files = NSFileManager.defaultManager
        val directory = imageCacheDirectory()
        if (!files.fileExistsAtPath(directory)) check(files.createDirectoryAtPath(directory, true, null, null))
        val path = imageCachePath(key)
        check(files.createFileAtPath(path, image.bytes.toData(), null))
        check(files.createFileAtPath("$path.type", image.mimeType.encodeToByteArray().toData(), null))
        check(files.createFileAtPath("$path.time", (time(null).toLong() * 1000).toString().encodeToByteArray().toData(), null))
    }

    override suspend fun clearImageCache() = withContext(Dispatchers.Default) {
        val directory = imageCacheDirectory()
        if (NSFileManager.defaultManager.fileExistsAtPath(directory)) {
            check(NSFileManager.defaultManager.removeItemAtPath(directory, null))
        }
    }

    override suspend fun readImageCacheSettings(): ImageCacheSettings = withContext(Dispatchers.Default) {
        val defaults = NSUserDefaults.standardUserDefaults
        ImageCacheSettings(
            maxBytes = defaults.objectForKey("image_cache_max_bytes")?.let { (it as NSNumber).longLongValue }
                ?: ImageCacheSettings().maxBytes,
            maxAgeDays = defaults.objectForKey("image_cache_max_age_days")?.let { (it as NSNumber).intValue }
                ?: ImageCacheSettings().maxAgeDays,
        )
    }

    override suspend fun storeImageCacheSettings(settings: ImageCacheSettings) {
        val defaults = NSUserDefaults.standardUserDefaults
        defaults.setObject(settings.maxBytes, forKey = "image_cache_max_bytes")
        defaults.setObject(settings.maxAgeDays, forKey = "image_cache_max_age_days")
    }

    override suspend fun imageCacheUsage(): Long = withContext(Dispatchers.Default) {
        imageCacheFiles().sumOf { fileAttributes(it)[NSFileSize]?.let { value -> (value as NSNumber).longLongValue } ?: 0L }
    }

    override suspend fun pruneImageCache(maxBytes: Long, maxAgeMillis: Long) = withContext(Dispatchers.Default) {
        val entries = imageCacheFiles()
        val now = time(null).toLong() * 1000
        entries.filter { path ->
            val time = NSData.create(contentsOfFile = "$path.time")?.toByteArray()?.decodeToString()?.toLongOrNull()
            time != null && now - time > maxAgeMillis
        }.forEach { deleteImageCacheEntry(it) }
        var total = imageCacheUsage()
        entries.filter { NSFileManager.defaultManager.fileExistsAtPath(it) }.forEach { path ->
            if (total > maxBytes) {
                total -= fileAttributes(path)[NSFileSize]?.let { (it as NSNumber).longLongValue } ?: 0L
                deleteImageCacheEntry(path)
            }
        }
    }

    private fun imageCacheFiles(): List<String> =
        (NSFileManager.defaultManager.contentsOfDirectoryAtPath(imageCacheDirectory(), null) ?: emptyList<Any>())
            .filterIsInstance<String>().filter { it.endsWith(".data") }.map { "${imageCacheDirectory()}/$it" }

    private fun fileAttributes(path: String): Map<Any?, *> =
        NSFileManager.defaultManager.attributesOfItemAtPath(path, null) ?: emptyMap<Any?, Any>()

    private fun deleteImageCacheEntry(path: String) {
        NSFileManager.defaultManager.removeItemAtPath(path, null)
        NSFileManager.defaultManager.removeItemAtPath("$path.type", null)
        NSFileManager.defaultManager.removeItemAtPath("$path.time", null)
    }

    private fun imageCacheDirectory() = NSTemporaryDirectory() + "invoke-image-cache"

    private fun imageCachePath(key: String) =
        "${imageCacheDirectory()}/${key.hashCode().toUInt().toString(16)}.data"

}

@OptIn(kotlinx.cinterop.BetaInteropApi::class)
private fun ByteArray.toData(): NSData = usePinned {
    NSData.create(bytes = it.addressOf(0), length = size.toULong())
}

private fun NSData.toByteArray(): ByteArray = ByteArray(length.toInt()).also { bytes ->
    if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), this@toByteArray.bytes, length) }
}
