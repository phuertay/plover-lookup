package com.phuertay.ploverlookup

class ShrimpleEngine(yaml: String) : Engine {
    private val config = parseShrimpleYaml(yaml)
    override val longestKey = config.maxOutline

    override fun lookup(strokes: List<String>): String? {
        if (strokes.isEmpty() || strokes.size > longestKey) return null
        val first = stenoBits(strokes[0]) ?: return null
        val starter = config.starters.firstOrNull { it.matches(first) } ?: return null
        val pieces = ArrayList<LetterHit>()
        val firstRest = first and starter.mask.inv()
        if (firstRest != 0L) {
            val hits = matchLetters(firstRest, first) ?: return null
            pieces.addAll(hits)
        }
        for (index in 1 until strokes.size) {
            val bits = stenoBits(strokes[index]) ?: return null
            val hits = matchLetters(bits, bits) ?: return null
            pieces.addAll(hits)
        }
        pieces.sortBy { it.order }
        return starter.definition + pieces.joinToString("") { it.data }
    }

    private fun matchLetters(remainingStart: Long, full: Long): List<LetterHit>? {
        var remaining = remainingStart
        val hits = ArrayList<LetterHit>()
        var index = 0
        val letters = config.letters
        while (index < letters.size) {
            val letter = letters[index]
            if (letter.matches(remaining, full)) {
                val group = ArrayList<ShrimpleLetter>()
                group.add(letter)
                index += 1
                while (index < letters.size && letters[index].sameTrigger(letter)) {
                    group.add(letters[index])
                    index += 1
                }
                remaining = remaining and letter.stroke.inv()
                for (item in group) hits.add(LetterHit(item.data, item.order))
            } else {
                index += 1
            }
        }
        return if (remaining == 0L) hits else null
    }
}

private data class LetterHit(val data: String, val order: Int)

private data class ShrimpleStarter(val stroke: Long, val mask: Long, val definition: String) {
    fun matches(bits: Long): Boolean = (bits and mask) == stroke
}

private data class ShrimpleLetter(val stroke: Long, val avoid: Long, val data: String, val order: Int) {
    fun matches(remaining: Long, full: Long): Boolean {
        return (remaining and stroke) == stroke && (full and avoid) == 0L
    }

    fun sameTrigger(other: ShrimpleLetter): Boolean = stroke == other.stroke && avoid == other.avoid
}

private data class ShrimpleConfig(
    val maxOutline: Int,
    val starters: List<ShrimpleStarter>,
    val letters: List<ShrimpleLetter>,
)

internal fun stenoBits(raw: String): Long? {
    var stroke = raw.trim()
    if (stroke.isEmpty()) return null
    var bits = 0L
    while (stroke.isNotEmpty() && stroke[0] in PREFIX_CHARS) {
        bits = bits or when (stroke[0]) {
            '#' -> BIT_NUM
            '^' -> BIT_CARET
            '+' -> BIT_PLUS
            else -> return null
        }
        stroke = stroke.substring(1)
    }
    val match = STROKE_BODY.matchEntire(stroke) ?: return null
    bits = bits or leftBits(match.groupValues[1])
    if (match.groupValues[2].isNotEmpty()) bits = bits or BIT_A
    if (match.groupValues[3].isNotEmpty()) bits = bits or BIT_O
    if (match.groupValues[4].isNotEmpty()) bits = bits or BIT_STAR
    if (match.groupValues[5].isNotEmpty()) bits = bits or BIT_E
    if (match.groupValues[6].isNotEmpty()) bits = bits or BIT_U
    bits = bits or rightBits(match.groupValues[8])
    return bits
}

private fun leftBits(keys: String): Long {
    var bits = 0L
    for (ch in keys) {
        bits = bits or (LEFT_BITS[ch] ?: return 0L)
    }
    return bits
}

private fun rightBits(keys: String): Long {
    var bits = 0L
    for (ch in keys) {
        bits = bits or (RIGHT_BITS[ch] ?: return 0L)
    }
    return bits
}

private fun parseShrimpleYaml(text: String): ShrimpleConfig {
    var section = ""
    var maxOutline = 12
    val starters = ArrayList<ShrimpleStarter>()
    val letters = ArrayList<ShrimpleLetter>()
    var current = LinkedHashMap<String, String>()

    fun flush() {
        if (current.isEmpty()) return
        val stroke = stenoBits(current["stroke"] ?: return) ?: return
        when (section) {
            "starters" -> {
                val maskText = current["mask"]
                val mask = if (maskText.isNullOrEmpty()) -1L else (stenoBits(maskText) ?: -1L)
                starters.add(ShrimpleStarter(stroke, mask, current["definition"].orEmpty()))
            }
            "letters" -> {
                val avoidText = current["avoidMask"]
                val avoid = if (avoidText.isNullOrEmpty()) 0L else (stenoBits(avoidText) ?: 0L)
                letters.add(
                    ShrimpleLetter(
                        stroke = stroke,
                        avoid = avoid,
                        data = current["data"].orEmpty(),
                        order = current["order"]?.toIntOrNull() ?: 0,
                    ),
                )
            }
        }
        current = LinkedHashMap()
    }

    for (raw in text.lineSequence()) {
        val line = raw.substringBefore("#").trimEnd()
        val trimmed = line.trim()
        if (trimmed.isEmpty()) continue
        when {
            trimmed == "starters:" -> {
                flush()
                section = "starters"
            }
            trimmed == "letters:" -> {
                flush()
                section = "letters"
            }
            trimmed == "exits:" -> {
                flush()
                section = "exits"
            }
            trimmed.startsWith("maximumOutlineLength:") -> {
                maxOutline = yamlScalar(trimmed.substringAfter(":")).toIntOrNull() ?: 12
            }
            trimmed.startsWith("- ") -> {
                flush()
                val body = trimmed.substring(2).trim()
                val colon = body.indexOf(':')
                if (colon >= 0) current[body.substring(0, colon).trim()] = yamlScalar(body.substring(colon + 1))
            }
            trimmed.contains(':') && current.isNotEmpty() -> {
                val colon = trimmed.indexOf(':')
                current[trimmed.substring(0, colon).trim()] = yamlScalar(trimmed.substring(colon + 1))
            }
        }
    }
    flush()
    return ShrimpleConfig(maxOutline, starters, letters)
}

private fun yamlScalar(raw: String): String {
    val text = raw.trim()
    if (text.length >= 2 && text.first() in "\"'" && text.last() == text.first()) {
        return text.substring(1, text.length - 1)
    }
    return text
}

private val PREFIX_CHARS = charArrayOf('#', '^', '+')
private val STROKE_BODY = Regex("""([STKPWHR]*)(A?)(O?)(\*?)(E?)(U?)(-?)([FRPBLGTSDZ]*)""")

private const val BIT_NUM = 1L shl 0
private const val BIT_CARET = 1L shl 1
private const val BIT_PLUS = 1L shl 2
private const val BIT_A = 1L shl 12
private const val BIT_O = 1L shl 13
private const val BIT_STAR = 1L shl 14
private const val BIT_E = 1L shl 15
private const val BIT_U = 1L shl 16

private val LEFT_BITS = mapOf(
    'S' to (1L shl 3),
    'T' to (1L shl 4),
    'K' to (1L shl 5),
    'P' to (1L shl 6),
    'W' to (1L shl 7),
    'H' to (1L shl 8),
    'R' to (1L shl 9),
)
private val RIGHT_BITS = mapOf(
    'F' to (1L shl 17),
    'R' to (1L shl 18),
    'P' to (1L shl 19),
    'B' to (1L shl 20),
    'L' to (1L shl 21),
    'G' to (1L shl 22),
    'T' to (1L shl 23),
    'S' to (1L shl 24),
    'D' to (1L shl 25),
    'Z' to (1L shl 26),
)
