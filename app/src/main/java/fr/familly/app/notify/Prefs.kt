package fr.familly.app.notify

import android.content.Context
import org.json.JSONObject

/** Réglages locaux au téléphone (chaque membre règle ses propres notifications). */
class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("familly", Context.MODE_PRIVATE)

    enum class Notif(val key: String, val label: String, val description: String) {
        EVENT_REMINDERS("n_reminders", "Rappels d'événements", "Avant le début d'un événement des agendas de l'appli"),
        NEW_EVENTS("n_new_events", "Nouveaux événements", "Quand un membre ajoute un événement"),
        SHOPPING("n_shopping", "Listes", "Quand un membre ajoute des articles à une liste"),
        BIRTHDAYS("n_birthdays", "Anniversaires", "7 jours avant (penser au cadeau) et le jour J"),
        MEALS("n_meals", "Repas", "La veille au soir : penser à décongeler"),
        CHORES("n_chores", "Tâches", "Le matin : les tâches du jour qui te sont confiées"),
        DAILY_DIGEST("n_digest", "Résumé du matin", "Le programme de la journée à 7 h 30"),
    }

    fun isEnabled(n: Notif) = sp.getBoolean(n.key, true)
    fun setEnabled(n: Notif, on: Boolean) = sp.edit().putBoolean(n.key, on).apply()

    /** Dernière vérification des nouveautés (articles, événements) faite par le travail en tâche de fond. */
    var lastCheck: Long
        get() = sp.getLong("last_check", 0)
        set(v) = sp.edit().putLong("last_check", v).apply()

    /** Jour (yyyy-MM-dd) où une notification quotidienne a déjà été envoyée. */
    fun dailyDone(tag: String) = sp.getString("daily_$tag", "")
    fun setDailyDone(tag: String, day: String) = sp.edit().putString("daily_$tag", day).apply()

    /** Agendas dont on ne veut pas de rappels. */
    var mutedCalendarIds: Set<String>
        get() = sp.getStringSet("muted_cals", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("muted_cals", v).apply()

    /** Rappels actuellement programmés (codes de requête AlarmManager). */
    var scheduledReminderCodes: Set<String>
        get() = sp.getStringSet("scheduled_codes", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("scheduled_codes", v).apply()

    // ---- Copie vers Google Agenda ----

    var mirrorTargetCalendarId: Long
        get() = sp.getLong("mirror_target", 0)
        set(v) = sp.edit().putLong("mirror_target", v).apply()

    var mirroredCalendarIds: Set<String>
        get() = sp.getStringSet("mirror_cals", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("mirror_cals", v).apply()

    data class MirrorEntry(val deviceId: Long, val hash: String, val targetCalendar: Long)

    var mirrorMapping: Map<String, MirrorEntry>
        get() {
            val raw = sp.getString("mirror_map", null) ?: return emptyMap()
            return runCatching {
                val o = JSONObject(raw)
                o.keys().asSequence().associateWith { k ->
                    val e = o.getJSONObject(k)
                    MirrorEntry(e.getLong("d"), e.getString("h"), e.getLong("t"))
                }
            }.getOrDefault(emptyMap())
        }
        set(v) {
            val o = JSONObject()
            v.forEach { (k, e) -> o.put(k, JSONObject().put("d", e.deviceId).put("h", e.hash).put("t", e.targetCalendar)) }
            sp.edit().putString("mirror_map", o.toString()).apply()
        }

    /** Liste de courses affichée par le widget. */
    var widgetListId: String
        get() = sp.getString("widget_list", "") ?: ""
        set(v) = sp.edit().putString("widget_list", v).apply()

    /** Ordre des rayons choisi en mode magasin, déjà stocké sur la liste ; ici : écran allumé. */
    var keepScreenOnInStore: Boolean
        get() = sp.getBoolean("store_screen_on", true)
        set(v) = sp.edit().putBoolean("store_screen_on", v).apply()
}
