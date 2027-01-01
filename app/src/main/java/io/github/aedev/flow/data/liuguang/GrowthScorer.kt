package io.github.aedev.flow.data.liuguang

enum class GrowthSignal(val points: Int) {
    COLLABORATION(5),
    POST_SHARE(5),
    EXPLICIT_RECOMMENDATION(4),
    CURATED_PLAYLIST(3),
    FEATURED_CHANNEL(3),
    SEMANTIC_REFERENCE(2),
    BARE_LINK(1),
    SPONSORED_OR_MATERIAL(0),
}

data class GrowthEvidence(
    val evidenceId: String,
    val sourceChannelKey: String,
    val targetChannelKey: String,
    val signal: GrowthSignal,
    val observedAtMs: Long,
    val sourceIsFormal: Boolean,
)

data class GrowthVerdict(
    val targetChannelKey: String,
    val score: Int,
    val formalAuthorCount: Int,
    val trialEligible: Boolean,
)

/** 生长评分：120天窗、证据去重、同作者对同目标封顶6、仅正式池计分、试投≥7且≥2正式作者。 */
object GrowthScorer {
    const val WINDOW_MS: Long = 120L * 24 * 60 * 60 * 1000
    const val PER_AUTHOR_CAP: Int = 6
    const val TRIAL_MIN_SCORE: Int = 7
    const val TRIAL_MIN_AUTHORS: Int = 2

    fun score(
        evidence: List<GrowthEvidence>,
        nowMs: Long,
    ): List<GrowthVerdict> {
        val fresh =
            evidence
                .filter { it.sourceIsFormal && it.signal.points > 0 }
                .filter { nowMs - it.observedAtMs in 0..WINDOW_MS }
                .distinctBy { it.evidenceId }
        return fresh
            .groupBy { it.targetChannelKey }
            .map { (target, items) ->
                val perAuthor =
                    items.groupBy { it.sourceChannelKey }.mapValues { (_, authorItems) ->
                        authorItems.sumOf { it.signal.points }.coerceAtMost(PER_AUTHOR_CAP)
                    }
                val total = perAuthor.values.sum()
                GrowthVerdict(
                    targetChannelKey = target,
                    score = total,
                    formalAuthorCount = perAuthor.size,
                    trialEligible = total >= TRIAL_MIN_SCORE && perAuthor.size >= TRIAL_MIN_AUTHORS,
                )
            }
            .sortedByDescending { it.score }
    }

    /** 试投配额跨页累计：初期1/12，成熟上限1/8；配额是上限不保底。 */
    fun trialSlots(
        totalShown: Int,
        mature: Boolean = false,
    ): Int = if (mature) totalShown / 8 else totalShown / 12
}
