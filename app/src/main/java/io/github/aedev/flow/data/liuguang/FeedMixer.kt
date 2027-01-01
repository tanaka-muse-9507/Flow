package io.github.aedev.flow.data.liuguang

enum class VideoKind { SHORT, REGULAR, UNKNOWN }

data class MixCandidate(
    val videoId: String,
    val channelKey: String,
    val language: PoolLanguage,
    val category: PoolCategory,
    val publishedAtMs: Long,
    val kind: VideoKind = VideoKind.REGULAR,
    val growth: Boolean = false,
)

data class MixPolicy(
    val windowSize: Int = 20,
    val maxSameLanguageRun: Int = 3,
    val maxSameCategoryRun: Int = 2,
    val maxPerChannelPerWindow: Int = 2,
    val maxPerChannelFirst12: Int = 1,
    val strictKind: Boolean = true,
)

/**
 * 首页混排：按语言×类别格子配额选片（每 20 条中英 10/10、科技/财经/人文 10/4/6），
 * 格内最新优先；再按新鲜度排序并尽量满足连续性与单人封顶。
 * 硬约束 Shorts=0/去重/五五开：一侧枯竭宁可少出，绝不放宽凑量。
 * 旧贪心只设配额上限会先填满科技/财经、饿死人文格，真实池结构下只出约 12 条。
 */
object FeedMixer {
    fun mix(
        candidates: List<MixCandidate>,
        limit: Int,
        nowMs: Long,
        policy: MixPolicy = MixPolicy(),
    ): List<MixCandidate> {
        if (limit <= 0) return emptyList()
        var pool =
            candidates
                .filter { if (policy.strictKind) it.kind == VideoKind.REGULAR else it.kind != VideoKind.SHORT }
                .distinctBy { it.videoId }
                .sortedByDescending { it.publishedAtMs }
        val bilingual =
            pool.any { it.language == PoolLanguage.ZH } && pool.any { it.language == PoolLanguage.EN }
        val out = mutableListOf<MixCandidate>()
        while (out.size < limit && pool.isNotEmpty()) {
            val size = minOf(policy.windowSize, limit - out.size)
            val (chunk, rest) = mixWindow(pool, size, policy, bilingual)
            if (chunk.isEmpty()) break
            out.addAll(chunk)
            pool = rest
        }
        return out
    }

    private fun mixWindow(
        pool: List<MixCandidate>,
        size: Int,
        policy: MixPolicy,
        bilingual: Boolean,
    ): Pair<List<MixCandidate>, List<MixCandidate>> {
        val zhCount = pool.count { it.language == PoolLanguage.ZH }
        val enCount = pool.size - zhCount
        if (!bilingual) {
            val take = pool.take(size)
            return take to pool.drop(take.size)
        }
        if (zhCount == 0 || enCount == 0) return emptyList<MixCandidate>() to pool
        val perLanguage = minOf(size / 2, zhCount, enCount)
        if (perLanguage <= 0) return emptyList<MixCandidate>() to pool

        val pickedByLanguage =
            PoolLanguage.entries.map { language ->
                pickForLanguage(pool, language, perLanguage, policy)
            }
        val balanced = pickedByLanguage.minOf { it.size }
        if (balanced <= 0) return emptyList<MixCandidate>() to pool
        val selected =
            pickedByLanguage.flatMap { picked ->
                picked.sortedByDescending { it.publishedAtMs }.take(balanced)
            }
        val selectedIds = selected.mapTo(HashSet()) { it.videoId }
        return orderSelected(selected, policy) to pool.filterNot { it.videoId in selectedIds }
    }

    /** 格子配额：每语言内科技约半、财经约五分之一、人文补足；格内缺货用同语言其他类别回填。 */
    private fun pickForLanguage(
        pool: List<MixCandidate>,
        language: PoolLanguage,
        perLanguage: Int,
        policy: MixPolicy,
    ): List<MixCandidate> {
        val techQuota = Math.round(perLanguage * 0.5f)
        val financeQuota = Math.round(perLanguage * 0.2f)
        val quotas =
            mapOf(
                PoolCategory.TECH to techQuota,
                PoolCategory.FINANCE to financeQuota,
                PoolCategory.HUMANITIES to perLanguage - techQuota - financeQuota,
            )
        val picked = mutableListOf<MixCandidate>()
        val channelCounts = mutableMapOf<String, Int>()

        fun tryPick(candidate: MixCandidate): Boolean {
            if (candidate.language != language || candidate in picked) return false
            val count = channelCounts[candidate.channelKey] ?: 0
            if (count >= policy.maxPerChannelPerWindow) return false
            picked.add(candidate)
            channelCounts[candidate.channelKey] = count + 1
            return true
        }

        for ((category, quota) in quotas) {
            var taken = 0
            for (candidate in pool) {
                if (taken >= quota) break
                if (candidate.category == category && tryPick(candidate)) taken++
            }
        }
        for (candidate in pool) {
            if (picked.size >= perLanguage) break
            tryPick(candidate)
        }
        return picked
    }

    /** 排序只影响顺序不影响配额：连续性/前 12 单人封顶尽量满足，无解时逐级放宽排序约束。 */
    private fun orderSelected(
        selected: List<MixCandidate>,
        policy: MixPolicy,
    ): List<MixCandidate> {
        val remaining = selected.sortedByDescending { it.publishedAtMs }.toMutableList()
        val ordered = mutableListOf<MixCandidate>()
        val channelCounts = mutableMapOf<String, Int>()

        fun runLength(match: (MixCandidate) -> Boolean): Int {
            var run = 0
            for (item in ordered.asReversed()) {
                if (!match(item)) break
                run++
            }
            return run
        }

        while (remaining.isNotEmpty()) {
            var pick: MixCandidate? = null
            for (relax in 0..3) {
                pick =
                    remaining.firstOrNull { candidate ->
                        val channelOk =
                            relax >= 3 ||
                                ordered.size >= 12 ||
                                (channelCounts[candidate.channelKey] ?: 0) < policy.maxPerChannelFirst12
                        val languageOk =
                            relax >= 2 ||
                                runLength { it.language == candidate.language } < policy.maxSameLanguageRun
                        val categoryOk =
                            relax >= 1 ||
                                runLength { it.category == candidate.category } < policy.maxSameCategoryRun
                        channelOk && languageOk && categoryOk
                    }
                if (pick != null) break
            }
            val chosen = pick ?: remaining.first()
            remaining.remove(chosen)
            ordered.add(chosen)
            channelCounts[chosen.channelKey] = (channelCounts[chosen.channelKey] ?: 0) + 1
        }
        return ordered
    }
}
