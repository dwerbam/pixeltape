package com.dwerbam.pixeltape.download

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.dwerbam.pixeltape.data.*
import com.dwerbam.pixeltape.net.WebDavClient
import com.dwerbam.pixeltape.sftp.SftpClient
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** Cola persistente en Room, un item a la vez, siempre a disco (Range/skip). Al terminar copia a SAF o indexa el temporal como caché. */
class DownloadManager(
    private val context: Context,
    private val config: ConfigStore,
    private val webdav: WebDavClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val podcastHttp = com.dwerbam.pixeltape.podcast.PodcastHttpClient()

    fun tmpFileFor(item: DlItemEntity): File {
        val dir = File(context.cacheDir, "pixeltape-dl").apply { mkdirs() }
        val safe = (item.jobId + "-" + (item.name.ifBlank { "track" })).replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(dir, safe)
    }

    suspend fun enqueueEntries(entries: List<RemoteEntry>, kind: String, label: String, groupPath: String? = null): DlJobEntity? {
        val fresh = dedupeEntries(entries)
        if (fresh.isEmpty()) return null
        val now = System.currentTimeMillis()
        val job = DlJobEntity(
            id = "job" + UUID.randomUUID().toString().take(10),
            kind = kind, label = label, groupPath = groupPath,
            status = "queued", createdAt = now, updatedAt = now
        )
        config.dao.upsertJob(job)
        fresh.forEachIndexed { idx, e ->
            val src = config.sourceById(e.sourceId) ?: config.activeSource()
            val localId = if (e.sourceId.startsWith("podcast:")) localIdForPodcast(e.sourceId, e.remotePath) else localIdFor(src, e.remotePath)
            config.dao.upsertItem(DlItemEntity(
                id = job.id + "|" + localId,
                jobId = job.id, seq = idx, localId = localId,
                name = e.name, remotePath = e.remotePath, fullPath = e.fullPath,
                ext = e.ext, size = e.size,
                sourceId = e.sourceId, sourceName = e.sourceName,
                status = "queued", received = 0, retries = 0,
                createdAt = now, updatedAt = now
            ))
        }
        pump()
        return job
    }

    suspend fun enqueueEntry(e: RemoteEntry): DlJobEntity? {
        if (isAlreadyPendingOrLocal(e)) return null
        return enqueueEntries(listOf(e), if (e.isPlaylist()) "playlist" else "track", e.name, e.remotePath)
    }

    /** Descarga directa por URL (podcasts): crea entrada de podcast sintética y la encola. */
    suspend fun enqueuePodcastEpisode(episode: com.dwerbam.pixeltape.data.PodcastEpisodeEntity): DlJobEntity? {
        val feed = config.dao.getPodcastFeed(episode.feedId)
        val entry = podcastEntryFor(episode, feed)
        android.util.Log.i("PixelTapeDl", "enqueuePodcastEpisode feed=${episode.feedId} entry=${entry?.remotePath} feedFound=${feed != null}")
        if (entry == null) return null
        if (isAlreadyPendingOrLocal(entry)) {
            android.util.Log.i("PixelTapeDl", "enqueuePodcastEpisode ya pendiente/local ${entry.remotePath}")
            return null
        }
        return enqueueEntries(listOf(entry), "track", episode.title.ifBlank { entry.name }, entry.remotePath)
    }

    fun podcastEntryFor(episode: com.dwerbam.pixeltape.data.PodcastEpisodeEntity, feed: com.dwerbam.pixeltape.data.PodcastFeedEntity?): RemoteEntry? {
        val url = episode.enclosureUrl.trim()
        if (url.isBlank()) return null
        val name = sanitizePodcastName(episode.title.ifBlank { url.substringAfterLast('/').substringBefore('?') })
        val ext = extOf(url.substringBefore('?')).ifBlank { extOf(episode.enclosureType) }.ifBlank { "mp3" }
        val remotePath = "/Podcasts/" + sanitizePodcastName(feed?.title?.ifBlank { "Podcast" } ?: "Podcast") + "/" + ensureExt(name, ext)
        return RemoteEntry(
            name = ensureExt(name, ext),
            remotePath = remotePath,
            fullPath = url,
            isDir = false,
            size = episode.enclosureLength.takeIf { it > 0 },
            ext = ext,
            sourceId = if (episode.feedId.startsWith("podcast:")) episode.feedId else "podcast:" + episode.feedId,
            sourceName = feed?.title.orEmpty()
        )
    }

    private fun ensureExt(name: String, ext: String): String {
        val e = ext.lowercase().trimStart('.')
        if (e.isBlank()) return name
        return if (name.lowercase().endsWith(".$e")) name else "$name.$e"
    }

    private fun sanitizePodcastName(s: String): String =
        s.replace(Regex("[/\\\\:*?\"<>|]"), "_").replace(Regex("\\s+"), " ").trim().ifBlank { "episode" }.take(120)

    suspend fun enqueueFolder(folder: RemoteEntry, lister: suspend (Source, String) -> List<RemoteEntry>): Boolean {
        val src = config.sourceById(folder.sourceId)
            ?: config.configuredSources().firstOrNull { it.id == folder.sourceId }
            ?: config.activeSource()
            ?: throw IllegalStateException("Sin fuente para descargar.")
        logFolderDiag(folder, src)
        val files = collectAudio(folder.remotePath, src) { p -> lister(src, p) }
        if (files.isEmpty()) throw IllegalStateException("La carpeta no contiene audio.")
        return enqueueEntries(files, "folder", folder.name.ifBlank { folder.remotePath }, folder.remotePath) != null
    }

    private fun logFolderDiag(folder: RemoteEntry, src: Source) {
        android.util.Log.i(
            "PixelTapeDl",
            "enqueueFolder src=${src.label()} id=${src.id} folder.sourceId=${folder.sourceId} " +
                "remotePath=${folder.remotePath} fullPath=${folder.fullPath}"
        )
    }

    private fun localIdFor(src: Source?, remotePath: String): String {
        val base = src?.id ?: (src?.let { sourceKeyFor(it) } ?: "")
        return "$base|$remotePath"
    }
    private fun localIdForPodcast(sourceId: String, remotePath: String): String = "$sourceId|$remotePath"
    private fun sourceKeyFor(src: Source) = if (src.protocol == Protocol.SFTP) src.bridgeUrl else src.url

    /** localIds activos (en cola/pausado) y ya guardados; usados para deduplicar. */
    private suspend fun activeAndLocalIds(): Pair<Set<String>, Set<String>> {
        val liveJobIds = config.dao.getJobsOnce()
            .filter { it.status == "queued" || it.status == "running" || it.status == "paused" }
            .map { it.id }.toSet()
        val active = mutableSetOf<String>()
        for (jobId in liveJobIds) {
            for (item in config.dao.getItemsForJob(jobId)) {
                if (item.status == "queued" || item.status == "running") active.add(item.localId)
            }
        }
        val local = config.dao.getTracksOnce().map { it.id }.toSet()
        return active to local
    }

    private fun pendingOrLocalId(e: RemoteEntry, active: Set<String>, local: Set<String>): String? {
        val podcast = e.sourceId.startsWith("podcast:")
        val src = config.sourceById(e.sourceId) ?: config.activeSource()
        val current = if (podcast) localIdForPodcast(e.sourceId, e.remotePath) else localIdFor(src, e.remotePath)
        if (current in local || current in active) return current
        // Legacy solo para fuentes reales (no podcast): evita falsos positivos por URL de la fuente activa.
        if (!podcast) {
            val legacy = ((src?.let { sourceKeyFor(it) } ?: "") + "|" + e.remotePath)
            if (legacy in local || legacy in active) return legacy
        }
        return null
    }

    private suspend fun dedupeEntries(entries: List<RemoteEntry>): List<RemoteEntry> {
        val (active, local) = activeAndLocalIds()
        val seen = mutableSetOf<String>()
        return entries.filter { e ->
            val src = config.sourceById(e.sourceId) ?: config.activeSource()
            val id = if (e.sourceId.startsWith("podcast:")) localIdForPodcast(e.sourceId, e.remotePath) else localIdFor(src, e.remotePath)
            if (pendingOrLocalId(e, active, local) != null) return@filter false
            seen.add(id)
        }
    }

    private suspend fun isAlreadyPendingOrLocal(e: RemoteEntry): Boolean {
        val (active, local) = activeAndLocalIds()
        return pendingOrLocalId(e, active, local) != null
    }

    suspend fun collectAudio(
        rootPath: String,
        src: Source,
        lister: suspend (String) -> List<RemoteEntry>
    ): List<RemoteEntry> {
        val files = mutableListOf<RemoteEntry>()
        val stack = ArrayDeque<String>().apply { add(rootPath) }
        val seenDirs = mutableSetOf<String>()
        var guard = 0
        while (stack.isNotEmpty() && guard < 500) {
            guard++
            val dir = stack.removeLast()
            if (!seenDirs.add(dir)) continue
            val entries = runCatching { lister(dir) }
                .onFailure { e -> android.util.Log.w("PixelTapeDl", "listAll(${src.label()}) falló en $dir", e) }
                .getOrDefault(emptyList())
            android.util.Log.i("PixelTapeDl", "listAll(${src.label()}) $dir -> ${entries.size} entradas")
            for (e in entries) {
                if (e.isDir) stack.add(e.remotePath)
                else if (e.isPlayable()) files.add(e.copy(sourceId = src.id, sourceName = src.label()))
            }
        }
        return files.sortedBy { it.remotePath.lowercase() }
    }

    @Volatile private var pumping = false

    fun pump() {
        if (pumping) return
        pumping = true
        _busy.value = true
        scope.launch {
            try {
                while (true) {
                    val jobs = config.dao.getJobsOnce()
                        .filter { it.status == "queued" || it.status == "running" }
                        .sortedBy { it.createdAt }
                    if (jobs.isEmpty()) break
                    val job = jobs.first()
                    val cont = runJob(job)
                    if (!cont) break
                }
            } finally {
                pumping = false
                _busy.value = false
            }
        }
    }

    private suspend fun runJob(jobIn: DlJobEntity): Boolean {
        var job = jobIn
        job = job.copy(status = "running", updatedAt = System.currentTimeMillis())
        config.dao.upsertJob(job)
        while (true) {
            val cur = config.dao.getJobsOnce().firstOrNull { it.id == job.id } ?: break
            if (cur.status != "running") return cur.status != "paused" && cur.status != "cancelled"
            val items = config.dao.getItemsForJob(job.id)
            val next = items.firstOrNull { it.status == "queued" || it.status == "running" || it.status == "error" }
            if (next == null) break
            val res = runItem(job, next)
            if (res == "paused" || res == "cancelled") return false
            if (res == "offline") return false
        }
        val items = config.dao.getItemsForJob(job.id)
        val failed = items.count { it.status == "error" }
        val remaining = items.count { it.status == "queued" || it.status == "running" }
        val cur = config.dao.getJobsOnce().firstOrNull { it.id == job.id }
        if (cur != null && cur.status == "running" && remaining == 0) {
            val doneJob = cur.copy(
                status = if (failed > 0) "error" else "done",
                error = if (failed > 0) "$failed ficheros con error. Toca SEGUIR para reintentar." else null,
                updatedAt = System.currentTimeMillis()
            )
            config.dao.upsertJob(doneJob)
            if (doneJob.kind == "playlist" && failed == 0) expandPlaylist(doneJob)
        }
        return true
    }

    private suspend fun expandPlaylist(job: DlJobEntity) {
        runCatching {
            val items = config.dao.getItemsForJob(job.id)
            val pl = items.firstOrNull { it.status == "done" && it.ext.lowercase() in PLAYLIST_EXTS } ?: return
            val track = config.dao.getTracksOnce().firstOrNull { it.id == pl.localId } ?: return
            val file = resolveTrackFile(track) ?: return
            val text = withContext(Dispatchers.IO) { file.readText() }
            val src = config.sourceById(pl.sourceId) ?: config.activeSource() ?: return
            val synth = RemoteEntry(pl.name, pl.remotePath, pl.fullPath, false, pl.size, pl.ext, pl.sourceId, pl.sourceName)
            val allTracks = config.dao.getTracksOnce()
            val tracks = resolvePlaylist(synth, text,
                byRemotePath = { null },
                localByRemotePath = { rp ->
                    allTracks.firstOrNull { it.remotePath == rp }?.let { t ->
                        RemoteEntry(t.name, t.remotePath, t.remotePath, false, t.size, t.ext, t.sourceId, t.sourceName)
                    }
                },
                buildSynthetic = { rp, _ ->
                    RemoteEntry(rp.substringAfterLast('/'), rp, rp, false, null, extOf(rp), pl.sourceId, pl.sourceName)
                }
            ).filter { it.isAudio() && !it.remotePath.startsWith("http") }
            val fresh = dedupeEntries(tracks)
            if (fresh.isNotEmpty()) enqueueEntries(fresh, "track", "Lista de ${pl.name}", job.groupPath)
        }
    }

    suspend fun pauseJob(jobId: String) {
        val job = config.dao.getJobsOnce().firstOrNull { it.id == jobId } ?: return
        config.dao.upsertJob(job.copy(status = "paused", updatedAt = System.currentTimeMillis()))
        val items = config.dao.getItemsForJob(jobId)
        for (it in items) if (it.status == "running") {
            config.dao.upsertItem(it.copy(status = "queued", updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun resumeJob(jobId: String) {
        val job = config.dao.getJobsOnce().firstOrNull { it.id == jobId } ?: return
        for (it in config.dao.getItemsForJob(jobId)) {
            if (it.status == "error") config.dao.upsertItem(it.copy(status = "queued", retries = 0, error = null))
        }
        config.dao.upsertJob(job.copy(status = "queued", error = null, updatedAt = System.currentTimeMillis()))
        pump()
    }

    suspend fun cancelJob(jobId: String) {
        config.dao.upsertJob(DlJobEntity(
            id = jobId, kind = "", label = "", status = "cancelled",
            createdAt = 0, updatedAt = System.currentTimeMillis()
        ))
        config.dao.deleteItemsOf(jobId)
        config.dao.deleteJob(jobId)
    }

    suspend fun dismissJob(jobId: String) {
        config.dao.deleteItemsOf(jobId)
        config.dao.deleteJob(jobId)
    }

    suspend fun resumeInterruptedOnBoot() {
        for (job in config.dao.getJobsOnce().filter { it.status == "running" }) {
            config.dao.upsertJob(job.copy(status = "queued", updatedAt = System.currentTimeMillis()))
        }
        for (job in config.dao.getJobsOnce()) {
            for (it in config.dao.getItemsForJob(job.id)) {
                if (it.status == "running") config.dao.upsertItem(it.copy(status = "queued", updatedAt = System.currentTimeMillis()))
            }
        }
        pump()
    }

    fun resolveTrackFile(track: LocalTrackEntity): File? {
        return when (track.storage) {
            "fs" -> resolveSafFile(track)
            "cache" -> File(track.cachePath).takeIf { it.exists() }
            else -> null
        }
    }

    private fun resolveSafFile(track: LocalTrackEntity): File? {
        // SAF: la reproducción lee vía DocumentFile.
        return null
    }

    private suspend fun runItem(job: DlJobEntity, itemIn: DlItemEntity): String {
        var item = itemIn
        item = item.copy(status = "running", updatedAt = System.currentTimeMillis())
        config.dao.upsertItem(item)
        val isPodcast = item.sourceId.startsWith("podcast:")
        val src = if (isPodcast) null else config.sourceById(item.sourceId) ?: config.activeSource()
        if (!isPodcast && src == null) {
            config.dao.upsertItem(item.copy(status = "error", error = "Sin fuente configurada."))
            return "error"
        }
        val exists = config.dao.getTracksOnce().any { it.id == item.localId }
        if (exists && item.received == 0L) {
            config.dao.upsertItem(item.copy(status = "done", received = item.size ?: item.received, updatedAt = System.currentTimeMillis()))
            if (isPodcast) markPodcastDownloaded(item, item.size ?: 0L)
            return "done"
        }
        val target = tmpFileFor(item)
        var attempt = item.retries
        while (attempt < 5) {
            try {
                val startByte = if (target.exists()) target.length() else 0L
                val entry = RemoteEntry(item.name, item.remotePath, item.fullPath, false, item.size, item.ext, item.sourceId, item.sourceName)
                if (isPodcast) {
                    downloadHttpRange(item.fullPath.ifBlank { item.remotePath }, target, startByte) { got, _ ->
                        item = item.copy(received = got)
                    }
                } else when (src!!.protocol) {
                    Protocol.WEBDAV -> {
                        webdav.downloadToFile(src, entry.fullPath.ifBlank { entry.remotePath }, target, startByte) { got, _ ->
                            item = item.copy(received = got)
                        }
                    }
                    Protocol.SFTP -> {
                        SftpClient(src).downloadToFile(entry.remotePath, target, startByte)
                    }
                }
                // Completado: guardar en SAF o caché.
                storeCompleted(src, item, target)
                config.dao.upsertItem(item.copy(status = "done", received = target.length(), size = target.length(), dlFilePath = target.absolutePath, error = null, updatedAt = System.currentTimeMillis()))
                if (isPodcast) markPodcastDownloaded(item, target.length())
                return "done"
            } catch (e: Exception) {
                val curJob = config.dao.getJobsOnce().firstOrNull { it.id == job.id }
                if (curJob?.status == "paused") {
                    config.dao.upsertItem(item.copy(status = "queued", received = if (target.exists()) target.length() else item.received, dlFilePath = target.absolutePath, updatedAt = System.currentTimeMillis()))
                    return "paused"
                }
                if (curJob == null || curJob.status == "cancelled") return "cancelled"
                if (!isOnline()) {
                    config.dao.upsertItem(item.copy(status = "queued", error = "Sin conexión. Se reanudará al volver la red.", received = if (target.exists()) target.length() else item.received, dlFilePath = target.absolutePath))
                    return "offline"
                }
                if (isQuota(e)) {
                    config.dao.upsertItem(item.copy(status = "error", error = "Sin espacio en el dispositivo."))
                    return "error"
                }
                attempt++
                val msg = (e.message ?: e.javaClass.simpleName) + " (reintento $attempt/5)"
                config.dao.upsertItem(item.copy(status = "queued", retries = attempt, error = msg, received = if (target.exists()) target.length() else item.received, dlFilePath = target.absolutePath, updatedAt = System.currentTimeMillis()))
                if (attempt >= 5) {
                    config.dao.upsertItem(item.copy(status = "error", retries = attempt, error = e.message ?: "Fallo de descarga"))
                    return "error"
                }
                delay(minOf(15000L, 1500L * (1 shl (attempt - 1))))
                item = config.dao.getItemsForJob(job.id).firstOrNull { it.id == item.id } ?: item
            }
        }
        return "error"
    }

    private fun isOnline(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (e: Exception) { true }
    }
    private fun isQuota(e: Throwable): Boolean {
        val s = (e.javaClass.simpleName + " " + (e.message ?: "")).lowercase()
        return s.contains("quota") || s.contains("nospc") || s.contains("no space") || s.contains("insufficient")
    }

    private suspend fun storeCompleted(src: Source?, item: DlItemEntity, tmp: File) {
        val size = tmp.length()
        val treeUriStr = config.folderTreeUri
        if (treeUriStr.isNotBlank()) {
            val ok = copyToSaf(Uri.parse(treeUriStr), item.remotePath, tmp)
            if (ok) {
                config.dao.upsertTrack(LocalTrackEntity(
                    id = item.localId, name = item.name, remotePath = item.remotePath,
                    server = src?.let { sourceKeyFor(it) } ?: item.sourceId, sourceId = src?.id ?: item.sourceId, sourceName = src?.label() ?: item.sourceName,
                    ext = item.ext, size = size, storage = "fs", treeUri = treeUriStr,
                    addedAt = System.currentTimeMillis()
                ))
                runCatching { tmp.delete() }
                return
            }
        }
        config.dao.upsertTrack(LocalTrackEntity(
            id = item.localId, name = item.name, remotePath = item.remotePath,
            server = src?.let { sourceKeyFor(it) } ?: item.sourceId, sourceId = src?.id ?: item.sourceId, sourceName = src?.label() ?: item.sourceName,
            ext = item.ext, size = size, storage = "cache", cachePath = tmp.absolutePath,
            addedAt = System.currentTimeMillis()
        ))
    }

    private suspend fun downloadHttpRange(url: String, target: File, startByte: Long, onProgress: (Long, Long) -> Unit) {
        val client = okhttp3.OkHttpClient.Builder()
            .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
        val reqBuilder = okhttp3.Request.Builder().url(url).header("User-Agent", "PIXEL TAPE/1.1 podcast")
        if (startByte > 0) reqBuilder.header("Range", "bytes=$startByte-")
        client.newCall(reqBuilder.build()).execute().use { resp ->
            val ok = resp.isSuccessful || resp.code == 206
            if (!ok) throw IllegalStateException("HTTP ${resp.code}")
            val partial = resp.code == 206 && startByte > 0
            val body = resp.body ?: throw IllegalStateException("Respuesta vacía")
            val totalNow = if (partial) startByte + (resp.header("Content-Range")?.substringAfter('/')?.toLongOrNull() ?: (startByte + body.contentLength().coerceAtLeast(0L))) else body.contentLength().takeIf { it >= 0 } ?: -1L
            val out = java.io.FileOutputStream(target, partial)
            body.byteStream().use { input ->
                val buf = ByteArray(64 * 1024)
                var got = if (partial) startByte else 0L
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    got += n
                    onProgress(got, totalNow)
                }
                out.flush()
            }
        }
    }

    private suspend fun markPodcastDownloaded(item: DlItemEntity, size: Long) {
        runCatching {
            val feedId = item.sourceId.removePrefix("podcast:")
            val episodes = config.dao.getPodcastEpisodesOf(feedId)
            val ep = episodes.firstOrNull { it.localId == item.localId }
                ?: episodes.firstOrNull { normalizePodcastRemote(it, feedId) == item.remotePath }
                ?: return
            config.dao.upsertPodcastEpisode(ep.copy(downloaded = true, localId = item.localId))
            // Reciclado tras descarga (límite por canal).
            recyclePodcastFeed(feedId)
        }
    }

    private suspend fun normalizePodcastRemote(ep: com.dwerbam.pixeltape.data.PodcastEpisodeEntity, feedId: String): String {
        val feed = runCatching { config.dao.getPodcastFeed(feedId) }.getOrNull()
        val feedTitle = sanitizePodcastName(feed?.title?.ifBlank { "Podcast" } ?: "Podcast")
        val name = sanitizePodcastName(ep.title.ifBlank { ep.enclosureUrl.substringAfterLast('/').substringBefore('?') })
        val ext = extOf(ep.enclosureUrl.substringBefore('?')).ifBlank { "mp3" }.lowercase()
        val fileName = if (name.lowercase().endsWith(".$ext")) name else "$name.$ext"
        return "/Podcasts/$feedTitle/$fileName"
    }

    /** Reciclado automático por canal: mantiene como máximo N episodios y borra los más antiguos si excede la cuota. */
    suspend fun recyclePodcastFeed(feedId: String) {
        runCatching {
            val feed = config.dao.getPodcastFeed(feedId) ?: return
            val effects = com.dwerbam.pixeltape.podcast.PodcastEffects.fromJson(feed.effectsJson)
            val episodes = config.dao.getPodcastEpisodesOf(feedId)
            val downloaded = episodes.filter { it.downloaded && it.localId.isNotBlank() }
                .sortedByDescending { it.pubDateMs }
            var toDelete = mutableListOf<com.dwerbam.pixeltape.data.PodcastEpisodeEntity>()
            if (effects.keepMaxEpisodes > 0 && downloaded.size > effects.keepMaxEpisodes) {
                toDelete += downloaded.drop(effects.keepMaxEpisodes)
            }
            if (effects.downloadLimitGb > 0.0) {
                val limitBytes = (effects.downloadLimitGb * 1024 * 1024 * 1024).toLong()
                val kept = downloaded.filter { it !in toDelete }
                var total = kept.sumOf { config.dao.getTracksOnce().firstOrNull { t -> t.id == it.localId }?.size ?: it.enclosureLength }
                if (total > limitBytes) {
                    val oldestFirst = kept.sortedBy { it.pubDateMs }
                    for (ep in oldestFirst) {
                        if (total <= limitBytes) break
                        toDelete += ep
                        total -= (config.dao.getTracksOnce().firstOrNull { t -> t.id == ep.localId }?.size ?: ep.enclosureLength)
                    }
                }
            }
            for (ep in toDelete) {
                deletePodcastEpisodeFile(ep)
            }
        }
    }

    suspend fun deletePodcastEpisodeFile(ep: com.dwerbam.pixeltape.data.PodcastEpisodeEntity) {
        runCatching {
            val localId = ep.localId
            if (localId.isNotBlank()) {
                val track = config.dao.getTracksOnce().firstOrNull { it.id == localId }
                if (track != null) {
                    config.dao.deleteTrack(track.id)
                    if (track.storage == "cache") runCatching { File(track.cachePath).delete() }
                    if (track.storage == "fs" && track.treeUri.isNotBlank()) {
                        runCatching {
                            val root = DocumentFile.fromTreeUri(context, Uri.parse(track.treeUri))
                            var dir: DocumentFile? = root
                            val segs = track.remotePath.split("/").filter { it.isNotEmpty() }
                            for (seg in segs.dropLast(1)) dir = dir?.findFile(seg)
                            dir?.findFile(segs.lastOrNull().orEmpty())?.delete()
                        }
                    }
                }
            }
            config.dao.upsertPodcastEpisode(ep.copy(downloaded = false, localId = ""))
        }
    }

    /** Borra episodios ya escuchados según ajuste del canal (se llama al terminar un episodio). */
    suspend fun applyAutoDeletePlayed(episodeKey: String) {
        runCatching {
            val ep = config.dao.getPodcastEpisode(episodeKey) ?: return
            val feed = config.dao.getPodcastFeed(ep.feedId) ?: return
            val effects = com.dwerbam.pixeltape.podcast.PodcastEffects.fromJson(feed.effectsJson)
            val now = System.currentTimeMillis()
            if (effects.autoDeletePlayed && ep.playedAtMs > 0) deletePodcastEpisodeFile(ep)
            if (effects.autoDeleteAfterDays > 0 && ep.playedAtMs > 0) {
                val ageDays = (now - ep.playedAtMs) / (24L * 60 * 60 * 1000L)
                if (ageDays >= effects.autoDeleteAfterDays) deletePodcastEpisodeFile(ep)
            }
        }
    }

    private fun copyToSaf(treeUri: Uri, remotePath: String, srcFile: File): Boolean {
        return try {
            val root = DocumentFile.fromTreeUri(context, treeUri) ?: return false
            val segs = remotePath.split("/").filter { it.isNotEmpty() }.map { sanitizeSeg(it) }
            if (segs.isEmpty()) return false
            var dir = root
            for (seg in segs.dropLast(1)) {
                dir = dir.findFile(seg)?.takeIf { it.isDirectory } ?: dir.createDirectory(seg) ?: return false
            }
            val name = segs.last()
            val existing = dir.findFile(name)
            val target = existing ?: dir.createFile("application/octet-stream", name) ?: return false
            context.contentResolver.openOutputStream(target.uri, "wt")?.use { out ->
                srcFile.inputStream().use { inp ->
                    val buf = ByteArray(64 * 1024)
                    while (true) { val n = inp.read(buf); if (n <= 0) break; out.write(buf, 0, n) }
                    out.flush()
                }
            } ?: return false
            true
        } catch (e: Exception) { false }
    }

    private fun sanitizeSeg(s: String): String = s.replace(Regex("[/\\\\:*?\"<>|]"), "_").ifBlank { "_" }
}

