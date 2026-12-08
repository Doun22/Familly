package fr.familly.app.preview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import fr.familly.app.data.FamilyRepository
import fr.familly.app.data.SessionRepository
import fr.familly.app.data.SessionState
import fr.familly.app.domain.IngredientParser
import fr.familly.app.domain.ShoppingCategories
import fr.familly.app.model.Birthday
import fr.familly.app.model.CalendarEvent
import fr.familly.app.model.Chore
import fr.familly.app.model.ChoreLog
import fr.familly.app.model.Family
import fr.familly.app.model.FamilyCalendar
import fr.familly.app.model.FamilyList
import fr.familly.app.model.GiftIdea
import fr.familly.app.model.ListItem
import fr.familly.app.model.ListType
import fr.familly.app.model.Meal
import fr.familly.app.model.MealSlot
import fr.familly.app.model.Member
import fr.familly.app.model.Recipe
import fr.familly.app.model.Recurrence
import fr.familly.app.model.Role
import fr.familly.app.ui.FamillyBottomBar
import fr.familly.app.ui.Formats
import fr.familly.app.ui.components.AppContext
import fr.familly.app.ui.components.LocalApp
import fr.familly.app.ui.screens.AgendaScreen
import fr.familly.app.ui.screens.BirthdayDetailScreen
import fr.familly.app.ui.screens.ChoresScreen
import fr.familly.app.ui.screens.HomeScreen
import fr.familly.app.ui.screens.ListDetailScreen
import fr.familly.app.ui.screens.ListsScreen
import fr.familly.app.ui.screens.MealsScreen
import fr.familly.app.ui.screens.RecipeDetailScreen
import fr.familly.app.ui.screens.StoreModeScreen
import fr.familly.app.ui.theme.FamillyTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/**
 * Aperçus des vrais écrans de l'appli, avec une famille d'exemple (aucune donnée réelle).
 * Générer les images : ./gradlew :app:recordPaparazziDebug --tests 'fr.familly.app.preview.*'
 * Résultat : app/src/test/snapshots/images/
 */
class ScreenshotsTest {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.Light.NoActionBar")

    private val today = LocalDate.now()
    private fun at(d: LocalDate, h: Int, m: Int = 0) = Formats.millis(d.atTime(LocalTime.of(h, m)))

    private val members = listOf(
        Member("papa", "Papa", Role.PARENT, 0xFF1E88E5),
        Member("maman", "Maman", Role.PARENT, 0xFFE53935),
        Member("lea", "Léa", Role.CHILD, 0xFF43A047),
    ).associateBy { it.uid }
    private val family = Family("f1", "Notre famille", members, emptyMap())

    private val calendars = listOf(
        FamilyCalendar("famille", "Famille", 0xFF3F51B5, childAccess = listOf("lea")),
        FamilyCalendar("sport", "Sport et activités", 0xFF00897B, childAccess = listOf("lea")),
        FamilyCalendar("travail", "Travail Papa", 0xFFFB8C00, source = "google", ownerUid = "papa"),
    )

    private val events = listOf(
        CalendarEvent("e1", "famille", "Dentiste Léa", at(today, 8, 30), at(today, 9, 15), location = "Cabinet Dr Morel"),
        CalendarEvent("e2", "travail", "Réunion projet", at(today, 14), at(today, 15, 30), source = "google"),
        CalendarEvent("e3", "sport", "Basket", at(today.minusDays(7), 18), at(today.minusDays(7), 19, 30), recurrence = Recurrence.WEEKLY, location = "Gymnase"),
        CalendarEvent("e4", "famille", "Repas chez Mamie", Formats.millis(today.plusDays(2)), Formats.millis(today.plusDays(3)), allDay = true),
        CalendarEvent("e5", "sport", "Piscine", at(today.plusDays(4), 10), at(today.plusDays(4), 11), recurrence = Recurrence.WEEKLY),
        CalendarEvent("e6", "famille", "Réunion parents-profs", at(today.plusDays(6), 17, 30), at(today.plusDays(6), 18, 30)),
        CalendarEvent("e7", "travail", "Déplacement Lyon", Formats.millis(today.plusDays(10)), Formats.millis(today.plusDays(12)), allDay = true, source = "google"),
    )

    private val quiche = Recipe(
        id = "quiche", title = "Quiche lorraine", servings = 6, prepMinutes = 20, cookMinutes = 40,
        ingredients = listOf("1 pâte brisée", "200 g de lardons", "3 œufs", "20 cl de crème fraîche", "20 cl de lait", "Sel, poivre", "1 pincée de muscade")
            .map { IngredientParser.parse(it) },
        steps = listOf(
            "Préchauffer le four à 180 °C.",
            "Faire revenir les lardons à la poêle, sans matière grasse.",
            "Battre les œufs avec la crème, le lait, le sel, le poivre et la muscade.",
            "Étaler la pâte dans un moule, répartir les lardons, verser l'appareil.",
            "Cuire 40 minutes, jusqu'à ce que la quiche soit dorée.",
        ),
        tags = listOf("plat", "facile"), favorite = true,
    )
    private val recipes = listOf(
        quiche,
        Recipe(id = "lasagnes", title = "Lasagnes à la bolognaise", servings = 4, prepMinutes = 30, cookMinutes = 45, needsThaw = true),
        Recipe(id = "crepes", title = "Crêpes", servings = 4, prepMinutes = 10, cookMinutes = 20),
    )

    private val meals = listOf(
        Meal("m1", today.toString(), MealSlot.DINNER, "lasagnes", "Lasagnes à la bolognaise", 3),
        Meal("m2", today.plusDays(1).toString(), MealSlot.LUNCH, "quiche", "Quiche lorraine", 3),
        Meal("m3", today.plusDays(1).toString(), MealSlot.DINNER, "", "Restes", 3),
        Meal("m4", today.plusDays(2).toString(), MealSlot.LUNCH, "", "Chez Mamie", 3),
        Meal("m5", today.plusDays(3).toString(), MealSlot.DINNER, "crepes", "Crêpes", 3),
    ).let { list ->
        val weekStart = today.with(java.time.DayOfWeek.MONDAY)
        list + Meal("m6", weekStart.toString(), MealSlot.DINNER, "", "Soupe de légumes", 3)
    }

    private val shopping = FamilyList("courses", "Courses", ListType.SHOPPING, listOf("lea"), ShoppingCategories.defaultOrder, "papa", 1)
    private val items = listOf(
        "Pommes" to "1 kg", "Tomates cerises" to "", "Baguette" to "2", "Lait" to "2 l", "Œufs" to "12",
        "Emmental râpé" to "", "Lardons" to "200 g", "Spaghetti" to "", "Café" to "", "Liquide vaisselle" to "",
        "Dentifrice" to "", "Jus d'orange" to "1 l", "Glace vanille" to "",
    ).mapIndexed { i, (t, q) ->
        ListItem("i$i", t, q, ShoppingCategories.categorize(t), checked = i in setOf(2, 9), addedBy = if (i % 3 == 0) "maman" else "lea", addedAt = i.toLong())
    }

    private val birthdays = listOf(
        Birthday("b1", "Mamie", today.plusDays(5).dayOfMonth, today.plusDays(5).monthValue, 1952, notes = "Aime le jardinage et les romans policiers."),
        Birthday("b2", "Léa", 14, 3, 2014, memberUid = "lea"),
    )
    private val gifts = listOf(
        GiftIdea("g1", "Gants de jardinage", false, "maman"),
        GiftIdea("g2", "Dernier roman de son auteur préféré", false, "papa"),
        GiftIdea("g3", "Bouquet de fleurs", true, "papa"),
    )

    private val chores = listOf(
        Chore("c1", "Ranger sa chambre", "lea", Recurrence.WEEKLY, 2, today.toString()),
        Chore("c2", "Sortir les poubelles", "papa", Recurrence.WEEKLY, 1, today.toString()),
        Chore("c3", "Vider le lave-vaisselle", "lea", Recurrence.DAILY, 1, today.toString()),
        Chore("c4", "Arroser les plantes", "maman", Recurrence.WEEKLY, 1, today.plusDays(3).toString()),
    )
    private val log = listOf(
        ChoreLog("l1", "c1", "Ranger sa chambre", "lea", 2, 1), ChoreLog("l2", "c3", "Vider le lave-vaisselle", "lea", 1, 2),
        ChoreLog("l3", "c3", "Vider le lave-vaisselle", "lea", 1, 3), ChoreLog("l4", "c2", "Sortir les poubelles", "papa", 1, 4),
        ChoreLog("l5", "c4", "Arroser les plantes", "maman", 1, 5), ChoreLog("l6", "c3", "Vider le lave-vaisselle", "lea", 1, 6),
    )

    /** Dépôt factice : les écrans réels lisent ces données comme s'ils lisaient Firestore. */
    private val allLists = listOf(
        shopping,
        FamilyList("todo", "À faire", ListType.TODO, createdBy = "papa", createdAt = 2),
        FamilyList("college", "Affaires pour le collège", ListType.OTHER, listOf("lea"), createdBy = "lea", createdAt = 3),
    )

    private inner class FakeRepo(private val me: String, role: Role) : FamilyRepository("f1", me, role) {
        private fun <T> of(v: T): Flow<T> = MutableStateFlow(v)
        override fun calendars() = of(calendars)
        override fun events() = of(events)
        override fun lists() = of(allLists.filter { me != "lea" || "lea" in it.childAccess })
        override fun items(listId: String) = of(if (listId == "courses") items else emptyList())
        override fun recipes() = of(recipes)
        override fun meals(from: String, to: String) = of(meals.filter { it.date in from..to })
        override fun birthdays() = of(birthdays)
        override fun gifts(birthdayId: String) = of(gifts)
        override fun chores() = of(chores)
        override fun choreLog(sinceMillis: Long) = of(log)
    }

    private fun shot(name: String, tab: String?, uid: String = "papa", content: @Composable (NavHostController) -> Unit) {
        paparazzi.snapshot(name) {
            val ctx = LocalContext.current
            val app = AppContext(
                SessionState.Ready(uid, family), FakeRepo(uid, members.getValue(uid).role), SessionRepository(ctx), SnackbarHostState(),
            )
            FamillyTheme(dynamic = false) {
                CompositionLocalProvider(LocalApp provides app) {
                    val nav = rememberNavController()
                    Scaffold(
                        contentWindowInsets = WindowInsets(0),
                        bottomBar = { if (tab != null) FamillyBottomBar(tab) {} },
                    ) { p -> Box(Modifier.padding(p)) { content(nav) } }
                }
            }
        }
    }

    @Test fun accueil() = shot("01_accueil", "home") { HomeScreen(it) }
    @Test fun agenda() = shot("02_agenda", "agenda") { AgendaScreen(it) }
    @Test fun repas() = shot("03_repas_planning", "meals") { MealsScreen(it) }
    @Test fun recette() = shot("04_recette", null) { RecipeDetailScreen(it, "quiche") }
    @Test fun courses() = shot("05_liste_courses", null) { ListDetailScreen(it, "courses") }
    @Test fun magasin() = shot("06_mode_magasin", null) { StoreModeScreen(it, "courses") }
    @Test fun anniversaire() = shot("07_anniversaire", null) { BirthdayDetailScreen(it, "b1") }
    @Test fun anniversaireCache() = shot("08_anniversaire_vu_par_lea", null, uid = "lea") { BirthdayDetailScreen(it, "b2") }
    @Test fun taches() = shot("09_taches", null) { ChoresScreen(it) }
    @Test fun listes() = shot("10_listes", "lists") { ListsScreen(it) }
    @Test fun listesLea() = shot("11_listes_vu_par_lea", "lists", uid = "lea") { ListsScreen(it) }
}
