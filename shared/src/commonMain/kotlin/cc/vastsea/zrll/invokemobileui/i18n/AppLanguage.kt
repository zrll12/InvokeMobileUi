package cc.vastsea.zrll.invokemobileui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import cc.vastsea.zrll.invokemobileui.invoke.PlatformServices
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource as systemStringResource
import kotlinx.coroutines.runBlocking

internal enum class AppLanguage(val tag: String) {
    System("system"),
    SimplifiedChinese("zh-Hans"),
    English("en");

    companion object {
        fun fromTag(tag: String?) = entries.firstOrNull { it.tag == tag } ?: System
    }
}

internal class LanguagePreference(private val platform: PlatformServices) {
    var selected by mutableStateOf(AppLanguage.fromTag(platform.readLanguage()))
        private set

    fun select(language: AppLanguage) {
        if (selected == language) return
        platform.saveLanguage(language.tag)
        selected = language
    }
}

internal val LocalLanguagePreference = staticCompositionLocalOf<LanguagePreference?> { null }

@Composable
internal fun stringResource(resource: StringResource, vararg arguments: Any): String {
    val language = LocalLanguagePreference.current?.selected ?: AppLanguage.System
    if (language == AppLanguage.System) {
        return if (arguments.isEmpty()) systemStringResource(resource) else systemStringResource(resource, *arguments)
    }
    val formatArguments = arguments.toList()
    return remember(language, resource, formatArguments) {
        runBlocking { getString(language.resourceEnvironment(), resource, *arguments) }
    }
}
