package cc.vastsea.zrll.invokemobileui.invoke

import cc.vastsea.zrll.invokemobileui.i18n.LocalizedArgumentException
import cc.vastsea.zrll.invokemobileui.invoke.generation.GenerationProjectSettings
import cc.vastsea.zrll.invokemobileui.invoke.generation.generationProjectSettings
import invokemobileui.shared.generated.resources.Res
import invokemobileui.shared.generated.resources.generation_project_schema_unsupported
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class InvokeApiTest {
    @Test
    fun generationReadsSplitWorkspaceSettingsAndAdvertisesProjectSchemas() = runBlocking {
        val client = HttpClient(MockEngine { request ->
            assertEquals("8", request.url.parameters["max_canvas_schema_version"])
            assertEquals("4", request.url.parameters["max_document_schema_version"])
            assertEquals("Bearer fixture-token", request.headers[HttpHeaders.Authorization])
            when (request.url.encodedPath) {
                "/api/v1/projects/split" -> respond(
                    """{"data":{"documentSchemaVersion":4},"workspace":{"data":{"settings":{
                        "useCpuNoise":false,"useNsfwChecker":true,"useWatermark":null
                    }}}}""",
                )
                "/api/v1/projects/legacy" -> respond(
                    """{"data":{"documentSchemaVersion":3,"settings":{"useWatermark":true}},"workspace":null}""",
                )
                else -> respondError(HttpStatusCode.PreconditionFailed)
            }
        })
        client.use {
            val api = InvokeApi(client)
            val connection = ServerConnection(ServerAddress.parse("https://example.com"), "7.0.0", "fixture-token")
            assertEquals(
                GenerationProjectSettings(useCpuNoise = false, useNsfwChecker = true),
                api.generationProjectSettings(connection, "split"),
            )
            assertEquals(
                GenerationProjectSettings(useWatermark = true),
                api.generationProjectSettings(connection, "legacy"),
            )
            val failure = assertFailsWith<LocalizedArgumentException> {
                api.generationProjectSettings(connection, "future")
            }
            assertEquals(Res.string.generation_project_schema_unsupported, failure.uiMessage.resource)
        }
    }

    @Test
    fun requiresHttpsOutsideLocalNetwork() {
        assertTrue(ServerAddress.parse("http://192.168.2.40:9090").local)
        assertTrue(ServerAddress.parse("http://invoke.local:9090").local)
        assertEquals("https://invoke.example.com/proxy", ServerAddress.parse("invoke.example.com/proxy").value)
        assertFailsWith<IllegalArgumentException> { ServerAddress.parse("http://invoke.example.com") }
        assertFailsWith<IllegalArgumentException> { ServerAddress.parse("https://me:secret@invoke.example.com") }
    }

    @Test
    fun loginUsesProjectScopedBoardsAndAuthenticatedImageRequests() = runBlocking {
        val engine = MockEngine { request ->
            val authorization = request.headers[HttpHeaders.Authorization]
            when (request.url.encodedPath) {
                "/mount/api/v1/app/version" -> respond("""{"version":"7.0.0"}""")
                "/mount/api/v1/auth/status" -> respond("""{"multiuser_enabled":true,"setup_required":false}""")
                "/mount/api/v1/auth/login" -> {
                    assertEquals(null, authorization)
                    assertEquals("true", rememberPreference(request.body as TextContent))
                    respond("""{"token":"fixture-token"}""")
                }
                "/mount/api/v1/projects/" -> {
                    assertEquals("Bearer fixture-token", authorization)
                    respond("""[{"project_id":"a","name":"First"}]""")
                }
                "/mount/api/v1/boards/" -> {
                    assertEquals("Bearer fixture-token", authorization)
                    assertEquals("true", request.url.parameters["all"])
                    respond(
                        """[
                        {"board_id":"wrong","board_name":"Other project","project_id":"b"},
                        {"board_id":"later","board_name":"Later","project_id":"a"},
                        {"board_id":"inbox","board_name":"Inbox","project_id":"a","is_inbox":true}
                        ]""",
                    )
                }
                "/mount/api/v1/images/" -> {
                    assertEquals("Bearer fixture-token", authorization)
                    assertEquals("inbox", request.url.parameters["board_id"])
                    assertEquals("24", request.url.parameters["offset"])
                    assertEquals("false", request.url.parameters["is_intermediate"])
                    respond("""{"total":25,"items":[{"image_name":"plate.png","width":512,"height":512}]}""")
                }
                "/mount/api/v1/images/i/plate.png/full" -> {
                    assertEquals("Bearer fixture-token", authorization)
                    respond(byteArrayOf(1), headers = headersOf(HttpHeaders.ContentType, "image/png"))
                }
                else -> respondError(HttpStatusCode.NotFound)
            }
        }
        HttpClient(engine).use { client ->
            val api = InvokeApi(client)
            val checked = api.check(ServerAddress.parse("https://example.com/mount/"))
            assertTrue(checked.needsLogin)
            val connection = api.login(checked, "fixture@example.com", "fixture-password", remember = true)
            val project = api.projects(connection).single()
            val boards = api.boards(connection, project)
            assertEquals(listOf("inbox", "later"), boards.map { it.id })
            val page = api.images(connection, boards.first(), 24)
            assertEquals(25, page.total)
            assertEquals("image/png", api.image(connection, page.items.single().name, thumbnail = false).mimeType)
        }
    }

    @Test
    fun loginPreferenceControlsServerRequestAndSessionRestoration() = runBlocking {
        for ((supported, selected) in listOf(true to false, true to true, false to true)) {
            val expected = supported && selected
            val engine = MockEngine { request ->
                when (request.url.encodedPath) {
                    "/api/v1/app/version" -> respond("""{"version":"7.0.0"}""")
                    "/api/v1/auth/status" -> respond("""{"multiuser_enabled":true,"setup_required":false}""")
                    "/api/v1/auth/login" -> {
                        assertEquals(expected.toString(), rememberPreference(request.body as TextContent))
                        respond("""{"token":"fixture-token"}""")
                    }
                    "/api/v1/projects/" -> {
                        assertEquals("Bearer fixture-token", request.headers[HttpHeaders.Authorization])
                        respond("[]")
                    }
                    else -> respondError(HttpStatusCode.NotFound)
                }
            }

            HttpClient(engine).use { client ->
                val api = InvokeApi(client)
                val storage = TestPlatformServices(supported)
                val state = ConnectionState(api, storage, this)
                state.restore()
                state.edit("https://invoke.example.com")
                state.test()
                coroutineContext.job.children.toList().joinAll()
                state.login("fixture@example.com", "fixture-password", remember = selected)
                coroutineContext.job.children.toList().joinAll()

                assertEquals("fixture-token", state.connection?.token)
                assertEquals("https://invoke.example.com", storage.readConnection()?.address?.value)
                assertEquals("fixture-token".takeIf { expected }, storage.readConnection()?.token)

                val restarted = ConnectionState(api, storage, this)
                restarted.restore()
                assertEquals("fixture-token".takeIf { expected }, restarted.connection?.token)
                assertEquals(!expected, restarted.checkedServer?.needsLogin == true)
            }
        }
    }

    @Test
    fun rejectsUnsupportedServerBeforeLogin() = runBlocking {
        HttpClient(MockEngine { respond("""{"version":"6.0.0"}""") }).use { client ->
            assertFailsWith<IllegalArgumentException> {
                InvokeApi(client).check(ServerAddress.parse("https://example.com"))
            }
        }
        Unit
    }
}

private fun rememberPreference(body: TextContent): String? =
    invokeJson.parseToJsonElement(body.text).jsonObject["remember_me"]?.jsonPrimitive?.content

internal class TestPlatformServices(override val supportsPersistentLogin: Boolean = true) : PlatformServices {
    private var saved: ServerConnection? = null
    private val workspaces = mutableMapOf<ServerAddress, WorkspaceSelection>()

    private var language: String? = null
    override fun readLanguage(): String? = language
    override fun saveLanguage(tag: String) { language = tag }

    override suspend fun readConnection() = saved
    private val queues = mutableMapOf<String, String>()
    override suspend fun readGenerationQueue(key: String) = queues[key]
    override suspend fun storeGenerationQueue(key: String, value: String) { queues[key] = value }
    override suspend fun readWorkspace(address: ServerAddress) = workspaces[address]
    override suspend fun storeWorkspace(address: ServerAddress, selection: WorkspaceSelection) { workspaces[address] = selection }
    override suspend fun storeConnection(connection: ServerConnection) { saved = connection }
    override suspend fun clearConnection() { saved = null }
    override suspend fun saveImage(name: String, image: ImageFile) = false
    override suspend fun shareImage(name: String, image: ImageFile) = Unit
}
