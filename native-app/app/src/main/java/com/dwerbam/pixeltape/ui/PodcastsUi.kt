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
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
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

/** Combobox a todo ancho: etiqueta arriba, desplegable con la opción actual. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> PixelComboBox(
    label: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier.padding(bottom = 8.dp)) {
        Text(label, color = PixelCyan, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth()
                    .background(PixelPanel)
                    .border(2.dp, PixelCyan)
                    .clickable { expanded = true }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(labelOf(selected), color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = PixelYellow)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(PixelPanel).fillMaxWidth(0.92f)
            ) {
                for (opt in options) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                (if (opt == selected) "✓ " else "") + labelOf(opt),
                                color = if (opt == selected) PixelYellow else Color(0xFFE8E6FF),
                                fontFamily = FontFamily.Monospace, fontSize = 13.sp
                            )
                        },
                        onClick = { onSelect(opt); expanded = false }
                    )
                }
            }
        }
    }
}

@Composable
fun PodcastsScreen(vm: AppViewModel) {
    // Portadas cacheadas en el ViewModel: no se re-descargan al cambiar de pestaña.
    var deleteConfirmFor by remember { mutableStateOf<PodcastFeedEntity?>(null) }

    fun loadCover(key: String, url: String) {
        if (url.isBlank() || vm.podcastCoverCache.containsKey(key)) return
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
            vm.podcastCoverCache = vm.podcastCoverCache + (key to bmp)
        }
    }

    val channelOpen = vm.podcastSelectedFeedId.isNotBlank() && vm.podcastFeeds.isNotEmpty()
    val selectedFeed = vm.podcastFeeds.firstOrNull { it.id == vm.podcastSelectedFeedId }
    val feedById = remember(vm.podcastFeeds) { vm.podcastFeeds.associateBy { it.id } }
    val mixedNewUnplayed = remember(vm.podcastEpisodesByFeed, vm.podcastSelectedFeedId) {
        vm.podcastEpisodesByFeed.values.flatten()
            // Todos los marcados NEW: si un canal dice "2 NEW", esos 2 salen aquí.
            // (Exigir playedAtMs==0 escondía episodios marcados NEW tras
            //  "Mark all played" + "Mark latest 3 as new".)
            .filter { it.isNew }
            .sortedByDescending { it.pubDateMs }
            .distinctBy { it.episodeKey }
    }

    if (channelOpen && selectedFeed != null) {
        PodcastChannelScreen(vm, selectedFeed, vm.podcastCoverCache, { k, u -> loadCover(k, u) }) {
            deleteConfirmFor = selectedFeed
        }
    } else if (vm.podcastSearchOpen) {
        // Pantalla separada de búsqueda: solo campo + resultados. Al cerrarla vuelves a tus canales.
        LazyColumn(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(10.dp)
        ) {
            item(key = "podcasts:search-screen") {
                Column(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth()) {
                    PixelButton(
                        vm.strings.s_podcastBackToChannels,
                        {
                            vm.podcastSearchOpen = false
                            vm.podcastSearchQuery = ""
                            vm.podcastSearchResults = emptyList()
                        },
                        Modifier.padding(bottom = 8.dp),
                        color = PixelCyan,
                        fontSize = 11
                    )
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
                    if (vm.podcastSearchResults.isNotEmpty()) {
                        Text(
                            vm.strings.s_podcastSearchResults + " · " + vm.podcastSearchResults.size,
                            color = PixelYellow, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
                        )
                    }
                }
            }
            if (vm.podcastSearchResults.isEmpty() && !vm.podcastSearchLoading) {
                item(key = "podcasts:search-empty-screen") {
                    Text(vm.strings.s_noResults, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.padding(vertical = 8.dp))
                }
            }
            items(vm.podcastSearchResults, key = { "searchscreen:${it.feedUrl}" }) { r ->
                Column(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().padding(vertical = 3.dp)) {
                    PixelFrame(Modifier.fillMaxWidth(), border = PixelCyan) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (r.artworkUrl.isNotBlank()) {
                                LaunchedEffect(r.feedUrl) { loadCover("search:" + r.feedUrl, r.artworkUrl) }
                                val bmp = vm.podcastCoverCache["search:" + r.feedUrl]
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
                                { if (!subscribed) vm.scopeLaunch { vm.subscribePodcastByUrl(r.feedUrl) } },
                                Modifier.padding(start = 6.dp),
                                color = if (subscribed) PixelGreen else PixelYellow,
                                fontSize = 11
                            )
                        }
                    }
                }
            }
            item(key = "podcasts:search-addurl") {
                PixelButton(vm.strings.s_podcastAddFeed, { vm.podcastShowAddFeed = true }, Modifier.fillMaxWidth().padding(top = 10.dp), color = PixelYellow)
            }
        }
    } else {
        // Lista de canales
        LazyColumn(
            Modifier.fillMaxSize(),
            state = vm.podcastsListState,
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(10.dp)
        ) {
            item(key = "podcasts:channels-header") {
                Column(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth()) {
                    if (vm.podcastFeeds.isEmpty()) {
                        Text(vm.strings.s_podcastNoFeeds, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.padding(vertical = 8.dp))
                    }
                    if (vm.podcastFeeds.isNotEmpty()) {
                        Text(vm.strings.s_podcastTapChannel, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.padding(bottom = 6.dp))
                        Text(vm.strings.s_podcastMyChannels, color = PixelYellow, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
                    }
                }
            }
            items(vm.podcastFeeds, key = { "feed:${it.id}" }) { feed ->
                var feedMenu by remember(feed.id) { mutableStateOf(false) }
                Column(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().padding(vertical = 3.dp)) {
                    PixelFrame(Modifier.fillMaxWidth(), border = PixelCyan) {
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.podcastSelectedFeedId = feed.id },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val channelArt = feed.artworkUrl.ifBlank {
                                vm.podcastEpisodesByFeed[feed.id].orEmpty()
                                    .maxByOrNull { it.pubDateMs }?.artworkUrl.orEmpty()
                            }
                            if (channelArt.isNotBlank()) {
                                LaunchedEffect(feed.id, channelArt) { loadCover("feed:" + feed.id, channelArt) }
                                val bmp = vm.podcastCoverCache["feed:" + feed.id]
                                if (bmp != null) {
                                    CoverImage(bmp, vm.strings.s_cover, Modifier.size(56.dp).border(2.dp, PixelCyan))
                                    Spacer(Modifier.width(10.dp))
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                Text(feed.title.ifBlank { feed.feedUrl }, color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (feed.author.isNotBlank()) Text(feed.author, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val eps = vm.podcastEpisodesByFeed[feed.id].orEmpty()
                                val newCount = eps.count { it.isNew }
                                Text(
                                    "${eps.size} ${vm.strings.s_podcastEpisodeCount}" + if (newCount > 0) " · $newCount ${vm.strings.s_podcastNew}" else "",
                                    color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp
                                )
                            }
                            Box {
                                IconButton(onClick = { feedMenu = true }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = vm.strings.s_moreActions, tint = PixelMuted)
                                }
                                DropdownMenu(expanded = feedMenu, onDismissRequest = { feedMenu = false }, modifier = Modifier.background(PixelPanel)) {
                                    DropdownMenuItem(
                                        text = { Text(vm.strings.s_podcastEffects, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                        onClick = { feedMenu = false; vm.podcastEffectsFeed = feed }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(vm.strings.s_podcastRefresh, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                        onClick = { feedMenu = false; vm.scopeLaunch { vm.refreshPodcastFeed(feed.id) } }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(vm.strings.s_podcastMarkAllPlayed, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                        onClick = { feedMenu = false; vm.markAllPodcastEpisodesPlayed(feed.id) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(vm.strings.s_podcastMarkAllUnplayed, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                        onClick = { feedMenu = false; vm.markAllPodcastEpisodesUnplayed(feed.id) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(vm.strings.s_podcastMarkAllNew, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                        onClick = { feedMenu = false; vm.markLatest3PodcastNew(feed.id) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(vm.strings.s_podcastDeleteAllDownloads, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                        onClick = { feedMenu = false; vm.deleteAllPodcastDownloads(feed.id) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(vm.strings.s_podcastApplyPlayedDelete, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                        onClick = { feedMenu = false; vm.applyPodcastAutoDeleteNow(feed.id) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("🗑 " + vm.strings.s_podcastDeleteFeed, color = PixelMagenta, fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                        onClick = { feedMenu = false; deleteConfirmFor = feed }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            // Mezclado: episodios nuevos sin escuchar de todos los canales (con portada del canal).
            if (mixedNewUnplayed.isNotEmpty() && !vm.podcastSearchOpen) {
                item(key = "podcasts:mixed-header") {
                    Text(
                        vm.strings.s_podcastNewUnplayed + " · " + mixedNewUnplayed.size,
                        color = PixelYellow, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                        modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().padding(top = 12.dp, bottom = 4.dp)
                    )
                }
                items(mixedNewUnplayed.take(50), key = { "mixed:${it.episodeKey}" }) { ep ->
                    val feed = feedById[ep.feedId]
                    if (feed != null) {
                        PodcastEpisodeRow(
                            vm = vm,
                            ep = ep,
                            feed = feed,
                            coverBitmap = vm.podcastCoverCache["feed:" + feed.id],
                            onCoverNeeded = { loadCover("feed:" + feed.id, feed.artworkUrl) },
                            showFeedTitle = true
                        )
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

    deleteConfirmFor?.let { feed ->
        AlertDialog(
            onDismissRequest = { deleteConfirmFor = null },
            containerColor = PixelPanel,
            title = { Text(feed.title.ifBlank { feed.feedUrl }, color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    PixelButton(vm.strings.s_podcastDeleteKeepFiles, {
                        deleteConfirmFor = null
                        vm.deletePodcastFeed(feed.id, deleteFiles = false)
                    }, Modifier.fillMaxWidth().padding(bottom = 6.dp), color = PixelCyan, fontSize = 11)
                    PixelButton(vm.strings.s_podcastDeleteWithFiles, {
                        deleteConfirmFor = null
                        vm.deletePodcastFeed(feed.id, deleteFiles = true)
                    }, Modifier.fillMaxWidth(), color = PixelMagenta, fontSize = 11)
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { deleteConfirmFor = null }) {
                    Text(vm.strings.s_cancelBtn, color = PixelMagenta, fontFamily = FontFamily.Monospace)
                }
            }
        )
    }
}

/** Pantalla propia de cada canal: cabecera, efectos, filtros y episodios. */
@Composable
fun PodcastChannelScreen(
    vm: AppViewModel,
    feed: PodcastFeedEntity,
    coverBitmaps: Map<String, androidx.compose.ui.graphics.ImageBitmap?>,
    loadCover: (String, String) -> Unit,
    onDeleteFeed: () -> Unit
) {
    var feedMenuOpen by remember(feed.id) { mutableStateOf(false) }
    val episodes = remember(vm.podcastEpisodesByFeed, feed.id, vm.podcastEpisodesFilter) {
        vm.podcastEpisodesFor(feed.id)
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(10.dp)
    ) {
        item(key = "channel:header:${feed.id}") {
            Column(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth()) {
                PixelButton(vm.strings.s_podcastBackChannels, { vm.podcastSelectedFeedId = "" }, Modifier.padding(bottom = 8.dp), color = PixelCyan, fontSize = 11)
                PixelFrame(Modifier.fillMaxWidth().padding(bottom = 8.dp), border = PixelCyan) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val headerArt = feed.artworkUrl.ifBlank {
                            vm.podcastEpisodesByFeed[feed.id].orEmpty()
                                .maxByOrNull { it.pubDateMs }?.artworkUrl.orEmpty()
                        }
                        if (headerArt.isNotBlank()) {
                            LaunchedEffect(feed.id, headerArt) { loadCover("feed:" + feed.id, headerArt) }
                            val bmp = vm.podcastCoverCache["feed:" + feed.id]
                            if (bmp != null) {
                                CoverImage(bmp, vm.strings.s_cover, Modifier.size(64.dp).border(2.dp, PixelCyan))
                                Spacer(Modifier.width(10.dp))
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(feed.title.ifBlank { feed.feedUrl }, color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (feed.author.isNotBlank()) Text(feed.author, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val eps = vm.podcastEpisodesByFeed[feed.id].orEmpty()
                            val newCount = eps.count { it.isNew }
                            Text(
                                "${eps.size} ${vm.strings.s_podcastEpisodeCount}" + if (newCount > 0) " · $newCount ${vm.strings.s_podcastNew}" else "",
                                color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp
                            )
                            if (feed.description.isNotBlank()) {
                                Text(feed.description, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 9.sp, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                        Box {
                            IconButton(onClick = { feedMenuOpen = true }, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Filled.MoreVert, contentDescription = vm.strings.s_moreActions, tint = PixelMuted)
                            }
                            DropdownMenu(expanded = feedMenuOpen, onDismissRequest = { feedMenuOpen = false }, modifier = Modifier.background(PixelPanel)) {
                                DropdownMenuItem(
                                    text = { Text(vm.strings.s_podcastEffects, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                    onClick = { feedMenuOpen = false; vm.podcastEffectsFeed = feed }
                                )
                                DropdownMenuItem(
                                    text = { Text(vm.strings.s_podcastRefresh, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                    onClick = { feedMenuOpen = false; vm.scopeLaunch { vm.refreshPodcastFeed(feed.id) } }
                                )
                                DropdownMenuItem(
                                    text = { Text(vm.strings.s_podcastMarkAllPlayed, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                    onClick = { feedMenuOpen = false; vm.markAllPodcastEpisodesPlayed(feed.id) }
                                )
                                DropdownMenuItem(
                                    text = { Text(vm.strings.s_podcastMarkAllUnplayed, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                    onClick = { feedMenuOpen = false; vm.markAllPodcastEpisodesUnplayed(feed.id) }
                                )
                                DropdownMenuItem(
                                    text = { Text(vm.strings.s_podcastMarkAllNew, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                    onClick = { feedMenuOpen = false; vm.markLatest3PodcastNew(feed.id) }
                                )
                                DropdownMenuItem(
                                    text = { Text(vm.strings.s_podcastDeleteAllDownloads, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                    onClick = { feedMenuOpen = false; vm.deleteAllPodcastDownloads(feed.id) }
                                )
                                DropdownMenuItem(
                                    text = { Text(vm.strings.s_podcastApplyPlayedDelete, color = Color(0xFFE8E6FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                    onClick = { feedMenuOpen = false; vm.applyPodcastAutoDeleteNow(feed.id) }
                                )
                                DropdownMenuItem(
                                    text = { Text("🗑 " + vm.strings.s_podcastDeleteFeed, color = PixelMagenta, fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                    onClick = { feedMenuOpen = false; onDeleteFeed() }
                                )
                            }
                        }
                    }
                }
                PixelButton(vm.strings.s_podcastOpenEffects, { vm.podcastEffectsFeed = feed }, Modifier.fillMaxWidth().padding(bottom = 8.dp), color = PixelYellow, fontSize = 12)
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
        }
        if (episodes.isEmpty()) {
            item(key = "channel:empty:${feed.id}") {
                Text(vm.strings.s_empty, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.padding(vertical = 8.dp))
            }
        } else {
            items(episodes, key = { "ep:${it.episodeKey}" }) { ep ->
                PodcastEpisodeRow(vm, ep, feed)
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PodcastEpisodeRow(
    vm: AppViewModel,
    ep: PodcastEpisodeEntity,
    feed: PodcastFeedEntity,
    coverBitmap: androidx.compose.ui.graphics.ImageBitmap? = null,
    onCoverNeeded: (() -> Unit)? = null,
    showFeedTitle: Boolean = false
) {
    var menu by remember(ep.episodeKey) { mutableStateOf(false) }
    val artUrl = ep.artworkUrl.ifBlank { feed.artworkUrl }
    LaunchedEffect(ep.episodeKey, artUrl) {
        if (coverBitmap == null && !artUrl.isBlank()) onCoverNeeded?.invoke()
    }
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
            // Portada del canal/episodio: identifica visualmente cada fila.
            if (coverBitmap != null) {
                CoverImage(coverBitmap, vm.strings.s_cover, Modifier.size(44.dp).border(2.dp, PixelCyan))
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                if (showFeedTitle) {
                    Text(feed.title.ifBlank { feed.feedUrl }, color = PixelCyan, fontFamily = FontFamily.Monospace, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (ep.isNew) {
                        Box(Modifier.background(PixelMagenta).padding(horizontal = 4.dp, vertical = 2.dp)) {
                            Text(vm.strings.s_podcastNew, color = Color.Black, fontFamily = FontFamily.Monospace, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    // Marca de estado: verde descargado, cian online.
                    Box(
                        Modifier.background(if (ep.downloaded) PixelGreen else PixelCyan)
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text(
                            if (ep.downloaded) "⬇ " + vm.strings.s_podcastDownloaded else "☁ " + vm.strings.s_podcastOnlineOnly,
                            color = Color.Black, fontFamily = FontFamily.Monospace, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1
                        )
                    }
                    Spacer(Modifier.width(6.dp))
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

/** Diálogo de efectos por canal: comboboxes a todo ancho; OK guarda y cierra. */
@Composable
fun PodcastEffectsDialog(vm: AppViewModel, feed: PodcastFeedEntity, onDismiss: () -> Unit) {
    val initial = remember(feed.id) { PodcastEffects.fromJson(feed.effectsJson) }
    var speed by remember(feed.id) { mutableFloatStateOf(initial.speed) }
    var trim by remember(feed.id) { mutableStateOf(initial.trimSilence) }
    var boost by remember(feed.id) { mutableFloatStateOf(initial.volumeBoostDb) }
    var skipIntro by remember(feed.id) { mutableIntStateOf(initial.skipIntroSec) }
    var skipOutro by remember(feed.id) { mutableIntStateOf(initial.skipOutroSec) }
    var autoDeleteDays by remember(feed.id) { mutableIntStateOf(initial.autoDeleteAfterDays) }
    var autoDownload by remember(feed.id) { mutableStateOf(initial.autoDownload) }
    var keepMax by remember(feed.id) { mutableIntStateOf(initial.keepMaxEpisodes) }
    var wifiOnly by remember(feed.id) { mutableStateOf(initial.wifiOnly) }
    var limitGb by remember(feed.id) { mutableDoubleStateOf(initial.downloadLimitGb) }

    fun saveAndClose() {
        val effects = PodcastEffects(
            speed = speed.coerceIn(0.5f, 3f),
            trimSilence = trim,
            volumeBoostDb = boost.coerceIn(-12f, 6f),
            skipIntroSec = skipIntro.coerceAtLeast(0),
            skipOutroSec = skipOutro.coerceAtLeast(0),
            autoDeletePlayed = autoDeleteDays > 0,
            autoDeleteAfterDays = autoDeleteDays.coerceAtLeast(0),
            autoDownload = autoDownload,
            keepMaxEpisodes = keepMax.coerceAtLeast(0),
            wifiOnly = wifiOnly,
            downloadLimitGb = limitGb.coerceAtLeast(0.0)
        )
        vm.savePodcastEffects(feed.id, effects)
        onDismiss()
    }

    @Composable
    fun ToggleRow(label: String, checked: Boolean, set: (Boolean) -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Text(label, color = PixelCyan, fontFamily = FontFamily.Monospace, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Switch(
                checked = checked,
                onCheckedChange = set,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.Black,
                    checkedTrackColor = PixelYellow,
                    uncheckedThumbColor = PixelMuted,
                    uncheckedTrackColor = Color(0xFF2B1260)
                )
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PixelPanel,
        title = { Text(vm.strings.s_podcastEffects + ": " + feed.title.ifBlank { feed.feedUrl }, color = PixelYellow, fontFamily = FontFamily.Monospace, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                PixelComboBox(
                    label = vm.strings.s_podcastSpeed,
                    options = listOf(0.5f, 0.8f, 1f, 1.2f, 1.5f, 1.75f, 2f, 2.5f, 3f),
                    selected = speed,
                    labelOf = { v -> v.toString().trimEnd('0').trimEnd('.') + "x" },
                    onSelect = { speed = it },
                    modifier = Modifier.fillMaxWidth()
                )
                PixelComboBox(
                    label = vm.strings.s_podcastTrim,
                    options = listOf("off", "soft", "medium", "aggressive"),
                    selected = trim,
                    labelOf = { v ->
                        when (v) {
                            "soft" -> vm.strings.s_podcastTrimSoft
                            "medium" -> vm.strings.s_podcastTrimMedium
                            "aggressive" -> vm.strings.s_podcastTrimAggressive
                            else -> vm.strings.s_podcastTrimOff
                        }
                    },
                    onSelect = { trim = it },
                    modifier = Modifier.fillMaxWidth()
                )
                PixelComboBox(
                    label = vm.strings.s_podcastBoost,
                    options = listOf(-12f, -6f, -3f, 0f, 3f, 6f),
                    selected = boost,
                    labelOf = { v -> (if (v > 0) "+" else "") + v.toString().trimEnd('0').trimEnd('.') + " dB" },
                    onSelect = { boost = it },
                    modifier = Modifier.fillMaxWidth()
                )
                PixelComboBox(
                    label = vm.strings.s_podcastSkipIntro,
                    options = listOf(0, 5, 10, 15, 30, 60),
                    selected = skipIntro,
                    labelOf = { v -> if (v == 0) vm.strings.s_podcastTrimOff else "${v}s" },
                    onSelect = { skipIntro = it },
                    modifier = Modifier.fillMaxWidth()
                )
                PixelComboBox(
                    label = vm.strings.s_podcastSkipOutro,
                    options = listOf(0, 5, 10, 15, 30, 60),
                    selected = skipOutro,
                    labelOf = { v -> if (v == 0) vm.strings.s_podcastTrimOff else "${v}s" },
                    onSelect = { skipOutro = it },
                    modifier = Modifier.fillMaxWidth()
                )
                ToggleRow(vm.strings.s_podcastAutoDownload, autoDownload) { autoDownload = it }
                ToggleRow(vm.strings.s_podcastWifiOnly, wifiOnly) { wifiOnly = it }
                PixelComboBox(
                    label = vm.strings.s_podcastKeepMax,
                    options = listOf(0, 1, 3, 5, 10, 20, 50),
                    selected = keepMax,
                    labelOf = { v -> if (v == 0) vm.strings.s_podcastUnlimited else "$v" },
                    onSelect = { keepMax = it },
                    modifier = Modifier.fillMaxWidth()
                )
                PixelComboBox(
                    label = vm.strings.s_podcastLimitGb,
                    options = listOf(0.0, 0.5, 1.0, 2.0, 5.0, 10.0),
                    selected = limitGb,
                    labelOf = { v -> if (v == 0.0) vm.strings.s_podcastUnlimited else "${v} GB" },
                    onSelect = { limitGb = it },
                    modifier = Modifier.fillMaxWidth()
                )
                // Sin toggle redundante: el combo de días ya manda (0 = nunca).
                PixelComboBox(
                    label = vm.strings.s_podcastAutoDeleteDays,
                    options = listOf(0, 1, 7, 30, 90, 180, 365),
                    selected = autoDeleteDays,
                    labelOf = { v -> if (v == 0) vm.strings.s_podcastTrimOff else when (v) { 1 -> "1d"; 7 -> "7d"; 30 -> "30d"; 90 -> "90d"; 180 -> "180d"; else -> "365d" } },
                    onSelect = { autoDeleteDays = it },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(feed.feedUrl, color = PixelMuted, fontFamily = FontFamily.Monospace, fontSize = 9.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        },
        confirmButton = {
            TextButton(onClick = { saveAndClose() }) { Text("OK", color = PixelYellow, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) }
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
