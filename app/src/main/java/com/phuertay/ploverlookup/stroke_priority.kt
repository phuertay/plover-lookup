package com.phuertay.ploverlookup

import java.util.Locale

/**
 * One outline has one translation. Dictionaries are checked in list order
 * (top wins). Inside one file, the earlier entry wins. A winning
 * `{plover:deleted}` removes the stroke.
 */
internal data class StrokeCandidate(
    val id: Long,
    val outlineKey: String,
    val translation: String,
    val builtIn: Boolean,
    val dictionaryId: Long,
    val stackIndex: Int = if (builtIn) Int.MAX_VALUE else dictionaryId.toInt(),
)

internal fun isDeletedStroke(translation: String): Boolean {
    return translation.lowercase(Locale.US) == "{plover:deleted}"
}

internal fun winningEntryIds(entries: List<StrokeCandidate>): Set<Long> {
    val best = HashMap<String, StrokeCandidate>()
    for (entry in entries) {
        val current = best[entry.outlineKey]
        if (current == null || strokeComesFirst(entry, current)) {
            best[entry.outlineKey] = entry
        }
    }
    val winners = HashSet<Long>()
    for (entry in best.values) {
        if (!isDeletedStroke(entry.translation)) winners.add(entry.id)
    }
    return winners
}

internal fun unseenStrokes(
    entries: List<DictionaryEntryDraft>,
    seenOutlineKeys: MutableSet<String>,
): List<DictionaryEntryDraft> {
    if (entries.isEmpty()) return emptyList()
    val kept = ArrayList<DictionaryEntryDraft>(entries.size)
    for (entry in entries) {
        if (seenOutlineKeys.add(normalizeOutline(entry.outline))) {
            kept.add(entry)
        }
    }
    return kept
}

private fun strokeComesFirst(left: StrokeCandidate, right: StrokeCandidate): Boolean {
    if (left.stackIndex != right.stackIndex) return left.stackIndex < right.stackIndex
    return left.id < right.id
}
