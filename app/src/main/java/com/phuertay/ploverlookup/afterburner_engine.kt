package com.phuertay.ploverlookup

class AfterburnerEngine(tablesJson: String, private val parents: ParentMaps) : Engine {
    private val cfg = AfterburnerTables.parse(tablesJson)
    override val longestKey = cfg.longestKey

    override fun lookup(strokes: List<String>): String? {
        if (strokes.isEmpty() || strokes.size > longestKey) return null
        val joined = strokes.joinToString("/")
        if (baseGet(joined) != null) return null
        if (strokes.size == 1 && baseGet(strokes[0]) != null) return null
        if (strokes.size == 1) {
            val d2l = digitsToLetters(strokes[0], cfg)
            if (d2l != strokes[0] && baseGet(d2l) != null && !hasNumberBar(strokes[0], cfg)) return null
            return rulesOne(strokes[0])
        }
        return tryWildcard(strokes)
    }

    private fun baseGet(stroke: String): String? {
        parents.get(stroke)?.let { return it }
        val alt = digitsToLetters(stroke, cfg)
        if (alt != stroke) parents.get(alt)?.let { return it }
        return null
    }

    private fun tryWildcard(outline: List<String>): String? {
        if (outline.size != 2) return null
        val glue = cfg.pairSeconds[outline[1]] ?: return null
        val ta = baseGet(outline[0]) ?: return null
        if (!plain(ta)) return null
        return ta + glue + ta
    }

    private fun rulesOne(stroke: String): String? {
        val parts = parseStroke(stroke, cfg) ?: return null
        if (!pinkyLegal(parts.right, cfg)) return null
        for (name in cfg.pipeline) {
            val got = when (name) {
                "rh_append" -> tryRhAppend(stroke)
                "lh_prepend" -> tryLhPrepend(stroke)
                "caret_wr_over" -> tryCaretWrOver(stroke)
                "caret_as" -> tryCaretAs(stroke)
                "lapwing_hash" -> tryLapwingHash(stroke)
                "re_prefix" -> tryRePrefix(stroke)
                "dz_ing" -> tryDzIng(stroke)
                else -> null
            }
            if (got != null) return got
        }
        return null
    }

    private fun tryRhAppend(stroke: String): String? {
        val p = parseStroke(stroke, cfg) ?: return null
        tryTsPlural(stroke)?.let { return it }
        tryTdPast(stroke)?.let { return it }
        if ('Z' in p.right) {
            val zless = p.copy(right = p.right.replace("Z", ""))
            val zt = baseGet(joinStroke(zless))
            if (zt != null && wordish(zt)) return null
        }
        tryRhEnder(stroke, cfg.rhPunct, starEnder = false)?.let { return it }
        if (p.star == "*") {
            tryRhEnder(stroke, cfg.rhStarAppend, starEnder = true)?.let { return it }
        }
        tryRhEnder(stroke, cfg.rhAppend, starEnder = false)?.let { return it }
        if (p.star != "*") {
            for ((parent, ov) in peelRight(stroke, "T", cfg)) {
                if (ov == 0 && p.right.length > 1) continue
                if (p.right.endsWith(cfg.itSkipRight) && ov == 0) continue
                val t = baseGet(parent) ?: continue
                if (plain(t)) return t + " it"
            }
        }
        return null
    }

    private fun tryTsPlural(stroke: String): String? {
        val p = parseStroke(stroke, cfg) ?: return null
        if (p.star.isNotEmpty() || !p.right.endsWith("S")) return null
        for ((parent, _) in peelRight(stroke, "S", cfg)) {
            val pp = parseStroke(parent, cfg) ?: continue
            if (!pp.right.endsWith("T")) continue
            if (pp.right.any { it in "SDZ" }) continue
            val t = baseGet(parent) ?: continue
            if (wordish(t)) return ortho(t, "s", cfg)
        }
        return null
    }

    private fun tryTdPast(stroke: String): String? {
        val p = parseStroke(stroke, cfg) ?: return null
        if (p.star.isNotEmpty() || !p.right.endsWith("D")) return null
        if ('Z' in p.right || 'S' in p.right) return null
        for ((parent, _) in peelRight(stroke, "D", cfg)) {
            val pp = parseStroke(parent, cfg) ?: continue
            if (!pp.right.endsWith("T")) continue
            if (pp.right.any { it in "SDZ" }) continue
            val t = baseGet(parent) ?: continue
            if (wordish(t)) return ortho(t, "ed", cfg)
        }
        return null
    }

    private fun tryRhEnder(stroke: String, table: List<Pair<String, String>>, starEnder: Boolean): String? {
        for ((cluster, glue) in table) {
            for ((parent, _) in peelRight(stroke, cluster, cfg)) {
                val t = rhParentHit(parent, cluster, starEnder) ?: continue
                return if (glue == "s,") ortho(t, "s", cfg) + "," else t + glue
            }
        }
        return null
    }

    private fun rhParentHit(parent: String, cluster: String, starEnder: Boolean): String? {
        if (starEnder) {
            val pp = parseStroke(parent, cfg)
            if (pp != null && cluster in cfg.starEnderClusters) {
                val t = baseGet(joinStroke(pp.copy(star = "")))
                if (t != null && plain(t)) return t
            }
        }
        val t = baseGet(parent)
        return if (t != null && plain(t)) t else null
    }

    private fun tryLhPrepend(stroke: String): String? {
        val p = parseStroke(stroke, cfg) ?: return null
        if (p.pre.isNotEmpty()) return null
        for ((prefix, glue) in cfg.lhPrepend) {
            for ((rest, _) in peelLeft(stroke, prefix, cfg)) {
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
        cfg.caretWrFixed[stroke]?.let { return it }
        val bare = stroke.substring(1)
        val pb = parseStroke(bare, cfg) ?: return null
        if (!pb.left.startsWith("W") || 'R' !in pb.left) return null
        for ((parent, _) in peelLeft(bare, "WR", cfg)) {
            val t = baseGet(parent) ?: continue
            if (plain(t)) return ortho("over", t.trimStart(), cfg)
        }
        return null
    }

    private fun tryCaretAs(stroke: String): String? {
        if (!stroke.startsWith("^S")) return null
        val bare = stroke.substring(1)
        var t = baseGet(bare)
        var asAs = false
        if (t == null) {
            for ((parent, _) in peelRight(bare, "S", cfg)) {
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
        val parent = stripNumberBar(stroke, cfg) ?: return null
        val t = baseGet(parent) ?: return null
        if (!plain(t) || " " in t) return null
        return capFirst(t)
    }

    private fun tryDzIng(stroke: String): String? {
        val p = parseStroke(stroke, cfg) ?: return null
        if (cfg.dzSkipRight.any { p.right.endsWith(it) }) return null
        for ((parent, _) in peelRight(stroke, "DZ", cfg)) {
            val t = baseGet(parent) ?: continue
            if (!plain(t)) continue
            return ortho(t, "ing", cfg)
        }
        return null
    }

    private fun tryRePrefix(stroke: String): String? {
        val p = parseStroke(stroke, cfg) ?: return null
        if (p.star != "*" || 'R' !in p.right) return null
        val bare = joinStroke(p.copy(star = ""))
        for ((parent, _) in peelRight(bare, "R", cfg)) {
            val t = baseGet(parent) ?: continue
            if (!plain(t) || t.startsWith("re")) continue
            return ortho("re", t, cfg)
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

private class AfterburnerTables(
    val longestKey: Int,
    val leftOrder: String,
    val rightOrder: String,
    val pinky: String,
    val pinkyOk: Set<String>,
    val digits: String,
    val digitLetters: String,
    val strokeRe: Regex,
    val caretWrFixed: Map<String, String>,
    val rhPunct: List<Pair<String, String>>,
    val rhAppend: List<Pair<String, String>>,
    val rhStarAppend: List<Pair<String, String>>,
    val lhPrepend: List<Pair<String, String>>,
    val pairSeconds: Map<String, String>,
    val ortho: Map<String, List<Pair<Regex, String>>>,
    val pipeline: List<String>,
    val starEnderClusters: Set<String>,
    val itSkipRight: List<String>,
    val dzSkipRight: List<String>,
) {
    companion object {
        fun parse(text: String): AfterburnerTables {
            val root = JsonVal.parse(text)
            return AfterburnerTables(
                longestKey = root.get("longest_key").asInt() ?: 2,
                leftOrder = root.get("left_order").asString() ?: "STKPWHR",
                rightOrder = root.get("right_order").asString() ?: "FRPBLGTSDZ",
                pinky = root.get("pinky").asString() ?: "TSDZ",
                pinkyOk = root.get("pinky_ok").asList()?.mapNotNull { it.asString() }?.toSet() ?: emptySet(),
                digits = root.get("digits").asString() ?: "1234506789",
                digitLetters = root.get("digit_letters").asString() ?: "STPHAOFPLT",
                strokeRe = Regex(root.get("stroke").asString() ?: throw IllegalArgumentException("afterburner stroke")),
                caretWrFixed = stringTable(root.get("caret_wr_fixed")),
                rhPunct = pairList(root.get("rh_punct")),
                rhAppend = pairList(root.get("rh_append")),
                rhStarAppend = pairList(root.get("rh_star_append")),
                lhPrepend = pairList(root.get("lh_prepend")),
                pairSeconds = stringTable(root.get("pair_seconds")),
                ortho = orthoTable(root.get("ortho")),
                pipeline = root.get("pipeline").asList()?.mapNotNull { it.asString() } ?: emptyList(),
                starEnderClusters = root.get("star_ender_clusters").asList()?.mapNotNull { it.asString() }?.toSet() ?: emptySet(),
                itSkipRight = root.get("it_skip_right").asList()?.mapNotNull { it.asString() } ?: emptyList(),
                dzSkipRight = root.get("dz_skip_right").asList()?.mapNotNull { it.asString() } ?: emptyList(),
            )
        }
    }
}

private fun stringTable(value: JsonVal): Map<String, String> {
    val map = value.asMap() ?: return emptyMap()
    return map.mapNotNull { (key, item) -> item.asString()?.let { key to it } }.toMap()
}

private fun pairList(value: JsonVal): List<Pair<String, String>> {
    return value.asList()?.mapNotNull { row ->
        val list = row.asList() ?: return@mapNotNull null
        val left = list.getOrNull(0)?.asString() ?: return@mapNotNull null
        val right = list.getOrNull(1)?.asString() ?: return@mapNotNull null
        left to right
    } ?: emptyList()
}

private fun orthoTable(value: JsonVal): Map<String, List<Pair<Regex, String>>> {
    val map = value.asMap() ?: return emptyMap()
    return map.mapValues { (_, rules) ->
        rules.asList()?.mapNotNull { row ->
            val list = row.asList() ?: return@mapNotNull null
            val pattern = list.getOrNull(0)?.asString() ?: return@mapNotNull null
            val repl = list.getOrNull(1)?.asString() ?: return@mapNotNull null
            Regex(pattern) to repl
        } ?: emptyList()
    }
}

private fun parseStroke(stroke: String, cfg: AfterburnerTables): StrokeParts? {
    val match = cfg.strokeRe.matchEntire(stroke) ?: return null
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

private fun pinkyLegal(right: String, cfg: AfterburnerTables): Boolean {
    return buildString { for (ch in cfg.pinky) if (ch in right) append(ch) } in cfg.pinkyOk
}

private fun peelBank(stroke: String, cluster: String, left: Boolean, cfg: AfterburnerTables): List<Pair<String, Int>> {
    val p = parseStroke(stroke, cfg) ?: return emptyList()
    if (cluster.isEmpty()) return emptyList()
    val order = if (left) cfg.leftOrder else cfg.rightOrder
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

private fun peelRight(stroke: String, cluster: String, cfg: AfterburnerTables) =
    peelBank(stroke, cluster, left = false, cfg)

private fun peelLeft(stroke: String, cluster: String, cfg: AfterburnerTables) =
    peelBank(stroke, cluster, left = true, cfg)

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

private fun digitsToLetters(stroke: String, cfg: AfterburnerTables): String {
    return remap(stroke, cfg.digits, cfg.digitLetters)
}

private fun lettersToDigits(stroke: String, cfg: AfterburnerTables): String {
    return remap(stroke, cfg.digitLetters, cfg.digits)
}

private fun remap(stroke: String, from: String, to: String): String {
    return buildString(stroke.length) {
        for (ch in stroke) {
            val index = from.indexOf(ch)
            append(if (index >= 0) to[index] else ch)
        }
    }
}

private fun hasNumberBar(stroke: String, cfg: AfterburnerTables): Boolean {
    if ('#' in stroke) return true
    if (stroke.none { it.isDigit() }) return false
    val parent = digitsToLetters(stroke, cfg)
    return parent != stroke && lettersToDigits(parent, cfg) == stroke
}

private fun stripNumberBar(stroke: String, cfg: AfterburnerTables): String? {
    if (!hasNumberBar(stroke, cfg)) return null
    return if ('#' in stroke) stroke.replaceFirst("#", "").ifEmpty { null } else digitsToLetters(stroke, cfg).ifEmpty { null }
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

private fun ortho(stem: String, affix: String, cfg: AfterburnerTables): String {
    if (stem.isEmpty() || affix.isEmpty() || ' ' in stem || ' ' in affix) return stem + affix
    val rules = cfg.ortho[affix].orEmpty()
    for ((pat, repl) in rules) {
        val match = pat.matchEntire(stem) ?: continue
        var out = repl
        for (index in match.groupValues.size - 1 downTo 1) {
            val piece = match.groupValues[index]
            out = out.replace("$" + index, piece).replace("\\" + index, piece)
        }
        return out
    }
    return stem + affix
}
