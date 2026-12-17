package cc.vastsea.zrll.invokemobileui.i18n

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.StringResource

internal data class UiMessage(val resource: StringResource, val arguments: List<Any> = emptyList()) {
    constructor(resource: StringResource, vararg arguments: Any) : this(resource, arguments.toList())
}

@Composable
internal fun UiMessage.localized(): String = stringResource(resource, *arguments.toTypedArray())

internal class LocalizedArgumentException(
    resource: StringResource,
    vararg arguments: Any,
    cause: Throwable? = null,
) : IllegalArgumentException(resource.toString(), cause) {
    val uiMessage = UiMessage(resource, *arguments)
}
