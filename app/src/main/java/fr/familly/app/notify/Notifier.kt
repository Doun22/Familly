package fr.familly.app.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import fr.familly.app.MainActivity
import fr.familly.app.R
import fr.familly.app.model.EventOccurrence
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Canaux de notification : chacun peut être coupé dans les réglages Android ou dans l'appli. */
enum class Channel(val id: String, val label: String, val importance: Int) {
    REMINDERS("reminders", "Rappels d'événements", NotificationManager.IMPORTANCE_HIGH),
    FAMILY("family", "Activité de la famille", NotificationManager.IMPORTANCE_DEFAULT),
    BIRTHDAYS("birthdays", "Anniversaires", NotificationManager.IMPORTANCE_DEFAULT),
    DAILY("daily", "Résumé et rappels du jour", NotificationManager.IMPORTANCE_DEFAULT),
}

object Notifier {

    const val EXTRA_ROUTE = "route"

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        Channel.entries.forEach { nm.createNotificationChannel(NotificationChannel(it.id, it.label, it.importance)) }
    }

    fun canNotify(ctx: Context) =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openApp(ctx: Context, route: String, code: Int): PendingIntent {
        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_ROUTE, route)
        }
        return PendingIntent.getActivity(ctx, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun show(ctx: Context, channel: Channel, id: Int, title: String, text: String, route: String, bigText: String? = null) {
        if (!canNotify(ctx)) return
        val n = NotificationCompat.Builder(ctx, channel.id)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText ?: text))
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx, route, id))
            .setColor(0xFF3F51B5.toInt())
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(id, n)
        } catch (_: SecurityException) {
            // Permission retirée entre-temps : rien à faire.
        }
    }

    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.FRENCH)
    fun time(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(timeFmt)

    // ---------- Rappels d'événements (AlarmManager) ----------

    private fun reminderCode(o: EventOccurrence) = (o.event.id + "@" + o.start).hashCode()

    /** Programme les rappels des prochaines 48 h et annule ceux qui n'ont plus lieu d'être. */
    fun scheduleReminders(ctx: Context, occurrences: List<EventOccurrence>) {
        val prefs = Prefs(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        val now = System.currentTimeMillis()
        val wanted = mutableMapOf<Int, Pair<Long, EventOccurrence>>()
        if (prefs.isEnabled(Prefs.Notif.EVENT_REMINDERS)) {
            for (o in occurrences) {
                if (o.event.reminderMinutes < 0) continue
                val at = o.start - o.event.reminderMinutes * 60_000L
                if (at > now) wanted[reminderCode(o)] = at to o
            }
        }
        // Annulation des anciens
        for (code in prefs.scheduledReminderCodes.mapNotNull { it.toIntOrNull() }) {
            if (code !in wanted) am.cancel(reminderIntent(ctx, code, null))
        }
        for ((code, pair) in wanted) {
            val (at, o) = pair
            val pi = reminderIntent(ctx, code, o)
            val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
        prefs.scheduledReminderCodes = wanted.keys.map { it.toString() }.toSet()
    }

    private fun reminderIntent(ctx: Context, code: Int, o: EventOccurrence?): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).apply {
            action = "fr.familly.app.REMINDER"
            if (o != null) {
                putExtra("title", o.event.title)
                putExtra("start", o.start)
                putExtra("allDay", o.event.allDay)
                putExtra("location", o.event.location)
            }
            putExtra("code", code)
        }
        return PendingIntent.getBroadcast(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: return
        val start = intent.getLongExtra("start", 0)
        val allDay = intent.getBooleanExtra("allDay", false)
        val location = intent.getStringExtra("location").orEmpty()
        val whenText = if (allDay) "Aujourd'hui" else "À ${Notifier.time(start)}"
        val text = if (location.isBlank()) whenText else "$whenText · $location"
        Notifier.show(context, Channel.REMINDERS, intent.getIntExtra("code", title.hashCode()), title, text, "agenda")
    }
}

/** Après un redémarrage, les alarmes sont perdues : on relance la synchro qui les reprogramme. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            FamillyWorker.runNow(context)
        }
    }
}
