package com.phuertay.ploverlookup

fun interface ParentMaps {
    fun get(stroke: String): String?
}

interface Engine {
    val longestKey: Int

    fun lookup(strokes: List<String>): String?

    fun reverse(text: String): List<String> = emptyList()
}

fun isPythonDict(name: String): Boolean {
    val lower = name.lowercase()
    return lower.endsWith(".py") || lower.endsWith(".yaml") || lower.endsWith(".yml")
}

fun pythonFileName(name: String): String {
    val lower = name.lowercase()
    return if (lower.endsWith(".yaml") || lower.endsWith(".yml")) "shrimple.py" else name
}
