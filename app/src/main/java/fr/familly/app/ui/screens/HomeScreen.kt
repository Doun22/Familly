package fr.familly.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import fr.familly.app.data.FamilyRepository
import fr.familly.app.domain.Recurrences
import fr.familly.app.model.ListType
import fr.familly.app.ui.Formats
import fr.familly.app.ui.components.ColorDot
import fr.familly.app.ui.components.LocalApp
import fr.familly.app.ui.components.rememberAction
import fr.familly.app.ui.components.rememberFlow
import fr.familly.app.ui.goTab
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun HomeScreen(nav: NavHostController) {
    val app = LocalApp.current
    val repo = app.repo
    val today = remember { LocalDate.now() }
    val calendars by rememberFlow(repo, initial = emptyList()) { repo.calendars() }
    val events by rememberFlow(repo, initial = emptyList()) { repo.events() }
    val meals by rememberFlow(repo, initial = emptyList()) { repo.meals(today.toString(), today.plusDays(1).toString()) }
    val chores by rememberFlow(repo, initial = emptyList()) { repo.chores() }
    val birthdays by rememberFlow(repo, initial = emptyList()) { repo.birthdays() }
    val lists by rememberFlow(repo, initial = emptyList()) { repo.lists() }
    val shopping = lists.sortedBy { it.createdAt }.firstOrNull { it.type == ListType.SHOPPING }
    val items by rememberFlow(repo, shopping?.id, initial = emptyList()) {
        if (shopping == null) kotlinx.coroutines.flow.flowOf(emptyList()) else repo.items(shopping.id)
    }
    val action = rememberAction()

    val calColor = calendars.associate { it.id to it.color }
    val from = Formats.millis(today)
    val todayEvents = Recurrences.occurrencesAll(events, from, from + 86_400_000)
    val myChores = chores.filter { it.assignedTo == app.session.uid && FamilyRepository.choreIsDue(it, today) }
    val upcomingBirthdays = birthdays.map { it to Recurrences.nextBirthday(it.day, it.month, today) }
        .filter { ChronoUnit.DAYS.between(today, it.second) <= 30 }.sortedBy { it.second }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Bonjour ${app.session.me?.name.orEmpty()} 👋", style = MaterialTheme.typography.headlineSmall)
            Text(Formats.dayLong(today), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            HomeCard("📅 Aujourd'hui", onClick = { nav.goTab("agenda") }) {
                if (todayEvents.isEmpty()) Text("Rien de prévu.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                todayEvents.take(6).forEach { o ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                        ColorDot(calColor[o.event.calendarId] ?: 0xFF888888)
                        Text(if (o.event.allDay) "Journée" else Formats.time(o.start), Modifier.padding(start = 8.dp).width(64.dp))
                        Text(o.event.title, maxLines = 1)
                    }
                }
            }
        }
        item {
            HomeCard("🍽️ Repas", onClick = { nav.goTab("meals") }) {
                val byDay = meals.groupBy { it.date }
                listOf(today, today.plusDays(1)).forEach { d ->
                    val m = byDay[d.toString()].orEmpty().sortedBy { it.slot.ordinal }
                    Text(if (d == today) "Aujourd'hui" else "Demain", style = MaterialTheme.typography.labelLarge)
                    if (m.isEmpty()) Text("Pas encore prévu", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    m.forEach { Text("${it.slot.label} : ${it.title}") }
                }
            }
        }
        if (myChores.isNotEmpty()) item {
            HomeCard("🧹 Mes tâches du jour", onClick = { nav.navigate("chores") }) {
                myChores.forEach { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(false, onCheckedChange = { action("Bravo ! +${c.points} point${if (c.points > 1) "s" else ""}") { repo.completeChore(c) } })
                        Text(c.title)
                    }
                }
            }
        }
        if (upcomingBirthdays.isNotEmpty()) item {
            HomeCard("🎂 Anniversaires à venir", onClick = { nav.navigate("birthdays") }) {
                upcomingBirthdays.take(4).forEach { (b, d) ->
                    val days = ChronoUnit.DAYS.between(today, d)
                    Text("${b.name} : " + when (days) { 0L -> "aujourd'hui !"; 1L -> "demain"; else -> "dans $days jours" })
                }
            }
        }
        if (shopping != null) item {
            val remaining = items.filter { !it.checked }
            HomeCard("🛒 ${shopping.name}", onClick = { nav.navigate("list/${shopping.id}") }) {
                Text(if (remaining.isEmpty()) "Liste vide" else "${remaining.size} article${if (remaining.size > 1) "s" else ""} : " +
                    remaining.sortedBy { it.addedAt }.take(5).joinToString(", ") { it.text } + if (remaining.size > 5) "…" else "")
            }
        }
    }
}

@Composable
private fun HomeCard(title: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 6.dp))
            content()
        }
    }
}

@Composable
fun MoreScreen(nav: NavHostController) {
    val app = LocalApp.current
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text("Plus", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(16.dp))
        MoreRow(Icons.Filled.Star, "Anniversaires", "Dates, âges et idées cadeaux") { nav.navigate("birthdays") }
        MoreRow(Icons.Filled.Build, "Tâches ménagères", "Qui fait quoi, et les points du mois") { nav.navigate("chores") }
        MoreRow(Icons.Filled.DateRange, "Agendas et Google Agenda", "Créer, partager, copier vers Google") { nav.navigate("calendars") }
        MoreRow(Icons.Filled.Face, "Famille", "Membres, invitations, ce que voient les enfants") { nav.navigate("family") }
        MoreRow(Icons.Filled.Settings, "Réglages", "Notifications, widget, compte") { nav.navigate("settings") }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        ListItem(
            headlineContent = { Text(app.session.family.name) },
            supportingContent = { Text("${app.session.me?.name} · ${app.session.role.label}") },
            leadingContent = { Icon(Icons.Filled.Person, null) },
        )
    }
}

@Composable
private fun MoreRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        leadingContent = { Icon(icon, null) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}
