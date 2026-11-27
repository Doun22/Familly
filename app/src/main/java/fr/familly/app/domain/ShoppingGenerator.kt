package fr.familly.app.domain

import fr.familly.app.model.Ingredient
import fr.familly.app.model.Meal
import fr.familly.app.model.Recipe

/** Un article proposé pour la liste de courses, issu d'une ou plusieurs recettes. */
data class ShoppingSuggestion(
    val key: String,
    val name: String,
    val quantity: Double?,
    val unit: String,
    val category: String,
    val fromRecipes: List<String>,
    /** Ingrédients "de placard" (sel, poivre...) décochés par défaut. */
    val selectedByDefault: Boolean,
) {
    val quantityText get() = IngredientParser.formatQuantity(quantity, unit)
}

object ShoppingGenerator {

    /** Ingrédients qu'on a presque toujours : proposés mais décochés. */
    private val PANTRY = setOf(
        "sel", "poivre", "eau", "huile", "huile d olive", "sucre", "farine", "sel poivre", "eau chaude",
        "eau froide", "poivre noir", "sel fin", "gros sel",
    ).map { IngredientParser.normalize(it) }.toSet()

    /** Ramène les unités à une base commune pour pouvoir additionner (kg -> g, cl -> ml...). */
    private fun toBase(q: Double?, unit: String): Pair<Double?, String> = when (unit) {
        "kg" -> q?.times(1000) to "g"
        "mg" -> q?.div(1000) to "g"
        "l" -> q?.times(1000) to "ml"
        "cl" -> q?.times(10) to "ml"
        "dl" -> q?.times(100) to "ml"
        else -> q to unit
    }

    /** Affiche une quantité de façon lisible (1500 g -> 1,5 kg). */
    private fun pretty(q: Double?, unit: String): Pair<Double?, String> = when {
        q == null -> q to unit
        unit == "g" && q >= 1000 -> q / 1000 to "kg"
        unit == "ml" && q >= 1000 -> q / 1000 to "l"
        unit == "ml" && q >= 10 && q % 10 == 0.0 -> q / 10 to "cl"
        else -> q to unit
    }

    fun fromMeals(
        meals: List<Meal>,
        recipes: Map<String, Recipe>,
        overrides: Map<String, String> = emptyMap(),
    ): List<ShoppingSuggestion> {
        val scaled = meals.mapNotNull { meal ->
            val r = recipes[meal.recipeId] ?: return@mapNotNull null
            val factor = if (r.servings > 0) meal.servings.toDouble() / r.servings else 1.0
            r to factor
        }
        return aggregate(scaled, overrides)
    }

    fun aggregate(
        recipesWithFactor: List<Pair<Recipe, Double>>,
        overrides: Map<String, String> = emptyMap(),
    ): List<ShoppingSuggestion> {
        data class Acc(var name: String, var q: Double?, val unit: String, val recipes: MutableSet<String>, var countable: Boolean)

        val map = LinkedHashMap<String, Acc>()
        for ((recipe, factor) in recipesWithFactor) {
            for (ing in recipe.ingredients) {
                val (bq, bu) = toBase(ing.quantity?.times(factor), ing.unit)
                val key = IngredientParser.normalize(ing.name) + "|" + bu
                val acc = map.getOrPut(key) { Acc(ing.name, null, bu, mutableSetOf(), true) }
                if (bq == null) acc.countable = false
                else acc.q = (acc.q ?: 0.0) + bq
                acc.recipes += recipe.title
            }
        }
        return map.map { (key, a) ->
            val q = a.q?.let { if (a.unit.isEmpty()) Math.ceil(it - 1e-9) else Math.round(it * 100) / 100.0 }
            val (pq, pu) = pretty(q, a.unit)
            val norm = key.substringBefore('|')
            ShoppingSuggestion(
                key = key,
                name = a.name.replaceFirstChar { it.uppercase() },
                quantity = pq,
                unit = pu,
                category = ShoppingCategories.categorize(a.name, overrides),
                fromRecipes = a.recipes.toList(),
                selectedByDefault = norm !in PANTRY,
            )
        }.sortedWith(compareBy({ ShoppingCategories.defaultOrder.indexOf(it.category) }, { it.name }))
    }

    /**
     * Fusionne une quantité avec celle d'un article déjà présent dans la liste.
     * Si les deux sont numériques dans la même unité, on additionne, sinon on concatène.
     */
    fun mergeQuantity(existing: String, added: String): String {
        if (existing.isBlank()) return added
        if (added.isBlank()) return existing
        val a = IngredientParser.parse("$existing x")
        val b = IngredientParser.parse("$added x")
        val (aq, au) = toBase(a.quantity, a.unit)
        val (bq, bu) = toBase(b.quantity, b.unit)
        if (aq != null && bq != null && au == bu) {
            val (q, u) = pretty(aq + bq, au)
            return IngredientParser.formatQuantity(q, u)
        }
        return "$existing + $added"
    }

    fun ingredientsFromText(text: String): List<Ingredient> =
        text.lines().map { it.trim().trimStart('-', '•', '*').trim() }.filter { it.isNotEmpty() }
            .map { IngredientParser.parse(it) }
}
