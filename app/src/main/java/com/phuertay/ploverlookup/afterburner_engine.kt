package com.phuertay.ploverlookup

class AfterburnerEngine(private val parents: ParentMaps) : Engine {
    override val longestKey = 2

    override fun lookup(strokes: List<String>): String? {
        if (strokes.isEmpty() || strokes.size > longestKey) return null
        val joined = strokes.joinToString("/")
        if (baseGet(joined) != null) return null
        if (strokes.size == 1 && baseGet(strokes[0]) != null) return null
        if (strokes.size == 1) {
            val d2l = digitsToLetters(strokes[0])
            if (d2l != strokes[0] && baseGet(d2l) != null && !hasNumberBar(strokes[0])) return null
            return rulesOne(strokes[0])
        }
        return tryWildcard(strokes)
    }

    private fun baseGet(stroke: String): String? {
        parents.get(stroke)?.let { return it }
        val alt = digitsToLetters(stroke)
        if (alt != stroke) parents.get(alt)?.let { return it }
        return null
    }

    private fun tryWildcard(outline: List<String>): String? {
        if (outline.size != 2) return null
        val glue = PAIR_SECONDS[outline[1]] ?: return null
        val ta = baseGet(outline[0]) ?: return null
        if (!plain(ta)) return null
        return ta + glue + ta
    }

    private fun rulesOne(stroke: String): String? {
        val parts = parseStroke(stroke) ?: return null
        if (!pinkyLegal(parts.right)) return null
        return tryRhAppend(stroke)
            ?: tryLhPrepend(stroke)
            ?: tryCaretWrOver(stroke)
            ?: tryCaretAs(stroke)
            ?: tryLapwingHash(stroke)
            ?: tryRePrefix(stroke)
            ?: tryDzIng(stroke)
    }

    private fun tryRhAppend(stroke: String): String? {
        val p = parseStroke(stroke) ?: return null
        tryTsPlural(stroke)?.let { return it }
        tryTdPast(stroke)?.let { return it }
        if ('Z' in p.right) {
            val zless = p.copy(right = p.right.replace("Z", ""))
            val zt = baseGet(joinStroke(zless))
            if (zt != null && wordish(zt)) return null
        }
        tryRhEnder(stroke, RH_PUNCT, starEnder = false)?.let { return it }
        if (p.star == "*") {
            tryRhEnder(stroke, RH_STAR_APPEND, starEnder = true)?.let { return it }
        }
        tryRhEnder(stroke, RH_APPEND, starEnder = false)?.let { return it }
        if (p.star != "*") {
            for ((parent, ov) in peelRight(stroke, "T")) {
                if (ov == 0 && p.right.length > 1) continue
                if (p.right.endsWith(listOf("ST", "RT", "PT", "BT", "LT", "GT", "TSDZ")) && ov == 0) continue
                val t = baseGet(parent) ?: continue
                if (plain(t)) return t + " it"
            }
        }
        return null
    }

    private fun tryTsPlural(stroke: String): String? {
        val p = parseStroke(stroke) ?: return null
        if (p.star.isNotEmpty() || !p.right.endsWith("S")) return null
        for ((parent, _) in peelRight(stroke, "S")) {
            val pp = parseStroke(parent) ?: continue
            if (!pp.right.endsWith("T")) continue
            if (pp.right.any { it in "SDZ" }) continue
            val t = baseGet(parent) ?: continue
            if (wordish(t)) return ortho(t, "s")
        }
        return null
    }

    private fun tryTdPast(stroke: String): String? {
        val p = parseStroke(stroke) ?: return null
        if (p.star.isNotEmpty() || !p.right.endsWith("D")) return null
        if ('Z' in p.right || 'S' in p.right) return null
        for ((parent, _) in peelRight(stroke, "D")) {
            val pp = parseStroke(parent) ?: continue
            if (!pp.right.endsWith("T")) continue
            if (pp.right.any { it in "SDZ" }) continue
            val t = baseGet(parent) ?: continue
            if (wordish(t)) return ortho(t, "ed")
        }
        return null
    }

    private fun tryRhEnder(stroke: String, table: List<Pair<String, String>>, starEnder: Boolean): String? {
        for ((cluster, glue) in table) {
            for ((parent, _) in peelRight(stroke, cluster)) {
                val t = rhParentHit(parent, cluster, starEnder) ?: continue
                return if (glue == "s,") ortho(t, "s") + "," else t + glue
            }
        }
        return null
    }

    private fun rhParentHit(parent: String, cluster: String, starEnder: Boolean): String? {
        if (starEnder) {
            val pp = parseStroke(parent)
            if (pp != null && cluster in setOf("T", "PL", "FPL", "FR", "BLS", "RBG")) {
                val t = baseGet(joinStroke(pp.copy(star = "")))
                if (t != null && plain(t)) return t
            }
        }
        val t = baseGet(parent)
        return if (t != null && plain(t)) t else null
    }

    private fun tryLhPrepend(stroke: String): String? {
        val p = parseStroke(stroke) ?: return null
        if (p.pre.isNotEmpty()) return null
        for ((prefix, glue) in LH_PREPEND) {
            for ((rest, _) in peelLeft(stroke, prefix)) {
                val t = baseGet(rest)
                if (t != null && plain(t)) return glue + t
                if (rest.startsWith("-")) {
                    val t2 = baseGet(rest.substring(1))
                    if (t2 != null && plain(t2)) return glue + t2
                }
            }
        }
        return null
    }

    private fun tryCaretWrOver(stroke: String): String? {
        if (!stroke.startsWith("^")) return null
        CARET_WR_FIXED[stroke]?.let { return it }
        val bare = stroke.substring(1)
        val pb = parseStroke(bare) ?: return null
        if (!pb.left.startsWith("W") || 'R' !in pb.left) return null
        for ((parent, _) in peelLeft(bare, "WR")) {
            val t = baseGet(parent) ?: continue
            if (plain(t)) return ortho("over", t.trimStart())
        }
        return null
    }

    private fun tryCaretAs(stroke: String): String? {
        if (!stroke.startsWith("^S")) return null
        val bare = stroke.substring(1)
        var t = baseGet(bare)
        var asAs = false
        if (t == null) {
            for ((parent, _) in peelRight(bare, "S")) {
                if (parent == bare) continue
                t = baseGet(parent)
                if (t != null) {
                    asAs = true
                    break
                }
            }
            if (t == null && bare.endsWith("S") && !bare.endsWith("TS") && !bare.endsWith("SZ") && !bare.endsWith("TSDZ")) {
                t = baseGet(bare.dropLast(1))
                asAs = t != null
            }
        }
        if (t == null || !plain(t)) return null
        for (lead in listOf("so ", "is ")) {
            if (t.startsWith(lead)) {
                val body = t.substring(lead.length)
                return if (asAs) "as $body as" else "as $body"
            }
        }
        return null
    }

    private fun tryLapwingHash(stroke: String): String? {
        if (stroke == "#" || stroke == "#*") return null
        val parent = stripNumberBar(stroke) ?: return null
        val t = baseGet(parent) ?: return null
        if (!plain(t) || " " in t) return null
        return capFirst(t)
    }

    private fun tryDzIng(stroke: String): String? {
        val p = parseStroke(stroke) ?: return null
        if (p.right.endsWith("TSDZ") || p.right.endsWith("SDZ")) return null
        for ((parent, _) in peelRight(stroke, "DZ")) {
            val t = baseGet(parent) ?: continue
            if (!plain(t)) continue
            return ortho(t, "ing")
        }
        return null
    }

    private fun tryRePrefix(stroke: String): String? {
        val p = parseStroke(stroke) ?: return null
        if (p.star != "*" || 'R' !in p.right) return null
        val bare = joinStroke(p.copy(star = ""))
        for ((parent, _) in peelRight(bare, "R")) {
            val t = baseGet(parent) ?: continue
            if (!plain(t) || t.startsWith("re")) continue
            return ortho("re", t)
        }
        return null
    }
}

private data class StrokeParts(
    val pre: String,
    val hash: String,
    val left: String,
    val a: String,
    val o: String,
    val star: String,
    val e: String,
    val u: String,
    val hyphen: String,
    val right: String,
)

private val STROKE_RE = Regex(
    """^(?<pre>[^+#STKPWHRAO*EU0-9-]*)(?<body>(?<hash>#)?(?<left>[STKPWHR0-9]*)(?<a>A?)(?<o>O?)(?<star>\*?)(?<e>E?)(?<u>U?)(?<hyphen>-?)(?<right>[FRPBLGTSDZ]*))$""",
)

private const val LEFT_ORDER = "STKPWHR"
private const val RIGHT_ORDER = "FRPBLGTSDZ"
private const val PINKY = "TSDZ"
private val PINKY_OK = setOf("", "T", "S", "D", "Z", "TS", "TD", "SZ", "DZ", "TSDZ")
private val DIGIT_TO_LETTER = "1234506789".zip("STPHAOFPLT").toMap()
private val LETTER_TO_DIGIT = "STPHAOFPLT".zip("1234506789").toMap()

private val CARET_WR_FIXED = mapOf(
    "^WR-F" to "overview",
    "^WR-L" to "overlay",
    "^WR*LG" to "overlook",
    "^WR-FRL" to "overwhelm",
)

private val RH_PUNCT = listOf(
    "RBGS" to ",",
    "RBGT" to ",",
    "RBGTS" to "s,",
    "FPLT" to "{.}",
)

private val RH_APPEND = listOf(
    "PBLGTS" to " something",
    "TSDZ" to " this",
    "LGTS" to " that",
    "RPG" to " these",
    "FBL" to " those",
    "BLS" to " their",
    "RBG" to " your",
    "FPL" to " them",
    "PL" to " me",
    "FR" to " me",
)

private val RH_STAR_APPEND = listOf(
    "BLS" to " they're",
    "RBG" to " your",
    "FPL" to " them",
    "PL" to " my",
    "FR" to " my",
    "T" to " the",
)

private val LH_PREPEND = listOf(
    "PWR" to "before ",
    "PWH" to "but ",
    "KPW" to "about ",
)

private val PAIR_SECONDS = mapOf(
    "STOZ" to " to ",
    "SP-Z" to " by ",
)

private val ORTHO_ING = listOf(
    Regex("""^(.+)ie$""") to "$1ying",
    Regex("""^(.+[bcdfghjklmnpqrstuvwxz])e$""") to "$1ing",
    Regex("""^(.*(?:[bcdfghjklmnprstvwxyz]|qu)[aeiou])([bcdfgklmnprtvz])$""") to "$1$2$2ing",
)

private val ORTHO_S = listOf(
    Regex("""^(.*(?:[sz]h?|x))$""") to "$1es",
    Regex("""^(.*(?:o[aou]|e[ae]|au|[ilnrt])ch)$""") to "$1es",
    Regex("""^(.+[bcdfghjklmnpqrstvwxz])y$""") to "$1ies",
)

private fun parseStroke(stroke: String): StrokeParts? {
    val match = STROKE_RE.matchEntire(stroke) ?: return null
    return StrokeParts(
        pre = match.groups["pre"]?.value.orEmpty(),
        hash = match.groups["hash"]?.value.orEmpty(),
        left = match.groups["left"]?.value.orEmpty(),
        a = match.groups["a"]?.value.orEmpty(),
        o = match.groups["o"]?.value.orEmpty(),
        star = match.groups["star"]?.value.orEmpty(),
        e = match.groups["e"]?.value.orEmpty(),
        u = match.groups["u"]?.value.orEmpty(),
        hyphen = match.groups["hyphen"]?.value.orEmpty(),
        right = match.groups["right"]?.value.orEmpty(),
    )
}

private fun joinStroke(parts: StrokeParts): String {
    val vowels = parts.a + parts.o + parts.star + parts.e + parts.u
    var body = parts.hash + parts.left + vowels
    if (parts.right.isNotEmpty()) {
        body += if (vowels.isEmpty() && parts.left.isNotEmpty()) "-" + parts.right else parts.right
    }
    return parts.pre + body
}

private fun keysTo(order: String, keys: Set<Char>): String {
    return buildString { for (ch in order) if (ch in keys) append(ch) }
}

private fun pinkyLegal(right: String): Boolean {
    return buildString { for (ch in PINKY) if (ch in right) append(ch) } in PINKY_OK
}

private fun peelBank(stroke: String, cluster: String, left: Boolean): List<Pair<String, Int>> {
    val p = parseStroke(stroke) ?: return emptyList()
    if (cluster.isEmpty()) return emptyList()
    val order = if (left) LEFT_ORDER else RIGHT_ORDER
    val raw = if (left) p.left else p.right
    val sk = raw.toSet()
    val ek = cluster.toSet()
    if (!ek.all { it in sk }) return emptyList()
    val forced = sk - ek
    val opt = order.filter { it in ek }.toList()
    val hits = ArrayList<Triple<String, Int, Int>>()
    for (size in 0..opt.size) {
        for (combo in combinations(opt, size)) {
            val bankKeys = keysTo(order, forced + combo.toSet())
            val parentParts = if (left) p.copy(left = bankKeys) else p.copy(right = bankKeys)
            val parent = joinStroke(parentParts)
            if (parent == stroke && size == 0) continue
            if (left && bankKeys.isEmpty() && parentParts.a.isEmpty() && parentParts.o.isEmpty() &&
                parentParts.e.isEmpty() && parentParts.u.isEmpty() && parentParts.right.isEmpty() &&
                parentParts.star.isEmpty()
            ) {
                continue
            }
            hits.add(Triple(parent, size, bankKeys.length))
        }
    }
    hits.sortWith(compareBy({ it.third }, { it.second }))
    val seen = HashSet<String>()
    val out = ArrayList<Pair<String, Int>>()
    for ((parent, ov, _) in hits) {
        if (seen.add(parent)) out.add(parent to ov)
    }
    return out
}

private fun peelRight(stroke: String, cluster: String) = peelBank(stroke, cluster, left = false)

private fun peelLeft(stroke: String, cluster: String) = peelBank(stroke, cluster, left = true)

private fun combinations(items: List<Char>, size: Int): List<List<Char>> {
    if (size == 0) return listOf(emptyList())
    if (size > items.size) return emptyList()
    val out = ArrayList<List<Char>>()
    fun rec(start: Int, acc: ArrayList<Char>) {
        if (acc.size == size) {
            out.add(acc.toList())
            return
        }
        for (index in start until items.size) {
            acc.add(items[index])
            rec(index + 1, acc)
            acc.removeAt(acc.lastIndex)
        }
    }
    rec(0, ArrayList())
    return out
}

private fun digitsToLetters(stroke: String): String {
    return buildString(stroke.length) {
        for (ch in stroke) append(DIGIT_TO_LETTER[ch] ?: ch)
    }
}

private fun lettersToDigits(stroke: String): String {
    return buildString(stroke.length) {
        for (ch in stroke) append(LETTER_TO_DIGIT[ch] ?: ch)
    }
}

private fun hasNumberBar(stroke: String): Boolean {
    if ('#' in stroke) return true
    if (stroke.none { it.isDigit() }) return false
    val parent = digitsToLetters(stroke)
    return parent != stroke && lettersToDigits(parent) == stroke
}

private fun stripNumberBar(stroke: String): String? {
    if (!hasNumberBar(stroke)) return null
    return if ('#' in stroke) stroke.replaceFirst("#", "").ifEmpty { null } else digitsToLetters(stroke).ifEmpty { null }
}

private fun capFirst(text: String): String? {
    if (text.isEmpty() || text.startsWith("{")) return null
    val index = text.indexOfFirst { it.isLetter() }
    if (index < 0) return null
    return text.substring(0, index) + text[index].uppercaseChar() + text.substring(index + 1)
}

private fun plain(text: String): Boolean = text.isNotEmpty() && !text.startsWith("{")

private fun wordish(text: String): Boolean {
    return plain(text) && ' ' !in text && text.last().isLetter()
}

private fun String.endsWith(options: List<String>): Boolean = options.any { endsWith(it) }

private fun ortho(stem: String, affix: String): String {
    if (stem.isEmpty() || affix.isEmpty() || ' ' in stem || ' ' in affix) return stem + affix
    val rules = when (affix) {
        "ing" -> ORTHO_ING
        "s" -> ORTHO_S
        else -> emptyList()
    }
    for ((pat, repl) in rules) {
        val match = pat.matchEntire(stem) ?: continue
        return match.destructured.let {
            repl.replace("$1", match.groupValues.getOrElse(1) { "" })
                .replace("$2", match.groupValues.getOrElse(2) { "" })
        }
    }
    return stem + affix
}
