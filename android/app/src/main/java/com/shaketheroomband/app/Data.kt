package com.shaketheroomband.app

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object Config {
    /** Kept up to date by the show checker that reads shaketheroomband.com. */
    const val FEED_BASE = "https://raw.githubusercontent.com/gpicard5-web/shake-the-room-app/main/feed/"
    const val WEBSITE = "https://www.shaketheroomband.com"
    const val SHOWS_PAGE = "https://www.shaketheroomband.com/shows.html"
    const val NEW_SHOWS_TOPIC = "new-shows"
}

@Serializable
data class Show(
    val id: String,
    val date: String,
    val startTime: String? = null,
    val endTime: String? = null,
    val startsAt: String,
    val timeZone: String = "America/New_York",
    val venue: String,
    val location: String,
    val tbd: Boolean = false,
) {
    val start: ZonedDateTime
        get() = OffsetDateTime.parse(startsAt).atZoneSameInstant(ZoneId.of(timeZone))

    private fun fmt(p: String) = start.format(DateTimeFormatter.ofPattern(p, Locale.US))
    val monthText get() = fmt("MMM").uppercase()
    val dayNumber get() = fmt("d")
    val dayText get() = fmt("EEE").uppercase()
    val longDate get() = fmt("EEEE, MMMM d")
    val displayVenue get() = if (venue == "TBD") "Venue to be announced" else venue

    val timeText: String
        get() {
            val s = startTime ?: return "Time TBA"
            val e = endTime ?: return pretty(s)
            return "${pretty(s)} – ${pretty(e)}"
        }

    companion object {
        fun pretty(hhmm: String): String {
            val (h, m) = hhmm.split(":").map { it.toInt() }
            val suffix = if (h >= 12) "pm" else "am"
            val h12 = if (h % 12 == 0) 12 else h % 12
            return if (m == 0) "$h12$suffix" else "%d:%02d%s".format(h12, m, suffix)
        }
    }
}

@Serializable
data class ShowsFeed(val updatedAt: String, val shows: List<Show>)

@Serializable
data class BandLink(val title: String, val url: String)

@Serializable
data class BandInfo(
    val name: String,
    val tagline: String? = null,
    val bio: String,
    val photoURL: String? = null,
    val links: List<BandLink> = emptyList(),
) {
    companion object {
        val fallback = BandInfo(
            name = "Shake The Room",
            tagline = "Shaking up your playlist! Any decade, any genre, we make it rock!",
            bio = "Shake The Room delivers a supercharged mix of iconic hits from the 90s and 00s along with a sampling of classic party tracks. Our deep catalog contains an extensive variety of songs from the rock, pop & country genres which are delivered with a rock edge. Every performance is customized to fit the venue and connect with the crowd and our dynamic stage presence makes every STR show a one-of-a-kind experience!",
            photoURL = "https://www.shaketheroomband.com/images/bandpicnew.png",
            links = listOf(BandLink("Website", Config.WEBSITE)),
        )
    }
}

/** Downloads the feed, keeps a copy on disk for offline use. */
class Repository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private fun cache(name: String) = File(context.cacheDir, name)

    fun cachedShows(): ShowsFeed? = runCatching {
        json.decodeFromString<ShowsFeed>(cache("shows.json").readText())
    }.getOrNull()

    fun cachedBand(): BandInfo? = runCatching {
        json.decodeFromString<BandInfo>(cache("band.json").readText())
    }.getOrNull()

    /** Blocking; call from a background thread. */
    fun fetchShows(): ShowsFeed {
        val text = download(Config.FEED_BASE + "shows.json")
        val feed = json.decodeFromString<ShowsFeed>(text)
        cache("shows.json").writeText(text)
        return feed
    }

    fun fetchBand(): BandInfo? = runCatching {
        val text = download(Config.FEED_BASE + "band.json")
        json.decodeFromString<BandInfo>(text).also { cache("band.json").writeText(text) }
    }.getOrNull()

    private fun download(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 15000
        conn.useCaches = false
        try {
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().readText()
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        /** Shows that haven't finished (late shows count until morning). */
        fun upcoming(shows: List<Show>): List<Show> {
            val cutoff = ZonedDateTime.now().minusHours(8)
            return shows.filter { it.start.isAfter(cutoff) }.sortedBy { it.start }
        }
    }
}
