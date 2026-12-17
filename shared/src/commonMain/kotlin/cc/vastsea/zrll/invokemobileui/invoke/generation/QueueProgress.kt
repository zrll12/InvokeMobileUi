package cc.vastsea.zrll.invokemobileui.invoke.generation

import androidx.compose.ui.graphics.ImageBitmap
import cc.vastsea.zrll.invokemobileui.invoke.InvokeApi
import cc.vastsea.zrll.invokemobileui.invoke.ServerConnection
import kotlin.io.encoding.Base64
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.decodeToImageBitmap

internal suspend fun InvokeApi.queueProgress(connection: ServerConnection): List<QueueProgress> =
    get(connection.address, "$QueuePath/previews", connection.token)

@Serializable
internal data class QueueProgress(
    @SerialName("item_id") val itemId: Long,
    val message: String = "",
    val percentage: Float? = null,
    val image: QueueProgressImage? = null,
) {
    val fraction get() = percentage?.takeIf { it.isFinite() && it in 0f..1f }
}

@Serializable
internal data class QueueProgressImage(
    val width: Int,
    val height: Int,
    @SerialName("dataURL") private val dataUrl: String,
) {
    fun decode(): ImageBitmap? {
        if (width !in 1..2048 || height !in 1..2048 || dataUrl.length > 4 * 1024 * 1024) return null
        val prefix = dataUrl.substringBefore(',')
        if (prefix !in previewFormats) return null
        return runCatching { Base64.decode(dataUrl.substringAfter(',')).decodeToImageBitmap() }.getOrNull()
    }

    private companion object {
        val previewFormats = setOf("data:image/jpeg;base64", "data:image/png;base64", "data:image/webp;base64")
    }
}
