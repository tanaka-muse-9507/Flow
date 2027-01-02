package io.github.aedev.flow.data.liuguang

import io.github.aedev.flow.data.subscriptions.ChannelRssEntry
import io.github.aedev.flow.data.subscriptions.ChannelRssFeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class HomeRssSupplyTest {
    @Test
    fun supplyBalancesChineseAndEnglishAndKeepsNewestFirst() =
        runBlocking {
            val result = newSupply().supply(limit = 20)
            assertEquals(SeedPool.supplyReady.size, result.attemptedChannels)
            assertEquals(SeedPool.supplyReady.size, result.resolvedChannels)
            assertEquals(SeedPool.supplyReady.size, result.fetchedChannels)
            assertEquals(0, result.failedChannels)
            assertEquals(20, result.videos.size)
            assertEquals(10, result.zhCount)
            assertEquals(10, result.enCount)
            val ids = result.videos.map { it.id }
            assertEquals(20, ids.distinct().size)
            assertEquals(NEWEST_VIDEO_ID, ids.first())
        }

    @Test
    fun candidateVideosExcludesShortUnknownExpiredAndFutureEntries() {
        val seed = SeedPool.supplyReady.first()
        val channelId = "UC-${seed.handle}"
        val entries =
            listOf(
                entry("regular0001", NOW - DAY_MS, isShort = false),
                entry("short000001", NOW - DAY_MS, isShort = true),
                entry("unknown0001", NOW - DAY_MS, isShort = null),
                entry("expired0001", NOW - 181L * DAY_MS, isShort = false),
                entry("future00001", NOW + 2L * DAY_MS, isShort = false),
            )
        val candidates =
            newSupply().candidateVideos(
                seed = seed,
                channelId = channelId,
                feed = ChannelRssFeed(channelName = channelId, entries = entries),
                nowMs = NOW,
            )
        assertEquals(1, candidates.size)
        assertEquals("regular0001", candidates.single().second.id)
    }

    @Test
    fun supplyResolvesOnlySupplyReadyHandles() =
        runBlocking {
            val resolvedHandles = Collections.synchronizedSet(mutableSetOf<String>())
            val supply =
                newSupply(
                    resolveChannelId = { handle ->
                        resolvedHandles.add(normalizeHandle(handle))
                        "UC-$handle"
                    },
                )
            val result = supply.supply(limit = 20)
            val expectedHandles =
                SeedPool.supplyReady
                    .filter { it.channelId == null }
                    .mapNotNull { it.handle }
                    .map(::normalizeHandle)
                    .toSet()
            assertEquals(SeedPool.supplyReady.size, result.attemptedChannels)
            assertEquals(expectedHandles, resolvedHandles.toSet())
            assertFalse(resolvedHandles.contains(normalizeHandle("AIsuperdomain")))
            assertFalse(resolvedHandles.contains(normalizeHandle("neoexplains")))
        }

    @Test
    fun supplyContinuesAfterResolveAndFetchFailures() =
        runBlocking {
            val resolveFailureHandle = normalizeHandle("lyi")
            val fetchFailureHandle = normalizeHandle("dannydata")
            val supply =
                newSupply(
                    resolveChannelId = { handle ->
                        if (normalizeHandle(handle) == resolveFailureHandle) null else "UC-$handle"
                    },
                    fetchFeed = { channelId ->
                        if (handleFromChannelId(channelId) == fetchFailureHandle) {
                            Result.failure(IllegalStateException("Fake RSS fetch failure"))
                        } else {
                            Result.success(regularFeed(channelId))
                        }
                    },
                )
            val result = supply.supply(limit = 20)
            assertEquals(SeedPool.supplyReady.size, result.attemptedChannels)
            assertEquals(SeedPool.supplyReady.size - 1, result.resolvedChannels)
            assertEquals(SeedPool.supplyReady.size - 2, result.fetchedChannels)
            assertEquals(2, result.failedChannels)
            assertTrue(result.videos.isNotEmpty())
        }

    @Test
    fun supplyDoesNotResolveFailedHandleAgainWithinCooldown() =
        runBlocking {
            val failedResolveCalls = AtomicInteger(0)
            val fetchEnabled = AtomicBoolean(false)
            val failedHandle = normalizeHandle("lyi")
            val supply =
                newSupply(
                    resolveChannelId = { handle ->
                        if (normalizeHandle(handle) == failedHandle) {
                            failedResolveCalls.incrementAndGet()
                            null
                        } else {
                            "UC-$handle"
                        }
                    },
                    fetchFeed = { channelId ->
                        if (fetchEnabled.get()) {
                            Result.success(regularFeed(channelId))
                        } else {
                            Result.failure(IllegalStateException("Fake RSS unavailable"))
                        }
                    },
                )
            // 首轮空结果,避免成功供给的 TTL 缓存掩盖 resolve 冷却。
            assertTrue(supply.supply(limit = 20).videos.isEmpty())
            assertEquals(1, failedResolveCalls.get())
            fetchEnabled.set(true)
            assertTrue(supply.supply(limit = 20).videos.isNotEmpty())
            assertEquals(1, failedResolveCalls.get())
        }

    @Test
    fun supplyDoesNotCacheEmptyResultButCachesSuccessfulResultWithinTtl() =
        runBlocking {
            val fetchEnabled = AtomicBoolean(false)
            val fetchCalls = AtomicInteger(0)
            val supply =
                newSupply(
                    fetchFeed = { channelId ->
                        fetchCalls.incrementAndGet()
                        if (fetchEnabled.get()) {
                            Result.success(regularFeed(channelId))
                        } else {
                            Result.failure(IllegalStateException("Fake RSS unavailable"))
                        }
                    },
                )
            // 缓存只对默认 limit 生效（60），用默认量测空结果不缓存、成功后命中缓存。
            val first = supply.supply(limit = 60)
            assertTrue(first.videos.isEmpty())
            assertEquals(SeedPool.supplyReady.size, first.failedChannels)
            assertEquals(SeedPool.supplyReady.size, fetchCalls.get())
            fetchEnabled.set(true)
            val second = supply.supply(limit = 60)
            assertEquals(60, second.videos.size)
            val secondFetchCount = fetchCalls.get()
            assertTrue(secondFetchCount > SeedPool.supplyReady.size)
            val third = supply.supply(limit = 60)
            assertEquals(secondFetchCount, fetchCalls.get())
            assertEquals(second.videos.map { it.id }, third.videos.map { it.id })
            assertEquals(second.zhCount, third.zhCount)
            assertEquals(second.enCount, third.enCount)
        }

    @Test
    fun stratifiedSeedOrderKeepsTimeoutSubsetBalanced() {
        val ordered = newSupply().stratifiedSeedOrder(SeedPool.supplyReady)
        assertEquals(SeedPool.supplyReady.size, ordered.size)
        assertEquals(SeedPool.supplyReady.map { it.id }.toSet(), ordered.map { it.id }.toSet())
        // 超时只抓到前 48 个时，中英与三类目都已有代表，不偏食。
        val head = ordered.take(48)
        assertTrue(head.count { it.language == PoolLanguage.ZH } in 20..28)
        assertTrue(head.count { it.language == PoolLanguage.EN } in 20..28)
        assertTrue(PoolCategory.entries.all { cat -> head.count { it.category == cat } >= 8 })
    }

    private fun newSupply(
        resolveChannelId: suspend (String) -> String? = { handle -> "UC-$handle" },
        fetchFeed: suspend (String) -> Result<ChannelRssFeed> = { channelId ->
            Result.success(regularFeed(channelId))
        },
    ): HomeRssSupply =
        HomeRssSupply(
            resolveChannelId = resolveChannelId,
            fetchFeed = fetchFeed,
            now = { NOW },
            dispatcher = Dispatchers.Unconfined,
            log = {},
        )

    private fun regularFeed(channelId: String): ChannelRssFeed {
        val seed =
            SeedPool.supplyReady.first { it.channelId == channelId || "UC-${it.handle}" == channelId }
        val sameLanguage = SeedPool.supplyReady.filter { it.language == seed.language }
        val languageIndex = sameLanguage.indexOf(seed)
        // 中文占偶数时间位,英文占奇数时间位,不依赖协程执行顺序。
        val rank = if (seed.language == PoolLanguage.ZH) languageIndex * 2 else languageIndex * 2 + 1
        val channelIndex = SeedPool.supplyReady.indexOf(seed)
        val entries =
            List(3) { entryIndex ->
                val videoId =
                    if (seed.id == "zh-hungyi-lee" && entryIndex == 0) {
                        NEWEST_VIDEO_ID
                    } else {
                        "v" +
                            channelIndex.toString().padStart(6, '0') +
                            entryIndex.toString().padStart(4, '0')
                    }
                val ageMinutes = 1L + entryIndex * 64L + rank.toLong()
                entry(videoId, NOW - ageMinutes * MINUTE_MS, isShort = false)
            }
        return ChannelRssFeed(channelName = channelId, entries = entries)
    }

    private fun entry(
        videoId: String,
        publishedAtMillis: Long,
        isShort: Boolean?,
    ): ChannelRssEntry =
        ChannelRssEntry(
            videoId = videoId,
            title = "Regular long-form video $videoId",
            thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
            publishedAtMillis = publishedAtMillis,
            viewCount = 1000L,
            description = "Deterministic RSS test entry $videoId",
            isShort = isShort,
        )

    private fun handleFromChannelId(channelId: String): String = normalizeHandle(channelId.removePrefix("UC-"))

    private companion object {
        const val NOW = 1_800_000_000_000L
        const val MINUTE_MS = 60_000L
        const val DAY_MS = 86_400_000L
        const val NEWEST_VIDEO_ID = "newest00001"

        fun normalizeHandle(handle: String): String = handle.removePrefix("@").lowercase()

    }
}
