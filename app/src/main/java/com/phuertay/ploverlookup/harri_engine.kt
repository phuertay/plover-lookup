package com.phuertay.ploverlookup

class HarriEngine : Engine {
    override val longestKey = 4

    override fun lookup(strokes: List<String>): String? {
        if (strokes.isEmpty() || strokes.size > longestKey) return null
        return try {
            lookupStrokes(strokes)
        } catch (_: Miss) {
            null
        }
    }

    override fun reverse(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val found = ArrayList<String>()
        val seen = HashSet<String>()
        val starters = STARTER_CHORD.entries.sortedByDescending { it.value.first.length }
        for ((starter, wrap) in starters) {
            val pre = wrap.first
            val suf = wrap.second
            if (pre.isNotEmpty() && !text.startsWith(pre)) continue
            if (suf.isNotEmpty() && !text.endsWith(suf)) continue
            val body = text.substring(pre.length, text.length - suf.length)
            val enc = encodeBody(body) ?: continue
            val stroke = joinHarri(starter, enc.first, enc.second, enc.third) ?: continue
            if (!seen.add(stroke)) continue
            if (lookup(listOf(stroke)) == text) found.add(stroke)
        }
        return found
    }

    private fun lookupStrokes(raw: List<String>): String {
        var prefix = ""
        var suffix = ""
        var outputNumber = ""
        for (strokeNumber in raw.indices) {
            var stroke = raw[strokeNumber]
            if (stroke.any { it in "0123456789" }) {
                stroke = "#" + stroke
                    .replace("0", "O")
                    .replace("1", "S")
                    .replace("2", "T")
                    .replace("3", "P")
                    .replace("4", "H")
                    .replace("5", "A")
                    .replace("6", "F")
                    .replace("7", "P")
                    .replace("8", "L")
                    .replace("9", "T")
            }
            val match = PARTS.matchEntire(stroke) ?: throw Miss()
            val starter = match.groupValues[1]
            val vowels = match.groupValues[2]
            val primary = match.groupValues[3]
            val secondary = match.groupValues[4]
            if (vowels.isEmpty() && primary.isEmpty() && secondary.isEmpty()) throw Miss()
            if (strokeNumber == 0) {
                val wrap = STARTER_CHORD[starter] ?: throw Miss()
                prefix = wrap.first
                suffix = wrap.second
                outputNumber += (PRIMARY[primary] ?: throw Miss()) +
                    (SECONDARY[secondary] ?: throw Miss()) +
                    (TRAILING[vowels] ?: throw Miss())
            } else {
                if (starter !in LINKER) throw Miss()
                val successive = (PRIMARY[primary] ?: throw Miss()) +
                    (SECONDARY[secondary] ?: throw Miss()) +
                    (TRAILING[vowels] ?: throw Miss())
                if (successive.length > endZeros(outputNumber)) throw Miss()
                outputNumber = outputNumber.dropLast(successive.length) + successive
            }
        }
        return prefix + outputNumber + suffix
    }

    private class Miss : Exception()
}

private val PARTS = Regex("""(#?\^?S?T?K?P?W?H?R?A?O?\*?)-?([EU]*)([FRPB]*)([LGTS]*)""")

private val STARTER_CHORD = mapOf(
    "#H" to ("" to ""),
    "#KWR" to ("{^" to "}"),
    "#P" to ("{^." to "}"),
    "#KHR" to ("{^:" to "}"),
    "#TWO" to ("20" to ""),
    "#TKH" to ("{^-" to "}"),
    "#TKPHR" to ("{^-" to "}{^%}"),
    "#TKHRA" to ("USD " to ""),
    "#TKPHRA" to ("USD " to " mn"),
    "#TKPWHRA" to ("USD " to " bn"),
    "#KP" to ("~" to ""),
    "#PR" to ("" to "%"),
)

private val LINKER = setOf("#TKHRA")

private val PRIMARY = mapOf(
    "" to "",
    "R" to "1",
    "RB" to "2",
    "B" to "3",
    "FR" to "4",
    "FRPB" to "5",
    "PB" to "6",
    "F" to "7",
    "FP" to "8",
    "P" to "9",
    "FB" to "0",
    "RP" to "0",
    "FRP" to "0",
    "FRB" to "0",
    "FPB" to "0",
    "RPB" to "0",
)

private val SECONDARY = mapOf(
    "" to "",
    "G" to "1",
    "GS" to "2",
    "S" to "3",
    "LG" to "4",
    "LGTS" to "5",
    "TS" to "6",
    "L" to "7",
    "LT" to "8",
    "T" to "9",
    "LS" to "0",
    "GT" to "0",
    "LGT" to "0",
    "LGS" to "0",
    "LTS" to "0",
    "GTS" to "0",
)

private val TRAILING = mapOf(
    "" to "",
    "E" to "0",
    "U" to "00",
    "EU" to ",000",
)

private val PRIM_REV = mapOf(
    '1' to "R",
    '2' to "RB",
    '3' to "B",
    '4' to "FR",
    '5' to "FRPB",
    '6' to "PB",
    '7' to "F",
    '8' to "FP",
    '9' to "P",
    '0' to "FB",
)

private val SEC_REV = mapOf(
    '1' to "G",
    '2' to "GS",
    '3' to "S",
    '4' to "LG",
    '5' to "LGTS",
    '6' to "TS",
    '7' to "L",
    '8' to "LT",
    '9' to "T",
    '0' to "LS",
)

private fun endZeros(text: String): Int {
    var count = 0
    var index = text.length - 1
    while (index >= 0 && text[index] == '0') {
        count += 1
        index -= 1
    }
    return count
}

private fun encodeBody(body: String): Triple<String, String, String>? {
    if (body.isEmpty()) return null
    var vowels = ""
    var rest = body
    when {
        rest.endsWith(",000") -> {
            vowels = "EU"
            rest = rest.dropLast(4)
        }
        rest.length > 2 && rest.endsWith("00") -> {
            vowels = "U"
            rest = rest.dropLast(2)
        }
        rest.length > 2 && rest.endsWith("0") -> {
            vowels = "E"
            rest = rest.dropLast(1)
        }
        rest == "00" -> return Triple("U", "", "")
        rest == "0" -> return Triple("E", "", "")
        rest == ",000" -> return Triple("EU", "", "")
    }
    if (rest.isEmpty()) return if (vowels.isNotEmpty()) Triple(vowels, "", "") else null
    if (!rest.all { it.isDigit() } || rest.length > 2) return null
    return if (rest.length == 1) {
        Triple(vowels, PRIM_REV.getValue(rest[0]), "")
    } else {
        Triple(vowels, PRIM_REV.getValue(rest[0]), SEC_REV.getValue(rest[1]))
    }
}

private fun joinHarri(starter: String, vowels: String, prim: String, sec: String): String? {
    if (vowels.isEmpty() && prim.isEmpty() && sec.isEmpty()) return null
    return if (vowels.isNotEmpty()) starter + vowels + prim + sec else "$starter-$prim$sec"
}
