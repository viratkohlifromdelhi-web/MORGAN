package com.example.ludo.desktop

import kotlinx.serialization.json.*
import java.time.Instant

/**
 * Helpers for encoding/decoding Firestore REST API v1 typed value objects.
 */
object FirestoreValueCodec {
    fun stringVal(v: String): JsonObject = buildJsonObject { put("stringValue", v) }
    fun intVal(v: Long): JsonObject = buildJsonObject { put("integerValue", v.toString()) }
    fun doubleVal(v: Double): JsonObject = buildJsonObject { put("doubleValue", v) }
    fun boolVal(v: Boolean): JsonObject = buildJsonObject { put("booleanValue", v) }
    fun nullVal(): JsonObject = buildJsonObject { put("nullValue", JsonNull) }
    fun emptyMapVal(): JsonObject = buildJsonObject {
        put("mapValue", buildJsonObject { put("fields", buildJsonObject {}) })
    }

    fun mapVal(entries: Map<String, JsonObject>): JsonObject = buildJsonObject {
        put("mapValue", buildJsonObject {
            put("fields", buildJsonObject {
                entries.forEach { (k, v) -> put(k, v) }
            })
        })
    }

    fun arrayVal(items: List<JsonObject>): JsonObject = buildJsonObject {
        put("arrayValue", buildJsonObject {
            put("values", buildJsonArray {
                items.forEach { add(it) }
            })
        })
    }

    fun timestampVal(epochMs: Long): JsonObject = buildJsonObject {
        put("timestampValue", Instant.ofEpochMilli(epochMs).toString())
    }

    fun docNameToId(fullName: String): String =
        fullName.substringAfterLast('/').trim()

    fun fieldsOf(doc: JsonObject): JsonObject =
        doc["fields"] as? JsonObject ?: JsonObject(emptyMap())

    fun readString(fields: JsonObject, key: String, default: String = ""): String {
        val v = fields[key] as? JsonObject ?: return default
        return (v["stringValue"] as? JsonPrimitive)?.contentOrNull ?: default
    }

    fun readLong(fields: JsonObject, key: String, default: Long = 0L): Long {
        val v = fields[key] as? JsonObject ?: return default
        (v["integerValue"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()?.let { return it }
        (v["doubleValue"] as? JsonPrimitive)?.doubleOrNull?.let { return it.toLong() }
        return default
    }

    fun readBool(fields: JsonObject, key: String, default: Boolean = false): Boolean {
        val v = fields[key] as? JsonObject ?: return default
        return (v["booleanValue"] as? JsonPrimitive)?.booleanOrNull ?: default
    }

    fun readTimestampMs(fields: JsonObject, key: String, default: Long = 0L): Long {
        val v = fields[key] as? JsonObject ?: return default
        val ts = (v["timestampValue"] as? JsonPrimitive)?.contentOrNull
        if (!ts.isNullOrBlank()) {
            return runCatching { Instant.parse(ts).toEpochMilli() }.getOrDefault(default)
        }
        return readLong(fields, key, default)
    }

    fun readStringList(fields: JsonObject, key: String): List<String> {
        val v = fields[key] as? JsonObject ?: return emptyList()
        val arr = v["arrayValue"]?.jsonObject?.get("values") as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            (el as? JsonObject)?.get("stringValue")?.jsonPrimitive?.contentOrNull
        }
    }

    fun readMap(fields: JsonObject, key: String): JsonObject {
        val v = fields[key] as? JsonObject ?: return JsonObject(emptyMap())
        return v["mapValue"]?.jsonObject?.get("fields") as? JsonObject ?: JsonObject(emptyMap())
    }

    fun readIntMap(fields: JsonObject, key: String): Map<String, Int> {
        val m = readMap(fields, key)
        val out = LinkedHashMap<String, Int>(m.size)
        for ((k, v) in m) {
            val obj = v as? JsonObject ?: continue
            val n = (obj["integerValue"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
                ?: (obj["doubleValue"] as? JsonPrimitive)?.doubleOrNull?.toInt()
                ?: continue
            out[k] = n
        }
        return out
    }

    fun readLongMap(fields: JsonObject, key: String): Map<String, Long> {
        val m = readMap(fields, key)
        val out = LinkedHashMap<String, Long>(m.size)
        for ((k, v) in m) {
            val obj = v as? JsonObject ?: continue
            val n = (obj["integerValue"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()
                ?: (obj["doubleValue"] as? JsonPrimitive)?.doubleOrNull?.toLong()
                ?: continue
            out[k] = n
        }
        return out
    }

    fun readStringListMap(fields: JsonObject, key: String): Map<String, List<String>> {
        val m = readMap(fields, key)
        val out = LinkedHashMap<String, List<String>>(m.size)
        for ((k, v) in m) {
            val obj = v as? JsonObject ?: continue
            val arr = obj["arrayValue"]?.jsonObject?.get("values") as? JsonArray ?: continue
            val list = arr.mapNotNull { (it as? JsonObject)?.get("stringValue")?.jsonPrimitive?.contentOrNull }
            if (list.isNotEmpty()) out[k] = list
        }
        return out
    }
}
