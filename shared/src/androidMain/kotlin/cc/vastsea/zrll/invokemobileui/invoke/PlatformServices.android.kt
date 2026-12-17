package cc.vastsea.zrll.invokemobileui.invoke

import android.app.Activity
import android.Manifest
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import cc.vastsea.zrll.invokemobileui.i18n.AppLanguage
import cc.vastsea.zrll.invokemobileui.i18n.resourceEnvironment
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.image
import invokemobileui.shared.generated.resources.share_image
import java.io.File
import java.security.MessageDigest
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.getSystemResourceEnvironment

@Composable
internal actual fun rememberPlatformServices(): PlatformServices {
    val context = LocalContext.current
    if (LocalInspectionMode.current) return remember(context) { AndroidServices(context) { true } }
    val permission = remember { LocalNetworkPermission() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permission.pending?.complete(it)
    }
    return remember(context, launcher) {
        AndroidServices(context) {
            if (Build.VERSION.SDK_INT < 37 || context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                true
            } else {
                val pending = CompletableDeferred<Boolean>()
                permission.pending = pending
                try {
                    launcher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                    pending.await()
                } finally {
                    permission.pending = null
                }
            }
        }
    }
}

private class LocalNetworkPermission {
    var pending: CompletableDeferred<Boolean>? = null
}

private class AndroidServices(
    private val context: Context,
    private val requestLocalPermission: suspend () -> Boolean,
) : PlatformServices {
    private val queuePreferences = context.getSharedPreferences("generation_queue", Context.MODE_PRIVATE)
    private val preferences = context.getSharedPreferences("invoke_connection", Context.MODE_PRIVATE)

    @Composable
    override fun AlbumSystemBars() {
        val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>().firstOrNull() ?: return
        DisposableEffect(activity) {
            val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            val previousStatus = controller.isAppearanceLightStatusBars
            val previousNavigation = controller.isAppearanceLightNavigationBars
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
            onDispose {
                controller.isAppearanceLightStatusBars = previousStatus
                controller.isAppearanceLightNavigationBars = previousNavigation
            }
        }
    }

    override fun readLanguage(): String? = preferences.getString("app_language", null)

    override fun saveLanguage(tag: String) {
        preferences.edit().putString("app_language", tag).apply()
    }

    override suspend fun allowConnection(address: ServerAddress): Boolean =
        !address.local || requestLocalPermission()

    override suspend fun readConnection(): ServerConnection? = withContext(Dispatchers.IO) {
        val value = preferences.getString("encrypted_connection", null) ?: return@withContext null
        val (iv, data) = value.split('.', limit = 2).map { Base64.decode(it, Base64.NO_WRAP) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        invokeJson.decodeFromString<ServerConnection>(cipher.doFinal(data).decodeToString())
    }

    override suspend fun storeConnection(connection: ServerConnection) = withContext(Dispatchers.IO) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val ciphertext = cipher.doFinal(invokeJson.encodeToString(connection).encodeToByteArray())
        val value = listOf(cipher.iv, ciphertext).joinToString(".") { Base64.encodeToString(it, Base64.NO_WRAP) }
        check(preferences.edit().putString("encrypted_connection", value).commit())
    }

    override suspend fun clearConnection() = withContext(Dispatchers.IO) {
        check(preferences.edit().remove("encrypted_connection").commit())
    }

    override suspend fun readGenerationQueue(key: String): String? = withContext(Dispatchers.IO) {
        queuePreferences.getString(key, null)
    }

    override suspend fun storeGenerationQueue(key: String, value: String) = withContext(Dispatchers.IO) {
        check(queuePreferences.edit().putString(key, value).commit())
    }

    override suspend fun readWorkspace(address: ServerAddress): WorkspaceSelection? = withContext(Dispatchers.IO) {
        preferences.getString("workspace:${address.value}", null)?.let { invokeJson.decodeFromString<WorkspaceSelection>(it) }
    }

    override suspend fun storeWorkspace(address: ServerAddress, selection: WorkspaceSelection) = withContext(Dispatchers.IO) {
        check(preferences.edit().putString("workspace:${address.value}", invokeJson.encodeToString(selection)).commit())
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey("invoke_connection_v1", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(
                "invoke_connection_v1", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
            generateKey()
        }
    }

    override suspend fun saveImage(name: String, image: ImageFile): Boolean = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, exportName(name, image.mimeType))
            put(MediaStore.Images.Media.MIME_TYPE, image.mimeType)
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/InvokeMobileUi")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        try {
            checkNotNull(resolver.openOutputStream(uri)).use { it.write(image.bytes) }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            check(resolver.update(uri, values, null, null) > 0)
            true
        } catch (failure: Exception) {
            resolver.delete(uri, null, null)
            throw failure
        }
    }

    override suspend fun shareImage(name: String, image: ImageFile) {
        val uri = withContext(Dispatchers.IO) {
            val root = File(context.cacheDir, "shared-images").apply { mkdirs() }
            val expiry = System.currentTimeMillis() - 24L * 60 * 60 * 1000
            root.listFiles()?.filter { it.lastModified() < expiry }?.forEach { it.deleteRecursively() }
            val directory = File(root, UUID.randomUUID().toString()).apply { mkdir() }
            val file = File(directory, exportName(name, image.mimeType)).apply { writeBytes(image.bytes) }
            FileProvider.getUriForFile(context, "${context.packageName}.images", file)
        }
        val language = AppLanguage.fromTag(readLanguage())
        val environment = if (language == AppLanguage.System) getSystemResourceEnvironment() else language.resourceEnvironment()
        val imageLabel = getString(environment, Res.string.image)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = image.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(imageLabel, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, getString(environment, Res.string.share_image)))
    }

    override suspend fun readImageCache(key: String): ImageFile? = withContext(Dispatchers.IO) {
        val file = imageCacheFile(key)
        val mime = File(file.path + ".type")
        if (!file.exists() || !mime.exists()) null else ImageFile(file.readBytes(), mime.readText())
    }

    override suspend fun storeImageCache(key: String, image: ImageFile) = withContext(Dispatchers.IO) {
        val file = imageCacheFile(key)
        file.parentFile?.mkdirs()
        val temporary = File(file.path + ".tmp")
        temporary.writeBytes(image.bytes)
        temporary.renameTo(file)
        File(file.path + ".type").writeText(image.mimeType)
        File(file.path + ".time").writeText(System.currentTimeMillis().toString())
    }

    override suspend fun clearImageCache() = withContext(Dispatchers.IO) {
        File(context.cacheDir, "invoke-image-cache").deleteRecursively()
        Unit
    }

    override suspend fun readImageCacheSettings(): ImageCacheSettings = withContext(Dispatchers.IO) {
        ImageCacheSettings(
            maxBytes = preferences.getLong("image_cache_max_bytes", ImageCacheSettings().maxBytes),
            maxAgeDays = preferences.getInt("image_cache_max_age_days", ImageCacheSettings().maxAgeDays),
        )
    }

    override suspend fun storeImageCacheSettings(settings: ImageCacheSettings) = withContext(Dispatchers.IO) {
        check(preferences.edit()
            .putLong("image_cache_max_bytes", settings.maxBytes)
            .putInt("image_cache_max_age_days", settings.maxAgeDays)
            .commit())
    }

    override suspend fun imageCacheUsage(): Long = withContext(Dispatchers.IO) {
        imageCacheFiles().sumOf { it.length() }
    }

    override suspend fun pruneImageCache(maxBytes: Long, maxAgeMillis: Long) = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - maxAgeMillis
        val entries = imageCacheFiles().sortedBy { it.lastModified() }.toMutableList()
        entries.filter { it.lastModified() < cutoff }.forEach { deleteImageCacheEntry(it) }
        var total = entries.filter { it.exists() }.sumOf { it.length() }
        entries.filter { it.exists() }.forEach { file ->
            if (total > maxBytes) {
                total -= file.length()
                deleteImageCacheEntry(file)
            }
        }
    }

    private fun imageCacheFiles(): List<File> =
        File(context.cacheDir, "invoke-image-cache").listFiles()
            ?.filter { it.extension == "data" } ?: emptyList()

    private fun deleteImageCacheEntry(file: File) {
        file.delete()
        File(file.path + ".type").delete()
        File(file.path + ".time").delete()
    }

    private fun imageCacheFile(key: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.encodeToByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(context.cacheDir, "invoke-image-cache/$digest.data")
    }
}
