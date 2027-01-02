package io.github.aedev.flow.ui.components.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.compose.LazyPagingItems
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import io.github.aedev.flow.R
import io.github.aedev.flow.data.images.MusicArtwork
import io.github.aedev.flow.data.local.VideoHistoryEntry
import io.github.aedev.flow.data.localmedia.LocalMediaIds
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.model.toMusicTrack
import io.github.aedev.flow.data.model.toVideo
import io.github.aedev.flow.data.music.model.MusicTrack
import io.github.aedev.flow.ui.components.layout.flowBottomContentPadding
import io.github.aedev.flow.ui.components.music.common.MusicNowPlayingOverlay
import io.github.aedev.flow.ui.components.music.common.isTrackPlaying
import io.github.aedev.flow.ui.components.music.sheet.LocalMusicMenus
import io.github.aedev.flow.ui.components.shared.FastScrollbar
import io.github.aedev.flow.ui.components.shared.FlowFilterChip
import io.github.aedev.flow.ui.components.shared.MediaShortCard
import io.github.aedev.flow.ui.components.shared.MediaThumbnail
import io.github.aedev.flow.ui.components.shared.ShortCardDefaults
import io.github.aedev.flow.ui.components.shared.animateMediaListItem
import io.github.aedev.flow.ui.components.shared.quickactions.VideoQuickActionsBottomSheet
import io.github.aedev.flow.ui.screens.history.HistoryContentFilter
import io.github.aedev.flow.ui.screens.history.HistoryRow
import io.github.aedev.flow.ui.screens.history.HistorySort
import io.github.aedev.flow.ui.utils.StayAtStart
import io.github.aedev.flow.utils.formatDuration
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val FilterRowPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)
private val SectionHeaderPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp)
private val ShortsRowPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
private const val DAYS_IN_WEEK = 7
private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
private const val SECTION_HEADER_KEY_PREFIX = "header-"
private val ScrollbarInset = 8.dp

@Composable
internal fun HistoryFilterRow(
    shortsEnabled: Boolean,
    selectedFilter: HistoryContentFilter,
    onFilterSelected: (HistoryContentFilter) -> Unit,
    selectedSort: HistorySort,
    onSortSelected: (HistorySort) -> Unit,
    selectedYear: Int?,
    availableYears: List<Int>,
    onYearSelected: (Int?) -> Unit,
) {
    // 流光:筛选最多所有/视频/音乐,删重复视频/继续播放/本地与排序年份 chip。
    val visibleFilters =
        listOf(HistoryContentFilter.All, HistoryContentFilter.Videos, HistoryContentFilter.Music)

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = FilterRowPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items = visibleFilters, key = { it.name }) { filter ->
            FlowFilterChip(
                label = filter.label(),
                selected = selectedFilter == filter,
                onClick = { onFilterSelected(filter) },
            )
        }
    }
}

/**
 * The loaded history by day. A new [query] (filter, search, sort or year) starts the list from the top.
 * [continueEntry] is shown in the continue card above, so its same-day row is excluded here;
 * same-day replays of one item collapse to one row carrying the play count.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HistoryList(
    pages: LazyPagingItems<HistoryRow>,
    selectedFilter: HistoryContentFilter,
    onVideoClick: (MusicTrack) -> Unit,
    onShortClick: (row: List<Video>, tapped: Video) -> Unit,
    onMusicClick: (MusicTrack, List<MusicTrack>) -> Unit,
    onRemove: (VideoHistoryEntry) -> Unit,
    query: String = "",
    continueEntry: VideoHistoryEntry? = null,
) {
    val loaded = pages.itemSnapshotList
    val sections = remember(loaded, continueEntry) { historySections(loaded.items, continueEntry) }
    val musicQueue =
        remember(loaded) {
            loaded.items.filter { it.entry.isMusic }.map { it.entry.toMusicTrack() }
        }
    val today = remember(loaded) { startOfDay(System.currentTimeMillis()) }
    val listState = rememberLazyListState()
    listState.StayAtStart(
        sections
            .firstOrNull()
            ?.rows
            ?.firstOrNull()
            ?.value
            ?.row
            ?.entry
            ?.videoId,
    )
    var listedQuery by rememberSaveable { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (query != listedQuery) {
            listedQuery = query
            listState.scrollToItem(0)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = flowBottomContentPadding()),
        ) {
            sections.forEach { section ->
                stickyHeader(key = SECTION_HEADER_KEY_PREFIX + section.key, contentType = "header") {
                    HistorySectionHeader(
                        timestamp =
                            section.rows
                                .first()
                                .value.row.entry.timestamp,
                        today = today,
                    )
                }

                val (shorts, regular) =
                    when (selectedFilter) {
                        HistoryContentFilter.Shorts -> section.rows to emptyList()
                        HistoryContentFilter.All ->
                            section.rows.partition { it.value.row.entry.isShort && !it.value.row.entry.isMusic }
                        else -> emptyList<IndexedValue<HistoryDayRow>>() to section.rows
                    }

                items(
                    items = regular,
                    key = { "${section.key}-${it.value.row.entry.isMusic}-${it.value.row.entry.videoId}" },
                    contentType = { if (it.value.row.entry.isMusic) "track" else "video" },
                ) { dayRow ->
                    pages.notePlace(dayRow.index)
                    HistoryEntryRow(
                        entry = dayRow.value.row.entry,
                        playCount = dayRow.value.playCount,
                        musicQueue = musicQueue,
                        onVideoClick = onVideoClick,
                        onMusicClick = onMusicClick,
                        onRemove = onRemove,
                        modifier = animateMediaListItem(),
                    )
                }

                if (shorts.isNotEmpty()) {
                    item(key = "shorts-${section.key}", contentType = "shorts") {
                        pages.notePlace(shorts.last().index)
                        ShortsHistoryRow(
                            rows = shorts.map { it.value.row },
                            onShortClick = onShortClick,
                            onRemove = onRemove,
                        )
                    }
                }
            }
        }

        FastScrollbar(
            state = listState,
            modifier =
                Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(vertical = ScrollbarInset),
            tickKey = { listState.firstVisibleSectionTimestamp() },
            bubble = {
                val sectionTimestamp by remember(listState) {
                    derivedStateOf { listState.firstVisibleSectionTimestamp() }
                }
                sectionTimestamp?.let { timestamp ->
                    Text(
                        text = sectionTitle(timestamp, today),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            },
        )
    }
}

/** Tells paging how far the list has come; a refresh can leave it shorter than the rows still on screen. */
private fun LazyPagingItems<HistoryRow>.notePlace(index: Int) {
    if (index < itemCount) get(index)
}

@Composable
internal fun HistorySectionHeader(
    timestamp: Long,
    today: Long,
) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Text(
            text = sectionTitle(timestamp, today),
            style =
                MaterialTheme.typography.titleSmall.copy(
                    fontSize = 13.sp,
                    lineHeight = 16.9.sp,
                ),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(SectionHeaderPadding),
        )
    }
}

/**
 * One history row, history-page styled: title reuses the home card token (14sp/1.25, two full
 * lines), music cover 52dp square and video cover 76x43dp keep their own ratios, and the playing
 * row is an inset rounded soft tint with a 3dp bar and cover waveform, never a full-bleed band.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HistoryEntryRow(
    entry: VideoHistoryEntry,
    playCount: Int,
    musicQueue: List<MusicTrack>,
    onVideoClick: (MusicTrack) -> Unit,
    onMusicClick: (MusicTrack, List<MusicTrack>) -> Unit,
    onRemove: (VideoHistoryEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val track = remember(entry) { entry.toMusicTrack() }
    val video = remember(entry) { entry.toVideo() }
    val isLocal = LocalMediaIds.isLocal(entry.videoId)
    val playing = isTrackPlaying(entry.videoId)
    val musicMenus = LocalMusicMenus.current
    var showMenu by remember { mutableStateOf(false) }
    var showActions by remember { mutableStateOf(false) }
    val removeLabel = stringResource(R.string.remove_from_history)
    val moreLabel = stringResource(R.string.more_options)

    val openMore: () -> Unit = {
        if (entry.isMusic) {
            if (!isLocal) musicMenus.openSong(track)
        } else {
            showActions = true
        }
    }

    Box(modifier = modifier.padding(horizontal = 8.dp)) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 68.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (playing) {
                            scheme.primaryContainer.copy(alpha = 0.35f)
                        } else {
                            Color.Transparent
                        },
                    ).combinedClickable(
                        onClick = {
                            if (entry.isMusic) onMusicClick(track, musicQueue) else onVideoClick(track)
                        },
                        onLongClick = if (isLocal) null else openMore,
                    ).padding(horizontal = 8.dp, vertical = 10.dp),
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
                            .size(52.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(scheme.surfaceContainerHighest),
                ) {
                    AsyncImage(
                        model = artwork,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (playing) MusicNowPlayingOverlay()
                }
            } else {
                Box {
                    MediaThumbnail(
                        videoId = entry.videoId,
                        thumbnailUrl = entry.thumbnailUrl,
                        width = 76.dp,
                        shape = RoundedCornerShape(6.dp),
                        aspectRatio = 76f / 43f,
                    )
                    if (playing) MusicNowPlayingOverlay()
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title.ifBlank { entry.videoId },
                    style =
                        MaterialTheme.typography.titleMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 17.5.sp,
                            letterSpacing = 0.sp,
                        ),
                    fontWeight = FontWeight.Medium,
                    color = if (playing) scheme.onPrimaryContainer else scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = historyMetaLine(entry, playCount),
                    style =
                        MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 15.6.sp,
                        ),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.size(width = 40.dp, height = 44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = moreLabel,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(removeLabel) },
                        onClick = {
                            showMenu = false
                            onRemove(entry)
                        },
                    )
                    if (!isLocal) {
                        DropdownMenuItem(
                            text = { Text(moreLabel) },
                            onClick = {
                                showMenu = false
                                openMore()
                            },
                        )
                    }
                }
            }
        }
        if (playing) {
            // 竖条贴柔底左缘,不挤内容:播放行与普通行封面同在 16dp 左缘线。
            Box(
                modifier =
                    Modifier
                        .align(Alignment.CenterStart)
                        .width(3.dp)
                        .height(28.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(scheme.primary),
            )
        }
    }

    if (showActions) {
        VideoQuickActionsBottomSheet(
            video = video,
            title = entry.title.ifBlank { entry.videoId },
            onDismiss = { showActions = false },
            onRemoveFromCollection = { onRemove(entry) },
            removeFromCollectionLabel = removeLabel,
        )
    }
}

@Composable
private fun historyMetaLine(
    entry: VideoHistoryEntry,
    playCount: Int,
): String {
    val duration =
        (entry.duration / 1000L).toInt().takeIf { it > 0 }?.let { formatDuration(it) }
    val count =
        if (playCount > 1) stringResource(R.string.history_play_count_template, playCount) else null
    return listOfNotNull(
        entry.channelName.takeIf { it.isNotBlank() },
        duration,
        count,
    ).joinToString(" · ")
}

@Composable
internal fun ShortsHistoryRow(
    rows: List<HistoryRow>,
    onShortClick: (row: List<Video>, tapped: Video) -> Unit,
    onRemove: (VideoHistoryEntry) -> Unit,
) {
    val rowVideos =
        remember(rows) {
            rows.map { it.shortVideo ?: it.entry.toVideo() }
        }
    val entriesById = remember(rows) { rows.associate { it.entry.videoId to it.entry } }
    val removeLabel = stringResource(R.string.remove_from_history)

    LazyRow(
        contentPadding = ShortsRowPadding,
        horizontalArrangement = Arrangement.spacedBy(ShortCardDefaults.Spacing),
    ) {
        items(
            items = rowVideos,
            key = Video::id,
            contentType = { "short" },
        ) { video ->
            MediaShortCard(
                video = video,
                onClick = { onShortClick(rowVideos, video) },
                trailingContent = {
                    IconButton(onClick = { entriesById[video.id]?.let(onRemove) }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = removeLabel,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        }
    }
}

@Composable
internal fun HistoryContentFilter.label(): String =
    when (this) {
        HistoryContentFilter.All -> stringResource(R.string.view_all_button_label)
        HistoryContentFilter.Unfinished -> stringResource(R.string.history_tab_continue)
        HistoryContentFilter.Videos -> stringResource(R.string.history_tab_videos)
        HistoryContentFilter.Shorts -> stringResource(R.string.history_tab_shorts)
        HistoryContentFilter.Music -> stringResource(R.string.nav_music)
        HistoryContentFilter.LocalVideos -> stringResource(R.string.history_tab_local_videos)
        HistoryContentFilter.LocalMusic -> stringResource(R.string.history_tab_local_music)
    }

@Composable
internal fun HistorySort.label(): String =
    when (this) {
        HistorySort.Newest -> stringResource(R.string.history_sort_newest)
        HistorySort.Oldest -> stringResource(R.string.history_sort_oldest)
    }

internal fun startOfDay(timestamp: Long): Long =
    Calendar
        .getInstance()
        .apply {
            timeInMillis = timestamp
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

internal fun historySectionKey(timestamp: Long): String = startOfDay(timestamp).toString()

/** One collapsed history row: the most recent play of an item that day, plus its same-day count. */
internal data class HistoryDayRow(
    val row: HistoryRow,
    val playCount: Int,
)

/** One day of the loaded History rows, each with its position in the paged list. */
internal data class HistorySection(
    val key: String,
    val rows: List<IndexedValue<HistoryDayRow>>,
)

/**
 * Splits the loaded rows into days, in list order; a day that comes back later stays one section.
 * Within a day, repeats of one item (same type and id, any entry point) collapse to the most
 * recent row with a play count; across days each day keeps its own row. The continue card's item
 * is excluded from its own day only, so the card and the list never show it twice.
 */
internal fun historySections(
    rows: List<HistoryRow>,
    continueEntry: VideoHistoryEntry? = null,
): List<HistorySection> =
    rows
        .withIndex()
        .groupBy { historySectionKey(it.value.entry.timestamp) }
        .mapNotNull { (key, dayRows) ->
            val collapsed =
                dayRows
                    .groupBy { it.value.entry.isMusic to it.value.entry.videoId }
                    .values
                    .map { repeats ->
                        val latest = repeats.maxByOrNull { it.value.entry.timestamp } ?: repeats.first()
                        IndexedValue(latest.index, HistoryDayRow(latest.value, repeats.size))
                    }.filterNot { dayRow ->
                        continueEntry != null &&
                            dayRow.value.row.entry.isMusic == continueEntry.isMusic &&
                            dayRow.value.row.entry.videoId == continueEntry.videoId &&
                            historySectionKey(dayRow.value.row.entry.timestamp) ==
                            historySectionKey(continueEntry.timestamp)
                    }.sortedBy { it.index }
            if (collapsed.isEmpty()) null else HistorySection(key, collapsed)
        }

private fun LazyListState.firstVisibleSectionTimestamp(): Long? =
    layoutInfo.visibleItemsInfo.firstNotNullOfOrNull { item ->
        (item.key as? String)
            ?.takeIf { it.startsWith(SECTION_HEADER_KEY_PREFIX) }
            ?.removePrefix(SECTION_HEADER_KEY_PREFIX)
            ?.toLongOrNull()
    }

@Composable
internal fun sectionTitle(
    timestamp: Long,
    today: Long,
): String {
    val locale = Locale.getDefault()
    val weekdayFormat = remember(locale) { SimpleDateFormat("EEEE", locale) }
    val dateFormat = remember(locale) { SimpleDateFormat("MMMM d, yyyy", locale) }
    val target = startOfDay(timestamp)
    val diffDays = ((today - target) / MILLIS_PER_DAY).toInt()

    return when (diffDays) {
        0 -> stringResource(R.string.time_today)
        1 -> stringResource(R.string.time_yesterday)
        in 2 until DAYS_IN_WEEK -> weekdayFormat.format(target)
        else -> dateFormat.format(target)
    }
}
