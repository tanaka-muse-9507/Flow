package io.github.aedev.flow.ui.screens.settings.index

import io.github.aedev.flow.ui.components.settings.SettingEntry
import io.github.aedev.flow.ui.components.settings.SettingsDestination
import io.github.aedev.flow.ui.screens.equalizer.EqualizerIndex

/** Every option in Settings, in the order the pages show them. */
internal object SettingsIndex {
    /**
     * 流光精简已删的设置页:搜索整组封堵,目的地条目与页内选项都不可达。
     * 按 destination 封堵而非 key 子串,避免 dest.interests 等子页漏网,
     * 也避免 profile/notification 子串误伤缓冲配置、通知按钮等保留项。
     */
    // Nullable element type: DestinationIndex.destinationOf returns SettingsDestination?.
    private val removedDestinations: Set<SettingsDestination?> =
        setOf(
            SettingsDestination.TASTE,
            SettingsDestination.INTERESTS,
            SettingsDestination.HIDDEN_CONTENT,
            SettingsDestination.FAVOURITE_ARTISTS,
            SettingsDestination.DISCOVER_CHANNELS,
            SettingsDestination.TOPICS,
            SettingsDestination.INTEGRATIONS,
            SettingsDestination.SCROBBLING,
            SettingsDestination.DISCORD_PRESENCE,
            SettingsDestination.SYNC,
            SettingsDestination.PROFILES,
            SettingsDestination.PROFILE_EDIT,
            SettingsDestination.NOTIFICATIONS,
            SettingsDestination.WELLBEING,
            SettingsDestination.SECURITY,
            SettingsDestination.WIDGETS,
        )

    /** 保留页内已删的单行(Shorts/订阅/档案/图标/深度专注等),精确 key 前缀封堵。 */
    private val removedKeyPrefixes =
        listOf(
            "shorts",
            ".shorts",
            "_shorts",
            "content.subs",
            "content.home.subscriptions",
            "profiles.",
            "appearance.top_bar_profile",
            "appearance.settings_in_profile_menu",
            "appearance.app_icon",
            "home.persona",
            "home.deep_flow",
            "home.support",
            "about.website",
            "about.github",
            "about.reddit",
            "about.creator",
            "channel_auto_download.shorts",
            "library.saved_shorts",
            "quality.shorts",
            "navigation_bar.shorts",
        )

    val all: List<SettingEntry> by lazy {
        (HomeIndex.all +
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
            AboutIndex.all)
            .filterNot { entry ->
                entry.destination in removedDestinations ||
                    DestinationIndex.destinationOf(entry) in removedDestinations ||
                    removedKeyPrefixes.any { entry.key.lowercase().contains(it) }
            }
    }
}
