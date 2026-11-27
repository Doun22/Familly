package fr.familly.app.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.navigation.NavHostController
import fr.familly.app.model.ListType
import fr.familly.app.notify.FamillyWorker
import fr.familly.app.notify.Notifier
import fr.familly.app.notify.Prefs
import fr.familly.app.ui.components.LocalApp
import fr.familly.app.ui.components.SectionTitle
import fr.familly.app.ui.components.rememberFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    val canNotify = remember(tick) { Notifier.canNotify(ctx) }
    val batteryOk = remember(tick) { ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val lists by rememberFlow(app.repo, initial = emptyList()) { app.repo.lists() }
    var widgetList by remember { mutableStateOf(prefs.widgetListId) }
    var toggles by remember { mutableStateOf(Prefs.Notif.entries.associateWith { prefs.isEnabled(it) }) }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Réglages") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } })
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            if (!canNotify || !batteryOk) item {
                Card(Modifier.fillMaxWidth().padding(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Column(Modifier.padding(16.dp)) {
                        if (!canNotify) {
                            Text("Les notifications sont bloquées sur ce téléphone.")
                            Button(onClick = {
                                if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }, modifier = Modifier.padding(top = 8.dp)) { Text("Autoriser les notifications") }
                        }
                        if (!batteryOk) {
                            Text("Pour recevoir les rappels à l'heure, laisse Familly fonctionner en arrière-plan (économie de batterie).",
                                modifier = Modifier.padding(top = if (!canNotify) 12.dp else 0.dp))
                            OutlinedButton(onClick = {
                                runCatching {
                                    ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
                                }
                            }, modifier = Modifier.padding(top = 8.dp)) { Text("Autoriser l'arrière-plan") }
                        }
                    }
                }
            }
            item { SectionTitle("Notifications sur ce téléphone") }
            items(Prefs.Notif.entries) { n ->
                ListItem(
                    headlineContent = { Text(n.label) },
                    supportingContent = { Text(n.description) },
                    trailingContent = {
                        Switch(toggles[n] == true, { on ->
                            prefs.setEnabled(n, on); toggles = toggles + (n to on)
                            if (n == Prefs.Notif.EVENT_REMINDERS) FamillyWorker.runNow(ctx)
                        })
                    },
                )
            }
            item {
                Text("Les nouveautés des autres membres arrivent en moins de 15 à 30 minutes environ (fonctionnement sans serveur, imposé par Android).",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp, 4.dp))
            }
            item { SectionTitle("Widget d'écran d'accueil : liste affichée") }
            items(lists.filter { it.type == ListType.SHOPPING || it.type == ListType.TODO }.sortedBy { it.createdAt }, key = { it.id }) { l ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(widgetList == l.id || (widgetList.isEmpty() && l == lists.firstOrNull { it.type == ListType.SHOPPING }), {
                        widgetList = l.id; prefs.widgetListId = l.id; FamillyWorker.runNow(ctx)
                    })
                    Text(l.name)
                }
            }
            item {
                Text("Pour ajouter le widget : appui long sur l'écran d'accueil > Widgets > Familly.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp, 4.dp))
            }
            item { SectionTitle("Compte") }
            item {
                ListItem(
                    headlineContent = { Text(app.session.me?.name.orEmpty()) },
                    supportingContent = { Text("${app.session.role.label} · ${app.session.family.name}") },
                )
                OutlinedButton(onClick = { app.sessionRepo.signOut() }, modifier = Modifier.padding(16.dp)) { Text("Se déconnecter") }
            }
            item {
                val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty()
                Text("Familly $version", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(16.dp))
            }
        }
    }
}
