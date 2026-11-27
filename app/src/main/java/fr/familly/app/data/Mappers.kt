package fr.familly.app.data

import com.google.firebase.firestore.DocumentSnapshot
import fr.familly.app.model.Birthday
import fr.familly.app.model.CalendarEvent
import fr.familly.app.model.Chore
import fr.familly.app.model.ChoreLog
import fr.familly.app.model.Family
import fr.familly.app.model.FamilyCalendar
import fr.familly.app.model.FamilyList
import fr.familly.app.model.GiftIdea
import fr.familly.app.model.Ingredient
import fr.familly.app.model.ListItem
import fr.familly.app.model.ListType
import fr.familly.app.model.Meal
import fr.familly.app.model.MealSlot
import fr.familly.app.model.Member
import fr.familly.app.model.Recipe
import fr.familly.app.model.Recurrence
import fr.familly.app.model.Role

/** Conversions explicites Firestore <-> modèles. */

private fun DocumentSnapshot.str(k: String) = getString(k).orEmpty()
private fun DocumentSnapshot.lng(k: String) = (get(k) as? Number)?.toLong() ?: 0L
private fun DocumentSnapshot.int(k: String, d: Int = 0) = (get(k) as? Number)?.toInt() ?: d
private fun DocumentSnapshot.bool(k: String) = getBoolean(k) ?: false
@Suppress("UNCHECKED_CAST")
private fun DocumentSnapshot.strList(k: String) = (get(k) as? List<Any?>)?.filterIsInstance<String>() ?: emptyList()

@Suppress("UNCHECKED_CAST")
fun DocumentSnapshot.toFamily(): Family {
    val raw = get("members") as? Map<String, Map<String, Any?>> ?: emptyMap()
    val members = raw.mapValues { (uid, m) ->
        Member(
            uid = uid,
            name = m["name"] as? String ?: "?",
            role = Role.of(m["role"] as? String),
            color = (m["color"] as? Number)?.toLong() ?: 0xFF607D8B,
        )
    }
    val overrides = (get("categoryOverrides") as? Map<String, Any?>)
        ?.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }?.toMap() ?: emptyMap()
    return Family(id = id, name = str("name"), members = members, categoryOverrides = overrides)
}

fun DocumentSnapshot.toCalendar() = FamilyCalendar(
    id = id, name = str("name"), color = lng("color"), source = str("source").ifEmpty { "app" },
    ownerUid = str("ownerUid"), deviceCalendarId = lng("deviceCalendarId"), childAccess = strList("childAccess"),
)

fun FamilyCalendar.toMap() = mapOf(
    "name" to name, "color" to color, "source" to source, "ownerUid" to ownerUid,
    "deviceCalendarId" to deviceCalendarId, "childAccess" to childAccess,
)

fun DocumentSnapshot.toEvent() = CalendarEvent(
    id = id, calendarId = str("calendarId"), title = str("title"), start = lng("start"), end = lng("end"),
    allDay = bool("allDay"), location = str("location"), notes = str("notes"),
    reminderMinutes = int("reminderMinutes", -1), recurrence = Recurrence.of(getString("recurrence")),
    createdBy = str("createdBy"), createdAt = lng("createdAt"), updatedAt = lng("updatedAt"),
    childAccess = strList("childAccess"), source = str("source").ifEmpty { "app" },
)

fun CalendarEvent.toMap() = mapOf(
    "calendarId" to calendarId, "title" to title, "start" to start, "end" to end, "allDay" to allDay,
    "location" to location, "notes" to notes, "reminderMinutes" to reminderMinutes,
    "recurrence" to recurrence.key, "createdBy" to createdBy, "createdAt" to createdAt,
    "updatedAt" to updatedAt, "childAccess" to childAccess, "source" to source,
)

fun DocumentSnapshot.toFamilyList() = FamilyList(
    id = id, name = str("name"), type = ListType.of(getString("type")), childAccess = strList("childAccess"),
    storeOrder = strList("storeOrder"), createdBy = str("createdBy"), createdAt = lng("createdAt"),
)

fun FamilyList.toMap() = mapOf(
    "name" to name, "type" to type.key, "childAccess" to childAccess, "storeOrder" to storeOrder,
    "createdBy" to createdBy, "createdAt" to createdAt,
)

fun DocumentSnapshot.toItem() = ListItem(
    id = id, text = str("text"), quantity = str("quantity"), category = str("category"), checked = bool("checked"),
    addedBy = str("addedBy"), addedAt = lng("addedAt"), checkedAt = lng("checkedAt"), note = str("note"),
)

fun ListItem.toMap() = mapOf(
    "text" to text, "quantity" to quantity, "category" to category, "checked" to checked,
    "addedBy" to addedBy, "addedAt" to addedAt, "checkedAt" to checkedAt, "note" to note,
)

@Suppress("UNCHECKED_CAST")
fun DocumentSnapshot.toRecipe(): Recipe {
    val ings = (get("ingredients") as? List<Map<String, Any?>>)?.map {
        Ingredient(
            name = it["name"] as? String ?: "",
            quantity = (it["quantity"] as? Number)?.toDouble(),
            unit = it["unit"] as? String ?: "",
            raw = it["raw"] as? String ?: (it["name"] as? String ?: ""),
        )
    } ?: emptyList()
    return Recipe(
        id = id, title = str("title"), servings = int("servings", 4), ingredients = ings, steps = strList("steps"),
        tags = strList("tags"), prepMinutes = int("prepMinutes"), cookMinutes = int("cookMinutes"),
        imageUrl = str("imageUrl"), sourceUrl = str("sourceUrl"), needsThaw = bool("needsThaw"),
        favorite = bool("favorite"), createdBy = str("createdBy"), createdAt = lng("createdAt"),
    )
}

fun Recipe.toMap() = mapOf(
    "title" to title, "servings" to servings,
    "ingredients" to ingredients.map { mapOf("name" to it.name, "quantity" to it.quantity, "unit" to it.unit, "raw" to it.raw) },
    "steps" to steps, "tags" to tags, "prepMinutes" to prepMinutes, "cookMinutes" to cookMinutes,
    "imageUrl" to imageUrl, "sourceUrl" to sourceUrl, "needsThaw" to needsThaw, "favorite" to favorite,
    "createdBy" to createdBy, "createdAt" to createdAt,
)

fun DocumentSnapshot.toMeal() = Meal(
    id = id, date = str("date"), slot = MealSlot.of(getString("slot")), recipeId = str("recipeId"),
    title = str("title"), servings = int("servings", 3),
)

fun Meal.toMap() = mapOf("date" to date, "slot" to slot.key, "recipeId" to recipeId, "title" to title, "servings" to servings)

fun DocumentSnapshot.toBirthday() = Birthday(
    id = id, name = str("name"), day = int("day", 1), month = int("month", 1), year = int("year"),
    memberUid = str("memberUid"), notes = str("notes"),
)

fun Birthday.toMap() = mapOf("name" to name, "day" to day, "month" to month, "year" to year, "memberUid" to memberUid, "notes" to notes)

fun DocumentSnapshot.toGift() = GiftIdea(id = id, text = str("text"), bought = bool("bought"), addedBy = str("addedBy"))
fun GiftIdea.toMap() = mapOf("text" to text, "bought" to bought, "addedBy" to addedBy)

fun DocumentSnapshot.toChore() = Chore(
    id = id, title = str("title"), assignedTo = str("assignedTo"), recurrence = Recurrence.of(getString("recurrence")),
    points = int("points", 1), nextDue = str("nextDue"), lastDoneBy = str("lastDoneBy"), lastDoneAt = lng("lastDoneAt"),
)

fun Chore.toMap() = mapOf(
    "title" to title, "assignedTo" to assignedTo, "recurrence" to recurrence.key, "points" to points,
    "nextDue" to nextDue, "lastDoneBy" to lastDoneBy, "lastDoneAt" to lastDoneAt,
)

fun DocumentSnapshot.toChoreLog() = ChoreLog(
    id = id, choreId = str("choreId"), title = str("title"), uid = str("uid"), points = int("points"), doneAt = lng("doneAt"),
)

fun ChoreLog.toMap() = mapOf("choreId" to choreId, "title" to title, "uid" to uid, "points" to points, "doneAt" to doneAt)
