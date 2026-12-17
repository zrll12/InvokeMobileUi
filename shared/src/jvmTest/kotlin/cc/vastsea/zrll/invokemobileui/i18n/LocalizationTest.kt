package cc.vastsea.zrll.invokemobileui.i18n

import cc.vastsea.zrll.invokemobileui.invoke.ServerFailure
import cc.vastsea.zrll.invokemobileui.invoke.TestPlatformServices
import cc.vastsea.zrll.invokemobileui.invoke.connectionError
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.connect_to_invokeai
import invokemobileui.shared.generated.resources.server_version_host
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

class LocalizationTest {
    @Test
    fun restoresLanguageAndResolvesExplicitChoices() = runBlocking {
        val storage = TestPlatformServices()
        val preference = LanguagePreference(storage)
        assertEquals(AppLanguage.System, preference.selected)
        preference.select(AppLanguage.SimplifiedChinese)
        val reopened = LanguagePreference(storage)
        assertEquals(AppLanguage.SimplifiedChinese, reopened.selected)
        assertEquals("连接到 InvokeAI", getString(reopened.selected.resourceEnvironment(), Res.string.connect_to_invokeai))
        reopened.select(AppLanguage.English)
        assertEquals("Connect to InvokeAI", getString(reopened.selected.resourceEnvironment(), Res.string.connect_to_invokeai))
        reopened.select(AppLanguage.System)
        assertEquals(AppLanguage.System, LanguagePreference(storage).selected)
    }

    @Test
    fun resolvesLocalizedTextAndFormatsErrorsWithoutAServer() = runBlocking {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertEquals("Connect to InvokeAI", getString(Res.string.connect_to_invokeai))
            assertEquals("InvokeAI 7.0.0 at localhost", getString(Res.string.server_version_host, "7.0.0", "localhost"))

            Locale.setDefault(Locale.forLanguageTag("zh-Hans-CN"))
            assertEquals("连接到 InvokeAI", getString(Res.string.connect_to_invokeai))
            assertEquals("localhost 上的 InvokeAI 7.0.0", getString(Res.string.server_version_host, "7.0.0", "localhost"))
            val message = connectionError(ServerFailure(503))
            assertEquals("InvokeAI 返回了 HTTP 503。请重试。", getString(message.resource, *message.arguments.toTypedArray()))

            Locale.setDefault(Locale.FRANCE)
            assertEquals("Connect to InvokeAI", getString(Res.string.connect_to_invokeai))
        } finally {
            Locale.setDefault(original)
        }
    }
}
