package fr.familly.app.domain

import fr.familly.app.model.CalendarEvent
import fr.familly.app.model.EventOccurrence
import fr.familly.app.model.Recurrence
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

object Recurrences {

    private const val MAX_OCCURRENCES = 2000

    /** Toutes les occurrences d'un événement qui chevauchent [from, to). */
    fun occurrences(
        event: CalendarEvent,
        from: Long,
        to: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<EventOccurrence> {
        val duration = (event.end - event.start).coerceAtLeast(0)
        if (event.recurrence == Recurrence.NONE) {
            val end = maxOf(event.end, event.start + 1)
            return if (end > from && event.start < to) listOf(EventOccurrence(event, event.start, event.end)) else emptyList()
        }
        val first = ZonedDateTime.ofInstant(Instant.ofEpochMilli(event.start), zone)
        val result = ArrayList<EventOccurrence>()
        var i = 0L
        while (i < MAX_OCCURRENCES) {
            val occ = when (event.recurrence) {
                Recurrence.DAILY -> first.plusDays(i)
                Recurrence.WEEKLY -> first.plusWeeks(i)
                Recurrence.MONTHLY -> first.plusMonths(i)
                Recurrence.YEARLY -> first.plusYears(i)
                Recurrence.NONE -> first
            }
            val s = occ.toInstant().toEpochMilli()
            if (s >= to) break
            if (s + maxOf(duration, 1) > from) result += EventOccurrence(event, s, s + duration)
            i++
        }
        return result
    }

    fun occurrencesAll(
        events: List<CalendarEvent>,
        from: Long,
        to: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<EventOccurrence> = events.flatMap { occurrences(it, from, to, zone) }.sortedBy { it.start }

    /** Règle RRULE (format iCalendar) pour copier l'événement dans Google Agenda. */
    fun rrule(r: Recurrence): String? = when (r) {
        Recurrence.NONE -> null
        Recurrence.DAILY -> "FREQ=DAILY"
        Recurrence.WEEKLY -> "FREQ=WEEKLY"
        Recurrence.MONTHLY -> "FREQ=MONTHLY"
        Recurrence.YEARLY -> "FREQ=YEARLY"
    }

    /** Prochaine échéance d'une tâche récurrente après l'avoir faite le jour [done]. */
    fun nextDue(previousDue: LocalDate, done: LocalDate, r: Recurrence): LocalDate? {
        if (r == Recurrence.NONE) return null
        var next = previousDue
        do {
            next = when (r) {
                Recurrence.DAILY -> next.plusDays(1)
                Recurrence.WEEKLY -> next.plusWeeks(1)
                Recurrence.MONTHLY -> next.plusMonths(1)
                Recurrence.YEARLY -> next.plusYears(1)
                Recurrence.NONE -> next
            }
        } while (!next.isAfter(done))
        return next
    }

    /** Prochaine date d'anniversaire (aujourd'hui inclus). Gère le 29 février. */
    fun nextBirthday(day: Int, month: Int, today: LocalDate): LocalDate {
        fun inYear(y: Int): LocalDate {
            val ym = java.time.YearMonth.of(y, month)
            return ym.atDay(minOf(day, ym.lengthOfMonth()))
        }
        val thisYear = inYear(today.year)
        return if (thisYear.isBefore(today)) inYear(today.year + 1) else thisYear
    }
}
