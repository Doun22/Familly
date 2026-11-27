package fr.familly.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import fr.familly.app.domain.Recurrences
import fr.familly.app.model.CalendarEvent
import fr.familly.app.model.EventOccurrence
import fr.familly.app.model.Recurrence
import fr.familly.app.notify.FamillyWorker
import fr.familly.app.ui.Formats
import fr.familly.app.ui.components.ColorDot
import fr.familly.app.ui.components.ConfirmDialog
import fr.familly.app.ui.components.DatePickDialog
import fr.familly.app.ui.components.EmptyState
import fr.familly.app.ui.components.LocalApp
import fr.familly.app.ui.components.TimePickDialog
import fr.familly.app.ui.components.rememberAction
import fr.familly.app.ui.components.rememberFlow
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgendaScreen(nav: NavHostController) {
    val repo = LocalApp.current.repo
    val calendars by rememberFlow(repo, initial = emptyList()) { repo.calendars() }
    val events by rememberFlow(repo, initial = emptyList()) { repo.events() }
    var month by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var selected by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var hidden by rememberSaveable { mutableStateOf(setOf<String>()) }
    val ym = YearMonth.parse(month)
    val day = LocalDate.parse(selected)

    val visibleEvents = events.filter { it.calendarId !in hidden }
    val gridStart = ym.atDay(1).let { it.minusDays((it.dayOfWeek.value - 1).toLong()) }
    val gridFrom = Formats.millis(gridStart)
    val occ = Recurrences.occurrencesAll(visibleEvents, gridFrom, Formats.millis(gridStart.plusDays(42)))
    val byDay: Map<LocalDate, List<EventOccurrence>> = buildMap<LocalDate, MutableList<EventOccurrence>> {
        occ.forEach { o ->
            var d = Formats.date(o.start)
            val last = Formats.date(maxOf(o.start, o.end - 1))
            while (!d.isAfter(last)) { getOrPut(d) { mutableListOf() }.add(o); d = d.plusDays(1) }
        }
    }
    val calColor = calendars.associate { it.id to it.color }
    val calName = calendars.associate { it.id to it.name }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(Formats.month(ym.atDay(1))) },
                navigationIcon = {
                    IconButton(onClick = { month = ym.minusMonths(1).toString() }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Mois précédent") }
                },
                actions = {
                    IconButton(onClick = { month = ym.plusMonths(1).toString() }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Mois suivant") }
                    IconButton(onClick = { nav.navigate("calendars") }) { Icon(Icons.Filled.Settings, "Agendas") }
                },
            )
        },
        floatingActionButton = {
            if (calendars.any { !it.isGoogle }) FloatingActionButton(onClick = { nav.navigate("event/new?date=$selected") }) { Icon(Icons.Filled.Add, "Nouvel événement") }
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    calendars.sortedBy { it.name }.forEach { c ->
                        FilterChip(
                            selected = c.id !in hidden,
                            onClick = { hidden = if (c.id in hidden) hidden - c.id else hidden + c.id },
                            label = { Text(c.name) },
                            leadingIcon = { ColorDot(c.color) },
                        )
                    }
                }
            }
            item {
                MonthGrid(ym, gridStart, day, byDay, calColor) { d ->
                    selected = d.toString()
                    if (YearMonth.from(d) != ym) month = YearMonth.from(d).toString()
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
                    OutlinedButton(onClick = { month = YearMonth.now().toString(); selected = LocalDate.now().toString() }) { Text("Aujourd'hui") }
                }
                HorizontalDivider(Modifier.padding(top = 8.dp))
                Text(Formats.dayLong(day), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
            }
            val dayList = byDay[day].orEmpty().sortedWith(compareBy({ !it.event.allDay }, { it.start }))
            if (dayList.isEmpty()) item {
                EmptyState("☀️", "Journée libre", if (calendars.isEmpty()) "Aucun agenda n'est encore partagé avec toi." else "Appuie sur + pour ajouter un événement.")
            }
            items(dayList, key = { it.event.id + it.start }) { o ->
                ListItem(
                    headlineContent = { Text(o.event.title) },
                    supportingContent = {
                        val time = if (o.event.allDay) "Toute la journée" else "${Formats.time(o.start)} à ${Formats.time(o.end)}"
                        Text(listOf(time, o.event.location, calName[o.event.calendarId].orEmpty()).filter { it.isNotBlank() }.joinToString(" · "))
                    },
                    leadingContent = { ColorDot(calColor[o.event.calendarId] ?: 0xFF888888, 14) },
                    modifier = Modifier.clickable { nav.navigate("event/${o.event.id}") },
                )
            }
            item { Spacer(Modifier.height(80.dp)) }
        }
    }
}

@Composable
private fun MonthGrid(
    ym: YearMonth,
    gridStart: LocalDate,
    selected: LocalDate,
    byDay: Map<LocalDate, List<EventOccurrence>>,
    calColor: Map<String, Long>,
    onPick: (LocalDate) -> Unit,
) {
    val today = LocalDate.now()
    Column(Modifier.padding(horizontal = 8.dp)) {
        Row {
            listOf("L", "M", "M", "J", "V", "S", "D").forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        for (week in 0 until 6) {
            Row {
                for (dow in 0 until 7) {
                    val d = gridStart.plusDays((week * 7 + dow).toLong())
                    val inMonth = YearMonth.from(d) == ym
                    val isSel = d == selected
                    Column(
                        Modifier.weight(1f).aspectRatio(1f).padding(2.dp)
                            .background(if (isSel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, CircleShape)
                            .clickable { onPick(d) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            d.dayOfMonth.toString(),
                            fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal,
                            color = when {
                                d == today -> MaterialTheme.colorScheme.primary
                                !inMonth -> MaterialTheme.colorScheme.outline
                                d.dayOfWeek == DayOfWeek.SUNDAY || d.dayOfWeek == DayOfWeek.SATURDAY -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            byDay[d].orEmpty().map { calColor[it.event.calendarId] ?: 0xFF888888 }.distinct().take(3).forEach {
                                Box(Modifier.size(5.dp).background(Color(it), CircleShape))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEditScreen(nav: NavHostController, eventId: String, dateArg: String) {
    val app = LocalApp.current
    val repo = app.repo
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val calendars by rememberFlow(repo, initial = emptyList()) { repo.calendars() }
    val events by rememberFlow(repo, initial = emptyList()) { repo.events() }
    val existing = events.firstOrNull { it.id == eventId }
    val isNew = eventId == "new"
    val action = rememberAction()

    val initialDate = runCatching { LocalDate.parse(dateArg) }.getOrDefault(LocalDate.now())
    var loaded by remember { mutableStateOf(isNew) }
    var title by remember { mutableStateOf("") }
    var calendarId by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(initialDate) }
    var endDate by remember { mutableStateOf(initialDate) }
    var startTime by remember { mutableStateOf(LocalTime.now().plusHours(1).withMinute(0)) }
    var endTime by remember { mutableStateOf(LocalTime.now().plusHours(2).withMinute(0)) }
    var allDay by remember { mutableStateOf(false) }
    var location by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var reminder by remember { mutableStateOf(30) }
    var recurrence by remember { mutableStateOf(Recurrence.NONE) }
    var picker by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(existing?.id) {
        val e = existing ?: return@LaunchedEffect
        if (loaded) return@LaunchedEffect
        title = e.title; calendarId = e.calendarId; allDay = e.allDay; location = e.location; notes = e.notes
        reminder = e.reminderMinutes; recurrence = e.recurrence
        val s = Formats.dateTime(e.start); val en = Formats.dateTime(e.end)
        date = s.toLocalDate(); startTime = s.toLocalTime()
        endDate = if (e.allDay) Formats.date(e.end - 1) else en.toLocalDate(); endTime = en.toLocalTime()
        loaded = true
    }
    val writable = calendars.filter { !it.isGoogle }
    LaunchedEffect(writable.size) { if (calendarId.isEmpty()) writable.firstOrNull()?.let { calendarId = it.id } }
    val calendar = calendars.firstOrNull { it.id == calendarId }
    val readOnly = existing?.source == "google"

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(if (isNew) "Nouvel événement" else if (readOnly) "Événement Google" else "Modifier") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
            actions = {
                if (!isNew && !readOnly) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Supprimer") }
            },
        )
    }) { pad ->
        if (!loaded) { LoadingScreen(); return@Scaffold }
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (readOnly) {
                Text("Cet événement vient d'un agenda Google partagé par ${app.session.family.member(existing?.createdBy)?.name ?: "un membre"}. " +
                    "Il se modifie dans Google Agenda.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedTextField(title, { title = it }, label = { Text("Titre") }, singleLine = true, enabled = !readOnly,
                modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))

            if (!readOnly) {
                var open by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(open, { open = it }) {
                    OutlinedTextField(
                        calendar?.name ?: "Choisir un agenda", {}, readOnly = true, label = { Text("Agenda") },
                        leadingIcon = { calendar?.let { ColorDot(it.color) } },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(open, { open = false }) {
                        writable.forEach { c ->
                            DropdownMenuItem(text = { Text(c.name) }, leadingIcon = { ColorDot(c.color) }, onClick = { calendarId = c.id; open = false })
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Toute la journée", Modifier.weight(1f))
                Switch(allDay, { allDay = it }, enabled = !readOnly)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Début", Modifier.width(48.dp))
                OutlinedButton(onClick = { picker = "date" }, enabled = !readOnly) { Text(Formats.dayShort(date)) }
                if (!allDay) OutlinedButton(onClick = { picker = "start" }, enabled = !readOnly) { Text(startTime.toString()) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Fin", Modifier.width(48.dp))
                OutlinedButton(onClick = { picker = "endDate" }, enabled = !readOnly) { Text(Formats.dayShort(endDate)) }
                if (!allDay) OutlinedButton(onClick = { picker = "end" }, enabled = !readOnly) { Text(endTime.toString()) }
            }
            OutlinedTextField(location, { location = it }, label = { Text("Lieu") }, singleLine = true, enabled = !readOnly, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, enabled = !readOnly, minLines = 2, modifier = Modifier.fillMaxWidth())

            if (!readOnly) {
                Text("Répétition", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Recurrence.entries.forEach { r -> FilterChip(recurrence == r, { recurrence = r }, label = { Text(r.label) }) }
                }
                Text("Rappel", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(-1 to "Aucun", 0 to "À l'heure", 15 to "15 min", 30 to "30 min", 60 to "1 h", 1440 to "La veille").forEach { (m, l) ->
                        FilterChip(reminder == m, { reminder = m }, label = { Text(l) })
                    }
                }
                Button(
                    enabled = title.isNotBlank() && calendar != null,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val cal = calendar ?: return@Button
                        val start = if (allDay) Formats.millis(date) else Formats.millis(LocalDateTime.of(date, startTime))
                        var end = if (allDay) Formats.millis(maxOf(endDate, date).plusDays(1)) else Formats.millis(LocalDateTime.of(endDate, endTime))
                        if (end <= start) end = start + 3600_000
                        val e = (existing ?: CalendarEvent()).copy(
                            title = title.trim(), start = start, end = end, allDay = allDay, location = location.trim(),
                            notes = notes.trim(), reminderMinutes = reminder, recurrence = recurrence,
                        )
                        action {
                            repo.saveEvent(e, cal)
                            FamillyWorker.runNow(ctx)
                            nav.popBackStack()
                        }
                    },
                ) { Text("Enregistrer") }
            }
        }
    }

    when (picker) {
        "date" -> DatePickDialog(date, { picker = null }) { date = it; if (endDate.isBefore(it)) endDate = it }
        "endDate" -> DatePickDialog(endDate, { picker = null }) { endDate = it }
        "start" -> TimePickDialog(startTime, { picker = null }) {
            val dur = java.time.Duration.between(startTime, endTime)
            startTime = it
            if (endDate == date) endTime = it.plus(if (dur.isNegative || dur.isZero) java.time.Duration.ofHours(1) else dur)
        }
        "end" -> TimePickDialog(endTime, { picker = null }) { endTime = it }
    }
    if (confirmDelete) ConfirmDialog("Supprimer l'événement ?", "Il disparaîtra pour toute la famille.", onDismiss = { confirmDelete = false }) {
        action { repo.deleteEvent(eventId); FamillyWorker.runNow(ctx); nav.popBackStack() }
    }
}
