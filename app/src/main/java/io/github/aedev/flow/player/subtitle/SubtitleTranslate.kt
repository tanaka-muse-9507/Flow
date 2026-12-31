package io.github.aedev.flow.player.subtitle

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.player.stream.CaptionFormat
import io.github.aedev.flow.player.stream.CaptionSource
import io.github.aedev.flow.player.stream.ResolvedCaption
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private const val TAG = "SubtitleTranslate"
private const val SEPARATOR = "@@@"
private const val CHUNK_CHARS = 1200
private const val CHUNK_SEGMENTS = 30

/**
 * Fork patch: translate non-Chinese YouTube captions into Simplified Chinese through
 * Bilibili Index-Translate (no key, no own-token cost), keeping the original timing.
 * The whole caption document is buffered, its text segments are translated in batches,
 * and the result is cached on disk keyed by the document content. Any failure serves
 * the original document untouched.
 */
@UnstableApi
object SubtitleTranslate {
    fun wrap(
        context: Context,
        caption: ResolvedCaption,
        delegate: DataSource.Factory,
    ): DataSource.Factory {
        if (caption.source != CaptionSource.YOUTUBE) return delegate
        if (caption.languageTag.startsWith("zh", ignoreCase = true)) return delegate
        if (caption.format != CaptionFormat.SRV3 && caption.format != CaptionFormat.VTT) return delegate
        val appContext = context.applicationContext
        return DataSource.Factory { TranslatingDataSource(appContext, caption, delegate) }
    }

    internal fun enabled(context: Context): Boolean =
        runBlocking {
            withTimeoutOrNull(2_000) {
                PlayerPreferences(context).translateSubtitlesToChinese.first()
            } ?: true
        }
}

@UnstableApi
private class TranslatingDataSource(
    private val context: Context,
    private val caption: ResolvedCaption,
    private val delegateFactory: DataSource.Factory,
) : DataSource {
    private val listeners = mutableListOf<TransferListener>()
    private var data: ByteArray? = null
    private var position = 0
    private var uri: Uri? = null

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
    }

    override fun open(dataSpec: DataSpec): Long {
        val source = delegateFactory.createDataSource()
        listeners.forEach(source::addTransferListener)
        val bytes =
            try {
                source.open(dataSpec)
                val buffer = ByteArray(64 * 1024)
                val out = java.io.ByteArrayOutputStream()
                while (true) {
                    val read = source.read(buffer, 0, buffer.size)
                    if (read == -1) break
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            } finally {
                runCatching { source.close() }
            }
        uri = dataSpec.uri
        val translated =
            if (SubtitleTranslate.enabled(context)) {
                runCatching { CaptionTranslator.translateDocument(context, caption.format, bytes) }
                    .onFailure { Log.w(TAG, "Subtitle translation failed, serving original", it) }
                    .getOrNull()
            } else {
                null
            }
        data = translated ?: bytes
        position = 0
        return data!!.size.toLong()
    }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        val bytes = data ?: throw IOException("DataSource not open")
        if (position >= bytes.size) return -1
        val count = minOf(length, bytes.size - position)
        System.arraycopy(bytes, position, buffer, offset, count)
        position += count
        return count
    }

    override fun getUri(): Uri? = uri

    override fun getResponseHeaders(): Map<String, List<String>> = emptyMap()

    override fun close() {
        data = null
        position = 0
    }
}

internal object CaptionTranslator {
    private val client =
        OkHttpClient
            .Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val paragraphPattern = Regex("""<p\b([^>]*)>(.*?)</p>""", RegexOption.DOT_MATCHES_ALL)
    private val tagPattern = Regex("""<[^>]+>""")

    fun translateDocument(
        context: Context,
        format: CaptionFormat,
        bytes: ByteArray,
    ): ByteArray? {
        val cacheFile = cacheFile(context, bytes)
        if (cacheFile.isFile) {
            val cached = cacheFile.readBytes()
            if (cached.isNotEmpty()) return cached
        }
        val document = bytes.decodeToString()
        val translated =
            when (format) {
                CaptionFormat.SRV3 -> translateSrv3(document)
                CaptionFormat.VTT -> translateVtt(document)
                else -> null
            } ?: return null
        runCatching {
            cacheFile.parentFile?.mkdirs()
            cacheFile.writeBytes(translated)
        }
        return translated
    }

    private fun cacheFile(
        context: Context,
        bytes: ByteArray,
    ): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val name = digest.joinToString("") { "%02x".format(it) }
        return File(File(context.cacheDir, "subtitle-translate"), "$name.txt")
    }

    private fun translateSrv3(document: String): ByteArray? {
        val matches = paragraphPattern.findAll(document).toList()
        if (matches.isEmpty()) return null
        val segments = matches.map { unescapeXml(it.groupValues[2].replace(tagPattern, "")).trim() }
        val translations = translateSegments(segments) ?: return null
        val builder = StringBuilder()
        var cursor = 0
        matches.forEachIndexed { index, match ->
            builder.append(document, cursor, match.range.first)
            val text = translations[index].ifBlank { segments[index] }
            builder.append("<p").append(match.groupValues[1]).append(">")
            builder.append(escapeXml(text))
            builder.append("</p>")
            cursor = match.range.last + 1
        }
        builder.append(document, cursor, document.length)
        return builder.toString().encodeToByteArray()
    }

    private fun translateVtt(document: String): ByteArray? {
        val lines = document.lines()
        val groups = mutableListOf<IntRange>()
        var start = -1
        fun isText(line: String): Boolean {
            val trimmed = line.trim()
            return trimmed.isNotEmpty() &&
                !trimmed.startsWith("WEBVTT") &&
                !trimmed.startsWith("NOTE") &&
                !trimmed.contains("-->") &&
                trimmed.toIntOrNull() == null
        }
        lines.forEachIndexed { index, line ->
            if (isText(line)) {
                if (start < 0) start = index
            } else if (start >= 0) {
                groups += start until index
                start = -1
            }
        }
        if (start >= 0) groups += start until lines.size
        if (groups.isEmpty()) return null
        val segments =
            groups.map { range ->
                range.joinToString(" ") { lines[it].replace(tagPattern, "").trim() }.trim()
            }
        val translations = translateSegments(segments) ?: return null
        val out = lines.toMutableList()
        groups.forEachIndexed { index, range ->
            out[range.first] = translations[index].ifBlank { segments[index] }
            for (lineIndex in range.first + 1..range.last) out[lineIndex] = ""
        }
        return out.joinToString("\n").encodeToByteArray()
    }

    /** Translates unique segments in parallel batches; null when nothing could be translated. */
    private fun translateSegments(segments: List<String>): List<String>? {
        val unique = segments.filter { it.isNotBlank() && needsTranslation(it) }.distinct()
        if (unique.isEmpty()) return null
        val chunks = mutableListOf<List<String>>()
        var current = mutableListOf<String>()
        var chars = 0
        for (segment in unique) {
            if (current.isNotEmpty() && (chars + segment.length > CHUNK_CHARS || current.size >= CHUNK_SEGMENTS)) {
                chunks += current
                current = mutableListOf()
                chars = 0
            }
            current += segment
            chars += segment.length
        }
        if (current.isNotEmpty()) chunks += current

        val results = mutableMapOf<String, String>()
        val pool = Executors.newFixedThreadPool(4)
        try {
            val futures =
                chunks.map { chunk ->
                    pool.submit(
                        Callable {
                            runCatching { translateChunk(chunk) }.getOrNull()
                        },
                    )
                }
            futures.forEachIndexed { index, future ->
                val translated = runCatching { future.get(90, TimeUnit.SECONDS) }.getOrNull()
                if (translated != null) {
                    chunks[index].forEachIndexed { i, segment -> results[segment] = translated[i] }
                }
            }
        } finally {
            pool.shutdownNow()
        }
        if (results.isEmpty()) return null
        Log.d(TAG, "Translated ${results.size}/${unique.size} subtitle segments")
        return segments.map { results[it] ?: it }
    }

    private fun needsTranslation(text: String): Boolean {
        val letters = text.count { it.isLetter() }
        if (letters == 0) return false
        val chinese = text.count { it in '\u4e00'..'\u9fff' }
        return chinese * 2 < letters
    }

    private fun translateChunk(chunk: List<String>): List<String>? {
        val joined = chunk.joinToString("\n$SEPARATOR\n")
        for (model in listOf("Index-Translate-2B", "Index-Translate-35B-A3B")) {
            val output = runCatching { request(model, joined) }.getOrNull() ?: continue
            val parts = output.split(SEPARATOR).map { it.trim() }
            if (parts.size == chunk.size && parts.any { it.isNotBlank() }) return parts
        }
        if (chunk.size == 1) return null
        val singles = chunk.map { segment -> runCatching { request("Index-Translate-2B", segment) }.getOrNull() }
        return if (singles.any { !it.isNullOrBlank() }) singles.map { it.orEmpty() } else null
    }

    private fun request(
        model: String,
        text: String,
    ): String {
        val body =
            JSONObject().apply {
                put("model", model)
                put("temperature", 0.1)
                put("max_tokens", (text.length * 2 + 256).coerceIn(256, 4096))
                put(
                    "messages",
                    JSONArray()
                        .put(
                            JSONObject()
                                .put("role", "system")
                                .put(
                                    "content",
                                    "Translate each subtitle segment into fluent, natural Simplified Chinese. " +
                                        "Segments are separated by a line containing only $SEPARATOR. " +
                                        "Keep every separator line exactly as is, keep the same number of segments, " +
                                        "and output ONLY the translation without quotes or explanations.",
                                ),
                        ).put(JSONObject().put("role", "user").put("content", text)),
                )
            }
        val request =
            Request
                .Builder()
                .url("https://index-translate.bilibili.com/v1/chat/completions")
                .header("Authorization", "Bearer dummy")
                .header("Content-Type", "application/json")
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36",
                ).post(body.toString().toRequestBody(jsonMedia))
                .build()
        client.newCall(request).execute().use { response ->
            val responseText = response.body.string()
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val content =
                JSONObject(responseText)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                    .trim()
            if (content.isEmpty()) throw IOException("Empty translation")
            return content
        }
    }

    private fun escapeXml(text: String): String =
        text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")

    private fun unescapeXml(text: String): String =
        text
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&amp;", "&")
}
