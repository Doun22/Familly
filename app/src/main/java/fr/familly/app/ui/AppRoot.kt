package fr.familly.app.ui

import android.net.Uri
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import fr.familly.app.data.FamilyRepository
import fr.familly.app.data.SessionRepository
import fr.familly.app.data.SessionState
import fr.familly.app.notify.FamillyWorker
import fr.familly.app.ui.components.AppContext
import fr.familly.app.ui.components.LocalApp
import fr.familly.app.ui.screens.AgendaScreen
import fr.familly.app.ui.screens.BirthdayDetailScreen
import fr.familly.app.ui.screens.BirthdaysScreen
import fr.familly.app.ui.screens.CalendarsScreen
import fr.familly.app.ui.screens.ChoresScreen
import fr.familly.app.ui.screens.EventEditScreen
import fr.familly.app.ui.screens.FamilyScreen
import fr.familly.app.ui.screens.FamilySetupScreen
import fr.familly.app.ui.screens.GenerateShoppingScreen
import fr.familly.app.ui.screens.HomeScreen
import fr.familly.app.ui.screens.ListDetailScreen
import fr.familly.app.ui.screens.ListsScreen
import fr.familly.app.ui.screens.LoadingScreen
import fr.familly.app.ui.screens.MealsScreen
import fr.familly.app.ui.screens.MoreScreen
import fr.familly.app.ui.screens.RecipeDetailScreen
import fr.familly.app.ui.screens.RecipeEditScreen
import fr.familly.app.ui.screens.SettingsScreen
import fr.familly.app.ui.screens.SignInScreen
import fr.familly.app.ui.screens.StoreModeScreen
import fr.familly.app.ui.screens.StoreOrderScreen

/** Lien à ouvrir au démarrage (notification touchée, recette partagée depuis le navigateur). */
data class PendingNav(val route: String, val id: Long = System.nanoTime())

@Composable
fun AppRoot(sessionRepo: SessionRepository, pending: PendingNav?, onPendingConsumed: () -> Unit) {
    val state by sessionRepo.state.collectAsStateWithLifecycle(initialValue = SessionState.Loading)
    when (val s = state) {
        SessionState.Loading -> LoadingScreen()
        SessionState.SignedOut -> SignInScreen(sessionRepo)
        is SessionState.NoFamily -> FamilySetupScreen(sessionRepo, s.displayName)
        is SessionState.Ready -> {
            val snackbar = remember { SnackbarHostState() }
            val repo = remember(s.family.id, s.uid, s.role) { FamilyRepository(s.family.id, s.uid, s.role) }
            val app = AppContext(s, repo, sessionRepo, snackbar)
            val ctx = LocalContext.current
            LaunchedEffect(s.family.id) { FamillyWorker.schedule(ctx); FamillyWorker.runNow(ctx) }
            CompositionLocalProvider(LocalApp provides app) {
                MainScaffold(snackbar, pending, onPendingConsumed)
            }
        }
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab("home", "Accueil", Icons.Filled.Home),
    Tab("agenda", "Agenda", Icons.Filled.DateRange),
    Tab("meals", "Repas", Icons.Filled.Favorite),
    Tab("lists", "Listes", Icons.Filled.ShoppingCart),
    Tab("more", "Plus", Icons.Filled.Menu),
)

@Composable
private fun MainScaffold(snackbar: SnackbarHostState, pending: PendingNav?, onPendingConsumed: () -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
    val showBar = current in TABS.map { it.route }

    LaunchedEffect(pending?.id) {
        val p = pending ?: return@LaunchedEffect
        runCatching { if (p.route in TABS.map { it.route }) nav.goTab(p.route) else nav.navigate(p.route) }
        onPendingConsumed()
    }

    Scaffold(
        // Les écrans gèrent eux-mêmes la barre d'état ; on ne réserve ici que la barre d'onglets.
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (showBar) FamillyBottomBar(current) { nav.goTab(it) }
        },
    ) { padding ->
        NavHost(nav, startDestination = "home", modifier = Modifier.padding(padding).consumeWindowInsets(padding)) {
            composable("home") { HomeScreen(nav) }
            composable("agenda") { AgendaScreen(nav) }
            composable("meals") { MealsScreen(nav) }
            composable("lists") { ListsScreen(nav) }
            composable("more") { MoreScreen(nav) }

            composable(
                "event/{id}?date={date}",
                arguments = listOf(navArgument("id") { type = NavType.StringType }, navArgument("date") { type = NavType.StringType; defaultValue = "" }),
            ) { e -> EventEditScreen(nav, e.arguments?.getString("id") ?: "new", e.arguments?.getString("date").orEmpty()) }
            composable("calendars") { CalendarsScreen(nav) }

            composable("list/{id}") { e -> ListDetailScreen(nav, e.arguments?.getString("id").orEmpty()) }
            composable("store/{id}") { e -> StoreModeScreen(nav, e.arguments?.getString("id").orEmpty()) }
            composable("storeOrder/{id}") { e -> StoreOrderScreen(nav, e.arguments?.getString("id").orEmpty()) }

            composable("recipe/{id}") { e -> RecipeDetailScreen(nav, e.arguments?.getString("id").orEmpty()) }
            composable(
                "recipeEdit/{id}?url={url}",
                arguments = listOf(navArgument("id") { type = NavType.StringType }, navArgument("url") { type = NavType.StringType; defaultValue = "" }),
            ) { e -> RecipeEditScreen(nav, e.arguments?.getString("id") ?: "new", e.arguments?.getString("url").orEmpty()) }
            composable("generate") { GenerateShoppingScreen(nav) }

            composable("birthdays") { BirthdaysScreen(nav) }
            composable("birthday/{id}") { e -> BirthdayDetailScreen(nav, e.arguments?.getString("id").orEmpty()) }
            composable("chores") { ChoresScreen(nav) }
            composable("family") { FamilyScreen(nav) }
            composable("settings") { SettingsScreen(nav) }
        }
    }
}

/** Barre d'onglets du bas. */
@Composable
fun FamillyBottomBar(current: String?, onSelect: (String) -> Unit) {
    NavigationBar {
        TABS.forEach { tab ->
            NavigationBarItem(
                selected = current == tab.route,
                onClick = { onSelect(tab.route) },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(tab.label) },
            )
        }
    }
}

fun NavHostController.goTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

fun importRoute(url: String) = "recipeEdit/new?url=" + Uri.encode(url)
