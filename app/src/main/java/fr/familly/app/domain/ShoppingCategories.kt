package fr.familly.app.domain

/**
 * Rayons du magasin et classement automatique des articles par mots-clés.
 * Quand un membre change le rayon d'un article, la correction est mémorisée
 * pour toute la famille (Family.categoryOverrides) et prime sur ce dictionnaire.
 */
data class ShopCategory(val key: String, val label: String, val emoji: String)

object ShoppingCategories {

    val ALL = listOf(
        ShopCategory("fruits_legumes", "Fruits et légumes", "🥕"),
        ShopCategory("boulangerie", "Boulangerie", "🥖"),
        ShopCategory("boucherie", "Boucherie, volaille", "🥩"),
        ShopCategory("poissonnerie", "Poissonnerie", "🐟"),
        ShopCategory("traiteur", "Charcuterie, traiteur", "🥓"),
        ShopCategory("cremerie", "Crèmerie, œufs, fromages", "🧀"),
        ShopCategory("epicerie_salee", "Épicerie salée", "🍝"),
        ShopCategory("epicerie_sucree", "Épicerie sucrée, petit-déjeuner", "🍪"),
        ShopCategory("surgeles", "Surgelés", "🧊"),
        ShopCategory("boissons", "Boissons", "🧃"),
        ShopCategory("hygiene", "Hygiène, beauté, santé", "🧴"),
        ShopCategory("entretien", "Entretien, maison", "🧽"),
        ShopCategory("animaux", "Animaux", "🐾"),
        ShopCategory("autre", "Autre", "🛒"),
    )
    const val OTHER = "autre"

    val defaultOrder: List<String> = ALL.map { it.key }

    fun byKey(key: String?): ShopCategory = ALL.firstOrNull { it.key == key } ?: ALL.last()

    private val KEYWORDS: Map<String, List<String>> = mapOf(
        "fruits_legumes" to listOf(
            "pomme", "poire", "banane", "orange", "citron", "clementine", "mandarine", "pamplemousse",
            "fraise", "framboise", "myrtille", "cerise", "abricot", "peche", "nectarine", "prune", "raisin",
            "kiwi", "ananas", "mangue", "melon", "pasteque", "avocat", "tomate", "salade", "laitue", "mache",
            "roquette", "epinard", "carotte", "courgette", "aubergine", "poivron", "concombre", "oignon",
            "echalote", "ail", "poireau", "celeri", "chou", "brocoli", "chou fleur", "haricot vert",
            "petit poi", "pomme de terre", "patate", "patate douce", "navet", "radis", "betterave",
            "champignon", "potiron", "potimarron", "courge", "butternut", "fenouil", "artichaut", "asperge",
            "persil", "ciboulette", "basilic", "coriandre", "menthe", "thym", "romarin", "aneth", "estragon",
            "gingembre", "endive", "mais doux", "citron vert", "fruit", "legume", "herbe fraiche",
        ),
        "boulangerie" to listOf(
            "pain", "baguette", "brioche", "croissant", "pain au chocolat", "pain de mie", "biscotte",
            "viennoiserie", "pain burger", "pain pita", "tortilla", "wrap",
        ),
        "boucherie" to listOf(
            "boeuf", "steak", "steak hache", "viande hachee", "veau", "porc", "agneau", "poulet", "dinde",
            "canard", "escalope", "cote de porc", "roti", "filet mignon", "saucisse", "merguez", "chipolata",
            "blanc de poulet", "cuisse de poulet", "viande", "lapin", "magret", "bavette", "entrecote",
        ),
        "poissonnerie" to listOf(
            "saumon", "cabillaud", "colin", "thon frais", "truite", "crevette", "moule", "poisson", "lieu",
            "dorade", "bar", "sole", "merlu", "noix de saint jacque", "saint jacque", "calamar", "huitre",
        ),
        "traiteur" to listOf(
            "jambon", "lardon", "bacon", "chorizo", "saucisson", "rillette", "pate en croute", "pate de campagne",
            "surimi", "taboule", "pate fraiche", "ravioli frai", "gnocchi", "quiche", "pizza", "pate feuilletee",
            "pate brisee", "pate sablee", "pate a pizza", "blanc de dinde", "houmous", "tarama",
        ),
        "cremerie" to listOf(
            "lait", "beurre", "creme", "creme fraiche", "creme liquide", "yaourt", "yogourt", "fromage blanc",
            "petit suisse", "oeuf", "fromage", "gruyere", "emmental", "comte", "mozzarella", "parmesan",
            "chevre", "camembert", "brie", "roquefort", "feta", "ricotta", "mascarpone", "raclette",
            "reblochon", "cheddar", "skyr", "dessert lacte", "creme dessert", "margarine", "fromage rape",
        ),
        "epicerie_salee" to listOf(
            "pate", "spaghetti", "tagliatelle", "penne", "fusilli", "coquillette", "lasagne", "riz", "semoule",
            "quinoa", "boulgour", "lentille", "pois chiche", "haricot rouge", "haricot blanc", "farine",
            "huile", "huile d olive", "vinaigre", "moutarde", "mayonnaise", "ketchup", "sel", "poivre",
            "epice", "curry", "paprika", "cumin", "muscade", "cannelle", "herbe de provence", "bouillon",
            "cube", "sauce tomate", "concentre de tomate", "coulis de tomate", "tomate pelee", "conserve",
            "thon", "sardine", "mais", "olive", "cornichon", "chip", "biscuit aperitif", "cacahuete",
            "soupe", "puree", "chapelure", "levure", "fecule", "maizena", "sauce soja", "pesto", "nouille",
            "vermicelle", "polenta", "flocon d avoine", "graine",
        ),
        "epicerie_sucree" to listOf(
            "sucre", "sucre glace", "cassonade", "miel", "confiture", "pate a tartiner", "nutella", "chocolat",
            "cacao", "cafe", "the", "tisane", "infusion", "cereale", "muesli", "biscuit", "gateau", "madeleine",
            "compote", "sirop", "bonbon", "vanille", "levure chimique", "amande", "noisette", "noix",
            "raisin sec", "fruit sec", "pruneau", "datte", "pepite de chocolat", "creme de marron",
            "lait concentre", "gelatine", "barre de cereale", "speculoos", "crepe",
        ),
        "surgeles" to listOf(
            "surgele", "glace", "sorbet", "frite", "poisson pane", "legume surgele", "pizza surgelee",
            "glacon", "bac a glace", "nugget", "cordon bleu", "epinard surgele",
        ),
        "boissons" to listOf(
            "eau", "eau gazeuse", "jus", "jus d orange", "jus de pomme", "soda", "coca", "limonade", "biere",
            "vin", "champagne", "cidre", "sirop de", "lait d amande", "lait d avoine", "boisson", "ice tea",
        ),
        "hygiene" to listOf(
            "shampoing", "shampooing", "apres shampoing", "gel douche", "savon", "dentifrice", "brosse a dent",
            "deodorant", "coton", "coton tige", "rasoir", "mousse a raser", "creme hydratante", "protection",
            "serviette hygienique", "tampon", "mouchoir", "papier toilette", "pq", "couche", "lingette",
            "pansement", "doliprane", "paracetamol", "medicament", "creme solaire", "maquillage", "vernis",
        ),
        "entretien" to listOf(
            "lessive", "adoucissant", "liquide vaisselle", "pastille lave vaisselle", "tablette lave vaisselle",
            "eponge", "essuie tout", "sopalin", "sac poubelle", "javel", "nettoyant", "detergent",
            "papier aluminium", "film alimentaire", "papier cuisson", "ampoule", "pile", "allumette",
            "desodorisant", "vinaigre blanc", "sel lave vaisselle", "produit vaisselle", "serpillere",
        ),
        "animaux" to listOf(
            "croquette", "patee", "litiere", "friandise chat", "friandise chien", "nourriture chat",
            "nourriture chien",
        ),
    )

    /** Mots-clés triés du plus long au plus court : "pomme de terre" gagne contre "pomme". */
    private val SORTED: List<Pair<String, String>> = KEYWORDS
        .flatMap { (cat, words) -> words.map { IngredientParser.normalize(it) to cat } }
        .sortedByDescending { it.first.length }

    fun categorize(text: String, overrides: Map<String, String> = emptyMap()): String {
        val n = IngredientParser.normalize(text)
        if (n.isEmpty()) return OTHER
        overrides[n]?.let { return it }
        // En français, le mot principal vient en tête ("glace vanille", "jus d'orange") :
        // on retient le mot-clé trouvé le plus tôt, puis le plus long ("pomme de terre" > "pomme").
        val padded = " $n "
        var best: Pair<Int, String>? = null
        for ((kw, cat) in SORTED) {
            val i = padded.indexOf(" $kw ")
            if (i >= 0 && (best == null || i < best.first)) best = i to cat
        }
        return best?.second ?: OTHER
    }

    /** Ordre des rayons pour un magasin, en complétant avec les rayons manquants. */
    fun orderFor(storeOrder: List<String>): List<String> =
        if (storeOrder.isEmpty()) defaultOrder
        else storeOrder.filter { k -> ALL.any { it.key == k } } + defaultOrder.filterNot { it in storeOrder }
}
