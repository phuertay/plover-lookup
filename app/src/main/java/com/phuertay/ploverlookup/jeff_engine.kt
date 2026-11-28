package com.phuertay.ploverlookup

private val PARTS = Regex("""(S?T?K?P?W?H?R?)(A?O?)-?(\*?)(E?U?)(F?)(R?P?B?L?G?T?S?D?Z?)""")
private val HAVE_BEEN = Regex(""" have been\b""")
private val HAVE_WORD = Regex(""" have\b""")
private val POSSIBLE_REVERSE = Regex("""[a-zI ']+""")
private val HYPHEN_OMIT = Regex("""[AO*EU-]""")

class JeffEngine(tablesJson: String) : Engine {
    override val longestKey = 1
    private val tables = JsonVal.parse(tablesJson)
    private val starters = tables.get("starters")
    private val simpleStarters = tables.get("simple_starters")
    private val simplePronouns = tables.get("simple_pronouns")
    private val simpleStructures = tables.get("simple_structures")
    private val middles = tables.get("middles")
    private val structureExceptions = tables.get("structure_exceptions")
    private val structures = tables.get("structures")
    private val enders = tables.get("enders")
    private val nonPhrase = tables.get("non_phrase_strokes").asList()?.mapNotNull { it.asString() }?.toSet() ?: emptySet()
    private val middleClitic = stringMap(tables.get("middle_clitic"))
    private val endingClitic = stringMap(tables.get("ending_clitic"))
    private val veAfter = tables.get("ve_after").asList()?.mapNotNull { it.asString() }?.toSet() ?: emptySet()

    override fun lookup(strokes: List<String>): String? {
        if (strokes.size != 1) return null
        return try {
            lookupStroke(strokes[0])
        } catch (_: Miss) {
            null
        }
    }

    override fun reverse(text: String): List<String> {
        val stroke = lookup(listOf("SWR*EG"))
        if (stroke != null && text.trim() == stroke.trim()) return listOf("SWR*EG")
        if (!POSSIBLE_REVERSE.matches(text)) return emptyList()
        if (text.split(' ').size > 7) return emptyList()
        return emptyList()
    }

    private fun lookupStroke(stroke: String): String {
        if (stroke in nonPhrase) throw Miss()
        val parts = determineParts(stroke)
        val starterLookup = parts[0]
        val middleLookup = parts[1]
        val structureLookup = parts[2]
        val enderLookup = parts[3]
        val starter = starterLookup.asList()?.getOrNull(0)?.asString().orEmpty()
        var verbForm = starterLookup.asList()?.getOrNull(1)?.asString()
        val tense = enderLookup.asList()?.getOrNull(0)?.asString()
        val verb = enderLookup.asList()?.getOrNull(1) ?: JsonVal(null)
        val middleWordForm = lookupData(middleLookup, tense, verbForm)
        val middlePair = middleWordForm.asList() ?: throw Miss()
        var middleWord = middlePair.getOrNull(0)?.asString().orEmpty()
        val middleVerbForm = middlePair.getOrNull(1)?.asString()
        val structureTriple = lookupData(structureLookup, tense, verbForm)
        val structureList = structureTriple.asList() ?: throw Miss()
        val structureFormat = structureList.getOrNull(0) ?: JsonVal(null)
        val useMiddle = structureList.getOrNull(1)?.asBool() == true
        val structureVerbUpdate = structureList.getOrNull(2)?.asString()
        val originalVerbForm = verbForm
        if (useMiddle && !middleVerbForm.isNullOrEmpty()) verbForm = middleVerbForm
        var formatText = lookupData(structureFormat, tense, "$originalVerbForm-$verbForm").asString()
            ?: throw Miss()
        if (starter == "this") formatText = thisIsnt(formatText)
        if (starter.isNotEmpty() && middleWord in middleClitic) {
            val glued = middleClitic.getValue(middleWord)
            if (!(glued.startsWith("'") && !formatText.startsWith("!*"))) {
                middleWord = glued
            }
        }
        if (formatText.startsWith("!*") && middleWord in veAfter) {
            formatText = contractModalHave(formatText)
        }
        val middlePhrase = replaceFirstLiteral(formatText, "*", middleWord).replace("!", starter)
        if (!structureVerbUpdate.isNullOrEmpty()) verbForm = structureVerbUpdate
        var ending = lookupData(verb, verbForm).asString() ?: throw Miss()
        if (starter.isNotEmpty() && formatText in setOf("!", "* !") && ending in endingClitic) {
            ending = endingClitic.getValue(ending)
        } else if (starter.isNotEmpty() && formatText == "!*" && ending == " have" && middleWord in veAfter) {
            ending = "'ve"
        }
        return middlePhrase + ending
    }

    private fun determineParts(stroke: String): List<JsonVal> {
        val match = PARTS.matchEntire(stroke) ?: throw Miss()
        val starterKey = match.groupValues[1]
        val v1 = match.groupValues[2]
        val star = match.groupValues[3]
        val v2 = match.groupValues[4]
        val f = match.groupValues[5]
        val enderKey = match.groupValues[6]
        if (!enders.has(enderKey)) throw Miss()
        val enderLookup = enders.get(enderKey)
        val simpleStarter = simpleStarters.get(starterKey + v1)
        val simplePronoun = simplePronouns.get(star + v2)
        if (!simpleStarter.isNull && !simplePronoun.isNull) {
            return listOf(simplePronoun, simpleStarter, simpleStructures.get(f), enderLookup)
        }
        if (!starters.has(starterKey)) throw Miss()
        val starterLookup = starters.get(starterKey)
        val validEnders = starterLookup.asList()?.getOrNull(2)
        if (validEnders != null && !validEnders.isNull) {
            val allowed = validEnders.asMap()
            if (allowed != null && enderKey !in allowed) throw Miss()
        }
        val middleLookup = middles.get(v1 + star)
        var structureLookup = structureExceptions.get(starterKey + v1 + star + v2 + f)
        if (structureLookup.isNull) structureLookup = structureExceptions.get(v1 + star + v2 + f)
        if (structureLookup.isNull) structureLookup = structures.get(star + v2 + f)
        return listOf(starterLookup, middleLookup, structureLookup, enderLookup)
    }

    private fun lookupData(data: JsonVal, vararg keys: String?): JsonVal {
        var current = data
        for (key in keys) current = lookupOne(current, key)
        return current
    }

    private fun lookupOne(data: JsonVal, key: String?): JsonVal {
        val map = data.asMap() ?: return data
        var currentKey = key
        if (currentKey != null && data.has(currentKey)) return data.get(currentKey)
        if (currentKey != null && "-" in currentKey) {
            currentKey = currentKey.split("-").getOrNull(1)
            if (currentKey != null && data.has(currentKey)) return data.get(currentKey)
        }
        if (currentKey != null && currentKey.startsWith("b") && data.has(currentKey.substring(1))) {
            return data.get(currentKey.substring(1))
        }
        if (data.has("")) return data.get("")
        return JsonVal(null)
    }

    private class Miss : Exception()
}

private fun replaceFirstLiteral(hay: String, needle: String, put: String): String {
    val index = hay.indexOf(needle)
    if (index < 0) return hay
    return hay.substring(0, index) + put + hay.substring(index + needle.length)
}

private fun thisIsnt(fmt: String): String = if (fmt == "!'s not") "! isn't" else fmt

private fun contractModalHave(fmt: String): String {
    return HAVE_WORD.replace(HAVE_BEEN.replace(fmt, "'ve been"), "'ve")
}

private fun stringMap(value: JsonVal): Map<String, String> {
    val map = value.asMap() ?: return emptyMap()
    return map.mapNotNull { (key, item) -> item.asString()?.let { key to it } }.toMap()
}
