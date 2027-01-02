package io.github.aedev.flow.data.liuguang

import io.github.aedev.flow.data.model.Video
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln

/** 热门条目来源：外部全球供给为主，精选（预制池/订阅）只在外部不足时一次补位。 */
enum class HotSource { CURATED_SEED, CURATED_SUBSCRIPTION, EXTERNAL_RECOMMENDATION }

enum class HotCategory { NEWS, TECH, FINANCE, HUMANITIES, LIFE, OTHER }

/**
 * 热门供给三层（Tanaka 定版）：个人博主优先为第一层；
 * 新闻时政稍放宽，专业老牌媒体（BBC/DW/CNN 这类）为第二层只进新闻；
 * 其余机构号第三层整路不进——非新闻类目只个人博主。
 */
enum class HotTier { PERSONAL, PRO_MEDIA, INSTITUTION }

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
    var institution: Int = 0
    var eligible: Int = 0
    var picked: Int = 0
    var pickedZh: Int = 0
    var pickedEn: Int = 0
    /** 首屏 20 条类目计数（脱敏类目名计数，无标题频道）。 */
    var first20Categories: Map<String, Int> = emptyMap()
    /** 首屏 20 条来源层级计数（个人/专业媒体/机构，脱敏）。 */
    var first20Tiers: Map<String, Int> = emptyMap()

    fun snapshot(): HotFunnel =
        HotFunnel().also {
            it.raw = raw; it.deduped = deduped; it.excludedSeen = excludedSeen
            it.shortsLive = shortsLive; it.duration = duration; it.noise = noise
            it.stale = stale; it.missingTimestamp = missingTimestamp
            it.languageUnknown = languageUnknown; it.curatedChannel = curatedChannel; it.institution = institution
            it.eligible = eligible; it.picked = picked; it.pickedZh = pickedZh; it.pickedEn = pickedEn; it.first20Categories = first20Categories; it.first20Tiers = first20Tiers
        }
}

/**
 * 热门统一过滤与批次选择（step9 管线）：时长口径统一 4–90 分钟，截断只在最后一步，
 * 不再预截断候选。硬过滤永不降级：Shorts/直播/首映/预定直播、垃圾词、时长；
 * 软项（新鲜窗、语言占比、同频道批上限）由调用方按阶梯放宽并计数。
 * 打分 = ln(1+播放增速/小时) + 新鲜加成，同输入同序（id 兜底排序）。
 */
object HotFeedFilter {
    const val WINDOW_DAYS: Long = 5 // step13 定版:非新闻5天/新闻2天
    const val MIN_DURATION_SEC: Int = 4 * 60
    const val MAX_DURATION_SEC: Int = 90 * 60
    const val MUSIC_ENTERTAINMENT_MAX_RATIO: Double = 0.10
    const val DEFAULT_LIMIT: Int = 40
    const val CUMULATIVE_CHANNEL_CAP: Int = 2
    const val CUMULATIVE_WINDOW: Int = 40
    const val CURATED_FILL_THRESHOLD: Int = 10
    const val FIRST_SCREEN_WINDOW: Int = 20

    private const val DAY_MS: Long = 24L * 60 * 60 * 1000

    /**
     * 规范类目：来源标注后缀细分（时事/报道/地缘）曾绕过新闻 1/4 上限，统一归并。
     * YouTube 自带 News & Politics 类目强制新闻，防科技/财经词表混入时政冒充非新闻。
     */
    fun canonicalCategory(item: HotItem): HotCategory {
        if (item.video.category?.equals("News & Politics", ignoreCase = true) == true) {
            return HotCategory.NEWS
        }
        // 内容重判优先于供给路标签：夜盘/台股是财经不是科技，BBC 不是 US。
        contentCategory(item)?.let { return it }
        // 条目级判定：标题/频道带新闻标记即算新闻，防时政挂财经/科技标签混入。
        val titleChannel = item.video.title + " " + item.video.channelName
        if (listOf("VOA", "美国之音", "自由亚洲", "BBC", "DW News", "CNN", "Reuters", "路透").any {
                item.video.channelName.contains(it, ignoreCase = true)
            }
        ) {
            return HotCategory.NEWS
        }
        if (listOf("新闻", "时事", "突发", "快讯", "头条", "news").any {
                titleChannel.contains(it, ignoreCase = true)
            }
        ) {
            return HotCategory.NEWS
        }
        val label = item.sourceLabel
        val prefix = label.substringBefore('·', label)
        val suffix = label.substringAfter('·', label)
        return when {
            prefix == "生活" || suffix in setOf("美食", "旅行", "健康", "生活") -> HotCategory.LIFE
            prefix == "科技" || prefix == "科学" -> HotCategory.TECH
            prefix == "财经" -> HotCategory.FINANCE
            prefix == "人文" -> HotCategory.HUMANITIES
            suffix in setOf("新闻", "时事", "报道", "地缘") -> HotCategory.NEWS
            suffix in setOf("科技", "产业", "太空", "气候", "讲解", "深度") -> HotCategory.TECH
            suffix in setOf("财经", "市场", "分析") -> HotCategory.FINANCE
            suffix in setOf("历史", "纪录片", "社会") -> HotCategory.HUMANITIES
            // 未知来源外部条目按新闻计入上限，不给漏网口；精选补位为 OTHER 非新闻。
            else -> if (item.source == HotSource.EXTERNAL_RECOMMENDATION) HotCategory.NEWS else HotCategory.OTHER
        }
    }

    /** 按标题/频道内容判类目；无强信号返回 null 走供给标签。 */
    fun contentCategory(item: HotItem): HotCategory? {
        val text = item.video.title + " " + item.video.channelName
        // 财经=市场/公司/投资；宏观叙事/经济纪录片不算财经，归人文。
        val macroNarrative = listOf("纪录片", "宏观叙事", "文明", "documentary", "macro narrative")
        val finance = listOf(
            "夜盘", "台股", "港股", "美股", "A股", "股市", "股价", "市值", "财报", "营收",
            "投资", "基金", "ETF", "债券", "利率", "央行", "通胀", "指数", "杀千点",
            "stock", "investing", "earnings", "portfolio", "dividend",
        )
        // 科技=产品/AI 深度；泛科技词不单独成立。
        val tech = listOf(
            "人工智能", "大模型", "AI", "芯片", "半导体", "机器人", "工业机器", "电动车",
            "手机评测", "产品评测", "编程", "软件", "semiconductor", "robot", "chip",
        )
        val life = listOf("美食", "探店", "旅行", "旅游")
        val humanities = listOf("历史", "文化", "人文", "社会观察")
        return when {
            finance.any { text.contains(it, ignoreCase = true) } -> HotCategory.FINANCE
            macroNarrative.any { text.contains(it, ignoreCase = true) } -> HotCategory.HUMANITIES
            tech.any { text.contains(it, ignoreCase = true) } -> HotCategory.TECH
            life.any { text.contains(it) } -> HotCategory.LIFE
            humanities.any { text.contains(it) } -> HotCategory.HUMANITIES
            else -> null
        }
    }

    private val PRO_MEDIA_MARKERS = listOf(
        "BBC", "DW News", "DW Deutsch", "Deutsche Welle", "CNN", "Reuters", "路透",
        "Associated Press", "AFP", "Al Jazeera", "France 24", "Euronews", "VOA", "美国之音", "自由亚洲", "RFA",
    )

    private val INSTITUTION_MARKERS = listOf(
        "新闻", "电视台", "日报", "时报", "通讯社", "中央社", "公视", "民视", "三立",
        "东森", "TVBS", "中天", "凤凰卫视", "央视", "人民日报", "新华社", "澎湃",
        "财新", "第一财经", "观察者网", "环球时报", "卫视", "广播", "传媒", "媒体",
        "News", "Television", "Broadcasting", "Media Group", "Official Channel",
        "Bloomberg", "CNBC", "Wall Street Journal", "Financial Times", "Fox News",
        "MSNBC", "Sky News", "NBC News", "ABC News", "CBS News", "The Economist",
    )

    /** 三层判定：专业老牌媒体只认白名单；机构标记命中即第三层；其余按个人博主。 */
    fun tierOf(item: HotItem): HotTier {
        if (item.source != HotSource.EXTERNAL_RECOMMENDATION) return HotTier.PERSONAL
        val channel = item.video.channelName
        if (PRO_MEDIA_MARKERS.any { channel.contains(it, ignoreCase = true) }) return HotTier.PRO_MEDIA
        if (INSTITUTION_MARKERS.any { channel.contains(it, ignoreCase = true) }) return HotTier.INSTITUTION
        return HotTier.PERSONAL
    }

    /**
     * 三层准入：个人博主全类目可进；专业老牌媒体只进新闻时政（稍放宽）；
     * 其余机构号整路不进，非新闻类目只个人博主。
     */
    fun tierAllowed(item: HotItem): Boolean = when (tierOf(item)) {
        HotTier.PERSONAL -> true
        HotTier.PRO_MEDIA -> canonicalCategory(item) == HotCategory.NEWS
        HotTier.INSTITUTION -> false
    }

    /**
     * 详情页方案 A 来源标注（如「科技 · 个人博主」）：类目与层级都按真实判定，
     * 预制池成员用池内类目，其余按内容判定 + YouTube 类目兜底；判不出类目只标层级，不编造。
     */
    fun detailSourceLabel(video: Video): String {
        val handle = video.channelHandle?.trim()?.removePrefix("/")?.lowercase()
        val seed =
            SeedPool.channels.firstOrNull {
                (it.channelId != null && it.channelId == video.channelId) ||
                    (it.handle != null && handle != null && it.handle.lowercase() == handle) ||
                    it.displayName == video.channelName
            }
        val categoryName =
            when (seed?.category) {
                PoolCategory.TECH -> "科技"
                PoolCategory.FINANCE -> "财经"
                PoolCategory.HUMANITIES -> "人文"
                null ->
                    when (contentCategory(HotItem(video, HotSource.EXTERNAL_RECOMMENDATION))) {
                        HotCategory.NEWS -> "新闻"
                        HotCategory.TECH -> "科技"
                        HotCategory.FINANCE -> "财经"
                        HotCategory.HUMANITIES -> "人文"
                        HotCategory.LIFE -> "生活"
                        HotCategory.OTHER, null ->
                            when (video.category) {
                                "Science & Technology" -> "科技"
                                "News & Politics" -> "新闻"
                                "Education" -> "人文"
                                "Entertainment", "People & Blogs", "Travel & Events" -> "生活"
                                else -> null
                            }
                    }
            }
        val tierName =
            when {
                seed != null -> "个人博主"
                else ->
                    when (tierOf(HotItem(video, HotSource.EXTERNAL_RECOMMENDATION))) {
                        HotTier.PERSONAL -> "个人博主"
                        HotTier.PRO_MEDIA -> "专业媒体"
                        HotTier.INSTITUTION -> "机构号"
                    }
            }
        // 专业媒体无类目判定时按新闻标注（其供给定位即新闻层），不编造具体类目。
        val resolvedCategory =
            categoryName ?: if (tierName == "专业媒体") "新闻" else null
        return if (resolvedCategory == null) tierName else "$resolvedCategory · $tierName"
    }

    /** 按内容/频道/语言重打来源标注，不按供给路。 */
    fun relabel(item: HotItem): HotItem {
        val text = item.video.title + " " + item.video.channelName
        val region = when {
            listOf("BBC", "DW ", "CNN", "Reuters", "路透").any { text.contains(it, ignoreCase = true) } -> "国际"
            listOf("台湾", "台灣", "台股", "香港", "港股", "澳门", "澳門").any { text.contains(it) } -> "港澳台"
            listOf("美国", "川普", "特朗普", "Trump").any { text.contains(it, ignoreCase = true) } -> "美国"
            listOf("中国", "内地", "大陆").any { text.contains(it) } -> "内地"
            // step13:无明确地域只留类目一维,不拿查询标签前缀(类目)冒充地域,
            // 杜绝 科技·科技/财经·财经/全球·科技 这类重复无信息标签。
            else -> ""
        }
        val categoryName = when (canonicalCategory(item)) {
            HotCategory.NEWS -> "新闻"
            HotCategory.TECH -> "科技"
            HotCategory.FINANCE -> "财经"
            HotCategory.HUMANITIES -> "人文"
            HotCategory.LIFE -> "生活"
            HotCategory.OTHER -> "精选"
        }
        return item.copy(sourceLabel = if (region.isBlank() || region == categoryName) categoryName else "$region·$categoryName")
    }

    /**
     * 首屏强制均衡重排：前 [window] 条新闻 ≤1/4（超出与窗外非新闻交换，无可换则新闻沉到窗尾），
     * 类目按科技/财经/人文/生活多数交错、新闻每 8 条至多 2，同频道不相邻（可避则避）。
     * 缓存旧序与分轮增量冻结序都过此关；窗外顺序不动。
     */
    fun rebalanceFirstScreen(
        items: List<HotItem>,
        window: Int = FIRST_SCREEN_WINDOW,
    ): List<HotItem> {
        // 机构号整路不进:缓存旧序里的机构号直接清洗,不只是换出首屏。
        val items = items.map { relabel(it) }.filter { tierAllowed(it) }
        if (items.size <= 1) return items
        val head = items.take(window).toMutableList()
        val tail = items.drop(window).toMutableList()
        val newsCap = maxOf(1, window / 4)
        var newsInHead = head.count { canonicalCategory(it) == HotCategory.NEWS }
        // 缓存旧序里的机构号（非新闻）与超额新闻一并换出首屏，换入个人博主非新闻。
        var j = head.lastIndex
        while (j >= 0) {
            if (!tierAllowed(head[j])) {
                val swapIdx = tail.indexOfFirst { tierAllowed(it) && canonicalCategory(it) != HotCategory.NEWS }
                if (swapIdx >= 0) {
                    val tmp = head[j]; head[j] = tail[swapIdx]; tail[swapIdx] = tmp
                }
            }
            j--
        }
        newsInHead = head.count { canonicalCategory(it) == HotCategory.NEWS }
        var i = head.lastIndex
        while (newsInHead > newsCap && i >= 0) {
            if (canonicalCategory(head[i]) == HotCategory.NEWS) {
                val swapIdx = tail.indexOfFirst { canonicalCategory(it) != HotCategory.NEWS && tierAllowed(it) }
                if (swapIdx < 0) break
                val tmp = head[i]; head[i] = tail[swapIdx]; tail[swapIdx] = tmp
                newsInHead--
            }
            i--
        }
        // 个人博主主力:同类目队列内个人层排在专业媒体层之前。
        val queues = HotCategory.entries.associateWith { cat ->
            ArrayDeque(head.filter { canonicalCategory(it) == cat }.sortedBy { tierOf(it).ordinal })
        }
        val pattern = listOf(
            HotCategory.TECH, HotCategory.FINANCE, HotCategory.HUMANITIES, HotCategory.LIFE,
            HotCategory.TECH, HotCategory.FINANCE, HotCategory.HUMANITIES, HotCategory.NEWS,
        )
        val out = mutableListOf<HotItem>()
        var step = 0
        while (out.size < head.size) {
            val want = pattern[step % pattern.size]
            step++
            val queue = queues.getValue(want)
            val next = when {
                queue.isNotEmpty() && queue.first().video.channelId != out.lastOrNull()?.video?.channelId ->
                    queue.removeFirst()
                queue.size > 1 -> queue.removeAt(1)
                queue.isNotEmpty() -> queue.removeFirst()
                else -> HotCategory.entries
                    .filter { it != HotCategory.NEWS }
                    .firstNotNullOfOrNull { cat -> queues.getValue(cat).removeFirstOrNull() }
                    ?: queues.getValue(HotCategory.NEWS).removeFirstOrNull()
                    ?: break
            }
            out.add(next)
        }
        return enforceRollingQuotas(out + tail)
    }

    /**
     * 全表滚动配额(缓存旧序/增量冻结序同过):任意连续20条新闻≤5、
     * 前20同频道≤1、任意连续40条同频道≤2。超额条目稳定沉尾不删除,
     * 第二屏 VOA 三连这类旧序靠此清洗;供给真不足时沉尾条目仍在表末可达。
     */
    fun enforceRollingQuotas(items: List<HotItem>): List<HotItem> {
        if (items.size <= 1) return items
        var pending = items
        val kept = mutableListOf<HotItem>()
        var guard = 0
        while (pending.isNotEmpty() && guard++ < 4) {
            val deferred = mutableListOf<HotItem>()
            for (item in pending) {
                val pos = kept.size
                val newsInWindow = kept.takeLast(FIRST_SCREEN_WINDOW - 1)
                    .count { canonicalCategory(it) == HotCategory.NEWS }
                val channelIn20 = kept.takeLast(FIRST_SCREEN_WINDOW - 1)
                    .count { it.video.channelId == item.video.channelId }
                val channelIn40 = kept.takeLast(CUMULATIVE_WINDOW - 1)
                    .count { it.video.channelId == item.video.channelId }
                val ok = (canonicalCategory(item) != HotCategory.NEWS || newsInWindow < FIRST_SCREEN_WINDOW / 4) &&
                    (pos >= FIRST_SCREEN_WINDOW || channelIn20 == 0) &&
                    channelIn40 < CUMULATIVE_CHANNEL_CAP
                if (ok) kept.add(item) else deferred.add(item)
            }
            if (deferred.size == pending.size) { kept.addAll(deferred); break }
            pending = deferred
        }
        if (pending.isNotEmpty() && guard >= 4) kept.addAll(pending)
        return kept
    }

    private val NOISE_WORDS =
        listOf(
            "#shorts", "reaction", "合集", "搬运", "直播回放", "直播录像", "完整版直播",
            "标题党", "震惊", "速看", "一口气看完", "纯推广", "广告合作", "带货",
            "compilation", "reupload", "livestream replay", "full stream",
            // 政治宣泄（非泛政治讨论）：一边倒抹黑/站队宣泄/煽动标题，中立拆解动机利益不命中。
            "抹黑", "唱衰", "中国要完了", "中国崩溃", "亡国", "卖国贼", "汉奸", "走狗",
            "跪舔", "无耻", "邪恶政权", "独裁暴政", "反华势力", "辱华", "彻底怒了",
            "忍无可忍", "炸锅了", "沸腾了", "气炸", "看哭了", "泪目了", "天崩", "歷史再現", "历史再现", "引發全球", "引发全球",
            // 币圈同 X Lite 标准整路过滤。
            "币圈", "炒币", "带单", "合约交易", "比特币", "以太坊", "加密货币", "狗狗币",
            "bitcoin", "ethereum", "crypto trading",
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
                video.channelName.contains("八度空间") || video.channelName.contains("Astro", ignoreCase = true) ||
                (canonicalCategory(item) == HotCategory.NEWS &&
                    listOf("柬埔寨", "越南", "泰国", "马来西亚", "印度尼西亚", "印尼", "菲律宾", "缅甸", "老挝", "新加坡")
                        .any { (video.title + video.channelName).contains(it) })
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
                    // step13 视频去重:池内博主不整频道排除,仅已曝光视频(excludedIds)去重;
                    // 低播放池内新视频由门槛挡在热门外,归首页/推荐。
                    if (!passesHotGate(item, nowMs)) {
                        funnel?.let { it.noise++ }
                        continue
                    }
                    val language = item.language ?: externalLanguage(video)
                    if (language == null) {
                        funnel?.let { it.languageUnknown++ }
                        continue
                    }
                    val relabeled = relabel(item.copy(language = language))
                    if (!tierAllowed(relabeled)) {
                        funnel?.let { it.institution++ }
                        continue
                    }
                    if (video.timestamp <= 0) funnel?.let { it.missingTimestamp++ }
                    eligible.add(relabeled)
                }
            }
        }
        funnel?.let { it.eligible += eligible.size }
        // 个人博主优先：同批先个人层、后专业媒体层，层内按热度。
        val sorted = eligible.sortedWith(
            compareBy<HotItem> { tierOf(it).ordinal }
                .thenByDescending { hotScore(it.video, nowMs) }
                .thenBy { it.video.id },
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
        fun categoryOf(item: HotItem): String = canonicalCategory(item).name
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
            // 首屏类目上限是硬的：relaxed 只放区域，新闻/类目封顶不绕（供给不足靠精选补位）。
            if (!relaxed || totalAfter <= FIRST_SCREEN_WINDOW) {
                val window = minOf(totalAfter, FIRST_SCREEN_WINDOW).coerceAtLeast(6)
                // 新闻（含时事/报道/地缘）≤1/4 向下取整，非新闻占多数；其余类目约 1/3。
                val categoryCap = if (canonicalCategory(item) == HotCategory.NEWS) {
                    maxOf(1, window / 4)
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
                if (!relaxed && inWindowRegion >= regionCap) return false
            }
            // 滚动新闻配额:任意连续20条新闻≤5(第二屏VOA连排曾超1/4)。
            if (canonicalCategory(item) == HotCategory.NEWS) {
                val rollingNews = (displayed + picked).takeLast(FIRST_SCREEN_WINDOW - 1)
                    .count { canonicalCategory(it) == HotCategory.NEWS }
                if (rollingNews >= FIRST_SCREEN_WINDOW / 4) return false
            }
            return true
        }

        while (picked.size < targetNew && remaining.isNotEmpty()) {
            val zh = batchLanguage[PoolLanguage.ZH] ?: 0
            val en = batchLanguage[PoolLanguage.EN] ?: 0
            val preferred = if (zh <= en) PoolLanguage.ZH else PoolLanguage.EN
            // 交错排布：优先语言内按类目/区域已选数升序、同数按热度序（sorted 原序）。
            fun balanced(pool: List<HotItem>): HotItem? {
                // 领跑四条非新闻优先(科技财经人文生活交错领跑),供给无非新闻才放新闻。
                val lead = if (displayed.size + picked.size < 4) {
                    pool.filter { canonicalCategory(it) != HotCategory.NEWS }.ifEmpty { pool }
                } else pool
                return lead.withIndex().minWithOrNull(
                    compareBy<IndexedValue<HotItem>>(
                        { (batchCategory[categoryOf(it.value)] ?: 0) + (displayedCategory[categoryOf(it.value)] ?: 0) },
                        // 个人博主主力:同类目计数时个人层先于专业媒体层。
                        { tierOf(it.value).ordinal },
                        { (batchRegion[regionOf(it.value)] ?: 0) + (displayedRegion[regionOf(it.value)] ?: 0) },
                        { it.index },
                    ),
                )?.value
            }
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
                .groupingBy { item -> canonicalCategory(item).name }
                .eachCount()
            it.first20Tiers = (displayed + picked).take(FIRST_SCREEN_WINDOW)
                .groupingBy { item -> tierOf(item).name }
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
            .replace("歷史", "历史").replace("引發", "引发").replace("開局", "开局").replace("危機", "危机")
        if (NOISE_WORDS.any { haystack.contains(it) }) return Reject.NOISE
        // 纯链接帖：标题以链接为主体无信息量。
        val titleTrimmed = video.title.trim()
        if (titleTrimmed.startsWith("http://") || titleTrimmed.startsWith("https://") ||
            titleTrimmed.count { it == '/' } >= 4 && titleTrimmed.length < 80
        ) {
            return Reject.NOISE
        }
        // step13 热门质量门槛:已知播放量不足 1000 不算热门(25/1 播放曾进首屏);
        // 播放量未知(0)不误杀,靠热度分降权。
        if (video.viewCount in 1 until 1_000) return Reject.NOISE
        if (video.timestamp > 0) {
            val age = nowMs - video.timestamp
            if (age < -DAY_MS || age > windowDays * DAY_MS) return Reject.STALE
        }
        return null
    }

    /**
     * step13 热门门槛定版(Tanaka 拍板):中文全部 F=1万;英文财经/科技/人文5万、
     * 生活/综合10万、新闻15万;1万绝对红线;窗口非新闻5天/新闻2天;
     * 所需=F×max(1,√(年龄小时/24));播放/时间缺失不进。R 相对热度无频道基线数据不淘汰。
     */
    fun passesHotGate(item: HotItem, nowMs: Long): Boolean {
        val video = item.video
        if (video.viewCount < 10_000 || video.timestamp <= 0) return false
        val category = canonicalCategory(item)
        val ageMs = nowMs - video.timestamp
        val windowDays = if (category == HotCategory.NEWS) 2L else WINDOW_DAYS
        if (ageMs < -DAY_MS || ageMs > windowDays * DAY_MS) return false
        val language = item.language ?: externalLanguage(video) ?: PoolLanguage.EN
        val base = when {
            language == PoolLanguage.ZH -> 10_000.0
            category == HotCategory.NEWS -> 150_000.0
            category == HotCategory.LIFE || category == HotCategory.OTHER -> 100_000.0
            else -> 50_000.0
        }
        val ageHours = (ageMs.coerceAtLeast(0) / 3_600_000.0)
        val required = base * maxOf(1.0, kotlin.math.sqrt(ageHours / 24.0))
        return video.viewCount >= required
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
