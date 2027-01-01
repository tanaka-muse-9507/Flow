package io.github.aedev.flow.ui.screens.subscriptions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.aedev.flow.R
import io.github.aedev.flow.data.local.SubscriptionRepository
import io.github.aedev.flow.data.model.Channel
import io.github.aedev.flow.data.recommendation.NeighbourChannel
import io.github.aedev.flow.data.recommendation.NeighbourChannelsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

private const val MAX_CANDIDATES = 10
private val CandidateCardWidth = 200.dp
private val CandidateAvatarSize = 40.dp

/**
 * 流光生长池候选:复用现有 NeighbourChannels 本地供数(被多个已关注/看过的频道引用指向的频道),
 * 只读本地、不联网;null 表示尚未读完,空表表示生长池还在积累。
 */
@HiltViewModel
class GrowthCandidatesViewModel
    @Inject
    constructor(
        private val subscriptions: SubscriptionRepository,
        private val neighbourChannels: NeighbourChannelsRepository,
    ) : ViewModel() {
        val candidates: StateFlow<List<NeighbourChannel>?> =
            flow {
                val followed =
                    subscriptions
                        .getAllSubscriptions()
                        .first()
                        .associate { it.channelId to it.channelName }
                emit(
                    runCatching {
                        neighbourChannels
                            .neighbours(followed)
                            .filter { it.name.isNotBlank() }
                            .take(MAX_CANDIDATES)
                    }.getOrDefault(emptyList()),
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    }

/** 候选创作者横排卡:名称 + 引用理由(谁指向它),整卡进频道页。 */
@Composable
internal fun GrowthCandidateSection(
    candidates: List<NeighbourChannel>,
    onChannelClick: (Channel) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (candidates.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.discover_channels_like_yours),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items = candidates, key = { it.channelId }) { candidate ->
                GrowthCandidateCard(
                    candidate = candidate,
                    onClick = {
                        onChannelClick(
                            Channel(
                                id = candidate.channelId,
                                name = candidate.name,
                                thumbnailUrl = "",
                                subscriberCount = 0L,
                            ),
                        )
                    },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun GrowthCandidateCard(
    candidate: NeighbourChannel,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier =
            Modifier
                .width(CandidateCardWidth)
                .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .size(CandidateAvatarSize)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Text(
                        text = candidate.name.take(1),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = candidate.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val pointers = candidate.pointerNames.filter(String::isNotBlank)
            if (pointers.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.home_origin_neighbour, pointers.joinToString("、")),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
