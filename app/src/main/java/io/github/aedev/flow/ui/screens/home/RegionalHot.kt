package io.github.aedev.flow.ui.screens.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.aedev.flow.data.liuguang.HotCacheCodec
import io.github.aedev.flow.data.liuguang.HotDiagnostics
import io.github.aedev.flow.data.liuguang.HotDiagnosticsGate
import io.github.aedev.flow.data.liuguang.HotFeedFilter
import io.github.aedev.flow.data.liuguang.HotFunnel
import io.github.aedev.flow.data.liuguang.HotItem
import io.github.aedev.flow.data.liuguang.HotQuery
import io.github.aedev.flow.data.liuguang.HotQueryPool
import io.github.aedev.flow.data.liuguang.HotSelectOptions
import io.github.aedev.flow.data.liuguang.HotSource
import io.github.aedev.flow.data.liuguang.LiuguangSupplyGate
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.local.ViewHistory
import io.github.aedev.flow.data.repository.YouTubeRepository
import io.github.aedev.flow.player.error.PlayerDiagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlin.random.Random

data class HotSupplyState(
    val items: List<HotItem> = emptyList(),
    /** 首批已定版（含补位判定）；定版前 UI 只出骨架/缓存，不出半成品。 */
    val settled: Boolean = false,
    val loadingMore: Boolean = false,
    val refreshing: Boolean = false,
    val hasMore: Boolean = true,
    val loadMoreFailed: Boolean = false,
    val fromCache: Boolean = false,
    val diagnostics: HotDiagnostics = HotDiagnostics(),
)

private class HotSourceState(
    val query: HotQuery,
) {
    var continuation: String? = null
    var exhausted: Boolean = false
    var pages: Int = 0
    var lowYieldStreak: Int = 0
    var failCount: Int = 0
    var circuitUntilMs: Long = 0L
    var inFlight: Boolean = false
}

private data class FetchOutcome(
    val source: HotSourceState,
    val items: List<HotItem>,
    val nextContinuation: String?,
    val failed: Boolean,
    val circuit: Boolean,
    val attempts: Int,
)

/**
 * 全球/区域热门供给管线（step9）：每源独立 continuation 游标分页续拉回填，
 * 并发 3、首屏请求 ≤12、续拉 ≤6、单会话 ≤40，退避重试与风控熔断分开；
 * 缓存先行、已曝光顺序冻结（只尾部追加）、精选补位首批定版后不撤。
 * activity 级共享（HomeScreen 以 activity 为 owner 取），slogan 期间即预加载。
 * 免登录、Shorts/直播硬封、垃圾过滤不靠放宽凑数（软降级只动新鲜窗/语言/同频道）。
 */
@HiltViewModel
class RegionalHotViewModel
    @Inject
    constructor(
        private val youTubeRepository: YouTubeRepository,
        private val viewHistory: ViewHistory,
        @ApplicationContext private val appContext: Context,
    ) : ViewModel() {
        private val _state = MutableStateFlow(HotSupplyState())
        val state: StateFlow<HotSupplyState> = _state

        private var started = false
        private var loading = false
        private var sources: List<HotSourceState> = emptyList()
        private var sourceCursor = 0
        private val candidatePool = LinkedHashMap<String, HotItem>()
        private val displayed = mutableListOf<HotItem>()
        private var watchedIds: Set<String> = emptySet()
        private val sessionRequests = AtomicInteger(0)
        private var requestFailures = 0
        private var circuitBreaks = 0
        private var batches = 0
        private var degradedLevel = 0
        private var fillDecided = false
        private var curatedFillCount = 0
        private var fromCache = false
        private var lastLoadMoreAtMs = 0L
        private var lastRefreshAtMs = 0L
        private val fetchSemaphore = Semaphore(CONCURRENCY)

        init {
            // 热门漏斗诊断复用现有诊断开关（设置›诊断›记录首页快照，默认关、关时全隐藏）：
            // 开关一开计数即进状态并在首批定版时写一条脱敏计数行到诊断报告，可取证。
            viewModelScope.launch {
                PlayerPreferences(appContext).homeSnapshotRecording.collect { enabled ->
                    HotDiagnosticsGate.enabled = enabled
                }
            }
        }

        fun ensureStarted() {
            if (started) return
            started = true
            viewModelScope.launch { runFirstBatch() }
        }

        fun loadMore() {
            val now = System.currentTimeMillis()
            // 补位判定未烧（候选迟到）时即使外部源已耗尽也放行一次，把补位补上。
            if (!_state.value.settled || loading || (!_state.value.hasMore && fillDecided)) return
            if (now - lastLoadMoreAtMs < LOAD_MORE_MIN_INTERVAL_MS) return
            // 全源熔断期：不发请求、不转圈，出重试入口等熔断过期，不误显结束态。
            if (!hasAvailableSource() && hasCircuitPending()) {
                if (!fillDecided) fillOnceIfNeeded(displayed)
                publish(loadMoreFailed = displayed.size < READY_TARGET)
                return
            }
            lastLoadMoreAtMs = now
            loading = true
            publish(loadingMore = true, loadMoreFailed = false)
            viewModelScope.launch {
                val before = displayed.size
                val failuresBefore = requestFailures
                fetchRounds(
                    requestBudget = LOAD_MORE_REQUEST_BUDGET,
                    targetDisplayed = before + LOAD_MORE_TARGET_NEW,
                    into = displayed,
                )
                // 首批定版时精选候选还没到（空集未烧判定）：候选到齐后在此补上，只尾部追加不撤。
                if (!fillDecided) fillOnceIfNeeded(displayed)
                loading = false
                publish(
                    loadingMore = false,
                    loadMoreFailed = displayed.size == before &&
                        (requestFailures > failuresBefore || allSourcesCircuitPending()) && hasMoreSources(),
                )
                saveCache()
            }
        }

        fun refresh() {
            val now = System.currentTimeMillis()
            if (loading) return
            if (displayed.isNotEmpty() && now - lastRefreshAtMs < REFRESH_COOLDOWN_MS) return
            lastRefreshAtMs = now
            loading = true
            publish(refreshing = true, loadMoreFailed = false)
            viewModelScope.launch {
                val deadlineMs = System.currentTimeMillis() + FIRST_SCREEN_DEADLINE_MS
                resetPipeline()
                withTimeoutOrNull((deadlineMs - System.currentTimeMillis()).coerceAtLeast(1L)) { loadWatched() }
                val fresh = mutableListOf<HotItem>()
                fetchRounds(FIRST_SCREEN_REQUEST_BUDGET, FIRST_SCREEN_TARGET, fresh, deadlineMs)
                degradeIfNeeded(fresh)
                awaitCuratedCandidates(deadlineMs, fresh)
                fillOnceIfNeeded(fresh)
                if (fresh.isNotEmpty() || displayed.isEmpty()) {
                    displayed.clear()
                    displayed.addAll(HotFeedFilter.rebalanceFirstScreen(fresh))
                    fromCache = false
                }
                loading = false
                publish(
                    refreshing = false,
                    settled = true,
                    loadMoreFailed = allSourcesCircuitPending() && displayed.size < READY_TARGET,
                )
                logDiagnosticsIfEnabled()
                LiuguangSupplyGate.hotReady.value = true
                saveCache()
            }
        }

        private suspend fun runFirstBatch() {
            loading = true
            // 首屏总时限 8s（含读缓存/已看）：到点渲染已过审结果，不等最慢源。
            val deadlineMs = System.currentTimeMillis() + FIRST_SCREEN_DEADLINE_MS
            resetPipeline()
            withTimeoutOrNull((deadlineMs - System.currentTimeMillis()).coerceAtLeast(1L)) {
                loadWatched()
                loadCache()
            }
            if (displayed.isNotEmpty()) publish(settled = false)
            fetchRounds(FIRST_SCREEN_REQUEST_BUDGET, FIRST_SCREEN_TARGET, displayed, deadlineMs)
            degradeIfNeeded(displayed)
            awaitCuratedCandidates(deadlineMs, displayed)
            fillOnceIfNeeded(displayed)
            // 定版前首屏强制均衡：分轮增量冻结序在此一次重排，定版后不再动。
            val rebalanced = HotFeedFilter.rebalanceFirstScreen(displayed)
            displayed.clear(); displayed.addAll(rebalanced)
            loading = false
            publish(
                settled = true,
                loadMoreFailed = allSourcesCircuitPending() && displayed.size < READY_TARGET,
            )
            logDiagnosticsIfEnabled()
            // 热门就绪 = 首批 ≥20 或已判定降级/补位定版；不拖 slogan（门控只卡首页）。
            LiuguangSupplyGate.hotReady.value = true
            saveCache()
        }

        private fun resetPipeline() {
            val epochDay = System.currentTimeMillis() / DAY_MS
            sources = HotQueryPool.rotated(epochDay).map { HotSourceState(it) }
            sourceCursor = 0
            candidatePool.clear()
            sessionRequests.set(0)
            requestFailures = 0
            circuitBreaks = 0
            batches = 0
            degradedLevel = 0
            fillDecided = false
            curatedFillCount = 0
        }

        private suspend fun loadWatched() {
            watchedIds = runCatching {
                viewHistory.getRecentVideoHistory(WATCHED_HISTORY_ROWS, includeShorts = false)
                    .mapTo(HashSet()) { it.videoId }
            }.getOrDefault(emptySet())
        }

        private suspend fun loadCache() {
            val cached = withContext(Dispatchers.IO) {
                runCatching {
                    val file = cacheFile()
                    if (!file.exists()) return@runCatching null
                    HotCacheCodec.decode(file.readText())
                }.getOrNull()
            } ?: return
            val (savedAt, items) = cached
            if (items.isEmpty() || System.currentTimeMillis() - savedAt > CACHE_MAX_AGE_MS) return
            val excluded = excludedIds()
            displayed.clear()
            // 缓存旧序（step10 新闻占满）载入即重排均衡，不直出。
            displayed.addAll(HotFeedFilter.rebalanceFirstScreen(items.filter { it.video.id !in excluded && HotFeedFilter.rejectReason(it.video, System.currentTimeMillis(), 30) == null && HotFeedFilter.passesHotGate(it, System.currentTimeMillis()) })) // step13 上线清洗旧缓存
            fromCache = displayed.isNotEmpty()
        }

        private suspend fun saveCache() {
            val snapshot = displayed.toList()
            if (snapshot.none { it.source == HotSource.EXTERNAL_RECOMMENDATION }) return
            withContext(Dispatchers.IO) {
                runCatching { cacheFile().writeText(HotCacheCodec.encode(snapshot, System.currentTimeMillis())) }
            }
        }

        private fun cacheFile(): File = File(appContext.cacheDir, CACHE_FILE_NAME)

        private fun excludedIds(): Set<String> = watchedIds + LiuguangSupplyGate.homeExposedIds

        private fun options(): HotSelectOptions =
            when (degradedLevel) {
                0 -> HotSelectOptions()
                1 -> HotSelectOptions(windowDays = 30)
                2 -> HotSelectOptions(windowDays = 30, languageCapRatio = 0.70)
                else -> HotSelectOptions(windowDays = 30, languageCapRatio = 0.70, perChannelBatchCap = 3)
            }

        /** 软降级阶梯：新鲜窗 14→30 → 语言 60%→70% → 同频道每批 2→3；硬过滤永不降级。 */
        private fun degradeIfNeeded(into: MutableList<HotItem>) {
            while (into.size < READY_TARGET && degradedLevel < 3) {
                degradedLevel++
                appendFromPool(into, FIRST_SCREEN_TARGET)
            }
        }

        /**
         * 精选补位候选与首页供给同批到达；首批到点时若首页还没落定，在总时限内短等，
         * 免得拿空候选把「只判定一次」烧掉。外部已够阈值时不等。
         */
        private suspend fun awaitCuratedCandidates(
            deadlineMs: Long,
            into: List<HotItem>,
        ) {
            if (into.size >= HotFeedFilter.CURATED_FILL_THRESHOLD) return
            val waitUntilMs = minOf(deadlineMs, System.currentTimeMillis() + CURATED_WAIT_MAX_MS)
            while (LiuguangSupplyGate.curatedCandidates.isEmpty() &&
                System.currentTimeMillis() < waitUntilMs
            ) {
                delay(CURATED_WAIT_POLL_MS)
            }
        }

        /** 精选补位只判定一次：外部 <10 才补到 READY_TARGET，定版后不因后续供给撤补位。 */
        private fun fillOnceIfNeeded(into: MutableList<HotItem>) {
            if (fillDecided) return
            if (into.size >= HotFeedFilter.CURATED_FILL_THRESHOLD) {
                fillDecided = true
                return
            }
            // 候选还没到（首页供给未落定）不烧判定：loadMore 时候选到齐再补，仍只补一次。
            if (LiuguangSupplyGate.curatedCandidates.isEmpty()) return
            fillDecided = true
            val curated = LiuguangSupplyGate.curatedCandidates.map {
                HotItem(it, HotSource.CURATED_SEED, sourceLabel = "精选")
            }
            // 补位候选本身就是首页已曝光那批：排除集若含 homeExposedIds，补位恒为 0（死代码）。
            // 这里只排除已看；已展示由 curatedFill 内部排除，外部供给的首页去重不受影响。
            val fill = HotFeedFilter.curatedFill(
                curated = curated,
                excludedIds = watchedIds,
                displayed = into,
                cap = READY_TARGET - into.size,
                nowMs = System.currentTimeMillis(),
            )
            curatedFillCount = fill.size
            into.addAll(fill)
        }

        private fun appendFromPool(
            into: MutableList<HotItem>,
            targetDisplayed: Int,
        ): Int {
            val excluded = excludedIds() + into.mapTo(HashSet()) { it.video.id }
            val picked = HotFeedFilter.selectBatch(
                candidates = candidatePool.values.toList(),
                excludedIds = excluded,
                displayed = into,
                targetNew = targetDisplayed - into.size,
                nowMs = System.currentTimeMillis(),
                options = options(),
            )
            into.addAll(picked)
            return picked.size
        }

        private suspend fun fetchRounds(
            requestBudget: Int,
            targetDisplayed: Int,
            into: MutableList<HotItem>,
            deadlineMs: Long = Long.MAX_VALUE,
        ) {
            var used = 0
            var rounds = 0
            while (into.size < targetDisplayed && used < requestBudget &&
                sessionRequests.get() < SESSION_REQUEST_BUDGET && rounds < MAX_ROUNDS_PER_CALL &&
                System.currentTimeMillis() < deadlineMs
            ) {
                val batch = nextSources(minOf(CONCURRENCY, requestBudget - used))
                if (batch.isEmpty()) break
                rounds++
                batches++
                val perSourceBudget = maxOf(1, (requestBudget - used) / batch.size)
                val outcomes = coroutineScope {
                    batch.map { source ->
                        async {
                            fetchSemaphore.withPermit { fetchSource(source, perSourceBudget, deadlineMs) }
                        }
                    }.map { it.await() }
                }
                // 每源至少计 1 次请求；重试次数已计入 sessionRequests，used 按会话增量对齐预算。
                used = minOf(requestBudget, used + outcomes.sumOf { maxOf(1, it.attempts) })
                mergeOutcomes(outcomes)
                appendFromPool(into, targetDisplayed)
                // 刷新走临时列表时不发布半成品,定版后一次原子替换。
                if (into === displayed) {
                    if (!_state.value.settled) {
                        val rebalanced = HotFeedFilter.rebalanceFirstScreen(displayed)
                        displayed.clear(); displayed.addAll(rebalanced)
                    }
                    publish(
                        settled = _state.value.settled,
                        loadingMore = _state.value.loadingMore,
                        refreshing = _state.value.refreshing,
                    )
                }
            }
        }

        private fun nextSources(limit: Int): List<HotSourceState> {
            if (sources.isEmpty() || limit <= 0) return emptyList()
            val now = System.currentTimeMillis()
            val picked = mutableListOf<HotSourceState>()
            var scanned = 0
            while (picked.size < limit && scanned < sources.size) {
                val source = sources[sourceCursor % sources.size]
                sourceCursor++
                scanned++
                if (source.exhausted || source.inFlight || source.pages >= MAX_PAGES_PER_SOURCE) continue
                if (source.circuitUntilMs > now) continue
                source.inFlight = true
                picked.add(source)
            }
            return picked
        }

        /** 还有可续拉的源（含熔断中未耗尽的）：熔断是暂时不可用，不是到底，hasMore 不因此变 false。 */
        private fun hasMoreSources(): Boolean =
            sessionRequests.get() < SESSION_REQUEST_BUDGET &&
                sources.any { !it.exhausted && it.pages < MAX_PAGES_PER_SOURCE }

        private fun hasAvailableSource(): Boolean {
            val now = System.currentTimeMillis()
            return sources.any { !it.exhausted && it.pages < MAX_PAGES_PER_SOURCE && it.circuitUntilMs <= now }
        }

        private fun hasCircuitPending(): Boolean {
            val now = System.currentTimeMillis()
            return sources.any { !it.exhausted && it.pages < MAX_PAGES_PER_SOURCE && it.circuitUntilMs > now }
        }

        /** 剩余源全在熔断期（无一可用）：只有此时才出重试入口，单源熔断不误报。 */
        private fun allSourcesCircuitPending(): Boolean = hasCircuitPending() && !hasAvailableSource()

        private suspend fun fetchSource(
            source: HotSourceState,
            budgetLeft: Int,
            deadlineMs: Long = Long.MAX_VALUE,
        ): FetchOutcome {
            var attempts = 0
            try {
                while (attempts <= MAX_RETRIES && attempts < budgetLeft &&
                    sessionRequests.get() < SESSION_REQUEST_BUDGET &&
                    deadlineMs - System.currentTimeMillis() >= MIN_ATTEMPT_MS
                ) {
                    attempts++
                    sessionRequests.incrementAndGet()
                    val attemptTimeoutMs =
                        minOf(REQUEST_TIMEOUT_MS, deadlineMs - System.currentTimeMillis()).coerceAtLeast(1L)
                    val result = withTimeoutOrNull(attemptTimeoutMs) {
                        youTubeRepository.searchVideoPage(source.query.query, source.continuation)
                    }
                    if (result != null && result.isSuccess) {
                        val (videos, continuation) = result.getOrThrow()
                        source.pages++
                        source.failCount = 0
                        val items = videos.map {
                            HotItem(it, HotSource.EXTERNAL_RECOMMENDATION, sourceLabel = source.query.label)
                        }
                        return FetchOutcome(source, items, continuation, failed = false, circuit = false, attempts = attempts)
                    }
                    val message = result?.exceptionOrNull()?.message?.lowercase().orEmpty()
                    val circuit = result != null && CIRCUIT_MARKERS.any { message.contains(it) }
                    if (circuit) {
                        source.circuitUntilMs = System.currentTimeMillis() + CIRCUIT_BREAK_MS
                        circuitBreaks++
                        requestFailures++
                        return FetchOutcome(source, emptyList(), null, failed = true, circuit = true, attempts = attempts)
                    }
                    val retryable = result == null || RETRYABLE_MARKERS.any { message.contains(it) }
                    if (!retryable || attempts > MAX_RETRIES) break
                    val backoffMs = RETRY_BACKOFF_MS.getOrElse(attempts - 1) { 2_500L } + Random.nextLong(0, 300)
                    val remainingMs = deadlineMs - System.currentTimeMillis()
                    if (remainingMs <= 0) break
                    delay(minOf(backoffMs, remainingMs))
                }
                // Cut off by the first-screen deadline is not the source's failure:
                // it stays available for load-more instead of marching toward exhaustion.
                if (System.currentTimeMillis() >= deadlineMs) {
                    return FetchOutcome(source, emptyList(), null, failed = true, circuit = false, attempts = attempts)
                }
                source.failCount++
                requestFailures++
                if (source.failCount >= MAX_SOURCE_FAILURES) source.exhausted = true
                return FetchOutcome(source, emptyList(), null, failed = true, circuit = false, attempts = attempts)
            } finally {
                source.inFlight = false
            }
        }

        private fun mergeOutcomes(outcomes: List<FetchOutcome>) {
            val now = System.currentTimeMillis()
            val excluded = excludedIds()
            for (outcome in outcomes) {
                if (outcome.failed) continue
                val source = outcome.source
                var newIds = 0
                var eligibleNew = 0
                for (item in outcome.items) {
                    if (candidatePool.putIfAbsent(item.video.id, item) == null) {
                        newIds++
                        if (item.video.id !in excluded &&
                            HotFeedFilter.rejectReason(item.video, now, options().windowDays) == null &&
                            HotFeedFilter.externalLanguage(item.video) != null
                        ) {
                            eligibleNew++
                        }
                    }
                }
                val next = outcome.nextContinuation
                if (next.isNullOrBlank() || next == source.continuation || newIds == 0 ||
                    source.pages >= MAX_PAGES_PER_SOURCE
                ) {
                    source.exhausted = true
                } else {
                    source.continuation = next
                }
                if (eligibleNew < LOW_YIELD_THRESHOLD) {
                    source.lowYieldStreak++
                    if (source.lowYieldStreak >= LOW_YIELD_STREAK_LIMIT) source.exhausted = true
                } else {
                    source.lowYieldStreak = 0
                }
            }
        }

        private fun publish(
            settled: Boolean = _state.value.settled,
            loadingMore: Boolean = false,
            refreshing: Boolean = false,
            loadMoreFailed: Boolean = _state.value.loadMoreFailed,
            itemsOverride: List<HotItem>? = null,
        ) {
            val items = (itemsOverride ?: displayed).toList()
            _state.value = HotSupplyState(
                items = items,
                settled = settled,
                loadingMore = loadingMore,
                refreshing = refreshing,
                hasMore = hasMoreSources(),
                loadMoreFailed = loadMoreFailed,
                fromCache = fromCache,
                diagnostics = diagnosticsSnapshot(items),
            )
        }

        private fun diagnosticsSnapshot(items: List<HotItem>): HotDiagnostics {
            if (!HotDiagnosticsGate.enabled) return HotDiagnostics()
            val funnel = HotFunnel()
            HotFeedFilter.selectBatch(
                candidates = candidatePool.values.toList(),
                excludedIds = excludedIds(),
                displayed = emptyList(),
                targetNew = maxOf(1, items.size),
                nowMs = System.currentTimeMillis(),
                options = options(),
                funnel = funnel,
            )
            return HotDiagnostics(
                funnel = funnel,
                requests = sessionRequests.get(),
                requestFailures = requestFailures,
                circuitBreaks = circuitBreaks,
                batches = batches,
                degradedLevel = degradedLevel,
                curatedFillCount = curatedFillCount,
                firstFrameFromCache = fromCache,
                settledItems = items.size,
            )
        }

        /** 诊断开时首批/刷新定版写一条脱敏计数行（只计数，不记标题/频道/词表），供诊断报告取证。 */
        private fun logDiagnosticsIfEnabled() {
            if (!HotDiagnosticsGate.enabled) return
            PlayerDiagnostics.logInfo("RegionalHot", diagnosticsSnapshot(displayed).toLogLine())
        }

        private companion object {
            const val DAY_MS = 24L * 60 * 60 * 1000
            const val CONCURRENCY = 3
            const val FIRST_SCREEN_REQUEST_BUDGET = 12
            const val FIRST_SCREEN_TARGET = 40
            const val READY_TARGET = 20
            const val LOAD_MORE_REQUEST_BUDGET = 6
            const val LOAD_MORE_TARGET_NEW = 30
            const val SESSION_REQUEST_BUDGET = 40
            const val MAX_PAGES_PER_SOURCE = 4
            const val MAX_ROUNDS_PER_CALL = 4
            const val REQUEST_TIMEOUT_MS = 10_000L
            const val FIRST_SCREEN_DEADLINE_MS = 8_000L
            const val CURATED_WAIT_POLL_MS = 100L
            const val CURATED_WAIT_MAX_MS = 3_000L
            const val MIN_ATTEMPT_MS = 250L
            const val MAX_RETRIES = 2
            const val MAX_SOURCE_FAILURES = 3
            const val CIRCUIT_BREAK_MS = 10L * 60 * 1000
            const val LOW_YIELD_THRESHOLD = 2
            const val LOW_YIELD_STREAK_LIMIT = 2
            const val LOAD_MORE_MIN_INTERVAL_MS = 400L
            const val REFRESH_COOLDOWN_MS = 60_000L
            const val WATCHED_HISTORY_ROWS = 800
            const val CACHE_FILE_NAME = "liuguang-hot-cache.json"
            const val CACHE_MAX_AGE_MS = 2L * 60 * 60 * 1000
            val RETRY_BACKOFF_MS = listOf(1_000L, 2_500L)
            val CIRCUIT_MARKERS = listOf("403", "forbidden", "bot", "login", "sign in", "captcha")
            val RETRYABLE_MARKERS = listOf("429", "500", "502", "503", "504", "timeout", "timed out")
        }
    }
