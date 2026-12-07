package cc.vastsea.zrll.invokemobileui.invoke

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

private val emptyCanvas = invokeJson.parseToJsonElement(
    """
    {
      "version": 3,
      "document": {
        "version": 3,
        "width": 1024,
        "height": 1024,
        "background": "transparent",
        "stacks": {"control": [], "inpaint_mask": [], "raster": [], "regional_guidance": []}
      }
    }
    """,
)

@OptIn(ExperimentalUuidApi::class)
internal fun newProjectRequest(name: String) = buildJsonObject {
    val projectId = "project-${Uuid.random()}"
    val workflow = invokeJson.parseToJsonElement(
        """
        {
          "entries": [{
            "document": {
              "id": "workflow-${Uuid.random()}",
              "version": 2,
              "nodes": [],
              "edges": [],
              "form": {
                "rootElementId": "root",
                "elements": {
                  "root": {"id": "root", "type": "container", "data": {"layout": "column", "children": []}}
                }
              }
            }
          }]
        }
        """,
    )
    put("project_id", projectId)
    put("name", name)
    put("minimum_canvas_schema_version", 3)
    put("max_canvas_schema_version", 3)
    put("minimum_document_schema_version", 4)
    put("max_document_schema_version", 4)
    // InvokeAI's editor supplies its default workspace the first time this project is opened.
    put("data", buildJsonObject {
        put("documentSchemaVersion", 4)
        put("id", projectId)
        put("name", name)
        put("canvas", emptyCanvas)
        put("workflows", workflow)
    })
}
