package io.github.aedev.flow.ui.screens.home

import io.github.aedev.flow.data.shorts.isShortLike

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.activity.ComponentActivity
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aedev.flow.R
import io.github.aedev.flow.data.local.HomeFeedColumns
import io.github.aedev.flow.data.local.HomeViewMode
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.liuguang.LiuguangSupplyGate
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import io.github.aedev.flow.data.local.VideoHistoryEntry
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.shorts.queue.ShortsQueueSource
import io.github.aedev.flow.player.DeepFlowManager
import io.github.aedev.flow.ui.OnTabReselected
import io.github.aedev.flow.ui.TabScrollEventBus
import io.github.aedev.flow.ui.components.layout.LocalFlowBottomInsets
import io.github.aedev.flow.ui.components.layout.floatAboveBottomChrome
import io.github.aedev.flow.ui.components.layout.navigation.FlowTab
import io.github.aedev.flow.ui.components.layout.topbar.FlowScrollAwayLayout
import io.github.aedev.flow.ui.components.layout.topbar.FlowTopBar
import io.github.aedev.flow.ui.components.layout.topbar.rememberFlowScrollAwayState
import io.github.aedev.flow.ui.components.rememberFeedGridLayout
import io.github.aedev.flow.ui.components.shared.FlowPullToRefreshBox
import io.github.aedev.flow.ui.components.shared.card.LocalVideoCardThumbnailOverlay
import io.github.aedev.flow.ui.utils.reachUnderStatusBar
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private const val MILLIS_PER_SECOND = 1000L
private const val HOME_READY_TARGET = 12
private const val HOT_LOAD_MORE_TRIGGER_REMAINING = 8

/** 流光供给分流:首页=预选博主(种子+订阅),热门=YouTube 推荐/热榜。 */
enum class LiuguangFeedMode { HOME, HOT }

// Below this a preview has shown too little to be worth resuming from; the video opens as any other.
private const val MIN_HANDOFF_POSITION_MS = 1_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onVideoClick: (Video) -> Unit,
    onOpenPreview: (Video, positionMs: Long) -> Unit,
    onShortClick: (ShortsQueueSource) -> Unit,
    onSearchClick: () -> Unit,
    showSearchAction: Boolean = true,
    onOpenShortsFeed: () -> Unit = {},
    onPlayMix: (videos: List<Video>, title: String) -> Unit = { _, _ -> },
    onOpenDownloads: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    feedMode: LiuguangFeedMode = LiuguangFeedMode.HOME,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    // 热门供给 activity 级共享:slogan 期间首页组合即预加载,切热门不重发、不现算。
    val activity = context as? ComponentActivity
    val regionalViewModel: RegionalHotViewModel =
        if (activity != null) hiltViewModel(activity) else hiltViewModel()
    val hotState by regionalViewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(regionalViewModel) { regionalViewModel.ensureStarted() }
    val rawUiState by viewModel.uiState.collectAsStateWithLifecycle()
    val homeSupplySettled by LiuguangSupplyGate.homeSupplySettled.collectAsStateWithLifecycle()
    val gridStates = rememberHomeGridStates()
    val hotEmptyText = stringResource(R.string.hot_empty)

    // 首页身份锁死预选博主:只出种子/订阅,过滤为空出骨架,外部推荐永不先占首屏。
    val homeKept =
        remember(rawUiState) {
            rawUiState.videos.filter { video ->
                if (video.isShortLike()) {
                    false
                } else {
                    val kind = rawUiState.origins[video.id]?.kind
                    kind == HomeCardOrigin.Kind.LIUGUANG_SEED ||
                        kind == HomeCardOrigin.Kind.SUBSCRIPTION ||
                        io.github.aedev.flow.data.liuguang.SeedPool.isPoolChannel(
                            video.channelId, video.channelHandle, video.channelName,
                        )
                }
            }
        }
    var displayedHome by remember { mutableStateOf<List<Video>>(emptyList()) }
    // 胶囊/下拉主动应用新批次:整表替换,不看滚动位置(点胶囊必须真刷新)。
    val newVideosTick by viewModel.newVideosAppliedTick.collectAsStateWithLifecycle()
    var forceReplaceHome by remember { mutableStateOf(false) }
    LaunchedEffect(newVideosTick) { if (newVideosTick > 0) forceReplaceHome = true }
    var adoptedRefreshTime by remember { mutableStateOf(0L) }
    var hadPendingFeed by remember { mutableStateOf(false) }
    LaunchedEffect(homeKept, rawUiState.lastRefreshTime, rawUiState.pendingFeed, feedMode) {
        if (feedMode != LiuguangFeedMode.HOME) return@LaunchedEffect
        // 供热门外部供给去重（已曝光）与一次补位（精选候选）：两者同批，
        // 补位排除集不得再含 homeExposedIds，否则补位恒为 0（见 RegionalHot.fillOnceIfNeeded）。
        LiuguangSupplyGate.diagKeptCount = homeKept.size
        LiuguangSupplyGate.homeExposedIds = homeKept.mapTo(HashSet()) { it.id }
        LiuguangSupplyGate.curatedCandidates = homeKept
        if (homeKept.isEmpty()) return@LaunchedEffect
        val atTop =
            gridStates.feed.firstVisibleItemIndex == 0 && gridStates.feed.firstVisibleItemScrollOffset == 0
        val pendingSettled = hadPendingFeed && rawUiState.pendingFeed == null
        hadPendingFeed = rawUiState.pendingFeed != null
        displayedHome =
            when {
                forceReplaceHome -> { forceReplaceHome = false; homeKept }
                displayedHome.isEmpty() -> homeKept
                // 后台新批次:顶部且刷新/待定批次落定才整表原子替换;已下滑只尾部追加,不跳滚动。
                atTop && (pendingSettled || rawUiState.lastRefreshTime != adoptedRefreshTime) -> homeKept
                else -> mergeStableHome(displayedHome, homeKept)
            }
        adoptedRefreshTime = rawUiState.lastRefreshTime
        if (displayedHome.size >= HOME_READY_TARGET) LiuguangSupplyGate.homeReady.value = true
    }
    LaunchedEffect(homeSupplySettled, displayedHome.size, feedMode) {
        if (feedMode != LiuguangFeedMode.HOME) return@LaunchedEffect
        // 就绪只认预制真上屏或供给落定；wave1 落定但预制未到不算就绪（旧逻辑放行空态）。
        if (displayedHome.size >= HOME_READY_TARGET || homeSupplySettled) {
            LiuguangSupplyGate.homeReady.value = true
        }
    }
    // 首屏封面预取:slogan 等候期内把首页/热门前几张图进 Coil 缓存,进页不白图。
    LaunchedEffect(displayedHome.firstOrNull()?.id, hotState.items.firstOrNull()?.video?.id) {
        val loader = SingletonImageLoader.get(context)
        (displayedHome.take(8) + hotState.items.take(8).map { it.video }).forEach { video ->
            if (video.thumbnailUrl.isNotBlank()) {
                loader.enqueue(ImageRequest.Builder(context).data(video.thumbnailUrl).build())
            }
        }
    }
    // 热门滑到底补货:接近尾部触发续拉,已曝光顺序冻结只追加。
    LaunchedEffect(feedMode, gridStates, hotState.items.size, hotState.settled) {
        if (feedMode != LiuguangFeedMode.HOT) return@LaunchedEffect
        snapshotFlow {
            gridStates.feed.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        }.collect { lastVisible ->
            if (hotState.settled && hotState.items.isNotEmpty() &&
                lastVisible >= hotState.items.size - HOT_LOAD_MORE_TRIGGER_REMAINING
            ) {
                regionalViewModel.loadMore()
            }
        }
    }

    val uiState =
        remember(rawUiState, feedMode, hotState, displayedHome, hotEmptyText, homeSupplySettled) {
            if (feedMode == LiuguangFeedMode.HOME) {
                rawUiState.copy(
                    videos = displayedHome,
                    shorts = emptyList(),
                    // 空态只在供给落定后出现；此前骨架等待，缓存先行由 displayedHome 承接。
                    isLoading = homeFirstFrameLoading(displayedHome.size, homeSupplySettled),
                )
            } else {
                // 热门首帧只出已稳定批次:缓存或首批定版;等待期骨架,不拿半成品池/精选先露脸。
                val stableItems = if (hotState.settled || hotState.fromCache) hotState.items else emptyList()
                rawUiState.copy(
                    videos = stableItems.map { it.video },
                    shorts = emptyList(),
                    posts = emptyList(),
                    isLoading = !hotState.settled && stableItems.isEmpty(),
                    isRefreshing = hotState.refreshing,
                    isLoadingMore = hotState.loadingMore,
                    hasMorePages = hotState.hasMore,
                    loadMoreFailed = hotState.loadMoreFailed,
                    error = if (hotState.settled && stableItems.isEmpty()) hotEmptyText else null,
                    pendingFeed = null,
                    sourceLabels = stableItems.associate { it.video.id to it.sourceLabel },
                )
            }
        }
    val preferences = remember(context) { PlayerPreferences(context) }
    val topBarHideOnScroll by preferences.topBarHideOnScroll.collectAsStateWithLifecycle(initialValue = true)
    val homeViewMode by preferences.homeViewMode.collectAsStateWithLifecycle(initialValue = HomeViewMode.GRID)
    val homeFeedColumns by preferences.homeFeedColumns.collectAsStateWithLifecycle(initialValue = HomeFeedColumns.TWO)
    val homeFeedEnabled by preferences.homeFeedEnabled.collectAsStateWithLifecycle(initialValue = true)
    val refreshHomeOnReselect by preferences.refreshHomeOnReselect.collectAsStateWithLifecycle(initialValue = true)
    val showAppLogoIcon by preferences.showAppLogoIcon.collectAsStateWithLifecycle(initialValue = true)
    val deepFlowActive by preferences.deepFlowActive.collectAsStateWithLifecycle(initialValue = false)

    val coroutineScope = rememberCoroutineScope()
    val chips by viewModel.chips.collectAsStateWithLifecycle()
    val headerState = rememberFlowScrollAwayState()
    val headerSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val snackbarHostState = remember { SnackbarHostState() }
    val refreshFailed = stringResource(R.string.home_refresh_failed)
    val retryLabel = stringResource(R.string.retry)

    // 首页空白时新视频直接上屏,不扣在按钮后面。
    LaunchedEffect(rawUiState.pendingFeed, uiState.videos.isEmpty()) {
        if (rawUiState.pendingFeed != null && uiState.videos.isEmpty()) viewModel.showNewVideos()
    }
    LaunchedEffect(viewModel) {
        viewModel.refreshFailures.collectLatest {
            val result = snackbarHostState.showSnackbar(refreshFailed, actionLabel = retryLabel, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.refreshFeed()
        }
    }
    val resources = LocalResources.current
    LaunchedEffect(viewModel) {
        viewModel.accountFeedFallbacks.collectLatest { message ->
            snackbarHostState.showSnackbar(resources.getString(message), duration = SnackbarDuration.Short)
        }
    }

    HomeFeedEffects(
        viewModel = viewModel,
        uiState = uiState,
        chips = chips,
        gridStates = gridStates,
        homeFeedEnabled = homeFeedEnabled,
        refreshHomeOnReselect = refreshHomeOnReselect,
    )

    val previewViewModel: HomePreviewViewModel = hiltViewModel()
    HomePreviewEffects(
        viewModel = previewViewModel,
        gridState = gridStates.feed,
        videos = uiState.videos,
        enabled = homeFeedEnabled && chips.isAll && homeViewMode != HomeViewMode.LIST,
    )
    val openVideo: (Video) -> Unit = { video ->
        viewModel.noteOpened(video.id)
        val previewedTo = previewViewModel.openAt(video.id)
        if (previewedTo != null && previewedTo >= MIN_HANDOFF_POSITION_MS) onOpenPreview(video, previewedTo) else onVideoClick(video)
    }
    val previewOverlay =
        rememberHomePreviewOverlay(previewViewModel) { videoId ->
            uiState.videos.firstOrNull { it.id == videoId }?.let(openVideo)
        }

    val haptic = LocalHapticFeedback.current
    val homeLabel = stringResource(R.string.nav_home)
    val deepFlowLabel = stringResource(R.string.deep_flow_mode_title)
    val reselectHome: () -> Unit = { TabScrollEventBus.emitScrollToTop(FlowTab.Home.route) }
    val toggleDeepFlow: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        coroutineScope.launch { DeepFlowManager.toggle(context) }
    }
    val logoClicks = Modifier.homeLogoClicks(homeLabel, deepFlowLabel, onClick = reselectHome, onLongClick = toggleDeepFlow)
    OnTabReselected(FlowTab.Home.route) { headerState.show(headerSpec) }

    Scaffold(
        modifier = modifier.fillMaxSize().reachUnderStatusBar(),
        contentWindowInsets = WindowInsets(0.dp),
        snackbarHost = {
            SnackbarHost(snackbarHostState, Modifier.floatAboveBottomChrome(LocalFlowBottomInsets.current))
        },
    ) { padding ->
        FlowScrollAwayLayout(
            modifier = Modifier.padding(padding),
            state = headerState,
            hideOnScroll = topBarHideOnScroll,
            header = {
                FlowTopBar(
                    title = {
                        Text(
                            if (feedMode == LiuguangFeedMode.HOT) stringResource(R.string.nav_hot) else stringResource(R.string.app_name_uppercase),
                            modifier = logoClicks,
                            style =
                                MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.sp,
                                ),
                        )
                    },
                    leading =
                        if (showAppLogoIcon) {
                            {
                                FlowHeaderLogoIcon(
                                    isDeepFlowActive = deepFlowActive,
                                    modifier = Modifier.size(32.dp).then(logoClicks),
                                )
                            }
                        } else {
                            null
                        },
                    actions = {
                        if (showSearchAction) {
                            IconButton(onClick = onSearchClick) {
                                Icon(
                                    Icons.Outlined.Search,
                                    contentDescription = stringResource(R.string.search),
                                )
                            }
                        }
                    },
                )
                // chips 整排已删(全部/新发现/最近上传/直播,直播先不做)
            },
        ) { topPadding ->
            ResettableHomePullToRefreshBox(
                resetKey = uiState.isLoading && uiState.videos.isEmpty(),
                isRefreshing = if (feedMode == LiuguangFeedMode.HOT) hotState.refreshing else if (chips.isAll) uiState.isRefreshing else chips.isRefreshing,
                onRefresh = {
                    when {
                        feedMode == LiuguangFeedMode.HOT -> regionalViewModel.refresh()
                        chips.isAll -> viewModel.refreshFeed()
                        else -> viewModel.refreshSelectedChip()
                    }
                },
                indicatorTopPadding = topPadding,
                modifier = Modifier.fillMaxSize(),
            ) {
                CompositionLocalProvider(LocalVideoCardThumbnailOverlay provides previewOverlay) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        HomeFeedBody(
                            viewModel = viewModel,
                            uiState = uiState,
                            chips = chips,
                            gridStates = gridStates,
                            feedLayout = rememberFeedGridLayout(maxWidth, homeFeedColumns),
                            isListView = homeViewMode == HomeViewMode.LIST,
                            homeFeedEnabled = homeFeedEnabled,
                            onVideoClick = openVideo,
                            onPlayMix = onPlayMix,
                            onShortClick = onShortClick,
                            onOpenShortsFeed = onOpenShortsFeed,
                            onOpenDownloads = onOpenDownloads,
                            topPadding = topPadding,
                            headerOffsetPx = { headerState.headerOffsetPx },
                            onRefreshOverride = if (feedMode == LiuguangFeedMode.HOT) regionalViewModel::refresh else null,
                            onRetryOverride = if (feedMode == LiuguangFeedMode.HOT) regionalViewModel::refresh else null,
                            onRetryLoadMoreOverride = if (feedMode == LiuguangFeedMode.HOT) regionalViewModel::loadMore else null,
                        )
                    }
                }
            }
        }
    }
}

// Deliberately not data/model's VideoHistoryEntry.toVideo(): that one carries isShort, which would
// reroute a resumed short to the Shorts player instead of the video player.
internal fun VideoHistoryEntry.toResumeVideo(): Video =
    Video(
        id = videoId,
        title = title,
        channelName = channelName,
        channelId = channelId,
        thumbnailUrl = thumbnailUrl,
        duration = (duration / MILLIS_PER_SECOND).toInt(),
        viewCount = 0L,
        uploadDate = "",
        timestamp = 0L,
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResettableHomePullToRefreshBox(
    resetKey: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    indicatorTopPadding: Dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    key(resetKey) {
        FlowPullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            indicatorTopPadding = indicatorTopPadding,
            modifier = modifier,
            content = content,
        )
    }
}


/** 首页稳定合并:已曝光顺序冻结、条目数据原地更新、新卡只尾部追加,不整表重排。 */
private fun mergeStableHome(
    displayed: List<Video>,
    incoming: List<Video>,
): List<Video> {
    val incomingById = incoming.associateBy { it.id }
    val displayedIds = displayed.mapTo(HashSet()) { it.id }
    val kept = displayed.map { incomingById[it.id] ?: it }
    val appended = incoming.filter { it.id !in displayedIds }
    return kept + appended
}

/** 首页首帧：无内容且供给未落定 = 骨架等待；落定仍空才允许空态。 */
internal fun homeFirstFrameLoading(displayedCount: Int, supplySettled: Boolean): Boolean =
    displayedCount == 0 && !supplySettled
