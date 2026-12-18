package io.github.luffy016.roottoreal

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull

/** A MapStore's contents as JSON text and back (strings, whole numbers, booleans and string lists only). */
internal object JsonMap {
    fun encode(map: Map<String, Any?>): String = JsonObject(map.mapValues { (_, v) ->
        when (v) {
            null -> JsonNull
            is String -> JsonPrimitive(v)
            is Number -> JsonPrimitive(v)
            is Boolean -> JsonPrimitive(v)
            is Collection<*> -> JsonArray(v.map { JsonPrimitive(it.toString()) })
            else -> JsonPrimitive(v.toString())
        }
    }).toString()

    fun decode(text: String?): Map<String, Any?> {
        if (text.isNullOrBlank()) return emptyMap()
        val o = runCatching { Json.parseToJsonElement(text) as JsonObject }.getOrNull() ?: return emptyMap()
        return o.mapValues { (_, v) ->
            when (v) {
                is JsonArray -> v.map { (it as JsonPrimitive).content }
                is JsonPrimitive -> when {
                    v.isString -> v.content
                    v.booleanOrNull != null -> v.booleanOrNull
                    else -> v.longOrNull
                }
                else -> null
            }
        }
    }
}
