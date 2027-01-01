package nl.sbase.recipes

private val WORDS = Regex("[\\p{L}]+")
private val BRACKETS = Regex("\\([^)]*\\)")
private val DOUBLED = Regex("(\\p{L})\\1+")

/** A word in a form that is the same for one and many: "tomaat" and "tomaten" both give "tomat". */
private fun stem(word: String): String {
    val plain = sortText(word).replace(DOUBLED, "$1")
    return when {
        plain.length > 4 && plain.endsWith("en") -> plain.dropLast(2)
        plain.length > 3 && plain.endsWith("s") -> plain.dropLast(1)
        plain == "uien" -> "ui"
        else -> plain
    }
}

private fun words(text: String) = WORDS.findAll(text).map { stem(it.value) }.toList()

/** The ingredients that a step talks about, so their amounts can be shown with it. Looks at the last word of the name. */
fun ingredientsIn(step: String, ingredients: List<RecipeIngredient>): List<RecipeIngredient> {
    val used = words(step).toSet()
    return ingredients.filter { ingredient ->
        words(ingredient.name.replace(BRACKETS, " ").substringBefore(',')).lastOrNull()?.let { it.length > 1 && it in used } == true
    }
}

data class StepTimer(val seconds: Int, val text: String)

private val TIMES = Regex(
    """(?<![\d,.])(\d{1,3})(?:\s*(?:-|–|tot|à|of)\s*\d{1,3})?\s*(uur|uren|minuten|minuut|min|seconden|sec)\b|\b(half uur|halfuur|anderhalf uur|kwartier)\b""",
    RegexOption.IGNORE_CASE,
)

/** Times in a step. Of "6-7 minuten" the first, so there is time to look. */
fun timersIn(step: String): List<StepTimer> = TIMES.findAll(step).mapNotNull { match ->
    val (number, unit, words) = match.destructured
    val seconds = when (words.lowercase()) {
        "half uur", "halfuur" -> 30 * 60
        "anderhalf uur" -> 90 * 60
        "kwartier" -> 15 * 60
        else -> number.toInt() * when {
            unit.startsWith("u", true) -> 3600
            unit.startsWith("m", true) -> 60
            else -> 1
        }
    }
    StepTimer(seconds, match.value.trim()).takeIf { seconds > 0 }
}.distinctBy { it.seconds }.toList()
