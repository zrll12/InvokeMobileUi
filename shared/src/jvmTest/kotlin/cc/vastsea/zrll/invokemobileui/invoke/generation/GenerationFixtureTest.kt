package cc.vastsea.zrll.invokemobileui.invoke.generation

import cc.vastsea.zrll.invokemobileui.invoke.Board
import cc.vastsea.zrll.invokemobileui.invoke.InvokeApi
import cc.vastsea.zrll.invokemobileui.invoke.ServerAddress
import cc.vastsea.zrll.invokemobileui.invoke.ServerConnection
import cc.vastsea.zrll.invokemobileui.invoke.TestPlatformServices
import cc.vastsea.zrll.invokemobileui.invoke.invokeJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class GenerationFixtureTest {
    @Test
    fun importingPromptAlsoRestoresImageSettingsAndClearsMissingValues() {
        val form = GenerationForm().apply {
            steps.setTextForFixture("12")
            seed.setTextForFixture("34")
        }

        form.importPrompt("A landscape image", 1024, 768, "24", "4294967295")

        assertEquals("A landscape image", form.prompt)
        assertEquals(ImageRatio.Landscape, form.ratio)
        assertEquals(ImageResolution.Pixels1024, form.resolution)
        assertEquals("24", form.steps.text.toString())
        assertEquals("4294967295", form.seed.text.toString())

        form.importPrompt("A portrait image", 768, 1024, null, "4294967296")

        assertEquals(ImageRatio.Portrait, form.ratio)
        assertEquals(ImageResolution.Pixels1024, form.resolution)
        assertEquals("", form.steps.text.toString())
        assertEquals("", form.seed.text.toString())
    }

    @Test
    fun officialCompilerMapsEachInstalledFamilyAndTheQueueBatch() = runBlocking {
        val models = catalog()
        val expected = mapOf(
            "z-image" to Triple("qwen3EncoderModel", "qwen3_encoder", "z_image_l2i"),
            "krea-2" to Triple("qwen3VLEncoderModel", "qwen3_vl_encoder", "qwen_image_l2i"),
        )
        for (model in models.main) {
            assertTrue(models.supportsGeneration(model))
            val (slot, encoderType, outputType) = expected.getValue(model.base)
            val form = GenerationForm().apply {
                prompt = "A test image"
                ratio = ImageRatio.Portrait
                resolution = ImageResolution.Pixels1024
                seed.setTextForFixture("1729")
                selectMainModel(model.key, models)
            }
            val slots = components(models, form)
            assertEquals(encoderType, models.model(slots.single { it.key == slot }.candidateKeys.single())?.type)
            assertEquals(
                if (model.base == "krea-2") "anima" else "flux",
                models.model(slots.single { it.key == "vae" }.candidateKeys.single())?.base,
            )
            slots.filter { it.required }.forEach { form.selectComponent(it.key, it.candidateKeys.single(), slots) }
            val parameters = assertNotNull(form.parameters(models, components(models, form)))
            val request = enqueueThroughApp(this, parameters, models)
            val batch = request.getValue("batch").jsonObject
            assertTrue(batch.getValue("idempotency_key").jsonPrimitive.content.isNotBlank())
            assertEquals(JsonPrimitive("project"), batch["project_id"])
            assertEquals(JsonPrimitive(1), batch["runs"])
            val nodes = batch.getValue("graph").jsonObject.getValue("nodes").jsonObject
            val denoise = nodes.getValue("denoise_latents").jsonObject
            assertEquals(JsonPrimitive(768), denoise["width"])
            assertEquals(JsonPrimitive(1024), denoise["height"])
            val output = nodes.getValue("canvas_output").jsonObject
            assertEquals(JsonPrimitive(outputType), output["type"])
            assertEquals(buildJsonObject { put("board_id", "board") }, output["board"])
            val data = batch.getValue("data").jsonArray.single().jsonArray.map(JsonElement::jsonObject)
            assertEquals(JsonArray(listOf(JsonPrimitive(1729))), batchValues(data, "seed"))
            assertEquals(JsonArray(listOf(JsonPrimitive("A test image"))), batchValues(data, "positive_prompt"))
        }
    }

    @Test
    fun switchingMainModelClearsComponentsAndKeepsUnsupportedModelsVisible() = runBlocking {
        val unsupported = buildJsonObject {
            put("key", "unknown")
            put("name", "Unknown family")
            put("base", "unknown")
            put("type", "main")
        }
        val models = catalog(listOf(unsupported))
        val other = models.main.single { it.key == "unknown" }
        assertFalse(models.supportsGeneration(other))
        assertNull(models.mainModel(other.key))

        val form = GenerationForm().apply { prompt = "A test image" }
        val original = assertNotNull(form.parameters(models, components(models, form)))
        val second = models.main.first { models.supportsGeneration(it) && it.key != original.modelKey }
        form.selectMainModel(second.key, models)
        val cleared = components(models, form)
        assertTrue(cleared.filter { it.required }.all { it.selectedKey == null })
        assertNull(form.parameters(models, cleared))
        form.fill(original)
        assertEquals(original.components, form.parameters(models, components(models, form))?.components)
    }

    @Test
    fun bundledComponentSourceIsResolvedWithoutAFormControl() = runBlocking {
        val original = catalog()
        val checkpoint = original.raw.map(JsonElement::jsonObject).single {
            it.getValue("base").jsonPrimitive.content == "z-image" && it.getValue("type").jsonPrimitive.content == "main"
        }
        val bundle = JsonObject(checkpoint + mapOf(
            "key" to JsonPrimitive("bundled-source"),
            "name" to JsonPrimitive("Bundled source"),
            "format" to JsonPrimitive("diffusers"),
        ))
        val models = OfficialGenerationCompiler.catalog(JsonArray(listOf(checkpoint, bundle)), original.capabilities)
        val key = checkpoint.getValue("key").jsonPrimitive.content
        val slots = OfficialGenerationCompiler.components(models, ComponentQuery(key, emptyMap(), useDefaults = false))
        val source = slots.single { it.key == "componentSourceModel" }
        assertFalse(source.showInForm)
        assertEquals("bundled-source", source.selectedKey)
        assertTrue(slots.all { it.selectionValid })
        val form = GenerationForm().apply {
            prompt = "A test image"
            selectMainModel(key, models)
        }
        val parameters = assertNotNull(form.parameters(models, slots))
        val request = enqueueThroughApp(this, parameters, models)
        val loader = request.getValue("batch").jsonObject.getValue("graph").jsonObject
            .getValue("nodes").jsonObject.getValue("model_loader").jsonObject
        assertEquals(JsonPrimitive("bundled-source"), loader.getValue("qwen3_source_model").jsonObject["key"])
    }

    @Test
    fun existingSnapshotsAndBothKindsOfGalleryOutputStillLoad() {
        val legacy = invokeJson.decodeFromString<GenerationParameters>(
            """{"prompt":"Test","modelKey":"main","modelName":"Turbo","ratio":"Portrait","steps":8,"seed":1729}""",
        )
        assertEquals(ImageDimensions(480, 640), legacy.dimensions)
        val body = fixture("image-queue").jsonObject.getValue("item").jsonObject.getValue("body").jsonObject
        val session = body.getValue("session").jsonObject
        val sources = session.getValue("prepared_source_mapping").jsonObject
        val compiledSources = JsonObject(sources.mapValues { JsonPrimitive("canvas_output") })
        val compiledSession = JsonObject(session + ("prepared_source_mapping" to compiledSources))
        for (result in listOf(body, JsonObject(body + ("session" to compiledSession)))) {
            val item = invokeJson.decodeFromJsonElement(QueueItem.serializer(), result)
            assertEquals(QueueStatus.Completed, item.state)
            assertEquals("phase-0-sample.png", item.result?.name)
            assertEquals(512, item.result?.width)
            assertEquals(512, item.result?.height)
        }
    }

    private suspend fun enqueueThroughApp(
        scope: CoroutineScope,
        parameters: GenerationParameters,
        models: GenerationModels,
    ): JsonObject {
        val requestBody = CompletableDeferred<JsonObject>()
        val accepted = CompletableDeferred<Long>()
        val engine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/v1/projects/project" -> {
                    val query = request.url.parameters
                    if (query["max_canvas_schema_version"] == "8" && query["max_document_schema_version"] == "4") {
                        respond("""{"data":{"documentSchemaVersion":4},"workspace":{"data":{"settings":{}}}}""")
                    } else {
                        respond("""{"detail":{"code":"document_schema_unsupported"}}""", HttpStatusCode.PreconditionFailed)
                    }
                }
                "/api/v1/queue/default/enqueue_batch" -> {
                    assertEquals(HttpMethod.Post, request.method)
                    requestBody.complete(invokeJson.parseToJsonElement((request.body as TextContent).text).jsonObject)
                    respond("""{"enqueued":1,"item_ids":[17]}""")
                }
                else -> error("Unexpected request: ${request.url.encodedPath}")
            }
        }
        HttpClient(engine).use { client ->
            val connection = ServerConnection(ServerAddress.parse("https://example.com"), "7.0.0")
            val queue = GenerationQueue(InvokeApi(client), connection, "project", TestPlatformServices(), scope) {
                error("Unexpected authentication failure")
            }
            queue.synchronize()
            queue.submit(Board("board", "Inbox", "project"), parameters, models) { accepted.complete(it) }
            assertEquals(17L, withTimeout(5_000) { accepted.await() })
            return requestBody.await()
        }
    }

    private suspend fun catalog(extra: List<JsonObject> = emptyList()): GenerationModels {
        val installed = fixture("models").jsonObject.getValue("body").jsonObject.getValue("models").jsonArray
        return OfficialGenerationCompiler.catalog(JsonArray(installed + extra), fixture("generation-capabilities").jsonArray)
    }

    private suspend fun components(models: GenerationModels, form: GenerationForm) =
        OfficialGenerationCompiler.components(models, requireNotNull(form.componentQuery(models)))

    private fun batchValues(data: List<JsonObject>, node: String) =
        data.single { it.getValue("node_path").jsonPrimitive.content == node }.getValue("items").jsonArray

    private fun fixture(name: String): JsonElement {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { it.resolve("docs/fixtures/invokeai/7.0.0").isDirectory }
        return invokeJson.parseToJsonElement(root.resolve("docs/fixtures/invokeai/7.0.0/$name.json").readText())
    }
}

private fun androidx.compose.foundation.text.input.TextFieldState.setTextForFixture(value: String) = edit {
    replace(0, length, value)
}
