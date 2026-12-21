package com.example.data.parser

import com.example.data.model.LyricLine
import java.util.Locale

object LrcParser {
    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun parseSyncedLrc(raw: String?): List<LyricLine> {
        if (raw.isNullOrBlank()) return emptyList()
        val parsed = mutableListOf<LyricLine>()

        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach

            val matches = TIMESTAMP_REGEX.findAll(trimmed).toList()
            if (matches.isEmpty()) return@forEach

            val text = trimmed.replace(TIMESTAMP_REGEX, "").trim()
            if (text.isEmpty()) return@forEach

            matches.forEach { match ->
                val minutes = match.groupValues[1].toLongOrNull() ?: return@forEach
                val seconds = match.groupValues[2].toLongOrNull() ?: return@forEach
                val fracRaw = match.groupValues[3]
                val millis = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val totalMs = minutes * 60_000L + seconds * 1_000L + millis
                parsed.add(LyricLine(timestampMs = totalMs, text = text))
            }
        }

        return parsed.sortedBy { it.timestampMs }
    }

    fun parsePlainLyrics(raw: String?): List<LyricLine> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapIndexed { index, text -> LyricLine(timestampMs = index * 1000L, text = text) }
            .toList()
    }

    fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var low = 0
        var high = lines.lastIndex
        var result = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timestampMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    fun formatTime(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L)) / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%d:%02d", minutes, seconds)
    }

    fun buildTrackKey(title: String, artist: String): String {
        val cleanTitle = normalizePart(title)
        val cleanArtist = normalizePart(artist)
        return "$cleanArtist::$cleanTitle"
    }

    fun cleanTrackTitle(title: String): String {
        // Strip common streaming noise like "(Remastered 2020)" or "[Official Video]"
        return title
            .replace(Regex("""\s*[\(\[](?:official|remaster(?:ed)?|lyric|audio|video|hd|4k|feat\.?[^)\]]*)[^)\]]*[\)\]]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+-\s+(?:remaster(?:ed)?|single|radio edit|live).*$""", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifEmpty { title.trim() }
    }

    private fun normalizePart(value: String): String =
        value.lowercase(Locale.US)
            .replace(Regex("""[^a-z0-9\s]"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
}
