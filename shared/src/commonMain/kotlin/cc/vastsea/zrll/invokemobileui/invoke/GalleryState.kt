package cc.vastsea.zrll.invokemobileui.invoke
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import cc.vastsea.zrll.invokemobileui.i18n.UiMessage
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.project_loading_wait
import invokemobileui.shared.generated.resources.read_workspace_error
import invokemobileui.shared.generated.resources.save_workspace_error
import invokemobileui.shared.generated.resources.workspace_loading_wait
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap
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
    var error by mutableStateOf<UiMessage?>(null)
        private set
    var hasMore by mutableStateOf(false)
        private set
    var cacheClearing by mutableStateOf(false)
        private set
    var cacheSettings by mutableStateOf(ImageCacheSettings())
        private set
    var cacheUsage by mutableStateOf(0L)
        private set
    var selectionWarning by mutableStateOf<UiMessage?>(null)
        private set
    private var selection: WorkspaceSelection? = null
    private var savedSelection: WorkspaceSelection? = null
    private var restored = false
    private var nextOffset = 0
    private var request: Job? = null
    private var retry: () -> Unit = ::refresh
    private val thumbnailLoads = Semaphore(4)
    private val thumbnails = LinkedHashMap<String, ImageBitmap>()
    private var thumbnailBytes = 0L
    init {
        scope.launch { cacheSettings = platform.readImageCacheSettings(); pruneImageCache() }
    }
    fun refresh() = start(::refresh) {
        if (!restored) {
            try {
                savedSelection = platform.readWorkspace(connection.address)
                selection = savedSelection
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                selectionWarning = UiMessage(Res.string.read_workspace_error)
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
    fun createProject(name: String, result: (UiMessage?) -> Unit) {
        if (loading) {
            result(UiMessage(Res.string.workspace_loading_wait))
            return
        }
        start(::refresh) {
            val created = submitCreation(result) { api.createProject(connection, name) } ?: return@start
            projects = (projects + created).distinctBy { it.id }
            loadProject(created)
        }
    }
    fun createBoard(name: String, result: (UiMessage?) -> Unit) {
        val activeProject = project
        if (activeProject == null || loading) {
            result(UiMessage(Res.string.project_loading_wait))
            return
        }
        start(::refresh) {
            val created = submitCreation(result) { api.createBoard(connection, activeProject, name) } ?: return@start
            boards = (boards + created).distinctBy { it.id }
            loadBoard(activeProject, created)
        }
    }
    private suspend fun <T> submitCreation(result: (UiMessage?) -> Unit, create: suspend () -> T): T? {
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
        if (project?.id != selected.id) {
            project = selected
            boards = emptyList()
            board = null
            resetImages()
            saveSelection(selected, preferredBoard)
        } else {
            project = selected
        }
        val available = api.boards(connection, selected)
        coroutineContext.ensureActive()
        boards = available
        val target = available.firstOrNull { it.id == preferredBoard } ?: available.firstOrNull()
        if (target != null) loadBoard(selected, target)
        else {
            board = null
            resetImages()
            saveSelection(selected, null)
        }
    }
    private suspend fun loadBoard(project: Project, selected: Board) {
        if (board?.id != selected.id) {
            board = selected
            resetImages()
            saveSelection(project, selected.id)
        }
        val page = api.images(connection, selected, offset = 0)
        coroutineContext.ensureActive()
        images = page.items.distinctBy { it.name }
        nextOffset = page.items.size
        hasMore = page.items.isNotEmpty() && nextOffset < page.total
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
            selectionWarning = UiMessage(Res.string.save_workspace_error)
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
    suspend fun thumbnail(name: String): ImageBitmap = thumbnailLoads.withPermit {
        cachedThumbnail(name)?.let { return@withPermit it }
        val key = cacheKey(name, thumbnail = true)
        val file = cachedFile(key) ?: api.image(connection, name, thumbnail = true).let { downloaded ->
            cacheFile(key, downloaded)
            downloaded
        }
        val image = decode(file)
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
        image
    }
    suspend fun metadata(name: String): GalleryImageMetadata? = api.imageMetadata(connection, name)
    suspend fun original(name: String): Pair<ImageFile, ImageBitmap> {
        val key = cacheKey(name, thumbnail = false)
        val file = cachedFile(key) ?: api.image(connection, name, thumbnail = false).let { downloaded ->
            cacheFile(key, downloaded)
            downloaded
        }
        return file to decode(file)
    }
    fun clearImageCache() {
        if (cacheClearing) return
        cacheClearing = true
        thumbnails.clear()
        thumbnailBytes = 0
        scope.launch {
            try {
                platform.clearImageCache()
                cacheUsage = 0
            } finally {
                cacheClearing = false
            }
        }
    }
    fun updateImageCacheSettings(settings: ImageCacheSettings) {
        cacheSettings = settings
        scope.launch {
            platform.storeImageCacheSettings(settings)
            pruneImageCache()
        }
    }
    private suspend fun pruneImageCache() {
        platform.pruneImageCache(cacheSettings.maxBytes, cacheSettings.maxAgeDays * DayMillis)
        cacheUsage = platform.imageCacheUsage()
    }
    private suspend fun cachedFile(key: String): ImageFile? = try { platform.readImageCache(key)?.takeIf { it.bytes.isNotEmpty() } } catch (_: Exception) { null }
    private suspend fun cacheFile(key: String, image: ImageFile) {
        try {
            platform.storeImageCache(key, image)
            pruneImageCache()
        } catch (_: Exception) { }
    }
    private fun cacheKey(name: String, thumbnail: Boolean): String =
        "${connection.address.value}|${if (thumbnail) "thumbnail" else "full"}|$name"
    private suspend fun decode(file: ImageFile): ImageBitmap = withContext(Dispatchers.Default) {
        file.bytes.decodeToImageBitmap()
    }
}
private const val ThumbnailBudget = 16L * 1024 * 1024
private const val DayMillis = 24L * 60 * 60 * 1000
private fun ImageBitmap.byteSize() = width.toLong() * height * 4
