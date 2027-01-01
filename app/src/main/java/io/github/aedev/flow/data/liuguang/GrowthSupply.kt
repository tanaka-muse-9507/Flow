package io.github.aedev.flow.data.liuguang

/**
 * 推荐页（订阅页 UI）生长池候选创作者卡的数据层供数。
 * 证据由调用方采集（合作/Posts 分享/简介推荐等，见 [GrowthSignal]），
 * 本层只做 [GrowthScorer] 评分聚合与观察池合并，不碰 UI、不持久化。
 */
data class GrowthCandidateCard(
    /** 目标频道键：证据里的 targetChannelKey，或观察池种子 id。 */
    val targetChannelKey: String,
    /** 观察池种子才有展示名/handle；纯证据候选待 UI 层按 channelId/handle 补齐。 */
    val displayName: String? = null,
    val handle: String? = null,
    val channelId: String? = null,
    val score: Int = 0,
    val formalAuthorCount: Int = 0,
    val evidenceCount: Int = 0,
    val latestObservedAtMs: Long = 0,
    /** 试投资格：≥7 分且 ≥2 个正式作者（[GrowthScorer] 口径）。 */
    val trialEligible: Boolean = false,
    /** 指向该候选的正式作者键（去重、按证据新旧），供卡片标注「谁推荐的」。 */
    val sourceChannelKeys: List<String> = emptyList(),
    /** 是否来自观察池种子（如不良林）：进推荐/热门试投、不进首页供给。 */
    val observeSeed: Boolean = false,
)

object GrowthSupply {
    /**
     * 候选卡列表：证据评分卡在前（试投合格优先、分数高优先），
     * 观察池种子（无证据者）垫后，保证推荐页在证据为空时也有观察位供数。
     * 已是正式池的频道不出现在候选里。
     */
    fun cards(
        evidence: List<GrowthEvidence>,
        nowMs: Long,
        observeSeeds: List<SeedChannel> = SeedPool.observe,
    ): List<GrowthCandidateCard> {
        val formalKeys = SeedPool.formal.mapTo(HashSet()) { it.id }
        val fresh =
            evidence
                .filter { it.sourceIsFormal && it.signal.points > 0 }
                .filter { nowMs - it.observedAtMs in 0..GrowthScorer.WINDOW_MS }
                .distinctBy { it.evidenceId }
                .filter { it.targetChannelKey !in formalKeys }
        val byTarget = fresh.groupBy { it.targetChannelKey }
        val observeById = observeSeeds.associateBy { it.id }

        val evidenceCards =
            GrowthScorer.score(fresh, nowMs)
                .filter { it.targetChannelKey !in formalKeys }
                .map { verdict ->
                    val items = byTarget[verdict.targetChannelKey].orEmpty()
                    val seed = observeById[verdict.targetChannelKey]
                    GrowthCandidateCard(
                        targetChannelKey = verdict.targetChannelKey,
                        displayName = seed?.displayName,
                        handle = seed?.handle,
                        channelId = seed?.channelId,
                        score = verdict.score,
                        formalAuthorCount = verdict.formalAuthorCount,
                        evidenceCount = items.size,
                        latestObservedAtMs = items.maxOfOrNull { it.observedAtMs } ?: 0,
                        trialEligible = verdict.trialEligible,
                        sourceChannelKeys =
                            items.sortedByDescending { it.observedAtMs }
                                .map { it.sourceChannelKey }
                                .distinct(),
                        observeSeed = seed != null,
                    )
                }
        val covered = evidenceCards.mapTo(HashSet()) { it.targetChannelKey }
        val observeCards =
            observeSeeds
                .filter { it.id !in covered && it.id !in formalKeys }
                .map { seed ->
                    GrowthCandidateCard(
                        targetChannelKey = seed.id,
                        displayName = seed.displayName,
                        handle = seed.handle,
                        channelId = seed.channelId,
                        observeSeed = true,
                    )
                }
        return evidenceCards.sortedWith(
            compareByDescending<GrowthCandidateCard> { it.trialEligible }
                .thenByDescending { it.score }
                .thenByDescending { it.latestObservedAtMs },
        ) + observeCards
    }

    /** 本页可试投的候选卡：只取试投合格者，数量不超过配额（初期 1/12、成熟 1/8）。 */
    fun trialCards(
        cards: List<GrowthCandidateCard>,
        totalShown: Int,
        mature: Boolean = false,
    ): List<GrowthCandidateCard> =
        cards.filter { it.trialEligible }
            .take(GrowthScorer.trialSlots(totalShown, mature))
}
