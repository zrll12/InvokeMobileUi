package cc.vastsea.zrll.invokemobileui.invoke.generation

import cc.vastsea.zrll.invokemobileui.invoke.invokeJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.decodeFromJsonElement

@Serializable
internal data class GenerationModel(
    val key: String,
    val name: String,
    val base: String,
    val type: String,
)

@Serializable
internal data class GenerationModelPolicy(
    val key: String,
    val supported: Boolean,
    val dimensions: DimensionPolicy,
    val defaultSteps: Int,
)

@Serializable
internal data class DimensionPolicy(val grid: Int, val min: Int, val max: Int) {
    fun choices(ratio: ImageRatio): List<ImageResolution> =
        ImageResolution.entries.filter { resolution ->
            val size = resolution.dimensions(ratio, grid)
            size.width in min..max && size.height in min..max
        }
}

@Serializable
internal data class GenerationComponent(
    val key: String,
    val label: String,
    val required: Boolean,
    val selectedKey: String? = null,
    val candidateKeys: List<String>,
) {
    val showInForm get() = key != "componentSourceModel"
    val selectionValid get() = selectedKey in candidateKeys || !required && selectedKey == null
}

internal data class ComponentQuery(
    val modelKey: String,
    val selections: Map<String, String>,
    val useDefaults: Boolean,
)

internal class GenerationModels(
    val raw: JsonArray,
    val capabilities: JsonArray,
    policies: List<GenerationModelPolicy>,
) {
    private val byModelKey = invokeJson.decodeFromJsonElement<List<GenerationModel>>(raw)
        .associateBy { it.key }
    private val byPolicyKey = policies.associateBy { it.key }

    val main = byModelKey.values.filter { it.type == "main" || it.type == "external_image_generator" }
        .sortedBy(GenerationModel::name)

    fun model(key: String) = byModelKey[key]
    fun policy(model: GenerationModel?) = byPolicyKey[model?.key]
    fun supportsGeneration(model: GenerationModel) = policy(model)?.supported == true

    fun mainModel(key: String?): GenerationModel? = if (key == null) {
        main.firstOrNull(::supportsGeneration)
    } else main.firstOrNull { it.key == key && supportsGeneration(it) }
}
