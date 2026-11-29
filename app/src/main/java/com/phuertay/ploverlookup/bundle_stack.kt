package com.phuertay.ploverlookup

import org.json.JSONObject
import java.io.File

data class BundleLayer(
    val file: String,
    val name: String,
    val python: Boolean,
)

private val INDEX_NAMES = setOf("stack.toml", "stack.json", "maps.json")

fun parseBundleStack(text: String): List<BundleLayer> {
    val trimmed = text.trimStart()
    val layers = if (trimmed.startsWith("{")) parseJsonStack(trimmed) else parseTomlStack(text)
    if (layers.isEmpty()) throw PloverJsonException("bundle stack is empty")
    return layers
}

fun bundleLayers(dir: File, zipNames: List<String>): List<BundleLayer> {
    val stack = bundleStackFile(dir)
    val layers = if (stack != null) parseBundleStack(stack.readText()) else layersFromNames(zipNames)
    if (layers.isEmpty()) throw PloverJsonException("bundle has no dictionaries")
    return layers
}

fun layersFromNames(names: List<String>): List<BundleLayer> {
    val layers = ArrayList<BundleLayer>()
    val seen = HashSet<String>()
    for (raw in names) {
        val name = raw.replace('\\', '/').substringAfterLast('/')
        val lower = name.lowercase()
        if (lower in INDEX_NAMES || lower.endsWith("_tables.json")) continue
        if (!(lower.endsWith(".json") || lower.endsWith(".py"))) continue
        if (!seen.add(lower)) continue
        layers.add(BundleLayer(file = name, name = name, python = isPythonDict(name)))
    }
    return layers
}

fun bundleFile(dir: File, name: String): File {
    val direct = File(dir, name)
    if (direct.isFile) return direct
    val want = name.replace('\\', '/').substringAfterLast('/')
    return dir.walkTopDown().firstOrNull { it.isFile && it.name == want }
        ?: throw PloverJsonException("bundle missing $name")
}

fun isZipBytes(header: ByteArray): Boolean {
    return header.size >= 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()
}

internal fun bundleStackFile(dir: File): File? {
    for (name in listOf("stack.toml", "stack.json", "maps.json")) {
        val root = File(dir, name)
        if (root.isFile) return root
        val nested = dir.listFiles()?.firstOrNull { it.isDirectory }?.let { File(it, name) }
        if (nested != null && nested.isFile) return nested
    }
    return null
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
