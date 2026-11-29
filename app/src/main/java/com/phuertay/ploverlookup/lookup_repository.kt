package com.phuertay.ploverlookup

import android.content.Context
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

private const val OUTLINE_KEY_CHUNK = 500
private const val LAPWING_DICTIONARY = "Lapwing"

class LookupRepository(
    private val context: Context,
    private val database: LookupDatabase,
) {
    private val dao = database.lookupDao()
    private val engineLock = Any()
    private var engineCache: Map<Long, Engine>? = null

    fun warmEngines() {
        loadedEngines()
    }

    fun dictionaries(): List<Dictionary> = dao.dictionaries()

    fun ensureLapwing() {
        // Older builds shipped a sample or the Plover dictionary. Lapwing is the base now.
        dao.deleteBuiltIn("Sample")
        dao.deleteBuiltIn("Plover")
        if (dao.dictionaries().any { it.builtIn && it.name == LAPWING_DICTIONARY }) return
        // The source file is gzipped. Android unpacks a .gz asset and drops the suffix,
        // so the packaged name is lapwing.json and the bytes are plain JSON.
        context.assets.open("lapwing.json").use { input ->
            importStream(LAPWING_DICTIONARY, input, builtIn = true) {}
        }
    }

    fun setEnabled(id: Long, enabled: Boolean) {
        dao.setEnabled(id, enabled)
        engineCache = null
    }

    fun reorder(ids: List<Long>) {
        database.runInTransaction {
            ids.forEachIndexed { index, id -> dao.setSortOrder(id, index) }
        }
        engineCache = null
    }

    fun deleteImported(id: Long) {
        val dict = dao.dictionary(id) ?: return
        val bundleId = dict.bundleId
        if (bundleId != null) {
            dao.deleteBundle(bundleId)
            File(context.filesDir, "bundles/$bundleId").deleteRecursively()
        } else {
            dao.deleteImported(id)
        }
        engineCache = null
        if (dao.dictionaries().none { it.bundleId != null }) {
            val lapwing = dao.dictionaries().find { it.builtIn && it.name == LAPWING_DICTIONARY }
            if (lapwing != null) dao.setEnabled(lapwing.id, true)
        }
    }

    fun search(rawQuery: String): LookupResults {
        val match = translationMatch(rawQuery) ?: return LookupResults.empty
        val exactRaw = ArrayList<RankedEntry>()
        var truncated = collect(dao.byExactTranslation(match.rawTrimmed), exactRaw)
        truncated = collect(dao.byTranslationKey(match.variants), exactRaw) || truncated
        truncated = collect(dao.byTranslationTrim(match.variants), exactRaw) || truncated
        val prefixRaw = ArrayList<RankedEntry>()
        val prefixEnd = match.prefixEnd
        if (prefixEnd != null) {
            truncated = collect(dao.byTranslationKeyPrefix(match.normalized, prefixEnd), prefixRaw) || truncated
            truncated = collect(dao.byTranslationTrimPrefix(match.normalized, prefixEnd), prefixRaw) || truncated
        }
        val candidateKeys = ArrayList<String>(1 + exactRaw.size + prefixRaw.size)
        candidateKeys.add(match.outlineKey)
        for (row in exactRaw) candidateKeys.add(row.outlineKey)
        for (row in prefixRaw) candidateKeys.add(row.outlineKey)
        val stackIndex = dao.dictionaries().withIndex().associate { it.value.id to it.index }
        val competitors = entriesForKeys(candidateKeys)
        val winners = winningEntryIds(competitors.map { it.toCandidate(stackIndex) })
        val exact = LinkedHashMap<String, TranslationRow>()
        absorb(keepWinners(exactRaw, winners).map { it.toTranslationRow(stackIndex) }, exact)
        val prefix = LinkedHashMap<String, TranslationRow>()
        absorb(
            keepWinners(prefixRaw, winners)
                .filter { translationStartsWithQuery(it.translation, match.rawTrimmed) }
                .map { it.toTranslationRow(stackIndex) },
            prefix,
        )
        absorb(engineTranslationRows(match, stackIndex), exact)
        val prefixOnly = prefix.filterKeys { it !in exact }
        val combined = ArrayList<TranslationRow>(exact.size + prefixOnly.size)
        combined.addAll(exact.values)
        combined.addAll(prefixOnly.values)
        val chosen = if (combined.size <= LOOKUP_ROW_LIMIT) {
            combined
        } else {
            truncated = true
            val exactRows = exact.values.toList()
            if (exactRows.size >= LOOKUP_ROW_LIMIT) {
                exactRows.take(LOOKUP_ROW_LIMIT)
            } else {
                exactRows + prefixOnly.values.take(LOOKUP_ROW_LIMIT - exactRows.size)
            }
        }
        return LookupResults(
            strokeHits = strokeHits(match.outlineKey),
            translations = groupTranslations(chosen, match.rawTrimmed),
            truncated = truncated,
        )
    }

    /**
     * Zip bundle, a Plover JSON map, or a lone `.py` dictionary.
     * `stack.toml` / `stack.json` / `maps.json` alone are indexes — import the zip.
     */
    fun importFile(
        fileName: String,
        input: InputStream,
        builtIn: Boolean,
        onProgress: (Int) -> Unit,
    ): Int {
        val lower = fileName.lowercase()
        if (lower.endsWith("maps.json") || lower.endsWith("stack.json") || lower.endsWith("stack.toml")) {
            throw PloverJsonException("Import lookup-bundle.zip, not the index file")
        }
        val buffered = BufferedInputStream(input)
        buffered.mark(8)
        val header = ByteArray(4)
        val read = buffered.read(header)
        buffered.reset()
        if (read >= 2 && isZipBytes(header)) {
            return importBundle(buffered, onProgress)
        }
        if (lower.endsWith(".py")) {
            return importPythonFile(fileName, buffered, onProgress)
        }
        val label = fileName.removeSuffix(".json").removeSuffix(".JSON").ifBlank { "Dictionary" }
        return importStream(label, buffered, builtIn, onProgress)
    }

    /**
     * Parses [input] as a stream and inserts batches inside one database transaction.
     * [onProgress] receives the number of strokes stored so far. A repeated stroke is
     * not stored again.
     */
    fun importStream(
        name: String,
        input: InputStream,
        builtIn: Boolean,
        onProgress: (Int) -> Unit,
    ): Int {
        var imported = 0
        database.runInTransaction {
            val dictionaryId = dao.insertDictionary(
                Dictionary(
                    name = name.ifBlank { "Dictionary" },
                    builtIn = builtIn,
                    enabled = true,
                    entryCount = 0,
                    createdAt = System.currentTimeMillis(),
                    bundleId = null,
                    sortOrder = insertPosition(builtIn),
                ),
            )
            val sink = object : EntryBatchSink {
                private var count = 0
                private val seenOutlineKeys = HashSet<String>()

                override fun begin() {}

                override fun insert(entries: List<DictionaryEntryDraft>) {
                    val fresh = unseenStrokes(entries, seenOutlineKeys)
                    if (fresh.isNotEmpty()) {
                        dao.insertEntries(fresh.map { it.toEntry(dictionaryId) })
                        count += fresh.size
                    }
                    onProgress(count)
                }

                override fun commit() {
                    dao.setEntryCount(dictionaryId, count)
                    imported = count
                }

                override fun rollback() {}
            }
            DictionaryImporter().import(input, sink)
        }
        return imported
    }

    private fun importBundle(input: InputStream, onProgress: (Int) -> Unit): Int {
        val bundleId = System.currentTimeMillis().toString()
        val dir = File(context.filesDir, "bundles/$bundleId")
        dir.mkdirs()
        try {
            val zipNames = unzipTo(input, dir)
            return importOpenedBundle(dir, bundleId, zipNames, onProgress)
        } catch (error: Exception) {
            dir.deleteRecursively()
            throw error
        }
    }

    private fun insertBundleLayer(
        layer: BundleLayer,
        dir: File,
        bundleId: String,
        sortOrder: Int,
        onProgress: (Int) -> Unit,
    ): Int {
        if (layer.python) {
            val pyName = pythonFileName(layer.file)
            val pyPath = bundleFile(dir, pyName)
            dao.insertDictionary(
                Dictionary(
                    name = layer.name,
                    builtIn = false,
                    enabled = true,
                    entryCount = 0,
                    createdAt = System.currentTimeMillis(),
                    engineKind = pyName,
                    engineDir = pyPath.parentFile?.absolutePath ?: dir.absolutePath,
                    bundleId = bundleId,
                    sortOrder = sortOrder,
                ),
            )
            return 0
        }
        val path = bundleFile(dir, layer.file)
        var count = 0
        val dictionaryId = dao.insertDictionary(
            Dictionary(
                name = layer.name,
                builtIn = false,
                enabled = true,
                entryCount = 0,
                createdAt = System.currentTimeMillis(),
                bundleId = bundleId,
                sortOrder = sortOrder,
            ),
        )
        val sink = object : EntryBatchSink {
            private val seenOutlineKeys = HashSet<String>()
            override fun begin() {}
            override fun insert(entries: List<DictionaryEntryDraft>) {
                val fresh = unseenStrokes(entries, seenOutlineKeys)
                if (fresh.isNotEmpty()) {
                    dao.insertEntries(fresh.map { it.toEntry(dictionaryId) })
                    count += fresh.size
                }
                onProgress(count)
            }
            override fun commit() {
                dao.setEntryCount(dictionaryId, count)
            }
            override fun rollback() {}
        }
        path.inputStream().use { DictionaryImporter().import(it, sink) }
        return count
    }

    private fun strokeHits(outlineKey: String): List<StrokeHit> {
        val hit = hitOnStack(
            outlineKey,
            dao.dictionaries(),
            dao.byOutlineKeys(listOf(outlineKey)).associateBy { it.dictionaryId },
            loadedEngines(),
        ) ?: return emptyList()
        return listOf(hit)
    }

    private fun engineTranslationRows(
        match: TranslationMatch,
        stackIndex: Map<Long, Int>,
    ): List<TranslationRow> {
        val rows = ArrayList<TranslationRow>()
        val engines = loadedEngines()
        for (dict in dao.dictionaries()) {
            if (!dict.enabled) continue
            val engine = engines[dict.id] ?: continue
            val outlines = LinkedHashSet<String>()
            outlines.addAll(engine.reverse(match.rawTrimmed))
            if (match.normalized != match.rawTrimmed) outlines.addAll(engine.reverse(match.normalized))
            for (outline in outlines) {
                val winner = strokeHits(normalizeOutline(outline))
                if (winner.none { it.dictionaryName == dict.name }) continue
                val text = winner.first().translation
                rows.add(
                    TranslationRow(
                        outline = outline,
                        translation = text,
                        strokeCount = strokeCount(outline),
                        dictionaryName = dict.name,
                        stackIndex = stackIndex[dict.id] ?: Int.MAX_VALUE,
                    ),
                )
            }
        }
        return rows
    }

    private fun importPythonFile(fileName: String, input: InputStream, onProgress: (Int) -> Unit): Int {
        val bundleId = System.currentTimeMillis().toString()
        val dir = File(context.filesDir, "bundles/$bundleId")
        dir.mkdirs()
        try {
            File(dir, fileName).outputStream().use { input.copyTo(it) }
            return importOpenedBundle(dir, bundleId, listOf(fileName), onProgress)
        } catch (error: Exception) {
            dir.deleteRecursively()
            throw error
        }
    }

    private fun importOpenedBundle(
        dir: File,
        bundleId: String,
        zipNames: List<String>,
        onProgress: (Int) -> Unit,
    ): Int {
        val layers = bundleLayers(dir, zipNames)
        var imported = 0
        database.runInTransaction {
            dao.deleteBundles()
            for (old in File(context.filesDir, "bundles").listFiles().orEmpty()) {
                if (old.name != bundleId) old.deleteRecursively()
            }
            dao.dictionaries().find { it.builtIn && it.name == LAPWING_DICTIONARY }?.let {
                dao.setEnabled(it.id, false)
            }
            val leftover = dao.dictionaries()
            for ((index, layer) in layers.withIndex()) {
                imported += insertBundleLayer(layer, dir, bundleId, index, onProgress)
            }
            leftover.forEachIndexed { index, dict ->
                dao.setSortOrder(dict.id, layers.size + index)
            }
        }
        engineCache = null
        return imported
    }

    private fun insertPosition(builtIn: Boolean): Int {
        val dicts = dao.dictionaries()
        if (dicts.isEmpty()) return 0
        if (builtIn) return dicts.maxOf { it.sortOrder } + 1
        val pos = dicts.find { it.builtIn }?.sortOrder ?: (dicts.maxOf { it.sortOrder } + 1)
        dao.bumpSortOrder(pos)
        return pos
    }

    private fun loadedEngines(): Map<Long, Engine> {
        synchronized(engineLock) {
            engineCache?.let { return it }
            val loaded = HashMap<Long, Engine>()
            engineCache = loaded
            val dictionaries = dao.dictionaries()
            for (dict in dictionaries) {
                val fileName = dict.engineKind ?: continue
                val dirPath = dict.engineDir ?: continue
                val dir = File(dirPath)
                try {
                    loaded[dict.id] = loadPythonEngine(
                        context,
                        dir,
                        fileName,
                        { parentSnapshot(dictionaries, dict.id) },
                        LiveParents(dict.id),
                    )
                } catch (error: Exception) {
                    android.util.Log.e("PloverLookup", "python dict $fileName", error)
                }
            }
            return loaded
        }
    }

    // ponytail: one scan of the JSON maps above this engine. Only a dict with
    // PARENTS (afterburner) pays it. Ceiling: that copy still lands in Python
    // for reverse_lookup. Upgrade path: a SQL reverse index if the copy gets slow.
    private fun parentSnapshot(dictionaries: List<Dictionary>, beforeId: Long): HashMap<String, String> {
        val ids = ArrayList<Long>()
        for (row in dictionaries) {
            if (row.id == beforeId) break
            if (!row.enabled || row.engineKind != null || row.builtIn) continue
            ids.add(row.id)
        }
        val staticParents = HashMap<String, String>()
        if (ids.isEmpty()) return staticParents
        for (entry in dao.mapEntries(ids)) {
            staticParents.putIfAbsent(entry.outline, entry.translation)
        }
        return staticParents
    }

    private inner class LiveParents(private val beforeId: Long) : ParentMaps {
        override fun get(stroke: String): String? {
            val key = normalizeOutline(stroke)
            if (key.isEmpty()) return null
            resolve(key)?.let { return it }
            if (key != stroke) return resolve(stroke)
            return null
        }

        private fun resolve(outline: String): String? {
            val engines = engineCache ?: emptyMap()
            return hitOnStack(
                outline,
                dao.dictionaries(),
                dao.byOutlineKeys(listOf(outline)).associateBy { it.dictionaryId },
                engines,
                stopAtId = beforeId,
            )?.translation
        }
    }

    private fun collect(rows: List<RankedEntry>, target: MutableList<RankedEntry>): Boolean {
        target.addAll(rows)
        return rows.size >= LOOKUP_ROW_LIMIT
    }

    private fun entriesForKeys(outlineKeys: List<String>): List<RankedEntry> {
        val keys = outlineKeys.filter { it.isNotEmpty() }.distinct()
        if (keys.isEmpty()) return emptyList()
        val rows = ArrayList<RankedEntry>()
        for (chunk in keys.chunked(OUTLINE_KEY_CHUNK)) {
            rows.addAll(dao.byOutlineKeys(chunk))
        }
        return rows
    }

    private fun keepWinners(rows: List<RankedEntry>, winners: Set<Long>): List<RankedEntry> {
        if (rows.isEmpty() || winners.isEmpty()) return emptyList()
        val seen = HashSet<Long>()
        val kept = ArrayList<RankedEntry>()
        for (row in rows) {
            if (row.id in winners && seen.add(row.id)) kept.add(row)
        }
        return kept
    }

    private fun absorb(
        rows: List<TranslationRow>,
        target: LinkedHashMap<String, TranslationRow>,
    ) {
        for (row in rows) {
            val key = row.dictionaryName + "\u0000" + row.translation + "\u0000" + row.outline
            target.putIfAbsent(key, row)
        }
    }

    private fun RankedEntry.toCandidate(stackIndex: Map<Long, Int>): StrokeCandidate {
        return StrokeCandidate(
            id = id,
            outlineKey = outlineKey,
            translation = translation,
            builtIn = builtIn,
            dictionaryId = dictionaryId,
            stackIndex = stackIndex[dictionaryId] ?: Int.MAX_VALUE,
        )
    }

    private fun RankedEntry.toTranslationRow(stackIndex: Map<Long, Int>): TranslationRow {
        return TranslationRow(
            outline = outline,
            translation = translation,
            strokeCount = strokeCount,
            dictionaryName = dictionaryName,
            stackIndex = stackIndex[dictionaryId] ?: Int.MAX_VALUE,
        )
    }

    private fun DictionaryEntryDraft.toEntry(dictionaryId: Long): Entry {
        return Entry(
            dictionaryId = dictionaryId,
            outline = outline,
            outlineKey = normalizeOutline(outline),
            translation = translation,
            translationKey = normalizeTranslation(translation),
            translationTrim = translationTrim(translation),
            strokeCount = strokeCount(outline),
        )
    }
}

private fun unzipTo(input: InputStream, dir: File): List<String> {
    val names = ArrayList<String>()
    val root = dir.canonicalFile
    ZipInputStream(input).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            val name = entry.name.replace('\\', '/').trimStart('/')
            if (name.isEmpty() || name.startsWith("__MACOSX/") || name.endsWith(".DS_Store")) {
                zip.closeEntry()
                continue
            }
            val target = File(root, name).canonicalFile
            if (!target.path.startsWith(root.path)) {
                throw PloverJsonException("bundle zip path escaped")
            }
            if (entry.isDirectory) {
                target.mkdirs()
            } else {
                target.parentFile?.mkdirs()
                target.outputStream().use { zip.copyTo(it) }
                names.add(name)
            }
            zip.closeEntry()
        }
    }
    return names
}

/** First enabled map or engine that owns [outlineKey]. [stopAtId] is afterburner: parents are everything above it, including engines. */
internal fun hitOnStack(
    outlineKey: String,
    dictionaries: List<Dictionary>,
    mapByDict: Map<Long, RankedEntry>,
    engines: Map<Long, Engine>,
    stopAtId: Long? = null,
): StrokeHit? {
    if (outlineKey.isEmpty()) return null
    val strokes = outlineKey.split('/')
    for (dict in dictionaries) {
        if (stopAtId != null && dict.id == stopAtId) break
        if (!dict.enabled) continue
        val engine = engines[dict.id]
        if (engine != null) {
            if (strokes.size > engine.longestKey) continue
            val text = engine.lookup(strokes) ?: continue
            return StrokeHit(strokes.joinToString("/"), text, dict.name)
        }
        val row = mapByDict[dict.id] ?: continue
        if (isDeletedStroke(row.translation)) return null
        return StrokeHit(row.outline, row.translation, dict.name)
    }
    return null
}
