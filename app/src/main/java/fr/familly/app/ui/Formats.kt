package fr.familly.app.ui

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object Formats {
    private val fr = Locale.FRENCH
    private val dayLongFmt = DateTimeFormatter.ofPattern("EEEE d MMMM", fr)
    private val dayShortFmt = DateTimeFormatter.ofPattern("EEE d MMM", fr)
    private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", fr)
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", fr)

    fun dayLong(d: LocalDate): String {
        val today = LocalDate.now()
        val base = d.format(dayLongFmt)
        return when (d) {
            today -> "Aujourd'hui, $base"
            today.plusDays(1) -> "Demain, $base"
            else -> base.replaceFirstChar { it.uppercase() }
        }
    }
    fun dayShort(d: LocalDate): String = d.format(dayShortFmt).replaceFirstChar { it.uppercase() }
    fun month(d: LocalDate): String = d.format(monthFmt).replaceFirstChar { it.uppercase() }
    fun time(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(timeFmt)
    fun date(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
    fun dateTime(ms: Long): LocalDateTime = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDateTime()
    fun millis(d: LocalDate): Long = d.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    fun millis(dt: LocalDateTime): Long = dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    fun minutes(m: Int): String = when {
        m <= 0 -> ""
        m < 60 -> "$m min"
        m % 60 == 0 -> "${m / 60} h"
        else -> "${m / 60} h ${m % 60}"
    }
    val monthNames = listOf("janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août",
        "septembre", "octobre", "novembre", "décembre")
}
