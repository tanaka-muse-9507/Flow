package io.github.aedev.flow.data.liuguang

import io.github.aedev.flow.data.model.Video
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** 热门一个候选源：区域+垂类+形态长尾词，带来源标注与语言组。 */
data class HotQuery(
    val query: String,
    val label: String,
    val language: PoolLanguage,
)

/**
 * 热门词表治理：中英各 14 个长尾词（区域+垂类+形态，不用宽词），按日轮换子集顺序，
 * 避免每天同词同结果。旧 7 词保留为种子并入池中。
 */
object HotQueryPool {
    val zh: List<HotQuery> =
        listOf(
            HotQuery("香港 新闻 分析", "港澳台·新闻", PoolLanguage.ZH),
            HotQuery("台灣 新聞 深度", "港澳台·新闻", PoolLanguage.ZH),
            HotQuery("澳門 新聞 專題", "港澳台·新闻", PoolLanguage.ZH),
            HotQuery("中国 内地 时事 深度 分析", "内地·时事", PoolLanguage.ZH),
            HotQuery("美国 华语 新闻 分析", "美国·新闻", PoolLanguage.ZH),
            HotQuery("财经 新闻 分析 长视频", "财经·分析", PoolLanguage.ZH),
            HotQuery("科技 新闻 深度 解析", "科技·深度", PoolLanguage.ZH),
            HotQuery("纪录片 人文 深度 长视频", "人文·纪录片", PoolLanguage.ZH),
            HotQuery("國際 新聞 分析 專題", "国际·新闻", PoolLanguage.ZH),
            HotQuery("台灣 科技 產業 分析", "港澳台·科技", PoolLanguage.ZH),
            HotQuery("香港 财经 市场 分析", "港澳台·财经", PoolLanguage.ZH),
            HotQuery("历史 人文 纪录片 讲解", "人文·历史", PoolLanguage.ZH),
            HotQuery("科学 普及 深度 讲解 长视频", "科学·讲解", PoolLanguage.ZH),
            HotQuery("社会 观察 深度 报道", "社会·报道", PoolLanguage.ZH),
        )

    val en: List<HotQuery> =
        listOf(
            HotQuery("US news analysis today", "US·新闻", PoolLanguage.EN),
            HotQuery("UK news analysis today", "UK·新闻", PoolLanguage.EN),
            HotQuery("global technology news documentary", "全球·科技", PoolLanguage.EN),
            HotQuery("China economy technology analysis documentary", "内地·财经", PoolLanguage.EN),
            HotQuery("Taiwan Hong Kong society documentary", "港澳台·社会", PoolLanguage.EN),
            HotQuery("world economy analysis documentary", "全球·财经", PoolLanguage.EN),
            HotQuery("science documentary explained long form", "科学·纪录片", PoolLanguage.EN),
            HotQuery("history documentary deep dive", "人文·历史", PoolLanguage.EN),
            HotQuery("geopolitics analysis documentary", "国际·地缘", PoolLanguage.EN),
            HotQuery("technology industry analysis documentary", "科技·产业", PoolLanguage.EN),
            HotQuery("climate science documentary explained", "科学·气候", PoolLanguage.EN),
            HotQuery("business markets analysis today", "财经·市场", PoolLanguage.EN),
            HotQuery("culture society documentary essay", "人文·社会", PoolLanguage.EN),
            HotQuery("space science documentary explained", "科学·太空", PoolLanguage.EN),
        )

    /** 按日轮换：中英各旋转起点后交错，保证首批中英均衡且每天子集不同。 */
    fun rotated(epochDay: Long): List<HotQuery> {
        fun rotate(
            list: List<HotQuery>,
            offset: Int,
        ): List<HotQuery> {
            if (list.isEmpty()) return list
            val start = ((offset % list.size) + list.size) % list.size
            return list.drop(start) + list.take(start)
        }
        val zhRotated = rotate(zh, (epochDay % zh.size).toInt())
        val enRotated = rotate(en, ((epochDay * 5 + 3) % en.size).toInt())
        val out = mutableListOf<HotQuery>()
        for (i in 0 until maxOf(zhRotated.size, enRotated.size)) {
            zhRotated.getOrNull(i)?.let(out::add)
            enRotated.getOrNull(i)?.let(out::add)
        }
        return out
    }
}

/**
 * 热门诊断计数：默认关，关时不记录不输出；只记计数与来源类别，不记标题/频道/词表原文。
 * 开关复用现有诊断开关（设置›诊断›记录首页快照，默认关），由 RegionalHotViewModel 同步进来。
 */
object HotDiagnosticsGate {
    @Volatile
    var enabled: Boolean = false
}

data class HotDiagnostics(
    val funnel: HotFunnel = HotFunnel(),
    val requests: Int = 0,
    val requestFailures: Int = 0,
    val circuitBreaks: Int = 0,
    val batches: Int = 0,
    val degradedLevel: Int = 0,
    val curatedFillCount: Int = 0,
    val firstFrameFromCache: Boolean = false,
    val settledItems: Int = 0,
) {
    /** 一行脱敏计数，进诊断报告；不含标题、频道名与词表原文。 */
    fun toLogLine(): String =
        "hot funnel raw=${funnel.raw} deduped=${funnel.deduped} excluded=${funnel.excludedSeen} " +
            "shortsLive=${funnel.shortsLive} duration=${funnel.duration} noise=${funnel.noise} " +
            "stale=${funnel.stale} missingTs=${funnel.missingTimestamp} langUnknown=${funnel.languageUnknown} " +
            "curatedChannel=${funnel.curatedChannel} eligible=${funnel.eligible} picked=${funnel.picked} " +
            "zh=${funnel.pickedZh} en=${funnel.pickedEn} requests=$requests failures=$requestFailures " +
            "circuits=$circuitBreaks batches=$batches degraded=$degradedLevel curatedFill=$curatedFillCount " +
            "fromCache=$firstFrameFromCache settled=$settledItems first20=${funnel.first20Categories}"
}

/**
 * 启动期供给门控与跨面共享快照：首页已曝光供热门外部供给去重，精选候选（与已曝光同批）
 * 供外部不足时一次补位——补位排除集不得再含 homeExposedIds，否则补位恒为 0。
 * 首页/热门就绪信号供 slogan 覆盖层决定淡出时机。进程级，暖启动不重播 slogan。
 */
object LiuguangSupplyGate {
    @Volatile
    var homeExposedIds: Set<String> = emptySet()

    @Volatile
    var curatedCandidates: List<Video> = emptyList()

    val homeReady = MutableStateFlow(false)
    val hotReady = MutableStateFlow(false)

    /**
     * 首页预制供给是否落定（RSS 成功/失败/为空、或 wave1 整体失败）。
     * 落定前首页只出缓存/骨架，空态不得抢先；落定后仍空才是真失败出空态。
     */
    val homeSupplySettled = MutableStateFlow(false)

    /** 脱敏诊断计数：缓存条数/预制供给条数/过滤后条数，只记数不记内容。 */
    @Volatile var diagCacheCount: Int = -1
    @Volatile var diagSupplyCount: Int = -1
    @Volatile var diagKeptCount: Int = -1

    @Volatile
    var splashShown: Boolean = false
}

/** 热门缓存编解码：只存外部合格条目的卡片字段，不存精选补位（防身份污染）。 */
object HotCacheCodec {
    fun encode(
        items: List<HotItem>,
        savedAtMs: Long,
    ): String {
        val array = JSONArray()
        for (item in items.filter { it.source == HotSource.EXTERNAL_RECOMMENDATION }) {
            val v = item.video
            array.put(
                JSONObject()
                    .put("id", v.id)
                    .put("title", v.title)
                    .put("channelName", v.channelName)
                    .put("channelId", v.channelId)
                    .put("thumbnailUrl", v.thumbnailUrl)
                    .put("duration", v.duration)
                    .put("viewCount", v.viewCount)
                    .put("uploadDate", v.uploadDate)
                    .put("timestamp", v.timestamp)
                    .put("timestampIsExact", v.timestampIsExact)
                    .put("channelThumbnailUrl", v.channelThumbnailUrl)
                    .put("category", v.category ?: JSONObject.NULL)
                    .put("isMusic", v.isMusic)
                    .put("channelHandle", v.channelHandle ?: JSONObject.NULL)
                    .put("language", item.language?.name ?: JSONObject.NULL)
                    .put("sourceLabel", item.sourceLabel),
            )
        }
        return JSONObject().put("savedAt", savedAtMs).put("items", array).toString()
    }

    fun decode(text: String): Pair<Long, List<HotItem>>? =
        runCatching {
            val root = JSONObject(text)
            val array = root.optJSONArray("items") ?: return null
            val items = mutableListOf<HotItem>()
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isBlank()) continue
                items.add(
                    HotItem(
                        video =
                            Video(
                                id = id,
                                title = o.optString("title"),
                                channelName = o.optString("channelName"),
                                channelId = o.optString("channelId"),
                                thumbnailUrl = o.optString("thumbnailUrl"),
                                duration = o.optInt("duration"),
                                viewCount = o.optLong("viewCount"),
                                uploadDate = o.optString("uploadDate"),
                                timestamp = o.optLong("timestamp"),
                                timestampIsExact = o.optBoolean("timestampIsExact"),
                                channelThumbnailUrl = o.optString("channelThumbnailUrl"),
                                category = o.optString("category").takeIf { it.isNotBlank() && it != "null" },
                                isMusic = o.optBoolean("isMusic"),
                                channelHandle = o.optString("channelHandle").takeIf { it.isNotBlank() && it != "null" },
                            ),
                        source = HotSource.EXTERNAL_RECOMMENDATION,
                        language = runCatching { PoolLanguage.valueOf(o.optString("language")) }.getOrNull(),
                        sourceLabel = o.optString("sourceLabel"),
                    ),
                )
            }
            root.optLong("savedAt") to items
        }.getOrNull()
}
