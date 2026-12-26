package app.aura

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

class AiCompanionTest {

    @Test
    fun toolSchemasAreValidJson() {
        val tools = AiToolSchemas.build()
        assertEquals(3, tools.size)
        val names = tools.map { element ->
            val obj = element as JsonObject
            (obj["function"] as JsonObject)["name"]!!.jsonPrimitive.content
        }
        assertEquals(listOf("write_theme", "write_layout", "write_plugin"), names)
        tools.forEach { element ->
            val function = (element as JsonObject)["function"] as JsonObject
            val parameters = function["parameters"] as JsonObject
            assertTrue(parameters.containsKey("properties"))
            val required = parameters["required"] as JsonArray
            assertTrue(required.isNotEmpty())
        }
    }

    @Test
    fun promptParserExtractsToolBlocks() {
        val content = "好的，补丁如下。\n```json\n{\"tool\": \"write_layout\", \"summary\": \"测试\", \"args\": {\"hideComments\": true}}\n```\n收尾"
        val (plain, calls) = AiToolParser.parse(content)
        assertEquals(1, calls.size)
        assertEquals("write_layout", calls[0].tool)
        assertEquals("测试", calls[0].summary)
        assertTrue(plain.contains("好的"))
        assertTrue(plain.contains("收尾"))
        assertTrue(!plain.contains("```"))
    }

    @Test
    fun promptParserIgnoresUnknownTools() {
        val content = "```json\n{\"tool\": \"hack_phone\", \"args\": {}}\n```"
        val (_, calls) = AiToolParser.parse(content)
        assertTrue(calls.isEmpty())
    }
}
