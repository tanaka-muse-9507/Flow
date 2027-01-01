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
 * 首页混排：硬约束 Shorts=0/去重/单人封顶，次硬约束连续语言与类别，
 * 软目标中英5:5、科技财经人文10:4:6、新鲜优先。候选不足少出，绝不放宽凑量。
 */
object FeedMixer {
    fun mix(
        candidates: List<MixCandidate>,
        limit: Int,
        nowMs: Long,
        policy: MixPolicy = MixPolicy(),
    ): List<MixCandidate> {
        if (limit <= 0) return emptyList()
        val pool =
            candidates
                .filter { if (policy.strictKind) it.kind == VideoKind.REGULAR else it.kind != VideoKind.SHORT }
                .distinctBy { it.videoId }
                .sortedByDescending { it.publishedAtMs }
                .toMutableList()
        val out = mutableListOf<MixCandidate>()
        val channelCounts = mutableMapOf<String, Int>()
        while (out.size < limit && pool.isNotEmpty()) {
            val pick =
                pool.firstOrNull { admissible(it, out, channelCounts, policy, relaxed = false) }
                    ?: pool.firstOrNull { admissible(it, out, channelCounts, policy, relaxed = true) }
                    ?: break
            pool.remove(pick)
            out.add(pick)
            channelCounts[pick.channelKey] = (channelCounts[pick.channelKey] ?: 0) + 1
        }
        return out
    }

    private fun admissible(
        candidate: MixCandidate,
        out: List<MixCandidate>,
        channelCounts: Map<String, Int>,
        policy: MixPolicy,
        relaxed: Boolean,
    ): Boolean {
        val count = channelCounts[candidate.channelKey] ?: 0
        val cap = if (out.size < 12) policy.maxPerChannelFirst12 else policy.maxPerChannelPerWindow
        if (count >= cap) return false
        if (!relaxed) {
            if (runLength(out) { it.language == candidate.language } >= policy.maxSameLanguageRun) return false
            if (runLength(out) { it.category == candidate.category } >= policy.maxSameCategoryRun) return false
            if (!withinQuota(candidate, out, policy)) return false
        }
        return true
    }

    private fun runLength(
        out: List<MixCandidate>,
        match: (MixCandidate) -> Boolean,
    ): Int {
        var run = 0
        for (item in out.asReversed()) {
            if (!match(item)) break
            run++
        }
        return run
    }

    /** 当前窗口内语言与类别软配额：中英各半，科技/财经/人文 10/4/6（按20条）。 */
    private fun withinQuota(
        candidate: MixCandidate,
        out: List<MixCandidate>,
        policy: MixPolicy,
    ): Boolean {
        val windowStart = (out.size / policy.windowSize) * policy.windowSize
        val window = out.subList(windowStart, out.size)
        val languageCap = policy.windowSize / 2
        if (window.count { it.language == candidate.language } >= languageCap) return false
        val categoryCap =
            when (candidate.category) {
                PoolCategory.TECH -> policy.windowSize / 2
                PoolCategory.FINANCE -> policy.windowSize / 5
                PoolCategory.HUMANITIES -> policy.windowSize * 3 / 10
            }
        return window.count { it.category == candidate.category } < categoryCap
    }
}
