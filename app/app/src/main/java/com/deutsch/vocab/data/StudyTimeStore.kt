package com.deutsch.vocab.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

/** Daily study metrics for charts / calendar. */
data class StudyDayPoint(
    val date: LocalDate,
    val totalMs: Long,
    val wordCount: Int,
    val label: String
)

data class StudyMonthSummary(
    val yearMonth: YearMonth,
    val totalMs: Long,
    val wordCount: Int,
    val daysStudied: Int,
    /** day-of-month 1..31 -> metrics */
    val dayMs: Map<Int, Long>,
    val dayWords: Map<Int, Int>
)

/**
 * Persists quiz study time + word counts by local calendar day.
 *
 * ```
 * { "days": {
 *   "2026-12-24": {
 *     "totalMs": 540000,
 *     "wordCount": 5,
 *     "byPack": { "das_leben_a1": 300000 },
 *     "byPackWords": { "das_leben_a1": 3 }
 *   }
 * }}
 * ```
 */
class StudyTimeStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, "study_time.json")
    private val lock = Any()
    @Volatile private var cachedDays: Map<String, DayBucket>? = null

    fun todayTotalMs(today: LocalDate = LocalDate.now()): Long = dayTotalMs(today)

    fun todayWordCount(today: LocalDate = LocalDate.now()): Int = dayWordCount(today)

    fun todayMsForPack(packId: String, today: LocalDate = LocalDate.now()): Long =
        dayPackMs(today, packId)

    fun dayTotalMs(date: LocalDate): Long = synchronized(lock) {
        readDays()[date.format(DAY)]?.totalMs ?: 0L
    }

    fun dayWordCount(date: LocalDate): Int = synchronized(lock) {
        readDays()[date.format(DAY)]?.wordCount ?: 0
    }

    fun dayPackMs(date: LocalDate, packId: String): Long = synchronized(lock) {
        val key = sanitizePack(packId)
        readDays()[date.format(DAY)]?.byPack?.get(key) ?: 0L
    }

    fun lifetimeWordCount(): Int = synchronized(lock) {
        readDays().values.sumOf { it.wordCount }
    }

    fun lifetimeMs(): Long = synchronized(lock) {
        readDays().values.sumOf { it.totalMs }
    }

    /**
     * Consecutive study days ending today (or yesterday if today is empty).
     * A day counts if it has any words or duration recorded.
     */
    fun streakDays(today: LocalDate = LocalDate.now()): Int = synchronized(lock) {
        val days = readDays()
        fun active(d: LocalDate): Boolean {
            val b = days[d.format(DAY)] ?: return false
            return b.wordCount > 0 || b.totalMs > 0L
        }
        var cursor = if (active(today)) today else today.minusDays(1)
        if (!active(cursor)) return 0
        var n = 0
        while (active(cursor)) {
            n++
            cursor = cursor.minusDays(1)
        }
        return n
    }

    /** Inclusive daily series from [from] to [to]. */
    fun rangeDaily(from: LocalDate, to: LocalDate): List<StudyDayPoint> {
        require(!to.isBefore(from)) { "to before from" }
        synchronized(lock) {
            val days = readDays()
            val out = ArrayList<StudyDayPoint>()
            var d = from
            while (!d.isAfter(to)) {
                val b = days[d.format(DAY)]
                out += StudyDayPoint(
                    date = d,
                    totalMs = b?.totalMs ?: 0L,
                    wordCount = b?.wordCount ?: 0,
                    label = chartDayLabel(d, to)
                )
                d = d.plusDays(1)
            }
            return out
        }
    }

    /** Months from [fromYm] down to older months (newest first), inclusive. */
    fun monthSummaries(fromYm: YearMonth, count: Int): List<StudyMonthSummary> {
        synchronized(lock) {
            val days = readDays()
            return (0 until count).map { i ->
                val ym = fromYm.minusMonths(i.toLong())
                buildMonthSummary(ym, days)
            }
        }
    }

    fun addMs(date: LocalDate, packId: String, deltaMs: Long) {
        if (deltaMs <= 0L) return
        val key = sanitizePack(packId)
        if (key.isBlank()) return
        synchronized(lock) {
            val days = readDays().toMutableMap()
            val dayKey = date.format(DAY)
            val cur = days[dayKey] ?: DayBucket()
            val byPack = cur.byPack.toMutableMap()
            byPack[key] = (byPack[key] ?: 0L) + deltaMs
            days[dayKey] = cur.copy(
                totalMs = cur.totalMs + deltaMs,
                byPack = byPack
            )
            writeDays(days)
        }
    }

    fun addWord(date: LocalDate, packId: String, delta: Int = 1) {
        if (delta <= 0) return
        val key = sanitizePack(packId)
        if (key.isBlank()) return
        synchronized(lock) {
            val days = readDays().toMutableMap()
            val dayKey = date.format(DAY)
            val cur = days[dayKey] ?: DayBucket()
            val byPackWords = cur.byPackWords.toMutableMap()
            byPackWords[key] = (byPackWords[key] ?: 0) + delta
            days[dayKey] = cur.copy(
                wordCount = cur.wordCount + delta,
                byPackWords = byPackWords
            )
            writeDays(days)
        }
    }

    fun addElapsed(packId: String, fromEpochMs: Long, toEpochMs: Long) {
        if (toEpochMs <= fromEpochMs) return
        val key = sanitizePack(packId)
        if (key.isBlank()) return
        var cursor = fromEpochMs
        val zone = java.time.ZoneId.systemDefault()
        while (cursor < toEpochMs) {
            val instant = java.time.Instant.ofEpochMilli(cursor)
            val local = instant.atZone(zone)
            val day = local.toLocalDate()
            val nextMidnight = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val sliceEnd = minOf(toEpochMs, nextMidnight)
            addMs(day, key, sliceEnd - cursor)
            cursor = sliceEnd
        }
    }

    fun recordWordToday(packId: String) {
        addWord(LocalDate.now(), packId, 1)
    }

    private data class DayBucket(
        val totalMs: Long = 0L,
        val wordCount: Int = 0,
        val byPack: Map<String, Long> = emptyMap(),
        val byPackWords: Map<String, Int> = emptyMap()
    )

    private fun buildMonthSummary(ym: YearMonth, days: Map<String, DayBucket>): StudyMonthSummary {
        var totalMs = 0L
        var words = 0
        var studied = 0
        val dayMs = LinkedHashMap<Int, Long>()
        val dayWords = LinkedHashMap<Int, Int>()
        var d = ym.atDay(1)
        val end = ym.atEndOfMonth()
        while (!d.isAfter(end)) {
            val b = days[d.format(DAY)]
            val ms = b?.totalMs ?: 0L
            val w = b?.wordCount ?: 0
            if (ms > 0L || w > 0) {
                studied++
                dayMs[d.dayOfMonth] = ms
                dayWords[d.dayOfMonth] = w
            }
            totalMs += ms
            words += w
            d = d.plusDays(1)
        }
        return StudyMonthSummary(ym, totalMs, words, studied, dayMs, dayWords)
    }

    private fun readDays(): Map<String, DayBucket> {
        cachedDays?.let { return it }
        if (!file.exists()) {
            cachedDays = emptyMap()
            return emptyMap()
        }
        val loaded = runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val daysObj = root.optJSONObject("days") ?: return@runCatching emptyMap()
            buildMap {
                val keys = daysObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val o = daysObj.optJSONObject(k) ?: continue
                    put(
                        k,
                        DayBucket(
                            totalMs = o.optLong("totalMs", 0L),
                            wordCount = o.optInt("wordCount", 0),
                            byPack = readLongMap(o.optJSONObject("byPack")),
                            byPackWords = readIntMap(o.optJSONObject("byPackWords"))
                        )
                    )
                }
            }
        }.getOrDefault(emptyMap())
        cachedDays = loaded
        return loaded
    }

    private fun readLongMap(obj: JSONObject?): Map<String, Long> {
        if (obj == null) return emptyMap()
        return buildMap {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                put(k, obj.optLong(k, 0L))
            }
        }
    }

    private fun readIntMap(obj: JSONObject?): Map<String, Int> {
        if (obj == null) return emptyMap()
        return buildMap {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                put(k, obj.optInt(k, 0))
            }
        }
    }

    private fun writeDays(days: Map<String, DayBucket>) {
        cachedDays = days
        val daysObj = JSONObject()
        for ((k, v) in days) {
            val byPack = JSONObject()
            for ((p, ms) in v.byPack) byPack.put(p, ms)
            val byPackWords = JSONObject()
            for ((p, n) in v.byPackWords) byPackWords.put(p, n)
            daysObj.put(
                k,
                JSONObject()
                    .put("totalMs", v.totalMs)
                    .put("wordCount", v.wordCount)
                    .put("byPack", byPack)
                    .put("byPackWords", byPackWords)
            )
        }
        val root = JSONObject().put("days", daysObj)
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "study_time.json.tmp")
        tmp.writeText(root.toString(), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }

    private fun sanitizePack(raw: String): String =
        raw.trim()
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('_')

    companion object {
        private val DAY: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

        private fun chartDayLabel(d: LocalDate, end: LocalDate): String {
            if (d == end) return "今天"
            return "%d/%02d".format(d.monthValue, d.dayOfMonth)
        }

        fun formatDuration(ms: Long): String {
            if (ms <= 0L) return "0 分钟"
            if (ms < TimeUnit.MINUTES.toMillis(1)) return "不足 1 分钟"
            val totalMin = TimeUnit.MILLISECONDS.toMinutes(ms)
            if (totalMin < 60) return "${totalMin} 分钟"
            val h = totalMin / 60
            val m = totalMin % 60
            return if (m == 0L) "${h} 小时" else "${h} 小时 ${m} 分钟"
        }

        fun formatDurationShort(ms: Long): String {
            if (ms <= 0L) return ""
            if (ms < TimeUnit.MINUTES.toMillis(1)) return "<1m"
            val totalMin = TimeUnit.MILLISECONDS.toMinutes(ms)
            if (totalMin < 60) return "${totalMin}m"
            val h = totalMin / 60
            val m = totalMin % 60
            return if (m == 0L) "${h}h" else "${h}h${m}m"
        }

        fun formatWords(n: Int): String = "${n} 词"
    }
}
