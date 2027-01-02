package io.github.aedev.flow.data.liuguang

import io.github.aedev.flow.data.model.Video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HotGrowthSupplyTest {
    private val now = 1_700_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun video(
        id: String,
        channelId: String,
        title: String = "Some long form video title",
        duration: Int = 900,
        ageDays: Long = 1,
        isShort: Boolean = false,
        category: String? = null,
    ) = Video(
        id = id,
        title = title,
        channelName = "Channel $channelId",
        channelId = channelId,
        thumbnailUrl = "",
        duration = duration,
        viewCount = 0,
        uploadDate = "",
        timestamp = now - ageDays * day,
        timestampIsExact = true,
        category = category,
        isShort = isShort,
    )

    @Test
    fun hotExternalFirstWithHardFiltersAndLanguageSoftCap() {
        val curated =
            (0 until 28).map { i ->
                video("seed$i", "seed-channel-${i / 2}", title = "精选视频标题第${i}期")
            }
        val external =
            (0 until 30).map { i ->
                val zh = i % 2 == 0
                video(
                    "ext$i",
                    "ext-channel-$i",
                    title = if (zh) "外部推荐的中文长视频标题$i" else "External recommended long video $i",
                )
            } + listOf(
                video("ext-short", "ext-s", isShort = true),
                video("ext-too-short", "ext-t", duration = 60),
                video("ext-old", "ext-o", ageDays = 20),
                video("ext-unknown-duration", "ext-u", duration = 0),
            )
        val seedIds = curated.map { it.id }.toSet()
        val items =
            HotFeedFilter.select(curated + external, { v ->
                if (v.id in seedIds) HotSource.CURATED_SEED else HotSource.EXTERNAL_RECOMMENDATION
            }, now)
        // 外部充足时只出外部,精选不进热门;硬过滤条目不出现。
        assertTrue(items.isNotEmpty())
        assertTrue(items.all { it.source == HotSource.EXTERNAL_RECOMMENDATION })
        assertTrue(items.none { it.video.isShort })
        assertTrue(items.none { it.video.id in setOf("ext-short", "ext-too-short", "ext-old", "ext-unknown-duration") })
        val zh = items.count { it.language == PoolLanguage.ZH }
        val en = items.count { it.language == PoolLanguage.EN }
        assertTrue(zh * 5 <= items.size * 3 + 5)
        assertTrue(en * 5 <= items.size * 3 + 5)
    }

    @Test
    fun hotBatchExcludesWatchedAndHomeExposedAndCapsChannel() {
        val candidates =
            (0 until 20).map { i ->
                HotItem(
                    video("c$i", "same-channel", title = "外部中文长视频标题第${i}期"),
                    HotSource.EXTERNAL_RECOMMENDATION,
                )
            } + (0 until 20).map { i ->
                HotItem(
                    video("d$i", "channel-$i", title = "External long video number $i"),
                    HotSource.EXTERNAL_RECOMMENDATION,
                )
            }
        val picked =
            HotFeedFilter.selectBatch(
                candidates = candidates,
                excludedIds = setOf("d0", "d1"),
                displayed = emptyList(),
                targetNew = 30,
                nowMs = now,
            )
        assertTrue(picked.none { it.video.id in setOf("d0", "d1") })
        assertTrue(picked.count { it.video.channelId == "same-channel" } <= 2)
    }

    @Test
    fun curatedFillTopsUpToTwentyWhenExternalBelowThreshold() {
        // 回归：补位候选与首页已曝光同批，排除集只含已看时必须真补上（旧排除集含已曝光恒补 0）。
        val displayed =
            (0 until 6).map { i ->
                HotItem(video("ext$i", "ext-channel-$i"), HotSource.EXTERNAL_RECOMMENDATION)
            }
        val homeKept =
            (0 until 30).map { i ->
                HotItem(
                    video("seed$i", "seed-channel-${i / 5}", title = "精选视频标题第${i}期"),
                    HotSource.CURATED_SEED,
                )
            }
        val fill =
            HotFeedFilter.curatedFill(
                curated = homeKept,
                excludedIds = setOf("seed0"),
                displayed = displayed,
                cap = 20 - displayed.size,
                nowMs = now,
            )
        assertEquals(14, fill.size)
        assertTrue(fill.none { it.video.id == "seed0" })
        assertEquals(20, displayed.size + fill.size)
    }

    @Test
    fun hotQueryPoolRotatesAndCacheCodecRoundTrips() {
        assertEquals(14, HotQueryPool.zh.size)
        assertEquals(14, HotQueryPool.en.size)
        val day1 = HotQueryPool.rotated(100).map { it.query }
        val day2 = HotQueryPool.rotated(101).map { it.query }
        assertEquals(day1.toSet(), day2.toSet())
        assertTrue(day1 != day2)
        val item =
            HotItem(
                video("x1", "chan", title = "外部中文长视频标题"),
                HotSource.EXTERNAL_RECOMMENDATION,
                PoolLanguage.ZH,
                "港澳台·新闻",
            )
        val decoded = HotCacheCodec.decode(HotCacheCodec.encode(listOf(item), 123L))
        assertEquals(123L, decoded?.first)
        assertEquals("x1", decoded?.second?.firstOrNull()?.video?.id)
        assertEquals("港澳台·新闻", decoded?.second?.firstOrNull()?.sourceLabel)
    }

    @Test
    fun growthCardsMergeEvidenceAndObserveSeeds() {
        val evidence =
            listOf(
                GrowthEvidence("e1", "zh-xiaolin", "candidate-a", GrowthSignal.COLLABORATION, now, true),
                GrowthEvidence("e2", "en-coldfusion", "candidate-a", GrowthSignal.EXPLICIT_RECOMMENDATION, now, true),
                GrowthEvidence("e3", "zh-xiaolin", "zh-banfo", GrowthSignal.COLLABORATION, now, true),
            )
        val cards = GrowthSupply.cards(evidence, now)
        val candidate = cards.first { it.targetChannelKey == "candidate-a" }
        assertTrue(candidate.trialEligible)
        assertEquals(2, candidate.formalAuthorCount)
        assertEquals(listOf("zh-xiaolin", "en-coldfusion").toSet(), candidate.sourceChannelKeys.toSet())
        // 已是正式池者不进候选；观察种子（含不良林）垫后供数。
        assertTrue(cards.none { it.targetChannelKey == "zh-banfo" })
        assertTrue(cards.any { it.targetChannelKey == "obs-bulianglin" && it.observeSeed })
        assertEquals(1, GrowthSupply.trialCards(cards, totalShown = 24).size)
    }
}
