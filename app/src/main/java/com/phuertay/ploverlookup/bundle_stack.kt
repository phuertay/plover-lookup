package com.phuertay.ploverlookup

import org.json.JSONObject

data class BundleLayer(
    val kind: String,
    val engine: String?,
    val file: String?,
    val name: String,
)

fun parseBundleStack(text: String): List<BundleLayer> {
    val root = JSONObject(text)
    val rows = root.optJSONArray("top_wins") ?: throw PloverJsonException("bundle has no top_wins")
    val layers = ArrayList<BundleLayer>(rows.length())
    for (index in 0 until rows.length()) {
        val row = rows.getJSONObject(index)
        val kind = when {
            row.has("kind") -> row.getString("kind")
            row.has("engine") -> "engine"
            else -> "map"
        }
        val engine = row.optString("engine").ifEmpty { null }
        val file = row.optString("file").ifEmpty { null }
        val name = when {
            row.has("name") -> row.getString("name")
            engine != null -> engine
            file != null -> file
            else -> "Dictionary"
        }
        layers.add(BundleLayer(kind, engine, file, name))
    }
    if (layers.isEmpty()) throw PloverJsonException("bundle stack is empty")
    return layers
}

fun isZipBytes(header: ByteArray): Boolean {
    return header.size >= 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()
}
