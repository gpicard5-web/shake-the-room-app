package com.shaketheroomband.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * Two kinds of notifications:
 *  - "New show" alerts are pushes from the show checker via Firebase,
 *    turned on and off by subscribing to a topic.
 *  - Show reminders are scheduled on the phone with WorkManager and
 *    rescheduled whenever the show list changes.
 */
object Alerts {
    const val CHANNEL_NEW = "new_shows"
    const val CHANNEL_REMIND = "reminders"
    private const val PREFS = "alerts"
    private const val REMINDER_TAG = "show-reminder"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun newShowAlerts(c: Context) = prefs(c).getBoolean("newShowAlerts", true)
    fun dayBefore(c: Context) = prefs(c).getBoolean("dayBefore", false)
    fun dayOf(c: Context) = prefs(c).getBoolean("dayOf", true)

    fun setNewShowAlerts(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("newShowAlerts", on).apply()
        updateTopic(c)
    }
    fun setDayBefore(c: Context, on: Boolean) = prefs(c).edit().putBoolean("dayBefore", on).apply()
    fun setDayOf(c: Context, on: Boolean) = prefs(c).edit().putBoolean("dayOf", on).apply()

    fun permitted(c: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun createChannels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_NEW, "New shows", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CHANNEL_REMIND, "Show reminders", NotificationManager.IMPORTANCE_DEFAULT))
    }

    fun updateTopic(c: Context) {
        if (FirebaseApp.getApps(c).isEmpty()) return
        val fm = FirebaseMessaging.getInstance()
        if (newShowAlerts(c)) fm.subscribeToTopic(Config.NEW_SHOWS_TOPIC)
        else fm.unsubscribeFromTopic(Config.NEW_SHOWS_TOPIC)
    }

    /** Replaces all scheduled reminders with ones for these shows. */
    fun syncReminders(c: Context, shows: List<Show>) {
        val wm = WorkManager.getInstance(c)
        wm.cancelAllWorkByTag(REMINDER_TAG)
        val now = ZonedDateTime.now()
        for (show in shows) {
            val day = show.start.toLocalDate().atStartOfDay(show.start.zone)
            val body = "${show.displayVenue}, ${show.location} · ${show.timeText}"
            if (dayBefore(c)) schedule(wm, show, "before", day.minusDays(1).withHour(18), "Tomorrow: Shake The Room", body, now)
            if (dayOf(c)) schedule(wm, show, "dayof", day.withHour(12), "Shake The Room plays tonight!", body, now)
        }
    }

    private fun schedule(wm: WorkManager, show: Show, kind: String, at: ZonedDateTime,
                         title: String, body: String, now: ZonedDateTime) {
        if (!at.isAfter(now)) return
        val req = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(Duration.between(now, at).toMillis(), TimeUnit.MILLISECONDS)
            .setInputData(workDataOf("title" to title, "body" to body, "id" to "${kind}-${show.id}"))
            .addTag(REMINDER_TAG)
            .build()
        wm.enqueueUniqueWork("remind-$kind-${show.id}", ExistingWorkPolicy.REPLACE, req)
    }

    fun post(c: Context, channel: String, id: Int, title: String, body: String) {
        if (!permitted(c)) return
        val open = PendingIntent.getActivity(
            c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(c, channel)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setColor(ContextCompat.getColor(c, R.color.brand_pink))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(c).notify(id, n) } catch (_: SecurityException) {}
    }

    /** Refreshes shows every few hours so reminders stay current. */
    fun schedulePeriodicRefresh(c: Context) {
        val req = PeriodicWorkRequestBuilder<RefreshWorker>(6, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(c).enqueueUniquePeriodicWork("refresh", ExistingPeriodicWorkPolicy.KEEP, req)
    }
}

class ReminderWorker(c: Context, p: WorkerParameters) : Worker(c, p) {
    override fun doWork(): Result {
        val d = inputData
        Alerts.post(applicationContext, Alerts.CHANNEL_REMIND, (d.getString("id") ?: "").hashCode(),
            d.getString("title") ?: "", d.getString("body") ?: "")
        return Result.success()
    }
}

class RefreshWorker(c: Context, p: WorkerParameters) : Worker(c, p) {
    override fun doWork(): Result = try {
        val feed = Repository(applicationContext).fetchShows()
        Alerts.syncReminders(applicationContext, Repository.upcoming(feed.shows))
        Result.success()
    } catch (e: Exception) {
        Result.retry()
    }
}

/** Shows "new show" pushes while the app is open (Android shows them itself otherwise). */
class PushService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        val n = message.notification ?: return
        Alerts.post(this, Alerts.CHANNEL_NEW, message.messageId.hashCode(), n.title ?: "", n.body ?: "")
    }

    override fun onNewToken(token: String) {
        Alerts.updateTopic(this)
    }
}
