package fr.familly.app.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.google.firebase.firestore.FirebaseFirestore
import fr.familly.app.data.FamilyRepository
import fr.familly.app.data.toEvent
import fr.familly.app.data.toMap
import fr.familly.app.domain.Recurrences
import fr.familly.app.model.CalendarEvent
import fr.familly.app.model.FamilyCalendar
import fr.familly.app.notify.Prefs
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone

/** Un agenda présent sur le téléphone (en général synchronisé avec un compte Google). */
data class DeviceCalendar(
    val id: Long,
    val name: String,
    val account: String,
    val color: Long,
    val writable: Boolean,
)

/**
 * Pont avec les agendas du téléphone (CalendarContract).
 *
 * Sens Google -> Familly : Android synchronise déjà les agendas Google du compte sur le téléphone.
 * On lit donc directement ces agendas, sans clé d'API ni validation Google, et on recopie leurs
 * événements dans l'agenda familial correspondant.
 *
 * Sens Familly -> Google : on recopie les événements des agendas de l'appli dans un agenda Google
 * choisi par l'utilisateur ; Android le synchronise ensuite vers Google Agenda (web, autres appareils).
 */
object DeviceCalendars {

    const val GOOGLE_ACCOUNT_TYPE = "com.google"
    private const val IMPORT_PAST_DAYS = 30L
    private const val IMPORT_FUTURE_DAYS = 365L

    fun canRead(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun canWrite(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun list(ctx: Context): List<DeviceCalendar> {
        if (!canRead(ctx)) return emptyList()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.ACCOUNT_TYPE,
        )
        val out = mutableListOf<DeviceCalendar>()
        ctx.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, projection, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(5) != GOOGLE_ACCOUNT_TYPE) continue
                out += DeviceCalendar(
                    id = c.getLong(0),
                    name = c.getString(1).orEmpty(),
                    account = c.getString(2).orEmpty(),
                    color = c.getInt(3).toLong() or 0xFF000000,
                    writable = c.getInt(4) >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR,
                )
            }
        }
        return out.sortedWith(compareBy({ it.account }, { it.name }))
    }

    private data class Instance(
        val eventId: Long, val begin: Long, val end: Long, val title: String,
        val allDay: Boolean, val location: String, val description: String,
    )

    private fun instances(ctx: Context, calendarId: Long, from: Long, to: Long): List<Instance> {
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from); ContentUris.appendId(it, to)
        }.build()
        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
            CalendarContract.Instances.TITLE, CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.DESCRIPTION,
        )
        val out = mutableListOf<Instance>()
        ctx.contentResolver.query(
            uri, projection, "${CalendarContract.Instances.CALENDAR_ID} = ?", arrayOf(calendarId.toString()), null,
        )?.use { c ->
            while (c.moveToNext()) {
                out += Instance(
                    c.getLong(0), c.getLong(1), c.getLong(2), c.getString(3).orEmpty(),
                    c.getInt(4) == 1, c.getString(5).orEmpty(), c.getString(6).orEmpty(),
                )
            }
        }
        return out
    }

    /** Les journées entières sont stockées par Android à minuit UTC : on les ramène à minuit local. */
    private fun utcMidnightToLocal(ms: Long): Long =
        Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun localMidnightToUtc(ms: Long): Long =
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
            .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    /**
     * Recopie dans Firestore les événements des agendas Google partagés par CE téléphone.
     * Ne fait que des écritures sur les différences.
     */
    suspend fun importShared(ctx: Context, repo: FamilyRepository) {
        if (!canRead(ctx)) return
        val mine = repo.calendarsOnce().filter { it.isGoogle && it.ownerUid == repo.uid }
        if (mine.isEmpty()) return
        val now = System.currentTimeMillis()
        val from = now - IMPORT_PAST_DAYS * 86_400_000
        val to = now + IMPORT_FUTURE_DAYS * 86_400_000
        val db = FirebaseFirestore.getInstance()
        for (cal in mine) {
            val wanted = instances(ctx, cal.deviceCalendarId, from, to).associate { inst ->
                val start = if (inst.allDay) utcMidnightToLocal(inst.begin) else inst.begin
                val end = if (inst.allDay) utcMidnightToLocal(inst.end) else inst.end
                val id = "g_${cal.id}_${inst.eventId}_${inst.begin}"
                id to CalendarEvent(
                    id = id, calendarId = cal.id, title = inst.title.ifBlank { "(Sans titre)" }, start = start, end = end,
                    allDay = inst.allDay, location = inst.location, notes = inst.description.take(2000),
                    reminderMinutes = -1, createdBy = repo.uid, childAccess = cal.childAccess, source = "google",
                )
            }
            val existing = repo.eventsRef.whereEqualTo("calendarId", cal.id).get().await().documents
                .associate { it.id to it.toEvent() }
            val toWrite = wanted.filter { (id, e) ->
                val old = existing[id]
                old == null || old.copy(createdAt = 0, updatedAt = 0) != e
            }
            val toDelete = existing.keys - wanted.keys
            val ops = toWrite.map { (id, e) -> { b: com.google.firebase.firestore.WriteBatch ->
                b.set(repo.eventsRef.document(id), e.copy(createdAt = now, updatedAt = now).toMap()); Unit } } +
                toDelete.map { id -> { b: com.google.firebase.firestore.WriteBatch -> b.delete(repo.eventsRef.document(id)); Unit } }
            ops.chunked(400).forEach { chunk ->
                val b = db.batch(); chunk.forEach { it(b) }; b.commit().await()
            }
        }
    }

    /**
     * Recopie les événements des agendas de l'appli choisis vers un agenda Google du téléphone.
     * La correspondance événement appli -> événement téléphone est gardée en local (Prefs).
     */
    fun exportMirror(ctx: Context, calendars: List<FamilyCalendar>, events: List<CalendarEvent>) {
        val prefs = Prefs(ctx)
        val target = prefs.mirrorTargetCalendarId
        if (target <= 0 || !canWrite(ctx)) return
        val selected = prefs.mirroredCalendarIds
        val calById = calendars.associateBy { it.id }
        val wanted = events.filter { it.calendarId in selected && calById[it.calendarId]?.isGoogle == false }
            .associateBy { it.id }
        val mapping = prefs.mirrorMapping.toMutableMap()
        val cr = ctx.contentResolver

        // Suppressions
        for ((appId, entry) in mapping.toMap()) {
            if (appId !in wanted || entry.targetCalendar != target) {
                cr.delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, entry.deviceId), null, null)
                mapping.remove(appId)
            }
        }
        // Créations et mises à jour
        for ((appId, e) in wanted) {
            val calName = calById[e.calendarId]?.name.orEmpty()
            val hash = (e.copy(createdAt = 0, childAccess = emptyList()).hashCode() * 31 + calName.hashCode()).toString()
            val existing = mapping[appId]
            if (existing != null && existing.hash == hash && existsOnDevice(ctx, existing.deviceId)) continue
            val values = toValues(e, target, calName)
            if (existing != null && existsOnDevice(ctx, existing.deviceId)) {
                cr.update(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, existing.deviceId), values, null, null)
                mapping[appId] = existing.copy(hash = hash)
            } else {
                val uri = runCatching { cr.insert(CalendarContract.Events.CONTENT_URI, values) }.getOrNull() ?: continue
                mapping[appId] = Prefs.MirrorEntry(ContentUris.parseId(uri), hash, target)
            }
        }
        prefs.mirrorMapping = mapping
    }

    /** Supprime du téléphone tous les événements copiés (quand on désactive la copie). */
    fun clearMirror(ctx: Context) {
        val prefs = Prefs(ctx)
        if (canWrite(ctx)) {
            prefs.mirrorMapping.values.forEach {
                ctx.contentResolver.delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, it.deviceId), null, null)
            }
        }
        prefs.mirrorMapping = emptyMap()
    }

    private fun existsOnDevice(ctx: Context, id: Long): Boolean =
        ctx.contentResolver.query(
            ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id),
            arrayOf(CalendarContract.Events._ID, CalendarContract.Events.DELETED), null, null, null,
        )?.use { it.moveToFirst() && it.getInt(1) == 0 } ?: false

    private fun toValues(e: CalendarEvent, target: Long, calName: String) = ContentValues().apply {
        put(CalendarContract.Events.CALENDAR_ID, target)
        put(CalendarContract.Events.TITLE, e.title)
        put(CalendarContract.Events.EVENT_LOCATION, e.location)
        put(CalendarContract.Events.DESCRIPTION, listOf(e.notes, "Agenda Familly : $calName").filter { it.isNotBlank() }.joinToString("\n\n"))
        val start = if (e.allDay) localMidnightToUtc(e.start) else e.start
        val endRaw = if (e.allDay) localMidnightToUtc(maxOf(e.end, e.start + 86_400_000)) else maxOf(e.end, e.start)
        put(CalendarContract.Events.DTSTART, start)
        put(CalendarContract.Events.ALL_DAY, if (e.allDay) 1 else 0)
        put(CalendarContract.Events.EVENT_TIMEZONE, if (e.allDay) "UTC" else TimeZone.getDefault().id)
        val rrule = Recurrences.rrule(e.recurrence)
        if (rrule != null) {
            put(CalendarContract.Events.RRULE, rrule)
            val seconds = ((endRaw - start) / 1000).coerceAtLeast(if (e.allDay) 86_400 else 0)
            put(CalendarContract.Events.DURATION, if (e.allDay) "P${seconds / 86_400}D" else "P${seconds}S")
            putNull(CalendarContract.Events.DTEND)
        } else {
            put(CalendarContract.Events.DTEND, endRaw)
            putNull(CalendarContract.Events.RRULE)
            putNull(CalendarContract.Events.DURATION)
        }
        put(CalendarContract.Events.HAS_ALARM, 0)
    }
}
