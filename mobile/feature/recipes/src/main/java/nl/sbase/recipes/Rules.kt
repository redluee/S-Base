package nl.sbase.recipes

import java.text.Normalizer
import nl.sbase.core.text.t
import nl.sbase.core.ui.Numbers

// backend/src/shared/recipes.ts

val RECIPE_STATUSES = listOf("to try", "success", "needs tweak", "failure", "archived")
const val DEFAULT_RECIPE_STATUS = "to try"
val WINE_TYPES = listOf("red", "white", "rose", "sparkling", "dessert")
val WINE_VINTAGES = 1900..2100
val PURCHASE_LOCATIONS = listOf("supermarket", "wine_shop", "winery", "online", "restaurant", "gift", "other")
val RECIPE_UNITS = listOf("g", "kg", "ml", "l", "pcs", "tsp", "tbsp", "pinch")
const val DEFAULT_RECIPE_UNIT = "pcs"
const val RECIPE_IMPORT_MAX_LENGTH = 40000

// backend/src/shared/search.ts

private val ACCENTS = Regex("\\p{Mn}+")
private val IGNORED = Regex("[ \\-/]")

/** For sorting: without capitals and accents. */
fun sortText(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD).replace(ACCENTS, "").lowercase()

fun searchText(text: String): String = sortText(text).replace(IGNORED, "")

// frontend/src/app/recipes/kitchens.ts

data class Kitchen(val name: String, val flag: String)

val KITCHENS = listOf(
    Kitchen("Amerikaans", "🇺🇸"), Kitchen("Brits", "🇬🇧"), Kitchen("Caribisch", "🇯🇲"), Kitchen("Chinees", "🇨🇳"),
    Kitchen("Nederlands", "🇳🇱"), Kitchen("Egyptisch", "🇪🇬"), Kitchen("Ethiopisch", "🇪🇹"), Kitchen("Frans", "🇫🇷"),
    Kitchen("Duits", "🇩🇪"), Kitchen("Grieks", "🇬🇷"), Kitchen("Hawaïaans", "🌺"), Kitchen("Indiaas", "🇮🇳"),
    Kitchen("Indonesisch", "🇮🇩"), Kitchen("Italiaans", "🇮🇹"), Kitchen("Japans", "🇯🇵"), Kitchen("Koreaans", "🇰🇷"),
    Kitchen("Libanees", "🇱🇧"), Kitchen("Maleisisch", "🇲🇾"), Kitchen("Mexicaans", "🇲🇽"), Kitchen("Marokkaans", "🇲🇦"),
    Kitchen("Pools", "🇵🇱"), Kitchen("Portugees", "🇵🇹"), Kitchen("Spaans", "🇪🇸"), Kitchen("Thais", "🇹🇭"),
    Kitchen("Turks", "🇹🇷"), Kitchen("Vietnamees", "🇻🇳"),
)

private val FLAGS = KITCHENS.associate { it.name.lowercase() to it.flag }

fun flagOf(kitchen: String?): String? = FLAGS[kitchen.orEmpty().lowercase().trim()]

// The lists

enum class RecipeSort(val label: String) { Name("Name"), Rating("Rating"), Time("Time") }
enum class WineSort(val label: String) { Brand("Brand / Winery"), Rating("Rating"), Vintage("Vintage / Year") }

/** Rows without a value come last in both directions, as on the server. */
private fun <T, K : Comparable<K>> List<T>.ordered(descending: Boolean, id: (T) -> Long, value: (T) -> K?): List<T> {
    val (known, unknown) = partition { value(it) != null }
    val byValue = if (descending) compareByDescending { row: T -> value(row)!! } else compareBy { row: T -> value(row)!! }
    return known.sortedWith(byValue.thenBy(id)) + unknown.sortedBy(id)
}

fun List<Recipe>.sorted(by: RecipeSort, descending: Boolean): List<Recipe> = when (by) {
    RecipeSort.Name -> ordered(descending, { it.recipeId }) { sortText(it.name) }
    RecipeSort.Rating -> ordered(descending, { it.recipeId }) { it.rating }
    RecipeSort.Time -> ordered(descending, { it.recipeId }) { it.cookingTime }
}

/** Looks in the name, the kitchen and the ingredients. */
fun List<Recipe>.search(query: String, details: Map<Long, FullRecipe>): List<Recipe> {
    val wanted = searchText(query)
    if (wanted.isEmpty()) return this
    return filter { row ->
        wanted in searchText(row.name) || wanted in searchText(row.kitchen.orEmpty()) ||
            details[row.recipeId]?.ingredients.orEmpty().any { wanted in searchText(it.name) }
    }
}

/** Kitchens and ingredients that go with what is being typed, most used first. */
fun searchSuggestions(query: String, rows: List<Recipe>, details: Map<Long, FullRecipe>, limit: Int = 8): List<String> {
    val wanted = searchText(query)
    if (wanted.length < 2) return emptyList()
    val names = rows.mapNotNull { it.kitchen } + details.values.flatMap { recipe -> recipe.ingredients.map { it.name } }
    return names.filter { wanted in searchText(it) && searchText(it) != wanted }.mostUsed().take(limit)
}

fun List<String>.mostUsed(): List<String> = map { it.trim() }.filter { it.isNotEmpty() }
    .groupBy { it.lowercase() }.values.sortedWith(compareByDescending<List<String>> { it.size }.thenBy { sortText(it[0]) }).map { it[0] }

fun List<Wine>.sorted(by: WineSort, descending: Boolean): List<Wine> = when (by) {
    WineSort.Brand -> ordered(descending, { it.wineId }) { sortText(it.brand) }
    WineSort.Rating -> ordered(descending, { it.wineId }) { it.rating }
    WineSort.Vintage -> ordered(descending, { it.wineId }) { it.vintage }
}

fun List<Wine>.search(query: String): List<Wine> {
    val wanted = searchText(query)
    if (wanted.isEmpty()) return this
    return filter { wine ->
        listOf(wine.brand, wine.variety, wine.countryRegion, wine.purchaseLocation, wine.purchaseLocation?.let { t(it) }, wine.notes)
            .any { it != null && wanted in searchText(it) }
    }
}

/** Suggestions for a field that start with or contain what is typed, without what is already there. */
fun matching(known: List<String>, typed: String, limit: Int = 8): List<String> {
    val wanted = searchText(typed)
    if (wanted.isEmpty()) return emptyList()
    val found = known.filter { wanted in searchText(it) && it != typed.trim() }
    return found.sortedBy { if (searchText(it).startsWith(wanted)) 0 else 1 }.take(limit)
}

// Amounts

fun amount(quantity: Double): String = Numbers.plain(quantity, 2)

/** The amount as text to edit: without dots between thousands. */
fun editable(quantity: Double): String = Numbers.plain(quantity, 4).replace(".", "")

fun unitText(unit: String?): String = when (unit) {
    null, "" -> ""
    else -> t(unit)
}

fun RecipeIngredient.amountText(): String = listOf(amount(quantity), unitText(unit)).filter { it.isNotEmpty() }.joinToString(" ")

/** A rating as the server stores it: a whole number. */
fun ratingText(rating: Double): String = Numbers.plain(rating, 1) + "/10"

fun timeText(minutes: Double): String = "${Numbers.plain(minutes, 0)} min"

fun Recipe.hasTime() = (cookingTime ?: 0.0) > 0

private val UNIT_WORDS = mapOf(
    "g" to "g", "gr" to "g", "gram" to "g", "kg" to "kg", "kilo" to "kg", "ml" to "ml", "l" to "l", "liter" to "l",
    "el" to "tbsp", "eetlepel" to "tbsp", "eetlepels" to "tbsp", "tl" to "tsp", "theelepel" to "tsp", "theelepels" to "tsp",
    "stk" to "pcs", "stuk" to "pcs", "stuks" to "pcs", "snufje" to "pinch", "snuf" to "pinch", "snufjes" to "pinch",
)
private val AMOUNT_FIRST = Regex("""^(\d+/\d+|\d+(?:[.,]\d+)?|[½¼¾⅓⅔])\s*(.+)$""")
private val FRACTIONS = mapOf("½" to 0.5, "¼" to 0.25, "¾" to 0.75, "⅓" to 0.33, "⅔" to 0.67)

/** Reads "400 g penne" typed in one go. Null when it does not start with an amount. */
fun parseIngredient(text: String): RecipeIngredient? {
    val (number, rest) = AMOUNT_FIRST.matchEntire(text.trim())?.destructured ?: return null
    val quantity = FRACTIONS[number]
        ?: if ('/' in number) number.split('/').let { (top, bottom) -> top.toDouble() / bottom.toDouble() } else Numbers.parse(number)
    if (quantity == null || !quantity.isFinite() || quantity <= 0) return null
    val word = rest.substringBefore(' ').trimEnd('.').lowercase()
    val unit = UNIT_WORDS[word]
    val name = (if (unit != null && ' ' in rest) rest.substringAfter(' ') else rest).trim()
    if (name.isEmpty()) return null
    return RecipeIngredient(name.replaceFirstChar { it.uppercase() }, Math.round(quantity * 100) / 100.0, if (name == rest) DEFAULT_RECIPE_UNIT else unit ?: DEFAULT_RECIPE_UNIT)
}

/** The recipe as plain text, to send to someone. */
fun FullRecipe.shareText(): String = buildString {
    appendLine(name)
    description?.takeIf { it.isNotBlank() }?.let { appendLine(it) }
    if (ingredients.isNotEmpty()) {
        appendLine().appendLine(t("Ingredients"))
        ingredients.forEach { appendLine("- ${it.amountText()} ${it.name}" + if (it.isOptional) " (${t("optional")})" else "") }
    }
    if (steps.isNotEmpty()) {
        appendLine().appendLine(t("Steps"))
        steps.forEachIndexed { index, step -> appendLine("${index + 1}. ${step.description}") }
    }
}.trim()
