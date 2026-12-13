package com.shaketheroomband.app

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.ZonedDateTime
import java.util.UUID

@Serializable
data class Song(val artist: String = "", val title: String, val display: String,
                val categories: List<String> = emptyList(), val era: String? = null)

@Serializable
data class SongFilter(val id: String, val label: String)

@Serializable
data class SongsFeed(val filters: List<SongFilter> = emptyList(), val songs: List<Song> = emptyList())

/** When the show ends, allowing for sets that run past midnight. */
val Show.end: ZonedDateTime
    get() {
        val s = startTime; val e = endTime
        if (s == null || e == null) return start.plusHours(4)
        fun mins(t: String) = t.split(":").map { it.toInt() }.let { it[0] * 60 + it[1] }
        var len = mins(e) - mins(s)
        if (len <= 0) len += 1440
        return start.plusMinutes(len.toLong())
    }

/** Requests open an hour before a show and close when it ends (same as the website). */
fun Show.requestsOpen(now: ZonedDateTime = ZonedDateTime.now()) =
    startTime != null && !now.isBefore(start.minusHours(1)) && now.isBefore(end)

object SongRepo {
    private val json = Json { ignoreUnknownKeys = true }
    private const val REQUEST_URL = "https://www.shaketheroomband.com/scripts/request-song.php"

    fun cached(c: Context): SongsFeed? = runCatching {
        json.decodeFromString<SongsFeed>(File(c.cacheDir, "songs.json").readText())
    }.getOrNull()

    /** Blocking. */
    fun fetch(c: Context): SongsFeed {
        val conn = URL(Config.FEED_BASE + "songs.json").openConnection() as HttpURLConnection
        conn.useCaches = false; conn.connectTimeout = 15000; conn.readTimeout = 15000
        try {
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            val text = conn.inputStream.bufferedReader().readText()
            return json.decodeFromString<SongsFeed>(text).also { File(c.cacheDir, "songs.json").writeText(text) }
        } finally { conn.disconnect() }
    }

    /**
     * Sends a request through the website's request script, which forwards
     * it to the band's private Discord channel. Blocking.
     * Returns (ok, message).
     */
    fun send(song: String, name: String): Pair<Boolean, String> {
        val boundary = "STR-" + UUID.randomUUID()
        val body = buildString {
            for ((k, v) in listOf("name" to name.take(40), "website" to "", "song" to song)) {
                append("--$boundary\r\nContent-Disposition: form-data; name=\"$k\"\r\n\r\n$v\r\n")
            }
            append("--$boundary--\r\n")
        }.toByteArray()
        val conn = URL(REQUEST_URL).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"; conn.doOutput = true
        conn.connectTimeout = 20000; conn.readTimeout = 20000
        conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        conn.setRequestProperty("X-Requested-With", "ShakeTheRoomApp/Android")
        try {
            conn.outputStream.use { it.write(body) }
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.readText().orEmpty()
            return runCatching {
                val obj = json.parseToJsonElement(text).jsonObject
                (obj["ok"]?.jsonPrimitive?.booleanOrNull ?: false) to (obj["message"]?.jsonPrimitive?.content ?: "")
            }.getOrDefault(false to "Something went wrong.")
        } finally { conn.disconnect() }
    }
}

@Composable
fun RequestsScreen(shows: List<Show>, alwaysOpen: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("requests", Context.MODE_PRIVATE) }
    var feed by remember { mutableStateOf(SongRepo.cached(context)) }
    var filter by remember { mutableStateOf("all") }
    var search by remember { mutableStateOf("") }
    var name by remember { mutableStateOf(prefs.getString("name", "") ?: "") }
    var sent by remember { mutableStateOf(setOf<String>()) }
    var sending by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var now by remember { mutableStateOf(ZonedDateTime.now()) }

    LaunchedEffect(Unit) {
        runCatching { withContext(Dispatchers.IO) { SongRepo.fetch(context) } }.onSuccess { feed = it }
        while (true) { delay(30_000); now = ZonedDateTime.now() }
    }

    val upcoming = Repository.upcoming(shows)
    val live = if (alwaysOpen) upcoming.firstOrNull() else shows.firstOrNull { it.requestsOpen(now) }
    val all = feed?.songs.orEmpty()
    val q = search.trim().lowercase()
    val list = when {
        q.isNotEmpty() -> all.filter { it.display.lowercase().contains(q) }
        filter == "all" -> all.filter { "additional" !in it.categories }
        else -> all.filter { filter in it.categories }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Song Requests", fontWeight = FontWeight.SemiBold, fontSize = 17.sp,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF1C1C1E)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (live != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.MusicNote, null, tint = Pink); Spacer(Modifier.width(8.dp))
                        Text("Requests are open!", color = Pink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                    Text("We're playing ${live.displayVenue} tonight. Hear something you want to hear? Tap Request and it goes straight to the band. No promises, but we'll do our best!")
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Schedule, null); Spacer(Modifier.width(8.dp))
                        Text("Requests open at showtime", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                    val next = upcoming.firstOrNull { it.startTime != null }
                    Text(if (next != null) "Request buttons appear an hour before each show. Next up: ${next.displayVenue}, ${next.longDate} at ${Show.pretty(next.startTime!!)}."
                         else "Request buttons appear an hour before each show. Until then, browse the songlist.",
                        color = Color(0xFF9A9AA0))
                }
            }
        }
        if (live != null) item {
            OutlinedTextField(value = name, onValueChange = { name = it.take(40); prefs.edit().putString("name", name).apply() },
                label = { Text("Your name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            status?.let { (text, ok) -> Text(text, color = if (ok) Pink else Color(0xFFFF453A), modifier = Modifier.padding(top = 6.dp)) }
        }
        item {
            OutlinedTextField(value = search, onValueChange = { search = it }, singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                placeholder = { Text("Search songs or artists") }, modifier = Modifier.fillMaxWidth())
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(feed?.filters?.ifEmpty { null } ?: listOf(SongFilter("all", "All"))) { f ->
                    Text(f.label, fontWeight = FontWeight.SemiBold, color = Color.White,
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .background(if (filter == f.id) Pink else Color.White.copy(alpha = 0.08f))
                            .clickable { filter = f.id }.padding(horizontal = 14.dp, vertical = 8.dp))
                }
            }
        }
        item { Text("${list.size} ${if (list.size == 1) "song" else "songs"}", color = Color(0xFF9A9AA0), fontSize = 13.sp) }
        if (filter == "additional" && q.isEmpty()) item {
            Text("Not played regularly, but these have all been in our setlist over the years and occasionally make an appearance!",
                color = Color(0xFF9A9AA0), fontSize = 13.sp)
        }
        items(list, key = { it.display + it.categories.joinToString() }) { song ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF1C1C1E)).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(song.title, fontWeight = FontWeight.SemiBold)
                    if (song.artist.isNotEmpty()) Text(song.artist, color = Color(0xFF9A9AA0), fontSize = 14.sp)
                }
                if (live != null) {
                    when {
                        song.display in sent -> Text("Sent ✓", color = Color(0xFF9A9AA0), fontWeight = FontWeight.Bold)
                        sending == song.display -> CircularProgressIndicator(Modifier.size(22.dp), color = Pink, strokeWidth = 2.dp)
                        else -> Button(
                            onClick = {
                                sending = song.display
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        runCatching { SongRepo.send(song.display, name) }.getOrNull()
                                    }
                                    status = when {
                                        result == null -> "No connection. Please try again." to false
                                        result.first -> { sent = sent + song.display; "✓ ${result.second} Thanks!" to true }
                                        else -> result.second.ifEmpty { "That did not go through." } to false
                                    }
                                    sending = null
                                }
                            },
                            enabled = sending == null,
                            colors = ButtonDefaults.buttonColors(containerColor = Pink),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        ) { Text("Request", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}
