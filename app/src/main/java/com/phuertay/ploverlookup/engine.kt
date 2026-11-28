package com.phuertay.ploverlookup

fun interface ParentMaps {
    fun get(stroke: String): String?
}

interface Engine {
    val longestKey: Int

    fun lookup(strokes: List<String>): String?

    fun reverse(text: String): List<String> = emptyList()
}

fun engineKindOf(name: String): String? {
    return when (name.lowercase()) {
        "shrimple.yaml" -> "shrimple"
        "jeff-phrasing-contracted.py" -> "jeff"
        "emily-symbols.py" -> "emily"
        "harri_numbers.py" -> "harri"
        "josiah_afterburner.py" -> "afterburner"
        else -> null
    }
}

fun loadEngine(kind: String, files: Map<String, String>, parents: ParentMaps): Engine {
    return when (kind) {
        "jeff" -> JeffEngine(files.getValue("jeff_tables.json"))
        "emily" -> EmilyEngine(files.getValue("emily_tables.json"))
        "harri" -> HarriEngine(files.getValue("harri_tables.json"))
        "shrimple" -> ShrimpleEngine(files.getValue("shrimple.yaml"))
        "afterburner" -> AfterburnerEngine(files.getValue("afterburner_tables.json"), parents)
        else -> throw IllegalArgumentException("unknown engine $kind")
    }
}
