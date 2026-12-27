package com.deutsch.vocab.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

class PackRepository(context: Context) {

    private val appContext = context.applicationContext

    private val packsRoot: File
        get() = File(appContext.filesDir, "packs").also { it.mkdirs() }

    private val progressRoot: File
        get() = File(appContext.filesDir, "progress").also { it.mkdirs() }

    init {
        migrateLegacyLevelPacks()
    }

    /** Sanitize pack_id for use as a directory / progress file name. */
    fun sanitizePackId(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('_')
        return cleaned.ifBlank { "pack" }
    }

    /**
     * Older builds stored one pack per CEFR level (`packs/A1`). Rename those
     * directories to `packs/{pack_id}` and move `progress/A1.json` with them so
     * existing study progress is kept when multi-pack lands.
     */
    private fun migrateLegacyLevelPacks() {
        for (level in listOf("A1", "A2", "B1", "B2")) {
            val dir = File(packsRoot, level)
            if (!dir.isDirectory) continue
            val manifestFile = File(dir, "manifest.json")
            if (!manifestFile.exists()) continue
            val manifest = runCatching {
                parseManifest(JSONObject(manifestFile.readText(Charsets.UTF_8)))
            }.getOrNull() ?: continue
            val packId = sanitizePackId(
                manifest.packId.ifBlank { "legacy_${level.lowercase()}" }
            )
            if (packId == level) continue
            val target = File(packsRoot, packId)
            if (target.exists()) continue
            if (!dir.renameTo(target)) continue
            val oldProg = File(progressRoot, "$level.json")
            val newProg = File(progressRoot, "$packId.json")
            if (oldProg.exists() && !newProg.exists()) {
                oldProg.renameTo(newProg)
            }
            invalidatePack(packId)
            invalidatePack(level)
        }
    }

    fun listInstalledPackIds(): List<String> {
        if (!packsRoot.exists()) return emptyList()
        return packsRoot.listFiles()
            ?.filter { it.isDirectory && File(it, "manifest.json").exists() }
            ?.map { it.name }
            ?.sorted()
            .orEmpty()
    }

    fun listDeckInfos(): List<DeckInfo> {
        return listInstalledPackIds().mapNotNull { packId -> deckInfo(packId) }
            .sortedWith(
                compareBy<DeckInfo> { levelSortKey(it.level) }.thenBy { it.title.lowercase() }
            )
    }

    /** Stats for a single pack — does not scan sibling packs. */
    fun deckInfo(packId: String): DeckInfo? {
        val id = sanitizePackId(packId)
        val manifest = loadManifest(id) ?: return null
        val words = loadWords(id)
        if (words.isEmpty()) return null
        val progress = loadAllProgress(id)
        val counts = countStatuses(words, progress)
        return DeckInfo(
            packId = id,
            level = manifest.level.ifBlank { id },
            title = manifest.title.ifBlank { id },
            installed = true,
            wordCount = words.size,
            easy = counts.easy,
            unseen = counts.unseen,
            learning = counts.learning,
            highError = counts.highError,
            round = currentRound(words, progress)
        )
    }

    private fun levelSortKey(level: String): Int = when (level.uppercase()) {
        "A1" -> 0
        "A2" -> 1
        "B1" -> 2
        "B2" -> 3
        "C1" -> 4
        "C2" -> 5
        else -> 50
    }

    fun importPack(uri: Uri): Result<PackManifest> = runCatching {
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            val tmp = File(appContext.cacheDir, "import_tmp.deword")
            FileOutputStream(tmp).use { out -> input.copyTo(out) }
            importPackFile(tmp)
        } ?: error("无法打开文件")
    }

    fun importPackFile(file: File): PackManifest {
        val staging = File(appContext.cacheDir, "pack_staging").also {
            if (it.exists()) it.deleteRecursively()
            it.mkdirs()
        }
        ZipInputStream(BufferedInputStream(file.inputStream())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val outFile = File(staging, entry.name)
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { zis.copyTo(it) }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        val manifestFile = File(staging, "manifest.json")
        require(manifestFile.exists()) { "缺少 manifest.json" }
        val wordsFile = File(staging, "words.json")
        require(wordsFile.exists()) { "缺少 words.json" }
        val manifest = parseManifest(JSONObject(manifestFile.readText(Charsets.UTF_8)))
        require(manifest.format == "deword") { "不是有效的 deword 词库包" }
        require(manifest.level.isNotBlank()) { "缺少等级 level" }

        val packId = sanitizePackId(
            manifest.packId.ifBlank { "pack_${manifest.level.lowercase()}" }
        )
        run {
            val obj = JSONObject(manifestFile.readText(Charsets.UTF_8))
            obj.put("pack_id", packId)
            manifestFile.writeText(obj.toString(2), Charsets.UTF_8)
        }

        val target = File(packsRoot, packId)
        if (target.exists()) target.deleteRecursively()
        staging.copyRecursively(target, overwrite = true)
        staging.deleteRecursively()
        invalidatePack(packId)

        val words = loadWords(packId)
        val progress = loadAllProgress(packId).toMutableMap()
        val keepIds = words.map { it.id }.toSet()
        progress.keys.filter { it !in keepIds }.forEach { progress.remove(it) }
        words.forEach { w ->
            if (w.id !in progress) {
                progress[w.id] = WordProgress(w.id)
            }
        }
        saveAllProgress(packId, progress)
        return manifest.copy(packId = packId)
    }

    fun deletePack(packId: String) {
        val id = sanitizePackId(packId)
        File(packsRoot, id).deleteRecursively()
        File(progressRoot, "$id.json").delete()
        invalidatePack(id)
    }

    fun loadManifest(packId: String): PackManifest? {
        val id = sanitizePackId(packId)
        synchronized(cacheLock) {
            if (manifestCache.containsKey(id)) return manifestCache[id]
        }
        val f = File(File(packsRoot, id), "manifest.json")
        val parsed = if (!f.exists()) {
            null
        } else {
            runCatching { parseManifest(JSONObject(f.readText(Charsets.UTF_8))) }.getOrNull()
        }
        synchronized(cacheLock) { manifestCache[id] = parsed }
        return parsed
    }

    fun loadWords(packId: String): List<Word> {
        val id = sanitizePackId(packId)
        synchronized(cacheLock) {
            wordsCache[id]?.let { return it }
        }
        val f = File(File(packsRoot, id), "words.json")
        if (!f.exists()) {
            synchronized(cacheLock) { wordsCache[id] = emptyList() }
            return emptyList()
        }
        val arr = JSONArray(f.readText(Charsets.UTF_8))
        val list = buildList {
            for (i in 0 until arr.length()) {
                add(parseWord(arr.getJSONObject(i)))
            }
        }.sortedBy { it.rank }
        synchronized(cacheLock) { wordsCache[id] = list }
        return list
    }

    fun mediaFile(packId: String, relativePath: String?): File? {
        if (relativePath.isNullOrBlank()) return null
        val f = File(File(packsRoot, sanitizePackId(packId)), relativePath)
        return f.takeIf { it.exists() }
    }

    fun loadAllProgress(packId: String): Map<String, WordProgress> {
        val id = sanitizePackId(packId)
        synchronized(cacheLock) {
            progressCache[id]?.let { return it }
        }
        val f = File(progressRoot, "$id.json")
        val map = if (!f.exists()) {
            emptyMap()
        } else {
            val obj = JSONObject(f.readText(Charsets.UTF_8))
            buildMap {
                obj.keys().forEach { wid ->
                    val o = obj.getJSONObject(wid)
                    put(
                        wid,
                        WordProgress(
                            wordId = wid,
                            status = WordStatus.fromStored(o.optString("status", WordStatus.UNSEEN.name)),
                            passCount = o.optInt("pass_count"),
                            wrongCount = o.optInt("wrong_count")
                        )
                    )
                }
            }
        }
        synchronized(cacheLock) { progressCache[id] = map }
        return map
    }

    fun saveAllProgress(packId: String, progress: Map<String, WordProgress>) {
        val id = sanitizePackId(packId)
        val snapshot = progress.toMap()
        synchronized(cacheLock) { progressCache[id] = snapshot }
        val obj = JSONObject()
        snapshot.values.forEach { p ->
            obj.put(
                p.wordId,
                JSONObject()
                    .put("status", p.status.name)
                    .put("pass_count", p.passCount)
                    .put("wrong_count", p.wrongCount)
            )
        }
        File(progressRoot, "$id.json").writeText(obj.toString(), Charsets.UTF_8)
    }

    fun updateProgress(packId: String, wordId: String, transform: (WordProgress) -> WordProgress) {
        val all = loadAllProgress(packId).toMutableMap()
        val current = all[wordId] ?: WordProgress(wordId)
        all[wordId] = transform(current)
        saveAllProgress(packId, all)
    }

    fun wordsWithStatus(packId: String, status: WordStatus): List<Word> {
        val progress = loadAllProgress(packId)
        return loadWords(packId).filter { w ->
            effectiveStatus(progress[w.id]) == status
        }
    }

    /**
     * Words with lifetime wrongCount > threshold, sorted by wrongCount descending.
     * Independent of Easy / Unseen / Learning buckets; persists across rounds.
     */
    fun wordsWithHighError(packId: String): List<Pair<Word, Int>> {
        val progress = loadAllProgress(packId)
        val threshold = WordStatus.HIGH_ERROR_THRESHOLD
        return loadWords(packId)
            .mapNotNull { w ->
                val n = progress[w.id]?.wrongCount ?: 0
                if (n > threshold) w to n else null
            }
            .sortedByDescending { it.second }
    }

    fun wrongCountOf(packId: String, wordId: String): Int =
        loadAllProgress(packId)[wordId]?.wrongCount ?: 0

    fun wordById(packId: String, wordId: String): Word? =
        loadWords(packId).firstOrNull { it.id == wordId }

    /** Map legacy UNKNOWN into LEARNING so 斩+未看过+学习中 = 总数. */
    private fun effectiveStatus(p: WordProgress?): WordStatus = when (p?.status) {
        WordStatus.EASY -> WordStatus.EASY
        WordStatus.LEARNING, WordStatus.UNKNOWN -> WordStatus.LEARNING
        else -> WordStatus.UNSEEN
    }

    /**
     * Persist editable text fields for one word into that pack's words.json.
     * Other JSON keys (audio, image, tags, …) are left untouched.
     */
    fun updateWordTexts(packId: String, wordId: String, edit: WordTextEdit): Word {
        val id = sanitizePackId(packId)
        val f = File(File(packsRoot, id), "words.json")
        require(f.exists()) { "词库不存在" }
        val arr = JSONArray(f.readText(Charsets.UTF_8))
        var found = false
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            if (obj.getString("id") != wordId) continue
            obj.put("lemma", edit.lemma.trim())
            obj.put("ipa", edit.ipa.trim())
            obj.put("pos", edit.pos.trim())
            obj.put("def_zh", edit.defZh.trim())
            obj.put("def_en", edit.defEn.trim())
            if (obj.has("def_zh_full") || edit.defZhFull.isNotBlank()) {
                obj.put(
                    "def_zh_full",
                    edit.defZhFull.trim().ifBlank { edit.defZh.trim() }
                )
            }
            obj.put("example_de", edit.exampleDe.trim())
            obj.put("example_zh", edit.exampleZh.trim())
            obj.put("example_en", edit.exampleEn.trim())
            found = true
            break
        }
        require(found) { "未找到单词 $wordId" }
        f.writeText(arr.toString(2), Charsets.UTF_8)
        invalidateWords(id)
        return wordById(id, wordId) ?: error("保存后无法读取单词")
    }

    data class SearchHit(val packId: String, val level: String, val word: Word)

    /** Uses cached words when available; prefer calling from a background thread. */
    fun searchInstalledWords(query: String, limit: Int = 80): List<SearchHit> {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return emptyList()
        val out = ArrayList<SearchHit>(limit)
        for (packId in listInstalledPackIds()) {
            val level = loadManifest(packId)?.level ?: packId
            for (w in loadWords(packId)) {
                val quizPrompt = w.quiz?.prompt.orEmpty().lowercase()
                if (
                    w.lemma.lowercase().contains(needle) ||
                    w.defZh.lowercase().contains(needle) ||
                    w.defEn.lowercase().contains(needle) ||
                    w.ipa.lowercase().contains(needle) ||
                    quizPrompt.contains(needle)
                ) {
                    out.add(SearchHit(packId, level, w))
                    if (out.size >= limit) return out
                }
            }
        }
        return out
    }

    /**
     * Round = 1 + min(passCount) over non-Easy words.
     * Easy words stay chopped across rounds and are excluded from the queue and round gate.
     */
    fun currentRound(words: List<Word>, progress: Map<String, WordProgress>): Int {
        val active = words.filter { w ->
            effectiveStatus(progress[w.id]) != WordStatus.EASY
        }
        if (active.isEmpty()) return 1
        return active.minOf { w -> progress[w.id]?.passCount ?: 0 } + 1
    }

    /**
     * After a full drill pass: keep Easy; reset everyone else to 未看过
     * (clears 学习中). passCount and wrongCount are kept — high-error list persists.
     */
    fun resetNonEasyAfterRound(packId: String) {
        val words = loadWords(packId)
        if (words.isEmpty()) return
        val all = loadAllProgress(packId).toMutableMap()
        var changed = false
        words.forEach { w ->
            val p = all[w.id] ?: WordProgress(w.id)
            if (effectiveStatus(p) != WordStatus.EASY) {
                val next = p.copy(status = WordStatus.UNSEEN)
                if (next != p) {
                    all[w.id] = next
                    changed = true
                }
            }
        }
        if (changed) saveAllProgress(packId, all)
    }

    private data class StatusCounts(
        val easy: Int,
        val unseen: Int,
        val learning: Int,
        val highError: Int
    )

    private fun countStatuses(
        words: List<Word>,
        progress: Map<String, WordProgress>
    ): StatusCounts {
        var easy = 0
        var unseen = 0
        var learning = 0
        var highError = 0
        val threshold = WordStatus.HIGH_ERROR_THRESHOLD
        words.forEach { w ->
            val p = progress[w.id]
            when (effectiveStatus(p)) {
                WordStatus.EASY -> easy++
                WordStatus.LEARNING -> learning++
                else -> unseen++
            }
            if ((p?.wrongCount ?: 0) > threshold) highError++
        }
        return StatusCounts(easy, unseen, learning, highError)
    }

    private fun invalidateWords(packId: String) {
        synchronized(cacheLock) { wordsCache.remove(packId) }
    }

    private fun invalidatePack(packId: String) {
        synchronized(cacheLock) {
            wordsCache.remove(packId)
            progressCache.remove(packId)
            manifestCache.remove(packId)
        }
    }

    companion object {
        private val cacheLock = Any()
        private val wordsCache = mutableMapOf<String, List<Word>>()
        private val progressCache = mutableMapOf<String, Map<String, WordProgress>>()
        private val manifestCache = mutableMapOf<String, PackManifest?>()
    }
}
