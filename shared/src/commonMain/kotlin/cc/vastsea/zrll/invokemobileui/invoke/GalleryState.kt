package cc.vastsea.zrll.invokemobileui.invoke

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlin.coroutines.coroutineContext

internal class GalleryState(
    private val api: InvokeApi,
    private val connection: ServerConnection,
    private val scope: CoroutineScope,
    private val platform: PlatformServices,
    private val onExpired: () -> Unit,
) {
    var projects by mutableStateOf<List<Project>>(emptyList())
        private set
    var project by mutableStateOf<Project?>(null)
        private set
    var boards by mutableStateOf<List<Board>>(emptyList())
        private set
    var board by mutableStateOf<Board?>(null)
        private set
    var images by mutableStateOf<List<GalleryImage>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var hasMore by mutableStateOf(false)
        private set

    var selectionWarning by mutableStateOf<String?>(null)
        private set

    private var selection: WorkspaceSelection? = null
    private var savedSelection: WorkspaceSelection? = null
    private var restored = false

    private var nextOffset = 0
    private var request: Job? = null
    private var retry: () -> Unit = ::refresh
    private val thumbnails = LinkedHashMap<String, ImageBitmap>()
    private var thumbnailBytes = 0L

    fun refresh() = start(::refresh) {
        if (!restored) {
            try {
                savedSelection = platform.readWorkspace(connection.address)
                selection = savedSelection
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                selectionWarning = "Could not read the last workspace selection."
            }
            restored = true
        }
        val available = api.projects(connection)
        coroutineContext.ensureActive()
        projects = available
        val target = available.firstOrNull { it.id == selection?.projectId }
        if (target == null) {
            project = null
            boards = emptyList()
            board = null
            resetImages()
        } else {
            loadProject(target)
        }
    }

    fun selectProject(selected: Project) {
        if (loading || project?.id == selected.id || projects.none { it.id == selected.id }) return
        start(::refresh) { loadProject(selected) }
    }

    fun selectBoard(selected: Board) {
        val activeProject = project ?: return
        if (loading || board?.id == selected.id || boards.none { it.id == selected.id }) return
        start(::refresh) { loadBoard(activeProject, selected) }
    }

    fun createProject(name: String, result: (String?) -> Unit) {
        if (loading) {
            result("Wait until the workspace finishes loading.")
            return
        }
        start(::refresh) {
            val created = submitCreation(result) { api.createProject(connection, name) } ?: return@start
            projects = (projects + created).distinctBy { it.id }
            loadProject(created)
        }
    }

    fun createBoard(name: String, result: (String?) -> Unit) {
        val activeProject = project
        if (activeProject == null || loading) {
            result("Wait until the project finishes loading.")
            return
        }
        start(::refresh) {
            val created = submitCreation(result) { api.createBoard(connection, activeProject, name) } ?: return@start
            boards = (boards + created).distinctBy { it.id }
            loadBoard(activeProject, created)
        }
    }

    private suspend fun <T> submitCreation(result: (String?) -> Unit, create: suspend () -> T): T? {
        val created = try {
            create()
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            if (!handleUnauthorized(failure)) result(connectionError(failure))
            return null
        }
        coroutineContext.ensureActive()
        result(null)
        return created
    }

    fun retry() = retry.invoke()

    fun nextPage() {
        val selected = board ?: return
        if (loading || !hasMore || error != null) return
        loadNext(selected)
    }

    private fun loadNext(selected: Board): Unit = start({ loadNext(selected) }) { fetchPage(selected) }

    private suspend fun loadProject(selected: Project) {
        val preferredBoard = selection?.takeIf { it.projectId == selected.id }?.boardId
        project = selected
        boards = emptyList()
        board = null
        resetImages()
        saveSelection(selected, preferredBoard)
        val available = api.boards(connection, selected)
        coroutineContext.ensureActive()
        boards = available
        val target = available.firstOrNull { it.id == preferredBoard } ?: available.firstOrNull()
        if (target != null) loadBoard(selected, target)
        else saveSelection(selected, null)
    }

    private suspend fun loadBoard(project: Project, selected: Board) {
        board = selected
        resetImages()
        saveSelection(project, selected.id)
        fetchPage(selected)
    }

    private suspend fun saveSelection(project: Project, boardId: String?) {
        val current = WorkspaceSelection(project.id, boardId)
        selection = current
        if (current == savedSelection) return
        try {
            platform.storeWorkspace(connection.address, current)
            savedSelection = current
            selectionWarning = null
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            selectionWarning = "Could not save the last workspace selection."
        }
    }

    private fun resetImages() {
        nextOffset = 0
        hasMore = false
        images = emptyList()
    }

    private suspend fun fetchPage(selected: Board) {
        val page = api.images(connection, selected, nextOffset)
        coroutineContext.ensureActive()
        nextOffset += page.items.size
        images = (images + page.items).distinctBy { it.name }
        hasMore = page.items.isNotEmpty() && nextOffset < page.total
    }

    private fun start(retryAction: () -> Unit, action: suspend () -> Unit) {
        request?.cancel()
        retry = retryAction
        loading = true
        error = null
        request = scope.launch {
            try {
                action()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                if (!handleUnauthorized(failure)) error = connectionError(failure)
            } finally {
                if (coroutineContext.isActive) loading = false
            }
        }
    }

    fun handleUnauthorized(error: Exception): Boolean {
        if (error !is ServerFailure || error.status != 401) return false
        onExpired()
        return true
    }

    fun cachedThumbnail(name: String): ImageBitmap? {
        val image = thumbnails.remove(name) ?: return null
        thumbnails[name] = image
        return image
    }

    suspend fun thumbnail(name: String): ImageBitmap {
        cachedThumbnail(name)?.let { return it }
        val image = decode(api.image(connection, name, thumbnail = true))
        val cost = image.byteSize()
        if (cost <= ThumbnailBudget) {
            thumbnails.remove(name)?.let { thumbnailBytes -= it.byteSize() }
            thumbnails[name] = image
            thumbnailBytes += cost
            while (thumbnailBytes > ThumbnailBudget) {
                val oldest = thumbnails.keys.first()
                thumbnailBytes -= checkNotNull(thumbnails.remove(oldest)).byteSize()
            }
        }
        return image
    }

    suspend fun original(name: String): Pair<ImageFile, ImageBitmap> {
        val file = api.image(connection, name, thumbnail = false)
        return file to decode(file)
    }

    private suspend fun decode(file: ImageFile): ImageBitmap = withContext(Dispatchers.Default) {
        file.bytes.decodeToImageBitmap()
    }
}

private const val ThumbnailBudget = 16L * 1024 * 1024
private fun ImageBitmap.byteSize() = width.toLong() * height * 4
