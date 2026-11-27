package fr.familly.app.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import fr.familly.app.domain.IngredientParser
import fr.familly.app.domain.RecipeImporter
import fr.familly.app.domain.ShoppingCategories
import fr.familly.app.domain.ShoppingGenerator
import fr.familly.app.domain.ShoppingSuggestion
import fr.familly.app.model.FamilyList
import fr.familly.app.model.ListType
import fr.familly.app.model.Meal
import fr.familly.app.model.MealSlot
import fr.familly.app.model.Recipe
import fr.familly.app.ui.Formats
import fr.familly.app.ui.components.ConfirmDialog
import fr.familly.app.ui.components.DatePickDialog
import fr.familly.app.ui.components.EmptyState
import fr.familly.app.ui.components.LocalApp
import fr.familly.app.ui.components.SectionTitle
import fr.familly.app.ui.components.friendlyError
import fr.familly.app.ui.components.rememberAction
import fr.familly.app.ui.components.rememberFlow
import fr.familly.app.ui.importRoute
import java.time.DayOfWeek
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MealsScreen(nav: NavHostController) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var importing by remember { mutableStateOf(false) }
    var fabMenu by remember { mutableStateOf(false) }
    Scaffold(
        topBar = { TopAppBar(title = { Text("Repas") }) },
        floatingActionButton = {
            if (tab == 1) Box {
                FloatingActionButton(onClick = { fabMenu = true }) { Icon(Icons.Filled.Add, "Nouvelle recette") }
                DropdownMenu(fabMenu, { fabMenu = false }) {
                    DropdownMenuItem(text = { Text("Importer depuis un lien") }, onClick = { fabMenu = false; importing = true })
                    DropdownMenuItem(text = { Text("Saisir une recette") }, onClick = { fabMenu = false; nav.navigate("recipeEdit/new") })
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            TabRow(tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text("Planning") })
                Tab(tab == 1, { tab = 1 }, text = { Text("Recettes") })
            }
            if (tab == 0) WeekPlanner(nav) else RecipesList(nav)
        }
    }
    if (importing) ImportDialog(onDismiss = { importing = false }) { nav.navigate(importRoute(it)) }
}

@Composable
private fun ImportDialog(onDismiss: () -> Unit, onImport: (String) -> Unit) {
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Importer une recette") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Colle le lien d'une recette (Marmiton, 750g, CuisineAZ, Journal des Femmes…).", style = MaterialTheme.typography.bodySmall)
                Text("Astuce : depuis le navigateur, Partager > Familly importe directement.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(url, { url = it }, label = { Text("Lien") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
            }
        },
        confirmButton = {
            TextButton(enabled = RecipeImporter.extractUrl(url) != null, onClick = { onImport(url.trim()); onDismiss() }) { Text("Importer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

// ---------------- Planning de la semaine ----------------

@Composable
private fun WeekPlanner(nav: NavHostController) {
    val app = LocalApp.current
    val repo = app.repo
    val action = rememberAction()
    var weekStart by rememberSaveable { mutableStateOf(LocalDate.now().with(DayOfWeek.MONDAY).toString()) }
    val start = LocalDate.parse(weekStart)
    val end = start.plusDays(6)
    val meals by rememberFlow(repo, weekStart, initial = emptyList()) { repo.meals(start.toString(), end.toString()) }
    val recipes by rememberFlow(repo, initial = emptyList()) { repo.recipes() }
    var adding by remember { mutableStateOf<Pair<LocalDate, MealSlot>?>(null) }
    var selectedMeal by remember { mutableStateOf<Meal?>(null) }
    val defaultServings = app.session.family.members.size.coerceAtLeast(1)

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { weekStart = start.minusWeeks(1).toString() }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Semaine précédente") }
                Text("Du ${Formats.dayShort(start)} au ${Formats.dayShort(end)}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { weekStart = start.plusWeeks(1).toString() }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Semaine suivante") }
            }
            Button(onClick = { nav.navigate("generate") }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text("🛒  Générer la liste de courses")
            }
        }
        (0..6).forEach { i ->
            val d = start.plusDays(i.toLong())
            item(key = d.toString()) {
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(Formats.dayLong(d), style = MaterialTheme.typography.titleSmall,
                            color = if (d == LocalDate.now()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                        MealSlot.entries.forEach { slot ->
                            val here = meals.filter { it.date == d.toString() && it.slot == slot }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(slot.label, Modifier.width(48.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Column(Modifier.weight(1f)) {
                                    here.forEach { m ->
                                        Text("${m.title}  ·  ${m.servings} pers.", Modifier.clickable { selectedMeal = m }.padding(vertical = 6.dp))
                                    }
                                }
                                IconButton(onClick = { adding = d to slot }) { Icon(Icons.Filled.Add, "Ajouter un repas") }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    adding?.let { (d, slot) ->
        MealPickDialog(recipes, defaultServings, "${slot.label}, ${Formats.dayShort(d)}", onDismiss = { adding = null }) { recipe, title, servings ->
            action { repo.saveMeal(Meal(date = d.toString(), slot = slot, recipeId = recipe?.id.orEmpty(), title = recipe?.title ?: title, servings = servings)) }
        }
    }
    selectedMeal?.let { m ->
        AlertDialog(
            onDismissRequest = { selectedMeal = null },
            title = { Text(m.title) },
            text = { Text("${m.slot.label}, ${Formats.dayShort(LocalDate.parse(m.date))} · ${m.servings} personnes") },
            confirmButton = {
                if (m.recipeId.isNotEmpty()) TextButton(onClick = { selectedMeal = null; nav.navigate("recipe/${m.recipeId}") }) { Text("Voir la recette") }
            },
            dismissButton = {
                TextButton(onClick = { selectedMeal = null; action { repo.deleteMeal(m.id) } }) { Text("Retirer du planning") }
            },
        )
    }
}

@Composable
private fun MealPickDialog(
    recipes: List<Recipe>,
    defaultServings: Int,
    subtitle: String,
    onDismiss: () -> Unit,
    onPick: (Recipe?, String, Int) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var servings by remember { mutableIntStateOf(defaultServings) }
    val filtered = recipes.filter { query.isBlank() || IngredientParser.normalize(it.title).contains(IngredientParser.normalize(query)) }
        .sortedWith(compareBy({ !it.favorite }, { it.title.lowercase() }))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quel repas ?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(query, { query = it }, label = { Text("Chercher ou écrire (ex. : Restes)") }, singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, null) })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Personnes", Modifier.weight(1f))
                    TextButton(onClick = { if (servings > 1) servings-- }) { Text("−") }
                    Text("$servings")
                    TextButton(onClick = { servings++ }) { Text("+") }
                }
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    if (query.isNotBlank()) item {
                        ListItem(headlineContent = { Text("« ${query.trim()} » (sans recette)") },
                            modifier = Modifier.clickable { onPick(null, query.trim(), servings); onDismiss() })
                    }
                    items(filtered, key = { it.id }) { r ->
                        ListItem(
                            headlineContent = { Text(r.title) },
                            supportingContent = { Text(listOf(Formats.minutes(r.prepMinutes + r.cookMinutes), if (r.favorite) "★ favori" else "").filter { it.isNotBlank() }.joinToString(" · ")) },
                            modifier = Modifier.clickable { onPick(r, r.title, servings); onDismiss() },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

// ---------------- Recettes ----------------

@Composable
private fun RecipesList(nav: NavHostController) {
    val repo = LocalApp.current.repo
    val recipes by rememberFlow(repo, initial = emptyList()) { repo.recipes() }
    var query by rememberSaveable { mutableStateOf("") }
    var favOnly by rememberSaveable { mutableStateOf(false) }
    var tag by rememberSaveable { mutableStateOf("") }
    val tags = recipes.flatMap { it.tags }.groupingBy { it.lowercase() }.eachCount().entries.sortedByDescending { it.value }.take(12).map { it.key }
    val q = IngredientParser.normalize(query)
    val filtered = recipes.filter { r ->
        (!favOnly || r.favorite) && (tag.isEmpty() || r.tags.any { it.lowercase() == tag }) &&
            (q.isEmpty() || IngredientParser.normalize(r.title).contains(q) || r.ingredients.any { IngredientParser.normalize(it.name).contains(q) })
    }.sortedWith(compareBy({ !it.favorite }, { it.title.lowercase() }))

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            OutlinedTextField(query, { query = it }, placeholder = { Text("Recette ou ingrédient (ex. : courgette)") }, singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, null) }, modifier = Modifier.fillMaxWidth().padding(16.dp, 12.dp, 16.dp, 4.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(favOnly, { favOnly = !favOnly }, label = { Text("★ Favoris") })
                tags.forEach { t -> FilterChip(tag == t, { tag = if (tag == t) "" else t }, label = { Text(t) }) }
            }
        }
        if (recipes.isEmpty()) item { EmptyState("🍲", "Aucune recette", "Ajoute vos recettes de famille, ou importe-les depuis un site avec le bouton +.") }
        items(filtered, key = { it.id }) { r ->
            ListItem(
                headlineContent = { Text(r.title) },
                supportingContent = {
                    Text(listOf(Formats.minutes(r.prepMinutes + r.cookMinutes), "${r.servings} pers.", r.tags.take(2).joinToString(", ")).filter { it.isNotBlank() }.joinToString(" · "))
                },
                leadingContent = {
                    if (r.imageUrl.isNotBlank()) AsyncImage(r.imageUrl, null, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)))
                    else Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) { Text("🍽️", style = MaterialTheme.typography.headlineSmall) }
                },
                trailingContent = { if (r.favorite) Icon(Icons.Filled.Favorite, "Favori", tint = MaterialTheme.colorScheme.secondary) },
                modifier = Modifier.clickable { nav.navigate("recipe/${r.id}") },
            )
            HorizontalDivider()
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeDetailScreen(nav: NavHostController, recipeId: String) {
    val app = LocalApp.current
    val repo = app.repo
    val ctx = LocalContext.current
    val action = rememberAction()
    val recipes by rememberFlow(repo, initial = emptyList()) { repo.recipes() }
    val lists by rememberFlow(repo, initial = emptyList()) { repo.lists() }
    val r = recipes.firstOrNull { it.id == recipeId }
    var servings by remember(r?.id) { mutableIntStateOf(r?.servings ?: 4) }
    var confirmDelete by remember { mutableStateOf(false) }
    var toList by remember { mutableStateOf(false) }
    var planning by remember { mutableStateOf(false) }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(r?.title.orEmpty(), maxLines = 1) },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
            actions = {
                if (r != null) {
                    IconButton(onClick = { action { repo.saveRecipe(r.copy(favorite = !r.favorite)) } }) {
                        Icon(if (r.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Favori")
                    }
                    IconButton(onClick = { nav.navigate("recipeEdit/${r.id}") }) { Icon(Icons.Filled.Edit, "Modifier") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Supprimer") }
                }
            },
        )
    }) { pad ->
        if (r == null) { LoadingScreen(); return@Scaffold }
        val factor = servings.toDouble() / r.servings.coerceAtLeast(1)
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            if (r.imageUrl.isNotBlank()) item {
                AsyncImage(r.imageUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            }
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val times = listOfNotNull(
                        Formats.minutes(r.prepMinutes).takeIf { it.isNotEmpty() }?.let { "Préparation $it" },
                        Formats.minutes(r.cookMinutes).takeIf { it.isNotEmpty() }?.let { "Cuisson $it" },
                    )
                    if (times.isNotEmpty()) Text(times.joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (r.needsThaw) Text("❄️ À décongeler la veille", color = MaterialTheme.colorScheme.tertiary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { toList = true }) { Text("🛒 Ingrédients à la liste") }
                        OutlinedButton(onClick = { planning = true }) { Text("Planifier") }
                    }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Ingrédients", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { if (servings > 1) servings-- }) { Text("−") }
                    Text("$servings pers.")
                    TextButton(onClick = { servings++ }) { Text("+") }
                }
            }
            items(r.ingredients) { ing ->
                val text = if (ing.quantity == null) ing.raw
                else IngredientParser.formatLine(Math.round(ing.quantity * factor * 100) / 100.0, ing.unit, ing.name)
                Text("• $text", Modifier.padding(horizontal = 24.dp, vertical = 3.dp))
            }
            item { SectionTitle("Préparation") }
            items(r.steps.size) { i ->
                Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text("${i + 1}.", style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(28.dp))
                    Text(r.steps[i])
                }
            }
            if (r.sourceUrl.isNotBlank()) item {
                TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.sourceUrl))) }, modifier = Modifier.padding(8.dp)) {
                    Icon(Icons.Filled.Share, null); Text("  Voir la recette d'origine")
                }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }

    if (confirmDelete) ConfirmDialog("Supprimer la recette ?", "Elle disparaîtra pour toute la famille.", onDismiss = { confirmDelete = false }) {
        action { repo.deleteRecipe(recipeId); nav.popBackStack() }
    }
    if (toList && r != null) {
        val shoppingLists = lists.filter { it.type == ListType.SHOPPING }.sortedBy { it.createdAt }
        ChooseListDialog(shoppingLists, onDismiss = { toList = false }) { list ->
            val suggestions = ShoppingGenerator.aggregate(listOf(r to servings.toDouble() / r.servings.coerceAtLeast(1)), app.session.family.categoryOverrides)
            action("${suggestions.count { it.selectedByDefault }} articles ajoutés à « ${list.name} »") {
                suggestions.filter { it.selectedByDefault }.forEach { s -> repo.addItem(list.id, s.name, s.quantityText, s.category) }
            }
        }
    }
    if (planning && r != null) {
        DatePickDialog(LocalDate.now(), onDismiss = { planning = false }) { d ->
            action("Ajouté au planning du ${Formats.dayShort(d)} (soir)") {
                repo.saveMeal(Meal(date = d.toString(), slot = MealSlot.DINNER, recipeId = r.id, title = r.title, servings = servings))
            }
        }
    }
}

@Composable
private fun ChooseListDialog(lists: List<FamilyList>, onDismiss: () -> Unit, onPick: (FamilyList) -> Unit) {
    if (lists.size == 1) {
        LaunchedEffect(Unit) { onPick(lists.first()); onDismiss() }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dans quelle liste ?") },
        text = {
            if (lists.isEmpty()) Text("Aucune liste de courses. Crée-en une dans l'onglet Listes.")
            else Column { lists.forEach { l -> ListItem(headlineContent = { Text(l.name) }, modifier = Modifier.clickable { onPick(l); onDismiss() }) } }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeEditScreen(nav: NavHostController, recipeId: String, importUrl: String) {
    val repo = LocalApp.current.repo
    val action = rememberAction()
    val isNew = recipeId == "new"
    var base by remember { mutableStateOf(Recipe()) }
    var loading by remember { mutableStateOf(!isNew || importUrl.isNotBlank()) }
    var importError by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var servings by remember { mutableStateOf("4") }
    var prep by remember { mutableStateOf("") }
    var cook by remember { mutableStateOf("") }
    var ingredients by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var needsThaw by remember { mutableStateOf(false) }

    fun fill(r: Recipe) {
        base = r; title = r.title; servings = r.servings.toString()
        prep = r.prepMinutes.takeIf { it > 0 }?.toString().orEmpty(); cook = r.cookMinutes.takeIf { it > 0 }?.toString().orEmpty()
        ingredients = r.ingredients.joinToString("\n") { it.raw }; steps = r.steps.joinToString("\n\n"); tags = r.tags.joinToString(", ")
        needsThaw = r.needsThaw
    }

    LaunchedEffect(recipeId, importUrl) {
        try {
            if (!isNew) repo.recipe(recipeId)?.let { fill(it) }
            else if (importUrl.isNotBlank()) fill(RecipeImporter.import(importUrl))
        } catch (e: Exception) {
            importError = friendlyError(e)
        }
        loading = false
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(if (isNew) "Nouvelle recette" else "Modifier la recette") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
            actions = {
                TextButton(enabled = !loading && title.isNotBlank(), onClick = {
                    val r = base.copy(
                        title = title.trim(),
                        servings = servings.toIntOrNull()?.coerceIn(1, 50) ?: 4,
                        prepMinutes = prep.toIntOrNull() ?: 0,
                        cookMinutes = cook.toIntOrNull() ?: 0,
                        ingredients = ShoppingGenerator.ingredientsFromText(ingredients),
                        steps = steps.split(Regex("\\n\\s*\\n|\\n")).map { it.trim() }.filter { it.isNotEmpty() },
                        tags = tags.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                        needsThaw = needsThaw,
                    )
                    action {
                        val id = repo.saveRecipe(r)
                        nav.popBackStack()
                        if (isNew) nav.navigate("recipe/$id")
                    }
                }) { Text("Enregistrer") }
            },
        )
    }) { pad ->
        if (loading) {
            Column(Modifier.padding(pad).fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                if (importUrl.isNotBlank()) Text("Import de la recette…", Modifier.padding(16.dp))
            }
            return@Scaffold
        }
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            importError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (base.sourceUrl.isNotBlank()) Text("Importée : vérifie les ingrédients avant d'enregistrer.", color = MaterialTheme.colorScheme.tertiary)
            OutlinedTextField(title, { title = it }, label = { Text("Nom de la recette") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(servings, { servings = it.filter(Char::isDigit) }, label = { Text("Personnes") }, singleLine = true, modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(prep, { prep = it.filter(Char::isDigit) }, label = { Text("Prépa (min)") }, singleLine = true, modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(cook, { cook = it.filter(Char::isDigit) }, label = { Text("Cuisson (min)") }, singleLine = true, modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            OutlinedTextField(ingredients, { ingredients = it }, label = { Text("Ingrédients, un par ligne (ex. : 200 g de farine)") },
                minLines = 5, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(steps, { steps = it }, label = { Text("Étapes, une par ligne") }, minLines = 5, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            OutlinedTextField(tags, { tags = it }, label = { Text("Catégories, séparées par des virgules (ex. : rapide, végétarien)") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("À décongeler la veille")
                    Text("Rappel la veille au soir quand le plat est au planning", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(needsThaw, { needsThaw = it })
            }
        }
    }
}

/** Génère la liste de courses à partir des repas planifiés sur une période. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GenerateShoppingScreen(nav: NavHostController) {
    val app = LocalApp.current
    val repo = app.repo
    val action = rememberAction()
    val lists by rememberFlow(repo, initial = emptyList()) { repo.lists() }
    val shoppingLists = lists.filter { it.type == ListType.SHOPPING }.sortedBy { it.createdAt }
    var from by remember { mutableStateOf(LocalDate.now()) }
    var to by remember { mutableStateOf(LocalDate.now().plusDays(6)) }
    var picker by remember { mutableStateOf<String?>(null) }
    var suggestions by remember { mutableStateOf<List<ShoppingSuggestion>?>(null) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var mealCount by remember { mutableIntStateOf(0) }
    var targetId by remember { mutableStateOf("") }
    LaunchedEffect(shoppingLists.size) { if (targetId.isEmpty()) shoppingLists.firstOrNull()?.let { targetId = it.id } }

    LaunchedEffect(from, to) {
        suggestions = null
        val meals = runCatching { repo.mealsOnce(from.toString(), to.toString()) }.getOrDefault(emptyList())
        val recipes = runCatching { repo.recipesOnce() }.getOrDefault(emptyList()).associateBy { it.id }
        mealCount = meals.count { it.recipeId in recipes }
        val s = ShoppingGenerator.fromMeals(meals, recipes, app.session.family.categoryOverrides)
        suggestions = s
        selected = s.filter { it.selectedByDefault }.map { it.key }.toSet()
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Liste depuis le planning") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
        )
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(Modifier.padding(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Du")
                OutlinedButton(onClick = { picker = "from" }) { Text(Formats.dayShort(from)) }
                Text("au")
                OutlinedButton(onClick = { picker = "to" }) { Text(Formats.dayShort(to)) }
            }
            if (shoppingLists.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                shoppingLists.forEach { l -> FilterChip(targetId == l.id, { targetId = l.id }, label = { Text(l.name) }) }
            }
            val s = suggestions
            when {
                s == null -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                s.isEmpty() -> Box(Modifier.weight(1f)) {
                    EmptyState("📅", "Aucun repas avec recette sur cette période", "Planifie des recettes dans l'onglet Planning, puis reviens ici.")
                }
                else -> {
                    Text("$mealCount repas · décoche ce que tu as déjà. Les articles déjà dans la liste seront regroupés.",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp, 4.dp))
                    LazyColumn(Modifier.weight(1f)) {
                        s.groupBy { it.category }.forEach { (cat, catItems) ->
                            val c = ShoppingCategories.byKey(cat)
                            item(key = "h$cat") { SectionTitle("${c.emoji}  ${c.label}") }
                            items(catItems, key = { it.key }) { sug ->
                                ListItem(
                                    headlineContent = { Text(sug.name + if (sug.quantityText.isNotBlank()) "  ·  ${sug.quantityText}" else "") },
                                    supportingContent = { Text(sug.fromRecipes.joinToString(", ")) },
                                    leadingContent = {
                                        Checkbox(sug.key in selected, { on -> selected = if (on) selected + sug.key else selected - sug.key })
                                    },
                                    modifier = Modifier.clickable { selected = if (sug.key in selected) selected - sug.key else selected + sug.key },
                                )
                            }
                        }
                    }
                    Button(
                        enabled = selected.isNotEmpty() && targetId.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        onClick = {
                            val chosen = s.filter { it.key in selected }
                            action {
                                chosen.forEach { repo.addItem(targetId, it.name, it.quantityText, it.category) }
                                nav.popBackStack()
                                nav.navigate("list/$targetId")
                            }
                        },
                    ) { Text("Ajouter ${selected.size} article${if (selected.size > 1) "s" else ""}") }
                }
            }
        }
    }
    when (picker) {
        "from" -> DatePickDialog(from, { picker = null }) { from = it; if (to.isBefore(it)) to = it }
        "to" -> DatePickDialog(to, { picker = null }) { to = if (it.isBefore(from)) from else it }
    }
}
