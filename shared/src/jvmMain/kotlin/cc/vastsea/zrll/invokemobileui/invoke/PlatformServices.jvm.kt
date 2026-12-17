package cc.vastsea.zrll.invokemobileui.invoke

import androidx.compose.runtime.Composable
import cc.vastsea.zrll.invokemobileui.i18n.LocalizedArgumentException
import com.github.javakeyring.BackendNotSupportedException
import com.github.javakeyring.Keyring
import com.github.javakeyring.PasswordAccessException
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.credential_store_locked
import invokemobileui.shared.generated.resources.credential_store_missing
import invokemobileui.shared.generated.resources.open_image
import java.awt.Desktop
import java.nio.file.Files
import java.security.MessageDigest
import java.util.prefs.Preferences
import javax.swing.JFileChooser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal actual fun rememberPlatformServices(): PlatformServices = DesktopServices

private object DesktopServices : PlatformServices {
    override val shareLabel get() = Res.string.open_image
    private val preferences by lazy { Preferences.userRoot().node("cc/vastsea/zrll/invokemobileui") }
    private val connections by lazy { DesktopConnectionStore(preferences, "active-desktop-server") }

    override fun readLanguage(): String? = preferences.get("app_language", null)

    override fun saveLanguage(tag: String) {
        preferences.put("app_language", tag)
    }

    override suspend fun readGenerationQueue(key: String): String? = withContext(Dispatchers.IO) {
        val file = generationQueueFile(key)
        if (Files.exists(file)) Files.readString(file) else null
    }

    override suspend fun storeGenerationQueue(key: String, value: String): Unit = withContext(Dispatchers.IO) {
        val file = generationQueueFile(key)
        Files.createDirectories(file.parent)
        val temporary = Files.createTempFile(file.parent, "queue-", ".tmp")
        try {
            Files.writeString(temporary, value, java.nio.file.StandardOpenOption.SYNC)
            Files.move(temporary, file, java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun generationQueueFile(key: String): java.nio.file.Path {
        val hash = MessageDigest.getInstance("SHA-256").digest(key.encodeToByteArray()).toHexString()
        return java.nio.file.Path.of(System.getProperty("user.home"), ".invokemobileui", "queue", "$hash.json")
    }

    override suspend fun readWorkspace(address: ServerAddress): WorkspaceSelection? = withContext(Dispatchers.IO) {
        preferences.get(workspaceKey(address), null)?.let { invokeJson.decodeFromString<WorkspaceSelection>(it) }
    }

    override suspend fun storeWorkspace(address: ServerAddress, selection: WorkspaceSelection) = withContext(Dispatchers.IO) {
        preferences.put(workspaceKey(address), invokeJson.encodeToString(selection))
        preferences.flush()
    }

    private fun workspaceKey(address: ServerAddress): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(address.value.encodeToByteArray())
        return "workspace-" + hash.toHexString()
    }

    override suspend fun readConnection(): ServerConnection? = withContext(Dispatchers.IO) {
        connections.read()
    }

    override suspend fun storeConnection(connection: ServerConnection) = withContext(Dispatchers.IO) {
        connections.write(connection)
    }

    override suspend fun clearConnection() = withContext(Dispatchers.IO) {
        connections.clear()
    }

    override suspend fun saveImage(name: String, image: ImageFile): Boolean {
        val file = JFileChooser().apply {
            selectedFile = java.io.File(exportName(name, image.mimeType))
        }.let { chooser ->
            if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
        } ?: return false
        withContext(Dispatchers.IO) { file.writeBytes(image.bytes) }
        return true
    }

    override suspend fun shareImage(name: String, image: ImageFile) = withContext(Dispatchers.IO) {
        val file = Files.createTempDirectory("invoke-image").resolve(exportName(name, image.mimeType))
        Files.write(file, image.bytes)
        file.parent.toFile().deleteOnExit()
        file.toFile().deleteOnExit()
        Desktop.getDesktop().open(file.toFile())
    }
}

internal class DesktopConnectionStore(
    private val preferences: Preferences,
    private val account: String,
) {
    fun read(): ServerConnection? {
        val value = preferences.get("server", null) ?: return null
        val server = invokeJson.decodeFromString<ServerConnection>(value).copy(token = null)
        if (!hasSavedSession) return server
        val credential = withKeyring {
            try {
                getPassword(Service, account)
            } catch (failure: PasswordAccessException) {
                if (failure.isMissing()) null else throw failure
            }
        } ?: return server
        val saved = invokeJson.decodeFromString<ServerConnection>(credential)
        return server.copy(token = saved.token.takeIf { saved.address == server.address })
    }

    fun write(connection: ServerConnection) {
        val remember = connection.token != null
        if (remember) {
            withKeyring {
                setPassword(Service, account, invokeJson.encodeToString(connection))
            }
        } else {
            deleteSession()
        }
        preferences.put("server", invokeJson.encodeToString(connection.copy(token = null)))
        preferences.putBoolean("has_saved_session", remember)
        preferences.flush()
    }

    fun clear() {
        deleteSession()
        preferences.remove("server")
        preferences.remove("has_saved_session")
        preferences.flush()
    }

    private val hasSavedSession get() = preferences.getBoolean("has_saved_session", false)

    private fun deleteSession() {
        if (!hasSavedSession) return
        withKeyring {
            try {
                deletePassword(Service, account)
            } catch (failure: PasswordAccessException) {
                if (!failure.isMissing()) throw failure
            }
        }
    }

    private fun <T> withKeyring(action: Keyring.() -> T): T = try {
        Keyring.create().use(action)
    } catch (failure: BackendNotSupportedException) {
        throw LocalizedArgumentException(Res.string.credential_store_missing, cause = failure)
    } catch (failure: PasswordAccessException) {
        throw LocalizedArgumentException(Res.string.credential_store_locked, cause = failure)
    }

    private fun PasswordAccessException.isMissing(): Boolean {
        val detail = message.orEmpty().removePrefix("No password to delete. ")
        return detail.startsWith("No stored credentials match ") ||
            detail == "Error code 1168" ||
            detail == "Password cannot be deleted, it is not in wallet" ||
            detail.contains("could not be found in the keychain", ignoreCase = true) ||
            detail == "-25300"
    }

    private companion object {
        const val Service = "cc.vastsea.zrll.invokemobileui.connection"
    }
}
