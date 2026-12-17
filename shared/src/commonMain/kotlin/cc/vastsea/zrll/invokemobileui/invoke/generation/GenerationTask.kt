package cc.vastsea.zrll.invokemobileui.invoke.generation

import cc.vastsea.zrll.invokemobileui.invoke.GalleryImage
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
internal data class GenerationTask(
    val key: String,
    val parameters: GenerationParameters,
    val boardId: String,
    // Keep the original payload until receipt recovery succeeds, including after an app update.
    val request: JsonObject? = null,
    val id: Long? = null,
    val needsAcknowledgement: Boolean = false,
    val status: QueueStatus = QueueStatus.Queued,
    val result: GalleryImage? = null,
    val problem: QueueProblem? = null,
)
