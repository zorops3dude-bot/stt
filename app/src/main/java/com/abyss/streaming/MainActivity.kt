package com.abyss.streaming

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import coil.compose.AsyncImage
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.runtime.DisposableEffect
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

private val AbyssBg = Color(0xFF06111F)
private val AbyssPanel = Color(0xFF0D2033)
private val AbyssCyan = Color(0xFF42D9F5)
private val AbyssMuted = Color(0xFF8EA8BC)

private object AbyssAdFilter {
    // Third-party advertising and pop-under networks. Kept deliberately narrow
    // so ordinary video/CDN hosts are not blocked.
    private val blockedDomains = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "adnxs.com",
        "adsrvr.org",
        "adform.net",
        "exoclick.com",
        "popads.net",
        "popcash.net",
        " propellerads.com".trim(),
        "trafficjunky.net",
        " richpush.co".trim(),
        "onclicka.com",
        "adsterra.com",
        " Monetag.com".trim().lowercase()
    )

    fun shouldBlock(host: String?): Boolean {
        val normalized = host?.lowercase()?.trimEnd('.') ?: return false
        return blockedDomains.any { normalized == it || normalized.endsWith(".$it") }
    }

    fun emptyResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AbyssApp() }
    }
}

data class SourceSite(val url: String)
data class CatalogueItem(val title: String, val url: String, val image: String?, val kind: String, val source: String)
data class ContinueItem(val title: String, val url: String, val image: String?, val kind: String, val positionMs: Long = 0L, val durationMs: Long = 0L, val server: String = Uri.parse(url).host.orEmpty())

private fun savedSources(context: Context): List<SourceSite> =
    context.getSharedPreferences("abyss", Context.MODE_PRIVATE)
        .getStringSet("sources", emptySet()).orEmpty().sorted().map { SourceSite(it) }

private fun storeSources(context: Context, sources: List<SourceSite>) {
    context.getSharedPreferences("abyss", Context.MODE_PRIVATE)
        .edit().putStringSet("sources", sources.map { it.url }.toSet()).apply()
}

private fun savedCatalogue(context: Context): List<CatalogueItem> {
    val raw = context.getSharedPreferences("abyss", Context.MODE_PRIVATE).getString("catalogue", "[]") ?: "[]"
    return try {
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { i ->
            val o = array.getJSONObject(i)
            CatalogueItem(o.getString("title"), o.getString("url"), o.optString("image").takeIf { it.isNotBlank() }, o.getString("kind"), o.getString("source"))
        }
    } catch (_: Exception) { emptyList() }
}

private fun storeCatalogue(context: Context, items: List<CatalogueItem>) {
    val array = JSONArray()
    items.forEach { item ->
        array.put(JSONObject().put("title", item.title).put("url", item.url).put("image", item.image ?: "").put("kind", item.kind).put("source", item.source))
    }
    context.getSharedPreferences("abyss", Context.MODE_PRIVATE).edit().putString("catalogue", array.toString()).apply()
}

private fun savedContinue(context: Context): List<ContinueItem> {
    val raw = context.getSharedPreferences("abyss", Context.MODE_PRIVATE).getString("continue_watching", "[]") ?: "[]"
    return try {
        val array = JSONArray(raw)
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            ContinueItem(o.optString("title", "Untitled"), o.optString("url"), o.optString("image").takeIf { it.isNotBlank() }, o.optString("kind", "Movie / Series"), o.optLong("positionMs", 0L), o.optLong("durationMs", 0L), o.optString("server", Uri.parse(o.optString("url")).host.orEmpty()))
        }
    } catch (_: Exception) { emptyList() }
}

private fun storeContinue(context: Context, items: List<ContinueItem>) {
    val array = JSONArray()
    items.forEach { item ->
        array.put(JSONObject().put("title", item.title).put("url", item.url).put("image", item.image ?: "").put("kind", item.kind).put("positionMs", item.positionMs).put("durationMs", item.durationMs).put("server", item.server))
    }
    context.getSharedPreferences("abyss", Context.MODE_PRIVATE).edit().putString("continue_watching", array.toString()).apply()
}

private fun savedFavourites(context: Context): Set<String> =
    context.getSharedPreferences("abyss", Context.MODE_PRIVATE).getStringSet("favourites", emptySet()).orEmpty().toSet()

private fun storeFavourites(context: Context, favourites: Set<String>) {
    context.getSharedPreferences("abyss", Context.MODE_PRIVATE).edit().putStringSet("favourites", favourites).apply()
}

private suspend fun scanWebsite(url: String): List<CatalogueItem> = withContext(Dispatchers.IO) {
    val doc = Jsoup.connect(url).userAgent("Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
        .timeout(18000).followRedirects(true).get()
    val base = doc.location()
    val host = Uri.parse(base).host
    val found = LinkedHashMap<String, CatalogueItem>()
    for (a in doc.select("a[href]")) {
        val href = a.absUrl("href")
        if (href.isBlank()) continue
        val parsed = Uri.parse(href)
        if (parsed.scheme !in listOf("http", "https") || parsed.host.isNullOrBlank()) continue
        if (host != null && !parsed.host.equals(host, true)) continue
        val img = a.selectFirst("img")
        val title = (a.text().ifBlank { img?.attr("alt").orEmpty() }).trim()
            .replace(Regex("\\s+"), " ")
        if (title.length < 2 || title.length > 120) continue
        if (title.lowercase() in setOf("home", "login", "register", "contact", "about", "next", "previous", "search")) continue
        val path = (parsed.path ?: "").lowercase()
        val words = (title + " " + path).lowercase()
        val kind = when {
            isPlayableMediaUrl(href) -> "Direct Video"
            listOf("episode", "season", "series", "tv-show", "tvshow").any { it in words } -> "Series"
            listOf("movie", "film", "watch", "anime", "video").any { it in words } -> "Movie / Anime"
            else -> "Website"
        }
        val image = img?.absUrl("src")?.takeIf { it.startsWith("http") }
        found.putIfAbsent(href, CatalogueItem(title, href, image, kind, host ?: base))
        if (found.size >= 120) break
    }
    found.values.toList()
}

@Composable
fun AbyssApp() {
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf("Home") }
    val tabHistory = remember { mutableStateListOf<String>() }
    var showAdd by remember { mutableStateOf(false) }
    var browserUrl by remember { mutableStateOf<String?>(null) }
    var selectedSource by remember { mutableStateOf<String?>(null) }
    var playerUrl by remember { mutableStateOf<String?>(null) }
    var playerTitle by remember { mutableStateOf("") }
    var resumePositionMs by remember { mutableLongStateOf(0L) }
    var browserTitle by remember { mutableStateOf("") }
    var continueItems by remember { mutableStateOf(savedContinue(context)) }
    var sources by remember { mutableStateOf(savedSources(context)) }
    var catalogue by remember { mutableStateOf(savedCatalogue(context)) }
    fun markContinue(title: String, url: String, positionMs: Long, durationMs: Long, server: String? = null) {
        val existing = continueItems.firstOrNull { it.url == url }
        // Remove completed titles instead of leaving a 100% item in Continue Watching.
        if (durationMs > 0L && positionMs >= durationMs - 30_000L) {
            continueItems = continueItems.filterNot { it.url == url }
            storeContinue(context, continueItems)
            return
        }
        // Keep a detected video in the row from the start, even before it has 15 seconds of progress.
        val match = catalogue.firstOrNull { it.url == url }
            ?: catalogue.firstOrNull { it.title.equals(title, ignoreCase = true) }
        val entry = ContinueItem(
            title.ifBlank { match?.title ?: existing?.title ?: Uri.parse(url).host ?: "Untitled" },
            url,
            match?.image ?: existing?.image,
            match?.kind ?: existing?.kind ?: "Movie / Series",
            positionMs,
            durationMs,
            server?.takeIf { it.isNotBlank() } ?: Uri.parse(url).host ?: url
        )
        continueItems = (listOf(entry) + continueItems.filterNot { it.url == url }).take(30)
        storeContinue(context, continueItems)
    }
    val openCatalogueItem: (String) -> Unit = { target ->
        val item = catalogue.firstOrNull { it.url == target }
        val title = item?.title ?: Uri.parse(target).host ?: "Untitled"
        if (isPlayableMediaUrl(target)) { playerTitle = title; playerUrl = target }
        else { browserTitle = title; browserUrl = target }
    }
    var search by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Add a website, then scan it to discover its links.") }
    var favourites by remember { mutableStateOf(savedFavourites(context)) }
    val scope = rememberCoroutineScope()

    // Handle app-level navigation only when a player or browser is not on top.
    androidx.activity.compose.BackHandler(
        enabled = playerUrl == null && browserUrl == null &&
            (showAdd || selectedSource != null || tabHistory.isNotEmpty() || selectedTab != "Home")
    ) {
        when {
            showAdd -> showAdd = false
            selectedSource != null -> selectedSource = null
            tabHistory.isNotEmpty() -> selectedTab = tabHistory.removeAt(tabHistory.lastIndex)
            selectedTab != "Home" -> selectedTab = "Home"
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(background = AbyssBg, surface = AbyssPanel, primary = AbyssCyan, onBackground = Color.White, onSurface = Color.White)) {
        Surface(Modifier.fillMaxSize(), color = AbyssBg) {
            when {
                playerUrl != null -> NativePlayerScreen(playerUrl!!, playerTitle, resumePositionMs, onProgress = { position, duration -> markContinue(playerTitle, playerUrl!!, position, duration) }, onBack = { playerUrl = null; resumePositionMs = 0L })
                browserUrl != null -> BrowserScreen(browserUrl!!, browserTitle, resumePositionMs, onProgress = { page, pageTitle, position, duration, server -> markContinue(pageTitle.ifBlank { browserTitle }, page, position, duration, server) }, onBack = { browserUrl = null; resumePositionMs = 0L })
                selectedSource != null -> SourceCatalogueScreen(
                    sourceName = selectedSource!!,
                    items = catalogue.filter { it.source.equals(selectedSource, true) },
                    search = search,
                    onSearch = { search = it },
                    favourites = favourites,
                    onFavourite = { url -> favourites = (if (url in favourites) favourites - url else favourites + url).also { storeFavourites(context, it) } },
                    onOpen = openCatalogueItem,
                    onBack = { selectedSource = null }
                )
                showAdd -> AddSourceScreen(sources, onBack = { showAdd = false }, onAdd = { raw ->
                    val candidate = normalizeUrl(raw)
                    sources = (sources + SourceSite(candidate)).distinctBy { it.url }
                    storeSources(context, sources)
                    showAdd = false
                    status = "Website saved. Tap SCAN to discover its public links."
                })
                else -> Scaffold(
                    containerColor = AbyssBg,
                    bottomBar = {
                        NavigationBar(containerColor = Color(0xFF081827)) {
                            listOf(Triple("Home", Icons.Default.Home, "Home"), Triple("Movies", Icons.Default.Movie, "Movies"), Triple("Series", Icons.Default.Tv, "Series"), Triple("My List", Icons.Default.BookmarkBorder, "My List")).forEach { (label, icon, route) ->
                                NavigationBarItem(selected = selectedTab == route, onClick = { if (selectedTab != route) { tabHistory.add(selectedTab); selectedTab = route } }, icon = { Icon(icon, null) }, label = { Text(label, fontSize = 10.sp) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = AbyssCyan, selectedTextColor = AbyssCyan, indicatorColor = Color(0xFF12364B), unselectedIconColor = AbyssMuted, unselectedTextColor = AbyssMuted))
                            }
                        }
                    }
                ) { padding ->
                    when (selectedTab) {
                        "Home" -> HomeScreen(Modifier.padding(padding), sources, catalogue, status, scanning, continueItems, onContinueOpen = { entry -> resumePositionMs = entry.positionMs; browserTitle = entry.title; if (isPlayableMediaUrl(entry.url)) { playerTitle = entry.title; playerUrl = entry.url } else browserUrl = entry.url }, onAdd = { showAdd = true }, onViewSource = { source -> selectedSource = Uri.parse(source.url).host ?: source.url }, onScan = { source ->
                            scope.launch {
                                scanning = true
                                status = "Scanning ${Uri.parse(source.url).host}…"
                                try {
                                    val results = scanWebsite(source.url)
                                    val updatedCatalogue = (catalogue.filterNot { it.source == (Uri.parse(source.url).host ?: source.url) } + results).distinctBy { it.url }
                                    catalogue = updatedCatalogue
                                    storeCatalogue(context, updatedCatalogue)
                                    status = if (results.isEmpty()) "No readable links found. This site may load content with JavaScript; open it in Abyss instead." else "Found ${results.size} links from ${Uri.parse(source.url).host}."
                                } catch (e: Exception) {
                                    status = "Couldn't scan this page: ${e.message?.take(100) ?: "site unavailable"}. Try opening it in Abyss."
                                } finally { scanning = false }
                            }
                        }, onOpen = { browserUrl = it }, onRemove = { source ->
                            sources = sources.filterNot { it.url == source.url }; storeSources(context, sources)
                        })
                        "Movies" -> CatalogueScreen("Movies & Anime", catalogue.filter { it.kind != "Series" }, search, { search = it }, favourites, { favourites = (if (it in favourites) favourites - it else favourites + it).also { updated -> storeFavourites(context, updated) } }, openCatalogueItem, Modifier.padding(padding))
                        "Series" -> CatalogueScreen("Series", catalogue.filter { it.kind == "Series" }, search, { search = it }, favourites, { favourites = (if (it in favourites) favourites - it else favourites + it).also { updated -> storeFavourites(context, updated) } }, { browserUrl = it }, Modifier.padding(padding))
                        else -> CatalogueScreen("My List", catalogue.filter { it.url in favourites }, search, { search = it }, favourites, { favourites = (if (it in favourites) favourites - it else favourites + it).also { updated -> storeFavourites(context, updated) } }, { browserUrl = it }, Modifier.padding(padding))
                    }
                }
            }
        }
    }
}

private fun formatPlaybackTime(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) java.lang.String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    else java.lang.String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
}

private fun isPlayableMediaUrl(raw: String): Boolean {
    val path = Uri.parse(raw).path.orEmpty().lowercase()
    return listOf(".mp4", ".m3u8", ".mpd", ".m4v", ".webm").any { path.endsWith(it) }
}

private fun normalizeUrl(raw: String): String {
    val value = raw.trim()
    return if (value.startsWith("https://", true) || value.startsWith("http://", true)) value else "https://$value"
}

@Composable
fun HomeScreen(
    modifier: Modifier, sources: List<SourceSite>, catalogue: List<CatalogueItem>, status: String, scanning: Boolean,
    continueItems: List<ContinueItem>, onContinueOpen: (ContinueItem) -> Unit, onAdd: () -> Unit,
    onViewSource: (SourceSite) -> Unit, onScan: (SourceSite) -> Unit, onOpen: (String) -> Unit, onRemove: (SourceSite) -> Unit
) {
    val featured = catalogue.firstOrNull()
    val movies = catalogue.filter { it.kind != "Series" }
    val series = catalogue.filter { it.kind == "Series" }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().background(AbyssBg).padding(start = 20.dp, end = 12.dp, top = 15.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("ABYSS", color = Color(0xFFB84BFF), fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onAdd) { Icon(Icons.Default.Add, "Add source", tint = Color.White) }
            }
        }
        item {
            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(390.dp).background(Color(0xFF10182C), RoundedCornerShape(12.dp))) {
                if (featured?.image != null) AsyncImage(model = featured.image, contentDescription = featured.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF26305C), Color(0xFF10182C), Color(0xFF06111F)))))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x22000000), Color(0xF506111F)))))
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp)) {
                    Text("A B Y S S  ORIGINALS", color = Color(0xFF48DDF5), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text(featured?.title ?: "Your next favourite story", color = Color.White, fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2)
                    Spacer(Modifier.height(7.dp))
                    Text(featured?.kind ?: "Movies • Series • Anime", color = Color(0xFFE2E2E2), fontSize = 12.sp)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { featured?.let { onOpen(it.url) } ?: onAdd() }, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black), shape = RoundedCornerShape(6.dp)) { Text("▶  Play", fontWeight = FontWeight.Bold) }
                        OutlinedButton(onClick = onAdd, border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFB9C5D2)), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White), shape = RoundedCornerShape(6.dp)) { Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(5.dp)); Text("Add source") }
                    }
                }
            }
        }
        if (continueItems.isNotEmpty()) {
            item { NetflixSectionTitle("Continue Watching") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(continueItems, key = { "continue-" + it.url }) { entry ->
                        Column(Modifier.width(178.dp).clickable { onContinueOpen(entry) }) {
                            Box(Modifier.fillMaxWidth().height(102.dp).background(AbyssPanel, RoundedCornerShape(5.dp))) {
                                if (!entry.image.isNullOrBlank()) AsyncImage(model = entry.image, contentDescription = entry.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                else Icon(Icons.Default.Movie, null, tint = AbyssCyan, modifier = Modifier.align(Alignment.Center).size(34.dp))
                                Box(Modifier.align(Alignment.Center).size(38.dp).background(Color(0xAA000000), RoundedCornerShape(50)), contentAlignment = Alignment.Center) { Text("▶", color = Color.White, fontSize = 17.sp) }
                                if (entry.durationMs > 0L) { val pct = (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f); LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).height(3.dp), color = Color(0xFFE50914), trackColor = Color(0xFF555555)) }
                            }
                            Spacer(Modifier.height(7.dp))
                            Text(entry.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text("Continue watching", color = AbyssMuted, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
        if (catalogue.isNotEmpty()) { item { NetflixSectionTitle("Trending on Abyss") }; item { NetflixPosterRail(catalogue.take(16), onOpen) } }
        if (movies.isNotEmpty()) { item { NetflixSectionTitle("Movies & Anime") }; item { NetflixPosterRail(movies.take(16), onOpen) } }
        if (series.isNotEmpty()) { item { NetflixSectionTitle("Binge-worthy series") }; item { NetflixPosterRail(series.take(16), onOpen) } }
        item {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Your sources", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold); Text("${sources.size} connected websites", color = AbyssMuted, fontSize = 11.sp) }
                TextButton(onClick = onAdd) { Text("＋ ADD", color = Color(0xFFB84BFF), fontWeight = FontWeight.Bold) }
            }
        }
        if (sources.isEmpty()) { item { Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).background(AbyssPanel, RoundedCornerShape(8.dp)).padding(16.dp)) { Text("Start your library", color = Color.White, fontWeight = FontWeight.Bold); Spacer(Modifier.height(4.dp)); Text("Add a movie or series website to bring its titles into Abyss.", color = AbyssMuted, fontSize = 12.sp); Spacer(Modifier.height(10.dp)); Button(onClick = onAdd, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB84BFF), contentColor = Color.White)) { Text("Add a website") } } } }
        items(sources, key = { it.url }) { source ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).background(AbyssPanel, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(Uri.parse(source.url).host ?: source.url, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp); Text(source.url, color = AbyssMuted, fontSize = 9.sp, maxLines = 1) }
                TextButton(onClick = { onViewSource(source) }) { Text("OPEN", color = AbyssCyan, fontSize = 10.sp) }
                TextButton(enabled = !scanning, onClick = { onScan(source) }) { Text(if (scanning) "…" else "SCAN", color = Color(0xFFB84BFF), fontSize = 10.sp) }
                TextButton(onClick = { onRemove(source) }) { Text("×", color = Color(0xFFFF8A80)) }
            }
        }
        item { Text(status, Modifier.padding(horizontal = 18.dp, vertical = 12.dp), color = AbyssMuted, fontSize = 10.sp) }
    }
}

@Composable
private fun NetflixSectionTitle(title: String) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(6.dp)); Text("›", color = Color(0xFFB84BFF), fontSize = 23.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun NetflixPosterRail(items: List<CatalogueItem>, onOpen: (String) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        items(items, key = { it.url }) { item ->
            Column(Modifier.width(112.dp).clickable { onOpen(item.url) }) {
                Box(Modifier.fillMaxWidth().height(158.dp).background(Color(0xFF17263A), RoundedCornerShape(5.dp))) {
                    if (!item.image.isNullOrBlank()) AsyncImage(model = item.image, contentDescription = item.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF263A58), Color(0xFF101827)))), contentAlignment = Alignment.Center) { Icon(Icons.Default.Movie, null, tint = Color(0xFFB84BFF), modifier = Modifier.size(32.dp)) }
                    Box(Modifier.align(Alignment.TopStart).padding(5.dp).background(Color(0xCC090B13), RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 3.dp)) { Text("ABYSS", color = Color(0xFF5CE4F6), fontSize = 7.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp) }
                }
                Spacer(Modifier.height(6.dp)); Text(item.title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 2, minLines = 2)
            }
        }
    }
}

@Composable
fun SectionHeading(title: String, subtitle: String) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 25.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = AbyssCyan, fontSize = 9.sp, letterSpacing = 1.sp)
    }
}

@Composable
fun SourceCatalogueScreen(
    sourceName: String,
    items: List<CatalogueItem>,
    search: String,
    onSearch: (String) -> Unit,
    favourites: Set<String>,
    onFavourite: (String) -> Unit,
    onOpen: (String) -> Unit,
    onBack: () -> Unit
) {
    Column(Modifier.fillMaxSize().background(AbyssBg)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ SOURCES", color = AbyssCyan) }
            Text(sourceName, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        CatalogueScreen(
            title = "$sourceName library",
            items = items,
            search = search,
            onSearch = onSearch,
            favourites = favourites,
            onFavourite = onFavourite,
            onOpen = onOpen,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun CatalogueScreen(title: String, items: List<CatalogueItem>, search: String, onSearch: (String) -> Unit, favourites: Set<String>, onFavourite: (String) -> Unit, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val filtered = items.filter { it.title.contains(search, true) }
    Column(modifier.fillMaxSize().background(AbyssBg).padding(horizontal = 14.dp)) {
        Text("ABYSS", Modifier.padding(top = 18.dp), color = Color(0xFFB84BFF), fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp)
        Text(title, Modifier.padding(top = 10.dp, bottom = 12.dp), color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = search, onValueChange = onSearch, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Search movies and series…") }, leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true, shape = RoundedCornerShape(8.dp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFFB84BFF), unfocusedBorderColor = Color(0xFF344255), focusedTextColor = Color.White, unfocusedTextColor = Color.White))
        Spacer(Modifier.height(14.dp))
        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { Text("No titles found yet. Add a website and scan it from Home.", Modifier.padding(top = 24.dp), color = AbyssMuted, fontSize = 12.sp) }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(filtered.chunked(3)) { rowItems ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowItems.forEach { item ->
                            Column(Modifier.weight(1f).clickable { onOpen(item.url) }) {
                                Box(Modifier.fillMaxWidth().height(158.dp).background(Color(0xFF17263A), RoundedCornerShape(5.dp))) {
                                    if (!item.image.isNullOrBlank()) AsyncImage(model = item.image, contentDescription = item.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                    else Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF263A58), Color(0xFF101827)))), contentAlignment = Alignment.Center) { Icon(Icons.Default.Movie, null, tint = Color(0xFFB84BFF), modifier = Modifier.size(30.dp)) }
                                    IconButton(onClick = { onFavourite(item.url) }, modifier = Modifier.align(Alignment.TopEnd).size(34.dp).background(Color(0xAA000000), RoundedCornerShape(bottomStart = 7.dp))) { Text(if (item.url in favourites) "♥" else "＋", color = Color.White, fontSize = 17.sp) }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(item.title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, minLines = 2)
                                Text(item.kind, color = AbyssMuted, fontSize = 9.sp, maxLines = 1)
                            }
                        }
                        repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
fun NativePlayerScreen(url: String, title: String, resumePositionMs: Long, onProgress: (Long, Long) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    DisposableEffect(activity) {
        val previousOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onDispose { activity?.requestedOrientation = previousOrientation }
    }
    var fullscreen by remember { mutableStateOf(false) }
    var landscape by remember { mutableStateOf(false) }
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            prepare()
            if (resumePositionMs > 0L) seekTo(resumePositionMs)
            playWhenReady = true
        }
    }
    LaunchedEffect(player) {
        var playedMs = 0L
        var lastTick = android.os.SystemClock.elapsedRealtime()
        var lastSave = 0L
        while (true) {
            delay(1000L)
            val now = android.os.SystemClock.elapsedRealtime()
            if (player.isPlaying) playedMs += (now - lastTick).coerceAtLeast(0L)
            lastTick = now
            if (playedMs >= 1_000L && now - lastSave >= 5_000L) {
                onProgress(player.currentPosition.coerceAtLeast(0L), player.duration.takeIf { it > 0L } ?: 0L)
                lastSave = now
            }
        }
    }
    DisposableEffect(player) {
        onDispose {
            // Capture the final position when the user leaves or the screen is disposed.
            val finalPosition = player.currentPosition.coerceAtLeast(0L)
            val finalDuration = player.duration.takeIf { it > 0L } ?: 0L
            if (finalPosition > 0L || finalDuration > 0L) onProgress(finalPosition, finalDuration)
            player.release()
        }
    }
    DisposableEffect(fullscreen) {
        val window = activity?.window
        val controller = window?.let { androidx.core.view.WindowInsetsControllerCompat(it, it.decorView) }
        if (fullscreen) {
            controller?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            controller?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (fullscreen) controller?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }
    androidx.activity.compose.BackHandler(enabled = true) { if (fullscreen) fullscreen = false else onBack() }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        if (!fullscreen) {
            Row(Modifier.fillMaxWidth().background(AbyssBg).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("‹ BACK", color = AbyssCyan) }
                Text("ABYSS PLAYER", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { landscape = !landscape; activity?.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }) { Text("↻ ROTATE", color = AbyssCyan) }
                TextButton(onClick = { fullscreen = true }) { Text("⛶ FULLSCREEN", color = AbyssCyan) }
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
                PlayerView(ctx).apply { this.player = player; useController = true; keepScreenOn = true }
            }, update = { view -> view.player = player })
            if (fullscreen) {
                TextButton(onClick = { fullscreen = false }, modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)) {
                    Text("EXIT FULLSCREEN", color = Color.White)
                }
            }
        }
        if (!fullscreen) {
            Text("Playing a compatible direct media stream", Modifier.fillMaxWidth().background(AbyssBg).padding(12.dp), color = AbyssMuted, fontSize = 10.sp)
        }
    }
}

@Composable
fun BrowserScreen(url: String, title: String, resumePositionMs: Long, onProgress: (String, String, Long, Long, String) -> Unit, onBack: () -> Unit) {
    var current by remember(url) { mutableStateOf(url) }
    var resumeApplied by remember(url) { mutableStateOf(resumePositionMs <= 0L) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    LaunchedEffect(url, resumePositionMs) {
        var playedMs = 0L
        var lastSave = 0L
        while (true) {
            delay(5000L)
            val web = webViewRef ?: continue
            web.evaluateJavascript("(function(){var v=document.querySelector('video');if(!v){for(var i=0;i<document.querySelectorAll('iframe').length;i++){try{v=document.querySelectorAll('iframe')[i].contentDocument?.querySelector('video');if(v)break;}catch(e){}}}if(!v)return null;return {hasVideo:true,playing:!v.paused&&!v.ended,position:v.currentTime*1000,duration:isFinite(v.duration)?v.duration*1000:0,url:location.href,title:document.title,server:location.host};})()") { result ->
                try {
                    val data = org.json.JSONObject(result)
                    val playing = data.optBoolean("playing", false)
                    if (playing) playedMs += 5000L
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (data.optBoolean("hasVideo", false) && now - lastSave >= 5_000L) {
                        onProgress(
                            data.optString("url", current),
                            data.optString("title", title),
                            data.optDouble("position", 0.0).toLong(),
                            data.optDouble("duration", 0.0).toLong(),
                            data.optString("server", Uri.parse(current).host.orEmpty())
                        )
                        lastSave = now
                    }
                } catch (_: Exception) { }
            }
        }
    }
    var customViewActive by remember { mutableStateOf(false) }
    var landscape by remember { mutableStateOf(false) }
    val activity = LocalContext.current as? ComponentActivity
    DisposableEffect(activity) {
        val previousOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onDispose { activity?.requestedOrientation = previousOrientation }
    }
    var chromeClient by remember { mutableStateOf<WebChromeClient?>(null) }
    fun handleBrowserBack() {
        when {
            customViewActive -> chromeClient?.onHideCustomView()
            webViewRef?.canGoBack() == true -> webViewRef?.goBack()
            else -> onBack()
        }
    }
    androidx.activity.compose.BackHandler(enabled = true) { handleBrowserBack() }
    Column(Modifier.fillMaxSize().background(AbyssBg)) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { handleBrowserBack() }) { Text("‹ BACK", color = AbyssCyan) }
            Text(current, Modifier.weight(1f), color = AbyssMuted, maxLines = 1, fontSize = 10.sp)
            TextButton(onClick = { landscape = !landscape; activity?.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }) { Text("↻ ROTATE", color = AbyssCyan, fontSize = 10.sp) }
        }
        AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx: Context ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.allowFileAccessFromFileURLs = false
                settings.allowUniversalAccessFromFileURLs = false
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false

                    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                        // Never block the page itself; filter known third-party ad hosts.
                        if (request?.isForMainFrame == true) return null
                        return if (AbyssAdFilter.shouldBlock(request?.url?.host)) {
                            AbyssAdFilter.emptyResponse()
                        } else null
                    }

                    override fun onPageFinished(view: WebView?, pageUrl: String?) {
                        if (!pageUrl.isNullOrBlank()) {
                            current = pageUrl
                            if (!resumeApplied && resumePositionMs > 0L) {
                                val seconds = resumePositionMs / 1000.0
                                // Some sites create their video element after the document load event.
                                // Poll briefly, then seek once metadata is available.
                                view?.evaluateJavascript(
                                    "(function(){var tries=0;var timer=setInterval(function(){var v=document.querySelector('video');tries++;if(v){clearInterval(timer);var seek=function(){try{v.currentTime=$seconds;}catch(e){}};if(v.readyState>0)seek();else v.addEventListener('loadedmetadata',seek,{once:true});}else if(tries>=20){clearInterval(timer);}},500);})()",
                                    null
                                )
                                resumeApplied = true
                            }
                        }
                    }
                }
                webViewRef = this
                webChromeClient = object : WebChromeClient() {
                    private var fullscreenView: View? = null
                    private var fullscreenCallback: CustomViewCallback? = null

                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                        if (view == null || activity == null) {
                            callback?.onCustomViewHidden()
                            return
                        }
                        if (fullscreenView != null) {
                            onHideCustomView()
                            return
                        }
                        fullscreenView = view
                        fullscreenCallback = callback
                        (view.parent as? ViewGroup)?.removeView(view)
                        val decor = activity.window.decorView as ViewGroup
                        decor.addView(view, FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        ))
                        customViewActive = true
                        androidx.core.view.WindowInsetsControllerCompat(activity.window, decor).apply {
                            hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        }
                    }

                    override fun onHideCustomView() {
                        val view = fullscreenView ?: return
                        (view.parent as? ViewGroup)?.removeView(view)
                        fullscreenView = null
                        fullscreenCallback?.onCustomViewHidden()
                        fullscreenCallback = null
                        customViewActive = false
                        activity?.let {
                            androidx.core.view.WindowInsetsControllerCompat(it.window, it.window.decorView)
                                .show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                        }
                    }
                }.also { chromeClient = it }
                loadUrl(url)
            }
        }, update = { webView: WebView -> })
    }
}

@Composable
fun AddSourceScreen(sources: List<SourceSite>, onBack: () -> Unit, onAdd: (String) -> Unit) {
    var url by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().background(AbyssBg).padding(20.dp)) {
        TextButton(onClick = onBack) { Text("‹  BACK", color = AbyssCyan) }
        Spacer(Modifier.height(25.dp))
        Text("Connect a\nnew world.", color = Color.White, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text("Paste an anime, movie, series or video website. Abyss will scan readable page links and can open the site inside the app.", color = AbyssMuted, fontSize = 13.sp)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(value = url, onValueChange = { url = it; error = null }, modifier = Modifier.fillMaxWidth(), label = { Text("Website address") }, placeholder = { Text("https://example.com") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        if (error != null) Text(error!!, color = Color(0xFFFF8A80), fontSize = 12.sp)
        Spacer(Modifier.height(14.dp))
        Button(onClick = {
            val candidate = normalizeUrl(url)
            val parsed = Uri.parse(candidate)
            if (parsed.host.isNullOrBlank() || parsed.scheme !in listOf("http", "https")) error = "Enter a valid http or https website address."
            else { onAdd(candidate); url = "" }
        }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = AbyssCyan, contentColor = Color(0xFF03121F))) { Text("ADD WEBSITE", fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(22.dp))
        Text("SAVED SOURCES • ${sources.size}", color = AbyssCyan, fontSize = 10.sp, letterSpacing = 1.5.sp)
        sources.forEach { Text(Uri.parse(it.url).host ?: it.url, Modifier.padding(vertical = 7.dp), color = Color.White, fontSize = 13.sp) }
        Spacer(Modifier.weight(1f))
        Text("Some sites load their catalogue with scripts or block automated scanning. Open those sites in Abyss and use their own search. Protected streams and access controls are not bypassed.", color = AbyssMuted, fontSize = 10.sp, lineHeight = 15.sp)
    }
}
