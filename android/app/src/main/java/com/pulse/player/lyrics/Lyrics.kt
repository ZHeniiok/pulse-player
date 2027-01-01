package com.pulse.player.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.abs

internal data class TimedWord(
    val startTime: Long,
    val endTime: Long,
    val start: Int,
    val end: Int
)

internal data class Verse(
    val time: Long,
    val text: String,
    val words: List<TimedWord> = emptyList()
) {
    fun activeWord(ms: Long): Int {
        if (words.isEmpty()) return -1
        var lo = 0
        var hi = words.lastIndex
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val word = words[mid]
            when {
                ms < word.startTime -> hi = mid - 1
                ms >= word.endTime -> lo = mid + 1
                else -> return mid
            }
        }
        return -1
    }
}

internal data class Lyrics(val lines: List<Verse>) {
    val timed get() = lines.firstOrNull()?.time?.let { it >= 0 } == true
    fun highlighted(position: Long, advance: Int): Int = active(position + advance)

    fun seekTime(index: Int, advance: Int): Long =
        (lines[index].time - advance).coerceAtLeast(0L)

    fun active(ms: Long): Int {
        if (!timed) return -1
        val i = lines.binarySearchBy(ms) { it.time }
        return if (i >= 0) i else -i - 2
    }

    fun activeWord(position: Long, advance: Int = 0): Int {
        val time = position + advance
        val lineIndex = active(time)
        if (lineIndex !in lines.indices) return -1
        return lines[lineIndex].activeWord(time)
    }

    fun highlightedWord(lineIndex: Int, position: Long, advance: Int): Int {
        if (lineIndex !in lines.indices) return -1
        return lines[lineIndex].activeWord(position + advance)
    }
}

private val stamp = Regex("""\[(\d{1,3}):([0-5]\d)(?:[.:](\d{1,3}))?]""")
private val wordStamp = Regex("""<(\d{1,3}):([0-5]\d)(?:[.:](\d{1,3}))?>""")
private val malformedWordStamp = Regex("""<\d{1,3}:[^>\s]*>?""")

private data class WordMarker(val time: Long, val pos: Int)
private data class ParsedLine(
    val time: Long,
    val text: String,
    val markers: List<WordMarker>,
    val allowWords: Boolean
)

private fun parseTimestampMs(min: String, sec: String, frac: String, offset: Int): Long =
    (min.toLong() * 60000 + sec.toLong() * 1000 + frac.padEnd(3, '0').toInt() - offset).coerceAtLeast(0L)

private fun parseWordBody(rawBody: String, offset: Int): Triple<String, List<WordMarker>, Boolean> {
    val untrimmed = StringBuilder(rawBody.length)
    val markers = mutableListOf<WordMarker>()
    var cursor = 0
    for (match in wordStamp.findAll(rawBody)) {
        if (match.range.first > cursor) {
            untrimmed.append(rawBody, cursor, match.range.first)
        }
        val (min, sec, frac) = match.destructured
        markers.add(WordMarker(parseTimestampMs(min, sec, frac, offset), untrimmed.length))
        cursor = match.range.last + 1
    }
    if (cursor < rawBody.length) {
        untrimmed.append(rawBody, cursor, rawBody.length)
    }

    val hadMalformed = malformedWordStamp.containsMatchIn(untrimmed)
    val cleanedRaw = if (hadMalformed) malformedWordStamp.replace(untrimmed, "") else untrimmed.toString()

    val trimStart = cleanedRaw.indexOfFirst { !it.isWhitespace() }
    if (trimStart == -1) return Triple("", emptyList(), false)
    val trimEnd = cleanedRaw.indexOfLast { !it.isWhitespace() } + 1
    val cleanText = cleanedRaw.substring(trimStart, trimEnd)

    if (hadMalformed || markers.isEmpty()) return Triple(cleanText, emptyList(), false)

    // Reject if visible text appears before the first word marker (would require fabricating timing)
    if (trimStart < markers.first().pos) return Triple(cleanText, emptyList(), false)

    val adjusted = markers.map { marker ->
        WordMarker(marker.time, (marker.pos - trimStart).coerceIn(0, cleanText.length))
    }
    return Triple(cleanText, adjusted, true)
}

private fun buildTimedWords(
    lineTime: Long,
    cleanText: String,
    markers: List<WordMarker>,
    nextLineTime: Long?
): List<TimedWord> {
    if (cleanText.isEmpty() || markers.isEmpty()) return emptyList()
    if (markers.first().time < lineTime) return emptyList()

    // All markers within the line must be strictly increasing
    for (i in 1 until markers.size) {
        if (markers[i].time <= markers[i - 1].time) return emptyList()
    }

    val words = mutableListOf<TimedWord>()
    for (i in markers.indices) {
        val current = markers[i]
        val next = markers.getOrNull(i + 1)
        val rawEnd = next?.pos ?: cleanText.length
        val sliceStart = if (rawEnd > current.pos) {
            (current.pos until rawEnd).firstOrNull { !cleanText[it].isWhitespace() } ?: -1
        } else -1

        if (sliceStart == -1) {
            // Terminal marker (or whitespace-only gap): must not extend past nextLineTime
            if (next == null && nextLineTime != null && current.time > nextLineTime) return emptyList()
            continue
        }

        // A word-starting marker must start strictly before the next line
        if (nextLineTime != null && current.time >= nextLineTime) return emptyList()

        val sliceEnd = (rawEnd - 1 downTo sliceStart).first { !cleanText[it].isWhitespace() } + 1
        val endTime = next?.time ?: nextLineTime ?: Long.MAX_VALUE
        if (endTime <= current.time) return emptyList()

        words.add(TimedWord(current.time, endTime, sliceStart, sliceEnd))
    }
    return words
}

internal fun parseLines(text: String, plain: String = ""): Lyrics {
    val offset = Regex("""(?i)\[offset:([+-]?\d+)]""").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    val parsed = text.lineSequence().flatMap { line ->
        val stamps = stamp.findAll(line).toList()
        if (stamps.isEmpty()) return@flatMap emptySequence()
        val repeated = stamps.size > 1
        val rawBody = stamp.replace(line, "")
        val (cleanText, markers, bodyAllowWords) = parseWordBody(rawBody, offset)
        val allowWords = bodyAllowWords && !repeated
        stamps.asSequence().map {
            val (min, sec, frac) = it.destructured
            ParsedLine(parseTimestampMs(min, sec, frac, offset), cleanText, markers, allowWords)
        }
    }.sortedBy { it.time }.distinctBy { it.time }.toList()

    val lines = parsed.mapIndexed { index, entry ->
        val nextLineTime = if (index + 1 < parsed.size) parsed[index + 1].time else null
        val words = if (entry.allowWords) {
            buildTimedWords(entry.time, entry.text, entry.markers, nextLineTime)
        } else {
            emptyList()
        }
        Verse(entry.time, entry.text, words)
    }
    return Lyrics(if (lines.any { it.text.isNotEmpty() }) lines else
        plain.lines().filter { it.isNotBlank() }.map { Verse(-1, it.trim()) })
}

internal fun metadata(title: String, artist: String): Pair<String,String> {
    val clean = title.replace(Regex("""(?i)\s*[(\[]\s*(?:official\s+)?(?:music video|video|audio|lyrics?|lyric video|visualizer|клип|текст песни|официальный клип)\s*[)\]]"""), "").trim()
    val parts = clean.split(Regex("""\s+[-–—]\s+"""), limit = 2)
    return if (parts.size == 2 && !artist.equals(parts.last(), true)) parts.last().trim() to parts.first().trim()
        else clean to artist.removeSuffix(" - Topic").trim()
}

private fun String.norm() = lowercase().filter { it.isLetterOrDigit() }
private fun JsonObject.field(name: String) = (get(name) as? JsonPrimitive)?.contentOrNull.orEmpty()
internal fun selectLyrics(body: String, title: String, artist: String, duration: Long): Lyrics {
    val candidates = Json.parseToJsonElement(body).jsonArray.filterIsInstance<JsonObject>().mapNotNull { row ->
        if (row.field("trackName").norm() != title.norm()) return@mapNotNull null
        val a = row.field("artistName").norm()
        val b = artist.norm().removeSuffix("vevo")
        if (a.isBlank() || b.isBlank() || (a != b && !(minOf(a.length,b.length) >= 4 &&
                (a.startsWith(b) || b.startsWith(a))))) return@mapNotNull null
        val seconds = row.field("duration").toDoubleOrNull() ?: 0.0
        val gap = if (duration > 0 && seconds > 0) abs(duration/1000.0 - seconds) else 0.0
        val lines = parseLines(row.field("syncedLyrics"),row.field("plainLyrics"))
        if (lines.lines.isEmpty()) return@mapNotNull null
        val usable = if (gap > 6 && lines.timed) Lyrics(lines.lines.map { it.copy(time = -1) }) else lines
        usable to (gap + (if (usable.timed) 0 else 10) + (if (a == b) 0 else 20))
    }
    return candidates.minByOrNull { it.second }?.first ?: Lyrics(emptyList())
}

internal object LyricsStore {
    private val client = OkHttpClient.Builder().callTimeout(14,TimeUnit.SECONDS).build()
    private val lock = Mutex()
    private var retryAt = 0L
    suspend fun load(cache: File, title: String, artist: String, duration: Long): Lyrics = withContext(Dispatchers.IO) {
        lock.withLock {
            val (song, band) = metadata(title,artist)
            val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                .addQueryParameter("track_name",song).addQueryParameter("artist_name",band).build()
            val target = File(cache, "lyrics-" + java.util.UUID.nameUUIDFromBytes(url.toString().toByteArray()))
            if (target.isFile) {
                try { return@withLock selectLyrics(target.readText(),song,band,duration) }
                catch (_: Exception) { target.delete() }
            }
            if (System.currentTimeMillis() < retryAt) throw IOException()
            val req = Request.Builder().url(url)
                .header("User-Agent","PulseClip/1.2.12 (https://github.com/ZHeniiok/pulse-player)").build()
            client.newCall(req).execute().use { res ->
                if (res.code == 429) retryAt = System.currentTimeMillis() +
                    (res.header("Retry-After")?.toLongOrNull() ?: 60).coerceIn(1,86400)*1000
                if (!res.isSuccessful) throw IOException()
                val body = res.peekBody(2L*1024*1024).string()
                val result = selectLyrics(body,song,band,duration)
                if (result.lines.isNotEmpty()) runCatching { target.writeText(body) }
                result
            }
        }
    }
}
