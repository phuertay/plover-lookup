package com.phuertay.ploverlookup

import org.json.JSONObject

data class BundleLayer(
    val file: String,
    val name: String,
    val python: Boolean,
)

fun parseBundleStack(text: String): List<BundleLayer> {
    val trimmed = text.trimStart()
    val layers = if (trimmed.startsWith("{")) parseJsonStack(trimmed) else parseTomlStack(text)
    if (layers.isEmpty()) throw PloverJsonException("bundle stack is empty")
    return layers
}

fun isZipBytes(header: ByteArray): Boolean {
    return header.size >= 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()
}

private fun parseTomlStack(text: String): List<BundleLayer> {
    return quotedStringsInFilesList(text).map { name ->
        BundleLayer(file = name, name = name, python = isPythonDict(name))
    }
}

private fun quotedStringsInFilesList(text: String): List<String> {
    val files = ArrayList<String>()
    var inFiles = false
    val quoted = Regex("\"([^\"]+)\"|'([^']+)'")
    for (raw in text.lineSequence()) {
        val line = raw.substringBefore('#').trim()
        if (line.isEmpty()) continue
        if (!inFiles) {
            if (!line.startsWith("files")) continue
            inFiles = true
        }
        for (match in quoted.findAll(line)) {
            files.add(match.groupValues[1].ifEmpty { match.groupValues[2] })
        }
        if (inFiles && line.contains(']')) break
    }
    return files
}

private fun parseJsonStack(text: String): List<BundleLayer> {
    val root = JSONObject(text)
    val files = root.optJSONArray("files")
    if (files != null) {
        val layers = ArrayList<BundleLayer>(files.length())
        for (index in 0 until files.length()) {
            val name = files.getString(index)
            layers.add(BundleLayer(file = name, name = name, python = isPythonDict(name)))
        }
        return layers
    }
    val rows = root.optJSONArray("top_wins") ?: throw PloverJsonException("bundle has no files")
    val layers = ArrayList<BundleLayer>(rows.length())
    for (index in 0 until rows.length()) {
        val row = rows.getJSONObject(index)
        val file = row.optString("file").ifEmpty { row.optString("name") }
        val name = when {
            row.has("name") -> row.getString("name")
            file.isNotEmpty() -> file
            else -> "Dictionary"
        }
        val python = row.optString("kind") == "engine" ||
            row.has("engine") ||
            isPythonDict(file)
        if (file.isEmpty()) throw PloverJsonException("bundle layer has no file")
        layers.add(BundleLayer(file = file, name = name, python = python))
    }
    return layers
}
