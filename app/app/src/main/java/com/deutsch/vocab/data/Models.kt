package com.deutsch.vocab.data

import org.json.JSONObject

data class WordImage(
    val path: String,
    val source: String = "",
    val queryOrPrompt: String = ""
)

/** One fill-in blank; [answers] lists acceptable spellings (case-insensitive). */
data class QuizBlank(
    val label: String = "",
    val answers: List<String> = emptyList()
)

/**
 * Optional embedded quiz on a word card.
 * - mode=choice: [prompt] + [options] + [answerIndex]
 * - mode=fill: [prompt] + [blanks] (type the answers)
 */
data class WordQuiz(
    val type: String = "",
    val mode: String = "choice",
    val prompt: String = "",
    val options: List<String> = emptyList(),
    val answerIndex: Int = 0,
    val blanks: List<QuizBlank> = emptyList(),
    val explain: String = ""
) {
    val isFill: Boolean
        get() = mode.equals("fill", ignoreCase = true) ||
            (blanks.isNotEmpty() && options.size < 2)

    val isValid: Boolean
        get() = if (isFill) {
            blanks.isNotEmpty() && blanks.all { it.answers.any { a -> a.isNotBlank() } }
        } else {
            options.size >= 2 && answerIndex in options.indices
        }
}

data class Word(
    val id: String,
    val rank: Int,
    val lemma: String,
    val ipa: String,
    val level: String,
    val pos: String,
    val defEn: String,
    val defZh: String,
    /** Full Chinese senses from Dehelper (detail). Falls back to defZh when blank. */
    val defZhFull: String = "",
    val exampleDe: String,
    val exampleEn: String,
    val exampleZh: String,
    val audioWord: String?,
    val audioSentence: String?,
    val image: WordImage,
    val quiz: WordQuiz? = null
) {
    /** Stem shown on the quiz page (embedded quiz prompt, else lemma). */
    val quizPrompt: String
        get() = quiz?.prompt?.trim()?.takeIf { it.isNotEmpty() } ?: lemma
    private fun looksChinese(s: String): Boolean =
        s.any { it.code in 0x4E00..0x9FFF }

    private fun splitSenses(zh: String): List<String> =
        zh.split('；', ';')
            .map { it.trim() }
            .filter { it.isNotBlank() }

    /** Quiz Chinese: at most 2 senses. */
    private val zhLine: String
        get() {
            val zh = defZh.trim()
            val raw = when {
                looksChinese(zh) -> zh
                looksChinese(defEn.trim()) -> defEn.trim()
                else -> zh.ifBlank { defEn.trim() }
            }
            if (!looksChinese(raw)) return raw
            return splitSenses(raw).take(2).joinToString("；").ifBlank { raw }
        }

    private val enLine: String
        get() {
            val en = defEn.trim()
            return if (looksChinese(en)) "" else en
        }

    /** Detail Chinese: all Dehelper senses when present. */
    private val zhDetailLine: String
        get() {
            val full = defZhFull.trim()
            val zh = defZh.trim()
            return when {
                looksChinese(full) -> full
                looksChinese(zh) -> zh
                else -> zhLine
            }
        }

    /** Quiz options: hide der/die/das so gender does not leak the answer. */
    private val quizPosTag: String
        get() = when (pos.trim().lowercase()) {
            "der", "die", "das", "n", "noun", "subst" -> "N"
            "verb", "v", "vt", "vi" -> "V"
            "adj", "adjektiv", "adjective" -> "Adj"
            "adv", "adverb" -> "Adv"
            "prep", "präp", "prap", "preposition" -> "Präp"
            "conj", "konj", "conjunction" -> "Konj"
            "pron", "pronoun" -> "Pron"
            "part", "particle" -> "Part"
            "num", "number" -> "Num"
            "interj", "intj" -> "Intj"
            else -> pos.trim().replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        }

    /** Each option: Chinese (≤2 senses) + English on two lines. */
    val optionLabel: String
        get() {
            val zh = zhLine
            val en = enLine
            val body = when {
                zh.isNotBlank() && en.isNotBlank() && zh != en -> "$zh\n$en"
                zh.isNotBlank() -> zh
                else -> en
            }
            val tag = quizPosTag
            return if (tag.isBlank()) body else "$tag. $body"
        }

    /** Detail page: POS + Chinese (full Dehelper) + English gloss. */
    val detailDefLine: String
        get() {
            val zh = zhDetailLine
            val en = enLine
            val body = when {
                zh.isNotBlank() && en.isNotBlank() && zh != en -> "$zh；$en"
                zh.isNotBlank() -> zh
                else -> en
            }
            val tag = pos.trim()
            return when {
                tag.isBlank() -> body
                body.isBlank() -> tag
                else -> "$tag. $body"
            }
        }

    val exampleZhDisplay: String
        get() {
            val zh = exampleZh.trim()
            val en = exampleEn.trim()
            return when {
                looksChinese(zh) && zh != en -> zh
                else -> ""
            }
        }
}

data class PackManifest(
    val format: String,
    val version: Int,
    val level: String,
    val packId: String,
    val title: String,
    val wordCount: Int,
    val contentHash: String,
    val notes: String = ""
)

enum class WordStatus {
    EASY, UNSEEN, LEARNING,
    /** Legacy only — loaded as LEARNING. Error list uses wrongCount, not this status. */
    @Deprecated("Use wrongCount > HIGH_ERROR_THRESHOLD")
    UNKNOWN;

    companion object {
        /** Words with more than this many lifetime wrongs appear in「错误次数>3」. */
        const val HIGH_ERROR_THRESHOLD = 3

        fun fromStored(raw: String): WordStatus = when (raw) {
            "FUZZY", "UNKNOWN" -> LEARNING // legacy buckets folded into 学习中
            else -> runCatching { valueOf(raw) }.getOrDefault(UNSEEN)
        }
    }
}

data class WordProgress(
    val wordId: String,
    val status: WordStatus = WordStatus.UNSEEN,
    val passCount: Int = 0,
    /** Lifetime wrong taps; never cleared by round reset. Drives「错误次数>3」list. */
    val wrongCount: Int = 0
)

data class DeckInfo(
    /** Stable storage key (= pack_id); multiple decks may share the same CEFR level. */
    val packId: String,
    val level: String,
    val title: String,
    val installed: Boolean,
    val wordCount: Int,
    val easy: Int,
    val unseen: Int,
    val learning: Int,
    /** Count of words with wrongCount > HIGH_ERROR_THRESHOLD (orthogonal to status buckets). */
    val highError: Int,
    /** Current study round (1-based). +1 when every non-Easy word has been learned once. */
    val round: Int = 1
)

/** Editable text fields on the word detail screen (saved only on explicit confirm). */
data class WordTextEdit(
    val lemma: String,
    val ipa: String,
    val pos: String,
    val defZh: String,
    val defEn: String,
    val defZhFull: String = "",
    val exampleDe: String,
    val exampleZh: String,
    val exampleEn: String
) {
    companion object {
        fun from(word: Word) = WordTextEdit(
            lemma = word.lemma,
            ipa = word.ipa,
            pos = word.pos,
            defZh = word.defZh,
            defEn = word.defEn,
            defZhFull = word.defZhFull,
            exampleDe = word.exampleDe,
            exampleZh = word.exampleZh,
            exampleEn = word.exampleEn
        )
    }
}

fun parseQuizBlanks(arr: org.json.JSONArray?): List<QuizBlank> {
    if (arr == null) return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val answersArr = o.optJSONArray("answers")
            val answers = buildList {
                if (answersArr != null) {
                    for (j in 0 until answersArr.length()) {
                        val s = answersArr.optString(j).trim()
                        if (s.isNotEmpty()) add(s)
                    }
                } else {
                    val single = o.optString("answer").trim()
                    if (single.isNotEmpty()) add(single)
                }
            }
            if (answers.isEmpty()) continue
            add(
                QuizBlank(
                    label = o.optString("label"),
                    answers = answers
                )
            )
        }
    }
}

fun parseWordQuiz(obj: JSONObject?): WordQuiz? {
    if (obj == null) return null
    val mode = obj.optString("mode").ifBlank { "choice" }
    val optionsArr = obj.optJSONArray("options")
    val options = buildList {
        if (optionsArr != null) {
            for (i in 0 until optionsArr.length()) {
                val s = optionsArr.optString(i).trim()
                if (s.isNotEmpty()) add(s)
            }
        }
    }
    val blanks = parseQuizBlanks(obj.optJSONArray("blanks"))
    val answerIndex = obj.optInt("answer_index", 0)
    val quiz = WordQuiz(
        type = obj.optString("type"),
        mode = mode,
        prompt = obj.optString("prompt"),
        options = options,
        answerIndex = answerIndex,
        blanks = blanks,
        explain = obj.optString("explain")
    )
    return quiz.takeIf { it.isValid }
}

fun parseWord(obj: JSONObject): Word {
    val imageObj = obj.optJSONObject("image")
    return Word(
        id = obj.getString("id"),
        rank = obj.optInt("rank"),
        lemma = obj.getString("lemma"),
        ipa = obj.optString("ipa"),
        level = obj.optString("level"),
        pos = obj.optString("pos"),
        defEn = obj.optString("def_en"),
        defZh = obj.optString("def_zh"),
        defZhFull = obj.optString("def_zh_full"),
        exampleDe = obj.optString("example_de"),
        exampleEn = obj.optString("example_en"),
        exampleZh = obj.optString("example_zh"),
        audioWord = obj.optString("audio_word").ifBlank { null },
        audioSentence = obj.optString("audio_sentence").ifBlank { null },
        image = WordImage(
            path = imageObj?.optString("path").orEmpty(),
            source = imageObj?.optString("source").orEmpty(),
            queryOrPrompt = imageObj?.optString("query_or_prompt").orEmpty()
        ),
        quiz = parseWordQuiz(obj.optJSONObject("quiz"))
    )
}

fun parseManifest(obj: JSONObject): PackManifest = PackManifest(
    format = obj.optString("format"),
    version = obj.optInt("version"),
    level = obj.getString("level"),
    packId = obj.optString("pack_id"),
    title = obj.optString("title"),
    wordCount = obj.optInt("word_count"),
    contentHash = obj.optString("content_hash"),
    notes = obj.optString("notes")
)
