package io.github.aedev.flow.data.liuguang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiuguangPoolTest {
    @Test
    fun poolCountsAndIdentity() {
        assertEquals(152, SeedPool.formal.size)
        assertEquals(76, SeedPool.formal.count { it.language == PoolLanguage.ZH })
        assertEquals(76, SeedPool.formal.count { it.language == PoolLanguage.EN })
        assertEquals(4, SeedPool.channels.count { it.tier == PoolTier.OBSERVE })
        assertEquals(SeedPool.channels.size, SeedPool.channels.map { it.id }.distinct().size)
        assertTrue(SeedPool.supplyReady.all { it.identityVerified && it.tier == PoolTier.FORMAL })
        // 王骁/差评君/漫士沉思录/汤质看本质 handle 待核：占正式名额、不进供给。
        assertEquals(
            setOf("zh-wangxiao", "zh-chaiping", "zh-manshi", "zh-tangzhi"),
            SeedPool.pendingIdentity.map { it.id }.toSet(),
        )
        assertEquals(148, SeedPool.supplyReady.size)
        assertEquals(72, SeedPool.supplyReady.count { it.language == PoolLanguage.ZH })
        assertEquals(76, SeedPool.supplyReady.count { it.language == PoolLanguage.EN })
        assertTrue(SeedPool.observe.any { it.id == "obs-bulianglin" })
        // step12 新增100：channelId 全池无重复（防同一频道双入池）。
        val channelIds = SeedPool.channels.mapNotNull { it.channelId }
        assertEquals(channelIds.size, channelIds.distinct().size)
    }

    @Test
    fun mixerBalancesAndExcludesShorts() {
        val now = 1_000_000_000_000L
        val candidates =
            (0 until 40).map { i ->
                MixCandidate(
                    videoId = "v$i",
                    channelKey = "c$i",
                    language = if (i % 2 == 0) PoolLanguage.ZH else PoolLanguage.EN,
                    category = PoolCategory.entries[i % 3],
                    publishedAtMs = now - i * 1000L,
                    kind = if (i == 0) VideoKind.SHORT else VideoKind.REGULAR,
                )
            }
        val mixed = FeedMixer.mix(candidates, limit = 20, nowMs = now)
        assertEquals(20, mixed.size)
        assertTrue(mixed.none { it.kind == VideoKind.SHORT })
        assertEquals(10, mixed.count { it.language == PoolLanguage.ZH })
        assertEquals(10, mixed.count { it.language == PoolLanguage.EN })
    }

    @Test
    fun mixerEmptyAndSingleLanguage() {
        assertTrue(FeedMixer.mix(emptyList(), 20, 0L).isEmpty())
        val zhOnly =
            (0 until 5).map { i ->
                MixCandidate("v$i", "c$i", PoolLanguage.ZH, PoolCategory.TECH, 1000L - i)
            }
        assertEquals(5, FeedMixer.mix(zhOnly, 20, 1000L).size)
    }

    @Test
    fun mixerTrimsExcessLanguageInsteadOfBreakingBalance() {
        val now = 1_000_000_000_000L
        val zh =
            (0 until 3).map { i ->
                MixCandidate("zh$i", "zc$i", PoolLanguage.ZH, PoolCategory.entries[i % 3], now - i * 1000L)
            }
        val en =
            (0 until 40).map { i ->
                MixCandidate("en$i", "ec$i", PoolLanguage.EN, PoolCategory.entries[i % 3], now - i * 500L)
            }
        val mixed = FeedMixer.mix(zh + en, limit = 20, nowMs = now)
        assertEquals(3, mixed.count { it.language == PoolLanguage.ZH })
        assertEquals(3, mixed.count { it.language == PoolLanguage.EN })
    }

    @Test
    fun mixerFillsFullWindowOnRealPoolShape() {
        val now = 1_000_000_000_000L
        val zhCategories =
            List(6) { PoolCategory.TECH } + List(3) { PoolCategory.FINANCE } +
                List(5) { PoolCategory.HUMANITIES }
        val enCategories =
            List(9) { PoolCategory.TECH } + List(4) { PoolCategory.FINANCE } +
                List(3) { PoolCategory.HUMANITIES }
        val candidates =
            zhCategories.flatMapIndexed { channel, category ->
                (0 until 5).map { entry ->
                    MixCandidate(
                        "zh$channel-$entry",
                        "zc$channel",
                        PoolLanguage.ZH,
                        category,
                        now - (channel * 7 + entry * 131) * 1000L,
                    )
                }
            } +
                enCategories.flatMapIndexed { channel, category ->
                    (0 until 5).map { entry ->
                        MixCandidate(
                            "en$channel-$entry",
                            "ec$channel",
                            PoolLanguage.EN,
                            category,
                            now - (channel * 11 + entry * 149 + 3) * 1000L,
                        )
                    }
                }
        val mixed = FeedMixer.mix(candidates, limit = 20, nowMs = now)
        assertEquals(20, mixed.size)
        assertEquals(10, mixed.count { it.language == PoolLanguage.ZH })
        assertEquals(10, mixed.count { it.language == PoolLanguage.EN })
        assertEquals(10, mixed.count { it.category == PoolCategory.TECH })
        assertEquals(4, mixed.count { it.category == PoolCategory.FINANCE })
        assertEquals(6, mixed.count { it.category == PoolCategory.HUMANITIES })
    }

    @Test
    fun growthTrialNeedsScoreAndTwoAuthors() {
        val now = 1_000_000_000_000L
        val single =
            listOf(
                GrowthEvidence("e1", "a", "t", GrowthSignal.COLLABORATION, now, true),
                GrowthEvidence("e2", "a", "t", GrowthSignal.EXPLICIT_RECOMMENDATION, now, true),
            )
        val verdict = GrowthScorer.score(single, now).single()
        assertEquals(GrowthScorer.PER_AUTHOR_CAP, verdict.score)
        assertFalse(verdict.trialEligible)

        val dual =
            single + GrowthEvidence("e3", "b", "t", GrowthSignal.BARE_LINK, now, true)
        val dualVerdict = GrowthScorer.score(dual, now).single()
        assertEquals(7, dualVerdict.score)
        assertTrue(dualVerdict.trialEligible)
    }

    @Test
    fun growthWindowAndSponsoredExcluded() {
        val now = 1_000_000_000_000L
        val old =
            listOf(
                GrowthEvidence("e1", "a", "t", GrowthSignal.COLLABORATION, now - GrowthScorer.WINDOW_MS - 1, true),
                GrowthEvidence("e2", "b", "t", GrowthSignal.SPONSORED_OR_MATERIAL, now, true),
            )
        assertTrue(GrowthScorer.score(old, now).isEmpty())
        assertEquals(2, GrowthScorer.trialSlots(24))
        assertEquals(3, GrowthScorer.trialSlots(24, mature = true))
    }
}
