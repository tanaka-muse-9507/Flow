package io.github.aedev.flow.ui.components.layout.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.aedev.flow.R
import io.github.aedev.flow.data.local.DEFAULT_NAV_TAB_ORDER

/** The downloads page other screens open over themselves, with a back arrow. */
const val DOWNLOADS_ROUTE = "downloads"

/** The Downloads tab's own copy of that page, so the page opened from Library never shows the bar. */
const val DOWNLOADS_TAB_ROUTE = "downloadsTab"

/** The local media page opened from Library, with a back arrow. */
const val LOCAL_MEDIA_ROUTE = "localMedia"

/** The Local media tab's own copy of that page, kept apart for the same reason as [DOWNLOADS_TAB_ROUTE]. */
const val LOCAL_MEDIA_TAB_ROUTE = "localMediaTab"

/**
 * A root destination of the app's primary navigation.
 *
 * [id] is what `navTabOrder` and `defaultNavTabIndex` persist, so it must never be renumbered.
 */
enum class FlowTab(
    val id: Int,
    val route: String,
    @StringRes val labelRes: Int,
) {
    Home(0, "home", R.string.nav_home),
    Hot(1, "hot", R.string.nav_hot),
    Music(2, "music", R.string.nav_music),
    Subscriptions(3, "subscriptions", R.string.nav_subs), // 流光:生长池,标签「推荐」
    Library(4, "library", R.string.library_history_label), // 流光:媒体库改历史,id/route 不变保排序兼容
    Search(5, "search", R.string.nav_search),
    Explore(6, "categories", R.string.nav_explore),
    Downloads(7, DOWNLOADS_TAB_ROUTE, R.string.nav_downloads),
    LocalMedia(8, LOCAL_MEDIA_TAB_ROUTE, R.string.nav_local_media),
    ;

    companion object {
        fun fromId(id: Int): FlowTab? = entries.firstOrNull { it.id == id }
    }
}

@Composable
fun FlowTab.icon(selected: Boolean): ImageVector =
    when (this) {
        FlowTab.Home -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
        FlowTab.Hot -> if (selected) Icons.Filled.Whatshot else Icons.Outlined.Whatshot
        FlowTab.Music -> if (selected) Icons.Filled.MusicNote else Icons.Outlined.MusicNote
        FlowTab.Subscriptions -> if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
        FlowTab.Library -> if (selected) Icons.Filled.History else Icons.Outlined.History
        FlowTab.Search -> if (selected) Icons.Filled.Search else Icons.Outlined.Search
        FlowTab.Explore -> if (selected) Icons.Filled.Explore else Icons.Outlined.Explore
        FlowTab.Downloads -> if (selected) Icons.Filled.Download else Icons.Outlined.Download
        FlowTab.LocalMedia -> if (selected) Icons.Filled.PermMedia else Icons.Outlined.PermMedia
    }

data class NavigationVisibility(
    val home: Boolean = true,
    val shorts: Boolean = false,
    val music: Boolean = true,
    val search: Boolean = false,
    val categories: Boolean = false,
    val downloads: Boolean = false,
    val localMedia: Boolean = false,
)

/**
 * The tabs to show, in the user's order. Subscriptions and Library cannot be hidden: every root
 * destination carries Notifications and Settings in its top bar, so one must always exist.
 */
fun visibleFlowTabs(
    order: List<Int>,
    visibility: NavigationVisibility,
): List<FlowTab> {
    val enabled =
        buildSet {
            if (visibility.home) add(FlowTab.Home)
            // 流光:Shorts 槽位换「热门」(id1 兼容旧排序),Shorts 本身全封禁。
            add(FlowTab.Hot)
            if (visibility.music) add(FlowTab.Music)
            add(FlowTab.Subscriptions)
            add(FlowTab.Library)
            if (visibility.search) add(FlowTab.Search)
            if (visibility.categories) add(FlowTab.Explore)
            if (visibility.downloads) add(FlowTab.Downloads)
            if (visibility.localMedia) add(FlowTab.LocalMedia)
        }
    return (order + DEFAULT_NAV_TAB_ORDER)
        .distinct()
        .mapNotNull(FlowTab::fromId)
        .filter(enabled::contains)
}

/** Whether top bars keep their search button; a Search tab behind "More" still counts as a tab. */
fun topBarSearchVisible(
    tabs: List<FlowTab>,
    hide: Boolean,
): Boolean = !(hide && FlowTab.Search in tabs)

fun resolveDefaultFlowTab(
    preferredId: Int,
    order: List<Int>,
    visibility: NavigationVisibility,
): FlowTab {
    val visible = visibleFlowTabs(order, visibility)
    return visible.firstOrNull { it.id == preferredId } ?: visible.first()
}
