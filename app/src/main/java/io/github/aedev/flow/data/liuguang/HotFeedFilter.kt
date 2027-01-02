package io.github.aedev.flow.data.liuguang

import io.github.aedev.flow.data.model.Video
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln

/** 热门条目来源：外部全球供给为主，精选（预制池/订阅）只在外部不足时一次补位。 */
enum class HotSource { CURATED_SEED, CURATED_SUBSCRIPTION, EXTERNAL_RECOMMENDATION }

data class HotItem(
    val video: Video,
    val source: HotSource,
    /** 外部条目按标题/频道名判定的语言；精选条目为 null（语言由池子决定）。 */
    val language: PoolLanguage? = null,
    /** 来源标注，如「港澳台·新闻」「US·科技」；不含标题/频道名。 */
    val sourceLabel: String = "",
)

/** 一批选择的软参数；硬过滤（Shorts/直播/垃圾词/时长）不在此放宽。 */
data class HotSelectOptions(
    val windowDays: Long = HotFeedFilter.WINDOW_DAYS,
    /** 单语言软上限占比；一侧不足时由调用方升到 0.70 并计数。 */
    val languageCapRatio: Double = 0.60,
    /** 同频道每批上限；累计每 40 条 ≤3 由 [HotFeedFilter.CUMULATIVE_CHANNEL_CAP] 另卡。 */
    val perChannelBatchCap: Int = 2,
    /** timestamp 缺失条目占比上限（降权限量，不伪造时间）。 */
    val missingTimestampCapRatio: Double = 0.10,
    val musicEntertainmentCapRatio: Double = HotFeedFilter.MUSIC_ENTERTAINMENT_MAX_RATIO,
)

/** 漏斗计数（脱敏：只记结构/计数，不记标题、频道名、词表原文）。 */
class HotFunnel {
    var raw: Int = 0
    var deduped: Int = 0
    var excludedSeen: Int = 0
    var shortsLive: Int = 0
    var duration: Int = 0
    var noise: Int = 0
    var stale: Int = 0
    var missingTimestamp: Int = 0
    var languageUnknown: Int = 0
    var curatedChannel: Int = 0
    var eligible: Int = 0
    var picked: Int = 0
    var pickedZh: Int = 0
    var pickedEn: Int = 0
    /** 首屏 20 条类目计数（脱敏类目名计数，无标题频道）。 */
    var first20Categories: Map<String, Int> = emptyMap()

    fun snapshot(): HotFunnel =
        HotFunnel().also {
            it.raw = raw; it.deduped = deduped; it.excludedSeen = excludedSeen
            it.shortsLive = shortsLive; it.duration = duration; it.noise = noise
            it.stale = stale; it.missingTimestamp = missingTimestamp
            it.languageUnknown = languageUnknown; it.curatedChannel = curatedChannel
            it.eligible = eligible; it.picked = picked; it.pickedZh = pickedZh; it.pickedEn = pickedEn; it.first20Categories = first20Categories
        }
}

/**
 * 热门统一过滤与批次选择（step9 管线）：时长口径统一 4–90 分钟，截断只在最后一步，
 * 不再预截断候选。硬过滤永不降级：Shorts/直播/首映/预定直播、垃圾词、时长；
 * 软项（新鲜窗、语言占比、同频道批上限）由调用方按阶梯放宽并计数。
 * 打分 = ln(1+播放增速/小时) + 新鲜加成，同输入同序（id 兜底排序）。
 */
object HotFeedFilter {
    const val WINDOW_DAYS: Long = 14
    const val MIN_DURATION_SEC: Int = 4 * 60
    const val MAX_DURATION_SEC: Int = 90 * 60
    const val MUSIC_ENTERTAINMENT_MAX_RATIO: Double = 0.10
    const val DEFAULT_LIMIT: Int = 40
    const val CUMULATIVE_CHANNEL_CAP: Int = 3
    const val CUMULATIVE_WINDOW: Int = 40
    const val CURATED_FILL_THRESHOLD: Int = 10
    const val FIRST_SCREEN_WINDOW: Int = 20

    private const val DAY_MS: Long = 24L * 60 * 60 * 1000

    private val NOISE_WORDS =
        listOf(
            "#shorts", "reaction", "合集", "搬运", "直播回放", "直播录像", "完整版直播",
            "标题党", "震惊", "速看", "一口气看完", "纯推广", "广告合作", "带货",
            "compilation", "reupload", "livestream replay", "full stream",
        )

    /**
     * 从外部候选池选一批新条目追加到 [displayed] 之后；已曝光顺序不在此重排。
     * [excludedIds] = 已看 + 本会话首页已曝光 + 已展示，硬排除。
     */
    fun selectBatch(
        candidates: List<HotItem>,
        excludedIds: Set<String>,
        displayed: List<HotItem>,
        targetNew: Int,
        nowMs: Long,
        options: HotSelectOptions = HotSelectOptions(),
        funnel: HotFunnel? = null,
    ): List<HotItem> {
        if (targetNew <= 0 || candidates.isEmpty()) return emptyList()
        val curatedChannelIds = displayed.filter { it.source != HotSource.EXTERNAL_RECOMMENDATION }
            .mapTo(HashSet()) { it.video.channelId }
        val seedHandles = SeedPool.supplyReady.mapNotNullTo(HashSet()) { it.handle?.lowercase() }
        val seedChannelIds = SeedPool.supplyReady.mapNotNullTo(HashSet()) { it.channelId }

        funnel?.let { it.raw += candidates.size }
        val seen = HashSet<String>()
        val eligible = mutableListOf<HotItem>()
        for (item in candidates) {
            val video = item.video
            if (!seen.add(video.id)) {
                funnel?.let { it.deduped++ }
                continue
            }
            if (video.id in excludedIds) {
                funnel?.let { it.excludedSeen++ }
                continue
            }
            // 东南亚整路移除（区域定版：内地港澳台、美国为主），存量缓存同过滤。
            if (item.sourceLabel.startsWith("东南亚") ||
                video.channelName.contains("八度空间") || video.channelName.contains("Astro", ignoreCase = true)
            ) {
                funnel?.let { it.curatedChannel++ }
                continue
            }
            when (rejectReason(video, nowMs, options.windowDays)) {
                Reject.SHORTS_LIVE -> funnel?.let { it.shortsLive++ }
                Reject.DURATION -> funnel?.let { it.duration++ }
                Reject.NOISE -> funnel?.let { it.noise++ }
                Reject.STALE -> funnel?.let { it.stale++ }
                null -> {
                    if (video.channelId in curatedChannelIds || video.channelId in seedChannelIds ||
                        video.channelHandle?.lowercase() in seedHandles
                    ) {
                        funnel?.let { it.curatedChannel++ }
                        continue
                    }
                    val language = item.language ?: externalLanguage(video)
                    if (language == null) {
                        funnel?.let { it.languageUnknown++ }
                        continue
                    }
                    if (video.timestamp <= 0) funnel?.let { it.missingTimestamp++ }
                    eligible.add(item.copy(language = language))
                }
            }
        }
        funnel?.let { it.eligible += eligible.size }
        val sorted = eligible.sortedWith(
            compareByDescending<HotItem> { hotScore(it.video, nowMs) }.thenBy { it.video.id },
        )
        return pickBatch(sorted, displayed, targetNew, options, funnel)
    }

    private fun pickBatch(
        sorted: List<HotItem>,
        displayed: List<HotItem>,
        targetNew: Int,
        options: HotSelectOptions,
        funnel: HotFunnel?,
    ): List<HotItem> {
        val displayedChannel = displayed.groupingBy { it.video.channelId }.eachCount()
        val displayedMusic = displayed.count { isMusicOrEntertainment(it.video) }
        val musicCap = maxOf(
            0,
            floor((displayed.size + targetNew) * options.musicEntertainmentCapRatio).toInt() - displayedMusic,
        )
        val languageCap = ceil(targetNew * options.languageCapRatio).toInt().coerceAtLeast(1)
        val missingTsCap = ceil(targetNew * options.missingTimestampCapRatio).toInt()
        val picked = mutableListOf<HotItem>()
        val batchChannel = mutableMapOf<String, Int>()
        val batchLanguage = mutableMapOf<PoolLanguage, Int>()
        // 配比均衡：类目（新闻/科技/财经…）与区域（东南亚/港澳台/US…）取自来源标注。
        fun categoryOf(item: HotItem): String =
            item.sourceLabel.substringAfter('·', item.sourceLabel).ifBlank { "其他" }
        fun regionOf(item: HotItem): String =
            item.sourceLabel.substringBefore('·', item.sourceLabel).ifBlank { "其他" }
        val batchCategory = mutableMapOf<String, Int>()
        val batchRegion = mutableMapOf<String, Int>()
        val displayedCategory = displayed.groupingBy { categoryOf(it) }.eachCount()
        val displayedRegion = displayed.groupingBy { regionOf(it) }.eachCount()
        var musicCount = 0
        var missingTsCount = 0
        val remaining = sorted.toMutableList()

        fun acceptable(item: HotItem, relaxed: Boolean = false): Boolean {
            val channel = item.video.channelId
            val totalAfter = displayed.size + picked.size + 1
            // 首屏 20 条内同频道 ≤1；之后恢复每批上限。
            val channelCap = if (totalAfter <= FIRST_SCREEN_WINDOW) 1 else options.perChannelBatchCap
            if ((displayedChannel[channel] ?: 0) + (batchChannel[channel] ?: 0) >= channelCap &&
                totalAfter <= FIRST_SCREEN_WINDOW
            ) return false
            if ((batchChannel[channel] ?: 0) >= options.perChannelBatchCap) return false
            // 累计每 40 条同频道 ≤3：按加入后总条数折算额度。
            val cumulativeAllowance =
                CUMULATIVE_CHANNEL_CAP * ceil(totalAfter.toDouble() / CUMULATIVE_WINDOW).toInt()
            if ((displayedChannel[channel] ?: 0) + (batchChannel[channel] ?: 0) >= cumulativeAllowance) return false
            if ((batchLanguage[item.language] ?: 0) >= languageCap) return false
            if (isMusicOrEntertainment(item.video) && musicCount >= musicCap) return false
            if (item.video.timestamp <= 0 && missingTsCount >= missingTsCap) return false
            if (!relaxed) {
                // 单类目/单区域占比封顶约 1/3（首屏窗口与续拉批同口径），供给不足时 relaxed 放行防空。
                val window = minOf(totalAfter, FIRST_SCREEN_WINDOW).coerceAtLeast(6)
                // 新闻类目再压低至约 1/4，非新闻占多数；其余类目/区域约 1/3。
                val categoryCap = if (categoryOf(item) == "新闻") {
                    ceil(window / 4.0).toInt().coerceAtLeast(1)
                } else {
                    ceil(window / 3.0).toInt().coerceAtLeast(2)
                }
                val regionCap = ceil(window / 3.0).toInt().coerceAtLeast(2)
                val inWindowCategory = if (displayed.size < FIRST_SCREEN_WINDOW) {
                    (displayedCategory[categoryOf(item)] ?: 0) + (batchCategory[categoryOf(item)] ?: 0)
                } else {
                    batchCategory[categoryOf(item)] ?: 0
                }
                if (inWindowCategory >= categoryCap) return false
                val inWindowRegion = if (displayed.size < FIRST_SCREEN_WINDOW) {
                    (displayedRegion[regionOf(item)] ?: 0) + (batchRegion[regionOf(item)] ?: 0)
                } else {
                    batchRegion[regionOf(item)] ?: 0
                }
                if (inWindowRegion >= regionCap) return false
            }
            return true
        }

        while (picked.size < targetNew && remaining.isNotEmpty()) {
            val zh = batchLanguage[PoolLanguage.ZH] ?: 0
            val en = batchLanguage[PoolLanguage.EN] ?: 0
            val preferred = if (zh <= en) PoolLanguage.ZH else PoolLanguage.EN
            // 交错排布：优先语言内按类目/区域已选数升序、同数按热度序（sorted 原序）。
            fun balanced(pool: List<HotItem>): HotItem? =
                pool.withIndex().minWithOrNull(
                    compareBy<IndexedValue<HotItem>>(
                        { (batchCategory[categoryOf(it.value)] ?: 0) + (displayedCategory[categoryOf(it.value)] ?: 0) },
                        { (batchRegion[regionOf(it.value)] ?: 0) + (displayedRegion[regionOf(it.value)] ?: 0) },
                        { it.index },
                    ),
                )?.value
            val next = balanced(remaining.filter { it.language == preferred && acceptable(it) })
                ?: balanced(remaining.filter { acceptable(it) })
                ?: balanced(remaining.filter { acceptable(it, relaxed = true) })
                ?: break
            remaining.remove(next)
            picked.add(next)
            batchChannel[next.video.channelId] = (batchChannel[next.video.channelId] ?: 0) + 1
            batchLanguage[next.language!!] = (batchLanguage[next.language] ?: 0) + 1
            batchCategory[categoryOf(next)] = (batchCategory[categoryOf(next)] ?: 0) + 1
            batchRegion[regionOf(next)] = (batchRegion[regionOf(next)] ?: 0) + 1
            if (isMusicOrEntertainment(next.video)) musicCount++
            if (next.video.timestamp <= 0) missingTsCount++
        }
        funnel?.let {
            it.picked += picked.size
            it.first20Categories = (displayed + picked).take(FIRST_SCREEN_WINDOW)
                .groupingBy { item -> item.sourceLabel.substringAfter('·', item.sourceLabel).ifBlank { "其他" } }
                .eachCount()
            it.pickedZh += picked.count { item -> item.language == PoolLanguage.ZH }
            it.pickedEn += picked.count { item -> item.language == PoolLanguage.EN }
        }
        return picked
    }

    /**
     * 精选补位：只在外部不足阈值时由调用方一次定版调用，之后不撤补位。
     * [excludedIds] 只应含已看等硬排除，不得含补位候选自身所在的首页已曝光集（否则恒补 0）。
     * 先按同频道 ≤2 选一轮，不够补满 [cap] 再放宽频道上限补齐；硬过滤（Shorts/直播/垃圾词/
     * 时长/56 天窗）两轮都不放宽。候选够时保证补满 cap（外部 <10 补到 20 靠此）。
     */
    fun curatedFill(
        curated: List<HotItem>,
        excludedIds: Set<String>,
        displayed: List<HotItem>,
        cap: Int,
        nowMs: Long,
    ): List<HotItem> {
        if (cap <= 0) return emptyList()
        val displayedIds = displayed.mapTo(HashSet()) { it.video.id }
        val perChannel = displayed.groupingBy { it.video.channelId }.eachCount().toMutableMap()
        val playable = curated.distinctBy { it.video.id }.filter {
            it.video.id !in excludedIds && it.video.id !in displayedIds &&
                rejectReason(it.video, nowMs, WINDOW_DAYS * 4) == null
        }.sortedWith(compareByDescending<HotItem> { hotScore(it.video, nowMs) }.thenBy { it.video.id })
        val picked = mutableListOf<HotItem>()
        for (item in playable) {
            if (picked.size >= cap) break
            val count = perChannel[item.video.channelId] ?: 0
            if (count >= 2) continue
            picked.add(item)
            perChannel[item.video.channelId] = count + 1
        }
        if (picked.size < cap) {
            val pickedIds = picked.mapTo(HashSet()) { it.video.id }
            for (item in playable) {
                if (picked.size >= cap) break
                if (item.video.id in pickedIds) continue
                picked.add(item)
            }
        }
        return picked
    }

    /**
     * 兼容旧入口：外部优先出满 [limit]，外部 <10 才精选补位。
     * 新管线走 [selectBatch] 分批追加，不再整表重算。
     */
    fun select(
        videos: List<Video>,
        sourceOf: (Video) -> HotSource,
        nowMs: Long,
        limit: Int = DEFAULT_LIMIT,
    ): List<HotItem> {
        if (limit <= 0 || videos.isEmpty()) return emptyList()
        val deduped = LinkedHashMap<String, HotItem>()
        for (video in videos) {
            val item = HotItem(video, sourceOf(video))
            val existing = deduped[video.id]
            if (existing == null || item.source.ordinal < existing.source.ordinal) {
                deduped[video.id] = item
            }
        }
        val all = deduped.values.toList()
        val external = selectBatch(
            candidates = all.filter { it.source == HotSource.EXTERNAL_RECOMMENDATION },
            excludedIds = emptySet(),
            displayed = emptyList(),
            targetNew = limit,
            nowMs = nowMs,
        )
        if (external.size >= CURATED_FILL_THRESHOLD) return external
        val curated = curatedFill(
            curated = all.filter { it.source != HotSource.EXTERNAL_RECOMMENDATION },
            excludedIds = emptySet(),
            displayed = external,
            cap = limit - external.size,
            nowMs = nowMs,
        )
        return external + curated
    }

    enum class Reject { SHORTS_LIVE, DURATION, NOISE, STALE }

    /** 硬过滤判定；null = 通过。timestamp 缺失不直接剔除，靠批次限量+降权。 */
    fun rejectReason(
        video: Video,
        nowMs: Long,
        windowDays: Long,
    ): Reject? {
        if (video.isShort || video.isLive || video.isUpcoming || video.isScheduledLive) return Reject.SHORTS_LIVE
        if (video.duration !in MIN_DURATION_SEC..MAX_DURATION_SEC) return Reject.DURATION
        val haystack = (video.title + " " + video.channelName + " " + video.tags.joinToString(" ")).lowercase()
        if (NOISE_WORDS.any { haystack.contains(it) }) return Reject.NOISE
        if (video.timestamp > 0) {
            val age = nowMs - video.timestamp
            if (age < -DAY_MS || age > windowDays * DAY_MS) return Reject.STALE
        }
        return null
    }

    /** 热度分：播放增速（次/小时）对数 + 新鲜加成；timestamp 缺失按 7 天龄降权。 */
    fun hotScore(
        video: Video,
        nowMs: Long,
    ): Double {
        val ageHours = if (video.timestamp > 0) {
            ((nowMs - video.timestamp).coerceAtLeast(0) / 3_600_000.0).coerceAtLeast(1.0)
        } else {
            7.0 * 24.0
        }
        val viewsPerHour = video.viewCount.coerceAtLeast(0).toDouble() / ageHours
        val ageDays = ageHours / 24.0
        val freshness = 1.5 * kotlin.math.exp(-ageDays / 3.0)
        return ln(1.0 + viewsPerHour) + freshness
    }

    private fun isMusicOrEntertainment(video: Video): Boolean =
        video.isMusic ||
            video.category?.equals("Music", ignoreCase = true) == true ||
            video.category?.equals("Entertainment", ignoreCase = true) == true

    /** 外部条目语言判定：标题+频道名 CJK 占优判中文、拉丁字母占优判英文，其余（语言不明）返回 null。 */
    internal fun externalLanguage(video: Video): PoolLanguage? {
        val text = video.title + " " + video.channelName
        var cjk = 0
        var kana = 0
        var latin = 0
        for (ch in text) {
            when {
                ch in '぀'..'ヿ' -> kana++
                ch in '一'..'鿿' -> cjk++
                ch in 'a'..'z' || ch in 'A'..'Z' -> latin++
            }
        }
        return when {
            kana > 0 && kana >= cjk -> null
            cjk >= 2 && cjk * 2 >= latin -> PoolLanguage.ZH
            latin >= 3 && latin > cjk * 2 -> PoolLanguage.EN
            else -> null
        }
    }
}
