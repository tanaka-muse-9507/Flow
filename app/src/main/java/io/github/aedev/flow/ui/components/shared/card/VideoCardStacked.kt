package io.github.aedev.flow.ui.components.shared.card

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.ui.components.shared.ChannelAvatarStack
import io.github.aedev.flow.ui.components.shared.LocalDpadNavigation
import io.github.aedev.flow.ui.components.shared.videoMetadataLine
import io.github.aedev.flow.ui.theme.cardTitle

/**
 * The thumbnail across the full width with the details beneath: feeds and grids. A dense card has no
 * room for the feedback buttons either; the long-press menu holds the same three actions.
 */
@Composable
internal fun VideoCardStacked(
    video: Video,
    onClick: () -> Unit,
    showChannel: Boolean,
    useInternalPadding: Boolean,
    density: VideoCardDensity,
    reason: String?,
    whyShown: String?,
    fullBleed: Boolean,
    modifier: Modifier = Modifier,
) {
    val state = rememberVideoCardState(video)
    val cardPreferences = LocalVideoCardPreferences.current
    val actions = LocalVideoCardActions.current
    val dense = density == VideoCardDensity.Dense

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .videoCardClickable(state, onClick)
                .then(if (useInternalPadding) Modifier.padding(horizontal = density.inset) else Modifier),
    ) {
        VideoCardThumbnail(
            state = state,
            isUpcoming = video.isUpcoming,
            shape = stackedThumbnailShape(dense, fullBleed),
            modifier = Modifier.fillMaxWidth(),
            onMoreClick = { state.sheets.showQuickActions = true },
            sourceLabel = rememberAiListLabel(video) ?: reason,
        )

        StackedCardText(
            video = video,
            state = state,
            showChannel = showChannel,
            dense = dense,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(
                        top = if (dense) DenseDetailsTopPadding else RegularDetailsTopPadding,
                        bottom = if (dense) DenseDetailsBottomPadding else RegularDetailsBottomPadding,
                    ),
        )

        if (!dense && !LocalDpadNavigation.current && (cardPreferences.actionsEnabled || cardPreferences.markWatchedEnabled)) {
            VideoCardFeedback(
                state = state,
                showRating = cardPreferences.actionsEnabled,
                showWatched = cardPreferences.markWatchedEnabled,
                actions = actions,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = VideoCardDefaults.Inset)
                        .padding(bottom = VideoCardDefaults.Inset),
            )
        }
    }

    VideoCardSheets(state = state, showChannel = showChannel, whyShown = whyShown)
}

@Composable
private fun StackedCardText(
    video: Video,
    state: VideoCardState,
    showChannel: Boolean,
    dense: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (dense) DenseTextSpacing else VideoCardDefaults.StackedTextSpacing),
    ) {
        Text(
            text = state.title,
            style =
                if (dense) {
                    // 流光双列: serif title only, 14sp/1.25, full card width, two lines exactly so
                    // neighbouring cards stay the same height whatever the title length.
                    MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, lineHeight = 17.5.sp, letterSpacing = 0.sp)
                } else {
                    MaterialTheme.typography.cardTitle
                },
            color = MaterialTheme.colorScheme.onSurface,
            minLines = if (dense) 2 else 1,
            maxLines = 2,
            modifier = Modifier.fillMaxWidth(),
            overflow = TextOverflow.Ellipsis,
        )

        // 元数据:双列频道名独占一行完整显示;宽卡单行频道名可省略保尾段。
        val metadataTail =
            videoMetadataLine(
                video = video,
                isUpcoming = video.isUpcoming,
                channelName = state.channelName,
                includeChannel = false,
                compactViews = dense,
            )
        val metadataStyle =
            if (dense) {
                MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.sp)
            } else {
                MaterialTheme.typography.bodySmall
            }
        val metadataColor =
            if (video.isUpcoming) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        // 双列窄卡:频道名优先完整显示独占一行,播放·时间换到第二行,
        // 不再 TES…/林… 截断频道名保尾段(Tanaka 20:32)。
        if (dense && showChannel && state.channelName.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                if (state.avatarUrls.isNotEmpty()) {
                    ChannelAvatarStack(
                        urls = state.avatarUrls,
                        contentDescription = state.channelName,
                        avatarSize = MetadataAvatarSize,
                        modifier = Modifier.size(MetadataAvatarSize).videoCardChannelClickable(state),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.channelName,
                        style = metadataStyle,
                        color = metadataColor,
                        minLines = 1,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = listOf(metadataTail, video.membersOnlyText)
                            .filter { !it.isNullOrBlank() }
                            .joinToString(" \u00b7 "),
                        style = metadataStyle,
                        color = metadataColor,
                        minLines = 1,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
            return@Column
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showChannel && state.avatarUrls.isNotEmpty()) {
                ChannelAvatarStack(
                    urls = state.avatarUrls,
                    contentDescription = state.channelName,
                    avatarSize = MetadataAvatarSize,
                    modifier = Modifier.size(MetadataAvatarSize).videoCardChannelClickable(state),
                )
                Spacer(Modifier.width(6.dp))
            }
            if (showChannel && state.channelName.isNotBlank()) {
                Text(
                    text = state.channelName,
                    style = metadataStyle,
                    color = metadataColor,
                    minLines = 1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (metadataTail.isNotBlank()) {
                    Text(
                        text = " \u00b7 ",
                        style = metadataStyle,
                        color = metadataColor,
                        maxLines = 1,
                    )
                }
            }
            Text(
                text =
                    listOf(metadataTail, video.membersOnlyText)
                        .filter { !it.isNullOrBlank() }
                        .joinToString(" \u00b7 "),
                style = metadataStyle,
                color = metadataColor,
                minLines = 1,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
        }
    }
}

@Composable
internal fun stackedThumbnailShape(
    dense: Boolean,
    fullBleed: Boolean,
): Shape =
    when {
        fullBleed -> RectangleShape
        dense -> MaterialTheme.shapes.medium
        else -> MaterialTheme.shapes.large
    }

private val DenseTextSpacing = 2.dp
private val DenseDetailsTopPadding = 6.dp
private val DenseDetailsBottomPadding = 8.dp
private val RegularDetailsTopPadding = 10.dp
private val RegularDetailsBottomPadding = 12.dp
private val MetadataAvatarSize = 20.dp

/** Whether [width] holds the avatar, the menu and a title of at least [minTitleWidth] side by side. */
internal fun showsAvatarBesideTitle(
    width: Int,
    avatarWidth: Int,
    actionsWidth: Int,
    gap: Int,
    minTitleWidth: Int,
): Boolean = avatarWidth > 0 && width - actionsWidth - gap - avatarWidth - gap >= minTitleWidth
