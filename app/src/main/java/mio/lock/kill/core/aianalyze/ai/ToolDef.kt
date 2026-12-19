package mio.lock.kill.core.aianalyze.ai

import org.json.JSONArray
import org.json.JSONObject

data class ToolDef(
    val name: String,
    val description: String,
    val parameters: JSONObject,
) {
    fun toOpenAiJson(): JSONObject = JSONObject().apply {
        put("type", "function")
        put("function", JSONObject().apply {
            put("name", name)
            put("description", description)
            put("parameters", parameters)
        })
    }

    fun toClaudeJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("description", description)
        put("input_schema", parameters)
    }
}

fun objSchema(vararg props: Pair<String, String>, required: List<String>): JSONObject {
    val properties = JSONObject()
    props.forEach { (name, desc) ->
        properties.put(name, JSONObject().apply {
            put("type", "string")
            put("description", desc)
        })
    }
    return JSONObject().apply {
        put("type", "object")
        put("properties", properties)
        put("required", JSONArray(required))
    }
}
