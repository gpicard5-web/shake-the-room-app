package com.shaketheroomband.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.ZonedDateTime

/** The next show with a set start time, or one still running (3 hours). */
fun nextShow(shows: List<Show>): Show? {
    val cutoff = ZonedDateTime.now().minusHours(3)
    return shows.firstOrNull { it.startTime != null && it.start.isAfter(cutoff) }
}

/** "Next show in 3 days 4 hours 12 mins" banner for the top of the Shows list. */
@Composable
fun CountdownCard(show: Show, onTap: () -> Unit) {
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(show.id) {
        while (true) { now = ZonedDateTime.now(); delay(1000) }
    }
    val seconds = Duration.between(now, show.start).seconds
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF1C1C1E))
            .clickable(onClick = onTap).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (seconds > 0) {
            Text("NEXT SHOW IN", color = Pink, fontWeight = FontWeight.Black, fontSize = 12.sp, letterSpacing = 2.sp)
            val total = (seconds + 59) / 60 // round minutes up
            val d = total / 1440; val h = (total % 1440) / 60; val m = total % 60
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CountBox(d, if (d == 1L) "DAY" else "DAYS")
                CountBox(h, if (h == 1L) "HOUR" else "HOURS")
                CountBox(m, if (m == 1L) "MIN" else "MINS")
            }
        } else {
            Text("ON STAGE NOW!", color = Pink, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = 28.sp)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(show.displayVenue, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Text("${show.dayText.lowercase().replaceFirstChar { it.uppercase() }}, ${show.monthText} ${show.dayNumber} · ${show.location}",
                color = Color(0xFF9A9AA0))
        }
    }
}

@Composable
private fun RowScope.CountBox(value: Long, label: String) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Pink.copy(alpha = 0.15f))
            .border(1.dp, Pink.copy(alpha = 0.6f), RoundedCornerShape(14.dp)).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("$value", fontWeight = FontWeight.Black, fontSize = 40.sp, color = Color.White)
        Text(label, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color(0xFF9A9AA0))
    }
}
