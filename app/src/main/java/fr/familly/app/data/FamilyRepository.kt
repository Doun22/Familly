package fr.familly.app.data

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import fr.familly.app.domain.IngredientParser
import fr.familly.app.domain.Recurrences
import fr.familly.app.domain.ShoppingCategories
import fr.familly.app.domain.ShoppingGenerator
import fr.familly.app.model.Birthday
import fr.familly.app.model.CalendarEvent
import fr.familly.app.model.Chore
import fr.familly.app.model.ChoreLog
import fr.familly.app.model.FamilyCalendar
import fr.familly.app.model.FamilyList
import fr.familly.app.model.GiftIdea
import fr.familly.app.model.ListItem
import fr.familly.app.model.Meal
import fr.familly.app.model.Recipe
import fr.familly.app.model.Role
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.time.LocalDate

/**
 * Accès aux données d'une famille. Un enfant ne lit que ce qui lui est ouvert
 * (champ childAccess) : les requêtes sont filtrées ici ET verrouillées par les
 * règles de sécurité Firestore (fichier firestore.rules).
 */
open class FamilyRepository(
    val familyId: String,
    val uid: String,
    val role: Role,
    private val dbOverride: FirebaseFirestore? = null,
) {
    // Initialisation paresseuse : permet de créer un dépôt factice (aperçus) sans Firebase.
    private val db by lazy { dbOverride ?: FirebaseFirestore.getInstance() }
    private val fam by lazy { db.collection("families").document(familyId) }
    private val isParent get() = role == Role.PARENT

    val calendarsRef: CollectionReference get() = fam.collection("calendars")
    val eventsRef: CollectionReference get() = fam.collection("events")
    val listsRef: CollectionReference get() = fam.collection("lists")
    fun itemsRef(listId: String) = listsRef.document(listId).collection("items")
    private val recipesRef get() = fam.collection("recipes")
    private val mealsRef get() = fam.collection("meals")
    private val birthdaysRef get() = fam.collection("birthdays")
    private val choresRef get() = fam.collection("chores")
    private val choreLogRef get() = fam.collection("choreLog")

    /** Requête visible par l'utilisateur courant (tout pour un parent, filtrée pour un enfant). */
    private fun visible(ref: CollectionReference): Query =
        if (isParent) ref else ref.whereArrayContains("childAccess", uid)

    private fun <T> Query.flow(map: (DocumentSnapshot) -> T): Flow<List<T>> = callbackFlow {
        val reg = addSnapshotListener { snap, err ->
            if (err != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            trySend(snap?.documents?.map(map) ?: emptyList())
        }
        awaitClose { reg.remove() }
    }

    // ---------- Agendas & événements ----------

    open fun calendars() = visible(calendarsRef).flow { it.toCalendar() }
    open fun events() = visible(eventsRef).flow { it.toEvent() }

    suspend fun calendarsOnce() = visible(calendarsRef).get().await().documents.map { it.toCalendar() }
    suspend fun eventsOnce() = visible(eventsRef).get().await().documents.map { it.toEvent() }

    suspend fun saveCalendar(cal: FamilyCalendar): String {
        val ref = if (cal.id.isEmpty()) calendarsRef.document() else calendarsRef.document(cal.id)
        ref.set(cal.toMap()).await()
        propagateAccess(eventsRef.whereEqualTo("calendarId", ref.id), cal.childAccess)
        return ref.id
    }

    /** Recopie les droits d'accès de l'agenda sur tous ses événements. */
    private suspend fun propagateAccess(query: Query, access: List<String>) {
        val docs = query.get().await().documents.filter { (it.get("childAccess") as? List<*>) != access }
        docs.chunked(400).forEach { chunk ->
            val b = db.batch()
            chunk.forEach { b.update(it.reference, "childAccess", access) }
            b.commit().await()
        }
    }

    suspend fun deleteCalendar(id: String) {
        val events = eventsRef.whereEqualTo("calendarId", id).get().await().documents
        events.chunked(400).forEach { chunk ->
            val b = db.batch(); chunk.forEach { b.delete(it.reference) }; b.commit().await()
        }
        calendarsRef.document(id).delete().await()
    }

    suspend fun saveEvent(e: CalendarEvent, calendar: FamilyCalendar): String {
        val now = System.currentTimeMillis()
        val ref = if (e.id.isEmpty()) eventsRef.document() else eventsRef.document(e.id)
        val toSave = e.copy(
            calendarId = calendar.id,
            childAccess = calendar.childAccess,
            createdBy = e.createdBy.ifEmpty { uid },
            createdAt = if (e.createdAt == 0L) now else e.createdAt,
            updatedAt = now,
        )
        ref.set(toSave.toMap()).await()
        return ref.id
    }

    suspend fun deleteEvent(id: String) { eventsRef.document(id).delete().await() }

    // ---------- Listes ----------

    // Pas de orderBy côté serveur : il exigerait un index composite pour la requête enfant.
    open fun lists() = visible(listsRef).flow { it.toFamilyList() }
    suspend fun listsOnce() = visible(listsRef).get().await().documents.map { it.toFamilyList() }.sortedBy { it.createdAt }
    open fun items(listId: String) = itemsRef(listId).flow { it.toItem() }
    suspend fun itemsOnce(listId: String) = itemsRef(listId).get().await().documents.map { it.toItem() }

    suspend fun saveList(list: FamilyList): String {
        val ref = if (list.id.isEmpty()) listsRef.document() else listsRef.document(list.id)
        // Une liste créée par un enfant doit contenir son identifiant, sinon il ne pourrait plus la lire.
        val access = if (list.id.isEmpty() && !isParent) (list.childAccess + uid).distinct() else list.childAccess
        ref.set(list.copy(
            childAccess = access,
            createdBy = list.createdBy.ifEmpty { uid },
            createdAt = if (list.createdAt == 0L) System.currentTimeMillis() else list.createdAt,
        ).toMap()).await()
        return ref.id
    }

    suspend fun deleteList(id: String) {
        val items = itemsRef(id).get().await().documents
        items.chunked(400).forEach { chunk ->
            val b = db.batch(); chunk.forEach { b.delete(it.reference) }; b.commit().await()
        }
        listsRef.document(id).delete().await()
    }

    /**
     * Ajoute un article. Si un article non coché du même nom existe déjà,
     * les quantités sont fusionnées au lieu de créer un doublon.
     */
    suspend fun addItem(listId: String, text: String, quantity: String = "", category: String? = null, overrides: Map<String, String> = emptyMap()) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val norm = IngredientParser.normalize(clean)
        val existing = itemsOnce(listId).firstOrNull { !it.checked && IngredientParser.normalize(it.text) == norm }
        if (existing != null) {
            itemsRef(listId).document(existing.id)
                .update("quantity", ShoppingGenerator.mergeQuantity(existing.quantity, quantity)).await()
            return
        }
        val item = ListItem(
            text = clean.replaceFirstChar { it.uppercase() },
            quantity = quantity,
            category = category ?: ShoppingCategories.categorize(clean, overrides),
            addedBy = uid,
            addedAt = System.currentTimeMillis(),
        )
        itemsRef(listId).add(item.toMap()).await()
    }

    suspend fun setChecked(listId: String, item: ListItem, checked: Boolean) {
        itemsRef(listId).document(item.id).update(
            mapOf("checked" to checked, "checkedAt" to if (checked) System.currentTimeMillis() else 0L),
        ).await()
    }

    suspend fun updateItem(listId: String, item: ListItem) {
        itemsRef(listId).document(item.id).set(item.toMap()).await()
    }

    /** Change le rayon d'un article et mémorise la correction pour toute la famille. */
    suspend fun recategorize(listId: String, item: ListItem, category: String) {
        itemsRef(listId).document(item.id).update("category", category).await()
        fam.update("categoryOverrides.${IngredientParser.normalize(item.text)}", category).await()
    }

    suspend fun deleteItem(listId: String, itemId: String) { itemsRef(listId).document(itemId).delete().await() }

    suspend fun clearChecked(listId: String) {
        val checked = itemsRef(listId).whereEqualTo("checked", true).get().await().documents
        checked.chunked(400).forEach { chunk ->
            val b = db.batch(); chunk.forEach { b.delete(it.reference) }; b.commit().await()
        }
    }

    // ---------- Recettes & repas ----------

    open fun recipes() = recipesRef.flow { it.toRecipe() }
    suspend fun recipe(id: String): Recipe? = recipesRef.document(id).get().await().takeIf { it.exists() }?.toRecipe()

    suspend fun saveRecipe(r: Recipe): String {
        val ref = if (r.id.isEmpty()) recipesRef.document() else recipesRef.document(r.id)
        ref.set(r.copy(
            createdBy = r.createdBy.ifEmpty { uid },
            createdAt = if (r.createdAt == 0L) System.currentTimeMillis() else r.createdAt,
        ).toMap()).await()
        return ref.id
    }

    suspend fun deleteRecipe(id: String) { recipesRef.document(id).delete().await() }

    open fun meals(from: String, to: String) =
        mealsRef.whereGreaterThanOrEqualTo("date", from).whereLessThanOrEqualTo("date", to).flow { it.toMeal() }

    suspend fun mealsOnce(from: String, to: String) =
        mealsRef.whereGreaterThanOrEqualTo("date", from).whereLessThanOrEqualTo("date", to)
            .get().await().documents.map { it.toMeal() }

    suspend fun saveMeal(m: Meal) {
        val ref = if (m.id.isEmpty()) mealsRef.document() else mealsRef.document(m.id)
        ref.set(m.toMap()).await()
    }

    suspend fun deleteMeal(id: String) { mealsRef.document(id).delete().await() }

    suspend fun recipesOnce() = recipesRef.get().await().documents.map { it.toRecipe() }

    // ---------- Anniversaires & cadeaux ----------

    open fun birthdays() = birthdaysRef.flow { it.toBirthday() }
    suspend fun birthdaysOnce() = birthdaysRef.get().await().documents.map { it.toBirthday() }

    suspend fun saveBirthday(b: Birthday): String {
        val ref = if (b.id.isEmpty()) birthdaysRef.document() else birthdaysRef.document(b.id)
        ref.set(b.toMap()).await()
        return ref.id
    }

    suspend fun deleteBirthday(id: String) {
        // Les idées cadeaux ne sont pas lisibles par la personne concernée : on ne les supprime que si on peut.
        runCatching {
            val gifts = birthdaysRef.document(id).collection("gifts").get().await().documents
            val b = db.batch(); gifts.forEach { b.delete(it.reference) }; b.commit().await()
        }
        birthdaysRef.document(id).delete().await()
    }

    open fun gifts(birthdayId: String) = birthdaysRef.document(birthdayId).collection("gifts").flow { it.toGift() }

    suspend fun saveGift(birthdayId: String, g: GiftIdea) {
        val col = birthdaysRef.document(birthdayId).collection("gifts")
        val ref = if (g.id.isEmpty()) col.document() else col.document(g.id)
        ref.set(g.copy(addedBy = g.addedBy.ifEmpty { uid }).toMap()).await()
    }

    suspend fun deleteGift(birthdayId: String, id: String) {
        birthdaysRef.document(birthdayId).collection("gifts").document(id).delete().await()
    }

    // ---------- Tâches ménagères ----------

    open fun chores() = choresRef.flow { it.toChore() }
    suspend fun choresOnce() = choresRef.get().await().documents.map { it.toChore() }
    open fun choreLog(sinceMillis: Long) = choreLogRef.whereGreaterThanOrEqualTo("doneAt", sinceMillis).flow { it.toChoreLog() }

    suspend fun saveChore(c: Chore) {
        val ref = if (c.id.isEmpty()) choresRef.document() else choresRef.document(c.id)
        ref.set(c.toMap()).await()
    }

    suspend fun deleteChore(id: String) { choresRef.document(id).delete().await() }

    /** Marque une tâche comme faite : points crédités et prochaine échéance calculée. */
    suspend fun completeChore(c: Chore) {
        val today = LocalDate.now()
        val due = runCatching { LocalDate.parse(c.nextDue) }.getOrDefault(today)
        val next = Recurrences.nextDue(due, today, c.recurrence)
        val now = System.currentTimeMillis()
        val b = db.batch()
        if (next == null) {
            b.delete(choresRef.document(c.id))
        } else {
            b.update(choresRef.document(c.id), mapOf(
                "nextDue" to next.toString(), "lastDoneBy" to uid, "lastDoneAt" to now,
            ))
        }
        b.set(choreLogRef.document(), ChoreLog(choreId = c.id, title = c.title, uid = uid, points = c.points, doneAt = now).toMap())
        b.commit().await()
    }

    // ---------- Droits d'un enfant ----------

    /** Ouvre ou ferme un agenda à un enfant (et recopie sur ses événements). */
    suspend fun setCalendarAccess(cal: FamilyCalendar, childUid: String, allowed: Boolean) {
        val access = if (allowed) (cal.childAccess + childUid).distinct() else cal.childAccess - childUid
        calendarsRef.document(cal.id).update("childAccess", access).await()
        propagateAccess(eventsRef.whereEqualTo("calendarId", cal.id), access)
    }

    suspend fun setListAccess(list: FamilyList, childUid: String, allowed: Boolean) {
        val access = if (allowed) FieldValue.arrayUnion(childUid) else FieldValue.arrayRemove(childUid)
        listsRef.document(list.id).update("childAccess", access).await()
    }

    companion object {
        fun choreIsDue(c: Chore, today: LocalDate = LocalDate.now()) =
            c.nextDue.isEmpty() || runCatching { !LocalDate.parse(c.nextDue).isAfter(today) }.getOrDefault(true)
    }
}
