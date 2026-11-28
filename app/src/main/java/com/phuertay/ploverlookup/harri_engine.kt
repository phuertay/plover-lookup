package com.phuertay.ploverlookup

class HarriEngine(tablesJson: String) : Engine {
    private val tables = JsonVal.parse(tablesJson)
    override val longestKey = tables.get("longest_key").asInt() ?: 4
    private val parts = Regex(tables.get("parts").asString() ?: throw IllegalArgumentException("harri parts"))
    private val digits = tables.get("digits").asString() ?: "0123456789"
    private val digitLetters = tables.get("digit_letters").asString() ?: "OSTPHAFPLT"
    private val starterChord = wrapMap(tables.get("starter_chord"))
    private val linker = tables.get("linker").asList()?.mapNotNull { it.asString() }?.toSet() ?: emptySet()
    private val primary = stringMap(tables.get("primary_number"))
    private val secondary = stringMap(tables.get("secondary_number"))
    private val trailing = stringMap(tables.get("trailing_zeroes"))
    private val primRev = stringMap(tables.get("prim_rev"))
    private val secRev = stringMap(tables.get("sec_rev"))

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
        val starters = starterChord.entries.sortedByDescending { it.value.first.length }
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
            if (stroke.any { it in digits }) {
                stroke = "#" + remapDigits(stroke)
            }
            val match = parts.matchEntire(stroke) ?: throw Miss()
            val starter = match.groupValues[1]
            val vowels = match.groupValues[2]
            val prim = match.groupValues[3]
            val sec = match.groupValues[4]
            if (vowels.isEmpty() && prim.isEmpty() && sec.isEmpty()) throw Miss()
            if (strokeNumber == 0) {
                val wrap = starterChord[starter] ?: throw Miss()
                prefix = wrap.first
                suffix = wrap.second
                outputNumber += (primary[prim] ?: throw Miss()) +
                    (secondary[sec] ?: throw Miss()) +
                    (trailing[vowels] ?: throw Miss())
            } else {
                if (starter !in linker) throw Miss()
                val successive = (primary[prim] ?: throw Miss()) +
                    (secondary[sec] ?: throw Miss()) +
                    (trailing[vowels] ?: throw Miss())
                if (successive.length > endZeros(outputNumber)) throw Miss()
                outputNumber = outputNumber.dropLast(successive.length) + successive
            }
        }
        return prefix + outputNumber + suffix
    }

    private fun remapDigits(stroke: String): String {
        return buildString(stroke.length) {
            for (ch in stroke) {
                val index = digits.indexOf(ch)
                append(if (index >= 0) digitLetters[index] else ch)
            }
        }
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
            Triple(vowels, primRev[rest] ?: return null, "")
        } else {
            Triple(vowels, primRev[rest[0].toString()] ?: return null, secRev[rest[1].toString()] ?: return null)
        }
    }

    private fun joinHarri(starter: String, vowels: String, prim: String, sec: String): String? {
        if (vowels.isEmpty() && prim.isEmpty() && sec.isEmpty()) return null
        return if (vowels.isNotEmpty()) starter + vowels + prim + sec else "$starter-$prim$sec"
    }

    private class Miss : Exception()
}

private fun wrapMap(value: JsonVal): Map<String, Pair<String, String>> {
    val map = value.asMap() ?: return emptyMap()
    return map.mapNotNull { (key, item) ->
        val prefix = item.get("prefix").asString().orEmpty()
        val suffix = item.get("suffix").asString().orEmpty()
        key to (prefix to suffix)
    }.toMap()
}

private fun stringMap(value: JsonVal): Map<String, String> {
    val map = value.asMap() ?: return emptyMap()
    return map.mapNotNull { (key, item) -> item.asString()?.let { key to it } }.toMap()
}

private fun endZeros(text: String): Int {
    var count = 0
    var index = text.length - 1
    while (index >= 0 && text[index] == '0') {
        count += 1
        index -= 1
    }
    return count
}
