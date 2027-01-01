package io.github.aedev.flow.ui.screens.settings.region

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aedev.flow.R
import io.github.aedev.flow.data.local.AiTranslateConfig
import io.github.aedev.flow.data.local.CONTENT_LANGUAGE_FOLLOW_APP
import io.github.aedev.flow.player.stream.CaptionTrackResolver
import io.github.aedev.flow.ui.components.settings.SettingsPage
import io.github.aedev.flow.ui.components.settings.choice
import io.github.aedev.flow.ui.components.settings.nav
import io.github.aedev.flow.ui.components.settings.switch
import io.github.aedev.flow.ui.components.shared.FlowAlertDialog
import io.github.aedev.flow.ui.components.shared.FlowChoice
import io.github.aedev.flow.ui.components.shared.FlowChoiceDialog
import io.github.aedev.flow.ui.screens.settings.index.LanguageRegionIndex
import io.github.aedev.flow.utils.AppLanguageManager
import io.github.aedev.flow.utils.LanguageCatalog
import io.github.aedev.flow.utils.RegionCatalog

private enum class LanguageRegionDialog {
    APP_LANGUAGE,
    CONTENT_LANGUAGE,
    CONTENT_COUNTRY,
    AUDIO_LANGUAGE,
    SUBTITLE_LANGUAGE,
    AI_CONFIG,
}

/** The UI language, and the language and country YouTube serves content for. */
@Composable
internal fun LanguageRegionScreen(
    onBack: (() -> Unit)?,
    highlight: String?,
    viewModel: LanguageRegionViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
    val contentLanguage by viewModel.contentLanguage.collectAsStateWithLifecycle()
    val contentCountry by viewModel.contentCountry.collectAsStateWithLifecycle()
    val audioLanguage by viewModel.audioLanguage.collectAsStateWithLifecycle()
    val subtitleLanguage by viewModel.subtitleLanguage.collectAsStateWithLifecycle()
    val aiTranslate by viewModel.aiTranslate.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf<LanguageRegionDialog?>(null) }

    val systemDefault = stringResource(R.string.settings_language_system_default)
    val followApp = stringResource(R.string.music_content_language_follow_app)
    val appLanguages = remember { AppLanguageManager.getSupportedLanguages() }
    val normalizedAppLanguage = AppLanguageManager.normalizeLanguageTag(appLanguage)
    val appLanguageLabel =
        if (normalizedAppLanguage == AppLanguageManager.SYSTEM_DEFAULT) {
            systemDefault
        } else {
            appLanguages.firstOrNull { it.tag == normalizedAppLanguage }?.nativeName
                ?: AppLanguageManager.getLanguageLabel(normalizedAppLanguage)
        }
    val contentLanguageLabel =
        viewModel.contentLanguages.firstOrNull { it.tag == contentLanguage }?.nativeName ?: followApp
    val countryLabel = remember(contentCountry) { RegionCatalog.displayName(contentCountry) }

    SettingsPage(
        title = stringResource(R.string.settings_language_region_title),
        onBack = onBack,
        highlight = highlight,
    ) {
        group(key = "language_region.languages") {
            nav(
                LanguageRegionIndex.appLanguage,
                value = appLanguageLabel,
                icon = Icons.Outlined.Language,
                showChevron = false,
                onClick = { dialog = LanguageRegionDialog.APP_LANGUAGE },
            )
            nav(
                LanguageRegionIndex.contentLanguage,
                value = contentLanguageLabel,
                icon = Icons.Outlined.Translate,
                showChevron = false,
                onClick = { dialog = LanguageRegionDialog.CONTENT_LANGUAGE },
            )
            nav(
                LanguageRegionIndex.contentCountry,
                value = countryLabel,
                icon = Icons.Outlined.Public,
                showChevron = false,
                onClick = { dialog = LanguageRegionDialog.CONTENT_COUNTRY },
            )
            switch(
                LanguageRegionIndex.originalTitles,
                state = viewModel.originalTitles,
                onCheckedChange = viewModel::setOriginalTitles,
                icon = Icons.Outlined.Title,
            )
        }
        group(key = "language_region.captions", header = R.string.settings_section_language_captions) {
            choice(LanguageRegionIndex.audioLanguage, onClick = { dialog = LanguageRegionDialog.AUDIO_LANGUAGE }) {
                if (audioLanguage == ORIGINAL_AUDIO) {
                    stringResource(R.string.player_settings_audio_original)
                } else {
                    LanguageCatalog.displayName(audioLanguage)
                }
            }
            choice(LanguageRegionIndex.subtitleLanguage, onClick = { dialog = LanguageRegionDialog.SUBTITLE_LANGUAGE }) {
                if (subtitleLanguage == CaptionTrackResolver.NO_PREFERRED_LANGUAGE) {
                    stringResource(R.string.player_settings_subtitle_language_none)
                } else {
                    LanguageCatalog.displayName(subtitleLanguage)
                }
            }
            switch(
                LanguageRegionIndex.autoCaptions,
                state = viewModel.autoCaptions,
                onCheckedChange = viewModel::setAutoCaptions,
            )
            switch(
                LanguageRegionIndex.translateSubtitles,
                state = viewModel.translateSubtitles,
                onCheckedChange = viewModel::setTranslateSubtitles,
            )
            switch(
                LanguageRegionIndex.bilingualSubtitles,
                state = viewModel.bilingualSubtitles,
                onCheckedChange = viewModel::setBilingualSubtitles,
            )
            switch(
                LanguageRegionIndex.translateTitles,
                state = viewModel.translateTitles,
                onCheckedChange = viewModel::setTranslateTitles,
            )
            switch(
                LanguageRegionIndex.aiTranslate,
                checked = aiTranslate.enabled,
                onCheckedChange = viewModel::setAiTranslateEnabled,
            )
            nav(
                LanguageRegionIndex.aiTranslateConfig,
                valueText = {
                    if (aiTranslate.model.isBlank()) {
                        stringResource(R.string.settings_ai_translate_not_configured)
                    } else {
                        aiTranslate.model
                    }
                },
                showChevron = false,
                onClick = { dialog = LanguageRegionDialog.AI_CONFIG },
            )
        }
    }

    when (dialog) {
        LanguageRegionDialog.APP_LANGUAGE -> {
            FlowChoiceDialog(
                title = stringResource(R.string.settings_language_dialog_title),
                options =
                    listOf(
                        FlowChoice(
                            AppLanguageManager.SYSTEM_DEFAULT,
                            systemDefault,
                            stringResource(R.string.settings_item_app_language_subtitle),
                        ),
                    ) +
                        appLanguages.map { option ->
                            FlowChoice(option.tag, option.nativeName, option.localizedName.takeIf { it != option.nativeName })
                        },
                selected = normalizedAppLanguage,
                onSelect = { tag ->
                    viewModel.setAppLanguage(tag).invokeOnCompletion {
                        if (!AppLanguageManager.systemStoresLanguage) AppLanguageManager.activityContext(context)?.recreate()
                    }
                },
                onDismiss = { dialog = null },
            )
        }

        LanguageRegionDialog.CONTENT_LANGUAGE -> {
            FlowChoiceDialog(
                title = stringResource(R.string.music_content_language_dialog_title),
                options =
                    listOf(FlowChoice(CONTENT_LANGUAGE_FOLLOW_APP, followApp)) +
                        viewModel.contentLanguages.map { FlowChoice(it.tag, it.nativeName, it.localizedName) },
                selected = contentLanguage,
                onSelect = viewModel::setContentLanguage,
                onDismiss = { dialog = null },
            )
        }

        LanguageRegionDialog.CONTENT_COUNTRY -> {
            FlowChoiceDialog(
                title = stringResource(R.string.settings_region_dialog_title),
                options = remember { RegionCatalog.sorted().map { (code, name) -> FlowChoice(code, name) } },
                selected = contentCountry,
                onSelect = viewModel::setContentCountry,
                onDismiss = { dialog = null },
            )
        }

        LanguageRegionDialog.AUDIO_LANGUAGE -> {
            FlowChoiceDialog(
                title = stringResource(R.string.player_settings_audio_language_dialog_title),
                description = stringResource(R.string.player_settings_audio_language_dialog_body),
                options =
                    listOf(
                        FlowChoice(
                            ORIGINAL_AUDIO,
                            stringResource(R.string.player_settings_audio_original),
                            stringResource(R.string.player_settings_audio_original_desc),
                        ),
                    ) + languageChoices(),
                selected = audioLanguage,
                onSelect = viewModel::setAudioLanguage,
                onDismiss = { dialog = null },
            )
        }

        LanguageRegionDialog.SUBTITLE_LANGUAGE -> {
            FlowChoiceDialog(
                title = stringResource(R.string.player_settings_subtitle_language_dialog_title),
                description = stringResource(R.string.player_settings_subtitle_language_dialog_body),
                options =
                    listOf(
                        FlowChoice(
                            CaptionTrackResolver.NO_PREFERRED_LANGUAGE,
                            stringResource(R.string.player_settings_subtitle_language_none),
                            stringResource(R.string.player_settings_subtitle_language_none_desc),
                        ),
                    ) + languageChoices(),
                selected = subtitleLanguage,
                onSelect = viewModel::setSubtitleLanguage,
                onDismiss = { dialog = null },
            )
        }

        LanguageRegionDialog.AI_CONFIG -> {
            AiTranslateConfigDialog(
                initial = aiTranslate,
                onSave = { baseUrl, model, apiKey ->
                    viewModel.saveAiTranslateConfig(baseUrl, model, apiKey)
                    dialog = null
                },
                onDismiss = { dialog = null },
            )
        }

        null -> {
            Unit
        }
    }
}

@Composable
private fun languageChoices(): List<FlowChoice<String>> =
    remember {
        LanguageCatalog.codes
            .map { code ->
                val localized = LanguageCatalog.displayName(code)
                val native = LanguageCatalog.nativeName(code)
                FlowChoice(code, localized, native.takeIf { it != localized })
            }.sortedBy { it.label }
    }

/**
 * The viewer's own OpenAI-compatible AI, the third translation fallback after Bilibili
 * Index-Translate 2B/35B. The key is stored sealed with the Android Keystore and never shown back;
 * leaving it blank on save clears it.
 */
@Composable
private fun AiTranslateConfigDialog(
    initial: AiTranslateConfig,
    onSave: (baseUrl: String, model: String, apiKey: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var baseUrl by rememberSaveable { mutableStateOf(initial.baseUrl) }
    var model by rememberSaveable { mutableStateOf(initial.model) }
    var apiKey by rememberSaveable { mutableStateOf("") }
    FlowAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_ai_translate_config_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.settings_ai_translate_dialog_body), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text(stringResource(R.string.settings_ai_translate_base_url)) },
                    placeholder = { Text("https://api.openai.com/v1") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text(stringResource(R.string.settings_ai_translate_model)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text(stringResource(R.string.settings_ai_translate_api_key)) },
                    supportingText = {
                        Text(
                            stringResource(
                                if (initial.apiKey.isNotBlank()) {
                                    R.string.settings_ai_translate_key_saved
                                } else {
                                    R.string.settings_ai_translate_key_help
                                },
                            ),
                        )
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(baseUrl, model, apiKey) }) {
                Text(stringResource(R.string.btn_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_cancel)) } },
    )
}

private const val ORIGINAL_AUDIO = "original"
