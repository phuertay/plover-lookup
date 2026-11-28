package com.phuertay.ploverlookup

import org.json.JSONArray
import org.json.JSONObject

/** Nested JSON as maps/lists. Empty object keys are Python None. */
internal class JsonVal(private val raw: Any?) {
    val isNull: Boolean get() = raw == null

    fun asString(): String? = raw as? String

    fun asBool(): Boolean? = raw as? Boolean

    fun asInt(): Int? = when (raw) {
        is Number -> raw.toInt()
        is String -> raw.toIntOrNull()
        else -> null
    }

    fun asList(): List<JsonVal>? {
        val list = raw as? List<*> ?: return null
        return list.map { JsonVal(it) }
    }

    fun asMap(): Map<String, JsonVal>? {
        val map = raw as? Map<*, *> ?: return null
        return map.entries.associate { (key, value) -> key.toString() to JsonVal(value) }
    }

    fun get(key: String): JsonVal {
        val map = asMap() ?: return JsonVal(null)
        return map[key] ?: JsonVal(null)
    }

    fun has(key: String): Boolean = asMap()?.containsKey(key) == true

    companion object {
        fun parse(text: String): JsonVal = JsonVal(fromJson(JSONObject(text)))

        fun parseValue(text: String): JsonVal {
            val trimmed = text.trim()
            return JsonVal(
                when {
                    trimmed.startsWith("{") -> fromJson(JSONObject(trimmed))
                    trimmed.startsWith("[") -> fromJson(JSONArray(trimmed))
                    else -> fromJson(JSONObject.NULL)
                },
            )
        }

        private fun fromJson(value: Any?): Any? {
            return when (value) {
                null, JSONObject.NULL -> null
                is JSONObject -> {
                    val out = LinkedHashMap<String, Any?>()
                    val keys = value.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        out[key] = fromJson(value.get(key))
                    }
                    out
                }
                is JSONArray -> (0 until value.length()).map { fromJson(value.get(it)) }
                else -> value
            }
        }
    }
}
