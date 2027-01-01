package io.github.aedev.flow.ui.screens.settings.index

import io.github.aedev.flow.R
import io.github.aedev.flow.ui.components.settings.SettingEntry
import io.github.aedev.flow.ui.components.settings.SettingsDestination

internal object LanguageRegionIndex {
    private val page = SettingsDestination.LANGUAGE_REGION

    val appLanguage =
        SettingEntry(
            key = "language_region.app_language",
            title = R.string.settings_item_app_language,
            keywords = R.string.settings_keywords_language,
            destination = page,
        )
    val contentLanguage =
        SettingEntry(
            key = "language_region.content_language",
            title = R.string.music_content_language_title,
            summary = R.string.settings_content_language_summary,
            keywords = R.string.settings_keywords_language,
            destination = page,
        )
    val contentCountry =
        SettingEntry(
            key = "language_region.content_country",
            title = R.string.music_content_country_title,
            summary = R.string.settings_content_country_summary,
            keywords = R.string.settings_keywords_region,
            destination = page,
        )

    val originalTitles =
        SettingEntry(
            key = "language_region.original_titles",
            title = R.string.settings_original_titles,
            summary = R.string.settings_original_titles_summary,
            keywords = R.string.settings_keywords_original_titles,
            destination = page,
        )


    val audioLanguage =
        SettingEntry(
            key = "language_region.audio_language",
            title = R.string.player_settings_audio_language,
            section = R.string.settings_section_language_captions,
            destination = page,
        )
    val subtitleLanguage =
        SettingEntry(
            key = "language_region.subtitle_language",
            title = R.string.player_settings_subtitle_language,
            keywords = R.string.settings_keywords_captions,
            section = R.string.settings_section_language_captions,
            destination = page,
        )
    val autoCaptions =
        SettingEntry(
            key = "language_region.auto_captions",
            title = R.string.player_settings_auto_enable_subtitles,
            summary = R.string.player_settings_auto_enable_subtitles_subtitle,
            keywords = R.string.settings_keywords_captions,
            section = R.string.settings_section_language_captions,
            destination = page,
        )
    val translateSubtitles =
        SettingEntry(
            key = "language_region.translate_subtitles",
            title = R.string.player_settings_translate_subtitles,
            summary = R.string.player_settings_translate_subtitles_subtitle,
            keywords = R.string.settings_keywords_captions,
            section = R.string.settings_section_language_captions,
            destination = page,
        )
    val bilingualSubtitles =
        SettingEntry(
            key = "language_region.bilingual_subtitles",
            title = R.string.player_settings_bilingual_subtitles,
            summary = R.string.player_settings_bilingual_subtitles_subtitle,
            keywords = R.string.settings_keywords_captions,
            section = R.string.settings_section_language_captions,
            destination = page,
        )
    val translateTitles =
        SettingEntry(
            key = "language_region.translate_titles",
            title = R.string.player_settings_translate_titles,
            summary = R.string.player_settings_translate_titles_subtitle,
            keywords = R.string.settings_keywords_captions,
            section = R.string.settings_section_language_captions,
            destination = page,
        )
    val aiTranslate =
        SettingEntry(
            key = "language_region.ai_translate",
            title = R.string.settings_ai_translate_title,
            summary = R.string.settings_ai_translate_subtitle,
            keywords = R.string.settings_keywords_translation,
            section = R.string.settings_section_language_captions,
            destination = page,
        )
    val aiTranslateConfig =
        SettingEntry(
            key = "language_region.ai_translate_config",
            title = R.string.settings_ai_translate_config_title,
            summary = R.string.settings_ai_translate_config_subtitle,
            keywords = R.string.settings_keywords_translation,
            section = R.string.settings_section_language_captions,
            destination = page,
        )

    val all =
        listOf(
            appLanguage,
            contentLanguage,
            contentCountry,
            originalTitles,
            audioLanguage,
            subtitleLanguage,
            autoCaptions,
            translateSubtitles,
            bilingualSubtitles,
            translateTitles,
            aiTranslate,
            aiTranslateConfig,
        )
}
