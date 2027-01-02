package io.github.aedev.flow.data.liuguang

import io.github.aedev.flow.data.model.Video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HotGrowthSupplyTest {
    private val now = 1_700_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun video(
        id: String,
        channelId: String,
        title: String = "Some long form video title",
        duration: Int = 900,
        ageDays: Long = 1,
        isShort: Boolean = false,
        category: String? = null,
    ) = Video(
        id = id,
        title = title,
        channelName = "Channel $channelId",
        channelId = channelId,
        thumbnailUrl = "",
        duration = duration,
        viewCount = 200_000,
        uploadDate = "",
        timestamp = now - ageDays * day,
        timestampIsExact = true,
        category = category,
        isShort = isShort,
    )

    @Test
    fun hotExternalFirstWithHardFiltersAndLanguageSoftCap() {
        val curated =
            (0 until 28).map { i ->
                video("seed$i", "seed-channel-${i / 2}", title = "精选视频标题第${i}期")
            }
        val external =
            (0 until 30).map { i ->
                val zh = i % 2 == 0
                video(
                    "ext$i",
                    "ext-channel-$i",
                    title = if (zh) "外部推荐的中文长视频标题$i" else "External recommended long video $i",
                )
            } + listOf(
                video("ext-short", "ext-s", isShort = true),
                video("ext-too-short", "ext-t", duration = 60),
                video("ext-old", "ext-o", ageDays = 20),
                video("ext-unknown-duration", "ext-u", duration = 0),
            )
        val seedIds = curated.map { it.id }.toSet()
        val items =
            HotFeedFilter.select(curated + external, { v ->
                if (v.id in seedIds) HotSource.CURATED_SEED else HotSource.EXTERNAL_RECOMMENDATION
            }, now)
        // 外部充足时只出外部,精选不进热门;硬过滤条目不出现。
        assertTrue(items.isNotEmpty())
        assertTrue(items.all { it.source == HotSource.EXTERNAL_RECOMMENDATION })
        assertTrue(items.none { it.video.isShort })
        assertTrue(items.none { it.video.id in setOf("ext-short", "ext-too-short", "ext-old", "ext-unknown-duration") })
        val zh = items.count { it.language == PoolLanguage.ZH }
        val en = items.count { it.language == PoolLanguage.EN }
        assertTrue(zh * 5 <= items.size * 3 + 5)
        assertTrue(en * 5 <= items.size * 3 + 5)
    }

    @Test
    fun hotBatchExcludesWatchedAndHomeExposedAndCapsChannel() {
        val candidates =
            (0 until 20).map { i ->
                HotItem(
                    video("c$i", "same-channel", title = "外部中文长视频标题第${i}期"),
                    HotSource.EXTERNAL_RECOMMENDATION,
                )
            } + (0 until 20).map { i ->
                HotItem(
                    video("d$i", "channel-$i", title = "External long video number $i"),
                    HotSource.EXTERNAL_RECOMMENDATION,
                )
            }
        val picked =
            HotFeedFilter.selectBatch(
                candidates = candidates,
                excludedIds = setOf("d0", "d1"),
                displayed = emptyList(),
                targetNew = 30,
                nowMs = now,
            )
        assertTrue(picked.none { it.video.id in setOf("d0", "d1") })
        assertTrue(picked.count { it.video.channelId == "same-channel" } <= 2)
    }

    @Test
    fun curatedFillTopsUpToTwentyWhenExternalBelowThreshold() {
        // 回归：补位候选与首页已曝光同批，排除集只含已看时必须真补上（旧排除集含已曝光恒补 0）。
        val displayed =
            (0 until 6).map { i ->
                HotItem(video("ext$i", "ext-channel-$i"), HotSource.EXTERNAL_RECOMMENDATION)
            }
        val homeKept =
            (0 until 30).map { i ->
                HotItem(
                    video("seed$i", "seed-channel-${i / 5}", title = "精选视频标题第${i}期"),
                    HotSource.CURATED_SEED,
                )
            }
        val fill =
            HotFeedFilter.curatedFill(
                curated = homeKept,
                excludedIds = setOf("seed0"),
                displayed = displayed,
                cap = 20 - displayed.size,
                nowMs = now,
            )
        assertEquals(14, fill.size)
        assertTrue(fill.none { it.video.id == "seed0" })
        assertEquals(20, displayed.size + fill.size)
    }

    @Test
    fun hotQueryPoolRotatesAndCacheCodecRoundTrips() {
        assertEquals(14, HotQueryPool.zh.size)
        assertEquals(14, HotQueryPool.en.size)
        val day1 = HotQueryPool.rotated(100).map { it.query }
        val day2 = HotQueryPool.rotated(101).map { it.query }
        assertEquals(day1.toSet(), day2.toSet())
        assertTrue(day1 != day2)
        val item =
            HotItem(
                video("x1", "chan", title = "外部中文长视频标题"),
                HotSource.EXTERNAL_RECOMMENDATION,
                PoolLanguage.ZH,
                "港澳台·新闻",
            )
        val decoded = HotCacheCodec.decode(HotCacheCodec.encode(listOf(item), 123L))
        assertEquals(123L, decoded?.first)
        assertEquals("x1", decoded?.second?.firstOrNull()?.video?.id)
        assertEquals("港澳台·新闻", decoded?.second?.firstOrNull()?.sourceLabel)
    }

    @Test
    fun hotFirstScreenNewsCappedAndBalanced() {
        // step11 回归：时事/报道/地缘与新闻同计，首屏新闻 ≤1/4、非新闻多数。
        val labels = listOf(
            "内地·时事", "美国·新闻", "US·新闻", "UK·新闻", "国际·地缘", "社会·报道",
            "港澳台·新闻", "内地·时事", "美国·新闻", "国际·新闻",
        )
        val news = labels.mapIndexed { i, label ->
            HotItem(
                video("n$i", "news-chan-$i", title = "时政长视频标题第${i}期"),
                HotSource.EXTERNAL_RECOMMENDATION, PoolLanguage.ZH, label,
            )
        }
        val nonNewsLabels = listOf("科技·深度", "财经·分析", "人文·纪录片", "生活·美食")
        val nonNews = (0 until 30).map { i ->
            HotItem(
                video(
                    "t$i", "chan-$i",
                    title = if (i % 2 == 0) "科技财经人文长视频第${i}期" else "Long form documentary number $i",
                ),
                HotSource.EXTERNAL_RECOMMENDATION,
                if (i % 2 == 0) PoolLanguage.ZH else PoolLanguage.EN,
                nonNewsLabels[i % nonNewsLabels.size],
            )
        }
        val picked = HotFeedFilter.selectBatch(news + nonNews, emptySet(), emptyList(), 20, now)
        val first20 = HotFeedFilter.rebalanceFirstScreen(picked).take(20)
        val newsCount = first20.count { HotFeedFilter.canonicalCategory(it) == HotCategory.NEWS }
        assertTrue("first20 news=$newsCount", newsCount <= 5)
        assertTrue(first20.take(8).count { HotFeedFilter.canonicalCategory(it) == HotCategory.NEWS } <= 2)
        assertTrue(newsCount * 2 < first20.size)
        // 缓存旧序新闻占满：重排后首屏 8 条新闻 ≤2。
        val cached = news + nonNews.take(20)
        val rebalanced = HotFeedFilter.rebalanceFirstScreen(cached)
        assertTrue(rebalanced.take(8).count { HotFeedFilter.canonicalCategory(it) == HotCategory.NEWS } <= 2)
        assertTrue(rebalanced.take(20).count { HotFeedFilter.canonicalCategory(it) == HotCategory.NEWS } <= 5)
    }

    @Test
    fun politicalVentingAndCryptoFilteredNeutralKept() {
        fun reason(title: String) =
            HotFeedFilter.rejectReason(video("v", "c", title = title), now, 14)
        assertEquals(HotFeedFilter.Reject.NOISE, reason("抹黑中国唱衰崩溃的站队宣泄长视频"))
        assertEquals(HotFeedFilter.Reject.NOISE, reason("币圈带单比特币暴富长视频"))
        assertEquals(HotFeedFilter.Reject.NOISE, reason("https://example.com/some/link"))
        // 中立拆解动机利益留下。
        assertEquals(null, reason("拆解各方动机与利益的时政分析长视频"))
        assertEquals(null, reason("科技产业供应链深度解析长视频"))
    }

    @Test
    fun growthCardsMergeEvidenceAndObserveSeeds() {
        val evidence =
            listOf(
                GrowthEvidence("e1", "zh-xiaolin", "candidate-a", GrowthSignal.COLLABORATION, now, true),
                GrowthEvidence("e2", "en-coldfusion", "candidate-a", GrowthSignal.EXPLICIT_RECOMMENDATION, now, true),
                GrowthEvidence("e3", "zh-xiaolin", "zh-banfo", GrowthSignal.COLLABORATION, now, true),
            )
        val cards = GrowthSupply.cards(evidence, now)
        val candidate = cards.first { it.targetChannelKey == "candidate-a" }
        assertTrue(candidate.trialEligible)
        assertEquals(2, candidate.formalAuthorCount)
        assertEquals(listOf("zh-xiaolin", "en-coldfusion").toSet(), candidate.sourceChannelKeys.toSet())
        // 已是正式池者不进候选；观察种子（含不良林）垫后供数。
        assertTrue(cards.none { it.targetChannelKey == "zh-banfo" })
        assertTrue(cards.any { it.targetChannelKey == "obs-bulianglin" && it.observeSeed })
        assertEquals(1, GrowthSupply.trialCards(cards, totalShown = 24).size)
    }

    @Test
    fun threeTierPersonalFirstProMediaNewsOnlyInstitutionOut() {
        fun item(id: String, channel: String, title: String, label: String) = HotItem(
            video(id, "chan-$id", title = title).copy(channelName = channel),
            HotSource.EXTERNAL_RECOMMENDATION, PoolLanguage.ZH, label,
        )
        // 个人博主财经/科技可进；机构号财经不进；BBC 只进新闻不进财经。
        val personalFinance = item("p1", "小明聊投资", "台股财报与公司投资分析长视频", "港澳台·财经")
        val institutionFinance = item("i1", "第一财经", "台股财报与公司投资分析长视频", "内地·财经")
        val bbcNews = item("b1", "BBC News 中文", "国际时政新闻分析长视频", "国际·新闻")
        val bbcFinance = item("b2", "BBC News 中文", "台股财报与公司投资分析长视频", "国际·财经")
        val tvNews = item("t1", "某电视台新闻", "国际时政新闻分析长视频", "内地·新闻")
        assertEquals(HotTier.PERSONAL, HotFeedFilter.tierOf(personalFinance))
        assertTrue(HotFeedFilter.tierAllowed(personalFinance))
        assertTrue(!HotFeedFilter.tierAllowed(institutionFinance))
        assertTrue(HotFeedFilter.tierAllowed(bbcNews))
        assertTrue(!HotFeedFilter.tierAllowed(bbcFinance))
        assertTrue(!HotFeedFilter.tierAllowed(tvNews))
        // 宏观叙事纪录片不算财经。
        val macro = item("m1", "个人纪录片作者", "中国经济宏观叙事纪录片长视频", "内地·财经")
        assertEquals(HotCategory.HUMANITIES, HotFeedFilter.canonicalCategory(macro))
        // 夜盘台股是财经不是科技；BBC 不标 US。
        val night = item("n1", "个人财经博主", "夜盘跌509点台股杀千点分析", "港澳台·科技")
        assertEquals(HotCategory.FINANCE, HotFeedFilter.canonicalCategory(night))
        assertTrue(HotFeedFilter.relabel(bbcNews).sourceLabel.startsWith("国际"))
    }

    @Test
    fun hotQualityGateAndLabelDedupe() {
        // step13:25/1 播放不进热门;天崩标题党过滤;标签不重复。
        val low = video("low", "c1", title = "GitHub 项目盘点长视频").copy(viewCount = 25)
        assertEquals(HotFeedFilter.Reject.NOISE, HotFeedFilter.rejectReason(low, now, 7))
        val one = video("one", "c2", title = "日本美食探店长视频").copy(viewCount = 1)
        assertEquals(HotFeedFilter.Reject.NOISE, HotFeedFilter.rejectReason(one, now, 7))
        val vent = video("vent", "c3", title = "2027天崩開局！歷史再現引發全球股市危機")
        assertEquals(HotFeedFilter.Reject.NOISE, HotFeedFilter.rejectReason(vent, now, 7))
        val old = video("old", "c4", title = "科技深度解析长视频", ageDays = 8)
        assertEquals(HotFeedFilter.Reject.STALE, HotFeedFilter.rejectReason(old, now, HotFeedFilter.WINDOW_DAYS))
        // 定版门槛:中文1万全档、英文深度5万/生活10万/新闻15万、年龄衰减。
        fun gate(title: String, views: Long, lang: PoolLanguage, label: String, ageDays: Long = 1) =
            HotFeedFilter.passesHotGate(
                HotItem(video("g", "cg", title = title, ageDays = ageDays).copy(viewCount = views),
                    HotSource.EXTERNAL_RECOMMENDATION, lang, label), now)
        assertTrue(gate("股市财报分析长视频", 10_000, PoolLanguage.ZH, "财经"))
        assertTrue(!gate("股市财报分析长视频", 9_999, PoolLanguage.ZH, "财经"))
        assertTrue(gate("美食探店生活长视频", 10_000, PoolLanguage.ZH, "生活"))
        assertTrue(!gate("AI chip deep dive", 49_999, PoolLanguage.EN, "科技"))
        assertTrue(gate("AI chip deep dive", 50_000, PoolLanguage.EN, "科技"))
        assertTrue(!gate("food travel documentary", 99_999, PoolLanguage.EN, "生活"))
        assertTrue(!gate("股市财报分析长视频", 10_000, PoolLanguage.ZH, "财经", ageDays = 4))
        assertTrue(gate("股市财报分析长视频", 20_000, PoolLanguage.ZH, "财经", ageDays = 4))
        val tech = HotItem(video("t", "c5", title = "AI 芯片科技深度解析"), HotSource.EXTERNAL_RECOMMENDATION, PoolLanguage.ZH, "科技·深度")
        assertEquals("科技", HotFeedFilter.relabel(tech).sourceLabel)
        val fin = HotItem(video("f", "c6", title = "股市财报投资分析"), HotSource.EXTERNAL_RECOMMENDATION, PoolLanguage.EN, "全球·财经")
        assertEquals("财经", HotFeedFilter.relabel(fin).sourceLabel)
    }

    @Test
    fun detailSourceLabelIsTruthful() {
        // 预制池成员：池内类目 + 个人博主（硅谷101 科技）。
        val seed =
            video("v1", "any", title = "2026，AI超过了人类").copy(channelName = "硅谷101")
        assertEquals("科技 · 个人博主", HotFeedFilter.detailSourceLabel(seed))
        // 专业老牌媒体：内容判新闻 + 专业媒体层。
        val bbc =
            video("v2", "any2", title = "BBC 新闻：今日要闻").copy(channelName = "BBC News 中文")
        assertEquals("新闻 · 专业媒体", HotFeedFilter.detailSourceLabel(bbc))
        // 机构号如实标机构号，不冒充个人博主。
        val inst =
            video("v3", "any3", title = "台股夜盘跌509点").copy(channelName = "某电视台财经")
        assertEquals("财经 · 机构号", HotFeedFilter.detailSourceLabel(inst))
        // 判不出类目只标层级，不编造。
        val unknown = video("v4", "any4", title = "随便聊聊近况").copy(channelName = "路人甲")
        assertEquals("个人博主", HotFeedFilter.detailSourceLabel(unknown))
    }
}
