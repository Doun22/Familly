package fr.familly.app.ui.screens

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import fr.familly.app.domain.IngredientParser
import fr.familly.app.domain.ShoppingCategories
import fr.familly.app.model.FamilyList
import fr.familly.app.model.ListItem as Item
import fr.familly.app.model.ListType
import fr.familly.app.model.Role
import fr.familly.app.ui.components.ConfirmDialog
import fr.familly.app.ui.components.EmptyState
import fr.familly.app.ui.components.LocalApp
import fr.familly.app.ui.components.TextInputDialog
import fr.familly.app.ui.components.rememberAction
import fr.familly.app.ui.components.rememberFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListsScreen(nav: NavHostController) {
    val app = LocalApp.current
    val repo = app.repo
    val action = rememberAction()
    val lists by rememberFlow(repo, initial = emptyList()) { repo.lists() }
    var creating by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Listes") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = { creating = true }) { Icon(Icons.Filled.Add, "Nouvelle liste") }
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            if (lists.isEmpty()) item { EmptyState("📝", "Aucune liste", if (app.session.isParent) "Crée ta première liste avec +." else "Crée ta liste avec +, ou demande à un parent de t'en partager une.") }
            items(lists.sortedBy { it.createdAt }, key = { it.id }) { l ->
                ListRowWithCount(l) { nav.navigate("list/${l.id}") }
                HorizontalDivider()
            }
        }
    }
    if (creating) NewListDialog(childNote = !app.session.isParent, onDismiss = { creating = false }) { name, type ->
        action { repo.saveList(FamilyList(name = name, type = type, storeOrder = if (type == ListType.SHOPPING) ShoppingCategories.defaultOrder else emptyList())) }
    }
}

@Composable
private fun ListRowWithCount(list: FamilyList, onClick: () -> Unit) {
    val app = LocalApp.current
    val repo = app.repo
    val items by rememberFlow(repo, list.id, initial = emptyList()) { repo.items(list.id) }
    val remaining = items.count { !it.checked }
    val author = app.session.family.member(list.createdBy)
    val owner = when {
        author == null || author.role != Role.CHILD -> ""
        list.createdBy == app.session.uid -> " · ma liste"
        else -> " · liste de ${author.name}"
    }
    ListItem(
        headlineContent = { Text(list.name) },
        supportingContent = { Text("${list.type.label} · $remaining à prendre/faire$owner") },
        leadingContent = { Text(if (list.type == ListType.SHOPPING) "🛒" else if (list.type == ListType.TODO) "✅" else "📝", fontSize = 24.sp) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun NewListDialog(childNote: Boolean, onDismiss: () -> Unit, onCreate: (String, ListType) -> Unit) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(ListType.SHOPPING) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nouvelle liste") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nom (ex. : Courses Lidl, Vacances)") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ListType.entries.forEach { t -> FilterChip(type == t, { type = t }, label = { Text(t.label) }) }
                }
                if (type == ListType.SHOPPING) Text("Les articles seront classés automatiquement par rayon.", style = MaterialTheme.typography.bodySmall)
                if (childNote) Text("Tes parents pourront aussi voir cette liste.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onCreate(name.trim(), type); onDismiss() }) { Text("Créer") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

/** Découpe "2 kg pommes" en quantité "2 kg" et nom "pommes". */
private fun splitInput(raw: String): Pair<String, String> {
    val ing = IngredientParser.parse(raw)
    return if (ing.quantity != null && ing.name.isNotBlank() && ing.name != raw.trim()) {
        ing.name to IngredientParser.formatQuantity(ing.quantity, ing.unit)
    } else raw.trim() to ""
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun ListDetailScreen(nav: NavHostController, listId: String) {
    val app = LocalApp.current
    val repo = app.repo
    val action = rememberAction()
    val lists by rememberFlow(repo, initial = emptyList()) { repo.lists() }
    val list = lists.firstOrNull { it.id == listId }
    val items by rememberFlow(repo, listId, initial = emptyList()) { repo.items(listId) }
    var input by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Item?>(null) }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val overrides = app.session.family.categoryOverrides
    val isShopping = list?.type == ListType.SHOPPING
    // Un parent gère toutes les listes ; un enfant gère celles qu'il a créées.
    val canManage = app.session.isParent || (list != null && list.createdBy == app.session.uid)

    fun add() {
        val raw = input.trim()
        if (raw.isEmpty()) return
        input = ""
        raw.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.forEach { part ->
            val (name, qty) = splitInput(part)
            action { repo.addItem(listId, name, qty, if (isShopping) null else "", overrides) }
        }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(list?.name ?: "") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
            actions = {
                if (isShopping) IconButton(onClick = { nav.navigate("store/$listId") }) { Icon(Icons.Filled.ShoppingCart, "Mode magasin") }
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Options") }
                DropdownMenu(menu, { menu = false }) {
                    if (isShopping) DropdownMenuItem(text = { Text("Mode magasin") }, onClick = { menu = false; nav.navigate("store/$listId") })
                    if (isShopping && canManage) DropdownMenuItem(text = { Text("Ordre des rayons de mon magasin") }, onClick = { menu = false; nav.navigate("storeOrder/$listId") })
                    DropdownMenuItem(text = { Text("Retirer les articles cochés") }, onClick = { menu = false; confirmClear = true })
                    if (canManage) {
                        DropdownMenuItem(text = { Text("Renommer") }, onClick = { menu = false; renaming = true })
                        DropdownMenuItem(text = { Text("Supprimer la liste") }, onClick = { menu = false; confirmDelete = true })
                    }
                }
            },
        )
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    input, { input = it }, modifier = Modifier.weight(1f), singleLine = true,
                    placeholder = { Text(if (isShopping) "Ajouter (ex. : 2 kg pommes, lait)" else "Ajouter un élément") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                )
                IconButton(onClick = { add() }) { Icon(Icons.Filled.Add, "Ajouter") }
            }
            if (app.session.isParent && list != null && app.session.family.children.isNotEmpty()) {
                FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // On ne retire pas à un enfant l'accès à sa propre liste : il la perdrait.
                    app.session.family.children.filter { it.uid != list.createdBy }.forEach { child ->
                        val on = child.uid in list.childAccess
                        FilterChip(on, { action { repo.setListAccess(list, child.uid, !on) } },
                            label = { Text(if (on) "${child.name} voit cette liste" else "Cachée à ${child.name}") })
                    }
                }
            }
            val unchecked = items.filter { !it.checked }
            val checked = items.filter { it.checked }.sortedByDescending { it.checkedAt }
            LazyColumn(Modifier.fillMaxSize()) {
                if (items.isEmpty()) item { EmptyState(if (isShopping) "🧺" else "📋", "Liste vide", "Tape un article ci-dessus. Astuce : sépare plusieurs articles par des virgules.") }
                if (isShopping) {
                    val order = ShoppingCategories.orderFor(list?.storeOrder ?: emptyList())
                    unchecked.groupBy { it.category.ifEmpty { ShoppingCategories.OTHER } }
                        .toSortedMap(compareBy { order.indexOf(it).let { i -> if (i < 0) 999 else i } })
                        .forEach { (cat, catItems) ->
                            val c = ShoppingCategories.byKey(cat)
                            stickyHeader(key = "h$cat") {
                                Text("${c.emoji}  ${c.label}", style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp, 8.dp))
                            }
                            items(catItems.sortedBy { it.text.lowercase() }, key = { it.id }) { item ->
                                ItemRow(item, app.session.family.member(item.addedBy)?.name, onCheck = { action { repo.setChecked(listId, item, it) } }) { editing = item }
                            }
                        }
                } else {
                    items(unchecked.sortedBy { it.addedAt }, key = { it.id }) { item ->
                        ItemRow(item, app.session.family.member(item.addedBy)?.name, onCheck = { action { repo.setChecked(listId, item, it) } }) { editing = item }
                    }
                }
                if (checked.isNotEmpty()) {
                    item { Text("Cochés (${checked.size})", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp)) }
                    items(checked, key = { "c" + it.id }) { item ->
                        ItemRow(item, null, onCheck = { action { repo.setChecked(listId, item, it) } }) { editing = item }
                    }
                }
                item { Spacer(Modifier.height(48.dp)) }
            }
        }
    }

    editing?.let { item ->
        ItemDialog(item, isShopping, onDismiss = { editing = null },
            onDelete = { action { repo.deleteItem(listId, item.id) } },
            onSave = { updated ->
                action {
                    if (isShopping && updated.category != item.category) repo.recategorize(listId, item, updated.category)
                    repo.updateItem(listId, updated)
                }
            })
    }
    if (renaming && list != null) TextInputDialog("Renommer la liste", list.name, "Nom", onDismiss = { renaming = false }) {
        action { repo.saveList(list.copy(name = it)) }
    }
    if (confirmDelete) ConfirmDialog("Supprimer la liste ?", "La liste et tous ses articles seront supprimés pour toute la famille.", onDismiss = { confirmDelete = false }) {
        action { repo.deleteList(listId); nav.popBackStack() }
    }
    if (confirmClear) ConfirmDialog("Retirer les articles cochés ?", "Ils seront supprimés de la liste.", confirm = "Retirer", onDismiss = { confirmClear = false }) {
        action { repo.clearChecked(listId) }
    }
}

@Composable
private fun ItemRow(item: Item, addedBy: String?, onCheck: (Boolean) -> Unit, onClick: () -> Unit) {
    ListItem(
        headlineContent = {
            Text(item.text, textDecoration = if (item.checked) TextDecoration.LineThrough else null,
                color = if (item.checked) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface)
        },
        supportingContent = {
            val parts = listOfNotNull(item.quantity.takeIf { it.isNotBlank() }, item.note.takeIf { it.isNotBlank() }, addedBy?.let { "par $it" })
            if (parts.isNotEmpty()) Text(parts.joinToString(" · "))
        },
        leadingContent = { Checkbox(item.checked, onCheckedChange = onCheck) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemDialog(item: Item, isShopping: Boolean, onDismiss: () -> Unit, onDelete: () -> Unit, onSave: (Item) -> Unit) {
    var text by remember { mutableStateOf(item.text) }
    var qty by remember { mutableStateOf(item.quantity) }
    var note by remember { mutableStateOf(item.note) }
    var cat by remember { mutableStateOf(item.category.ifEmpty { ShoppingCategories.OTHER }) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Article") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 480.dp)) {
                item { OutlinedTextField(text, { text = it }, label = { Text("Nom") }, singleLine = true) }
                item { OutlinedTextField(qty, { qty = it }, label = { Text("Quantité") }, singleLine = true) }
                item { OutlinedTextField(note, { note = it }, label = { Text("Précision (marque, taille…)") }, singleLine = true) }
                if (isShopping) {
                    item { Text("Rayon (la correction sera retenue pour la famille)", style = MaterialTheme.typography.labelMedium) }
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ShoppingCategories.ALL.forEach { c -> FilterChip(cat == c.key, { cat = c.key }, label = { Text("${c.emoji} ${c.label}") }) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank(), onClick = {
                onSave(item.copy(text = text.trim(), quantity = qty.trim(), note = note.trim(), category = if (isShopping) cat else item.category)); onDismiss()
            }) { Text("Enregistrer") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onDelete(); onDismiss() }) { Text("Supprimer") }
                TextButton(onClick = onDismiss) { Text("Annuler") }
            }
        },
    )
}

/** Mode magasin : gros caractères, écran toujours allumé, articles triés dans l'ordre des rayons. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreModeScreen(nav: NavHostController, listId: String) {
    val app = LocalApp.current
    val repo = app.repo
    val action = rememberAction()
    val ctx = LocalContext.current
    val lists by rememberFlow(repo, initial = emptyList()) { repo.lists() }
    val list = lists.firstOrNull { it.id == listId }
    val items by rememberFlow(repo, listId, initial = emptyList()) { repo.items(listId) }
    var confirmFinish by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val window = (ctx as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    val order = ShoppingCategories.orderFor(list?.storeOrder ?: emptyList())
    val todo = items.filter { !it.checked }
        .sortedWith(compareBy({ order.indexOf(it.category.ifEmpty { ShoppingCategories.OTHER }).let { i -> if (i < 0) 999 else i } }, { it.text.lowercase() }))
    val done = items.filter { it.checked }
    val progress = if (items.isEmpty()) 0f else done.size.toFloat() / items.size

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("🛒 ${list?.name.orEmpty()}  ${done.size}/${items.size}") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
        )
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            LazyColumn(Modifier.weight(1f)) {
                var lastCat: String? = null
                todo.forEach { item ->
                    val cat = item.category.ifEmpty { ShoppingCategories.OTHER }
                    if (cat != lastCat) {
                        val c = ShoppingCategories.byKey(cat)
                        item(key = "h$cat") {
                            Text("${c.emoji}  ${c.label}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp))
                        }
                        lastCat = cat
                    }
                    item(key = item.id) {
                        Row(
                            Modifier.fillMaxWidth().clickable { action { repo.setChecked(listId, item, true) } }.padding(16.dp, 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(item.text, fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            if (item.quantity.isNotBlank()) Text(item.quantity, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HorizontalDivider()
                    }
                }
                if (todo.isEmpty() && items.isNotEmpty()) item { EmptyState("🎉", "Tout est dans le panier !", "Tu peux terminer les courses.") }
                if (done.isNotEmpty()) {
                    item { Text("Dans le panier", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(16.dp)) }
                    items(done, key = { "d" + it.id }) { item ->
                        Row(
                            Modifier.fillMaxWidth().clickable { action { repo.setChecked(listId, item, false) } }.padding(16.dp, 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Text(item.text, fontSize = 18.sp, textDecoration = TextDecoration.LineThrough, color = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                }
            }
            if (done.isNotEmpty()) Button(onClick = { confirmFinish = true }, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Terminer les courses")
            }
        }
    }
    if (confirmFinish) ConfirmDialog("Terminer les courses ?", "Les ${done.size} articles du panier seront retirés de la liste.", confirm = "Terminer",
        onDismiss = { confirmFinish = false }) {
        action { repo.clearChecked(listId); nav.popBackStack() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreOrderScreen(nav: NavHostController, listId: String) {
    val repo = LocalApp.current.repo
    val action = rememberAction()
    val lists by rememberFlow(repo, initial = emptyList()) { repo.lists() }
    val list = lists.firstOrNull { it.id == listId }
    var order by remember(list?.id) { mutableStateOf(ShoppingCategories.orderFor(list?.storeOrder ?: emptyList())) }

    fun move(i: Int, delta: Int) {
        val j = i + delta
        if (j !in order.indices) return
        order = order.toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Ordre des rayons") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
            actions = {
                TextButton(enabled = list != null, onClick = { action("Ordre enregistré") { repo.saveList(list!!.copy(storeOrder = order)); nav.popBackStack() } }) { Text("Enregistrer") }
            },
        )
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item {
                Text("Range les rayons dans l'ordre où tu les parcours dans ton magasin. La liste et le mode magasin suivront cet ordre.",
                    modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(order.size, key = { order[it] }) { i ->
                val c = ShoppingCategories.byKey(order[i])
                ListItem(
                    headlineContent = { Text("${c.emoji}  ${c.label}") },
                    leadingContent = { Text("${i + 1}", style = MaterialTheme.typography.titleMedium) },
                    trailingContent = {
                        Row {
                            IconButton(onClick = { move(i, -1) }, enabled = i > 0) { Icon(Icons.Filled.KeyboardArrowUp, "Monter") }
                            IconButton(onClick = { move(i, 1) }, enabled = i < order.lastIndex) { Icon(Icons.Filled.KeyboardArrowDown, "Descendre") }
                        }
                    },
                )
            }
        }
    }
}
