package com.phuertay.ploverlookup

class EmilyEngine(tablesJson: String) : Engine {
    override val longestKey = 1
    private val tables = JsonVal.parse(tablesJson)
    private val starters = tables.get("starters").asList()?.mapNotNull { it.asString() }?.toSet() ?: emptySet()
    private val attachment = tables.get("attachment").asString() ?: "space"
    private val symbols = tables.get("symbols")
    private val reverseIndex: Map<String, List<String>> by lazy { buildReverse() }

    override fun lookup(strokes: List<String>): String? {
        if (strokes.size != 1) return null
        return try {
            lookupStroke(strokes[0])
        } catch (_: Miss) {
            null
        }
    }

    override fun reverse(text: String): List<String> = reverseIndex[text].orEmpty()

    private fun lookupStroke(raw: String): String {
        var stroke = raw
        if (stroke.any { it in "1234506789" }) {
            val numbers = charArrayOf('O', 'S', 'T', 'P', 'H', 'A', 'F', 'P', 'L', 'T')
            val chars = stroke.toCharArray()
            for (index in chars.indices) {
                if (chars[index].isDigit()) chars[index] = numbers[chars[index] - '0']
            }
            stroke = "#" + String(chars)
        }
        val match = PARTS.matchEntire(stroke) ?: throw Miss()
        val starter = match.groupValues[1]
        val attachments = match.groupValues[2]
        val capitalisation = match.groupValues[3]
        val variants = match.groupValues[4]
        val pattern = match.groupValues[5]
        val repetitions = match.groupValues[6]
        if (starter !in starters) throw Miss()
        val attachLeft = (attachment == "space") xor ('A' in attachments)
        val attachRight = (attachment == "space") xor ('O' in attachments)
        val capital = capitalisation == "*"
        var variant = 0
        if ('E' in variants) variant += 1
        if ('U' in variants) variant += 2
        var repeat = 1
        if ('S' in repetitions) repeat += 1
        if ('T' in repetitions) repeat += 2
        val table = symbols.get(starter)
        if (!table.has(pattern)) throw Miss()
        val selectionNode = table.get(pattern)
        val selection = selectionNode.asList()?.getOrNull(variant)?.asString()
            ?: selectionNode.asString()
            ?: throw Miss()
        var output = selection.repeat(repeat)
        if (selection !in setOf("{*!}", "{*?}")) {
            output = " $output "
            if (attachLeft) output = "{^}$output"
            if (attachRight) output = "$output{^}"
            if (attachment == "space") {
                if (!attachLeft) output = "{}$output"
                if (!attachRight) output = "$output{}"
            }
        }
        if (capital) output += "{-|}"
        return output
    }

    private fun buildReverse(): Map<String, List<String>> {
        val rev = LinkedHashMap<String, MutableList<String>>()
        val tableMap = symbols.asMap() ?: return emptyMap()
        for ((starter, tableVal) in tableMap) {
            val table = tableVal.asMap() ?: continue
            for ((pattern, entry) in table) {
                val list = entry.asList()
                val variantCount = if (list != null) 4 else 1
                for (variant in 0 until variantCount) {
                    if (list != null && list.getOrNull(variant)?.asString().isNullOrEmpty()) continue
                    val eu = (if (variant and 1 != 0) "E" else "") + (if (variant and 2 != 0) "U" else "")
                    for (ao in listOf("", "A", "O", "AO")) {
                        for (cap in listOf("", "*", "-")) {
                            for (rep in listOf("", "S", "T", "TS")) {
                                val stroke = starter + ao + cap + eu + pattern + rep
                                val out = lookup(listOf(stroke)) ?: continue
                                rev.getOrPut(out) { mutableListOf() }.add(stroke)
                            }
                        }
                    }
                }
            }
        }
        return rev
    }

    private class Miss : Exception()

    companion object {
        private val PARTS = Regex("""([#STKPWHR]*)([AO]*)([*-]?)([EU]*)([FRPBLG]*)([TS]*)""")
    }
}
