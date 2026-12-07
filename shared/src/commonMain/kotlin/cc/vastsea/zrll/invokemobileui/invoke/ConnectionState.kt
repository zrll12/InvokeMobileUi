package cc.vastsea.zrll.invokemobileui.invoke

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal class ConnectionState(
    private val api: InvokeApi,
    private val platform: PlatformServices,
    private val scope: CoroutineScope,
) {
    val supportsPersistentLogin get() = platform.supportsPersistentLogin

    var connection by mutableStateOf<ServerConnection?>(null)
        private set
    var address by mutableStateOf("")
        private set
    var checkedServer by mutableStateOf<ServerCheck?>(null)
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    suspend fun restore() {
        loading = true
        try {
            val saved = platform.readConnection() ?: return
            address = saved.address.value
            ensureAllowed(saved.address)
            val checked = api.check(saved.address)
            if (checked.needsLogin) {
                checkedServer = checked
                if (saved.token == null) return
            }
            val active = saved.copy(version = checked.version, token = saved.token.takeIf { checked.needsLogin })
            api.projects(active)
            checkedServer = null
            connection = active
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            error = connectionError(failure)
        } finally {
            loading = false
        }
    }

    fun edit(value: String) {
        address = value
        checkedServer = null
        error = null
    }

    fun test() = runConnectionAction {
        val parsed = ServerAddress.parse(address)
        ensureAllowed(parsed)
        val result = api.check(parsed)
        address = parsed.value
        if (result.needsLogin) checkedServer = result
        else activate(ServerConnection(result.address, result.version))
    }

    fun login(email: String, password: String, remember: Boolean) = runConnectionAction(duringLogin = true) {
        val server = checkedServer ?: return@runConnectionAction
        val keepSignedIn = remember && supportsPersistentLogin
        activate(api.login(server, email.trim(), password, keepSignedIn), keepSignedIn)
    }

    fun clear() {
        runConnectionAction {
            platform.clearConnection()
            connection = null
            checkedServer = null
        }
    }

    fun expired(connection: ServerConnection) {
        if (this.connection != connection) return
        this.connection = null
        checkedServer = ServerCheck(connection.address, connection.version, needsLogin = true)
        address = connection.address.value
        error = "Your session expired. Sign in again to continue."
        loading = true
        scope.launch {
            try {
                platform.storeConnection(connection.copy(token = null))
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                error = "Your session expired. The saved connection could not be updated."
            } finally {
                loading = false
            }
        }
    }

    private suspend fun ensureAllowed(address: ServerAddress) {
        require(platform.allowConnection(address)) {
            "Allow local network access in system settings to connect to this server."
        }
    }

    private suspend fun activate(connection: ServerConnection, keepSignedIn: Boolean = false) {
        api.projects(connection)
        platform.storeConnection(connection.copy(token = connection.token.takeIf { keepSignedIn }))
        this.connection = connection
        checkedServer = null
    }

    private fun runConnectionAction(duringLogin: Boolean = false, action: suspend () -> Unit) {
        if (loading) return
        error = null
        loading = true
        scope.launch {
            try {
                action()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                error = connectionError(failure, duringLogin)
            } finally {
                loading = false
            }
        }
    }
}
