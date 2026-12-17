package cc.vastsea.zrll.invokemobileui.invoke

import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal suspend fun InvokeApi.imageMetadata(connection: ServerConnection, name: String): GalleryImageMetadata? {
    val metadata = try {
        get<JsonObject?>(connection.address, "api/v1/images/i/${name.encodeURLPathPart()}/metadata", connection.token)
    } catch (failure: ServerFailure) {
        if (failure.status == 404) return null
        throw failure
    }
    return metadata?.let {
        GalleryImageMetadata(
            positivePrompt = it.text("positive_prompt"),
            negativePrompt = it.text("negative_prompt"),
            model = (it["model"] as? JsonObject)?.text("name"),
            seed = it.text("seed"),
            steps = it.text("steps"),
        )
    }?.takeIf { it.hasDetails }
}

internal data class GalleryImageMetadata(
    val positivePrompt: String?,
    val negativePrompt: String?,
    val model: String?,
    val seed: String?,
    val steps: String?,
) {
    val hasDetails get() = positivePrompt != null || negativePrompt != null || model != null || seed != null || steps != null
}

private fun JsonObject.text(key: String): String? =
    (get(key) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
