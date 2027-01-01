package io.github.aedev.flow.ui.components.shared

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.player.subtitle.CaptionTranslator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Fork patch (流光): native-Chinese UI text. Titles, descriptions and comments are
 * batch-translated through Bilibili Index-Translate (no key, no own-token cost),
 * cached in memory and on disk, and shown in Chinese by default; turning the
 * setting off restores the original text everywhere.
 */
private object ChineseTextTranslator {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val memory = mutableMapOf<String, String>()
    private val pending = mutableMapOf<String, MutableList<(String) -> Unit>>()
    private var flushScheduled = false
    private var diskCache: JSONObject? = null
    private var cacheFile: File? = null

    fun cached(text: String): String? = synchronized(memory) { memory[text] }

    fun request(
        context: Context,
        text: String,
        onResult: (String) -> Unit,
    ) {
        synchronized(memory) {
            memory[text]?.let {
                onResult(it)
                return
            }
            pending.getOrPut(text) { mutableListOf() } += onResult
            if (flushScheduled) return
            flushScheduled = true
        }
        scope.launch {
            delay(250)
            val batch: Map<String, List<(String) -> Unit>>
            synchronized(memory) {
                batch = pending.toMap()
                pending.clear()
                flushScheduled = false
            }
            if (batch.isEmpty()) return@launch
            loadDiskCache(context)
            val texts = batch.keys.toList()
            val fromDisk = texts.map { diskCache?.optString(hash(it))?.takeIf { v -> v.isNotEmpty() } }
            val missing = texts.filterIndexed { i, _ -> fromDisk[i] == null }
            val translatedMissing =
                if (missing.isEmpty()) {
                    emptyList()
                } else {
                    CaptionTranslator.aiConfig =
                        runCatching { PlayerPreferences(context).aiTranslateConfig.first() }
                            .getOrDefault(CaptionTranslator.aiConfig)
                    runCatching { CaptionTranslator.translateTexts(missing) }.getOrDefault(missing)
                }
            val results = mutableMapOf<String, String>()
            var diskDirty = false
            texts.forEachIndexed { i, text ->
                val result = fromDisk[i] ?: translatedMissing[missing.indexOf(text)]
                results[text] = result
                if (fromDisk[i] == null && result != text) {
                    diskCache?.put(hash(text), result)
                    diskDirty = true
                }
            }
            synchronized(memory) { memory.putAll(results) }
            if (diskDirty) saveDiskCache()
            withContext(Dispatchers.Main) {
                batch.forEach { (text, callbacks) ->
                    results[text]?.let { result -> callbacks.forEach { it(result) } }
                }
            }
        }
    }

    private fun hash(text: String): String =
        MessageDigest
            .getInstance("SHA-256")
            .digest(text.encodeToByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(32)

    @Synchronized
    private fun loadDiskCache(context: Context) {
        if (diskCache != null) return
        cacheFile = File(context.cacheDir, "chinese-text-cache.json")
        diskCache =
            runCatching {
                cacheFile?.takeIf { it.isFile }?.let { JSONObject(it.readText()) }
            }.getOrNull() ?: JSONObject()
    }

    @Synchronized
    private fun saveDiskCache() {
        runCatching {
            val cache = diskCache ?: return
            // Keep the cache bounded; oldest entries are dropped first.
            while (cache.length() > 4000) {
                val key = cache.keys().next()
                cache.remove(key)
            }
            cacheFile?.writeText(cache.toString())
        }
    }
}

/** The Chinese version of [text] when title translation is on, else [text] itself. */
@Composable
fun rememberChineseText(text: String): String {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) {
        PlayerPreferences(context).translateTitlesToChinese.collect { enabled = true } // 标题翻译统一强制中文
    }
    var translated by remember(text) { mutableStateOf(ChineseTextTranslator.cached(text)) }
    LaunchedEffect(text, enabled) {
        if (enabled == true && translated == null && CaptionTranslator.needsChineseTranslation(text)) {
            ChineseTextTranslator.request(context.applicationContext, text) { translated = it }
        }
    }
    return if (enabled == true) translated ?: text else text
}
