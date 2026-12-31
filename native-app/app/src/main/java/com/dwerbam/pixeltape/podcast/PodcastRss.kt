package com.dwerbam.pixeltape.podcast

import android.util.Xml
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class PodcastFeedMeta(
    val title: String = "",
    val author: String = "",
    val description: String = "",
    val artworkUrl: String = "",
    val language: String = ""
)

data class PodcastEpisodeDraft(
    val guid: String = "",
    val title: String = "",
    val description: String = "",
    val enclosureUrl: String = "",
    val enclosureLength: Long = 0,
    val enclosureType: String = "",
    val pubDateMs: Long = 0,
    val durationSec: Double = 0.0,
    val artworkUrl: String = "",
    val chaptersUrl: String = "",
    val link: String = ""
)

data class PodcastFeedResult(
    val meta: PodcastFeedMeta,
    val episodes: List<PodcastEpisodeDraft>,
    val etag: String = "",
    val lastModified: String = ""
)

/** Ajustes Pocket Casts por canal (JSON en podcast_feeds.effectsJson). */
data class PodcastEffects(
    val speed: Float = 1f,                    // 0.5x..3x
    val trimSilence: String = "off",          // off | soft | medium | aggressive
    val volumeBoostDb: Float = 0f,            // -12..+12 dB (clamp a +6 en el procesador)
    val skipIntroSec: Int = 0,
    val skipOutroSec: Int = 0,
    val autoDeletePlayed: Boolean = false,
    val autoDeleteAfterDays: Int = 30,        // por defecto: borrar escuchados a los 30 días (0 = desactivado)
    val autoDownload: Boolean = true,         // por defecto: descargar novedades
    val keepMaxEpisodes: Int = 5,             // por defecto: guardar los últimos 5 (0 = sin límite)
    val wifiOnly: Boolean = true,
    val downloadLimitGb: Double = 1.0         // ~5 episodios de ~40-60 MB caben de sobra; 0 = sin límite
) {
    fun toJson(): String {
        val o = JSONObject()
        o.put("speed", speed.toDouble())
        o.put("trimSilence", trimSilence)
        o.put("volumeBoostDb", volumeBoostDb.toDouble())
        o.put("skipIntroSec", skipIntroSec)
        o.put("skipOutroSec", skipOutroSec)
        o.put("autoDeletePlayed", if (autoDeletePlayed) 1 else 0)
        o.put("autoDeleteAfterDays", autoDeleteAfterDays)
        o.put("autoDownload", if (autoDownload) 1 else 0)
        o.put("keepMaxEpisodes", keepMaxEpisodes)
        o.put("wifiOnly", if (wifiOnly) 1 else 0)
        o.put("downloadLimitGb", downloadLimitGb)
        return o.toString()
    }

    companion object {
        fun fromJson(raw: String?): PodcastEffects {
            if (raw.isNullOrBlank()) return PodcastEffects()
            return try {
                val o = JSONObject(raw)
                PodcastEffects(
                    speed = o.optDouble("speed", 1.0).toFloat().coerceIn(0.5f, 3f),
                    trimSilence = o.optString("trimSilence", "off").ifBlank { "off" },
                    volumeBoostDb = o.optDouble("volumeBoostDb", 0.0).toFloat().coerceIn(-12f, 12f),
                    skipIntroSec = o.optInt("skipIntroSec", 0).coerceAtLeast(0),
                    skipOutroSec = o.optInt("skipOutroSec", 0).coerceAtLeast(0),
                    autoDeletePlayed = o.optInt("autoDeletePlayed", 0) == 1,
                    autoDeleteAfterDays = o.optInt("autoDeleteAfterDays", 30).coerceAtLeast(0),
                    autoDownload = o.optInt("autoDownload", 1) == 1,
                    keepMaxEpisodes = o.optInt("keepMaxEpisodes", 5).coerceAtLeast(0),
                    wifiOnly = o.optInt("wifiOnly", 1) == 1,
                    downloadLimitGb = o.optDouble("downloadLimitGb", 1.0).coerceAtLeast(0.0)
                )
            } catch (_: Exception) { PodcastEffects() }
        }
    }
}

fun parseDurationSec(raw: String?): Double {
    val s = raw?.trim().orEmpty()
    if (s.isBlank()) return 0.0
    return try {
        when {
            s.contains(':') -> s.split(':').map { it.toDoubleOrNull() ?: 0.0 }
                .fold(0.0) { acc, v -> acc * 60 + v }
            else -> s.toDoubleOrNull() ?: 0.0
        }
    } catch (_: Exception) { 0.0 }
}

fun parseRfc822Date(raw: String?): Long {
    val s = raw?.trim().orEmpty()
    if (s.isBlank()) return 0L
    val patterns = listOf(
        "EEE, dd MMM yyyy HH:mm:ss zzz",
        "EEE, dd MMM yyyy HH:mm:ss Z",
        "EEE, d MMM yyyy HH:mm:ss zzz",
        "EEE, dd MMM yyyy HH:mm:ss",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd HH:mm:ss"
    )
    for (p in patterns) {
        try {
            val f = SimpleDateFormat(p, Locale.US)
            // No forzar UTC: los patrones con zona (zzz/Z/XXX) ya la llevan.
            val d = f.parse(s) ?: continue
            return d.time
        } catch (_: Exception) { }
    }
    return 0L
}

object PodcastRssParser {
    // Feeds enormes (miles de episodios) se acotan a los más recientes para no saturar Room/UI.
    private const val MAX_EPISODES = 300

    fun parse(bytes: ByteArray): PodcastFeedResult {
        val parser = Xml.newPullParser()
        // Con namespaces: parser.localName es fiable en Android y CDATA llega como TEXT.
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        parser.setInput(ByteArrayInputStream(bytes), null)

        var metaTitle = ""
        var metaAuthor = ""
        var metaDesc = ""
        var metaArtwork = ""
        var metaLang = ""
        val episodes = mutableListOf<PodcastEpisodeDraft>()

        var inChannel = false
        var inItem = false
        var inImage = false // <image> del canal (su <url> es la portada)
        var cur = mutableMapOf<String, String>()
        var curArtwork = ""
        var curChapters = ""
        var curTitle = ""
        var curLink = ""

        fun localName(raw: String): String = raw.substringAfterLast(':').lowercase()
        fun attr(name: String): String {
            // Atributos con o sin prefijo de namespace.
            parser.getAttributeValue(null, name)?.let { return it }
            for (i in 0 until parser.attributeCount) {
                val an = parser.getAttributeName(i)?.lowercase().orEmpty()
                if (an == name.lowercase() || an.substringAfterLast(':') == name.lowercase()) {
                    parser.getAttributeValue(i)?.let { return it }
                }
            }
            return ""
        }

        var event = parser.eventType
        // Pila de etiquetas: en eventos TEXT/CDSECT parser.name no trae la etiqueta contenedora.
        val tagStack = ArrayDeque<String>()
        while (event != XmlPullParser.END_DOCUMENT) {
            val rawName = (parser.name ?: "").lowercase()
            var ln = localName(rawName)
            if (event == XmlPullParser.TEXT || event == XmlPullParser.CDSECT) {
                ln = tagStack.lastOrNull().orEmpty()
            } else if (event == XmlPullParser.START_TAG) {
                tagStack.addLast(ln)
            } else if (event == XmlPullParser.END_TAG) {
                if (tagStack.isNotEmpty()) tagStack.removeLast()
            }
            when (event) {
                XmlPullParser.START_TAG -> {
                    when {
                        ln == "channel" -> inChannel = true
                        ln == "item" || ln == "entry" -> {
                            inItem = true
                            cur = mutableMapOf(); curArtwork = ""; curChapters = ""; curTitle = ""; curLink = ""
                        }
                        ln == "image" && inChannel && !inItem -> {
                            inImage = true
                            // <itunes:image href="…"/> de canal (con namespaces ln ya es "image").
                            val href = attr("href")
                            if (href.isNotBlank()) metaArtwork = href
                        }
                        inItem && ln == "enclosure" -> {
                            cur["enclosureUrl"] = attr("url")
                            cur["enclosureLength"] = attr("length").ifBlank { "0" }
                            cur["enclosureType"] = attr("type")
                        }
                        inItem && ln == "image" -> {
                            val href = attr("href")
                            if (href.isNotBlank()) curArtwork = href
                        }
                        inChannel && !inItem && ln == "image" -> {
                            val href = attr("href")
                            if (href.isNotBlank()) metaArtwork = href
                        }
                        ln == "chapters" -> {
                            val href = attr("href").ifBlank { attr("url") }
                            if (href.isNotBlank()) curChapters = href
                        }
                        ln == "link" && inItem -> {
                            val href = attr("href")
                            if (href.isNotBlank()) curLink = href
                        }
                    }
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                    val t = parser.text?.trim().orEmpty()
                    if (t.isNotBlank()) {
                        when {
                            inItem -> when (ln) {
                                "title" -> if (curTitle.isBlank()) curTitle = t
                                "guid", "id" -> if (cur["guid"].isNullOrBlank()) cur["guid"] = t
                                "description", "summary", "content" -> if (cur["description"].isNullOrBlank()) cur["description"] = t
                                "pubdate", "published", "updated" -> if (cur["pubDate"].isNullOrBlank()) cur["pubDate"] = t
                                "duration" -> cur["duration"] = t
                                "link" -> if (curLink.isBlank()) curLink = t
                            }
                            inChannel -> when {
                                inImage && ln == "url" -> if (metaArtwork.isBlank()) metaArtwork = t
                                else -> when (ln) {
                                    "title" -> if (metaTitle.isBlank()) metaTitle = t
                                    "author", "creator" -> if (metaAuthor.isBlank()) metaAuthor = t
                                    "description", "subtitle" -> if (metaDesc.isBlank()) metaDesc = t
                                    "language" -> if (metaLang.isBlank()) metaLang = t
                                }
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when {
                        (ln == "item" || ln == "entry") && inItem -> {
                            val url = cur["enclosureUrl"].orEmpty()
                            if (url.isNotBlank()) {
                                episodes += PodcastEpisodeDraft(
                                    guid = cur["guid"].orEmpty().ifBlank { url },
                                    title = curTitle.ifBlank { cur["title"].orEmpty() },
                                    description = cur["description"].orEmpty(),
                                    enclosureUrl = url,
                                    enclosureLength = cur["enclosureLength"]?.toLongOrNull() ?: 0L,
                                    enclosureType = cur["enclosureType"].orEmpty(),
                                    pubDateMs = parseRfc822Date(cur["pubDate"]),
                                    durationSec = parseDurationSec(cur["duration"]),
                                    artworkUrl = curArtwork,
                                    chaptersUrl = curChapters,
                                    link = curLink.ifBlank { cur["link"].orEmpty() }
                                )
                            }
                            inItem = false
                            cur = mutableMapOf()
                        }
                        ln == "image" && inChannel && !inItem -> inImage = false
                        ln == "channel" -> inChannel = false
                    }
                }
            }
            event = parser.next()
        }
        // Más recientes primero, acotado.
        val sorted = episodes.sortedByDescending { it.pubDateMs }.take(MAX_EPISODES)
        return PodcastFeedResult(
            meta = PodcastFeedMeta(
                title = metaTitle,
                author = metaAuthor,
                description = metaDesc,
                artworkUrl = metaArtwork,
                language = metaLang
            ),
            episodes = sorted
        )
    }
}

class PodcastHttpClient {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    /** Devuelve null si 304 (sin cambios). */
    fun fetchFeed(url: String, etag: String = "", lastModified: String = ""): PodcastFeedResult? {
        val req = Request.Builder().url(url)
            .header("User-Agent", "PIXEL TAPE/1.1 podcast")
            .header("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml, */*")
        if (etag.isNotBlank()) req.header("If-None-Match", etag)
        if (lastModified.isNotBlank()) req.header("If-Modified-Since", lastModified)
        client.newCall(req.build()).execute().use { resp ->
            if (resp.code == 304) return null
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val body = resp.body?.bytes() ?: throw IllegalStateException("Respuesta vacía")
            val parsed = PodcastRssParser.parse(body)
            return parsed.copy(
                etag = resp.header("ETag") ?: etag,
                lastModified = resp.header("Last-Modified") ?: lastModified
            )
        }
    }

    fun fetchBytes(url: String, maxBytes: Int = 2_000_000): ByteArray {
        val req = Request.Builder().url(url).header("User-Agent", "PIXEL TAPE/1.1 podcast").build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            // Acotar lectura para no tragarse un fichero gigante por error.
            val src = resp.body?.source() ?: throw IllegalStateException("Respuesta vacía")
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val n = src.read(buf)
                if (n == -1) break
                total += n
                if (total > maxBytes) break
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        }
    }

    fun fetchText(url: String, maxBytes: Int = 2_000_000): String = fetchBytes(url, maxBytes).toString(Charsets.UTF_8)

    fun fetchChaptersJson(url: String): List<com.dwerbam.pixeltape.data.PodcastChapter> {
        val raw = fetchText(url)
        val root = JSONObject(raw)
        val arr = root.optJSONArray("chapters") ?: return emptyList()
        val out = mutableListOf<com.dwerbam.pixeltape.data.PodcastChapter>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out += com.dwerbam.pixeltape.data.PodcastChapter(
                startSec = o.optDouble("startTime", 0.0),
                title = o.optString("title", ""),
                url = o.optString("url", ""),
                img = o.optString("img", "")
            )
        }
        return out.sortedBy { it.startSec }
    }

    fun isAudioUrl(url: String): Boolean {
        if (url.isBlank()) return false
        return try {
            val path = URI(url).path?.lowercase().orEmpty()
            path.endsWith(".mp3") || path.endsWith(".m4a") || path.endsWith(".ogg") ||
                path.endsWith(".oga") || path.endsWith(".opus") || path.endsWith(".wav") ||
                path.endsWith(".aac") || path.endsWith(".webm") || path.endsWith(".flac")
        } catch (_: Exception) { false }
    }
}
