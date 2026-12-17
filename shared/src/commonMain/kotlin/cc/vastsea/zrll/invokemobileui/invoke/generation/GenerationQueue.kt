package cc.vastsea.zrll.invokemobileui.invoke.generation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.vastsea.zrll.invokemobileui.i18n.LocalizedArgumentException
import cc.vastsea.zrll.invokemobileui.i18n.UiMessage
import cc.vastsea.zrll.invokemobileui.invoke.Board
import cc.vastsea.zrll.invokemobileui.invoke.InvokeApi
import cc.vastsea.zrll.invokemobileui.invoke.PlatformServices
import cc.vastsea.zrll.invokemobileui.invoke.ServerConnection
import cc.vastsea.zrll.invokemobileui.invoke.ServerFailure
import cc.vastsea.zrll.invokemobileui.invoke.connectionError
import cc.vastsea.zrll.invokemobileui.invoke.invokeJson
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.generation_queue_full
import invokemobileui.shared.generated.resources.generation_rejected
import invokemobileui.shared.generated.resources.queue_storage_error
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

@OptIn(kotlin.uuid.ExperimentalUuidApi::class)
internal class GenerationQueue(
    private val api: InvokeApi,
    private val connection: ServerConnection,
    private val projectId: String,
    private val platform: PlatformServices,
    private val scope: CoroutineScope,
    private val buildRequest: suspend (String, Board, GenerationParameters, GenerationModels, String) -> JsonObject =
        { id, board, parameters, models, key ->
            OfficialGenerationCompiler.request(
                id, board, parameters, models, key, api.generationProjectSettings(connection, id),
            )
        },
    private val onExpired: () -> Unit,
) {
    private val lock = Mutex()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var storageKey: String? = null
    private var progress by mutableStateOf<Map<Long, QueueProgress>>(emptyMap())

    var tasks by mutableStateOf<List<GenerationTask>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var syncError by mutableStateOf<UiMessage?>(null)
        private set
    var submitError by mutableStateOf<UiMessage?>(null)
        private set
    var canceling by mutableStateOf<Long?>(null)
        private set
    var cancelError by mutableStateOf<UiMessage?>(null)
        private set
    var canRetrySubmission by mutableStateOf(false)
        private set

    val pending get() = tasks.firstOrNull { it.id == null }
    val canSubmit get() = loaded && !busy && pending == null

    fun progressFor(task: GenerationTask): QueueProgress? =
        if (task.status == QueueStatus.Running) progress[task.id] else null

    suspend fun poll() {
        while (true) {
            synchronize()
            val interval = when {
                tasks.any { it.status == QueueStatus.Running } -> 2_000L
                pending != null || syncError != null || tasks.any { !it.status.terminal } -> 3_000L
                else -> 15_000L
            }
            withTimeoutOrNull(interval) { wake.receive() }
        }
    }

    suspend fun synchronize() = lock.withLock {
        report(onError = { syncError = it }) {
            restore()
            pending?.let { task ->
                val id = api.receipt(connection, task.key)
                if (id == null) canRetrySubmission = true else accepted(task, id)
            }
            for (task in tasks.filter { it.id != null && !it.status.terminal }) refresh(task)
            for (task in tasks.filter { it.needsAcknowledgement }) {
                api.acknowledgeSubmission(connection, task.key)
                replace(task.copy(needsAcknowledgement = false))
            }
            syncError = null
        }
        refreshProgress()
    }

    private suspend fun refreshProgress() {
        val running = tasks.filter { it.status == QueueStatus.Running }.mapNotNull { it.id }.toSet()
        progress = progress.filterKeys { it in running }
        if (running.isEmpty()) return
        try {
            progress = withTimeoutOrNull(2_000L) { api.queueProgress(connection) }
                ?.filter { it.itemId in running }?.associateBy { it.itemId } ?: progress
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            // Preview availability is independent of task synchronization.
        }
    }

    fun submit(board: Board, parameters: GenerationParameters, models: GenerationModels, onAccepted: (Long) -> Unit) {
        if (!canSubmit || board.projectId != projectId) return
        launchSubmission {
            if (tasks.count { !it.status.terminal } >= HistoryLimit) {
                throw LocalizedArgumentException(Res.string.generation_queue_full)
            }
            val key = Uuid.random().toString()
            val request = buildRequest(projectId, board, parameters, models, key)
            val task = GenerationTask(key, parameters, board.id, request)
            persist(listOf(task) + tasks)
            log(task, "sending")
            send(task, firstAttempt = true)?.let(onAccepted)
        }
    }

    fun retrySubmission(onAccepted: (Long) -> Unit = {}) {
        if (!loaded || busy || !canRetrySubmission) return
        launchSubmission {
            val task = pending ?: return@launchSubmission
            canRetrySubmission = false
            val id = api.receipt(connection, task.key)
            if (id != null) {
                accepted(task, id)
                onAccepted(id)
            } else {
                send(task, firstAttempt = false)?.let(onAccepted)
            }
        }
    }

    fun cancel(task: GenerationTask) {
        val id = task.id ?: return
        if (canceling != null || task.status !in CancelableStatuses) return
        canceling = id
        cancelError = null
        scope.launch {
            try {
                lock.withLock {
                    report(onError = { cancelError = it }) {
                        val current = tasks.firstOrNull { it.key == task.key } ?: return@report
                        if (current.status in CancelableStatuses) {
                            update(current, api.cancelQueueItem(connection, id))
                        }
                    }
                }
            } finally {
                canceling = null
                wake.trySend(Unit)
            }
        }
    }

    private fun launchSubmission(action: suspend () -> Unit) {
        busy = true
        submitError = null
        scope.launch {
            try {
                lock.withLock { report(onError = { submitError = it }, action) }
            } finally {
                busy = false
                wake.trySend(Unit)
            }
        }
    }

    private suspend fun send(task: GenerationTask, firstAttempt: Boolean): Long? {
        val id = try {
            api.enqueue(connection, checkNotNull(task.request))
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            val status = (failure as? ServerFailure)?.status
            log(task, "submission_unconfirmed", status)
            if (firstAttempt && status in setOf(400, 401, 403, 404, 422, 429)) {
                persist(tasks.filterNot { it.key == task.key })
                if (status in setOf(400, 404, 422)) {
                    throw LocalizedArgumentException(Res.string.generation_rejected)
                }
                throw failure
            }
            val recovered = api.receipt(connection, task.key)
            if (recovered == null) {
                canRetrySubmission = true
                throw failure
            }
            recovered
        }
        if (id == null) {
            persist(tasks.filterNot { it.key == task.key })
            throw LocalizedArgumentException(Res.string.generation_queue_full)
        }
        accepted(task, id)
        return id
    }

    private suspend fun restore() {
        if (loaded) return
        val account = api.queueAccount(connection)
        val key = invokeJson.encodeToString(listOf(connection.address.value, account, projectId))
        tasks = storageOperation {
            platform.readGenerationQueue(key)?.let { invokeJson.decodeFromString<List<GenerationTask>>(it) }
                .orEmpty()
        }
        storageKey = key
        loaded = true
    }

    private suspend fun accepted(task: GenerationTask, id: Long) {
        val updated = task.copy(id = id, request = null, needsAcknowledgement = true)
        replace(updated)
        canRetrySubmission = false
        submitError = null
        log(updated, "accepted")
    }

    private suspend fun refresh(task: GenerationTask) {
        val id = checkNotNull(task.id)
        val item = try {
            api.queueItem(connection, id)
        } catch (failure: ServerFailure) {
            if (failure.status != 404 && failure.status != 403) throw failure
            null
        }
        update(task, item)
    }

    private suspend fun update(task: GenerationTask, item: QueueItem?) {
        val updated = if (item == null || item.id != task.id || item.projectId != projectId) {
            task.copy(status = QueueStatus.Unavailable)
        } else {
            task.copy(
                status = item.state,
                result = item.result.takeIf { item.state == QueueStatus.Completed },
                problem = item.problem(),
            )
        }
        if (updated != task) {
            replace(updated)
            log(updated, updated.status.name)
        }
    }

    private suspend fun replace(task: GenerationTask) = persist(tasks.map { if (it.key == task.key) task else it })

    private suspend fun persist(updated: List<GenerationTask>) = withContext(NonCancellable) {
        val active = updated.count { !it.status.terminal || it.needsAcknowledgement }
        var terminalSlots = (HistoryLimit - active).coerceAtLeast(0)
        val retained = updated.filter { !it.status.terminal || it.needsAcknowledgement || terminalSlots-- > 0 }
        storageOperation { platform.storeGenerationQueue(checkNotNull(storageKey), invokeJson.encodeToString(retained)) }
        tasks = retained
    }

    private suspend fun report(onError: (UiMessage) -> Unit, operation: suspend () -> Unit) {
        try {
            operation()
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            if (failure is ServerFailure && failure.status == 401 && connection.token != null) onExpired()
            else onError(connectionError(failure))
        }
    }

    private suspend fun <T> storageOperation(operation: suspend () -> T): T = try {
        operation()
    } catch (failure: CancellationException) {
        throw failure
    } catch (_: Exception) {
        throw LocalizedArgumentException(Res.string.queue_storage_error)
    }

    private fun log(task: GenerationTask, state: String, status: Int? = null) {
        println("InvokeAI queue request=${task.key} item=${task.id} state=$state http=$status")
    }

    internal companion object {
        val CancelableStatuses = setOf(QueueStatus.Queued, QueueStatus.Running)
        const val HistoryLimit = 100
    }
}
