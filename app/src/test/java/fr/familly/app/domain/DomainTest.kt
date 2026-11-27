package fr.familly.app.domain

import fr.familly.app.model.CalendarEvent
import fr.familly.app.model.Ingredient
import fr.familly.app.model.Meal
import fr.familly.app.model.Recipe
import fr.familly.app.model.Recurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class IngredientParserTest {
    private fun p(s: String) = IngredientParser.parse(s)

    @Test fun grams() {
        val i = p("200 g de farine")
        assertEquals(200.0, i.quantity!!, 0.001); assertEquals("g", i.unit); assertEquals("farine", i.name)
    }
    @Test fun noSpaceUnit() {
        val i = p("250g de beurre doux")
        assertEquals(250.0, i.quantity!!, 0.001); assertEquals("g", i.unit); assertEquals("beurre doux", i.name)
    }
    @Test fun countOnly() {
        val i = p("3 œufs")
        assertEquals(3.0, i.quantity!!, 0.001); assertEquals("", i.unit); assertEquals("œufs", i.name)
    }
    @Test fun fraction() {
        val i = p("1/2 citron")
        assertEquals(0.5, i.quantity!!, 0.001); assertEquals("citron", i.name)
    }
    @Test fun unicodeFraction() { assertEquals(0.5, p("½ oignon").quantity!!, 0.001) }
    @Test fun decimalComma() {
        val i = p("1,5 l de lait")
        assertEquals(1.5, i.quantity!!, 0.001); assertEquals("l", i.unit); assertEquals("lait", i.name)
    }
    @Test fun spoon() {
        val i = p("2 c. à soupe d'huile d'olive")
        assertEquals("c. à soupe", i.unit); assertEquals("huile d'olive", i.name)
    }
    @Test fun spoonShort() { assertEquals("c. à café", p("1 c.à.c. de sel").unit) }
    @Test fun gousse() {
        val i = p("2 gousses d'ail")
        assertEquals("gousse", i.unit); assertEquals("ail", i.name)
    }
    @Test fun noQuantity() {
        val i = p("Sel, poivre")
        assertNull(i.quantity); assertEquals("Sel", i.name)
    }
    @Test fun parenthesesRemoved() { assertEquals("tomates", p("4 tomates (bien mûres)").name) }
    @Test fun formatLine() {
        assertEquals("200 g de lardons", IngredientParser.formatLine(200.0, "g", "lardons"))
        assertEquals("2 c. à soupe d'huile d'olive", IngredientParser.formatLine(2.0, "c. à soupe", "huile d'olive"))
        assertEquals("3 œufs", IngredientParser.formatLine(3.0, "", "œufs"))
    }
    @Test fun normalize() {
        assertEquals("oeuf", IngredientParser.normalize("Œufs"))
        assertEquals("pomme de terre", IngredientParser.normalize("Pommes de terre"))
    }
}

class CategoriesTest {
    private fun c(s: String) = ShoppingCategories.categorize(s)

    @Test fun basics() {
        assertEquals("fruits_legumes", c("Pommes de terre"))
        assertEquals("fruits_legumes", c("tomates cerises"))
        assertEquals("cremerie", c("Œufs"))
        assertEquals("cremerie", c("crème fraîche épaisse"))
        assertEquals("boissons", c("jus de pomme"))
        assertEquals("entretien", c("Liquide vaisselle"))
        assertEquals("hygiene", c("papier toilette"))
        assertEquals("boulangerie", c("baguette"))
        assertEquals("epicerie_salee", c("spaghetti"))
        assertEquals("autre", c("truc inconnu"))
        assertEquals("surgeles", c("Glace vanille"))
        assertEquals("boissons", c("Jus d'orange"))
        assertEquals("epicerie_sucree", c("Sucre glace"))
        assertEquals("poissonnerie", c("Filet de saumon"))
    }
    @Test fun overrideWins() {
        val o = mapOf(IngredientParser.normalize("Mozzarella") to "traiteur")
        assertEquals("traiteur", ShoppingCategories.categorize("mozzarella", o))
    }
    @Test fun storeOrderCompletes() {
        val order = ShoppingCategories.orderFor(listOf("boissons", "fruits_legumes"))
        assertEquals("boissons", order[0]); assertEquals(ShoppingCategories.ALL.size, order.size)
    }
}

class ShoppingGeneratorTest {
    private val crepes = Recipe(
        id = "r1", title = "Crêpes", servings = 4,
        ingredients = listOf(
            Ingredient("farine", 250.0, "g"), Ingredient("lait", 0.5, "l"),
            Ingredient("œufs", 3.0, ""), Ingredient("sel", null, ""),
        ),
    )
    private val gateau = Recipe(
        id = "r2", title = "Gâteau", servings = 8,
        ingredients = listOf(Ingredient("farine", 0.2, "kg"), Ingredient("oeuf", 4.0, ""), Ingredient("lait", 10.0, "cl")),
    )

    @Test fun aggregatesAndConvertsUnits() {
        val meals = listOf(
            Meal(date = "2026-12-01", recipeId = "r1", servings = 4),
            Meal(date = "2026-12-02", recipeId = "r2", servings = 8),
        )
        val list = ShoppingGenerator.fromMeals(meals, mapOf("r1" to crepes, "r2" to gateau))
        val farine = list.first { it.name.equals("Farine", true) }
        assertEquals(450.0, farine.quantity!!, 0.001); assertEquals("g", farine.unit)
        val oeufs = list.first { IngredientParser.normalize(it.name) == "oeuf" }
        assertEquals(7.0, oeufs.quantity!!, 0.001)
        val lait = list.first { it.name.equals("Lait", true) }
        assertEquals(60.0, lait.quantity!!, 0.001); assertEquals("cl", lait.unit)
        assertFalse(list.first { it.name == "Sel" }.selectedByDefault)
        assertTrue(farine.fromRecipes.containsAll(listOf("Crêpes", "Gâteau")))
    }
    @Test fun scalesServings() {
        val list = ShoppingGenerator.fromMeals(listOf(Meal(recipeId = "r1", servings = 2)), mapOf("r1" to crepes))
        assertEquals(125.0, list.first { it.name == "Farine" }.quantity!!, 0.001)
        assertEquals(2.0, list.first { IngredientParser.normalize(it.name) == "oeuf" }.quantity!!, 0.001)
    }
    @Test fun mergeQuantity() {
        assertEquals("1,5 kg", ShoppingGenerator.mergeQuantity("1 kg", "500 g"))
        assertEquals("3", ShoppingGenerator.mergeQuantity("1", "2"))
        assertEquals("1 paquet + 200 g", ShoppingGenerator.mergeQuantity("1 paquet", "200 g"))
        assertEquals("2", ShoppingGenerator.mergeQuantity("", "2"))
    }
}

class RecurrencesTest {
    private val zone = ZoneId.of("Europe/Paris")
    private fun ms(y: Int, m: Int, d: Int, h: Int = 10) = ZonedDateTime.of(y, m, d, h, 0, 0, 0, zone).toInstant().toEpochMilli()

    @Test fun weekly() {
        val e = CalendarEvent(start = ms(2026, 11, 2), end = ms(2026, 11, 2, 11), recurrence = Recurrence.WEEKLY)
        val occ = Recurrences.occurrences(e, ms(2026, 11, 1, 0), ms(2026, 12, 1, 0), zone)
        assertEquals(5, occ.size)
        assertEquals(ms(2026, 11, 30), occ.last().start)
    }
    @Test fun singleOutsideRange() {
        val e = CalendarEvent(start = ms(2026, 1, 1), end = ms(2026, 1, 1, 11))
        assertTrue(Recurrences.occurrences(e, ms(2026, 2, 1), ms(2026, 3, 1), zone).isEmpty())
    }
    @Test fun keepsLocalTimeAcrossDst() {
        val e = CalendarEvent(start = ms(2026, 3, 20), end = ms(2026, 3, 20, 11), recurrence = Recurrence.WEEKLY)
        val occ = Recurrences.occurrences(e, ms(2026, 3, 26, 0), ms(2026, 3, 28, 0), zone)
        assertEquals(ms(2026, 3, 27), occ.single().start)
    }
    @Test fun nextBirthday() {
        val today = LocalDate.of(2026, 11, 27)
        assertEquals(LocalDate.of(2026, 11, 27), Recurrences.nextBirthday(27, 11, today))
        assertEquals(LocalDate.of(2027, 3, 1), Recurrences.nextBirthday(1, 3, today))
        assertEquals(LocalDate.of(2027, 2, 28), Recurrences.nextBirthday(29, 2, today))
    }
    @Test fun nextDueSkipsMissed() {
        val next = Recurrences.nextDue(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 20), Recurrence.WEEKLY)
        assertEquals(LocalDate.of(2026, 11, 22), next)
    }
}

class RecipeImporterTest {
    private val html = """
        <html><head>
        <script type="application/ld+json">{"@context":"https://schema.org","@type":"BreadcrumbList"}</script>
        <script type="application/ld+json">
        {"@context":"https://schema.org","@graph":[{"@type":"WebPage"},{"@type":["Recipe"],
         "name":"Quiche lorraine","recipeYield":"6 personnes","prepTime":"PT20M","cookTime":"PT1H5M",
         "image":["https://exemple.fr/q.jpg"],
         "recipeIngredient":["200 g de lardons","3 &#339;ufs","20 cl de cr&egrave;me","1 p&acirc;te bris&eacute;e"],
         "recipeInstructions":[{"@type":"HowToSection","name":"Préparation","itemListElement":[
            {"@type":"HowToStep","text":"Préchauffer le four."},{"@type":"HowToStep","text":"Battre les œufs."}]}],
         "recipeCategory":"Plat principal","keywords":"quiche, lardons"}]}
        </script></head><body></body></html>
    """.trimIndent()

    @Test fun parsesJsonLd() {
        val r = RecipeImporter.parseHtml(html, "https://exemple.fr/quiche")
        assertNotNull(r); r!!
        assertEquals("Quiche lorraine", r.title)
        assertEquals(6, r.servings)
        assertEquals(20, r.prepMinutes)
        assertEquals(65, r.cookMinutes)
        assertEquals(4, r.ingredients.size)
        assertEquals("lardons", r.ingredients[0].name)
        assertEquals(listOf("Préchauffer le four.", "Battre les œufs."), r.steps)
        assertEquals("https://exemple.fr/q.jpg", r.imageUrl)
        assertTrue("quiche" in r.tags)
    }
    @Test fun noRecipe() { assertNull(RecipeImporter.parseHtml("<html></html>", "x")) }
    @Test fun extractUrl() {
        assertEquals("https://www.marmiton.org/recettes/abc.aspx",
            RecipeImporter.extractUrl("Regarde ! https://www.marmiton.org/recettes/abc.aspx"))
    }
}
