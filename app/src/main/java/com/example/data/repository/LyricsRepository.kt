package com.example.data.repository

import com.example.data.local.CachedLyricsEntity
import com.example.data.local.LyricsDao
import com.example.data.model.LyricLine
import com.example.data.model.LyricsFormat
import com.example.data.model.TrackLyrics
import com.example.data.parser.LrcParser
import com.example.data.remote.LrclibApi
import com.example.data.remote.LrclibClient
import com.example.data.remote.LrclibTrackDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.math.abs

sealed interface LyricsFetchResult {
    data class Success(val lyrics: TrackLyrics) : LyricsFetchResult
    data class NotFound(val message: String? = null) : LyricsFetchResult
}

class LyricsRepository(
    private val dao: LyricsDao,
    private val api: LrclibApi = LrclibClient.api,
) {
    val cachedLibrary: Flow<List<TrackLyrics>> = dao.observeAll().map { entities ->
        entities
            .filter { !it.syncedLrc.isNullOrBlank() || !it.plainLyrics.isNullOrBlank() || it.instrumental }
            .map { it.toDomain() }
    }

    suspend fun getLyricsForTrack(
        rawTitle: String,
        rawArtist: String,
        albumName: String = "",
        durationMs: Long = 0L,
        forceRefresh: Boolean = false,
    ): LyricsFetchResult = withContext(Dispatchers.IO) {
        val cleanTitle = LrcParser.cleanTrackTitle(rawTitle)
        val cleanArtist = rawArtist.trim()
        if (cleanTitle.isBlank()) return@withContext LyricsFetchResult.NotFound()

        val key = LrcParser.buildTrackKey(cleanTitle, cleanArtist)

        // 1. Check Room cache first unless user explicitly requested refresh
        if (!forceRefresh) {
            val cached = dao.getByKey(key)
            if (cached != null) {
                val ageMs = System.currentTimeMillis() - cached.lastUpdatedMs
                val hasContent = !cached.syncedLrc.isNullOrBlank() || !cached.plainLyrics.isNullOrBlank() || cached.instrumental
                // Cache hits are durable; cache misses expire after 6 hours
                if (hasContent || ageMs < 6 * 60 * 60 * 1000L) {
                    return@withContext if (hasContent) {
                        LyricsFetchResult.Success(cached.toDomain())
                    } else {
                        LyricsFetchResult.NotFound()
                    }
                }
            }
        }

        // 2. Query LRCLIB exact endpoint
        val durationSec = if (durationMs > 0L) (durationMs / 1000L).toInt() else null
        try {
            val exactResp = api.getLyrics(
                trackName = cleanTitle,
                artistName = cleanArtist,
                albumName = albumName.takeIf { it.isNotBlank() },
                durationSeconds = durationSec,
            )
            if (exactResp.isSuccessful) {
                val dto = exactResp.body()
                if (dto != null && dto.hasUsableLyrics()) {
                    val domain = dto.toDomain(fallbackKey = key, fallbackTitle = cleanTitle, fallbackArtist = cleanArtist)
                    dao.upsert(domain.toEntity())
                    return@withContext LyricsFetchResult.Success(domain)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            // Fall through to search endpoint before giving up
        }

        // 3. Fallback search query (handles slight title/artist formatting differences)
        try {
            val query = listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" ")
            val candidates = api.searchLyrics(query = query)
            val best = pickBestMatch(candidates, durationSec)
            if (best != null) {
                val domain = best.toDomain(fallbackKey = key, fallbackTitle = cleanTitle, fallbackArtist = cleanArtist)
                dao.upsert(domain.toEntity())
                return@withContext LyricsFetchResult.Success(domain)
            }
            // Cache negative lookup so we don't spam the API every tick
            dao.upsert(
                CachedLyricsEntity(
                    trackKey = key,
                    trackName = cleanTitle,
                    artistName = cleanArtist,
                    albumName = albumName,
                    durationMs = durationMs,
                    syncedLrc = null,
                    plainLyrics = null,
                    instrumental = false,
                    lastUpdatedMs = System.currentTimeMillis(),
                )
            )
            LyricsFetchResult.NotFound()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            LyricsFetchResult.NotFound(message = e.localizedMessage ?: "Unable to reach lyrics service")
        }
    }

    suspend fun searchTracks(query: String): Result<List<TrackLyrics>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext Result.success(emptyList())
        try {
            val results = api.searchLyrics(query = trimmed)
                .filter { it.hasUsableLyrics() }
                .sortedByDescending { !it.syncedLyrics.isNullOrBlank() }
                .map { dto ->
                    val title = dto.trackName.orEmpty().ifBlank { trimmed }
                    val artist = dto.artistName.orEmpty()
                    dto.toDomain(
                        fallbackKey = LrcParser.buildTrackKey(title, artist),
                        fallbackTitle = title,
                        fallbackArtist = artist,
                    )
                }
            Result.success(results)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveTrack(track: TrackLyrics) = withContext(Dispatchers.IO) {
        dao.upsert(track.copy(lastUpdatedMs = System.currentTimeMillis()).toEntity())
    }

    suspend fun deleteTrack(key: String) = withContext(Dispatchers.IO) {
        dao.deleteByKey(key)
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        dao.clearAll()
    }

    private fun pickBestMatch(candidates: List<LrclibTrackDto>, targetDurationSec: Int?): LrclibTrackDto? {
        val usable = candidates.filter { it.hasUsableLyrics() }
        if (usable.isEmpty()) return null
        return usable.minWithOrNull(
            compareBy<LrclibTrackDto>(
                { if (!it.syncedLyrics.isNullOrBlank()) 0 else 1 },
                {
                    if (targetDurationSec != null && it.duration != null) {
                        abs(it.duration.toInt() - targetDurationSec)
                    } else 0
                },
            )
        )
    }

    private fun LrclibTrackDto.hasUsableLyrics(): Boolean =
        instrumental == true || !syncedLyrics.isNullOrBlank() || !plainLyrics.isNullOrBlank()

    private fun LrclibTrackDto.toDomain(
        fallbackKey: String,
        fallbackTitle: String,
        fallbackArtist: String,
    ): TrackLyrics {
        val syncedLines = LrcParser.parseSyncedLrc(syncedLyrics)
        val plainLines = LrcParser.parsePlainLyrics(plainLyrics)
        val isInst = instrumental == true
        val format = when {
            syncedLines.isNotEmpty() -> LyricsFormat.SYNCED
            isInst -> LyricsFormat.INSTRUMENTAL
            plainLines.isNotEmpty() -> LyricsFormat.PLAIN
            else -> LyricsFormat.NONE
        }
        val safeDurationMs = duration?.takeIf { it.isFinite() && it >= 0.0 }?.times(1000.0)?.toLong() ?: 0L
        return TrackLyrics(
            key = fallbackKey,
            trackName = trackName?.takeIf { it.isNotBlank() } ?: fallbackTitle,
            artistName = artistName?.takeIf { it.isNotBlank() } ?: fallbackArtist,
            albumName = albumName.orEmpty(),
            durationMs = safeDurationMs,
            syncedLrc = syncedLyrics,
            plainLyrics = plainLyrics,
            lines = if (syncedLines.isNotEmpty()) syncedLines else plainLines,
            instrumental = isInst,
            format = format,
            lastUpdatedMs = System.currentTimeMillis(),
        )
    }

    private fun CachedLyricsEntity.toDomain(): TrackLyrics {
        val syncedLines = LrcParser.parseSyncedLrc(syncedLrc)
        val plainLines = LrcParser.parsePlainLyrics(plainLyrics)
        val format = when {
            syncedLines.isNotEmpty() -> LyricsFormat.SYNCED
            instrumental -> LyricsFormat.INSTRUMENTAL
            plainLines.isNotEmpty() -> LyricsFormat.PLAIN
            else -> LyricsFormat.NONE
        }
        return TrackLyrics(
            key = trackKey,
            trackName = trackName,
            artistName = artistName,
            albumName = albumName,
            durationMs = durationMs,
            syncedLrc = syncedLrc,
            plainLyrics = plainLyrics,
            lines = if (syncedLines.isNotEmpty()) syncedLines else plainLines,
            instrumental = instrumental,
            format = format,
            lastUpdatedMs = lastUpdatedMs,
        )
    }

    private fun TrackLyrics.toEntity(): CachedLyricsEntity = CachedLyricsEntity(
        trackKey = key,
        trackName = trackName,
        artistName = artistName,
        albumName = albumName,
        durationMs = durationMs,
        syncedLrc = syncedLrc,
        plainLyrics = plainLyrics,
        instrumental = instrumental,
        lastUpdatedMs = lastUpdatedMs,
    )

    companion object {
        /**
         * Clearly-labeled built-in preview track so users testing on a fresh device
         * or emulator without Spotify/YouTube Music can test widget line sync & styling immediately.
         */
        fun buildDemoPreviewTrack(): TrackLyrics {
            val lrc = """
                [00:00.00]Turn the static down, let the skyline glow
                [00:04.20]Every chord hangs warm in the evening slow
                [00:08.60]Needle hits the groove on a midnight run
                [00:13.10]Painting silver lines till the chorus comes
                [00:17.50]Keep the rhythm close right beneath your thumb
                [00:22.00]Words rise up in time with the beating drum
                [00:26.40]Golden hour fades to an indigo frame
                [00:31.00]Every single verse calls the night by name
                [00:35.60]Spin it back around when the bridge breaks free
                [00:40.20]Lyrics on the glass where your eyes can see
                [00:44.80]Hold the final note till the room goes bright
                [00:49.50]Dancing with the words in the quiet light
            """.trimIndent()
            val lines = LrcParser.parseSyncedLrc(lrc)
            return TrackLyrics(
                key = "preview::midnight_signal",
                trackName = "Midnight Signal (Preview)",
                artistName = "VerseBar Soundcheck",
                albumName = "Widget Preview Session",
                durationMs = 54_000L,
                syncedLrc = lrc,
                plainLyrics = lines.joinToString("\n") { it.text },
                lines = lines,
                instrumental = false,
                format = LyricsFormat.SYNCED,
                isPreviewSample = true,
            )
        }

        fun getLinesSafe(lyrics: TrackLyrics?): List<LyricLine> = lyrics?.lines ?: emptyList()
    }
}
