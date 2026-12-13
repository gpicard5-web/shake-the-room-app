package com.shaketheroomband.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CalendarContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.LifecycleResumeEffect
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration

val Pink = Color(0xFFF00058)
private val Card = Color(0xFF1C1C1E)
private val Muted = Color(0xFF9A9AA0)

private val StrColors = darkColorScheme(
    primary = Pink, onPrimary = Color.White, secondary = Pink,
    background = Color.Black, surface = Color.Black, onBackground = Color.White, onSurface = Color.White,
    surfaceContainer = Color(0xFF121214), secondaryContainer = Pink.copy(alpha = 0.25f),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Screenshot mode: --es startTab band|alerts, --ez openFirstShow true
        val startTab = intent.getStringExtra("startTab") ?: "shows"
        val openFirst = intent.getBooleanExtra("openFirstShow", false)
        val requestsAlwaysOpen = intent.getBooleanExtra("requestsAlwaysOpen", false)
        setContent {
            MaterialTheme(colorScheme = StrColors) {
                App(startTab, openFirst, requestsAlwaysOpen)
            }
        }
    }
}

@Composable
fun App(startTab: String, openFirstShow: Boolean, requestsAlwaysOpen: Boolean = false) {
    val context = LocalContext.current
    val repo = remember { Repository(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var shows by remember { mutableStateOf(repo.cachedShows()?.shows ?: emptyList()) }
    var updatedAt by remember { mutableStateOf(repo.cachedShows()?.updatedAt) }
    var band by remember { mutableStateOf(repo.cachedBand() ?: BandInfo.fallback) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var tab by rememberSaveable { mutableStateOf(startTab) }
    var selected by remember { mutableStateOf<Show?>(null) }
    var autoOpened by remember { mutableStateOf(false) }

    val upcoming = Repository.upcoming(shows)

    suspend fun refresh() {
        loading = true
        try {
            val feed = withContext(Dispatchers.IO) { repo.fetchShows() }
            shows = feed.shows
            updatedAt = feed.updatedAt
            error = null
            withContext(Dispatchers.IO) { repo.fetchBand() }?.let { band = it }
        } catch (e: Exception) {
            error = if (shows.isEmpty()) "Couldn't load shows. Check your connection and pull to refresh."
            else "Showing saved shows. Couldn't reach the server."
        } finally {
            loading = false
            Alerts.syncReminders(context, Repository.upcoming(shows))
        }
    }

    LifecycleResumeEffect(Unit) {
        val job = scope.launch { refresh() }
        onPauseOrDispose { job.cancel() }
    }
    LaunchedEffect(upcoming.firstOrNull()?.id) {
        if (openFirstShow && !autoOpened && upcoming.isNotEmpty()) {
            selected = upcoming.first(); autoOpened = true
        }
    }

    BackHandler(enabled = selected != null) { selected = null }

    Scaffold(
        containerColor = Color.Black,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF121214)) {
                TabItem("shows", "Shows", Icons.Filled.MusicNote, tab) { tab = it; selected = null }
                TabItem("requests", "Requests", Icons.AutoMirrored.Filled.QueueMusic, tab) { tab = it; selected = null }
                TabItem("band", "The Band", Icons.Filled.Groups, tab) { tab = it; selected = null }
                TabItem("alerts", "Alerts", Icons.Filled.NotificationsActive, tab) { tab = it; selected = null }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            val show = selected
            when {
                show != null -> ShowDetail(show) { selected = null }
                tab == "band" -> BandScreen(band)
                tab == "requests" -> RequestsScreen(shows, requestsAlwaysOpen)
                tab == "alerts" -> AlertsScreen { scope.launch { Alerts.syncReminders(context, upcoming) } }
                else -> ShowsScreen(upcoming, loading, error, updatedAt,
                    onRefresh = { scope.launch { refresh() } }, onOpen = { selected = it })
            }
        }
    }
}

@Composable
private fun RowScope.TabItem(id: String, label: String, icon: ImageVector, current: String, onClick: (String) -> Unit) {
    NavigationBarItem(
        selected = current == id, onClick = { onClick(id) },
        icon = { Icon(icon, contentDescription = null) }, label = { Text(label) },
        colors = NavigationBarItemDefaults.colors(
            selectedIconColor = Pink, selectedTextColor = Pink,
            indicatorColor = Pink.copy(alpha = 0.2f),
            unselectedIconColor = Muted, unselectedTextColor = Muted,
        ),
    )
}

@Composable
fun Logo(modifier: Modifier = Modifier) {
    Image(
        painterResource(R.drawable.logo), contentDescription = "Shake The Room",
        contentScale = ContentScale.FillWidth, modifier = modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShowsScreen(shows: List<Show>, loading: Boolean, error: String?, updatedAt: String?,
                onRefresh: () -> Unit, onOpen: (Show) -> Unit) {
    val context = LocalContext.current
    var needsPermission by remember { mutableStateOf(!Alerts.permitted(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        needsPermission = !Alerts.permitted(context)
        Alerts.updateTopic(context)
    }
    PullToRefreshBox(isRefreshing = loading, onRefresh = onRefresh) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Logo(Modifier.padding(vertical = 8.dp)) }
            nextShow(shows)?.let { next -> item { CountdownCard(next) { onOpen(next) } } }
            if (needsPermission && Build.VERSION.SDK_INT >= 33) {
                item { EnableAlertsCard { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) } }
            }
            item { Text("Upcoming Shows", color = Muted, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 8.dp, start = 4.dp)) }
            if (shows.isEmpty() && !loading) {
                item {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No upcoming shows posted yet.", fontWeight = FontWeight.Bold)
                        Text("Turn on alerts and we'll let you know the moment one is added.",
                            color = Muted, textAlign = TextAlign.Center)
                    }
                }
            }
            items(shows, key = { it.id }) { ShowRow(it) { onOpen(it) } }
            item {
                Column(Modifier.padding(4.dp)) {
                    error?.let { Text(it, color = Muted, fontSize = 13.sp) }
                    updatedAt?.let { Text("Synced with shaketheroomband.com ${ago(it)}", color = Muted, fontSize = 13.sp) }
                }
            }
        }
    }
}

private fun ago(iso: String): String = runCatching {
    val mins = Duration.between(java.time.Instant.parse(iso), java.time.Instant.now()).toMinutes()
    when {
        mins < 1 -> "just now"
        mins < 60 -> "$mins min ago"
        mins < 1440 -> "${mins / 60} hr ago"
        else -> "${mins / 1440} days ago"
    }
}.getOrDefault("")

@Composable
fun EnableAlertsCard(onEnable: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.NotificationsActive, null, tint = Pink)
            Spacer(Modifier.width(8.dp))
            Text("Never miss a show", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
        Text("Get an alert when a new show is announced, plus a reminder on show day.", color = Muted)
        Button(onClick = onEnable, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Pink)) { Text("Turn On Alerts", fontWeight = FontWeight.Bold) }
    }
}

@Composable
fun ShowRow(show: Show, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Card).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(56.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.06f)).padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(show.monthText, color = Pink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text(show.dayNumber, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Text(show.dayText, color = Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(show.displayVenue, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Text(show.location, color = Muted)
            Text(show.timeText, color = Muted)
        }
        Icon(Icons.Filled.ChevronRight, null, tint = Muted)
    }
}

@Composable
fun ShowDetail(show: Show, onBack: () -> Unit) {
    val context = LocalContext.current
    fun open(i: Intent) = runCatching { context.startActivity(i) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text("${show.monthText} ${show.dayNumber}", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).padding(16.dp)) {
            Text(show.displayVenue, fontWeight = FontWeight.Bold, fontSize = 30.sp)
            Text(show.location, color = Muted, fontSize = 18.sp)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoLine("Date", show.longDate)
            InfoLine("Time", show.timeText)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card)) {
            if (show.venue != "TBD") ActionLine(Icons.Filled.Map, "Directions") {
                open(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode("${show.venue}, ${show.location}"))))
            }
            ActionLine(Icons.Filled.EditCalendar, "Add to Calendar") {
                val start = show.start
                val minutes = show.endTime?.let { e ->
                    val (eh, em) = e.split(":").map { it.toInt() }
                    val (sh, sm) = (show.startTime ?: "00:00").split(":").map { it.toInt() }
                    ((eh * 60 + em) - (sh * 60 + sm)).let { if (it <= 0) it + 1440 else it }
                } ?: 180
                open(Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                    .putExtra(CalendarContract.Events.TITLE, "Shake The Room @ ${show.displayVenue}")
                    .putExtra(CalendarContract.Events.EVENT_LOCATION, if (show.venue == "TBD") show.location else "${show.venue}, ${show.location}")
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start.toInstant().toEpochMilli())
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start.plusMinutes(minutes.toLong()).toInstant().toEpochMilli()))
            }
            ActionLine(Icons.Filled.Share, "Share with Friends") {
                val text = "Come see Shake The Room! ${show.longDate}, ${show.timeText} at ${show.displayVenue}, ${show.location}. ${Config.SHOWS_PAGE}"
                open(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
            }
            ActionLine(Icons.Filled.Language, "More Info") { open(Intent(Intent.ACTION_VIEW, Uri.parse(Config.SHOWS_PAGE))) }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f))
        Text(value, color = Muted)
    }
}

@Composable
private fun ActionLine(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Pink)
        Spacer(Modifier.width(14.dp))
        Text(label, color = Pink, fontSize = 17.sp)
    }
}

@Composable
fun BandScreen(band: BandInfo) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Logo(Modifier.padding(top = 8.dp))
        band.photoURL?.let {
            AsyncImage(model = it, contentDescription = "The band", contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)))
        }
        band.tagline?.let { Text(it, fontWeight = FontWeight.Bold, fontSize = 20.sp, textAlign = TextAlign.Center) }
        Text(band.bio, fontSize = 16.sp, lineHeight = 23.sp)
        band.links.forEach { link ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Card)
                .clickable { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link.url))) } }
                .padding(16.dp)) {
                Text(link.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = Muted)
            }
        }
    }
}

@Composable
fun AlertsScreen(onChanged: () -> Unit) {
    val context = LocalContext.current
    var permitted by remember { mutableStateOf(Alerts.permitted(context)) }
    var newShows by remember { mutableStateOf(Alerts.newShowAlerts(context)) }
    var dayBefore by remember { mutableStateOf(Alerts.dayBefore(context)) }
    var dayOf by remember { mutableStateOf(Alerts.dayOf(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permitted = Alerts.permitted(context); Alerts.updateTopic(context); onChanged()
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Alerts", fontWeight = FontWeight.SemiBold, fontSize = 17.sp,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        if (!permitted && Build.VERSION.SDK_INT >= 33) {
            EnableAlertsCard { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
        Text("Alert me when", color = Muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
        ToggleCard(listOf(Triple("New shows are announced", newShows) { v: Boolean ->
            newShows = v; Alerts.setNewShowAlerts(context, v) }))
        Text("Sent as soon as a show is added to shaketheroomband.com.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp))
        Text("Remind me about every show", color = Muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
        ToggleCard(listOf(
            Triple("The day before (6pm)", dayBefore) { v: Boolean -> dayBefore = v; Alerts.setDayBefore(context, v); onChanged() },
            Triple("On show day (noon)", dayOf) { v: Boolean -> dayOf = v; Alerts.setDayOf(context, v); onChanged() },
        ))
    }
}

@Composable
private fun ToggleCard(rows: List<Triple<String, Boolean, (Boolean) -> Unit>>) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card)) {
        rows.forEach { (label, value, onChange) ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), fontSize = 17.sp)
                Switch(checked = value, onCheckedChange = onChange,
                    colors = SwitchDefaults.colors(checkedTrackColor = Pink, checkedThumbColor = Color.White))
            }
        }
    }
}
