package io.github.aedev.flow.ui.components.shared.card

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.aedev.flow.R
import io.github.aedev.flow.ui.components.shared.MediaIconBadge
import io.github.aedev.flow.ui.components.shared.MediaThumbnail
import io.github.aedev.flow.ui.components.shared.MediaThumbnailDefaults
import io.github.aedev.flow.ui.components.shared.VideoStatusBadge

/**
 * A card's thumbnail: the shared [MediaThumbnail] with the status, reminder and DeArrow badges on it.
 * The image is decorative because the card's title already names the video.
 *
 * [width] is unspecified for a stacked card, whose [modifier] fills the width instead.
 */
@Composable
internal fun VideoCardThumbnail(
    state: VideoCardState,
    isUpcoming: Boolean,
    shape: Shape,
    modifier: Modifier = Modifier,
    width: Dp = Dp.Unspecified,
    durationSeconds: Int = state.video.duration,
    showWatchProgress: Boolean = LocalVideoCardPreferences.current.showWatchProgress,
    onMoreClick: (() -> Unit)? = null,
    sourceLabel: String? = null,
) {
    val video = state.video
    // DeArrow answers 204 for a frame it has not rendered yet, and the image falls back to YouTube's
    // own frame, never the uploader's thumbnail.
    var deArrowFrameShown by remember(state.deArrowFrameUrl) { mutableStateOf(false) }
    val feedOverlay = LocalVideoCardThumbnailOverlay.current
    MediaThumbnail(
        videoId = video.id,
        thumbnailUrl = state.thumbnailUrl,
        width = width,
        shape = shape,
        showWatchProgress = showWatchProgress,
        onModelLoaded = state.deArrowFrameUrl?.let { frame -> { loaded -> deArrowFrameShown = loaded == frame } },
        youTubeFrames = state.youTubeFrames,
        showImage = state.thumbnailUrl != null,
        modifier = modifier,
    ) {
        val badgeModifier = Modifier.padding(MediaThumbnailDefaults.BadgePadding)
        VideoStatusBadge(
            isLive = video.isLive,
            isUpcoming = isUpcoming,
            durationSeconds = durationSeconds,
            modifier = badgeModifier.align(Alignment.BottomEnd),
        )
        if (state.showReminderBadge) {
            MediaIconBadge(
                icon = Icons.Rounded.NotificationsActive,
                contentDescription = stringResource(R.string.upcoming_video_reminder_badge),
                modifier = badgeModifier.align(Alignment.TopStart),
            )
        }
        if (state.deArrowBadgeEnabled && (state.deArrowTitle || deArrowFrameShown)) {
            MediaIconBadge(
                icon = Icons.Outlined.AutoFixHigh,
                contentDescription = stringResource(R.string.dearrow_badge),
                modifier =
                    badgeModifier
                        .align(Alignment.TopEnd)
                        .then(if (onMoreClick != null) Modifier.padding(top = MoreButtonTouchSize) else Modifier),
            )
        }
        // 流光 dense card: source label rides the cover corner, never its own line under the title.
        if (!sourceLabel.isNullOrBlank()) {
            Text(
                text = sourceLabel,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(
                            start = MediaThumbnailDefaults.BadgePadding,
                            top = MediaThumbnailDefaults.BadgePadding,
                            end = if (onMoreClick != null) MoreButtonTouchSize else MediaThumbnailDefaults.BadgePadding,
                        ).clip(MaterialTheme.shapes.small)
                        .background(Color.Black.copy(alpha = SourceLabelScrimAlpha))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        // The ⋮ menu on the cover corner: 48 dp touch target, 28 dp scrim disc, title keeps full width.
        if (onMoreClick != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(MoreButtonTouchSize)
                        .clickable(role = Role.Button, onClick = onMoreClick),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .size(MoreButtonDiscSize)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = SourceLabelScrimAlpha)),
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.more_options),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        feedOverlay?.invoke(this, video.id)
    }
}

private val MoreButtonTouchSize = 48.dp
private val SourceLabelHeight = 28.dp
private val MoreButtonDiscSize = 28.dp
private const val SourceLabelScrimAlpha = 0.55f
