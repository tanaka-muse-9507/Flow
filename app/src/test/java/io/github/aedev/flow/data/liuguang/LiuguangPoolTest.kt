package io.github.aedev.flow.data.liuguang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiuguangPoolTest {
    @Test
    fun poolCountsAndIdentity() {
        assertEquals(30, SeedPool.formal.size)
        assertEquals(14, SeedPool.formal.count { it.language == PoolLanguage.ZH })
        assertEquals(16, SeedPool.formal.count { it.language == PoolLanguage.EN })
        assertEquals(3, SeedPool.channels.count { it.tier == PoolTier.OBSERVE })
        assertEquals(SeedPool.channels.size, SeedPool.channels.map { it.id }.distinct().size)
        assertTrue(SeedPool.supplyReady.all { it.identityVerified && it.tier == PoolTier.FORMAL })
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
