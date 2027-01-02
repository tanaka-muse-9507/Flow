package io.github.aedev.flow.ui.screens.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.aedev.flow.R
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.data.music.model.MusicTrack
import io.github.aedev.flow.data.music.model.audioMusicOnly
import io.github.aedev.flow.ui.components.layout.flowBottomContentPadding
import io.github.aedev.flow.ui.components.layout.topbar.FlowTopBar
import io.github.aedev.flow.ui.components.musicplayer.controls.PlayerProgressSlider
import io.github.aedev.flow.ui.components.shared.FlowLoadingIndicator
import io.github.aedev.flow.ui.theme.LiuguangTokens
import io.github.aedev.flow.utils.formatDuration
import kotlinx.coroutines.launch

private val CoverCorner = 28.dp
private val ControlBarCorner = 32.dp
private val PlayButtonSize = 60.dp
private val QueueThumbSize = 52.dp
private const val QUEUE_LIMIT = 30

/**
 * 流光音乐 tab: MeeTube 式沉浸呈现——大封面、玻璃感控制条、接下来队列。
 * 只换呈现层:播放/队列/喜欢/进度全部复用 [MusicPlayerViewModel] 现有状态,
 * 无当前曲时以音乐 VM 已加载的 forYou(空则再听一遍)作队列,不用榜单回退;点选起播不弹全屏 sheet。
 */
@Composable
fun MusicMeeTubeScreen(
    onSearchClick: () -> Unit = {},
    onPlayQueue: (List<MusicTrack>, Int) -> Unit = { _, _ -> },
    viewModel: MusicViewModel = sharedMusicViewModel(),
    playerViewModel: MusicPlayerViewModel = sharedMusicPlayerViewModel(),
) {
    val musicState by viewModel.uiState.collectAsState()
    val playerState by playerViewModel.uiState.collectAsStateWithLifecycle()
    val current = playerState.currentTrack
    val queue = playerState.queue
    // 流光:队列只来自为你推荐/再听一遍,榜单(trending)不进音乐页。
    val recommendations =
        remember(musicState) {
            // 冷启动个性化货架恒空:扩 fallback 链,榜单只垫底保证有曲(旧版可用供给)。
            listOf(
                musicState.forYouTracks,
                musicState.listenAgain,
                musicState.history,
                musicState.onRepeatTracks,
                musicState.rotationTracks,
                musicState.speedDialTracks,
                musicState.recommendedTracks,
                musicState.dynamicSections.flatMap { it.tracks },
                musicState.newReleases,
                musicState.trendingSongs,
            ).firstNotNullOfOrNull { tracks ->
                tracks.audioMusicOnly().distinctBy { it.videoId }.take(QUEUE_LIMIT).takeIf { it.isNotEmpty() }
            } ?: emptyList()
        }
    val queueTitleRes =
        when {
            queue.isNotEmpty() -> R.string.up_next
            musicState.forYouTracks.isNotEmpty() -> R.string.auto_tab_for_you
            else -> R.string.section_listen_again
        }
    val upNext = if (queue.isNotEmpty()) queue else recommendations
    val currentIndex = if (queue.isNotEmpty()) playerState.currentQueueIndex else -1

    Scaffold(
        modifier = Modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            FlowTopBar(
                title = stringResource(R.string.screen_title_music),
                actions = {
                    IconButton(onClick = onSearchClick) {
                        Icon(Icons.Outlined.Search, stringResource(R.string.search))
                    }
                },
            )
        },
    ) { padding ->
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding),
        ) {
            val coverSize = minOf(maxWidth - 56.dp, maxHeight * 0.38f).coerceAtLeast(180.dp)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = flowBottomContentPadding(24.dp)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item(key = "cover") {
                    MeeTubeCover(track = current, size = coverSize)
                }
                item(key = "title") {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 32.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = current?.title ?: LiuguangTokens.SLOGAN,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val subtitle =
                            listOfNotNull(
                                current?.artist?.takeIf(String::isNotBlank),
                                current?.album?.takeIf(String::isNotBlank),
                            ).joinToString(" · ")
                        if (subtitle.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                item(key = "progress") {
                    MeeTubeProgress(
                        playerViewModel = playerViewModel,
                        durationMs = playerState.duration,
                        isPlaying = playerState.isPlaying,
                        enabled = current != null && playerState.duration > 0,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                    )
                }
                item(key = "controls") {
                    MeeTubeControlBar(
                        isPlaying = playerState.isPlaying,
                        isLiked = playerState.isLiked,
                        hasTrack = current != null,
                        onPrevious = playerViewModel::skipToPrevious,
                        onPlayPause = {
                            if (current != null) {
                                playerViewModel.togglePlayPause()
                            } else if (recommendations.isNotEmpty()) {
                                onPlayQueue(recommendations, 0)
                            }
                        },
                        onNext = playerViewModel::skipToNext,
                        onLike = playerViewModel::toggleLike,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                    )
                }
                item(key = "up_next_header") {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(width = 14.dp, height = 3.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(queueTitleRes),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.weight(1f))
                        if (upNext.isNotEmpty()) {
                            Text(
                                text = upNext.size.toString(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                when {
                    upNext.isNotEmpty() -> {
                        itemsIndexed(
                            items = upNext,
                            key = { index, track -> "${track.videoId}#$index" },
                        ) { index, track ->
                            MeeTubeQueueRow(
                                track = track,
                                isCurrent = index == currentIndex,
                                onClick = {
                                    if (queue.isNotEmpty()) {
                                        playerViewModel.playFromQueue(index)
                                    } else {
                                        onPlayQueue(recommendations, index)
                                    }
                                },
                            )
                        }
                    }

                    musicState.isLoading -> {
                        item(key = "loading") { FlowLoadingIndicator(Modifier.height(120.dp)) }
                    }

                    else -> {
                        item(key = "empty") {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.no_tracks_available),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(onClick = { viewModel.retry() }) {
                                    Text(stringResource(R.string.retry))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MeeTubeCover(
    track: MusicTrack?,
    size: Dp,
) {
    Surface(
        modifier = Modifier.size(size),
        shape = RoundedCornerShape(CoverCorner),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
    ) {
        if (track != null && track.thumbnailUrl.isNotBlank()) {
            AsyncImage(
                model = track.highResThumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(CoverCorner)),
            )
        } else {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                    modifier = Modifier.size(88.dp),
                )
            }
        }
    }
}

/** Position flow is collected here only, so the 1 Hz tick never recomposes the whole page. */
@Composable
private fun MeeTubeProgress(
    playerViewModel: MusicPlayerViewModel,
    durationMs: Long,
    isPlaying: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val positionMs by playerViewModel.currentPositionMs.collectAsStateWithLifecycle()
    if (enabled) {
        PlayerProgressSlider(
            positionProvider = { positionMs },
            duration = durationMs,
            onSeekTo = playerViewModel::seekTo,
            isPlaying = isPlaying,
            onSeekStart = playerViewModel::armSeek,
            modifier = modifier,
        )
    } else {
        Box(modifier = modifier.height(48.dp))
    }
}

@Composable
private fun MeeTubeControlBar(
    isPlaying: Boolean,
    isLiked: Boolean,
    hasTrack: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onLike: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val preferences = remember(context) { PlayerPreferences(context) }
    val subtitleTranslate by preferences.translateSubtitlesToChinese.collectAsStateWithLifecycle(initialValue = true)
    val scope = rememberCoroutineScope()

    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(ControlBarCorner))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(ControlBarCorner),
                ).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        ControlIcon(
            icon = Icons.Rounded.SkipPrevious,
            description = stringResource(R.string.previous),
            enabled = hasTrack,
            onClick = onPrevious,
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(PlayButtonSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(onClick = onPlayPause),
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = stringResource(if (isPlaying) R.string.pause else R.string.play),
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(32.dp),
            )
        }
        ControlIcon(
            icon = Icons.Rounded.SkipNext,
            description = stringResource(R.string.next),
            enabled = hasTrack,
            onClick = onNext,
        )
        ControlIcon(
            icon = if (isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            description = stringResource(R.string.like),
            enabled = hasTrack,
            tintPrimary = isLiked,
            onClick = onLike,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(20.dp),
                    ).padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        ) {
            Column {
                Text(
                    text = stringResource(R.string.captions),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.subtitle_translated),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Switch(
                checked = subtitleTranslate,
                onCheckedChange = { enabled ->
                    scope.launch { preferences.setTranslateSubtitlesToChinese(enabled) }
                },
                modifier = Modifier.scale(0.8f),
            )
        }
    }
}

@Composable
private fun ControlIcon(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    tintPrimary: Boolean = false,
) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint =
                when {
                    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                    tintPrimary -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                },
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
private fun MeeTubeQueueRow(
    track: MusicTrack,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 3.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (isCurrent) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                    },
                ).clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(QueueThumbSize)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (track.thumbnailUrl.isNotBlank()) {
                AsyncImage(
                    model = track.listThumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta =
                listOfNotNull(
                    track.artist.takeIf(String::isNotBlank),
                    track.duration.takeIf { it > 0 }?.let(::formatDuration),
                ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (isCurrent) {
            Icon(
                imageVector = Icons.Filled.GraphicEq,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        } else if (track.duration > 0) {
            Text(
                text = formatDuration(track.duration),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
