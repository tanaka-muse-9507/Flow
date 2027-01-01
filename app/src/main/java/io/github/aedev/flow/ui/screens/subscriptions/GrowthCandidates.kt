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
import io.github.aedev.flow.data.liuguang.GrowthSupply
import io.github.aedev.flow.data.local.SubscriptionRepository
import io.github.aedev.flow.data.model.Channel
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
 * 流光生长候选卡的 UI 模型:[channel] 为空表示观察种子尚无可达频道身份,卡片只展示不可点。
 * [pointerNames] 是真实引用者(谁指向它);[observeSeed] 是观察池补位,两者不混标。
 */
data class GrowthCandidateUi(
    val key: String,
    val name: String,
    val channel: Channel?,
    val pointerNames: List<String> = emptyList(),
    val observeSeed: Boolean = false,
)

/**
 * 流光生长池候选:先放真实引用卡(NeighbourChannels 本地供数,被已关注/看过的频道指向),
 * 再以 GrowthSupply 观察池种子补位,无关注时也不空;只读本地、不联网。
 * null 表示尚未读完。
 */
@HiltViewModel
class GrowthCandidatesViewModel
    @Inject
    constructor(
        private val subscriptions: SubscriptionRepository,
        private val neighbourChannels: NeighbourChannelsRepository,
    ) : ViewModel() {
        val candidates: StateFlow<List<GrowthCandidateUi>?> =
            flow {
                val followed =
                    subscriptions
                        .getAllSubscriptions()
                        .first()
                        .associate { it.channelId to it.channelName }
                val referenced =
                    runCatching { neighbourChannels.neighbours(followed) }
                        .getOrDefault(emptyList())
                        .filter { it.name.isNotBlank() && it.channelId !in followed }
                        .map { neighbour ->
                            GrowthCandidateUi(
                                key = "ref:${neighbour.channelId}",
                                name = neighbour.name,
                                channel =
                                    Channel(
                                        id = neighbour.channelId,
                                        name = neighbour.name,
                                        thumbnailUrl = "",
                                        subscriberCount = 0L,
                                    ),
                                pointerNames = neighbour.pointerNames.filter(String::isNotBlank),
                            )
                        }
                val referencedIds = referenced.mapNotNull { it.channel?.id }.toSet()
                val followedNames = followed.values.map { it.trim().lowercase() }.toSet()
                val observe =
                    GrowthSupply
                        .cards(emptyList(), System.currentTimeMillis())
                        .filter { it.observeSeed && !it.displayName.isNullOrBlank() }
                        .filter { it.channelId == null || (it.channelId !in followed && it.channelId !in referencedIds) }
                        .filter { it.displayName!!.trim().lowercase() !in followedNames }
                        .map { seed ->
                            val handle = seed.handle?.takeIf(String::isNotBlank)
                            val displayName = seed.displayName!!
                            GrowthCandidateUi(
                                key = "seed:${seed.targetChannelKey}",
                                name = displayName,
                                channel =
                                    when {
                                        seed.channelId != null ->
                                            Channel(
                                                id = seed.channelId,
                                                name = displayName,
                                                thumbnailUrl = "",
                                                subscriberCount = 0L,
                                                handle = handle.orEmpty(),
                                            )

                                        handle != null ->
                                            Channel(
                                                id = handle,
                                                name = displayName,
                                                thumbnailUrl = "",
                                                subscriberCount = 0L,
                                                handle = handle,
                                                url = handle,
                                            )

                                        else -> null
                                    },
                                observeSeed = true,
                            )
                        }
                emit((referenced + observe).take(MAX_CANDIDATES))
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    }

/** 候选创作者横排卡:名称 + 引用理由(谁指向它),整卡进频道页。 */
@Composable
internal fun GrowthCandidateSection(
    candidates: List<GrowthCandidateUi>,
    onChannelClick: (Channel) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (candidates.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.growth_candidates_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items = candidates, key = { it.key }) { candidate ->
                GrowthCandidateCard(
                    candidate = candidate,
                    onClick = { candidate.channel?.let(onChannelClick) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun GrowthCandidateCard(
    candidate: GrowthCandidateUi,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier =
            Modifier
                .width(CandidateCardWidth)
                .then(if (candidate.channel != null) Modifier.clickable(onClick = onClick) else Modifier),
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
            val reason =
                when {
                    candidate.pointerNames.isNotEmpty() ->
                        stringResource(R.string.growth_referenced_by, candidate.pointerNames.joinToString("、"))

                    candidate.channel == null -> stringResource(R.string.growth_observe_pending)

                    candidate.observeSeed -> stringResource(R.string.growth_observe_seed)

                    else -> null
                }
            if (reason != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
