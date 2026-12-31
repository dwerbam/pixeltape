package com.dwerbam.pixeltape.podcast

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class PodcastSearchResult(
    val title: String = "",
    val author: String = "",
    val feedUrl: String = "",
    val artworkUrl: String = "",
    val genre: String = "",
    val episodeCountApprox: Int = 0,
    val source: String = "" // itunes | gpodder
)

/** Directorio F5: iTunes Search API (principal) + gPodder (complementario). Sin clave. */
object PodcastDirectory {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private fun getText(url: String): String {
        val req = Request.Builder().url(url).header("User-Agent", "PIXEL TAPE/1.1 podcast").build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            return resp.body?.string().orEmpty()
        }
    }

    fun searchItunes(term: String, country: String = "ES", limit: Int = 25): List<PodcastSearchResult> {
        val q = URLEncoder.encode(term, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$q&media=podcast&entity=podcast&limit=$limit&country=$country"
        val root = JSONObject(getText(url))
        val arr = root.optJSONArray("results") ?: return emptyList()
        val out = mutableListOf<PodcastSearchResult>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val feedUrl = o.optString("feedUrl", "")
            if (feedUrl.isBlank()) continue
            out += PodcastSearchResult(
                title = o.optString("collectionName", "").ifBlank { o.optString("trackName", "") },
                author = o.optString("artistName", ""),
                feedUrl = feedUrl,
                artworkUrl = o.optString("artworkUrl600", "").ifBlank { o.optString("artworkUrl100", "") },
                genre = o.optString("primaryGenreName", ""),
                episodeCountApprox = o.optInt("trackCount", 0),
                source = "itunes"
            )
        }
        return out
    }

    fun searchGpodder(term: String, limit: Int = 25): List<PodcastSearchResult> {
        val q = URLEncoder.encode(term, "UTF-8")
        val url = "https://gpodder.net/api/2/search.json?q=$q"
        val root = JSONObject(getText(url))
        val arr = optArrayAny(root) ?: return emptyList()
        val out = mutableListOf<PodcastSearchResult>()
        for (i in 0 until minOf(arr.length(), limit)) {
            val o = arr.optJSONObject(i) ?: continue
            // gPodder search: title, author, url (feed), scale_logo_image / logo_url
            val feedUrl = o.optString("url", "").ifBlank { o.optString("feed_url", "") }
            if (feedUrl.isBlank()) continue
            val art = o.optString("scale_logo_image", "").ifBlank { o.optString("logo_url", "") }
                .ifBlank { o.optString("image", "") }
            val episodes = o.optInt("episodes", 0)
            out += PodcastSearchResult(
                title = o.optString("title", ""),
                author = o.optString("author", ""),
                feedUrl = feedUrl,
                artworkUrl = art,
                genre = "",
                episodeCountApprox = episodes,
                source = "gpodder"
            )
        }
        return out
    }

    private fun optArrayAny(root: JSONObject): org.json.JSONArray? {
        root.keys().forEach { k ->
            val v = root.optJSONArray(k)
            if (v != null) return v
        }
        return null
    }

    /** Busca en iTunes y completa sin duplicar feeds (gPodder solo si iTunes falla o añade nuevos). */
    fun search(term: String, country: String = "ES"): List<PodcastSearchResult> {
        val query = term.trim()
        if (query.isBlank()) return emptyList()
        val byFeed = linkedMapOf<String, PodcastSearchResult>()
        runCatching { searchItunes(query, country) }.getOrDefault(emptyList()).forEach { r ->
            if (r.feedUrl.isNotBlank()) byFeed[r.feedUrl] = r
        }
        runCatching { searchGpodder(query) }.getOrDefault(emptyList()).forEach { r ->
            if (r.feedUrl.isNotBlank() && !byFeed.containsKey(r.feedUrl)) byFeed[r.feedUrl] = r
        }
        return byFeed.values.toList()
    }
}
