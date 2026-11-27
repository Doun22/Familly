package fr.familly.app.model

/**
 * Modèles de données de l'application.
 * Chaque modèle sait se convertir vers / depuis une Map pour Firestore,
 * sans réflexion, pour garder un contrôle total sur les champs stockés.
 */

enum class Role { PARENT, CHILD;
    val label get() = if (this == PARENT) "Parent" else "Enfant"
    companion object { fun of(s: String?) = if (s == "child") CHILD else PARENT }
    val key get() = if (this == PARENT) "parent" else "child"
}

data class Member(
    val uid: String,
    val name: String,
    val role: Role,
    val color: Long,
)

data class Family(
    val id: String,
    val name: String,
    val members: Map<String, Member>,
    /** Corrections de rayon apprises : "nom normalisé" -> clé de rayon. */
    val categoryOverrides: Map<String, String>,
) {
    fun member(uid: String?) = uid?.let { members[it] }
    val children get() = members.values.filter { it.role == Role.CHILD }
    val parents get() = members.values.filter { it.role == Role.PARENT }
}

data class Invite(
    val code: String,
    val familyId: String,
    val role: Role,
    val expiresAt: Long,
)

enum class Recurrence(val key: String, val label: String) {
    NONE("none", "Jamais"),
    DAILY("daily", "Tous les jours"),
    WEEKLY("weekly", "Toutes les semaines"),
    MONTHLY("monthly", "Tous les mois"),
    YEARLY("yearly", "Tous les ans");
    companion object { fun of(s: String?) = entries.firstOrNull { it.key == s } ?: NONE }
}

/** Un agenda de la famille. Soit créé dans l'appli, soit le reflet d'un agenda Google. */
data class FamilyCalendar(
    val id: String = "",
    val name: String = "",
    val color: Long = 0xFF3F51B5,
    /** "app" ou "google" */
    val source: String = "app",
    /** Pour un agenda Google : membre dont le téléphone fournit les événements. */
    val ownerUid: String = "",
    /** Identifiant de l'agenda sur le téléphone du propriétaire (CalendarContract). */
    val deviceCalendarId: Long = 0,
    /** Enfants autorisés à voir cet agenda. Les parents voient tout. */
    val childAccess: List<String> = emptyList(),
) {
    val isGoogle get() = source == "google"
}

data class CalendarEvent(
    val id: String = "",
    val calendarId: String = "",
    val title: String = "",
    val start: Long = 0,
    val end: Long = 0,
    val allDay: Boolean = false,
    val location: String = "",
    val notes: String = "",
    /** Minutes avant le début pour le rappel, -1 = pas de rappel. */
    val reminderMinutes: Int = 30,
    val recurrence: Recurrence = Recurrence.NONE,
    val createdBy: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val childAccess: List<String> = emptyList(),
    val source: String = "app",
)

/** Une occurrence concrète d'un événement (après calcul de la récurrence). */
data class EventOccurrence(val event: CalendarEvent, val start: Long, val end: Long)

enum class ListType(val key: String, val label: String) {
    SHOPPING("shopping", "Courses"),
    TODO("todo", "À faire"),
    OTHER("other", "Autre");
    companion object { fun of(s: String?) = entries.firstOrNull { it.key == s } ?: OTHER }
}

data class FamilyList(
    val id: String = "",
    val name: String = "",
    val type: ListType = ListType.SHOPPING,
    val childAccess: List<String> = emptyList(),
    /** Ordre des rayons dans le magasin (clés de rayon). Vide = ordre par défaut. */
    val storeOrder: List<String> = emptyList(),
    val createdBy: String = "",
    val createdAt: Long = 0,
)

data class ListItem(
    val id: String = "",
    val text: String = "",
    val quantity: String = "",
    val category: String = "",
    val checked: Boolean = false,
    val addedBy: String = "",
    val addedAt: Long = 0,
    val checkedAt: Long = 0,
    val note: String = "",
)

data class Ingredient(
    val name: String,
    val quantity: Double? = null,
    val unit: String = "",
    val raw: String = name,
)

data class Recipe(
    val id: String = "",
    val title: String = "",
    val servings: Int = 4,
    val ingredients: List<Ingredient> = emptyList(),
    val steps: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val prepMinutes: Int = 0,
    val cookMinutes: Int = 0,
    val imageUrl: String = "",
    val sourceUrl: String = "",
    /** Un ingrédient doit être décongelé la veille. */
    val needsThaw: Boolean = false,
    val favorite: Boolean = false,
    val createdBy: String = "",
    val createdAt: Long = 0,
)

enum class MealSlot(val key: String, val label: String) {
    LUNCH("lunch", "Midi"), DINNER("dinner", "Soir");
    companion object { fun of(s: String?) = if (s == "lunch") LUNCH else DINNER }
}

data class Meal(
    val id: String = "",
    /** Date au format yyyy-MM-dd */
    val date: String = "",
    val slot: MealSlot = MealSlot.DINNER,
    val recipeId: String = "",
    /** Titre libre ("Restes", "Pizza") ou titre de la recette. */
    val title: String = "",
    val servings: Int = 3,
)

data class Birthday(
    val id: String = "",
    val name: String = "",
    val day: Int = 1,
    val month: Int = 1,
    val year: Int = 0,
    /** Si l'anniversaire est celui d'un membre de la famille : ses idées cadeaux lui sont cachées. */
    val memberUid: String = "",
    val notes: String = "",
)

data class GiftIdea(
    val id: String = "",
    val text: String = "",
    val bought: Boolean = false,
    val addedBy: String = "",
)

data class Chore(
    val id: String = "",
    val title: String = "",
    val assignedTo: String = "",
    val recurrence: Recurrence = Recurrence.WEEKLY,
    val points: Int = 1,
    /** Prochaine échéance yyyy-MM-dd */
    val nextDue: String = "",
    val lastDoneBy: String = "",
    val lastDoneAt: Long = 0,
)

data class ChoreLog(
    val id: String = "",
    val choreId: String = "",
    val title: String = "",
    val uid: String = "",
    val points: Int = 0,
    val doneAt: Long = 0,
)
