package com.dwerbam.pixeltape.data

/** Listas .m3u/.m3u8: relativas a la lista, externas tal cual, contra LOCAL. */
data class PlaylistRef(val href: String, val title: String? = null)

fun isPlaylistExt(ext: String) = ext.lowercase() in PLAYLIST_EXTS

fun playlistDirOf(remotePath: String): String {
    val parts = remotePath.split("/").dropLast(1).filter { it.isNotEmpty() }
    return "/" + parts.joinToString("/")
}

fun resolvePlaylistRef(ref: String, baseDir: String): Pair<String?, String?> {
    val r = ref.trim()
    if (r.isEmpty()) return null to null
    if (Regex("^(https?:)?//", RegexOption.IGNORE_CASE).containsMatchIn(r) ||
        Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE).containsMatchIn(r)
    ) return null to r
    val decoded = runCatching { java.net.URLDecoder.decode(r, "UTF-8") }.getOrDefault(r).replace('\\', '/')
    val full = if (decoded.startsWith("/")) decoded else (if (baseDir == "/") "" else baseDir) + "/" + decoded
    val parts = mutableListOf<String>()
    for (seg in full.split("/")) {
        if (seg.isEmpty() || seg == ".") continue
        if (seg == "..") { if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex); continue }
        parts.add(seg)
    }
    return ("/" + parts.joinToString("/")) to null
}

fun parseM3u(text: String): List<PlaylistRef> {
    val out = mutableListOf<PlaylistRef>()
    for (raw in text.lineSequence()) {
        val line = raw.trim()
        if (line.isEmpty() || line.startsWith("#")) continue
        out.add(PlaylistRef(line, null))
    }
    return out
}

/** Resuelve contra listado actual + LOCAL. */
fun resolvePlaylist(
    playlist: RemoteEntry,
    text: String,
    byRemotePath: (String) -> RemoteEntry?,
    localByRemotePath: (String) -> RemoteEntry?,
    buildSynthetic: (remotePath: String, title: String?) -> RemoteEntry?
): List<RemoteEntry> {
    val refs = parseM3u(text)
    val baseDir = playlistDirOf(playlist.remotePath)
    val out = mutableListOf<RemoteEntry>()
    val seenExt = mutableSetOf<String>()
    for (ref in refs) {
        val (rp, extUrl) = resolvePlaylistRef(ref.href, baseDir)
        if (extUrl != null) {
            if (!seenExt.add(extUrl)) continue
            out.add(RemoteEntry(
                name = ref.title ?: extUrl.substringAfterLast('/').ifBlank { "stream" },
                remotePath = extUrl, fullPath = extUrl, isDir = false,
                ext = extOf(extUrl), sourceId = playlist.sourceId, sourceName = playlist.sourceName
            ))
            continue
        }
        if (rp == null) continue
        val match = byRemotePath(rp) ?: localByRemotePath(rp) ?: buildSynthetic(rp, ref.title)
        if (match != null) out.add(match)
    }
    return out
}
