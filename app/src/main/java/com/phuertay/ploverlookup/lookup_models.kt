package com.phuertay.ploverlookup

import androidx.room.ColumnInfo

const val LOOKUP_ROW_LIMIT = 500

data class StrokeText(
    @ColumnInfo(name = "outline") val outline: String,
    @ColumnInfo(name = "translation") val translation: String,
)

data class StrokeHit(
    @ColumnInfo(name = "outline") val outline: String,
    @ColumnInfo(name = "translation") val translation: String,
    @ColumnInfo(name = "dictionary_name") val dictionaryName: String,
)

data class TranslationRow(
    @ColumnInfo(name = "outline") val outline: String,
    @ColumnInfo(name = "translation") val translation: String,
    @ColumnInfo(name = "stroke_count") val strokeCount: Int,
    @ColumnInfo(name = "dictionary_name") val dictionaryName: String,
    val stackIndex: Int = 0,
)

data class RankedEntry(
    @ColumnInfo(name = "id") val id: Long,
    @ColumnInfo(name = "outline") val outline: String,
    @ColumnInfo(name = "outline_key") val outlineKey: String,
    @ColumnInfo(name = "translation") val translation: String,
    @ColumnInfo(name = "stroke_count") val strokeCount: Int,
    @ColumnInfo(name = "dictionary_name") val dictionaryName: String,
    @ColumnInfo(name = "built_in") val builtIn: Boolean,
    @ColumnInfo(name = "dictionary_id") val dictionaryId: Long,
)

data class OutlineRow(
    val outline: String,
    val strokeCount: Int,
    val extraStrokes: Int,
)

data class TranslationGroup(
    val translation: String,
    val dictionaryName: String,
    val outlines: List<OutlineRow>,
)

data class OutlineLine(
    val outline: String,
    val dictionaryName: String,
)

data class TranslationLines(
    val translation: String,
    val outlines: List<OutlineLine>,
)

data class LookupResults(
    val strokeHits: List<StrokeHit>,
    val translations: List<TranslationGroup>,
    val truncated: Boolean,
) {
    companion object {
        val empty = LookupResults(emptyList(), emptyList(), false)
    }
}

/**
 * The typed word comes first, then the same word in another case.
 * A capitalized query then lists capitalized phrases before lowercase ones,
 * so `The` finds `The Hobbit` before `them`.
 */
internal fun translationRank(translation: String, rawQuery: String): Int {
    val query = rawQuery.trim()
    if (query.isEmpty()) return 1
    val text = translation.trim()
    if (text == query) return 0
    if (text.equals(query, ignoreCase = true)) return 1
    if (query[0].isUpperCase()) {
        return if (text.isNotEmpty() && text[0].isUpperCase()) 2 else 3
    }
    return 2
}

fun translationLines(groups: List<TranslationGroup>): List<TranslationLines> {
    val grouped = LinkedHashMap<String, MutableList<OutlineLine>>()
    for (group in groups) {
        val outlines = grouped.getOrPut(group.translation) { mutableListOf() }
        for (row in group.outlines) {
            outlines.add(OutlineLine(row.outline, group.dictionaryName))
        }
    }
    return grouped.map { (translation, outlines) ->
        TranslationLines(translation, outlines)
    }
}

fun groupTranslations(rows: List<TranslationRow>, rawQuery: String = ""): List<TranslationGroup> {
    val sorted = rows.sortedWith(
        compareBy(
            { translationRank(it.translation, rawQuery) },
            { it.strokeCount },
            { it.stackIndex },
            { it.translation.lowercase() },
            { it.translation },
            { it.outline },
        ),
    )
    val grouped = LinkedHashMap<Pair<String, String>, MutableList<TranslationRow>>()
    for (row in sorted) {
        grouped.getOrPut(row.translation to row.dictionaryName) { mutableListOf() }.add(row)
    }
    return grouped.map { (key, items) ->
        val distinct = items.distinctBy { it.outline }
        val shortest = distinct.minOf { it.strokeCount }
        TranslationGroup(
            translation = key.first,
            dictionaryName = key.second,
            outlines = distinct.map { row ->
                OutlineRow(
                    outline = row.outline,
                    strokeCount = row.strokeCount,
                    extraStrokes = row.strokeCount - shortest,
                )
            },
        )
    }
}
