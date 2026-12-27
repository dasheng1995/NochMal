package com.deutsch.vocab.ui

import android.app.Application
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.deutsch.vocab.R
import com.deutsch.vocab.data.PackRepository
import com.deutsch.vocab.data.StudyTimeStore
import com.deutsch.vocab.data.Word
import com.deutsch.vocab.data.WordStatus
import com.deutsch.vocab.data.WordTextEdit
import java.io.File

data class QuizOption(
    val label: String,
    val wordId: String?
)

data class QuizQuestion(
    val word: Word,
    val options: List<QuizOption>,
    val correctIndex: Int,
    val imageFile: File?,
    val audioWordFile: File?,
    val audioSentenceFile: File?,
    /** Fill-in mode: true when word.quiz is a valid fill quiz. */
    val isFill: Boolean = false
)

/** Detail overlay: either the just-answered word, or a previous word opened from the top chip. */
data class DetailSession(
    val word: Word,
    val imageFile: File?,
    val audioWordFile: File?,
    val audioSentenceFile: File?,
    val isHistory: Boolean,
    val isEasy: Boolean
)

class QuizViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = PackRepository(app)
    private val studyTime = StudyTimeStore(app)
    private var player: MediaPlayer? = null
    private var sfxPlayer: MediaPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    /** Effective quiz study timer: pauses after [IDLE_MS] without interaction. */
    private var timerRunning = false
    private var segmentStartMs = 0L
    private var lastActiveMs = 0L
    private val idleCheck = Runnable { onIdleTimeout() }
    private var pendingCorrectOpen: Runnable? = null

    var packId by mutableStateOf("")
        private set
    var queue by mutableStateOf<List<Word>>(emptyList())
        private set
    var index by mutableIntStateOf(0)
        private set
    var question by mutableStateOf<QuizQuestion?>(null)
        private set
    var wrongIndices by mutableStateOf<Set<Int>>(emptySet())
        private set
    /** Brief highlight of the correct option before opening detail. */
    var correctHighlightIndex by mutableStateOf<Int?>(null)
        private set
    /** Fill-in: indices of blanks that failed the last submit. */
    var fillWrongIndices by mutableStateOf<Set<Int>>(emptySet())
        private set
    /** Fill-in: show canonical answers after a failed attempt (optional peek). */
    var fillReveal by mutableStateOf(false)
        private set
    var showDetail by mutableStateOf(false)
        private set
    var finished by mutableStateOf(false)
        private set
    var previousSummary by mutableStateOf("")
        private set
    var previousWord by mutableStateOf<Word?>(null)
        private set
    var detailSession by mutableStateOf<DetailSession?>(null)
        private set
    /** Bumps when detail opens so UI can auto-play sentence. */
    var detailOpenToken by mutableIntStateOf(0)
        private set

    /**
     * Deck total progress: (total - unseen) / total.
     * Denominator = full deck size including 斩. 斩 is never 未看过, so it always
     * counts as already done (as if seen every round).
     * Cached — refreshed after progress mutations, not on every recomposition.
     */
    var progressFraction by mutableFloatStateOf(0f)
        private set

    private fun refreshProgressFraction() {
        if (packId.isBlank()) {
            progressFraction = 0f
            return
        }
        val words = repo.loadWords(packId)
        val total = words.size
        if (total == 0) {
            progressFraction = 0f
            return
        }
        val progress = repo.loadAllProgress(packId)
        val unseen = words.count { w ->
            when (progress[w.id]?.status) {
                null, WordStatus.UNSEEN -> true
                else -> false
            }
        }
        progressFraction = ((total - unseen).toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }

    fun start(packId: String) {
        pauseStudyTimer()
        this.packId = packId
        val words = repo.loadWords(packId)
        val progress = repo.loadAllProgress(packId)
        // Same round: only queue words not yet passed this round (passCount < currentRound).
        // Restarting mid-round must not re-include 学习中 that already got a pass.
        val round = repo.currentRound(words, progress)
        queue = words.filter { w ->
            val p = progress[w.id]
            p?.status != WordStatus.EASY && (p?.passCount ?: 0) < round
        }.shuffled()
        index = 0
        finished = false
        previousSummary = ""
        previousWord = null
        detailSession = null
        showDetail = false
        refreshProgressFraction()
        loadCurrent()
        resumeStudyTimer()
    }

    /** Call on quiz screen ON_RESUME. */
    fun resumeStudyTimer() {
        if (packId.isBlank() || finished) return
        onUserActivity()
    }

    /** Call on quiz screen ON_PAUSE / leave quiz. Flushes and stops. */
    fun pauseStudyTimer() {
        mainHandler.removeCallbacks(idleCheck)
        if (!timerRunning) return
        val now = System.currentTimeMillis()
        val end = minOf(now, lastActiveMs + IDLE_MS)
        if (end > segmentStartMs && packId.isNotBlank()) {
            studyTime.addElapsed(packId, segmentStartMs, end)
        }
        timerRunning = false
    }

    private fun onUserActivity() {
        if (packId.isBlank() || finished) return
        val now = System.currentTimeMillis()
        if (!timerRunning) {
            segmentStartMs = now
            timerRunning = true
        } else if (now - lastActiveMs > IDLE_MS) {
            // Idle gap without a fired timeout: credit only through grace, then new segment.
            val end = lastActiveMs + IDLE_MS
            if (end > segmentStartMs) {
                studyTime.addElapsed(packId, segmentStartMs, end)
            }
            segmentStartMs = now
        }
        lastActiveMs = now
        mainHandler.removeCallbacks(idleCheck)
        mainHandler.postDelayed(idleCheck, IDLE_MS)
    }

    private fun onIdleTimeout() {
        if (!timerRunning) return
        val end = lastActiveMs + IDLE_MS
        if (end > segmentStartMs && packId.isNotBlank()) {
            studyTime.addElapsed(packId, segmentStartMs, end)
        }
        timerRunning = false
    }

    fun loadCurrent() {
        cancelPendingCorrectOpen()
        wrongIndices = emptySet()
        correctHighlightIndex = null
        fillWrongIndices = emptySet()
        fillReveal = false
        showDetail = false
        detailSession = null
        if (index >= queue.size) {
            // Full queue done = one round finished; keep 斩, reset other buckets.
            repo.resetNonEasyAfterRound(packId)
            finished = true
            question = null
            pauseStudyTimer()
            return
        }
        val word = queue[index]
        val embedded = word.quiz?.takeIf { it.isValid }
        val isFill = embedded?.isFill == true
        val options: List<QuizOption>
        val correctIndex: Int
        if (embedded != null && !isFill) {
            // Keep correct option identity via wordId; shuffle display order.
            val paired = embedded.options.mapIndexed { i, label ->
                QuizOption(label, if (i == embedded.answerIndex) word.id else null)
            }.shuffled()
            options = paired
            correctIndex = paired.indexOfFirst { it.wordId == word.id }.coerceAtLeast(0)
        } else if (isFill) {
            options = emptyList()
            correctIndex = -1
        } else {
            val distractors = queue
                .filter { it.id != word.id }
                .shuffled()
                .take(3)
                .map { QuizOption(it.optionLabel, it.id) }
                .toMutableList()
            while (distractors.size < 3) {
                distractors.add(QuizOption("（干扰项）\n(distractor)", null))
            }
            options = (distractors + QuizOption(word.optionLabel, word.id)).shuffled()
            correctIndex = options.indexOfFirst { it.wordId == word.id }.coerceAtLeast(0)
        }
        question = QuizQuestion(
            word = word,
            options = options,
            correctIndex = correctIndex,
            imageFile = repo.mediaFile(packId, word.image.path),
            audioWordFile = repo.mediaFile(packId, word.audioWord),
            audioSentenceFile = repo.mediaFile(packId, word.audioSentence),
            isFill = isFill
        )
        if (question?.audioWordFile != null) playWordAudio()
    }

    fun selectOption(i: Int) {
        if (showDetail || correctHighlightIndex != null) return
        val q = question ?: return
        if (q.isFill) return
        if (i in wrongIndices) return
        onUserActivity()
        if (i == q.correctIndex) {
            onAnswerCorrect(q.word, highlightIndex = i)
        } else {
            playAnswerSfx(correct = false)
            wrongIndices = wrongIndices + i
            // Increment lifetime wrongCount only; do not move into a separate status bucket.
            repo.updateProgress(packId, q.word.id) { p ->
                p.copy(wrongCount = p.wrongCount + 1)
            }
        }
    }

    /**
     * Submit fill-in answers (one string per blank, same order as quiz.blanks).
     * Wrong blanks are highlighted; correct advances like multiple-choice.
     */
    fun submitFill(inputs: List<String>) {
        if (showDetail || correctHighlightIndex != null) return
        val q = question ?: return
        if (!q.isFill) return
        val blanks = q.word.quiz?.blanks.orEmpty()
        if (blanks.isEmpty()) return
        onUserActivity()
        val wrong = mutableSetOf<Int>()
        blanks.forEachIndexed { i, blank ->
            val typed = inputs.getOrNull(i).orEmpty()
            if (!answerMatches(typed, blank.answers)) wrong.add(i)
        }
        if (wrong.isEmpty()) {
            fillWrongIndices = emptySet()
            fillReveal = false
            onAnswerCorrect(q.word, highlightIndex = 0)
        } else {
            playAnswerSfx(correct = false)
            fillWrongIndices = wrong
            fillReveal = true
            repo.updateProgress(packId, q.word.id) { p ->
                p.copy(wrongCount = p.wrongCount + 1)
            }
        }
    }

    private fun onAnswerCorrect(word: Word, highlightIndex: Int) {
        playAnswerSfx(correct = true)
        repo.updateProgress(packId, word.id) { p ->
            p.copy(
                status = WordStatus.LEARNING,
                passCount = p.passCount + 1
            )
        }
        studyTime.recordWordToday(packId)
        refreshProgressFraction()
        correctHighlightIndex = highlightIndex
        val open = Runnable {
            pendingCorrectOpen = null
            correctHighlightIndex = null
            openDetailFor(word, isHistory = false)
        }
        pendingCorrectOpen = open
        mainHandler.postDelayed(open, CORRECT_FLASH_MS)
    }

    private fun cancelPendingCorrectOpen() {
        pendingCorrectOpen?.let { mainHandler.removeCallbacks(it) }
        pendingCorrectOpen = null
        correctHighlightIndex = null
    }

    fun saveWordEdit(edit: WordTextEdit): Word? {
        val session = detailSession ?: return null
        return runCatching {
            val updated = repo.updateWordTexts(packId, session.word.id, edit)
            detailSession = session.copy(word = updated)
            if (previousWord?.id == updated.id) {
                previousWord = updated
                previousSummary = "${updated.lemma}: ${updated.detailDefLine}"
            }
            question = question?.let { q ->
                if (q.word.id == updated.id) q.copy(word = updated) else q
            }
            updated
        }.getOrNull()
    }

    /** Correct: Mixkit sci-fi click (raw); wrong: short system NACK. */
    private fun playAnswerSfx(correct: Boolean) {
        if (correct) {
            runCatching {
                sfxPlayer?.release()
                sfxPlayer = MediaPlayer.create(getApplication(), R.raw.sfx_correct)?.also { mp ->
                    mp.setVolume(0.1f, 0.1f)
                    mp.setOnCompletionListener {
                        runCatching { it.release() }
                        if (sfxPlayer === it) sfxPlayer = null
                    }
                    mp.start()
                }
            }
            return
        }
        runCatching {
            val durationMs = 180
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 70)
            tg.startTone(ToneGenerator.TONE_PROP_NACK, durationMs)
            mainHandler.postDelayed({ runCatching { tg.release() } }, (durationMs + 80).toLong())
        }
    }

    fun openPreviousDetail() {
        onUserActivity()
        val w = previousWord ?: return
        openDetailFor(w, isHistory = true)
    }

    private fun openDetailFor(word: Word, isHistory: Boolean) {
        val progress = repo.loadAllProgress(packId)[word.id]
        detailSession = DetailSession(
            word = word,
            imageFile = repo.mediaFile(packId, word.image.path),
            audioWordFile = repo.mediaFile(packId, word.audioWord),
            audioSentenceFile = repo.mediaFile(packId, word.audioSentence),
            isHistory = isHistory,
            isEasy = progress?.status == WordStatus.EASY
        )
        showDetail = true
        detailOpenToken += 1
    }

    fun closeDetailToQuiz() {
        showDetail = false
        detailSession = null
    }

    fun markEasy() {
        onUserActivity()
        cancelPendingCorrectOpen()
        val session = detailSession
        if (session != null) {
            repo.updateProgress(packId, session.word.id) {
                it.copy(status = WordStatus.EASY, passCount = maxOf(it.passCount, 1))
            }
            refreshProgressFraction()
            if (session.isHistory) {
                detailSession = session.copy(isEasy = true)
                if (previousWord?.id == session.word.id) {
                    previousSummary = "${session.word.lemma}: ${session.word.detailDefLine}"
                }
                return
            }
            rememberPrevious(session.word)
            index += 1
            loadCurrent()
            return
        }
        val q = question ?: return
        repo.updateProgress(packId, q.word.id) {
            it.copy(status = WordStatus.EASY, passCount = maxOf(it.passCount, 1))
        }
        refreshProgressFraction()
        rememberPrevious(q.word)
        index += 1
        loadCurrent()
    }

    fun unmarkEasy() {
        onUserActivity()
        val session = detailSession ?: return
        repo.updateProgress(packId, session.word.id) {
            it.copy(status = WordStatus.LEARNING)
        }
        refreshProgressFraction()
        detailSession = session.copy(isEasy = false)
    }

    fun nextFromDetail() {
        onUserActivity()
        val session = detailSession
        if (session?.isHistory == true) {
            // Return to the current quiz word (adjacent next relative to the reviewed one).
            closeDetailToQuiz()
            return
        }
        val q = question ?: return
        rememberPrevious(q.word)
        index += 1
        loadCurrent()
    }

    private fun rememberPrevious(word: Word) {
        previousWord = word
        previousSummary = "${word.lemma}: ${word.detailDefLine}"
    }

    fun playWordAudio() {
        onUserActivity()
        playFile(detailSession?.audioWordFile ?: question?.audioWordFile)
    }

    fun playSentenceAudio() {
        onUserActivity()
        playFile(
            detailSession?.audioSentenceFile
                ?: detailSession?.audioWordFile
                ?: question?.audioSentenceFile
                ?: question?.audioWordFile
        )
    }

    private fun playFile(file: File?) {
        if (file == null) return
        runCatching {
            player?.release()
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                start()
            }
        }
    }

    override fun onCleared() {
        cancelPendingCorrectOpen()
        pauseStudyTimer()
        mainHandler.removeCallbacksAndMessages(null)
        player?.release()
        sfxPlayer?.release()
        super.onCleared()
    }

    companion object {
        private const val IDLE_MS = 60_000L
        /** Match [PageAnimMs] so correct flash ends as the page transition starts. */
        private const val CORRECT_FLASH_MS = 160L

        /** Normalize German fill answers for forgiving compare. */
        fun normalizeAnswer(s: String): String =
            s.trim()
                .lowercase()
                .replace("ß", "ss")
                .replace(Regex("\\s+"), " ")
                .replace(Regex("[./|]+"), "/")
                .trim()

        fun answerMatches(typed: String, accepted: List<String>): Boolean {
            val n = normalizeAnswer(typed)
            if (n.isEmpty()) return false
            return accepted.any { normalizeAnswer(it) == n }
        }
    }
}
