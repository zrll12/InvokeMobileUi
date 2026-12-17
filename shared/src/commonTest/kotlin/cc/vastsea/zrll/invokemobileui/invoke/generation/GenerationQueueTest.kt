package cc.vastsea.zrll.invokemobileui.invoke.generation

import cc.vastsea.zrll.invokemobileui.invoke.Board
import cc.vastsea.zrll.invokemobileui.invoke.InvokeApi
import cc.vastsea.zrll.invokemobileui.invoke.ServerAddress
import cc.vastsea.zrll.invokemobileui.invoke.ServerConnection
import cc.vastsea.zrll.invokemobileui.invoke.TestPlatformServices
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield

class GenerationQueueTest {
    private val connection = ServerConnection(ServerAddress.parse("http://127.0.0.1:9090"), "7.0.0", "token")
    private val board = Board("board", "Inbox", "project")
    private val parameters = GenerationParameters("Test prompt", "main", "Turbo", ImageRatio.Square, 8, 12)
    private val models = GenerationModels(JsonArray(emptyList()), JsonArray(emptyList()), emptyList())
    private val compileFixture: suspend (String, Board, GenerationParameters, GenerationModels, String) ->
        kotlinx.serialization.json.JsonObject = { _, _, _, _, key ->
        buildJsonObject { put("idempotency_key", key) }
    }

    @Test
    fun embeddedCompilerKeepsUnknownFamiliesVisibleOnEveryPlatform() = runBlocking {
        val unknown = buildJsonObject {
            put("key", "unknown")
            put("name", "Unknown")
            put("base", "unknown")
            put("type", "main")
        }
        val catalog = OfficialGenerationCompiler.catalog(JsonArray(listOf(unknown)), JsonArray(emptyList()))
        assertEquals("unknown", catalog.main.single().key)
        assertFalse(catalog.supportsGeneration(catalog.main.single()))
    }

    @Test
    fun acceptedSubmissionWithLostResponseRecoversAfterOfflineRestart() = runBlocking {
        var reachable = true
        var posts = 0
        var account = "alice"
        var state = "in_progress"
        val storage = TestPlatformServices()
        HttpClient(MockEngine { request ->
            check(request.headers["Authorization"] == "Bearer token")
            if (!reachable) throw timeout(request)
            when (request.url.encodedPath) {
                "/api/v1/auth/me" -> respond("""{"user_id":"$account"}""")
                "/api/v1/queue/default/enqueue_batch" -> {
                    posts++
                    reachable = false
                    throw timeout(request)
                }
                "/api/v1/queue/default/enqueue_batch/acknowledge" -> respond("", HttpStatusCode.NoContent)
                "/api/v1/queue/default/enqueue_batch/receipt" -> respond("""{"item_ids":[21]}""")
                "/api/v1/queue/default/previews" -> respond(
                    """[{"item_id":21,"revision":2,"message":"Step 4 of 8","percentage":0.5,
                        "image":{"width":512,"height":512,"dataURL":"data:image/png;base64,AA=="}},
                        {"item_id":999,"percentage":0.9}]""",
                )
                "/api/v1/queue/default/i/21" -> respond(
                    """{"item_id":21,"project_id":"project","status":"$state",
                        "session":{"results":{"prepared":{"type":"image_output","image":{"image_name":"result.png"},"width":512,"height":512}},
                        "prepared_source_mapping":{"prepared":"image"}}}""",
                )
                else -> error("Unexpected API path ${request.url.encodedPath}")
            }
        }).use { client ->
            val firstScope = CoroutineScope(coroutineContext + Job())
            val first = GenerationQueue(InvokeApi(client), connection, "project", storage, firstScope, compileFixture) {}
            first.synchronize()
            first.submit(board, parameters, models) {}
            first.submit(board, parameters, models) { error("Second submission accepted") }
            while (first.busy) yield()
            assertEquals(1, posts)
            assertNotNull(first.pending)
            assertFalse(first.canRetrySubmission)
            firstScope.cancel()

            reachable = true
            val reopened = GenerationQueue(InvokeApi(client), connection, "project", storage, this, compileFixture) {}
            reopened.synchronize()
            assertEquals(21L, reopened.tasks.single().id)
            assertEquals(QueueStatus.Running, reopened.tasks.single().status)
            val progress = assertNotNull(reopened.progressFor(reopened.tasks.single()))
            assertEquals(0.5f, progress.fraction)
            assertEquals("Step 4 of 8", progress.message)
            assertEquals(512, progress.image?.width)
            assertNull(reopened.progressFor(reopened.tasks.single().copy(id = 999)))
            state = "completed"
            reopened.synchronize()
            assertNull(reopened.progressFor(reopened.tasks.single()))
            assertEquals("result.png", reopened.tasks.single().result?.name)
            assertEquals(parameters, reopened.tasks.single().parameters)
            assertEquals(1, posts)

            val otherProject = GenerationQueue(InvokeApi(client), connection, "other", storage, this, compileFixture) {}
            otherProject.synchronize()
            assertTrue(otherProject.tasks.isEmpty())
            account = "bob"
            val otherAccount = GenerationQueue(InvokeApi(client), connection, "project", storage, this, compileFixture) {}
            otherAccount.synchronize()
            assertTrue(otherAccount.tasks.isEmpty())
        }
    }

    @Test
    fun receiptMissRequiresExplicitRetryWithExactSamePayloadAndShowsServerFailure() = runBlocking {
        val posts = mutableListOf<String>()
        var receiptChecks = 0
        var expired = false
        var authorized = true
        HttpClient(MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/v1/auth/me" -> respond("""{"user_id":"alice"}""")
                "/api/v1/queue/default/enqueue_batch" -> {
                    posts.add((request.body as TextContent).text)
                    if (posts.size == 1) throw timeout(request)
                    respond("""{"item_ids":[43]}""")
                }
                "/api/v1/queue/default/enqueue_batch/acknowledge" -> respond("", HttpStatusCode.NoContent)
                "/api/v1/queue/default/enqueue_batch/receipt" -> {
                    receiptChecks++
                    if (authorized) respond("", HttpStatusCode.NotFound)
                    else respond("", HttpStatusCode.Unauthorized)
                }
                "/api/v1/queue/default/i/43" -> respond(
                    """{"item_id":43,"project_id":"project","status":"failed",
                        "error_type":"ModelNotFoundException","error_message":"private server detail"}""",
                )
                else -> error("Unexpected API path ${request.url.encodedPath}")
            }
        }).use { client ->
            val queue = GenerationQueue(InvokeApi(client), connection, "project", TestPlatformServices(), this, compileFixture) { expired = true }
            queue.synchronize()
            queue.submit(board, parameters, models) {}
            while (queue.busy) yield()
            assertTrue(queue.canRetrySubmission)
            queue.synchronize()
            assertEquals(1, posts.size)
            authorized = false
            queue.synchronize()
            assertTrue(expired)
            assertEquals(1, posts.size)
            authorized = true
            queue.synchronize()
            val acceptance = CompletableDeferred<Long>()
            queue.retrySubmission { acceptance.complete(it) }
            assertEquals(43L, acceptance.await())
            queue.synchronize()
            assertTrue(receiptChecks >= 3)
            assertEquals(listOf(posts.first(), posts.first()), posts)
            assertNull(queue.pending)
            assertEquals(QueueStatus.Failed, queue.tasks.single().status)
            assertEquals(QueueProblem.Model, queue.tasks.single().problem)
        }
    }

    @Test
    fun confirmsReceiptAfterPersistingAndCancelsOnlyTheTrackedItem() = runBlocking {
        var checkedAcknowledgement = false
        var cancelRequests = 0
        val storage = TestPlatformServices()
        HttpClient(MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/v1/auth/me" -> respond("""{"user_id":"alice"}""")
                "/api/v1/queue/default/enqueue_batch" -> respond("""{"item_ids":[44]}""")
                "/api/v1/queue/default/enqueue_batch/acknowledge" -> {
                    val persisted = storage.readGenerationQueue("""["http://127.0.0.1:9090","alice","project"]""")
                    assertTrue(persisted.orEmpty().contains(""""id":44"""))
                    checkedAcknowledgement = true
                    respond("", HttpStatusCode.NoContent)
                }
                "/api/v1/queue/default/i/44" -> respond("""{"item_id":44,"project_id":"project","status":"waiting"}""")
                "/api/v1/queue/default/i/44/cancel" -> {
                    assertEquals(HttpMethod.Put, request.method)
                    cancelRequests++
                    respond("""{"item_id":44,"project_id":"project","status":"canceled"}""")
                }
                else -> error("Unexpected API path ${request.url.encodedPath}")
            }
        }).use { client ->
            val queue = GenerationQueue(InvokeApi(client), connection, "project", storage, this, compileFixture) {}
            queue.synchronize()
            queue.submit(board, parameters, models) {}
            while (queue.busy) yield()
            queue.synchronize()
            assertTrue(checkedAcknowledgement)
            val task = queue.tasks.single()
            queue.cancel(task.copy(key = "different-task"))
            while (queue.canceling != null) yield()
            assertEquals(0, cancelRequests)
            queue.cancel(task)
            while (queue.canceling != null) yield()
            assertEquals(1, cancelRequests)
            assertEquals(QueueStatus.Canceled, queue.tasks.single().status)
        }
    }

    private fun timeout(request: HttpRequestData) = HttpRequestTimeoutException(request)
}
