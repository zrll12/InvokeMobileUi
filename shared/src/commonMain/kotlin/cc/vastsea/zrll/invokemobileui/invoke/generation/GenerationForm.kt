package cc.vastsea.zrll.invokemobileui.invoke.generation

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.vastsea.zrll.invokemobileui.i18n.UiMessage
import cc.vastsea.zrll.invokemobileui.invoke.InvokeApi
import cc.vastsea.zrll.invokemobileui.invoke.ServerConnection
import cc.vastsea.zrll.invokemobileui.invoke.ServerFailure
import cc.vastsea.zrll.invokemobileui.invoke.connectionError
import kotlin.math.abs
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.generation_missing_model
import invokemobileui.shared.generated.resources.generation_model_unavailable
import kotlin.random.Random
import kotlinx.coroutines.CancellationException

internal class GenerationForm {
    var prompt by mutableStateOf("")
    val steps = TextFieldState()
    val seed = TextFieldState()
    var advanced by mutableStateOf(false)
    var ratio by mutableStateOf(ImageRatio.Square)
    var resolution by mutableStateOf(ImageResolution.Pixels512)
    var modelKey by mutableStateOf<String?>(null)
        private set
    private var selections by mutableStateOf<Map<String, String>>(emptyMap())
    private var useComponentDefaults by mutableStateOf(true)

    fun selectMainModel(key: String, models: GenerationModels) {
        if (models.mainModel(key) == null || models.mainModel(modelKey)?.key == key) return
        modelKey = key
        selections = emptyMap()
        useComponentDefaults = false
    }

    fun componentQuery(models: GenerationModels?): ComponentQuery? =
        models?.mainModel(modelKey)?.let { ComponentQuery(it.key, selections, useComponentDefaults) }

    fun selectComponent(key: String, value: String?, slots: List<GenerationComponent>) {
        val current = selections + slots.selectedKeys()
        selections = if (value == null) current - key else current + (key to value)
        useComponentDefaults = false
    }

    fun modelProblem(models: GenerationModels?): UiMessage? = when {
        models == null -> null
        models.mainModel(null) == null -> UiMessage(Res.string.generation_missing_model)
        models.mainModel(modelKey) == null -> UiMessage(Res.string.generation_model_unavailable)
        else -> null
    }

    fun effectiveResolution(policy: GenerationModelPolicy): ImageResolution? {
        val available = policy.dimensions.choices(ratio)
        return resolution.takeIf { it in available } ?: available.firstOrNull()
    }

    val validSteps get() = steps.text.isBlank() || steps.text.toString().toIntOrNull() in GenerationSteps
    val validSeed get() = seed.text.isBlank() || seed.text.toString().toLongOrNull() in 0L..MaxSeed

    fun parameters(models: GenerationModels, slots: List<GenerationComponent>): GenerationParameters? {
        val model = models.mainModel(modelKey) ?: return null
        val policy = models.policy(model) ?: return null
        val resolution = effectiveResolution(policy) ?: return null
        if (slots.any { !it.selectionValid } || prompt.isBlank() || !validSteps || !validSeed) return null
        val dimensions = resolution.dimensions(ratio, policy.dimensions.grid)
        return GenerationParameters(
            prompt = prompt.trim(),
            modelKey = model.key,
            modelName = model.name,
            ratio = ratio,
            steps = steps.text.toString().toIntOrNull() ?: policy.defaultSteps,
            seed = seed.text.toString().toLongOrNull() ?: Random.nextLong(MaxSeed + 1),
            resolution = resolution,
            components = slots.selectedKeys(),
            imageWidth = dimensions.width,
            imageHeight = dimensions.height,
        )
    }

    private fun List<GenerationComponent>.selectedKeys() = mapNotNull { slot ->
        slot.selectedKey?.takeIf { it in slot.candidateKeys }?.let { slot.key to it }
    }.toMap()

    fun fill(parameters: GenerationParameters) {
        prompt = parameters.prompt
        steps.setTextAndPlaceCursorAtEnd(parameters.steps.toString())
        seed.setTextAndPlaceCursorAtEnd(parameters.seed.toString())
        ratio = parameters.ratio
        resolution = parameters.resolution
        modelKey = parameters.modelKey
        selections = parameters.savedComponents()
        useComponentDefaults = parameters.components == null && selections.isEmpty()
        advanced = true
    }

    fun importPrompt(
        prompt: String,
        width: Int,
        height: Int,
        importedSteps: String?,
        importedSeed: String?,
    ) {
        this.prompt = prompt
        if (width > 0 && height > 0) {
            ratio = ImageRatio.entries.minBy { candidate ->
                abs(width.toDouble() / height - candidate.horizontal.toDouble() / candidate.vertical)
            }
            resolution = ImageResolution.entries.minBy { candidate ->
                val dimensions = candidate.dimensions(ratio)
                abs(maxOf(dimensions.width, dimensions.height) - maxOf(width, height))
            }
        }
        steps.setTextAndPlaceCursorAtEnd(
            importedSteps?.toIntOrNull()?.takeIf { it in GenerationSteps }?.toString().orEmpty(),
        )
        seed.setTextAndPlaceCursorAtEnd(
            importedSeed?.toLongOrNull()?.takeIf { it in 0L..MaxSeed }?.toString().orEmpty(),
        )
    }
}

internal class GenerationCatalog(
    private val api: InvokeApi,
    private val connection: ServerConnection,
    private val onExpired: () -> Unit,
) {
    var models by mutableStateOf<GenerationModels?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<UiMessage?>(null)
        private set

    suspend fun refresh() {
        if (loading) return
        loading = true
        error = null
        try {
            models = api.generationModels(connection)
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            if (failure is ServerFailure && failure.status == 401 && connection.token != null) onExpired()
            else error = connectionError(failure)
        } finally {
            loading = false
        }
    }
}
