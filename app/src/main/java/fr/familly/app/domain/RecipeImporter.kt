package fr.familly.app.domain

import fr.familly.app.model.Recipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Importe une recette depuis une page web (Marmiton, 750g, CuisineAZ, Journal des Femmes...).
 * Ces sites publient la recette au format standard schema.org "Recipe" (JSON-LD),
 * c'est ce bloc qu'on lit : pas de dépendance à la mise en page du site.
 */
object RecipeImporter {

    class ImportException(message: String) : Exception(message)

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun import(url: String): Recipe = withContext(Dispatchers.IO) {
        val clean = extractUrl(url) ?: throw ImportException("Ce lien ne semble pas valide.")
        val request = Request.Builder()
            .url(clean)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36")
            .header("Accept-Language", "fr-FR,fr;q=0.9")
            .build()
        val html = try {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) throw ImportException("Le site a répondu avec une erreur (${resp.code}).")
                resp.body?.string().orEmpty()
            }
        } catch (e: ImportException) {
            throw e
        } catch (e: Exception) {
            throw ImportException("Impossible de joindre le site. Vérifie ta connexion.")
        }
        parseHtml(html, clean)
            ?: throw ImportException("Aucune recette lisible sur cette page. Tu peux la saisir à la main.")
    }

    /** Récupère la première URL d'un texte partagé ("Regarde cette recette https://..."). */
    fun extractUrl(text: String): String? =
        Regex("https?://\\S+").find(text)?.value?.trimEnd(')', ']', '.', ',')

    fun parseHtml(html: String, sourceUrl: String): Recipe? {
        val blocks = Regex(
            "<script[^>]*type=[\"']application/ld\\+json[\"'][^>]*>(.*?)</script>",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        ).findAll(html).map { it.groupValues[1].trim() }
        for (block in blocks) {
            val json = try {
                if (block.startsWith("[")) JSONArray(block) else JSONObject(block)
            } catch (e: Exception) {
                continue
            }
            val node = findRecipe(json) ?: continue
            return toRecipe(node, sourceUrl)
        }
        return null
    }

    private fun isRecipe(o: JSONObject): Boolean {
        val t = o.opt("@type")
        return when (t) {
            is String -> t.equals("Recipe", true)
            is JSONArray -> (0 until t.length()).any { t.optString(it).equals("Recipe", true) }
            else -> false
        }
    }

    private fun findRecipe(any: Any?): JSONObject? = when (any) {
        is JSONObject -> when {
            isRecipe(any) -> any
            any.has("@graph") -> findRecipe(any.opt("@graph"))
            any.has("mainEntity") -> findRecipe(any.opt("mainEntity"))
            else -> null
        }
        is JSONArray -> (0 until any.length()).firstNotNullOfOrNull { findRecipe(any.opt(it)) }
        else -> null
    }

    private fun toRecipe(o: JSONObject, sourceUrl: String): Recipe {
        val ingredients = stringList(o.opt("recipeIngredient") ?: o.opt("ingredients"))
            .map { decode(it) }
            .map { IngredientParser.parse(it) }
        return Recipe(
            title = decode(o.optString("name")).ifBlank { "Recette importée" },
            servings = parseServings(o.opt("recipeYield")),
            ingredients = ingredients,
            steps = steps(o.opt("recipeInstructions")).map { decode(it) }.filter { it.isNotBlank() },
            tags = (stringList(o.opt("recipeCategory")) + stringList(o.opt("keywords")).flatMap { it.split(',') })
                .map { decode(it).trim() }.filter { it.isNotBlank() }.distinct().take(6),
            prepMinutes = parseDuration(o.optString("prepTime")),
            cookMinutes = parseDuration(o.optString("cookTime")),
            imageUrl = image(o.opt("image")),
            sourceUrl = sourceUrl,
        )
    }

    private fun stringList(any: Any?): List<String> = when (any) {
        is String -> if (any.isBlank()) emptyList() else listOf(any)
        is JSONArray -> (0 until any.length()).flatMap { stringList(any.opt(it)) }
        is JSONObject -> listOfNotNull(any.optString("name").takeIf { it.isNotBlank() })
        else -> emptyList()
    }

    private fun steps(any: Any?): List<String> = when (any) {
        is String -> any.split(Regex("\\n+|(?<=\\.)\\s{2,}")).map { stripTags(it).trim() }
        is JSONArray -> (0 until any.length()).flatMap { steps(any.opt(it)) }
        is JSONObject -> when {
            any.has("itemListElement") -> steps(any.opt("itemListElement"))
            any.has("text") -> listOf(stripTags(any.optString("text")).trim())
            any.has("name") -> listOf(stripTags(any.optString("name")).trim())
            else -> emptyList()
        }
        else -> emptyList()
    }

    private fun image(any: Any?): String = when (any) {
        is String -> any
        is JSONArray -> if (any.length() > 0) image(any.opt(0)) else ""
        is JSONObject -> any.optString("url")
        else -> ""
    }

    fun parseServings(any: Any?): Int {
        val s = when (any) {
            is Number -> return any.toInt().coerceIn(1, 50)
            is JSONArray -> if (any.length() > 0) any.opt(0).toString() else ""
            null -> ""
            else -> any.toString()
        }
        return Regex("\\d+").find(s)?.value?.toIntOrNull()?.coerceIn(1, 50) ?: 4
    }

    /** Durée ISO 8601 ("PT1H15M") -> minutes. */
    fun parseDuration(s: String): Int {
        if (s.isBlank()) return 0
        val m = Regex("P(?:(\\d+)D)?T?(?:(\\d+)H)?(?:(\\d+)M)?", RegexOption.IGNORE_CASE).find(s) ?: return 0
        val d = m.groupValues[1].toIntOrNull() ?: 0
        val h = m.groupValues[2].toIntOrNull() ?: 0
        val min = m.groupValues[3].toIntOrNull() ?: 0
        return d * 1440 + h * 60 + min
    }

    private fun stripTags(s: String) = s.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ")

    private fun decode(s: String): String = stripTags(s)
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace("&#x27;", "'")
        .replace(Regex("&#(\\d+);")) { it.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: it.value }
        .replace(Regex("&([a-zA-Z]+);")) { NAMED[it.groupValues[1]] ?: it.value }
        .trim()

    private val NAMED = mapOf(
        "eacute" to "é", "egrave" to "è", "ecirc" to "ê", "euml" to "ë", "agrave" to "à", "acirc" to "â",
        "ccedil" to "ç", "ocirc" to "ô", "ucirc" to "û", "ugrave" to "ù", "icirc" to "î", "iuml" to "ï",
        "oelig" to "œ", "Eacute" to "É", "Agrave" to "À", "rsquo" to "’", "lsquo" to "‘", "laquo" to "«",
        "raquo" to "»", "deg" to "°", "hellip" to "…", "frac12" to "½", "frac14" to "¼", "frac34" to "¾",
    )
}
