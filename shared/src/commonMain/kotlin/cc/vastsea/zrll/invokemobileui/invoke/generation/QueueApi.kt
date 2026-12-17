package cc.vastsea.zrll.invokemobileui.invoke.generation

import cc.vastsea.zrll.invokemobileui.i18n.LocalizedArgumentException
import cc.vastsea.zrll.invokemobileui.invoke.GalleryImage
import cc.vastsea.zrll.invokemobileui.invoke.InvokeApi
import cc.vastsea.zrll.invokemobileui.invoke.ServerConnection
import cc.vastsea.zrll.invokemobileui.invoke.ServerFailure
import cc.vastsea.zrll.invokemobileui.invoke.invokeJson
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.generation_project_schema_unsupported
import io.ktor.http.encodeURLQueryComponent
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private val GalleryOutputs = setOf("image", "canvas_output")
internal const val QueuePath = "api/v1/queue/default"
// The InvokeAI 7.0.0 Workbench can read canvas versions through 8 and split project documents through 4.
private const val MaxReadableCanvasSchema = 8
private const val MaxReadableDocumentSchema = 4

internal suspend fun InvokeApi.queueAccount(connection: ServerConnection): String? =
    if (connection.token == null) null
    else get<QueueAccount>(connection.address, "api/v1/auth/me", connection.token).id

internal suspend fun InvokeApi.generationModels(connection: ServerConnection): GenerationModels =
    OfficialGenerationCompiler.catalog(
        get<ModelList>(connection.address, "api/v2/models/", connection.token).models,
        get<JsonArray>(connection.address, "api/v2/models/capabilities", connection.token),
    )

internal suspend fun InvokeApi.generationProjectSettings(
    connection: ServerConnection,
    projectId: String,
): GenerationProjectSettings {
    val path = "api/v1/projects/${projectId.encodeURLPathPart()}" +
        "?max_canvas_schema_version=$MaxReadableCanvasSchema&max_document_schema_version=$MaxReadableDocumentSchema"
    val project = try {
        get<ProjectDocument>(connection.address, path, connection.token)
    } catch (failure: ServerFailure) {
        if (failure.status == 412) {
            throw LocalizedArgumentException(Res.string.generation_project_schema_unsupported, cause = failure)
        }
        throw failure
    }
    val stored = (project.workspace?.data ?: project.data)?.settings
    val defaults = GenerationProjectSettings()
    return GenerationProjectSettings(
        useCpuNoise = stored?.useCpuNoise ?: defaults.useCpuNoise,
        useNsfwChecker = stored?.useNsfwChecker ?: defaults.useNsfwChecker,
        useWatermark = stored?.useWatermark ?: defaults.useWatermark,
    )
}

internal suspend fun InvokeApi.enqueue(connection: ServerConnection, request: JsonObject): Long? {
    val receipt = postJson<QueueReceipt>(connection, "$QueuePath/enqueue_batch", request)
    return if (receipt.enqueued == 0 && receipt.itemIds.isEmpty()) null else receipt.itemId()
}

internal suspend fun InvokeApi.acknowledgeSubmission(connection: ServerConnection, key: String) {
    val body = buildJsonObject { put("idempotency_key", key) }
    post(connection, "$QueuePath/enqueue_batch/acknowledge", body)
}

internal suspend fun InvokeApi.cancelQueueItem(connection: ServerConnection, id: Long): QueueItem =
    put(connection, "$QueuePath/i/$id/cancel")

internal suspend fun InvokeApi.receipt(connection: ServerConnection, key: String): Long? =
    try {
        get<QueueReceipt>(
            connection.address,
            "$QueuePath/enqueue_batch/receipt?idempotency_key=${key.encodeURLQueryComponent()}",
            connection.token,
        ).itemId()
    } catch (failure: ServerFailure) {
        if (failure.status == 404) null else throw failure
    }

internal suspend fun InvokeApi.queueItem(connection: ServerConnection, id: Long): QueueItem =
    get(connection.address, "$QueuePath/i/$id", connection.token)

@Serializable
private data class QueueAccount(@SerialName("user_id") val id: String)

@Serializable
private data class ModelList(val models: JsonArray)

@Serializable
private data class ProjectDocument(
    val data: ProjectData? = null,
    val workspace: ProjectWorkspace? = null,
)

@Serializable
private data class ProjectWorkspace(val data: ProjectData)

@Serializable
private data class ProjectData(val settings: StoredGenerationSettings? = null)

@Serializable
private data class StoredGenerationSettings(
    val useCpuNoise: Boolean? = null,
    val useNsfwChecker: Boolean? = null,
    val useWatermark: Boolean? = null,
)

@Serializable
private data class QueueReceipt(
    @SerialName("item_ids") val itemIds: List<Long>,
    val enqueued: Int = itemIds.size,
) {
    fun itemId(): Long = itemIds.singleOrNull()?.takeIf { it > 0 }
        ?: throw SerializationException("Expected one queue item ID")
}

@Serializable
internal enum class QueueStatus(val terminal: Boolean = false) {
    Queued, Running, Completed(true), Failed(true), Canceled(true), Unavailable(true), Unknown,
}

@Serializable
internal enum class QueueProblem { Model, Parameters, Memory, Other }

@Serializable
internal data class QueueItem(
    @SerialName("item_id") val id: Long,
    @SerialName("project_id") val projectId: String? = null,
    private val status: String,
    @SerialName("error_type") private val errorType: String? = null,
    @SerialName("error_message") private val errorMessage: String? = null,
    private val session: QueueSession? = null,
) {
    val state get() = when (status) {
        "pending", "waiting" -> QueueStatus.Queued
        "in_progress" -> QueueStatus.Running
        "completed" -> QueueStatus.Completed
        "failed" -> QueueStatus.Failed
        "canceled" -> QueueStatus.Canceled
        else -> QueueStatus.Unknown
    }

    val result: GalleryImage? get() = session?.image()

    fun problem(): QueueProblem? {
        if (state != QueueStatus.Failed) return null
        val type = errorType.orEmpty().lowercase()
        val detail = errorMessage.orEmpty().lowercase()
        return when {
            "outofmemory" in type || "out of memory" in detail -> QueueProblem.Memory
            "modelnotfound" in type || "model" in detail && ("not found" in detail || "required" in detail) ->
                QueueProblem.Model
            "validation" in type || "valueerror" in type -> QueueProblem.Parameters
            else -> QueueProblem.Other
        }
    }
}

@Serializable
internal data class QueueSession(
    private val results: Map<String, JsonObject> = emptyMap(),
    @SerialName("prepared_source_mapping") private val sources: Map<String, String> = emptyMap(),
) {
    fun image(): GalleryImage? = results.entries.firstNotNullOfOrNull { (node, output) ->
        if (sources[node] in GalleryOutputs) invokeJson.decodeFromJsonElement(QueueOutput.serializer(), output).image() else null
    }
}

@Serializable
private data class QueueOutput(
    val type: String,
    private val image: QueueImageReference? = null,
    private val width: Int? = null,
    private val height: Int? = null,
) {
    fun image(): GalleryImage? {
        val reference = image ?: return null
        if (type != "image_output" || width == null || height == null) return null
        return GalleryImage(reference.name, width, height)
    }
}

@Serializable
private data class QueueImageReference(@SerialName("image_name") val name: String)
