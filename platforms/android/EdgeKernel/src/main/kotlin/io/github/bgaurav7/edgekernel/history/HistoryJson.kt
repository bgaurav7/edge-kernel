package io.github.bgaurav7.edgekernel.history

import io.github.bgaurav7.edgekernel.connectors.*
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Thrown when saved history is not valid JSON, is from a newer version, or is malformed. */
class HistoryFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

private const val VERSION = 1

/**
 * Encodes the history as JSON. Storage, encryption and deletion stay with the app.
 * Image, audio and binary parts are not written (files get large); they come back as a text marker.
 */
internal fun encodeHistory(messages: List<ChatMessage>): String {
    val array = JSONArray()
    for (m in messages) {
        val o = JSONObject()
        o.put("role", m.role.name)
        m.name?.let { o.put("name", it) }
        m.toolCallId?.let { o.put("toolCallId", it) }
        o.put("parts", JSONArray().also { arr -> m.parts.forEach { arr.put(encodePart(it)) } })
        o.put("toolResults", JSONArray().also { arr ->
            m.toolResults.forEach {
                arr.put(JSONObject().put("callId", it.callId).put("name", it.name)
                    .put("result", it.result).put("isError", it.isError))
            }
        })
        o.put("metadata", JSONObject().also { meta -> m.metadata.forEach { (k, v) -> meta.put(k, v) } })
        array.put(o)
    }
    return JSONObject().put("version", VERSION).put("messages", array).toString()
}

private fun encodePart(p: ContentPart): JSONObject {
    val o = JSONObject().put("type", p.type.name)
    if (p.type == ContentPartType.TEXT) {
        p.text?.let { o.put("text", it) }
    } else {
        o.put("omitted", true)
        p.mimeType?.let { o.put("mimeType", it) }
    }
    return o
}

/** Decodes [toJson] output into a new history. Throws [HistoryFormatException]; nothing else is changed. */
internal fun decodeHistory(json: String): ChatHistory {
    try {
        val root = JSONObject(json)
        val version = root.getInt("version")
        if (version != VERSION) throw HistoryFormatException("Unsupported history version $version")
        val arr = root.getJSONArray("messages")
        val out = mutableListOf<ChatMessage>()
        for (i in 0 until arr.length()) out += decodeMessage(arr.getJSONObject(i))
        return ChatHistory().also { it.restore(out) }
    } catch (e: JSONException) {
        throw HistoryFormatException("Invalid history JSON: ${e.message}", e)
    } catch (e: IllegalArgumentException) {
        throw HistoryFormatException("Invalid history value: ${e.message}", e)
    }
}

private fun decodeMessage(o: JSONObject): ChatMessage {
    val parts = o.getJSONArray("parts").let { a -> (0 until a.length()).map { decodePart(a.getJSONObject(it)) } }
    val results = o.getJSONArray("toolResults").let { a ->
        (0 until a.length()).map {
            a.getJSONObject(it).let { r ->
                ToolResult(r.getString("callId"), r.getString("name"), r.getString("result"), r.getBoolean("isError"))
            }
        }
    }
    val metaObj = o.getJSONObject("metadata")
    val meta = metaObj.keys().asSequence().associateWith { metaObj.getString(it) }
    val msg = ChatMessage(ChatRole.valueOf(o.getString("role")), parts, results, meta)
    if (o.has("name")) msg.name = o.getString("name")
    if (o.has("toolCallId")) msg.toolCallId = o.getString("toolCallId")
    return msg
}

private fun decodePart(o: JSONObject): ContentPart {
    val type = ContentPartType.valueOf(o.getString("type"))
    if (type == ContentPartType.TEXT) return ContentPart(type).apply { text = o.optString("text", "") }
    val label = when (type) {
        ContentPartType.IMAGE -> "image"
        ContentPartType.AUDIO -> "audio"
        else -> "attachment"
    }
    return ContentPart(ContentPartType.TEXT).apply { text = "[$label omitted]" }
}
