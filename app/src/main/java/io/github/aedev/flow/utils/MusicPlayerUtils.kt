package io.github.aedev.flow.utils

import android.util.Log
import io.github.aedev.flow.FlowApplication
import io.github.aedev.flow.data.local.MusicAudioQuality
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.music.moved.MovedSongs
import io.github.aedev.flow.innertube.models.YouTubeClient
import io.github.aedev.flow.innertube.models.response.PlayerResponse
import io.github.aedev.flow.player.audio.LoudnessGain
import io.github.aedev.flow.player.error.PlayerDiagnostics
import io.github.aedev.flow.player.error.StreamDenialClassifier
import io.github.aedev.flow.player.stream.AccountStreams
import io.github.aedev.flow.player.stream.AudioStreamSelector
import io.github.aedev.flow.player.stream.ClientGateTracker
import io.github.aedev.flow.player.stream.InnerTubeVideoStreamExtractor
import io.github.aedev.flow.player.stream.InnerTubeVideoStreamExtractor.VideoExtractionResult
import io.github.aedev.flow.player.stream.MovedCandidates
import io.github.aedev.flow.player.stream.PlaybackBlockedException
import io.github.aedev.flow.player.stream.VideoUnavailableException
import io.github.aedev.flow.player.stream.selectAudioVariants
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

object MusicPlayerUtils {
    private const val TAG = "MusicPlayerUtils"

    // Request deduplication - prevents duplicate fetches for same video. The key carries the
    // excluded itags: a watchdog re-resolve that must avoid a failed format must never merge
    // into an in-flight request that may still pick that same bad format.
    private val activeRequests = ConcurrentHashMap<String, ActiveRequest>()

    private fun requestKey(
        videoId: String,
        excludedItags: Set<Int>,
    ): String = videoId + "|" + excludedItags.sorted().joinToString(",")

    /** @property hurry completes when somebody waits for the song, rather than warming it ahead of time. */
    private class ActiveRequest {
        val result = CompletableDeferred<Result<PlaybackData>>()
        val hurry = CompletableDeferred<Unit>()
    }

    // A url prefetched before its client was demoted would stall the same way ~30 s in.
    private fun PlaybackData.isFromGatedClient(): Boolean = ClientGateTracker.isGated(StreamDenialClassifier.clientOf(streamUrl))

    // Bounded so a long session does not keep every song's formats; the next-song warm-up only needs the last few.
    private val resultCache = ExpiringLruCache<String, PlaybackData>(RESULT_CACHE_ENTRIES)
    private const val RESULT_CACHE_ENTRIES = 32
    private const val MAX_RESULT_CACHE_TTL_MS = 600_000L // 10 minutes

    // Matches the video player's load budget. The ladder can reach TV_TIZEN, whose remote decoder
    // calls and pre-roll wait have no bound of their own, and an unbounded resolve is a spinner
    // that never turns into an error. This is the budget for the whole resolve, moved-song
    // detours included: per-attempt budgets stacked to minutes of 0:00 buffering.
    private const val RESOLVE_TIMEOUT_MS = 45_000L

    data class PlaybackData(
        val audioConfig: PlayerResponse.PlayerConfig.AudioConfig?,
        val videoDetails: PlayerResponse.VideoDetails?,
        val playbackTracking: PlayerResponse.PlaybackTracking?,
        val format: PlayerResponse.StreamingData.Format,
        val streamUrl: String,
        val streamExpiresInSeconds: Int,
        val usedClient: YouTubeClient,
        val videoFormats: List<PlayerResponse.StreamingData.Format> = emptyList(),
        val audioFormats: List<PlayerResponse.StreamingData.Format> = emptyList(),
    )

    private data class AudioSelectionPreferences(
        val preferredAudioLanguage: String,
        val musicAudioQuality: MusicAudioQuality,
    )

    private suspend fun loadAudioSelectionPreferences(): AudioSelectionPreferences {
        val playerPreferences = PlayerPreferences(FlowApplication.appContext)
        return AudioSelectionPreferences(
            preferredAudioLanguage = playerPreferences.preferredAudioLanguage.first(),
            musicAudioQuality =
                playerPreferences.musicAudioQuality
                    .first()
                    .resolve(onWifi = NetworkState.isOnWifi(FlowApplication.appContext)),
        )
    }

    fun forceRefreshForVideo(videoId: String) {
        Log.d(TAG, "Force refresh requested for $videoId")
        activeRequests.keys.removeAll { it.startsWith("$videoId|") }
        resultCache.remove(videoId)
    }

    fun clearPlaybackCache() {
        resultCache.clear()
        Log.d(TAG, "Cleared all cached playback results")
    }

    fun cachedLoudnessGainDb(videoId: String): Float? {
        val data = resultCache.stored(videoId) ?: return null
        return LoudnessGain.gainDb(data.audioConfig, data.format.loudnessDb, data.format.trackAbsoluteLoudnessLkfs)
    }

    /** The resolved playback of [videoId] while it is still fresh, without waiting on a request. */
    fun cachedPlayback(videoId: String): PlaybackData? =
        resultCache.fresh(videoId)?.takeUnless { it.isFromGatedClient() || !AccountStreams.isUsable(it.streamUrl) }

    /** @param ahead warms a song nobody waits for yet, so the account's better streams may take their time. */
    suspend fun playerResponseForPlayback(
        videoId: String,
        ahead: Boolean = false,
        excludedItags: Set<Int> = emptySet(),
    ): Result<PlaybackData> =
        withContext(Dispatchers.IO) {
            cachedPlayback(videoId)?.takeIf { it.format.itag !in excludedItags }?.let {
                Log.d(TAG, "Returning cached result for $videoId")
                return@withContext Result.success(it)
            }
            resultCache.remove(videoId)

            val key = requestKey(videoId, excludedItags)
            val existingRequest = activeRequests[key]
            if (existingRequest != null && existingRequest.result.isActive) {
                Log.d(TAG, "Reusing existing request for $videoId")
                if (!ahead) existingRequest.hurry.complete(Unit)
                return@withContext existingRequest.result.await()
            }

            val request = ActiveRequest()
            if (!ahead) request.hurry.complete(Unit)
            val deferred = request.result
            val previousRequest = activeRequests.putIfAbsent(key, request)

            if (previousRequest != null && previousRequest.result.isActive) {
                Log.d(TAG, "Another thread started request for $videoId, waiting...")
                if (!ahead) previousRequest.hurry.complete(Unit)
                return@withContext previousRequest.result.await()
            }

            try {
                val result = fetchPlaybackData(videoId, excludedItags) { extractFollowingMove(videoId, request.hurry) }
                deferred.complete(result)

                result.getOrNull()?.let { cache(videoId, it) }

                result
            } catch (e: Exception) {
                val failure = Result.failure<PlaybackData>(e)
                deferred.complete(failure)
                failure
            } finally {
                activeRequests.remove(key, request)
            }
        }

    private fun cache(
        videoId: String,
        data: PlaybackData,
    ) {
        val ttlMs = minOf(data.streamExpiresInSeconds * 1000L - 60_000L, MAX_RESULT_CACHE_TTL_MS).coerceAtLeast(30_000L)
        resultCache.put(videoId, data, ttlMs)
        Log.d(TAG, "Cached result for $videoId, TTL=${ttlMs / 1000}s")
    }

    /**
     * [videoId] from the account alone, to go on with a song whose first part came from there, whatever the quality is
     * now; null when the account cannot give it.
     */
    suspend fun accountPlayback(
        videoId: String,
        excludedItags: Set<Int> = emptySet(),
    ): PlaybackData? =
        withContext(Dispatchers.IO) {
            val streams =
                withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
                    AccountStreams.ask(MovedSongs.knownTarget(videoId) ?: videoId)
                } ?: return@withContext null
            fetchPlaybackData(videoId, excludedItags) { streams }.getOrNull()?.also { cache(videoId, it) }
        }

    /** Whether songs are asked for from the account now: it is ready, and the quality in use is High. */
    suspend fun mayAskAccount(): Boolean =
        AccountStreams.isReady() &&
            loadAudioSelectionPreferences().musicAudioQuality in setOf(MusicAudioQuality.HIGH, MusicAudioQuality.AUTO)

    /**
     * Resolves through the video player's client ladder rather than one of its own, so a client GVS
     * has started refusing (see [ClientGateTracker]) is skipped here too and the attested web path
     * takes over. A separate music ladder that ignored those demotions restarted every song on the
     * refused client and stalled each one ~30 s in.
     */
    private fun resolveFailure(videoId: String): IOException {
        val block = InnerTubeVideoStreamExtractor.blockOf(videoId)
        val refusal = InnerTubeVideoStreamExtractor.refusalOf(videoId)
        return when {
            InnerTubeVideoStreamExtractor.isGone(videoId) -> VideoUnavailableException(videoId, refusal)
            block != null -> IOException("YouTube refused $videoId to this viewer: $block", PlaybackBlockedException(block, refusal))
            else -> IOException("Failed to resolve stream for $videoId after trying all clients")
        }
    }

    /**
     * [videoId]'s audio, or that of the id YouTube Music moved the song to (#2306). The queue keeps
     * [videoId], so likes, history and stats stay on the entry the listener has. A refusal that fits
     * a move but has no same-song target skips at once, like any other unavailable song.
     */
    private suspend fun extractFollowingMove(
        videoId: String,
        hurry: Deferred<Unit>,
    ): VideoExtractionResult {
        // One 45s budget for the whole resolve: extraction, the moved-song lookup
        // (MovedCandidates + MovedSongs.find network calls) and the target extraction
        // all draw from the same deadline, nothing runs past it.
        val deadlineMs = System.currentTimeMillis() + RESOLVE_TIMEOUT_MS
        withinDeadline(videoId, deadlineMs) { MovedSongs.knownTarget(videoId) }?.let { target ->
            extractAudio(target, hurry, deadlineMs)?.let { return it }
            withinDeadline(videoId, deadlineMs) { MovedSongs.forget(videoId) }
        }
        extractAudio(videoId, hurry, deadlineMs)?.let { return it }
        // MovedCandidates.of is a map lookup today; bounding it anyway keeps the
        // whole moved-song detour inside the one resolve budget by construction.
        val candidate =
            withinDeadline(videoId, deadlineMs) { MovedCandidates.of(videoId) }
                ?: throw resolveFailure(videoId)
        withinDeadline(videoId, deadlineMs) { MovedSongs.find(videoId, candidate) }
            ?.let { target -> extractAudio(target, hurry, deadlineMs)?.let { return it } }
        throw if (candidate.labelSafe) {
            VideoUnavailableException(videoId, InnerTubeVideoStreamExtractor.refusalOf(videoId))
        } else {
            resolveFailure(videoId)
        }
    }

    /** [block] bounded by the resolve deadline; expiry is the same timeout the extraction raises. */
    private suspend fun <T> withinDeadline(
        videoId: String,
        deadlineMs: Long,
        block: suspend () -> T,
    ): T {
        val remainingMs = deadlineMs - System.currentTimeMillis()
        if (remainingMs <= 0) throw MusicResolveTimeoutException(videoId, RESOLVE_TIMEOUT_MS)
        return withTimeoutOrNull(remainingMs) { block() }
            ?: throw MusicResolveTimeoutException(videoId, RESOLVE_TIMEOUT_MS)
    }

    private class Attempt(
        val result: VideoExtractionResult?,
    )

    private suspend fun extractAudio(
        videoId: String,
        hurry: Deferred<Unit>,
        deadlineMs: Long,
    ): VideoExtractionResult? {
        val remainingMs = deadlineMs - System.currentTimeMillis()
        if (remainingMs <= 0) throw MusicResolveTimeoutException(videoId, RESOLVE_TIMEOUT_MS)
        val attempt =
            withTimeoutOrNull(remainingMs) {
                Attempt(
                    if (mayAskAccount()) {
                        AccountStreams.resolve(videoId, hurry) { InnerTubeVideoStreamExtractor.extract(videoId, audioOnly = true) }
                    } else {
                        InnerTubeVideoStreamExtractor.extract(videoId, audioOnly = true)
                    },
                )
            } ?: throw MusicResolveTimeoutException(videoId, RESOLVE_TIMEOUT_MS)
        return attempt.result
    }

    private suspend fun fetchPlaybackData(
        videoId: String,
        excludedItags: Set<Int> = emptySet(),
        extract: suspend () -> VideoExtractionResult,
    ): Result<PlaybackData> {
        val startTime = System.currentTimeMillis()
        return runCatching {
            val extraction = extract()
            val prefs = loadAudioSelectionPreferences()
            var format =
                findBestAudioFormat(extraction.audioFormats, prefs, excludedItags)
                    ?: throw IOException("No playable audio format for $videoId via ${extraction.usedClient.clientName}")
            // 取流探活：range 请求验证 URL 真能出数据，403/空响应就换下一个格式，
            // 不把死链交给播放器重试到放弃（刘若英《當愛在靠近》类厂牌曲）。
            val triedItags = mutableSetOf<Int>()
            val firstFormat = format
            while (true) {
                val url = format.url
                if (url.isNullOrEmpty() || probeStreamUrl(url, extraction.usedClient.userAgent)) break
                triedItags += format.itag
                Log.w(TAG, "music probe failed $videoId itag=${format.itag}, trying next format")
                PlayerDiagnostics.logWarning(TAG, "music probe failed $videoId itag=${format.itag}")
                val next = findBestAudioFormat(extraction.audioFormats, prefs, excludedItags + triedItags)
                if (next == null || next.itag in triedItags) {
                    // step13:探活全失败不判死。旧探活裸连无代理、UA 与客户端不符,
                    // googlevideo 全 403,好链被误杀停 0:00。交回最佳格式给播放器
                    // 自身重试/换源链(同路由同请求头),探活只作换格式参考。
                    Log.w(TAG, "music probe all failed $videoId, serving best itag=${firstFormat.itag} unprobed")
                    PlayerDiagnostics.logWarning(TAG, "music probe all failed $videoId, unprobed itag=${firstFormat.itag}")
                    format = firstFormat
                    break
                }
                format = next
            }
            val streamUrl = format.url ?: throw IOException("Audio format ${format.itag} of $videoId has no url")
            val response = extraction.playerResponse

            val message =
                "music resolve OK $videoId in ${System.currentTimeMillis() - startTime}ms " +
                    "via ${extraction.usedClient.clientName} itag=${format.itag}" + if (AccountStreams.owns(streamUrl)) " account" else ""
            Log.i(TAG, message)
            PlayerDiagnostics.logInfo(TAG, message)
            PlaybackData(
                audioConfig = response.playerConfig?.audioConfig,
                videoDetails = response.videoDetails,
                playbackTracking = response.playbackTracking,
                format = format,
                streamUrl = streamUrl,
                streamExpiresInSeconds = response.streamingData?.expiresInSeconds ?: 21600,
                usedClient = extraction.usedClient,
                videoFormats = extraction.videoFormats,
                audioFormats = extraction.audioFormats,
            )
        }.onFailure { e ->
            val message =
                "music resolve FAILED $videoId after ${System.currentTimeMillis() - startTime}ms: " +
                    "${e.javaClass.simpleName}: ${e.message}"
            Log.w(TAG, message)
            PlayerDiagnostics.logWarning(TAG, message)
        }
    }

    private fun findBestAudioFormat(
        formats: List<PlayerResponse.StreamingData.Format>,
        audioPreferences: AudioSelectionPreferences,
        excludedItags: Set<Int> = emptySet(),
    ): PlayerResponse.StreamingData.Format? {
        val usable =
            formats.filter { format -> format.audioTrack?.isAutoDubbed != true && !format.url.isNullOrEmpty() }
        // Excluding failed itags must never leave nothing to play.
        val audioFormats =
            usable
                .filter { it.itag !in excludedItags }
                .ifEmpty { usable }
                .selectAudioVariants()

        if (audioFormats.isEmpty()) {
            Log.d(TAG, "No audio formats found")
            return null
        }

        val preferredFormats = preferredAudioFormats(audioFormats, audioPreferences.preferredAudioLanguage)

        // 备用 itag 降级:主格式已失败时优先换容器(m4a),而不是同族下一个码率再撞同一面墙。
        val fallbackFormats =
            if (excludedItags.isNotEmpty()) {
                preferredFormats.filter { it.mimeType.contains("mp4a") }.ifEmpty { preferredFormats }
            } else {
                preferredFormats
            }
        val bestFormat = selectPreferredMusicFormat(fallbackFormats, audioPreferences.musicAudioQuality)

        Log.d(TAG, "Selected format: ${bestFormat?.mimeType}, bitrate: ${bestFormat?.bitrate}")
        return bestFormat
    }

    private fun selectPreferredMusicFormat(
        formats: List<PlayerResponse.StreamingData.Format>,
        preferredMusicAudioQuality: MusicAudioQuality,
    ): PlayerResponse.StreamingData.Format? {
        if (formats.isEmpty()) return null

        val formatsWithKnownBitrate = formats.filter { it.audioBitrate() > 0 }.ifEmpty { formats }
        return when (preferredMusicAudioQuality) {
            MusicAudioQuality.AUTO,
            MusicAudioQuality.HIGH,
            -> formatsWithKnownBitrate.maxByOrNull { it.audioQualityScore() }

            MusicAudioQuality.MEDIUM -> formatsWithKnownBitrate.minByOrNull { abs(it.audioBitrate() - MEDIUM_BITRATE_TARGET) }

            MusicAudioQuality.LOW -> formatsWithKnownBitrate.minByOrNull { it.audioBitrate() }
        }
    }

    // 不再给 webm/opus 加分：厂牌曲目 opus 流在部分网络/设备上 403 或解码失败，
    // 同码率优先 m4a（itag 140 族）兼容性最好，先出声再谈音质。
    private fun PlayerResponse.StreamingData.Format.audioQualityScore(): Int =
        audioBitrate() + if (mimeType.contains("mp4a")) 10_240 else 0

    private fun PlayerResponse.StreamingData.Format.audioBitrate(): Int = averageBitrate?.takeIf { it > 0 } ?: bitrate

    internal fun preferredAudioFormats(
        formats: List<PlayerResponse.StreamingData.Format>,
        preferredAudioLanguage: String,
    ): List<PlayerResponse.StreamingData.Format> {
        val normalizedPreference = preferredAudioLanguage.trim().lowercase(Locale.ROOT)

        if (normalizedPreference.isBlank() || normalizedPreference == "original") {
            val originals = formats.filter { it.isOriginal }
            if (originals.isNotEmpty()) return originals
            return formats
        }

        val languageMatches =
            formats.filter { format ->
                AudioStreamSelector.languageMatches(format.audioLanguageTag, normalizedPreference)
            }
        if (languageMatches.isNotEmpty()) return languageMatches

        val originals = formats.filter { it.isOriginal }
        if (originals.isNotEmpty()) return originals

        return formats
    }

    private const val MEDIUM_BITRATE_TARGET = 128_000

    /**
     * Range 探活:必须与播放器同路由(应用代理)+同请求头(客户端 UA),
     * 裸连探活在代理网络下全 403 误杀好链(step13 郭静停 0:00)。
     */
    private fun probeStreamUrl(
        url: String,
        userAgent: String,
    ): Boolean =
        runCatching {
            val client =
                io.github.aedev.flow.network.AppProxyManager.buildLive(
                    okhttp3.OkHttpClient
                        .Builder()
                        .connectTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
                        .readTimeout(6, java.util.concurrent.TimeUnit.SECONDS),
                )
            val streamClient = StreamDenialClassifier.clientOf(url)
            val headers =
                io.github.aedev.flow.player.datasource.GoogleVideoRequestPolicy.headers(streamClient) +
                    ("User-Agent" to io.github.aedev.flow.player.datasource.GoogleVideoRequestPolicy.userAgent(streamClient, userAgent))
            val request =
                okhttp3.Request
                    .Builder()
                    .url(url)
                    .header("Range", "bytes=0-1023")
                    .apply { headers.forEach { (k, v) -> header(k, v) } }
                    .build()
            client.newCall(request).execute().use { response ->
                response.code in 200..299 && (response.body?.byteStream()?.read() ?: -1) >= 0
            }
        }.getOrDefault(false)
}

/** The music resolve outlived its budget; the player is told so rather than left buffering. */
class MusicResolveTimeoutException(
    videoId: String,
    timeoutMs: Long,
) : IOException("Resolving $videoId timed out after ${timeoutMs}ms")
