package fr.familly.app.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import fr.familly.app.calendar.DeviceCalendar
import fr.familly.app.calendar.DeviceCalendars
import fr.familly.app.model.FamilyCalendar
import fr.familly.app.notify.FamillyWorker
import fr.familly.app.notify.Prefs
import fr.familly.app.ui.components.ColorDot
import fr.familly.app.ui.components.ColorPicker
import fr.familly.app.ui.components.ConfirmDialog
import fr.familly.app.ui.components.LocalApp
import fr.familly.app.ui.components.SectionTitle
import fr.familly.app.ui.components.rememberAction
import fr.familly.app.ui.components.rememberFlow

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CalendarsScreen(nav: NavHostController) {
    val app = LocalApp.current
    val repo = app.repo
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val action = rememberAction()
    val calendars by rememberFlow(repo, initial = emptyList()) { repo.calendars() }
    val isParent = app.session.isParent
    val children = app.session.family.children

    var editing by remember { mutableStateOf<FamilyCalendar?>(null) }
    var deleting by remember { mutableStateOf<FamilyCalendar?>(null) }
    var pickGoogle by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var muted by remember { mutableStateOf(prefs.mutedCalendarIds) }
    var mirrorTarget by remember { mutableStateOf(prefs.mirrorTargetCalendarId) }
    var mirrored by remember { mutableStateOf(prefs.mirroredCalendarIds) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    val canRead = remember(refresh) { DeviceCalendars.canRead(ctx) }
    val canWrite = remember(refresh) { DeviceCalendars.canWrite(ctx) }
    val deviceCals = remember(refresh, canRead) { DeviceCalendars.list(ctx) }
    fun askPerms() = permLauncher.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Agendas") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
        )
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item { SectionTitle("Agendas de la famille") }
            items(calendars.sortedBy { it.name }, key = { it.id }) { cal ->
                Column {
                    ListItem(
                        headlineContent = { Text(cal.name) },
                        supportingContent = {
                            Text(if (cal.isGoogle) "Agenda Google partagé par ${app.session.family.member(cal.ownerUid)?.name ?: "?"}" else "Agenda de l'appli")
                        },
                        leadingContent = { ColorDot(cal.color, 16) },
                        trailingContent = {
                            if (isParent) androidx.compose.foundation.layout.Row {
                                IconButton(onClick = { editing = cal }) { Icon(Icons.Filled.Edit, "Modifier") }
                                IconButton(onClick = { deleting = cal }) { Icon(Icons.Filled.Delete, "Supprimer") }
                            }
                        },
                    )
                    if (isParent && children.isNotEmpty()) {
                        FlowRow(Modifier.padding(start = 56.dp, end = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            children.forEach { child ->
                                val on = child.uid in cal.childAccess
                                FilterChip(on, onClick = { action { repo.setCalendarAccess(cal, child.uid, !on) } },
                                    label = { Text(if (on) "${child.name} voit" else "${child.name} ne voit pas") })
                            }
                        }
                    }
                    if (!cal.isGoogle) {
                        Row2("Rappels sur ce téléphone", cal.id !in muted) {
                            muted = if (it) muted - cal.id else muted + cal.id
                            prefs.mutedCalendarIds = muted; FamillyWorker.runNow(ctx)
                        }
                    }
                    HorizontalDivider()
                }
            }
            if (isParent) item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { editing = FamilyCalendar() }, modifier = Modifier.fillMaxWidth()) { Text("Créer un agenda (ex. : Sport, École)") }
                    OutlinedButton(
                        onClick = { if (canRead) pickGoogle = true else askPerms() },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Partager un de mes agendas Google") }
                    Text("Les événements d'un agenda Google partagé sont recopiés depuis ce téléphone toutes les 15 minutes environ, " +
                        "sur un an. Ils restent modifiables uniquement dans Google Agenda.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            item {
                SectionTitle("Voir les agendas Familly dans Google Agenda")
                Card(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("L'appli recopie les événements choisis dans un de tes agendas Google. Ils apparaissent alors dans Google Agenda " +
                            "sur le web et tous tes appareils.")
                        Text("Conseil : crée d'abord un agenda vide nommé « Familly » sur calendar.google.com (Autres agendas > +), " +
                            "puis choisis-le ici. Ne choisis pas ton agenda principal.",
                            style = MaterialTheme.typography.bodySmall)
                        if (!canWrite) {
                            Button(onClick = { askPerms() }) { Text("Autoriser l'accès à l'agenda") }
                        }
                    }
                }
            }
            if (canWrite) {
                val sharedIn = calendars.filter { it.isGoogle && it.ownerUid == app.session.uid }.map { it.deviceCalendarId }.toSet()
                val targets = deviceCals.filter { it.writable && it.id !in sharedIn }
                item { Text("Agenda Google de destination", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 0.dp)) }
                item {
                    TargetRow("Ne rien copier", mirrorTarget <= 0L) {
                        mirrorTarget = 0; prefs.mirrorTargetCalendarId = 0; DeviceCalendars.clearMirror(ctx)
                    }
                }
                items(targets, key = { "t" + it.id }) { dc ->
                    TargetRow("${dc.name} (${dc.account})", mirrorTarget == dc.id) {
                        if (mirrorTarget != dc.id) DeviceCalendars.clearMirror(ctx)
                        mirrorTarget = dc.id; prefs.mirrorTargetCalendarId = dc.id; FamillyWorker.runNow(ctx)
                    }
                }
                if (mirrorTarget > 0) {
                    item { Text("Agendas à copier", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 0.dp)) }
                    items(calendars.filter { !it.isGoogle }, key = { "m" + it.id }) { cal ->
                        ListItem(
                            headlineContent = { Text(cal.name) },
                            leadingContent = { ColorDot(cal.color) },
                            trailingContent = {
                                Checkbox(cal.id in mirrored, onCheckedChange = {
                                    mirrored = if (it) mirrored + cal.id else mirrored - cal.id
                                    prefs.mirroredCalendarIds = mirrored; FamillyWorker.runNow(ctx)
                                })
                            },
                        )
                    }
                }
            }
            item { androidx.compose.foundation.layout.Spacer(Modifier.padding(24.dp)) }
        }
    }

    editing?.let { cal ->
        CalendarDialog(cal, onDismiss = { editing = null }) { saved -> action { repo.saveCalendar(saved) } }
    }
    deleting?.let { cal ->
        ConfirmDialog("Supprimer « ${cal.name} » ?", "Tous ses événements seront supprimés de l'appli (pas de Google Agenda).",
            onDismiss = { deleting = null }) { action { repo.deleteCalendar(cal.id) } }
    }
    if (pickGoogle) {
        GooglePickDialog(
            deviceCals.filter { dc -> calendars.none { it.isGoogle && it.ownerUid == app.session.uid && it.deviceCalendarId == dc.id } && dc.id != mirrorTarget },
            onDismiss = { pickGoogle = false },
        ) { dc ->
            action("Agenda partagé : les événements arrivent dans un instant.") {
                repo.saveCalendar(FamilyCalendar(name = dc.name, color = dc.color, source = "google", ownerUid = app.session.uid, deviceCalendarId = dc.id))
                FamillyWorker.runNow(ctx)
            }
        }
    }
}

@Composable
private fun Row2(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().padding(start = 56.dp, end = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked, onChange)
    }
}

@Composable
private fun TargetRow(label: String, selected: Boolean, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = { RadioButton(selected, onClick) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun CalendarDialog(cal: FamilyCalendar, onDismiss: () -> Unit, onSave: (FamilyCalendar) -> Unit) {
    var name by remember { mutableStateOf(cal.name) }
    var color by remember { mutableStateOf(cal.color) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (cal.id.isEmpty()) "Nouvel agenda" else "Modifier l'agenda") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nom") }, singleLine = true)
                ColorPicker(color) { color = it }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(cal.copy(name = name.trim(), color = color)); onDismiss() }) { Text("Enregistrer") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
private fun GooglePickDialog(cals: List<DeviceCalendar>, onDismiss: () -> Unit, onPick: (DeviceCalendar) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quel agenda Google partager ?") },
        text = {
            if (cals.isEmpty()) Text("Aucun agenda Google trouvé sur ce téléphone (ou tous sont déjà partagés).")
            else LazyColumn {
                items(cals, key = { it.id }) { dc ->
                    ListItem(
                        headlineContent = { Text(dc.name) },
                        supportingContent = { Text(dc.account) },
                        leadingContent = { ColorDot(dc.color, 14) },
                        modifier = Modifier.clickable { onPick(dc); onDismiss() },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
    )
}
