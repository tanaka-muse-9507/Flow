package io.github.aedev.flow.ui.screens.settings.index

import io.github.aedev.flow.ui.components.settings.SettingEntry
import io.github.aedev.flow.ui.screens.equalizer.EqualizerIndex

/** Every option in Settings, in the order the pages show them. */
internal object SettingsIndex {
    val all: List<SettingEntry> by lazy {
        HomeIndex.all +
            TasteIndex.all +
            DestinationIndex.all +
            AppearanceIndex.all +
            ThemeIndex.all +
            CustomThemeIndex.all +
            FontIndex.all +
            NavigationBarIndex.all +
            DateTimeIndex.all +
            PlayerAppearanceIndex.all +
            LanguageRegionIndex.all +
            PlaybackIndex.all +
            EqualizerIndex.all +
            BufferIndex.all +
            QualityIndex.all +
            ContentIndex.all +
            MusicHomeIndex.all +
            LibrarySectionsIndex.all +
            TopicsIndex.all +
            IntegrationsIndex.all +
            ScrobblingIndex.all +
            DiscordPresenceIndex.all +
            ProfilesIndex.all +
            BackupIndex.all +
            DownloadsIndex.all +
            LocalMediaIndex.all +
            ChannelAutoDownloadIndex.all +
            NotificationsIndex.all +
            NetworkIndex.all +
            HistoryIndex.all +
            WellbeingIndex.all +
            SecurityIndex.all +
            WidgetsIndex.all +
            DiagnosticsIndex.all +
            AboutIndex.all
        // 流光精简:搜索也不露出 Shorts/订阅/登录相关项。
        .filterNot { entry ->
            val key = entry.key.lowercase()
            listOf(
                "shorts", ".subs", "subscription", "profile", "app_icon", "home.support", "about.website", "about.github", "about.reddit", "about.creator", "sync", "integration",
                "scrobbl", "discord", "notification", "wellbeing", "security",
                "widget", "topic", "channel_auto_download", "taste", "persona", "deep_flow", "deepflow",
            ).any(key::contains)
        }
    }
}
