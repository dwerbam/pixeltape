package com.dwerbam.pixeltape.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dwerbam.pixeltape.data.PodcastChapter
import com.dwerbam.pixeltape.data.PodcastEpisodeEntity
import com.dwerbam.pixeltape.data.PodcastFeedEntity
import com.dwerbam.pixeltape.data.fmtSize
import com.dwerbam.pixeltape.data.fmtTime
import com.dwerbam.pixeltape.podcast.PodcastEffects
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun fmtPodcastDate(ms: Long): String {
    if (ms <= 0) return ""
    return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(ms))
}

private fun fmtDurationSec(sec: Double): String {
    if (sec <= 0) return ""
    val s = sec.toInt()
    val h = s / 3600; val m = (s % 3600) / 60; val ss = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, ss) else "%d:%02d".format(m, ss)
}

@Composable
fun PodcastsScreen(vm: AppViewModel) {
    val context = LocalContext.current
    var feedMenuOpen by remember { mutableStateOf(false) }
    var episodeMenuFor by remember { mutableStateOf<PodcastEpisodeEntity?>(null) }
    var episodeMenuExpanded by remember { mutableStateOf(false) }
    var coverBitmaps by remember { mutableStateOf<Map<String, androidx.compose.ui.graphics.ImageBitmap?>>(emptyMap()) }

    fun loadCover(key: String, url: String) {
        if (url.isBlank() || coverBitmaps.containsKey(key)) return
        vm.scopeLaunch {
            val bmp = runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    val client = okhttp3.OkHttpClient.Builder().build()
                    val req = okhttp3.Request.Builder().url(url).header("User-Agent", "PIXEL TAPE/1.1 podcast").build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) null else resp.body?.bytes()
                    }
                }
                if (bytes != null) decodeBitmap(bytes, 512) else null
            }.getOrNull()
            coverBitmaps = coverBitmaps + (key to bmp)
        }
    }

    val selectedFeed = vm.podcastFeeds.firstOrNull { it.id == vm.podcastSelectedFeedId }
        ?: vm.podcastFeeds.firstOrNull()
    val episodes = remember(vm.podcastEpisodesByFeed, vm.podcastSelectedFeedId, vm.podcastEpisodesFilter, selectedFeed?.id) {
        val fid = selectedFeed?.id.orEmpty()
        if (fid.isBlank()) emptyList() else vm.podcastEpisodesFor(fid)
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        state = vm.podcastsListState,
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(10.dp)
    ) {
        item(key = "podcasts:header") {
            Column(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth()) {
                if (vm.podcastFeeds.isEmpty() && !vm.podcastSearchOpen && !vm.podcastShowAddFeed) {
                    Text(vm.strings.s_podcastNoFeeds, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.padding(vertical = 8.dp))
                }
                // Selector de canal
                if (vm.podcastFeeds.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 6.dp)) {
                        for (feed in vm.podcastFeeds) {
                            val selected = feed.id == selectedFeed?.id
                            PixelButton(
                                feed.title.ifBlank { feed.feedUrl },
                                { vm.podcastSelectedFeedId = feed.id },
                                Modifier.padding(end = 6.dp),
                                color = if (selected) PixelYellow else PixelCyan,
                                fontSize = 11
                            )
                        }
                    }
                }
                if (selectedFeed != null) {
                    PixelFrame(Modifier.fillMaxWidth().padding(bottom = 8.dp), border = PixelCyan) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val art = selectedFeed.artworkUrl
                            if (art.isNotBlank()) {
                                LaunchedEffect(selectedFeed.id, art) { loadCover("feed:" + selectedFeed.id, art) }
                                val bmp = coverBitmaps["feed:" + selectedFeed.id]
                                if (bmp != null) {
                                    CoverImage(bmp, vm.strings.s_cover, Modifier.size(56.dp).border(2.dp, PixelCyan))
                                    Spacer(Modifier.width(10.dp))
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                Text(selectedFeed.title.ifBlank { selectedFeed.feedUrl }, color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (selectedFeed.author.isNotBlank()) Text(selectedFeed.author, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val eps = vm.podcastEpisodesByFeed[selectedFeed.id].orEmpty()
                                val newCount = eps.count { it.isNew }
                                Text(
                                    "${eps.size} ${vm.strings.s_podcastEpisodeCount}" + if (newCount > 0) " · $newCount ${vm.strings.s_podcastNew}" else "",
                                    color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp
                                )
                                if (selectedFeed.description.isNotBlank()) {
                                    Text(selectedFeed.description, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 9.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                                }
                            }
                            Box {
                                IconButton(onClick = { feedMenuOpen = true }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = vm.strings.s_moreActions, tint = PixelMuted)
                                }
                                DropdownMenu(expanded = feedMenuOpen, onDismissRequest = { feedMenuOpen = false }, modifier = Modifier.background(PixelPanel)) {
                                    DropdownMenuItem(
                                        text = { Text(vm.strings.s_podcastEffects, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                        onClick = { feedMenuOpen = false; vm.podcastEffectsFeed = selectedFeed }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(vm.strings.s_podcastRefresh, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                        onClick = { feedMenuOpen = false; vm.scopeLaunch { vm.refreshPodcastFeed(selectedFeed.id) } }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("🗑 " + vm.strings.s_podcastDeleteFeed, color = PixelMagenta, fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                        onClick = { feedMenuOpen = false; vm.deletePodcastFeed(selectedFeed.id) }
                                    )
                                }
                            }
                        }
                    }
                    // Filtros de episodios
                    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                        val labels = mapOf(
                            "ALL" to vm.strings.s_filterAll,
                            "NEW" to vm.strings.s_podcastNew,
                            "UNPLAYED" to ("— " + vm.strings.s_podcastPlayed),
                            "DOWNLOADED" to vm.strings.s_podcastDownloaded
                        )
                        for ((k, label) in labels) {
                            PixelButton(
                                label,
                                { vm.podcastEpisodesFilter = k },
                                Modifier.weight(1f).padding(end = 4.dp),
                                color = if (vm.podcastEpisodesFilter == k) PixelYellow else PixelCyan,
                                fontSize = 10
                            )
                        }
                    }
                }
                if (vm.podcastSearchOpen) {
                    Text(vm.strings.s_podcastSearchHint, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.padding(bottom = 6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = vm.podcastSearchQuery,
                            onValueChange = { vm.podcastSearchQuery = it },
                            placeholder = { Text(vm.strings.s_podcastSearch, fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).padding(end = 6.dp),
                            textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        )
                        PixelButton("🔎", { vm.searchPodcastsDirectory() }, Modifier.height(48.dp), color = PixelYellow)
                    }
                    if (vm.podcastSearchLoading) {
                        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(16.dp), color = PixelYellow, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(vm.strings.s_loading, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        if (vm.podcastSearchOpen && vm.podcastSearchResults.isNotEmpty()) {
            items(vm.podcastSearchResults, key = { "search:${it.feedUrl}" }) { r ->
                Column(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().padding(vertical = 3.dp)) {
                    PixelFrame(Modifier.fillMaxWidth(), border = PixelCyan) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (r.artworkUrl.isNotBlank()) {
                                LaunchedEffect(r.feedUrl) { loadCover("search:" + r.feedUrl, r.artworkUrl) }
                                val bmp = coverBitmaps["search:" + r.feedUrl]
                                if (bmp != null) {
                                    CoverImage(bmp, vm.strings.s_cover, Modifier.size(52.dp).border(2.dp, PixelCyan))
                                    Spacer(Modifier.width(10.dp))
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                Text(r.title, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull(r.author.ifBlank { null }, r.genre.ifBlank { null }, if (r.episodeCountApprox > 0) "${r.episodeCountApprox} ${vm.strings.s_podcastEpisodeCount}" else null, r.source.uppercase()).joinToString(" · "),
                                    color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Text(r.feedUrl, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            val subscribed = vm.isPodcastSubscribed(r.feedUrl)
                            PixelButton(
                                if (subscribed) "✓" else vm.strings.s_podcastSubscribe,
                                {
                                    if (!subscribed) vm.scopeLaunch { vm.subscribePodcastByUrl(r.feedUrl) }
                                },
                                Modifier.padding(start = 6.dp),
                                color = if (subscribed) PixelGreen else PixelYellow,
                                fontSize = 11
                            )
                        }
                    }
                }
            }
        }

        if (selectedFeed != null) {
            if (episodes.isEmpty()) {
                item(key = "podcasts:empty") {
                    Text(vm.strings.s_empty, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.padding(vertical = 8.dp))
                }
            } else {
                items(episodes, key = { "ep:${it.episodeKey}" }) { ep ->
                    PodcastEpisodeRow(vm, ep, selectedFeed, onMenu = {
                        episodeMenuFor = ep; episodeMenuExpanded = true
                    })
                }
            }
        }
        item(key = "podcasts:add") {
            Column(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().padding(top = 10.dp)) {
                PixelButton(vm.strings.s_podcastAddFeed, { vm.podcastShowAddFeed = true }, Modifier.fillMaxWidth(), color = PixelYellow)
                PixelButton(vm.strings.s_podcastSearch, { vm.podcastSearchOpen = true }, Modifier.fillMaxWidth().padding(top = 6.dp), color = PixelCyan)
            }
        }
    }

    if (vm.podcastShowAddFeed) {
        var urlText by remember { mutableStateOf(vm.podcastFeedUrlInput) }
        AlertDialog(
            onDismissRequest = { vm.podcastShowAddFeed = false },
            containerColor = PixelPanel,
            title = { Text(vm.strings.s_podcastAddFeed, color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 13.sp) },
            text = {
                Column {
                    Text(vm.strings.s_podcastFeedUrl, color = PixelCyan, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = urlText,
                        onValueChange = { urlText = it; vm.podcastFeedUrlInput = it },
                        placeholder = { Text("https://…/feed.xml", fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.podcastShowAddFeed = false
                    vm.scopeLaunch { vm.subscribePodcastByUrl(urlText) }
                }) { Text(vm.strings.s_podcastSubscribe, color = PixelYellow, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { vm.podcastShowAddFeed = false }) {
                    Text(vm.strings.s_cancelBtn, color = PixelMagenta, fontFamily = FontFamily.Monospace)
                }
            }
        )
    }

    vm.podcastEffectsFeed?.let { feed ->
        PodcastEffectsDialog(vm, feed) { vm.podcastEffectsFeed = null }
    }

    episodeMenuFor?.let { ep ->
        AlertDialog(
            onDismissRequest = { episodeMenuExpanded = false; episodeMenuFor = null },
            containerColor = PixelPanel,
            title = { Text(ep.title.ifBlank { ep.guid }, color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    PixelButton(vm.strings.s_playNow, {
                        episodeMenuExpanded = false; vm.playPodcastEpisode(ep); episodeMenuFor = null
                    }, Modifier.fillMaxWidth().padding(bottom = 6.dp))
                    PixelButton(vm.strings.s_save, {
                        episodeMenuExpanded = false
                        vm.scopeLaunch { vm.downloads.enqueuePodcastEpisode(ep) }
                        episodeMenuFor = null
                    }, Modifier.fillMaxWidth().padding(bottom = 6.dp), color = PixelCyan)
                    PixelButton(vm.strings.s_podcastMarkPlayed, {
                        episodeMenuExpanded = false; vm.markPodcastPlayed(ep); episodeMenuFor = null
                    }, Modifier.fillMaxWidth().padding(bottom = 6.dp), color = PixelCyan)
                    if (ep.downloaded) {
                        PixelButton(vm.strings.s_delete, {
                            episodeMenuExpanded = false
                            vm.scopeLaunch { vm.downloads.deletePodcastEpisodeFile(ep) }
                            episodeMenuFor = null
                        }, Modifier.fillMaxWidth(), color = PixelMagenta)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { episodeMenuExpanded = false; episodeMenuFor = null }) {
                    Text(vm.strings.s_close, color = PixelCyan, fontFamily = FontFamily.Monospace)
                }
            }
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PodcastEpisodeRow(vm: AppViewModel, ep: PodcastEpisodeEntity, feed: PodcastFeedEntity, onMenu: () -> Unit) {
    var menu by remember(ep.episodeKey) { mutableStateOf(false) }
    Column(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().padding(horizontal = 2.dp)) {
        Row(
            Modifier.fillMaxWidth()
                .combinedClickable(
                    onClick = { vm.playPodcastEpisode(ep) },
                    onLongClick = { menu = true }
                )
                .padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (ep.isNew) {
                        Box(Modifier.background(PixelMagenta).padding(horizontal = 4.dp, vertical = 2.dp)) {
                            Text(vm.strings.s_podcastNew, color = Color.Black, fontFamily = FontFamily.Monospace, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        ep.title.ifBlank { ep.guid },
                        color = if (ep.playedAtMs > 0) PixelMuted else Color(0xFFE8E6FF),
                        fontFamily = FontFamily.Monospace, fontSize = 12.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                val metaParts = mutableListOf<String>()
                if (ep.pubDateMs > 0) metaParts += fmtPodcastDate(ep.pubDateMs)
                val dur = fmtDurationSec(ep.durationSec)
                if (dur.isNotBlank()) metaParts += dur
                if (ep.enclosureLength > 0) metaParts += fmtSize(ep.enclosureLength)
                if (ep.downloaded) metaParts += "⬇ " + vm.strings.s_podcastDownloaded
                if (ep.playedAtMs > 0) metaParts += "✔ " + vm.strings.s_podcastPlayed
                else if (ep.playPositionMs > 0) metaParts += fmtTime(ep.playPositionMs / 1000.0)
                Text(metaParts.joinToString(" · "), color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (ep.description.isNotBlank()) {
                    Text(ep.description.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim(), color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 9.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                }
            }
            IconButton(onClick = {
                vm.scopeLaunch { vm.downloads.enqueuePodcastEpisode(ep) }
            }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.Add, contentDescription = vm.strings.s_save, tint = PixelCyan)
            }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Filled.MoreVert, contentDescription = vm.strings.s_moreActions, tint = PixelMuted)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(PixelPanel)) {
                    DropdownMenuItem(text = { Text(vm.strings.s_playNow, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                        onClick = { menu = false; vm.playPodcastEpisode(ep) })
                    DropdownMenuItem(text = { Text(vm.strings.s_addToPlayQueue, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                        onClick = {
                            menu = false
                            val entry = vm.podcastEntryForEpisode(ep)
                            if (entry != null) vm.addToPlayQueue(entry) else vm.setStatus(vm.strings.s_podcastNoAudio)
                        })
                    DropdownMenuItem(text = { Text(vm.strings.s_save, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                        onClick = { menu = false; vm.scopeLaunch { vm.downloads.enqueuePodcastEpisode(ep) } })
                    DropdownMenuItem(text = { Text(vm.strings.s_podcastMarkPlayed, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                        onClick = { menu = false; vm.markPodcastPlayed(ep) })
                    DropdownMenuItem(text = { Text(vm.strings.s_podcastEffects, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                        onClick = { menu = false; vm.podcastEffectsFeed = feed })
                    if (ep.downloaded) {
                        DropdownMenuItem(text = { Text("🗑 " + vm.strings.s_delete, color = PixelMagenta, fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                            onClick = { menu = false; vm.scopeLaunch { vm.downloads.deletePodcastEpisodeFile(ep) } })
                    }
                }
            }
        }
        HorizontalDivider(color = Color(0xFF2B1260))
    }
}

@Composable
fun PodcastEffectsDialog(vm: AppViewModel, feed: PodcastFeedEntity, onDismiss: () -> Unit) {
    val initial = remember(feed.id) { PodcastEffects.fromJson(feed.effectsJson) }
    var speed by remember(feed.id) { mutableFloatStateOf(initial.speed) }
    var trim by remember(feed.id) { mutableStateOf(initial.trimSilence) }
    var boost by remember(feed.id) { mutableFloatStateOf(initial.volumeBoostDb) }
    var skipIntroText by remember(feed.id) { mutableStateOf(initial.skipIntroSec.toString()) }
    var skipOutroText by remember(feed.id) { mutableStateOf(initial.skipOutroSec.toString()) }
    var autoDeletePlayed by remember(feed.id) { mutableStateOf(initial.autoDeletePlayed) }
    var autoDeleteDaysText by remember(feed.id) { mutableStateOf(initial.autoDeleteAfterDays.toString()) }
    var autoDownload by remember(feed.id) { mutableStateOf(initial.autoDownload) }
    var keepMaxText by remember(feed.id) { mutableStateOf(initial.keepMaxEpisodes.toString()) }
    var wifiOnly by remember(feed.id) { mutableStateOf(initial.wifiOnly) }
    var limitGbText by remember(feed.id) { mutableStateOf(if (initial.downloadLimitGb == 0.0) "0" else initial.downloadLimitGb.toString()) }

    fun save() {
        val effects = PodcastEffects(
            speed = speed.coerceIn(0.5f, 3f),
            trimSilence = trim,
            volumeBoostDb = boost.coerceIn(-12f, 6f),
            skipIntroSec = skipIntroText.toIntOrNull() ?: 0,
            skipOutroSec = skipOutroText.toIntOrNull() ?: 0,
            autoDeletePlayed = autoDeletePlayed,
            autoDeleteAfterDays = autoDeleteDaysText.toIntOrNull() ?: 0,
            autoDownload = autoDownload,
            keepMaxEpisodes = keepMaxText.toIntOrNull() ?: 0,
            wifiOnly = wifiOnly,
            downloadLimitGb = limitGbText.toDoubleOrNull() ?: 0.0
        )
        vm.savePodcastEffects(feed.id, effects)
        onDismiss()
    }

    @Composable
    fun ChoiceRow(label: String, options: List<Pair<Float, String>>, selected: Float, set: (Float) -> Unit) {
        Column(Modifier.padding(bottom = 6.dp)) {
            Text(label, color = PixelCyan, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                for ((v, l) in options) {
                    PixelButton(l, { set(v) }, Modifier.padding(end = 4.dp), color = if (kotlin.math.abs(selected - v) < 0.001f) PixelYellow else PixelCyan, fontSize = 11)
                }
            }
        }
    }

    @Composable
    fun NumberField(label: String, value: String, set: (String) -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
            Text(label, color = PixelCyan, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.weight(1f))
            OutlinedTextField(
                value = value, onValueChange = set, singleLine = true,
                modifier = Modifier.width(110.dp),
                textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PixelPanel,
        title = { Text(vm.strings.s_podcastEffects + ": " + feed.title.ifBlank { feed.feedUrl }, color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ChoiceRow(vm.strings.s_podcastSpeed, listOf(0.5f to "0.5x", 0.8f to "0.8x", 1f to "1x", 1.2f to "1.2x", 1.5f to "1.5x", 2f to "2x", 2.5f to "2.5x", 3f to "3x"), speed) { speed = it }
                Text(vm.strings.s_podcastTrim, color = PixelCyan, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                Row(Modifier.padding(bottom = 6.dp)) {
                    val trims = listOf("off" to vm.strings.s_podcastTrimOff, "soft" to vm.strings.s_podcastTrimSoft, "medium" to vm.strings.s_podcastTrimMedium, "aggressive" to vm.strings.s_podcastTrimAggressive)
                    for ((v, l) in trims) {
                        PixelButton(l, { trim = v }, Modifier.padding(end = 4.dp), color = if (trim == v) PixelYellow else PixelCyan, fontSize = 11)
                    }
                }
                ChoiceRow(vm.strings.s_podcastBoost, listOf(-6f to "-6dB", -3f to "-3dB", 0f to "0dB", 3f to "+3dB", 6f to "+6dB"), boost) { boost = it }
                NumberField(vm.strings.s_podcastSkipIntro, skipIntroText) { skipIntroText = it }
                NumberField(vm.strings.s_podcastSkipOutro, skipOutroText) { skipOutroText = it }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                    Text(vm.strings.s_podcastAutoDeletePlayed, color = PixelCyan, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Checkbox(checked = autoDeletePlayed, onCheckedChange = { autoDeletePlayed = it }, colors = CheckboxDefaults.colors(checkedColor = PixelYellow))
                }
                NumberField(vm.strings.s_podcastAutoDeleteDays, autoDeleteDaysText) { autoDeleteDaysText = it }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                    Text(vm.strings.s_podcastAutoDownload, color = PixelCyan, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Checkbox(checked = autoDownload, onCheckedChange = { autoDownload = it }, colors = CheckboxDefaults.colors(checkedColor = PixelYellow))
                }
                NumberField(vm.strings.s_podcastKeepMax, keepMaxText) { keepMaxText = it }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                    Text(vm.strings.s_podcastWifiOnly, color = PixelCyan, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Checkbox(checked = wifiOnly, onCheckedChange = { wifiOnly = it }, colors = CheckboxDefaults.colors(checkedColor = PixelYellow))
                }
                NumberField(vm.strings.s_podcastLimitGb, limitGbText) { limitGbText = it }
                Text(feed.feedUrl, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 9.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        },
        confirmButton = {
            TextButton(onClick = { save() }) { Text("OK", color = PixelYellow, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(vm.strings.s_cancelBtn, color = PixelMagenta, fontFamily = FontFamily.Monospace) }
        }
    )
}

@Composable
fun PodcastChaptersBlock(vm: AppViewModel, ps: com.dwerbam.pixeltape.player.PlaybackState) {
    val chapters = vm.podcastChapters
    if (chapters.isEmpty()) return
    val posSec = ps.positionMs / 1000.0
    val currentIdx = chapters.indexOfLast { posSec >= it.startSec }.coerceAtLeast(0)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(vm.strings.s_podcastChapters, color = PixelCyan, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        chapters.forEachIndexed { idx, ch ->
            val isCurrent = idx == currentIdx
            Row(
                Modifier.fillMaxWidth()
                    .background(if (isCurrent) Color(0xFF2B1260) else Color.Transparent)
                    .clickable { vm.seekToChapter(ch.startSec) }
                    .padding(vertical = 4.dp, horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(fmtTime(ch.startSec), color = if (isCurrent) PixelYellow else PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.width(64.dp))
                Text(ch.title.ifBlank { "${idx + 1}" }, color = if (isCurrent) PixelYellow else Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (isCurrent) Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = PixelYellow, modifier = Modifier.size(16.dp))
            }
        }
    }
}
