package fr.familly.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import fr.familly.app.data.FamilyRepository
import fr.familly.app.domain.Recurrences
import fr.familly.app.model.Birthday
import fr.familly.app.model.Chore
import fr.familly.app.model.GiftIdea
import fr.familly.app.model.Invite
import fr.familly.app.model.Member
import fr.familly.app.model.Recurrence
import fr.familly.app.model.Role
import fr.familly.app.ui.Formats
import fr.familly.app.ui.components.ColorDot
import fr.familly.app.ui.components.ColorPicker
import fr.familly.app.ui.components.ConfirmDialog
import fr.familly.app.ui.components.DatePickDialog
import fr.familly.app.ui.components.EmptyState
import fr.familly.app.ui.components.LocalApp
import fr.familly.app.ui.components.SectionTitle
import fr.familly.app.ui.components.rememberAction
import fr.familly.app.ui.components.rememberFlow
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// ======================= Anniversaires =======================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BirthdaysScreen(nav: NavHostController) {
    val repo = LocalApp.current.repo
    val action = rememberAction()
    val birthdays by rememberFlow(repo, initial = emptyList()) { repo.birthdays() }
    var editing by remember { mutableStateOf<Birthday?>(null) }
    val today = LocalDate.now()
    val sorted = birthdays.map { it to Recurrences.nextBirthday(it.day, it.month, today) }.sortedBy { it.second }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Anniversaires") },
                navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } })
        },
        floatingActionButton = { FloatingActionButton(onClick = { editing = Birthday() }) { Icon(Icons.Filled.Add, "Ajouter") } },
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            if (birthdays.isEmpty()) item { EmptyState("🎂", "Aucun anniversaire", "Ajoute ceux de la famille, des amis, des grands-parents… Rappel 7 jours avant et le jour J.") }
            items(sorted, key = { it.first.id }) { (b, next) ->
                val days = ChronoUnit.DAYS.between(today, next)
                val age = if (b.year > 0) " · ${next.year - b.year} ans" else ""
                ListItem(
                    headlineContent = { Text(b.name) },
                    supportingContent = { Text("${b.day} ${Formats.monthNames[b.month - 1]}$age") },
                    leadingContent = { Text("🎂", fontSize = 24.sp) },
                    trailingContent = {
                        Text(when (days) { 0L -> "Aujourd'hui !"; 1L -> "Demain"; else -> "J-$days" },
                            fontWeight = if (days <= 7) FontWeight.Bold else FontWeight.Normal,
                            color = if (days <= 7) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    modifier = Modifier.clickable { nav.navigate("birthday/${b.id}") },
                )
                HorizontalDivider()
            }
            item { Spacer(Modifier.height(80.dp)) }
        }
    }
    editing?.let { b -> BirthdayDialog(b, onDismiss = { editing = null }) { action { repo.saveBirthday(it) } } }
}

@Composable
private fun BirthdayDialog(b: Birthday, onDismiss: () -> Unit, onSave: (Birthday) -> Unit) {
    val family = LocalApp.current.session.family
    var name by remember { mutableStateOf(b.name) }
    var date by remember {
        mutableStateOf(
            if (b.id.isEmpty()) LocalDate.now()
            else runCatching { LocalDate.of(if (b.year > 0) b.year else 2000, b.month, b.day) }.getOrElse { LocalDate.of(2000, b.month, b.day) },
        )
    }
    var knowYear by remember { mutableStateOf(b.id.isEmpty() || b.year > 0) }
    var memberUid by remember { mutableStateOf(b.memberUid) }
    var notes by remember { mutableStateOf(b.notes) }
    var picking by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (b.id.isEmpty()) "Nouvel anniversaire" else "Modifier") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Prénom / nom") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
                OutlinedButton(onClick = { picking = true }) {
                    Text(if (knowYear) "${date.dayOfMonth} ${Formats.monthNames[date.monthValue - 1]} ${date.year}" else "${date.dayOfMonth} ${Formats.monthNames[date.monthValue - 1]}")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Je connais l'année de naissance", Modifier.weight(1f)); Switch(knowYear, { knowYear = it })
                }
                Text("Est-ce un membre de l'appli ? (ses idées cadeaux lui seront cachées)", style = MaterialTheme.typography.bodySmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(memberUid.isEmpty(), { memberUid = "" }, label = { Text("Non") })
                    family.members.values.forEach { m -> FilterChip(memberUid == m.uid, { memberUid = m.uid; if (name.isBlank()) name = m.name }, label = { Text(m.name) }) }
                }
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes (taille, goûts…)") })
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                onSave(b.copy(name = name.trim(), day = date.dayOfMonth, month = date.monthValue, year = if (knowYear) date.year else 0, memberUid = memberUid, notes = notes.trim()))
                onDismiss()
            }) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
    if (picking) DatePickDialog(date, { picking = false }) { date = it }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BirthdayDetailScreen(nav: NavHostController, birthdayId: String) {
    val app = LocalApp.current
    val repo = app.repo
    val action = rememberAction()
    val birthdays by rememberFlow(repo, initial = emptyList()) { repo.birthdays() }
    val b = birthdays.firstOrNull { it.id == birthdayId }
    val isMine = b?.memberUid == app.session.uid
    val gifts by rememberFlow(repo, birthdayId, isMine, initial = emptyList()) {
        if (isMine) kotlinx.coroutines.flow.flowOf(emptyList()) else repo.gifts(birthdayId)
    }
    var input by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(b?.name.orEmpty()) },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
            actions = {
                IconButton(onClick = { editing = true }) { Icon(Icons.Filled.Edit, "Modifier") }
                IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Supprimer") }
            },
        )
    }) { pad ->
        if (b == null) { LoadingScreen(); return@Scaffold }
        val today = LocalDate.now()
        val next = Recurrences.nextBirthday(b.day, b.month, today)
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item {
                Card(Modifier.fillMaxWidth().padding(16.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("${b.day} ${Formats.monthNames[b.month - 1]}" + if (b.year > 0) " ${b.year}" else "", style = MaterialTheme.typography.titleLarge)
                        val days = ChronoUnit.DAYS.between(today, next)
                        Text((if (days == 0L) "C'est aujourd'hui !" else "Dans $days jour${if (days > 1) "s" else ""}") +
                            if (b.year > 0) " · ${next.year - b.year} ans" else "")
                        if (b.notes.isNotBlank()) Text(b.notes, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (isMine) {
                item { EmptyState("🤫", "Surprise !", "Les idées cadeaux pour ton anniversaire te sont cachées.") }
            } else {
                item { SectionTitle("🎁 Idées cadeaux") }
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(input, { input = it }, placeholder = { Text("Ajouter une idée") }, singleLine = true, modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, capitalization = KeyboardCapitalization.Sentences),
                            keyboardActions = KeyboardActions(onDone = {
                                val t = input.trim(); input = ""; if (t.isNotEmpty()) action { repo.saveGift(birthdayId, GiftIdea(text = t)) }
                            }))
                        IconButton(onClick = { val t = input.trim(); input = ""; if (t.isNotEmpty()) action { repo.saveGift(birthdayId, GiftIdea(text = t)) } }) {
                            Icon(Icons.Filled.Add, "Ajouter")
                        }
                    }
                }
                if (gifts.isEmpty()) item {
                    Text("Note ici toute l'année ce qui ferait plaisir.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(gifts.sortedBy { it.bought }, key = { it.id }) { g ->
                    ListItem(
                        headlineContent = { Text(g.text, textDecoration = if (g.bought) TextDecoration.LineThrough else null) },
                        supportingContent = { Text((if (g.bought) "Acheté · " else "") + "idée de ${app.session.family.member(g.addedBy)?.name ?: "?"}") },
                        leadingContent = { Checkbox(g.bought, { on -> action { repo.saveGift(birthdayId, g.copy(bought = on)) } }) },
                        trailingContent = { IconButton(onClick = { action { repo.deleteGift(birthdayId, g.id) } }) { Icon(Icons.Filled.Delete, "Supprimer") } },
                    )
                }
            }
        }
    }
    if (editing && b != null) BirthdayDialog(b, onDismiss = { editing = false }) { action { repo.saveBirthday(it) } }
    if (confirmDelete) ConfirmDialog("Supprimer cet anniversaire ?", "Les idées cadeaux seront aussi supprimées.", onDismiss = { confirmDelete = false }) {
        action { repo.deleteBirthday(birthdayId); nav.popBackStack() }
    }
}

// ======================= Tâches ménagères =======================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChoresScreen(nav: NavHostController) {
    val app = LocalApp.current
    val repo = app.repo
    val action = rememberAction()
    val chores by rememberFlow(repo, initial = emptyList()) { repo.chores() }
    val monthStart = remember { Formats.millis(LocalDate.now().withDayOfMonth(1)) }
    val log by rememberFlow(repo, monthStart, initial = emptyList()) { repo.choreLog(monthStart) }
    var editing by remember { mutableStateOf<Chore?>(null) }
    val family = app.session.family
    val today = LocalDate.now()

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Tâches ménagères") },
                navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } })
        },
        floatingActionButton = { if (app.session.isParent) FloatingActionButton(onClick = { editing = Chore(assignedTo = app.session.uid, nextDue = today.toString()) }) { Icon(Icons.Filled.Add, "Ajouter") } },
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item {
                Card(Modifier.fillMaxWidth().padding(16.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("🏆 Points de ${Formats.monthNames[today.monthValue - 1]}", style = MaterialTheme.typography.titleMedium)
                        val totals = log.groupBy { it.uid }.mapValues { e -> e.value.sumOf { it.points } }
                        family.members.values.sortedByDescending { totals[it.uid] ?: 0 }.forEach { m ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                                ColorDot(m.color); Text(m.name, Modifier.weight(1f).padding(start = 8.dp)); val pts = totals[m.uid] ?: 0; Text("$pts pt" + if (pts > 1) "s" else "", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            if (chores.isEmpty()) item { EmptyState("🧹", "Aucune tâche", if (app.session.isParent) "Ajoute les corvées récurrentes : poubelles, lave-vaisselle, chambre…" else "Les parents n'ont pas encore ajouté de tâches.") }
            val grouped = chores.sortedBy { it.nextDue }.groupBy { FamilyRepository.choreIsDue(it, today) }
            listOf(true to "À faire", false to "Plus tard").forEach { (due, label) ->
                val list = grouped[due].orEmpty()
                if (list.isNotEmpty()) {
                    item { SectionTitle(label) }
                    items(list, key = { it.id }) { c ->
                        val who = family.member(c.assignedTo)
                        ListItem(
                            headlineContent = { Text(c.title) },
                            supportingContent = {
                                val dueText = runCatching { Formats.dayShort(LocalDate.parse(c.nextDue)) }.getOrDefault("")
                                Text(listOf(who?.name ?: "Personne", c.recurrence.label.lowercase(), if (due) "" else dueText, "${c.points} pt" + if (c.points > 1) "s" else "").filter { it.isNotBlank() }.joinToString(" · "))
                            },
                            leadingContent = {
                                Checkbox(false, onCheckedChange = { action("Bravo ! +${c.points} pt" + if (c.points > 1) "s" else "") { repo.completeChore(c) } })
                            },
                            trailingContent = { who?.let { ColorDot(it.color, 14) } },
                            modifier = if (app.session.isParent) Modifier.clickable { editing = c } else Modifier,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(80.dp)) }
        }
    }
    editing?.let { c ->
        ChoreDialog(c, family.members.values.toList(), onDismiss = { editing = null },
            onDelete = if (c.id.isEmpty()) null else ({ action { repo.deleteChore(c.id) } })) { action { repo.saveChore(it) } }
    }
}

@Composable
private fun ChoreDialog(c: Chore, members: List<Member>, onDismiss: () -> Unit, onDelete: (() -> Unit)?, onSave: (Chore) -> Unit) {
    var title by remember { mutableStateOf(c.title) }
    var who by remember { mutableStateOf(c.assignedTo) }
    var rec by remember { mutableStateOf(c.recurrence) }
    var points by remember { mutableIntStateOf(c.points) }
    var due by remember { mutableStateOf(runCatching { LocalDate.parse(c.nextDue) }.getOrDefault(LocalDate.now())) }
    var picking by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (c.id.isEmpty()) "Nouvelle tâche" else "Modifier la tâche") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Tâche (ex. : Sortir les poubelles)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                Text("Qui ?", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    members.forEach { m -> FilterChip(who == m.uid, { who = m.uid }, label = { Text(m.name) }) }
                }
                Text("Fréquence", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Recurrence.NONE, Recurrence.DAILY, Recurrence.WEEKLY, Recurrence.MONTHLY).forEach { r ->
                        FilterChip(rec == r, { rec = r }, label = { Text(if (r == Recurrence.NONE) "Une fois" else r.label) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Prochaine fois", Modifier.weight(1f)); OutlinedButton(onClick = { picking = true }) { Text(Formats.dayShort(due)) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Points", Modifier.weight(1f))
                    TextButton(onClick = { if (points > 1) points-- }) { Text("−") }; Text("$points"); TextButton(onClick = { points++ }) { Text("+") }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank() && who.isNotEmpty(), onClick = {
                onSave(c.copy(title = title.trim(), assignedTo = who, recurrence = rec, points = points, nextDue = due.toString())); onDismiss()
            }) { Text("Enregistrer") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = { onDelete(); onDismiss() }) { Text("Supprimer") }
                TextButton(onClick = onDismiss) { Text("Annuler") }
            }
        },
    )
    if (picking) DatePickDialog(due, { picking = false }) { due = it }
}

// ======================= Famille =======================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyScreen(nav: NavHostController) {
    val app = LocalApp.current
    val repo = app.repo
    val ctx = LocalContext.current
    val action = rememberAction()
    val family = app.session.family
    val isParent = app.session.isParent
    var invite by remember { mutableStateOf<Invite?>(null) }
    var editing by remember { mutableStateOf<Member?>(null) }
    var access by remember { mutableStateOf<Member?>(null) }

    Scaffold(topBar = {
        TopAppBar(title = { Text(family.name) },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } })
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item { SectionTitle("Membres") }
            items(family.members.values.sortedWith(compareBy({ it.role }, { it.name })), key = { it.uid }) { m ->
                ListItem(
                    headlineContent = { Text(m.name + if (m.uid == app.session.uid) " (moi)" else "") },
                    supportingContent = { Text(m.role.label) },
                    leadingContent = { ColorDot(m.color, 20) },
                    trailingContent = {
                        if (isParent && m.role == Role.CHILD) TextButton(onClick = { access = m }) { Text("Ce qu'elle/il voit") }
                    },
                    modifier = if (isParent || m.uid == app.session.uid) Modifier.clickable { editing = m } else Modifier,
                )
            }
            if (isParent) item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Inviter", Modifier.padding(0.dp))
                    Text("Chaque personne installe l'appli, se connecte avec son compte Google, puis saisit le code. Un code reste valable 7 jours.",
                        style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { action { invite = app.sessionRepo.createInvite(family.id, Role.PARENT) } }) { Text("Code parent") }
                        OutlinedButton(onClick = { action { invite = app.sessionRepo.createInvite(family.id, Role.CHILD) } }) { Text("Code enfant") }
                    }
                }
            }
        }
    }

    invite?.let { inv ->
        AlertDialog(
            onDismissRequest = { invite = null },
            title = { Text("Code ${if (inv.role == Role.CHILD) "enfant" else "parent"}") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(inv.code, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold, letterSpacing = 6.sp)
                    Text("Valable jusqu'au ${Formats.dayShort(Formats.date(inv.expiresAt))}", style = MaterialTheme.typography.bodySmall)
                    if (inv.role == Role.CHILD) Text("Après son arrivée, choisis ici ce qu'elle/il peut voir (agendas et listes).",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "Rejoins « ${family.name} » sur l'appli Familly avec le code : ${inv.code}")
                    }
                    ctx.startActivity(Intent.createChooser(send, "Envoyer le code"))
                }) { Text("Envoyer") }
            },
            dismissButton = { TextButton(onClick = { invite = null }) { Text("Fermer") } },
        )
    }
    editing?.let { m -> MemberDialog(m, canChangeRole = isParent && m.uid != app.session.uid, canRemove = isParent && m.uid != app.session.uid, onDismiss = { editing = null },
        onRemove = { action { app.sessionRepo.removeMember(family.id, m.uid) } }) { name, role, color ->
        action { app.sessionRepo.updateMember(family.id, m.uid, name, role, color) }
    } }
    access?.let { child -> ChildAccessDialog(child, repo, onDismiss = { access = null }) }
}

@Composable
private fun MemberDialog(m: Member, canChangeRole: Boolean, canRemove: Boolean, onDismiss: () -> Unit, onRemove: () -> Unit, onSave: (String, Role?, Long) -> Unit) {
    var name by remember { mutableStateOf(m.name) }
    var role by remember { mutableStateOf(m.role) }
    var color by remember { mutableStateOf(m.color) }
    var confirmRemove by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(m.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Prénom") }, singleLine = true)
                ColorPicker(color) { color = it }
                if (canChangeRole) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Role.entries.forEach { r -> FilterChip(role == r, { role = r }, label = { Text(r.label) }) }
                }
                if (canRemove) TextButton(onClick = { confirmRemove = true }) { Text("Retirer de la famille", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(name.trim(), if (canChangeRole) role else null, color); onDismiss() }) { Text("Enregistrer") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
    if (confirmRemove) ConfirmDialog("Retirer ${m.name} ?", "Cette personne n'aura plus accès aux données de la famille.", confirm = "Retirer",
        onDismiss = { confirmRemove = false }) { onRemove(); onDismiss() }
}

/** Vue d'ensemble de ce qu'un enfant peut voir, modifiable d'un geste. */
@Composable
private fun ChildAccessDialog(child: Member, repo: FamilyRepository, onDismiss: () -> Unit) {
    val action = rememberAction()
    val calendars by rememberFlow(repo, initial = emptyList()) { repo.calendars() }
    val lists by rememberFlow(repo, initial = emptyList()) { repo.lists() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ce que voit ${child.name}") },
        text = {
            LazyColumn {
                item { Text("Agendas", style = MaterialTheme.typography.titleSmall) }
                items(calendars.sortedBy { it.name }, key = { "c" + it.id }) { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ColorDot(c.color); Text(c.name, Modifier.weight(1f).padding(start = 8.dp))
                        Switch(child.uid in c.childAccess, { on -> action { repo.setCalendarAccess(c, child.uid, on) } })
                    }
                }
                item { Text("Listes", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp)) }
                items(lists.sortedBy { it.createdAt }, key = { "l" + it.id }) { l ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(l.name, Modifier.weight(1f))
                        Switch(child.uid in l.childAccess, { on -> action { repo.setListAccess(l, child.uid, on) } })
                    }
                }
                item {
                    Text("Recettes, repas, anniversaires et tâches sont visibles par toute la famille (sauf ses propres idées cadeaux).",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
    )
}
