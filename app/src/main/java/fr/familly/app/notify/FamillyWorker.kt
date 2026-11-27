package fr.familly.app.notify

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import fr.familly.app.calendar.DeviceCalendars
import fr.familly.app.data.FamilyRepository
import fr.familly.app.data.toFamily
import fr.familly.app.domain.Recurrences
import fr.familly.app.model.Family
import fr.familly.app.model.Role
import fr.familly.app.widget.FamillyWidget
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Travail en tâche de fond, toutes les 15 minutes environ (minimum imposé par Android) :
 *  1. recopie les agendas Google partagés par ce téléphone ;
 *  2. recopie les agendas de l'appli vers Google Agenda (si activé) ;
 *  3. programme les rappels d'événements ;
 *  4. prévient des nouveautés ajoutées par les autres membres ;
 *  5. envoie les rappels du jour (résumé, anniversaires, tâches, décongélation) ;
 *  6. met à jour le widget.
 * Pas de serveur : c'est ce travail qui produit toutes les notifications.
 */
class FamillyWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val user = FirebaseAuth.getInstance().currentUser ?: return Result.success()
        val db = FirebaseFirestore.getInstance()
        val fid = runCatching { db.document("users/${user.uid}").get().await().getString("familyId") }.getOrNull()
            ?: return Result.success()
        val family = runCatching { db.document("families/$fid").get().await().toFamily() }.getOrNull()
            ?: return Result.success()
        val me = family.members[user.uid] ?: return Result.success()
        val repo = FamilyRepository(fid, user.uid, me.role)
        val ctx = applicationContext
        val prefs = Prefs(ctx)
        val runStart = System.currentTimeMillis()

        runCatching { DeviceCalendars.importShared(ctx, repo) }

        val calendars = runCatching { repo.calendarsOnce() }.getOrDefault(emptyList())
        val events = runCatching { repo.eventsOnce() }.getOrDefault(emptyList())

        runCatching { DeviceCalendars.exportMirror(ctx, calendars, events) }

        // Rappels : seulement les agendas de l'appli (Google prévient déjà son propriétaire), hors agendas coupés.
        val appCalendarIds = calendars.filter { !it.isGoogle }.map { it.id }.toSet() - prefs.mutedCalendarIds
        val upcoming = Recurrences.occurrencesAll(
            events.filter { it.calendarId in appCalendarIds }, runStart, runStart + 48 * 3600_000L,
        )
        runCatching { Notifier.scheduleReminders(ctx, upcoming) }

        val last = prefs.lastCheck
        if (last > 0) {
            runCatching { notifyNewItems(repo, family, last) }
            runCatching { notifyNewEvents(family, events.filter { it.createdAt > last && it.createdBy != user.uid && it.source == "app" }, calendars.associate { it.id to it.name }) }
        }
        prefs.lastCheck = runStart

        runCatching { dailyNotifications(repo, user.uid, me.role, events) }

        runCatching { FamillyWidget.refresh(ctx) }
        return Result.success()
    }

    private suspend fun notifyNewItems(repo: FamilyRepository, family: Family, since: Long) {
        val prefs = Prefs(applicationContext)
        if (!prefs.isEnabled(Prefs.Notif.SHOPPING)) return
        for (list in repo.listsOnce()) {
            val added = repo.itemsOnce(list.id).filter { it.addedAt > since && it.addedBy != repo.uid && !it.checked }
            if (added.isEmpty()) continue
            val who = added.map { family.member(it.addedBy)?.name ?: "Quelqu'un" }.distinct().joinToString(" et ")
            val n = added.size
            val title = "$who a ajouté $n article${if (n > 1) "s" else ""} à « ${list.name} »"
            val text = added.take(6).joinToString(", ") { it.text } + if (n > 6) "…" else ""
            Notifier.show(applicationContext, Channel.FAMILY, ("items" + list.id).hashCode(), title, text, "list/${list.id}")
        }
    }

    private fun notifyNewEvents(family: Family, created: List<fr.familly.app.model.CalendarEvent>, calNames: Map<String, String>) {
        if (created.isEmpty() || !Prefs(applicationContext).isEnabled(Prefs.Notif.NEW_EVENTS)) return
        for (e in created.take(5)) {
            val who = family.member(e.createdBy)?.name ?: "Quelqu'un"
            val day = java.time.Instant.ofEpochMilli(e.start).atZone(ZoneId.systemDefault()).toLocalDate()
            val text = "${fr.familly.app.ui.Formats.dayLong(day)}${if (e.allDay) "" else " à " + Notifier.time(e.start)} · ${calNames[e.calendarId].orEmpty()}"
            Notifier.show(applicationContext, Channel.FAMILY, ("ev" + e.id).hashCode(), "$who a ajouté : ${e.title}", text, "agenda")
        }
    }

    private suspend fun dailyNotifications(repo: FamilyRepository, uid: String, role: Role, events: List<fr.familly.app.model.CalendarEvent>) {
        val ctx = applicationContext
        val prefs = Prefs(ctx)
        val today = LocalDate.now()
        val todayKey = today.toString()
        val now = LocalTime.now()
        val zone = ZoneId.systemDefault()

        // ----- Matin (à partir de 7 h 30) -----
        if (now.isAfter(LocalTime.of(7, 30)) && prefs.dailyDone("morning") != todayKey) {
            prefs.setDailyDone("morning", todayKey)

            if (prefs.isEnabled(Prefs.Notif.DAILY_DIGEST)) {
                val from = today.atStartOfDay(zone).toInstant().toEpochMilli()
                val occ = Recurrences.occurrencesAll(events, from, from + 86_400_000)
                val meals = repo.mealsOnce(todayKey, todayKey)
                if (occ.isNotEmpty() || meals.isNotEmpty()) {
                    val lines = occ.take(6).map { (if (it.event.allDay) "Journée" else Notifier.time(it.start)) + "  " + it.event.title } +
                        meals.sortedBy { it.slot.ordinal }.map { "${it.slot.label} : ${it.title}" }
                    Notifier.show(ctx, Channel.DAILY, 1001, "Aujourd'hui",
                        "${occ.size} événement${if (occ.size > 1) "s" else ""}" + if (meals.isNotEmpty()) " · repas prévus" else "",
                        "home", lines.joinToString("\n"))
                }
            }

            if (prefs.isEnabled(Prefs.Notif.BIRTHDAYS)) {
                for (b in repo.birthdaysOnce()) {
                    val next = Recurrences.nextBirthday(b.day, b.month, today)
                    val days = java.time.temporal.ChronoUnit.DAYS.between(today, next)
                    val age = if (b.year > 0) " (${next.year - b.year} ans)" else ""
                    // La personne fêtée n'est pas prévenue de son propre anniversaire J-7 (surprise).
                    if (days == 7L && b.memberUid != uid) {
                        Notifier.show(ctx, Channel.BIRTHDAYS, ("b7" + b.id).hashCode(), "Dans 7 jours : ${b.name}$age",
                            "Pense au cadeau ! Les idées sont notées dans l'appli.", "birthday/${b.id}")
                    } else if (days == 0L) {
                        val title = if (b.memberUid == uid) "Joyeux anniversaire ! 🎂" else "C'est l'anniversaire de ${b.name}$age 🎂"
                        Notifier.show(ctx, Channel.BIRTHDAYS, ("b0" + b.id).hashCode(), title, "Une petite attention fera plaisir.", "birthday/${b.id}")
                    }
                }
            }

            if (prefs.isEnabled(Prefs.Notif.CHORES)) {
                val mine = repo.choresOnce().filter { it.assignedTo == uid && FamilyRepository.choreIsDue(it, today) }
                if (mine.isNotEmpty()) {
                    Notifier.show(ctx, Channel.DAILY, 1002, "Tes tâches du jour",
                        mine.joinToString(", ") { it.title }, "chores")
                }
            }
        }

        // ----- Soir (à partir de 18 h) : décongeler pour demain -----
        if (now.isAfter(LocalTime.of(18, 0)) && prefs.dailyDone("evening") != todayKey) {
            prefs.setDailyDone("evening", todayKey)
            if (prefs.isEnabled(Prefs.Notif.MEALS)) {
                val tomorrow = today.plusDays(1).toString()
                val meals = repo.mealsOnce(tomorrow, tomorrow).filter { it.recipeId.isNotEmpty() }
                val thaw = meals.mapNotNull { m -> repo.recipe(m.recipeId)?.takeIf { it.needsThaw }?.let { m to it } }
                if (thaw.isNotEmpty() && role == Role.PARENT) {
                    Notifier.show(ctx, Channel.DAILY, 1003, "Penser à décongeler pour demain",
                        thaw.joinToString(", ") { (m, r) -> "${r.title} (${m.slot.label.lowercase()})" }, "meals")
                }
            }
        }
    }

    companion object {
        private const val PERIODIC = "familly_periodic"
        private const val NOW = "familly_now"

        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<FamillyWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun runNow(ctx: Context) {
            WorkManager.getInstance(ctx).enqueueUniqueWork(
                NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<FamillyWorker>().build(),
            )
        }
    }
}
