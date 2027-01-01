package io.github.aedev.flow.data.liuguang

import io.github.aedev.flow.data.model.Video
import kotlin.math.ceil
import kotlin.math.floor

/** 热门条目来源：精选（预制池/订阅）为主，外部 YouTube 推荐只作强过滤补位。 */
enum class HotSource { CURATED_SEED, CURATED_SUBSCRIPTION, EXTERNAL_RECOMMENDATION }

data class HotItem(
    val video: Video,
    val source: HotSource,
    /** 外部条目按标题/频道名判定的语言；精选条目为 null（语言由池子决定）。 */
    val language: PoolLanguage? = null,
)

/**
 * 热门强过滤（step5 过渡形态，阈值见 astra-review17 第四节）：
 * 精选排行（预制池+订阅）占主体，外部推荐占比 ≤30%，且外部进热门前过：
 * Shorts/直播/首映待播剔除、时长 4–90 分钟、发布时间 ≤14 天、语言可判定且中英各 ≥40%、
 * 与精选频道去重、同作者每 30 条 ≤1、音乐/纯娱乐 ≤10%（按 Video.category/isMusic）。
 * 精选侧：Shorts/直播/待播剔除、同作者前 20 ≤2；14 天内优先，稀疏时以更早精选补位
 * （宁可精选旧一点，也不放宽外部占比）。来源标注由 [HotItem.source] 承载，卡片 UI 不在此改。
 * 已看去重无数据入口（历史在 UI 层），不在此伪造。
 */
object HotFeedFilter {
    const val EXTERNAL_MAX_RATIO: Double = 0.30
    const val WINDOW_DAYS: Long = 14
    const val MIN_EXTERNAL_DURATION_SEC: Int = 4 * 60
    const val MAX_EXTERNAL_DURATION_SEC: Int = 90 * 60
    const val MUSIC_ENTERTAINMENT_MAX_RATIO: Double = 0.10
    const val DEFAULT_LIMIT: Int = 40

    private const val DAY_MS: Long = 24L * 60 * 60 * 1000

    fun select(
        videos: List<Video>,
        sourceOf: (Video) -> HotSource,
        nowMs: Long,
        limit: Int = DEFAULT_LIMIT,
    ): List<HotItem> {
        if (limit <= 0 || videos.isEmpty()) return emptyList()

        // 同一视频多来源只留最高优先级：预制 > 订阅 > 外部。
        val deduped = LinkedHashMap<String, HotItem>()
        for (video in videos) {
            val item = HotItem(video, sourceOf(video))
            val existing = deduped[video.id]
            if (existing == null || item.source.ordinal < existing.source.ordinal) {
                deduped[video.id] = item
            }
        }
        val all = deduped.values.toList()
        val curatedAll = all.filter { it.source != HotSource.EXTERNAL_RECOMMENDATION }
        val curatedChannelIds = curatedAll.mapTo(HashSet()) { it.video.channelId }
        val seedHandles = SeedPool.supplyReady.mapNotNullTo(HashSet()) { it.handle?.lowercase() }
        val seedChannelIds = SeedPool.supplyReady.mapNotNullTo(HashSet()) { it.channelId }

        val externalEligible =
            all.filter { it.source == HotSource.EXTERNAL_RECOMMENDATION }
                .mapNotNull { item ->
                    val language = externalLanguage(item.video) ?: return@mapNotNull null
                    item.copy(language = language).takeIf {
                        isExternalEligible(it.video, nowMs) &&
                            it.video.channelId !in curatedChannelIds &&
                            it.video.channelId !in seedChannelIds &&
                            it.video.channelHandle?.lowercase() !in seedHandles
                    }
                }

        // 有外部候选时给精选留 70% 席位；没有外部候选则精选填满，不留空位。
        val curatedCap =
            if (externalEligible.isEmpty()) {
                limit
            } else {
                ceil(limit * (1.0 - EXTERNAL_MAX_RATIO)).toInt()
            }
        val curated = pickCurated(curatedAll, curatedCap, nowMs)

        // 外部席位双上限：占总量 ≤30%，且不超过精选数的 3/7（精选稀疏时不靠外部凑量）。
        val externalSlots =
            minOf(
                limit - curated.size,
                floor(limit * EXTERNAL_MAX_RATIO).toInt(),
                floor(curated.size * EXTERNAL_MAX_RATIO / (1.0 - EXTERNAL_MAX_RATIO)).toInt(),
            ).coerceAtLeast(0)
        val external = pickExternal(externalEligible.sortedByDescending { hotScore(it.video, nowMs) }, externalSlots, limit)

        return interleave(curated, external)
    }

    private fun isPlayableLongForm(video: Video): Boolean =
        !video.isShort && !video.isLive && !video.isUpcoming && !video.isScheduledLive

    private fun ageMs(video: Video, nowMs: Long): Long? =
        video.timestamp.takeIf { it > 0 }?.let { nowMs - it }

    private fun pickCurated(
        curated: List<HotItem>,
        cap: Int,
        nowMs: Long,
    ): List<HotItem> {
        val playable = curated.filter { isPlayableLongForm(it.video) }
        val fresh =
            playable.filter { item ->
                val age = ageMs(item.video, nowMs)
                age == null || age <= WINDOW_DAYS * DAY_MS
            }
        val older = playable.filterNot { it in fresh }.sortedByDescending { hotScore(it.video, nowMs) }
        val picked = mutableListOf<HotItem>()
        val perChannel = mutableMapOf<String, Int>()
        // 14 天内优先；不够再以更早精选补位（仍守同作者前 20 ≤2）。
        // 热门按热度排行(播放增速),与首页时间序关注流拉开;首页同序是两页一样的根因。
        for (item in fresh.sortedByDescending { hotScore(it.video, nowMs) } + older) {
            if (picked.size >= cap) break
            val count = perChannel[item.video.channelId] ?: 0
            val channelCap = if (picked.size < 20) 2 else 4
            if (count >= channelCap) continue
            picked.add(item)
            perChannel[item.video.channelId] = count + 1
        }
        return picked
    }

    /** 热度分:播放量对数 + 新鲜加成,同供给下热门顺序与首页时间序不同。 */
    private fun hotScore(video: Video, nowMs: Long): Double {
        val ageDays = ((ageMs(video, nowMs) ?: (7 * DAY_MS)).coerceAtLeast(0) / DAY_MS.toDouble())
        val views = kotlin.math.ln(1.0 + video.viewCount.coerceAtLeast(0).toDouble())
        return views * 2.0 - ageDays * 0.35
    }

    private fun isExternalEligible(
        video: Video,
        nowMs: Long,
    ): Boolean {
        if (!isPlayableLongForm(video)) return false
        // 时长未知（0）按未核处理：外部原料宁缺毋滥。
        if (video.duration !in MIN_EXTERNAL_DURATION_SEC..MAX_EXTERNAL_DURATION_SEC) return false
        val age = ageMs(video, nowMs) ?: return false
        return age in -DAY_MS..WINDOW_DAYS * DAY_MS
    }

    private fun pickExternal(
        eligible: List<HotItem>,
        slots: Int,
        limit: Int,
    ): List<HotItem> {
        if (slots <= 0) return emptyList()
        val perAuthorCap = maxOf(1, limit / 30)
        val musicCap = floor(slots * MUSIC_ENTERTAINMENT_MAX_RATIO).toInt()
        // 单语言上限 60%：另一语言无候选时也不让外部席位全被一种语言占满（中英各 ≥40%）。
        val perLanguageCap = ceil(slots * 0.6).toInt()
        val picked = mutableListOf<HotItem>()
        val perAuthor = mutableMapOf<String, Int>()
        val perLanguage = mutableMapOf<PoolLanguage, Int>()
        var musicCount = 0
        val remaining = eligible.toMutableList()

        fun acceptable(item: HotItem): Boolean {
            if ((perAuthor[item.video.channelId] ?: 0) >= perAuthorCap) return false
            if ((perLanguage[item.language] ?: 0) >= perLanguageCap) return false
            if (isMusicOrEntertainment(item.video) && musicCount >= musicCap) return false
            return true
        }

        while (picked.size < slots && remaining.isNotEmpty()) {
            // 优先补当前较少的语言，使中英尽量均衡；该语言无可取时退到另一语言。
            val zh = perLanguage[PoolLanguage.ZH] ?: 0
            val en = perLanguage[PoolLanguage.EN] ?: 0
            val preferred = if (zh <= en) PoolLanguage.ZH else PoolLanguage.EN
            val next =
                remaining.firstOrNull { it.language == preferred && acceptable(it) }
                    ?: remaining.firstOrNull { acceptable(it) }
                    ?: break
            remaining.remove(next)
            picked.add(next)
            perAuthor[next.video.channelId] = (perAuthor[next.video.channelId] ?: 0) + 1
            perLanguage[next.language!!] = (perLanguage[next.language] ?: 0) + 1
            if (isMusicOrEntertainment(next.video)) musicCount++
        }
        return picked
    }

    private fun isMusicOrEntertainment(video: Video): Boolean =
        video.isMusic ||
            video.category?.equals("Music", ignoreCase = true) == true ||
            video.category?.equals("Entertainment", ignoreCase = true) == true

    /** 外部条目语言判定：标题+频道名 CJK 占优判中文、拉丁字母占优判英文，其余（语言不明）返回 null 剔除。 */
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

    /** 外部条目均匀插进精选序列，不整段堆在尾部；精选相对顺序不变。 */
    private fun interleave(
        curated: List<HotItem>,
        external: List<HotItem>,
    ): List<HotItem> {
        if (external.isEmpty()) return curated
        if (curated.isEmpty()) return external
        val out = mutableListOf<HotItem>()
        var extIndex = 0
        val step = curated.size.toDouble() / external.size
        var nextInsertAt = step
        curated.forEachIndexed { index, item ->
            out.add(item)
            while (extIndex < external.size && index + 1 >= nextInsertAt) {
                out.add(external[extIndex++])
                nextInsertAt += step
            }
        }
        while (extIndex < external.size) out.add(external[extIndex++])
        return out
    }
}
