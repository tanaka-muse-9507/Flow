package io.github.aedev.flow.ui.screens.home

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
import io.github.aedev.flow.data.liuguang.HotFeedFilter
import io.github.aedev.flow.data.liuguang.HotSource
import io.github.aedev.flow.data.repository.YouTubeRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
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
    val regionalViewModel: RegionalHotViewModel = hiltViewModel()
    val regionalVideos by regionalViewModel.videos.collectAsStateWithLifecycle()
    val rawUiState by viewModel.uiState.collectAsStateWithLifecycle()
    val uiState =
        remember(rawUiState, feedMode, regionalVideos) {
            val kept =
                if (feedMode == LiuguangFeedMode.HOME) {
                    rawUiState.videos.filter { video ->
                        if (video.isShort) {
                            false
                        } else {
                            val kind = rawUiState.origins[video.id]?.kind
                            kind == HomeCardOrigin.Kind.LIUGUANG_SEED ||
                                kind == HomeCardOrigin.Kind.SUBSCRIPTION
                        }
                    }
                } else {
                    // 全球/区域热门:港澳台/美国/英国新闻媒体等关键词供给+外部推荐,
                    // 与首页(预制/订阅)去重,HotFeedFilter 只出外部。
                    HotFeedFilter.select(
                        videos = rawUiState.videos + regionalVideos,
                        sourceOf = { video ->
                            when (rawUiState.origins[video.id]?.kind) {
                                HomeCardOrigin.Kind.LIUGUANG_SEED -> HotSource.CURATED_SEED
                                HomeCardOrigin.Kind.SUBSCRIPTION -> HotSource.CURATED_SUBSCRIPTION
                                else -> HotSource.EXTERNAL_RECOMMENDATION
                            }
                        },
                        nowMs = System.currentTimeMillis(),
                    ).map { it.video }
                }
            rawUiState.copy(
                // 缓存先行不空白:来源过滤后为空时先上缓存卡,新供给到后再收敛。
                videos = kept.ifEmpty { rawUiState.videos.filter { !it.isShort } },
                shorts = emptyList(),
            )
        }
    val preferences = remember(context) { PlayerPreferences(context) }
    val topBarHideOnScroll by preferences.topBarHideOnScroll.collectAsStateWithLifecycle(initialValue = true)
    val homeViewMode by preferences.homeViewMode.collectAsStateWithLifecycle(initialValue = HomeViewMode.GRID)
    val homeFeedColumns by preferences.homeFeedColumns.collectAsStateWithLifecycle(initialValue = HomeFeedColumns.TWO)
    val homeFeedEnabled by preferences.homeFeedEnabled.collectAsStateWithLifecycle(initialValue = true)
    val refreshHomeOnReselect by preferences.refreshHomeOnReselect.collectAsStateWithLifecycle(initialValue = true)
    val showAppLogoIcon by preferences.showAppLogoIcon.collectAsStateWithLifecycle(initialValue = true)
    val deepFlowActive by preferences.deepFlowActive.collectAsStateWithLifecycle(initialValue = false)

    val gridStates = rememberHomeGridStates()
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
                isRefreshing = if (chips.isAll) uiState.isRefreshing else chips.isRefreshing,
                onRefresh = { if (chips.isAll) viewModel.refreshFeed() else viewModel.refreshSelectedChip() },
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


/**
 * 全球/区域热门供给:港澳台、美国、英国新闻/科技/财经长尾词搜索(借鉴旧分类的
 * 来源标签与筛选组织,不恢复整套分类/订阅/Shorts)。硬过滤:8-90分钟、禁
 * Shorts/直播/首映、同频道1条、噪音词;失败降级空,不放宽凑数。
 */
@HiltViewModel
class RegionalHotViewModel
    @Inject
    constructor(
        private val youTubeRepository: YouTubeRepository,
    ) : ViewModel() {
        private val _videos = MutableStateFlow<List<Video>>(emptyList())
        val videos: StateFlow<List<Video>> = _videos

        init {
            viewModelScope.launch {
                val queries =
                    listOf(
                        "香港 新闻 分析",
                        "台灣 新聞 深度",
                        "澳門 新聞",
                        "US news analysis today",
                        "UK news analysis today",
                        "global technology news documentary",
                        "财经 新闻 分析 长视频",
                    )
                val noise = listOf("#shorts", "reaction", "合集", "搬运", "直播回放")
                val found =
                    coroutineScope {
                        queries.map { q ->
                            async { runCatching { youTubeRepository.searchVideos(q).first }.getOrDefault(emptyList()) }
                        }.map { it.await() }
                    }
                val seen = mutableSetOf<String>()
                val seenChannels = mutableSetOf<String>()
                _videos.value =
                    found.flatten().filter { v ->
                        !v.isShort && !v.isLive && !v.isUpcoming &&
                            v.duration in 480..5400 &&
                            noise.none { v.title.lowercase().contains(it) } &&
                            seen.add(v.id) && seenChannels.add(v.channelId)
                    }.take(40)
            }
        }
    }
