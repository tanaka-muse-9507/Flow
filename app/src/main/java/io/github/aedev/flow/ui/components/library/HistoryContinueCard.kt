package io.github.aedev.flow.ui.components.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import io.github.aedev.flow.R
import io.github.aedev.flow.data.images.MusicArtwork
import io.github.aedev.flow.data.local.VideoHistoryEntry
import io.github.aedev.flow.ui.components.music.common.isTrackPlaying
import io.github.aedev.flow.ui.components.shared.MediaThumbnail
import io.github.aedev.flow.utils.formatDuration

/**
 * 继续播放卡:横向卡统一结构、不统一封面比例——音乐 96dp 方封面、视频 128x72dp 16:9,
 * 方图不裁横幅、横图不裁方图。视频播放钮叠在封面右下,不再占一列热区:
 * 360dp 屏上文本列由约 80dp 放宽到约 164dp,标题两行与 meta 一行才放得完整。
 * 「继续播放 · 最近一次」是卡内微标,不再单独占一行大标题。
 */
@Composable
internal fun HistoryContinueCard(
    entry: VideoHistoryEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onRemove: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val playing = isTrackPlaying(entry.videoId)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (scheme.background.luminance() < 0.5f) scheme.surfaceContainerLow else scheme.surfaceContainerLowest)
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                .combinedClickable(onClick = onClick, onLongClick = { onRemove?.invoke() })
                .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (entry.isMusic) {
            val context = LocalContext.current
            val artwork =
                remember(context, entry.videoId, entry.thumbnailUrl) {
                    ImageRequest
                        .Builder(context)
                        .data(MusicArtwork(entry.videoId, entry.thumbnailUrl))
                        .crossfade(true)
                        .build()
                }
            Box(
                modifier =
                    Modifier
                        .size(96.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(scheme.surfaceContainerHighest),
            ) {
                AsyncImage(
                    model = artwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            }
        } else {
            MediaThumbnail(
                videoId = entry.videoId,
                thumbnailUrl = entry.thumbnailUrl,
                width = 128.dp,
                shape = RoundedCornerShape(10.dp),
                aspectRatio = 128f / 72f,
            ) {
                // 播放钮叠封面右下:整卡可点,这里只是状态指示,不占文本列宽。
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(scheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.history_continue_recent),
                        tint = scheme.onPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(if (playing) R.string.history_now_playing else R.string.history_continue_recent),
                style =
                    MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        letterSpacing = 0.5.sp,
                    ),
                fontWeight = FontWeight.SemiBold,
                color = scheme.primary,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = entry.title.ifBlank { entry.videoId },
                style =
                    MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        lineHeight = 18.75.sp,
                        letterSpacing = 0.sp,
                    ),
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = continueMetaLine(entry),
                style =
                    MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 15.6.sp,
                    ),
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val progress = entry.progressPercentage / 100f
            if (entry.position > 0 && entry.duration > 0 && progress < 0.98f) {
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(scheme.surfaceContainerHighest),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth(progress.coerceIn(0f, 1f))
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(scheme.primary),
                    )
                }
            }
        }

        if (onRemove != null) {
            IconButton(onClick = onRemove, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "移除继续播放",
                    tint = scheme.onSurfaceVariant,
                )
            }
        }

        if (entry.isMusic) {
            Spacer(Modifier.width(12.dp))

            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(scheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.history_continue_recent),
                        tint = scheme.onPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun continueMetaLine(entry: VideoHistoryEntry): String {
    val remainingSeconds = ((entry.duration - entry.position).coerceAtLeast(0L) / 1000L).toInt()
    val remaining =
        when {
            entry.duration <= 0 -> null
            entry.position > 0 && remainingSeconds > 0 ->
                stringResource(R.string.history_remaining_template, formatDuration(remainingSeconds))
            else -> formatDuration((entry.duration / 1000L).toInt())
        }
    return listOfNotNull(entry.channelName.takeIf { it.isNotBlank() }, remaining).joinToString(" · ")
}
