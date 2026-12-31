package com.dwerbam.pixeltape.data

enum class Protocol { WEBDAV, SFTP }

data class Source(
    val id: String,
    val name: String = "",
    val protocol: Protocol = Protocol.WEBDAV,
    val url: String = "",
    val user: String = "",
    val pass: String = "",
    val remotePath: String = "/",
    val bridgeUrl: String = "ws://127.0.0.1:8765",
    val bridgeToken: String = "",
    val sftpHost: String = "",
    val sftpPort: Int = 22,
    val sftpUser: String = "",
    val sftpPassword: String = "",
    val sftpKeyPath: String = "",
    val sftpRemotePath: String = "/"
) {
    fun isConfigured(): Boolean = when (protocol) {
        Protocol.WEBDAV -> url.isNotBlank()
        Protocol.SFTP -> sftpHost.isNotBlank() && sftpUser.isNotBlank()
    }
    fun label(): String {
        if (name.isNotBlank()) return name.trim()
        return when (protocol) {
            Protocol.WEBDAV -> runCatching {
                val u = java.net.URI(url.trimEnd('/'))
                (u.host ?: url) + (u.path?.trimEnd('/') ?: "")
            }.getOrElse { url }
            Protocol.SFTP -> "$sftpUser@$sftpHost:$sftpPort"
        }
    }
}

data class RemoteEntry(
    val name: String,
    val remotePath: String,          // ruta virtual (sin raíz de fuente)
    val fullPath: String,            // ruta real dentro de la fuente
    val isDir: Boolean,
    val size: Long? = null,
    val ext: String = "",
    val sourceId: String = "",
    val sourceName: String = ""
)

val AUDIO_EXTS = setOf("mp3", "ogg", "oga", "opus", "m4a", "flac", "wav", "aac", "webm")
val PLAYLIST_EXTS = setOf("m3u", "m3u8")
val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

fun extOf(name: String?): String {
    if (name.isNullOrBlank()) return ""
    val i = name.lastIndexOf('.')
    if (i < 0 || i == name.length - 1) return ""
    return name.substring(i + 1).lowercase()
}
fun RemoteEntry.isAudio() = !isDir && ext.lowercase() in AUDIO_EXTS
fun RemoteEntry.isPlaylist() = !isDir && ext.lowercase() in PLAYLIST_EXTS
fun RemoteEntry.isImage() = !isDir && ext.lowercase() in IMAGE_EXTS
fun RemoteEntry.isPlayable() = isAudio() || isPlaylist()

fun fmtSize(bytes: Long?): String {
    if (bytes == null) return "?"
    if (bytes < 1024) return "$bytes B"
    if (bytes < 1024 * 1024) return "%.1f KB".format(bytes / 1024.0)
    return "%.1f MB".format(bytes / (1024.0 * 1024.0))
}
fun fmtTime(sec: Double): String {
    if (!sec.isFinite() || sec < 0) return "0:00"
    val s = sec.toInt()
    return "%d:%02d".format(s / 60, s % 60)
}

/** Ordenación de listados (persistida por pestaña). FECHA = alta en LOCAL; en remoto cae a nombre. */
enum class ListSort { NAME, SIZE, DATE }

fun sortRemoteEntries(list: List<RemoteEntry>, sort: ListSort, desc: Boolean): List<RemoteEntry> {
    val byName = compareBy<RemoteEntry> { it.name.lowercase() }.thenBy { it.sourceName.lowercase() }
    val cmp = when (sort) {
        ListSort.NAME -> byName
        ListSort.SIZE -> compareBy<RemoteEntry> { it.size ?: -1L }.thenBy { it.name.lowercase() }
        ListSort.DATE -> byName // el remoto no expone fecha: nombre (honesto, sin inventar)
    }
    val ordered = if (desc) cmp.reversed() else cmp
    // Carpetas primero siempre (también en descendente: se invierte dentro de cada grupo).
    return list.sortedWith(compareBy<RemoteEntry> { !it.isDir }.then(ordered))
}

fun sortLocalTracks(list: List<LocalTrackEntity>, sort: ListSort, desc: Boolean): List<LocalTrackEntity> {
    val cmp = when (sort) {
        ListSort.NAME -> compareBy<LocalTrackEntity> { it.name.lowercase() }.thenBy { it.remotePath.lowercase() }
        ListSort.SIZE -> compareBy<LocalTrackEntity> { it.size }.thenBy { it.name.lowercase() }
        ListSort.DATE -> compareBy<LocalTrackEntity> { it.addedAt }.thenBy { it.name.lowercase() }
    }
    return if (desc) list.sortedWith(cmp.reversed()) else list.sortedWith(cmp)
}

fun sortLocalFolders(folders: List<Pair<String, List<LocalTrackEntity>>>, sort: ListSort, desc: Boolean): List<Pair<String, List<LocalTrackEntity>>> {
    val cmp: Comparator<Pair<String, List<LocalTrackEntity>>> = when (sort) {
        ListSort.NAME -> compareBy<Pair<String, List<LocalTrackEntity>>> { it.first.substringAfterLast('/').lowercase() }
        ListSort.SIZE -> compareBy<Pair<String, List<LocalTrackEntity>>> { it.second.sumOf { t -> t.size } }.thenBy { it.first.substringAfterLast('/').lowercase() }
        ListSort.DATE -> compareBy<Pair<String, List<LocalTrackEntity>>> { it.second.maxOfOrNull { t -> t.addedAt } ?: 0L }.thenBy { it.first.substringAfterLast('/').lowercase() }
    }
    return if (desc) folders.sortedWith(cmp.reversed()) else folders.sortedWith(cmp)
}

/** Título para mostrar en el reproductor: sin extensión (.flac, .mp3…) para ahorrar ancho. */
fun displayTitle(name: String): String {
    val lower = name.lowercase()
    val exts = AUDIO_EXTS + PLAYLIST_EXTS
    val dot = name.lastIndexOf('.')
    if (dot <= 0 || dot == name.length - 1) return name
    val ext = lower.substring(dot + 1)
    return if (ext in exts) name.substring(0, dot) else name
}
