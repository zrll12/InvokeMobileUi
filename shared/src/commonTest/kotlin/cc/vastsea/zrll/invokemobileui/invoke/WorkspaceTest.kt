package cc.vastsea.zrll.invokemobileui.invoke

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorkspaceTest {
    private val connection = ServerConnection(ServerAddress.parse("https://example.com"), "7.0.0", "token")

    @Test
    fun restoresTheSelectedBoardAndFallsBackWhenItIsRemoved() = runBlocking {
        val storage = TestPlatformServices()
        val choice = WorkspaceSelection("p1", "selected")
        storage.storeWorkspace(connection.address, choice)
        var removed = false
        var projectRemoved = false
        val boardRequests = mutableListOf<String>()
        val engine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/v1/projects/" -> respond(if (projectRemoved) "[]" else """[{"project_id":"p1","name":"Project"}]""")
                "/api/v1/boards/" -> respond(
                    if (removed) """[{"board_id":"inbox","board_name":"Inbox","project_id":"p1","is_inbox":true}]"""
                    else """[
                        {"board_id":"inbox","board_name":"Inbox","project_id":"p1","is_inbox":true},
                        {"board_id":"selected","board_name":"Selected","project_id":"p1"}
                    ]""",
                )
                "/api/v1/images/" -> {
                    boardRequests.add(checkNotNull(request.url.parameters["board_id"]))
                    respond("""{"items":[],"total":0}""")
                }
                else -> respondError(HttpStatusCode.NotFound)
            }
        }
        HttpClient(engine).use { client ->
            val gallery = GalleryState(InvokeApi(client), connection, this, storage) { error("Unauthorized") }
            gallery.refresh()
            coroutineContext.job.children.toList().joinAll()
            assertEquals("selected", gallery.board?.id)
            assertEquals(choice, storage.readWorkspace(connection.address))

            removed = true
            gallery.refresh()
            coroutineContext.job.children.toList().joinAll()
            assertEquals("inbox", gallery.board?.id)
            assertEquals(choice.copy(boardId = "inbox"), storage.readWorkspace(connection.address))

            projectRemoved = true
            gallery.refresh()
            coroutineContext.job.children.toList().joinAll()
            assertNull(gallery.project)
            assertNull(gallery.board)
            assertEquals(listOf("selected", "inbox"), boardRequests)
        }
    }

    @Test
    fun createsProjectDocumentAndScopedBoardWithTheSessionToken() = runBlocking {
        var newProjectId = ""
        val title = "Art & 写真"
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("Bearer token", request.headers[HttpHeaders.Authorization])
            when (request.url.encodedPath) {
                "/api/v1/projects/" -> {
                    val body = invokeJson.parseToJsonElement((request.body as TextContent).text).jsonObject
                    val data = body.getValue("data").jsonObject
                    newProjectId = body.getValue("project_id").jsonPrimitive.content
                    assertTrue(newProjectId.startsWith("project-"))
                    assertEquals(newProjectId, data.getValue("id").jsonPrimitive.content)
                    assertEquals(title, data.getValue("name").jsonPrimitive.content)
                    assertEquals("4", data.getValue("documentSchemaVersion").jsonPrimitive.content)
                    assertTrue(data.getValue("workflows").jsonObject.containsKey("entries"))
                    respond("""{"project_id":"$newProjectId","name":"$title"}""", HttpStatusCode.Created)
                }
                "/api/v1/boards/" -> {
                    assertEquals(newProjectId, request.url.parameters["project_id"])
                    assertEquals(title, request.url.parameters["board_name"])
                    respond("""{"board_id":"b1","board_name":"$title","project_id":"$newProjectId"}""", HttpStatusCode.Created)
                }
                else -> respondError(HttpStatusCode.NotFound)
            }
        }
        HttpClient(engine).use { client ->
            val api = InvokeApi(client)
            val project = api.createProject(connection, title)
            val board = api.createBoard(connection, project, title)
            assertEquals(project.id, board.projectId)
            assertEquals(title, board.name)
        }
    }
}
