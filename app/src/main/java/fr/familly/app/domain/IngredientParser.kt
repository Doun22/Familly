package fr.familly.app.domain

import fr.familly.app.model.Ingredient
import java.text.Normalizer
import java.util.Locale

/**
 * Transforme une ligne d'ingrédient en français ("200 g de farine", "1/2 citron",
 * "2 c. à soupe d'huile d'olive") en quantité + unité + nom.
 */
object IngredientParser {

    /** Unités reconnues -> forme canonique. Les plus longues d'abord pour éviter les faux positifs. */
    private val UNITS: List<Pair<Regex, String>> = listOf(
        "cuill[eè]res? [àa] soupe" to "c. à soupe",
        "cuill[eè]res? [àa] caf[ée]" to "c. à café",
        "c\\.? ?[àa] ?soupe" to "c. à soupe",
        "c\\.? ?[àa] ?caf[ée]" to "c. à café",
        "c\\.? ?[àa]\\.? ?s\\.?" to "c. à soupe",
        "c\\.? ?[àa]\\.? ?c\\.?" to "c. à café",
        "cs" to "c. à soupe",
        "cc" to "c. à café",
        "kilogrammes?" to "kg", "kgs?" to "kg",
        "grammes?" to "g", "gr\\.?" to "g", "g" to "g",
        "milligrammes?" to "mg", "mg" to "mg",
        "litres?" to "l", "l" to "l",
        "centilitres?" to "cl", "cl" to "cl",
        "millilitres?" to "ml", "ml" to "ml",
        "dl" to "dl",
        "pinc[ée]es?" to "pincée",
        "sachets?" to "sachet",
        "bo[iî]tes?" to "boîte",
        "tranches?" to "tranche",
        "gousses?" to "gousse",
        "bottes?" to "botte",
        "verres?" to "verre",
        "tasses?" to "tasse",
        "pots?" to "pot",
        "paquets?" to "paquet",
        "briques?" to "brique",
        "feuilles?" to "feuille",
        "brins?" to "brin",
        "branches?" to "branche",
        "filets?" to "filet",
        "noix" to "noix",
        "poign[ée]es?" to "poignée",
        "barquettes?" to "barquette",
        "bouteilles?" to "bouteille",
    ).map { (pattern, canon) -> Regex("^($pattern)(?=\\s|$|')", RegexOption.IGNORE_CASE) to canon }

    private val UNICODE_FRACTIONS = mapOf('½' to 0.5, '¼' to 0.25, '¾' to 0.75, '⅓' to 1.0 / 3, '⅔' to 2.0 / 3)

    private val NUMBER = Regex("^(\\d+(?:[.,]\\d+)?)(?:\\s*/\\s*(\\d+))?(?:\\s*(?:à|-|a)\\s*\\d+(?:[.,]\\d+)?)?")

    fun parse(line: String): Ingredient {
        val raw = line.trim().replace(Regex("\\s+"), " ")
        var rest = raw
        var qty: Double? = null

        // "1 1/2" ou "1½"
        val mixed = Regex("^(\\d+)\\s+(\\d+)\\s*/\\s*(\\d+)").find(rest)
        if (mixed != null) {
            val (a, b, c) = mixed.destructured
            qty = a.toDouble() + b.toDouble() / c.toDouble()
            rest = rest.substring(mixed.range.last + 1).trim()
        } else if (rest.isNotEmpty() && rest[0] in UNICODE_FRACTIONS) {
            qty = UNICODE_FRACTIONS.getValue(rest[0])
            rest = rest.substring(1).trim()
        } else {
            val m = NUMBER.find(rest)
            if (m != null) {
                val whole = m.groupValues[1].replace(',', '.').toDouble()
                val den = m.groupValues[2]
                qty = if (den.isNotEmpty()) whole / den.toDouble() else whole
                rest = rest.substring(m.range.last + 1).trim()
                if (rest.isNotEmpty() && rest[0] in UNICODE_FRACTIONS) {
                    qty += UNICODE_FRACTIONS.getValue(rest[0])
                    rest = rest.substring(1).trim()
                }
            }
        }

        var unit = ""
        if (qty != null) {
            for ((regex, canon) in UNITS) {
                val m = regex.find(rest) ?: continue
                unit = canon
                rest = rest.substring(m.range.last + 1).trim()
                break
            }
        }

        // Retire "de", "d'", "du", "des" en tête.
        rest = rest.replace(Regex("^(de la |de l'|de l’|de |d'|d’|du |des )", RegexOption.IGNORE_CASE), "").trim()
        // Retire les précisions entre parenthèses et après une virgule pour le nom de base.
        val name = rest.replace(Regex("\\(.*?\\)"), "").substringBefore(",").trim()
            .ifEmpty { raw }
        return Ingredient(name = name, quantity = qty, unit = unit, raw = raw)
    }

    /** Clé de comparaison : minuscules, sans accents, sans pluriel simple. */
    fun normalize(name: String): String {
        val lower = name.lowercase(Locale.FRENCH).replace("œ", "oe").replace("æ", "ae")
            .replace('’', ' ').replace('\'', ' ')
        val n = Normalizer.normalize(lower, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return n.split(' ').joinToString(" ") { w ->
            when {
                w.length > 3 && w.endsWith("aux") -> w.dropLast(3) + "al"
                w.length > 3 && (w.endsWith("s") || w.endsWith("x")) -> w.dropLast(1)
                else -> w
            }
        }
    }

    /** "200 g" + "lardons" -> "200 g de lardons" ; "20 cl" + "huile" -> "20 cl d'huile" ; "3" + "œufs" -> "3 œufs". */
    fun formatLine(q: Double?, unit: String, name: String): String {
        if (q == null) return name
        val qty = formatQuantity(q, unit)
        if (unit.isEmpty()) return "$qty $name"
        val first = name.trim().firstOrNull()?.lowercaseChar()
        val elide = first != null && (first in "aeiouyhàâéèêëîïôœûù")
        return if (elide) "$qty d'$name" else "$qty de $name"
    }

    fun formatQuantity(q: Double?, unit: String): String {
        if (q == null) return unit
        val num = if (q == Math.floor(q)) q.toLong().toString()
        else String.format(Locale.FRENCH, "%.2f", q).trimEnd('0').trimEnd(',')
        return if (unit.isEmpty()) num else "$num $unit"
    }
}
