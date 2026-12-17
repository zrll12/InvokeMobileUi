package cc.vastsea.zrll.invokemobileui.invoke

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.vastsea.zrll.invokemobileui.i18n.LocalizedArgumentException
import cc.vastsea.zrll.invokemobileui.i18n.UiMessage
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.local_network_permission
import invokemobileui.shared.generated.resources.session_expired
import invokemobileui.shared.generated.resources.session_expired_storage_error
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch

internal class ConnectionState(
    private val api: InvokeApi,
    private val platform: PlatformServices,
    private val scope: CoroutineScope,
) {
    private var connectionJob: Job? = null

    val supportsPersistentLogin get() = platform.supportsPersistentLogin

    var connection by mutableStateOf<ServerConnection?>(null)
        private set
    var address by mutableStateOf("")
        private set
    var checkedServer by mutableStateOf<ServerCheck?>(null)
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<UiMessage?>(null)
        private set

    var canRetryRestore by mutableStateOf(false)
        private set

    fun retryRestore() {
        if (!loading && canRetryRestore) scope.launch { restore() }
    }

    fun cancelConnection() {
        connectionJob?.cancel()
        loading = false
    }

    suspend fun restore() {
        connectionJob = currentCoroutineContext()[Job]
        loading = true
        canRetryRestore = false
        error = null
        var saved: ServerConnection? = null
        try {
            saved = platform.readConnection() ?: return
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
            if (saved != null && failure is ServerFailure && failure.status == 401 && checkedServer != null) {
                error = UiMessage(Res.string.session_expired)
                try {
                    platform.storeConnection(saved.copy(token = null))
                } catch (storageFailure: CancellationException) {
                    throw storageFailure
                } catch (_: Exception) {
                    error = UiMessage(Res.string.session_expired_storage_error)
                }
            } else {
                error = connectionError(failure)
                canRetryRestore = saved != null && (failure is kotlinx.io.IOException ||
                    failure is io.ktor.client.plugins.HttpRequestTimeoutException ||
                    failure is ServerFailure && failure.status >= 500)
            }
        } finally {
            loading = false
            if (connectionJob == currentCoroutineContext()[Job]) connectionJob = null
        }
    }

    fun edit(value: String) {
        address = value
        canRetryRestore = false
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
        error = UiMessage(Res.string.session_expired)
        loading = true
        scope.launch {
            try {
                platform.storeConnection(connection.copy(token = null))
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                error = UiMessage(Res.string.session_expired_storage_error)
            } finally {
                loading = false
            }
        }
    }

    private suspend fun ensureAllowed(address: ServerAddress) {
        if (!platform.allowConnection(address)) {
            throw LocalizedArgumentException(Res.string.local_network_permission)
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
        canRetryRestore = false
        loading = true
        connectionJob = scope.launch {
            try {
                action()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                error = connectionError(failure, duringLogin)
            } finally {
                loading = false
                if (connectionJob == currentCoroutineContext()[Job]) connectionJob = null
            }
        }
    }
}
