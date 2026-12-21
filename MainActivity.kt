package com.dreammate.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray

data class Story(val id: String, val title: String, val category: String, val about: String,
                 val cast: String, val opening: String)

private val Pink = Color(0xFFFF4D8D)
private val Purple = Color(0xFF7B2FF7)
private val Glow = Brush.linearGradient(listOf(Color(0xFFB0245F), Color(0xFF4B1D99)))

fun loadStories(c: Context): List<Story> {
    val a = JSONArray(c.assets.open("stories.json").bufferedReader().use { it.readText() })
    return List(a.length()) { i ->
        val o = a.getJSONObject(i)
        Story(o.getString("id"), o.getString("title"), o.getString("category"),
              o.getString("about"), o.getString("cast"), o.getString("opening"))
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val stories = loadStories(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Pink, secondary = Purple,
                background = Color.Black, surface = Color.Black)) {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.safeDrawingPadding()) { App(stories) }
                }
            }
        }
    }

    @Composable
    fun App(stories: List<Story>) {
        val prefs = remember { getSharedPreferences("dreammate", MODE_PRIVATE) }
        var name by remember { mutableStateOf(prefs.getString("name", "") ?: "") }
        var openId by rememberSaveable { mutableStateOf<String?>(null) }
        val story = stories.find { it.id == openId }
        when {
            name.isBlank() -> NameScreen { name = it; prefs.edit().putString("name", it).apply() }
            story != null -> {
                BackHandler { openId = null }
                Chat(story, name) { openId = null }
            }
            else -> Home(stories) { openId = it }
        }
    }

    @Composable
    fun NameScreen(done: (String) -> Unit) {
        var text by rememberSaveable { mutableStateOf("") }
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text("DREAMMATE", fontSize = 34.sp, fontWeight = FontWeight.Black, color = Pink)
            Text("What should the characters call you?", Modifier.padding(vertical = 16.dp))
            OutlinedTextField(text, { text = it.take(30) }, Modifier.fillMaxWidth(), singleLine = true)
            Button({ done(text.trim()) }, Modifier.padding(top = 16.dp), enabled = text.isNotBlank()) {
                Text("Start reading")
            }
        }
    }

    @Composable
    fun Home(stories: List<Story>, open: (String) -> Unit) {
        val prefs = remember { getSharedPreferences("dreammate", MODE_PRIVATE) }
        var query by rememberSaveable { mutableStateOf("") }
        var filter by rememberSaveable { mutableStateOf("All") }
        var favs by remember { mutableStateOf(prefs.getStringSet("favs", emptySet())!!.toSet()) }
        var adult by remember { mutableStateOf(prefs.getBoolean("adult", false)) }
        if (filter == "18+ Romance" && !adult) AlertDialog(
            onDismissRequest = { filter = "All" },
            title = { Text("Are you 18 or older?") },
            confirmButton = { TextButton({ adult = true; prefs.edit().putBoolean("adult", true).apply() }) { Text("Yes, I am 18+") } },
            dismissButton = { TextButton({ filter = "All" }) { Text("No") } })
        val filters = listOf("All", "Favorites") + stories.map { it.category }.distinct()
        val shown = stories.filter {
            it.title.contains(query, true) && (adult || it.category != "18+ Romance") &&
                (filter == "All" || (filter == "Favorites" && it.id in favs) || it.category == filter)
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text("DREAMMATE", fontSize = 28.sp, fontWeight = FontWeight.Black, color = Pink)
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("Search stories") })
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filters) { f -> FilterChip(filter == f, { filter = f }, { Text(f) }) }
            }
            if (shown.isEmpty()) Text("No stories here yet. Try another filter.", Modifier.padding(16.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(shown, key = { it.id }) { s ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Glow)
                        .clickable { open(s.id) }.padding(16.dp)) {
                        Text(s.title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(s.about)
                        TextButton({
                            favs = if (s.id in favs) favs - s.id else favs + s.id
                            prefs.edit().putStringSet("favs", favs).apply()
                        }) { Text(if (s.id in favs) "♥ Saved" else "♡ Save", color = Color.White) }
                    }
                }
            }
        }
    }

    @Composable
    fun Chat(story: Story, name: String, back: () -> Unit) {
        val prefs = remember { getSharedPreferences("dreammate", MODE_PRIVATE) }
        var sent by remember(story.id) {
            val a = JSONArray(prefs.getString("chat_${story.id}", "[]"))
            mutableStateOf(List(a.length()) { a.getString(it) })
        }
        var text by rememberSaveable(story.id) { mutableStateOf("") }
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            TextButton(back) { Text("Back") }
            Text(story.title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(story.cast, color = Pink, fontSize = 13.sp)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(story.opening.replace("{user}", name).split("\n")) { line ->
                    Text(line, fontStyle = if (line.contains(": \"")) FontStyle.Normal else FontStyle.Italic)
                }
                items(sent) { m ->
                    Box(Modifier.fillMaxWidth().padding(start = 48.dp)) {
                        Text(m, Modifier.clip(RoundedCornerShape(16.dp)).background(Glow).padding(12.dp))
                    }
                }
            }
            Text("AI replies are not connected yet. Your messages are saved on this phone.",
                fontSize = 12.sp, color = Color.Gray)
            Row {
                OutlinedTextField(text, { text = it }, Modifier.weight(1f))
                TextButton({
                    sent = sent + text.trim()
                    text = ""
                    prefs.edit().putString("chat_${story.id}", JSONArray(sent).toString()).apply()
                }, enabled = text.isNotBlank()) { Text("Send") }
            }
        }
    }
}
