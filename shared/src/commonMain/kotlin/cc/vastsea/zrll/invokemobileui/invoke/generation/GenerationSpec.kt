package cc.vastsea.zrll.invokemobileui.invoke.generation

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
internal enum class ImageRatio(val label: String, val horizontal: Int, val vertical: Int) {
    Square("1:1", 1, 1),
    Portrait("3:4", 3, 4),
    Landscape("4:3", 4, 3),
    ;

    val legacyResolution get() = if (this == Square) ImageResolution.Pixels512 else ImageResolution.Pixels640
}

@Serializable
internal enum class ImageResolution(private val longEdge: Int) {
    Pixels512(512), Pixels640(640), Pixels768(768), Pixels1024(1024);

    fun dimensions(ratio: ImageRatio, grid: Int = 1): ImageDimensions {
        val ratioLongEdge = maxOf(ratio.horizontal, ratio.vertical)
        val unit = (longEdge.toDouble() / (ratioLongEdge * grid)).roundToInt().coerceAtLeast(1) * grid
        return ImageDimensions(unit * ratio.horizontal, unit * ratio.vertical)
    }
}

internal data class ImageDimensions(val width: Int, val height: Int) {
    val label get() = "$width × $height"
}

@Serializable
internal data class GenerationParameters(
    val prompt: String,
    val modelKey: String,
    val modelName: String,
    val ratio: ImageRatio,
    val steps: Int,
    val seed: Long,
    val resolution: ImageResolution = ratio.legacyResolution,
    val vaeKey: String? = null,
    val encoderKey: String? = null,
    val components: Map<String, String>? = null,
    val imageWidth: Int? = null,
    val imageHeight: Int? = null,
) {
    val dimensions get() = if (imageWidth == null || imageHeight == null) {
        resolution.dimensions(ratio)
    } else ImageDimensions(imageWidth, imageHeight)

    fun savedComponents() = components ?: buildMap {
        vaeKey?.let { put("vae", it) }
        encoderKey?.let { put("qwen3EncoderModel", it) }
    }
}

internal const val MaxPromptLength = 4000
internal const val MaxSeed = 4_294_967_295L
internal val GenerationSteps = 1..200
