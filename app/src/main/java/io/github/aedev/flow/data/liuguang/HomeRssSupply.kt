package io.github.aedev.flow.data.liuguang

import android.util.Log
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.subscriptions.ChannelRssClient
import io.github.aedev.flow.data.subscriptions.ChannelRssFeed
import io.github.aedev.flow.innertube.YouTube
import io.github.aedev.flow.utils.PerformanceDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

data class HomeRssSupplyResult(
    val videos: List<Video>,
    val attemptedChannels: Int,
    val resolvedChannels: Int,
    val fetchedChannels: Int,
    val candidateCount: Int,
    val zhCount: Int,
    val enCount: Int,
    val failedChannels: Int,
) {
    companion object {
        val EMPTY =
            HomeRssSupplyResult(
                videos = emptyList(),
                attemptedChannels = 0,
                resolvedChannels = 0,
                fetchedChannels = 0,
                candidateCount = 0,
                zhCount = 0,
                enCount = 0,
                failedChannels = 0,
            )
    }
}

/**
 * 流光预制池的 Home RSS 供给:只取 [SeedPool.supplyReady](正式池且身份已核),
 * 每频道读 YouTube RSS,经 [FeedMixer] 每 20 条中英 10/10、最新优先混排。
 * 单频道失败隔离;空结果不缓存,免得一轮网络抖动毒化供给。
 */
@Singleton
class HomeRssSupply internal constructor(
    private val resolveChannelId: suspend (String) -> String?,
    private val fetchFeed: suspend (String) -> Result<ChannelRssFeed>,
    private val now: () -> Long = { System.currentTimeMillis() },
    private val dispatcher: CoroutineDispatcher = PerformanceDispatcher.networkIO,
    private val log: (String) -> Unit = { Log.d(TAG, it) },
) {
    @Inject
    constructor(
        rssClient: ChannelRssClient,
    ) : this(
        resolveChannelId = { handle ->
            YouTube.resolveChannelId("https://www.youtube.com/$handle").getOrNull()
        },
        fetchFeed = rssClient::fetch,
    )

    private data class CachedSupply(
        val result: HomeRssSupplyResult,
        val cachedAtMs: Long,
    )

    private val resolvedChannelIds = ConcurrentHashMap<String, String>()
    private val resolveFailureTimes = ConcurrentHashMap<String, Long>()
    private val supplyMutex = Mutex()
    private val channelSemaphore = Semaphore(MAX_CONCURRENT_CHANNELS)

    @Volatile
    private var cachedSupply: CachedSupply? = null

    suspend fun supply(limit: Int = DEFAULT_LIMIT): HomeRssSupplyResult {
        if (limit <= 0) return HomeRssSupplyResult.EMPTY
        if (limit != DEFAULT_LIMIT) return loadSupply(limit)
        validCachedSupply()?.let { return it }
        return supplyMutex.withLock {
            validCachedSupply()?.let { return@withLock it }
            val result = loadSupply(limit)
            if (result.videos.isNotEmpty()) {
                cachedSupply = CachedSupply(result = result, cachedAtMs = now())
            }
            result
        }
    }

    private fun validCachedSupply(): HomeRssSupplyResult? {
        val cached = cachedSupply ?: return null
        val ageMs = now() - cached.cachedAtMs
        return cached.result.takeIf { ageMs in 0L until SUPPLY_CACHE_TTL_MS }
    }

    private suspend fun loadSupply(limit: Int): HomeRssSupplyResult {
        val seeds = stratifiedSeedOrder(SeedPool.supplyReady)
        val nowMs = now()
        val candidates = ConcurrentLinkedQueue<Pair<MixCandidate, Video>>()
        val resolvedChannels = AtomicInteger()
        val fetchedChannels = AtomicInteger()
        val failedChannels = AtomicInteger()

        // 超时只停等,不丢已收集到的频道。
        withTimeoutOrNull(SUPPLY_TIMEOUT_MS) {
            withContext(dispatcher) {
                coroutineScope {
                    seeds.forEach { seed ->
                        launch {
                            channelSemaphore.withPermit {
                                try {
                                    val channelId = resolveSeedChannelId(seed)
                                    if (channelId == null) {
                                        failedChannels.incrementAndGet()
                                        return@withPermit
                                    }
                                    resolvedChannels.incrementAndGet()
                                    val feed = fetchFeed(channelId).getOrThrow()
                                    fetchedChannels.incrementAndGet()
                                    candidates.addAll(
                                        candidateVideos(
                                            seed = seed,
                                            channelId = channelId,
                                            feed = feed,
                                            nowMs = nowMs,
                                        ),
                                    )
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    failedChannels.incrementAndGet()
                                }
                            }
                        }
                    }
                }
            }
        }

        val collected = candidates.toList()
        val (videos, languageCounts) =
            assemble(
                candidates = collected,
                limit = limit,
                nowMs = nowMs,
            )
        val (zhCount, enCount) = languageCounts
        val result =
            HomeRssSupplyResult(
                videos = videos,
                attemptedChannels = seeds.size,
                resolvedChannels = resolvedChannels.get(),
                fetchedChannels = fetchedChannels.get(),
                candidateCount = collected.size,
                zhCount = zhCount,
                enCount = enCount,
                failedChannels = failedChannels.get(),
            )
        log(
            "attempted=${result.attemptedChannels} resolved=${result.resolvedChannels} " +
                "fetched=${result.fetchedChannels} failed=${result.failedChannels} " +
                "candidates=${result.candidateCount} videos=${result.videos.size} " +
                "zh=${result.zhCount} en=${result.enCount}",
        )
        return result
    }

    private suspend fun resolveSeedChannelId(seed: SeedChannel): String? {
        seed.channelId?.takeIf { it.isNotBlank() }?.let { return it }
        val handle = seed.handle?.takeIf { it.isNotBlank() } ?: return null
        resolvedChannelIds[handle]?.let { return it }
        val failedAtMs = resolveFailureTimes[handle]
        if (failedAtMs != null && now() - failedAtMs in 0L until RESOLVE_COOLDOWN_MS) {
            return null
        }
        val channelId =
            try {
                withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
                    resolveChannelId(handle)
                }?.takeIf { it.isNotBlank() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        if (channelId == null) {
            resolveFailureTimes[handle] = now()
            return null
        }
        resolvedChannelIds[handle] = channelId
        resolveFailureTimes.remove(handle)
        return channelId
    }

    internal fun candidateVideos(
        seed: SeedChannel,
        channelId: String,
        feed: ChannelRssFeed,
        nowMs: Long,
    ): List<Pair<MixCandidate, Video>> {
        val maxAgeDays =
            if (seed.lowFrequencyExempt) {
                LOW_FREQUENCY_MAX_AGE_DAYS
            } else {
                DEFAULT_MAX_AGE_DAYS
            }
        val earliestExclusive = nowMs - maxAgeDays * DAY_MS
        val latestInclusive = nowMs + DAY_MS
        val channelName = feed.channelName?.takeIf { it.isNotBlank() } ?: seed.displayName
        return feed.entries
            .asSequence()
            // 只认 link 明说 /watch 的条目:Short 与未知一律不进,宁缺毋滥。
            .filter { entry ->
                entry.isShort == false &&
                    entry.publishedAtMillis > earliestExclusive &&
                    entry.publishedAtMillis <= latestInclusive
            }.sortedByDescending { it.publishedAtMillis }
            .take(MAX_CANDIDATES_PER_CHANNEL)
            .map { entry ->
                val publishedAtMs = entry.publishedAtMillis
                val candidate =
                    MixCandidate(
                        videoId = entry.videoId,
                        channelKey = seed.id,
                        language = seed.language,
                        category = seed.category,
                        publishedAtMs = publishedAtMs,
                        kind = VideoKind.REGULAR,
                    )
                val video =
                    Video(
                        id = entry.videoId,
                        title = entry.title,
                        channelName = channelName,
                        channelId = channelId,
                        thumbnailUrl =
                            entry.thumbnailUrl?.takeIf { it.isNotBlank() }
                                ?: "https://i.ytimg.com/vi/${entry.videoId}/hqdefault.jpg",
                        // RSS 不带时长;0 表示未知,播放时由播放器补齐。
                        duration = 0,
                        viewCount = entry.viewCount,
                        uploadDate =
                            UPLOAD_DATE_FORMATTER.format(
                                Instant.ofEpochMilli(publishedAtMs),
                            ),
                        timestamp = publishedAtMs,
                        timestampIsExact = true,
                        description = entry.description.orEmpty(),
                        isShort = false,
                        channelHandle = seed.handle,
                    )
                candidate to video
            }.toList()
    }

    /**
     * 152 人池抓取顺序按语言×类目交错：供给超时截断时已抓子集仍中英/类目均衡，
     * 不让排在前面的频道长期独占首页供给。
     */
    internal fun stratifiedSeedOrder(seeds: List<SeedChannel>): List<SeedChannel> {
        val buckets =
            seeds.groupBy { it.language to it.category }
                .values
                .map { ArrayDeque(it) }
        val out = ArrayList<SeedChannel>(seeds.size)
        while (out.size < seeds.size) {
            for (bucket in buckets) {
                bucket.removeFirstOrNull()?.let { out.add(it) }
            }
        }
        return out
    }

    internal fun assemble(
        candidates: List<Pair<MixCandidate, Video>>,
        limit: Int,
        nowMs: Long,
    ): Pair<List<Video>, Pair<Int, Int>> {
        if (limit <= 0 || candidates.isEmpty()) {
            return emptyList<Video>() to (0 to 0)
        }
        val videosByCandidate =
            candidates.associate { (candidate, video) ->
                candidate to video
            }
        val mixed =
            FeedMixer.mix(
                candidates = candidates.map { it.first },
                limit = limit,
                nowMs = nowMs,
                policy = MixPolicy(windowSize = MIX_WINDOW_SIZE),
            )
        var zhCount = 0
        var enCount = 0
        val videos =
            mixed.mapNotNull { candidate ->
                val video = videosByCandidate[candidate] ?: return@mapNotNull null
                when (candidate.language) {
                    PoolLanguage.ZH -> zhCount++
                    PoolLanguage.EN -> enCount++
                }
                video
            }
        return videos to (zhCount to enCount)
    }

    private companion object {
        const val TAG = "HomeRssSupply"
        const val DEFAULT_LIMIT = 60 // 首页供货扩
        const val MIX_WINDOW_SIZE = 20
        const val MAX_CONCURRENT_CHANNELS = 8
        const val MAX_CANDIDATES_PER_CHANNEL = 8
        const val DEFAULT_MAX_AGE_DAYS = 90
        const val LOW_FREQUENCY_MAX_AGE_DAYS = 180
        const val DAY_MS = 24L * 60 * 60 * 1000
        const val RESOLVE_TIMEOUT_MS = 6_000L
        const val SUPPLY_TIMEOUT_MS = 15_000L
        const val RESOLVE_COOLDOWN_MS = 6L * 60 * 60 * 1000
        const val SUPPLY_CACHE_TTL_MS = 30L * 60 * 1000

        val UPLOAD_DATE_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC)
    }
}
