package cc.vastsea.zrll.invokemobileui.invoke.generation

import cc.vastsea.zrll.invokemobileui.i18n.LocalizedArgumentException
import cc.vastsea.zrll.invokemobileui.invoke.Board
import cc.vastsea.zrll.invokemobileui.invoke.invokeJson
import com.dokar.quickjs.quickJs
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.generation_compiler_error
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

@Serializable
internal data class GenerationProjectSettings(
    val useCpuNoise: Boolean = true,
    val useNsfwChecker: Boolean = false,
    val useWatermark: Boolean = false,
)

internal object OfficialGenerationCompiler {
    private val scriptLock = Mutex()
    private var script: String? = null

    suspend fun catalog(raw: JsonArray, capabilities: JsonArray): GenerationModels {
        val payload = buildJsonObject {
            put("models", raw)
            put("capabilities", capabilities)
        }
        val policies = call<List<GenerationModelPolicy>>("describe", payload)
        return GenerationModels(raw, capabilities, policies)
    }

    suspend fun components(models: GenerationModels, query: ComponentQuery): List<GenerationComponent> =
        call("components", buildJsonObject {
            putCatalog(models)
            put("modelKey", query.modelKey)
            put("selections", invokeJson.encodeToJsonElement(query.selections))
            put("useDefaults", query.useDefaults)
        })

    suspend fun request(
        projectId: String,
        board: Board,
        parameters: GenerationParameters,
        models: GenerationModels,
        key: String,
        projectSettings: GenerationProjectSettings,
    ): JsonObject {
        require(board.projectId == projectId)
        val compiled = call<JsonObject>("compile", buildJsonObject {
            putCatalog(models)
            put("modelKey", parameters.modelKey)
            put("selections", invokeJson.encodeToJsonElement(parameters.savedComponents()))
            put("useDefaults", false)
            put("prompt", parameters.prompt)
            put("width", parameters.dimensions.width)
            put("height", parameters.dimensions.height)
            put("steps", parameters.steps)
            put("seed", parameters.seed)
            put("boardId", board.id)
            put("projectSettings", invokeJson.encodeToJsonElement(projectSettings))
        })
        return buildJsonObject {
            putJsonObject("batch") {
                put("origin", "invoke-mobile")
                put("project_id", projectId)
                put("idempotency_key", key)
                put("runs", compiled.getValue("runs"))
                put("graph", compiled.getValue("graph"))
                compiled["data"]?.let { put("data", it) }
            }
            put("prepend", false)
        }
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putCatalog(models: GenerationModels) {
        put("models", models.raw)
        put("capabilities", models.capabilities)
    }

    private suspend inline fun <reified T> call(method: String, value: JsonObject): T = try {
        val source = scriptLock.withLock {
            script ?: Res.readBytes("files/invoke/compiler.js").decodeToString().also { script = it }
        }
        val argument = JsonPrimitive(value.toString())
        val output = withContext(Dispatchers.Default) {
            quickJs {
                evaluate<Any?>(source)
                evaluate<String>("JSON.stringify(invokeMobileCompiler.$method(JSON.parse($argument)))")
            }
        }
        invokeJson.decodeFromString<T>(output)
    } catch (failure: CancellationException) {
        throw failure
    } catch (failure: Exception) {
        throw LocalizedArgumentException(
            Res.string.generation_compiler_error,
            failure.message.orEmpty().lineSequence().firstOrNull().orEmpty().take(220),
        )
    }
}
