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
    fun hotCapsExternalAtThirtyPercentAndFilters() {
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
        val externalPicked = items.filter { it.source == HotSource.EXTERNAL_RECOMMENDATION }
        assertTrue(items.size <= 40)
        assertTrue(externalPicked.size * 10 <= items.size * 3)
        assertTrue(items.none { it.video.isShort })
        assertTrue(externalPicked.none { it.video.id.startsWith("ext-") && it.video.id.length > 7 })
        val zh = externalPicked.count { it.language == PoolLanguage.ZH }
        val en = externalPicked.count { it.language == PoolLanguage.EN }
        assertTrue(zh * 5 >= externalPicked.size * 2)
        assertTrue(en * 5 >= externalPicked.size * 2)
    }

    @Test
    fun hotWithoutCuratedShowsNoExternal() {
        val external = (0 until 10).map { video("ext$it", "c$it") }
        val items = HotFeedFilter.select(external, { HotSource.EXTERNAL_RECOMMENDATION }, now)
        assertTrue(items.isEmpty())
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
