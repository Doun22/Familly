package fr.familly.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import fr.familly.app.MainActivity
import fr.familly.app.data.FamilyRepository
import fr.familly.app.data.toFamily
import fr.familly.app.domain.Recurrences
import fr.familly.app.model.ListType
import fr.familly.app.notify.Notifier
import fr.familly.app.notify.Prefs
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.ZoneId

/** Widget d'écran d'accueil : agenda du jour et liste de courses. */
class FamillyWidget : GlanceAppWidget() {

    private data class Data(val events: List<String>, val listName: String, val items: List<String>, val remaining: Int)

    private suspend fun load(context: Context): Data? {
        val user = FirebaseAuth.getInstance().currentUser ?: return null
        val db = FirebaseFirestore.getInstance()
        val fid = db.document("users/${user.uid}").get().await().getString("familyId") ?: return null
        val family = db.document("families/$fid").get().await().toFamily()
        val me = family.members[user.uid] ?: return null
        val repo = FamilyRepository(fid, user.uid, me.role)
        val zone = ZoneId.systemDefault()
        val from = LocalDate.now().atStartOfDay(zone).toInstant().toEpochMilli()
        val occ = Recurrences.occurrencesAll(repo.eventsOnce(), from, from + 86_400_000)
        val lists = repo.listsOnce()
        val pref = Prefs(context).widgetListId
        val list = lists.firstOrNull { it.id == pref } ?: lists.firstOrNull { it.type == ListType.SHOPPING }
        val items = list?.let { repo.itemsOnce(it.id).filter { i -> !i.checked } } ?: emptyList()
        return Data(
            events = occ.take(4).map { (if (it.event.allDay) "Journée" else Notifier.time(it.start)) + "  " + it.event.title },
            listName = list?.name ?: "Courses",
            items = items.sortedBy { it.addedAt }.take(5).map { it.text },
            remaining = items.size,
        )
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = runCatching { load(context) }.getOrNull()
        provideContent { Content(data) }
    }

    @Composable
    private fun Content(data: Data?) {
        val text = ColorProvider(Color(0xFF1C1B1F))
        val muted = ColorProvider(Color(0xFF5F5F6A))
        Column(
            modifier = GlanceModifier.fillMaxSize().background(Color(0xFFF4F2FA)).cornerRadius(20.dp).padding(12.dp)
                .clickable(actionStartActivity<MainActivity>()),
        ) {
            Text("Aujourd'hui", style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 15.sp, color = text))
            if (data == null) {
                Text("Ouvre Familly pour te connecter", style = TextStyle(color = muted, fontSize = 13.sp))
                return@Column
            }
            if (data.events.isEmpty()) Text("Rien de prévu", style = TextStyle(color = muted, fontSize = 13.sp))
            data.events.forEach { Text(it, style = TextStyle(color = text, fontSize = 13.sp), maxLines = 1) }
            Spacer(GlanceModifier.height(8.dp))
            Text("${data.listName} (${data.remaining})", style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 15.sp, color = text))
            if (data.items.isEmpty()) Text("Liste vide", style = TextStyle(color = muted, fontSize = 13.sp))
            data.items.forEach { Text("• $it", style = TextStyle(color = text, fontSize = 13.sp), maxLines = 1) }
        }
    }

    companion object {
        suspend fun refresh(context: Context) = FamillyWidget().updateAll(context)
    }
}

class FamillyWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FamillyWidget()
}
