package com.abyss.streaming

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Cast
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val AbyssBg = Color(0xFF06111F)
private val AbyssPanel = Color(0xFF0D2033)
private val AbyssCyan = Color(0xFF42D9F5)
private val AbyssMuted = Color(0xFF8EA8BC)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AbyssApp() }
    }
}

data class SourceSite(val url: String)

@Composable
fun AbyssApp() {
    var selectedTab by remember { mutableStateOf("Home") }
    var showAddSource by remember { mutableStateOf(false) }
    var sources by remember { mutableStateOf(listOf<SourceSite>()) }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = AbyssBg,
            surface = AbyssPanel,
            primary = AbyssCyan,
            onBackground = Color.White,
            onSurface = Color.White
        )
    ) {
        Surface(Modifier.fillMaxSize(), color = AbyssBg) {
            if (showAddSource) {
                AddSourceScreen(
                    sources = sources,
                    onBack = { showAddSource = false },
                    onAdd = { url -> sources = sources + SourceSite(url) }
                )
            } else {
                Scaffold(
                    containerColor = AbyssBg,
                    bottomBar = {
                        NavigationBar(containerColor = Color(0xFF081827), contentColor = AbyssMuted) {
                            val tabs = listOf(
                                Triple("Home", Icons.Default.Home, "Home"),
                                Triple("Movies", Icons.Default.Movie, "Movies"),
                                Triple("Series", Icons.Default.Tv, "Series"),
                                Triple("My List", Icons.Default.BookmarkBorder, "My List")
                            )
                            tabs.forEach { (label, icon, route) ->
                                NavigationBarItem(
                                    selected = selectedTab == route,
                                    onClick = { selectedTab = route },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label, fontSize = 10.sp) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = AbyssCyan,
                                        selectedTextColor = AbyssCyan,
                                        indicatorColor = Color(0xFF12364B),
                                        unselectedIconColor = AbyssMuted,
                                        unselectedTextColor = AbyssMuted
                                    )
                                )
                            }
                        }
                    }
                ) { padding ->
                    when (selectedTab) {
                        "Home" -> HomeScreen(Modifier.padding(padding), sources.size, onAddSource = { showAddSource = true })
                        "Movies" -> SimpleLibraryScreen("Movies", "Your movie collection will appear here.", Modifier.padding(padding), onAdd = { showAddSource = true })
                        "Series" -> SimpleLibraryScreen("Series", "Your series and episodes will appear here.", Modifier.padding(padding), onAdd = { showAddSource = true })
                        else -> SimpleLibraryScreen("My List", "Save films and series here when the library is connected.", Modifier.padding(padding), onAdd = { showAddSource = true })
                    }
                }
            }
        }
    }
}

@Composable
fun HomeScreen(modifier: Modifier = Modifier, sourceCount: Int, onAddSource: () -> Unit) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 22.dp)) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("A B Y S S", color = AbyssCyan, fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
                    Text("YOUR DEEP-DIVE CINEMA", color = AbyssMuted, fontSize = 9.sp, letterSpacing = 2.sp)
                }
                IconButton(onClick = onAddSource) {
                    Icon(Icons.Default.Add, contentDescription = "Add website", tint = AbyssCyan)
                }
            }
        }
        item {
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(218.dp)
                    .background(Brush.linearGradient(listOf(Color(0xFF0C4965), Color(0xFF102B4B), Color(0xFF111B31))), RoundedCornerShape(25.dp))
                    .padding(20.dp)
            ) {
                Column(Modifier.align(Alignment.BottomStart)) {
                    Text("DISCOVER THE UNKNOWN", color = AbyssCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Your next\nfavourite story.", color = Color.White, fontSize = 29.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    Text("Add a streaming source to begin building your library.", color = Color(0xFFD0E4F2), fontSize = 12.sp)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onAddSource, colors = ButtonDefaults.buttonColors(containerColor = AbyssCyan, contentColor = Color(0xFF03121F)), shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Default.Add, null, Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ADD WEBSITE", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }
        }
        item { SectionHeading("Continue exploring", "READY WHEN YOU ARE") }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PosterPlaceholder("FEATURED", "Deep\nBlue", Color(0xFF12506B))
                PosterPlaceholder("NEW WORLDS", "Beyond\nthe Tide", Color(0xFF183D65))
                PosterPlaceholder("YOUR LIBRARY", "Abyss\nOriginals", Color(0xFF174C54))
            }
        }
        item { SectionHeading("Your sources", "$sourceCount ADDED") }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).background(AbyssPanel, RoundedCornerShape(16.dp)).clickable(onClick = onAddSource).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Add, null, tint = AbyssCyan)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Connect a website", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("Add a supported catalogue or streaming source", color = AbyssMuted, fontSize = 11.sp)
                }
                Text("ADD", color = AbyssCyan, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Cast, null, tint = AbyssMuted, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text("Casting will be available for compatible video sources.", color = AbyssMuted, fontSize = 10.sp)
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
fun PosterPlaceholder(tag: String, title: String, color: Color) {
    Column(Modifier.width(132.dp)) {
        Box(Modifier.fillMaxWidth().height(166.dp).background(Brush.verticalGradient(listOf(color, AbyssPanel)), RoundedCornerShape(16.dp)).padding(12.dp)) {
            Text(tag, color = AbyssCyan, fontSize = 8.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
            Text(title, Modifier.align(Alignment.BottomStart), color = Color.White, fontSize = 20.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold)
        }
        Text("Waiting for catalogue", Modifier.padding(top = 7.dp), color = AbyssMuted, fontSize = 10.sp)
    }
}

@Composable
fun SimpleLibraryScreen(title: String, description: String, modifier: Modifier = Modifier, onAdd: () -> Unit) {
    Column(modifier.fillMaxSize().padding(22.dp)) {
        Text("A B Y S S", color = AbyssCyan, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp)
        Spacer(Modifier.height(28.dp))
        Text(title, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(description, color = AbyssMuted, fontSize = 13.sp)
        Spacer(Modifier.height(24.dp))
        OutlinedButton(onClick = onAdd, colors = ButtonDefaults.outlinedButtonColors(contentColor = AbyssCyan)) {
            Icon(Icons.Default.Add, null)
            Spacer(Modifier.width(8.dp))
            Text("ADD WEBSITE")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSourceScreen(sources: List<SourceSite>, onBack: () -> Unit, onAdd: (String) -> Unit) {
    val context = LocalContext.current
    var url by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().background(AbyssBg).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹  BACK", color = AbyssCyan) }
            Spacer(Modifier.weight(1f))
            Text("ADD SOURCE", color = AbyssMuted, fontSize = 10.sp, letterSpacing = 2.sp)
        }
        Spacer(Modifier.height(25.dp))
        Text("Connect a\nnew world.", color = Color.White, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text("Add a website that offers a permitted public catalogue or compatible video playback.", color = AbyssMuted, fontSize = 13.sp)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = url,
            onValueChange = { url = it; error = null },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Website address") },
            placeholder = { Text("https://example.com") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AbyssCyan,
                unfocusedBorderColor = Color(0xFF29465C),
                focusedLabelColor = AbyssCyan,
                cursorColor = AbyssCyan
            )
        )
        if (error != null) Text(error!!, color = Color(0xFFFF8A80), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = {
                val candidate = url.trim().let { if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it" }
                val parsed = Uri.parse(candidate)
                if (parsed.host.isNullOrBlank()) error = "Enter a valid website address."
                else {
                    onAdd(candidate)
                    url = ""
                    error = "Website saved. Catalogue importing will be added in a later build."
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = AbyssCyan, contentColor = Color(0xFF03121F)),
            shape = RoundedCornerShape(13.dp)
        ) { Text("SAVE WEBSITE", fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(28.dp))
        Text("SAVED SOURCES  •  ${sources.size}", color = AbyssCyan, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        if (sources.isEmpty()) Text("No websites added yet.", color = AbyssMuted, fontSize = 12.sp)
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sources) { source ->
                Row(Modifier.fillMaxWidth().background(AbyssPanel, RoundedCornerShape(12.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Uri.parse(source.url).host ?: source.url, color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(source.url, color = AbyssMuted, fontSize = 10.sp, maxLines = 1)
                    }
                    TextButton(onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(source.url)))
                    }) { Text("OPEN", color = AbyssCyan, fontSize = 10.sp) }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text("Note: saving a URL does not automatically import its films. Each site needs a permitted, accessible catalogue integration. DRM and access controls will not be bypassed.", color = AbyssMuted, fontSize = 10.sp, lineHeight = 15.sp)
    }
}
