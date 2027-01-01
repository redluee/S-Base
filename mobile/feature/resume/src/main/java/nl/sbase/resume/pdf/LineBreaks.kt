package nl.sbase.resume.pdf

import kotlin.math.abs
import kotlin.math.pow

/** A word and the space after it. */
data class Word(val width: Float, val space: Float)

private const val INFINITY = 10_000f

/**
 * Breaks a paragraph into lines the way the PDF of the web app does (Knuth and Plass: the whole paragraph is weighed,
 * spaces may shrink by a third), so both give the same pages. Gives the index of the first word of every line.
 */
fun lineStarts(words: List<Word>, width: Float): List<Int> {
    if (words.isEmpty()) return listOf(0)
    var tolerance = 4f
    while (true) {
        weigh(words, width, tolerance)?.let { return it }
        if (tolerance >= 50f) return nearest(words, width)
        tolerance += 5f
    }
}

private fun ratio(natural: Float, spaces: Float, width: Float, isLast: Boolean): Float = when {
    natural < width && isLast -> (width - natural) / (INFINITY + spaces / 2)
    natural < width -> if (spaces > 0) (width - natural) / (spaces / 2) else INFINITY
    natural > width -> if (spaces > 0) (width - natural) / (spaces / 3) else -INFINITY
    else -> 0f
}

private class Break(val word: Int, val fitness: Int, val demerits: Double, val previous: Break?)

private fun weigh(words: List<Word>, width: Float, tolerance: Float): List<Int>? {
    val at = Array<List<Break>>(words.size + 1) { emptyList() }
    at[0] = listOf(Break(0, 0, 0.0, null))
    for (end in 1..words.size) {
        val best = arrayOfNulls<Break>(4)
        var natural = -words[end - 1].space
        var spaces = -words[end - 1].space
        for (start in end - 1 downTo 0) {
            natural += words[start].width + words[start].space
            spaces += words[start].space
            val ratio = ratio(natural, spaces, width, end == words.size)
            if (ratio < -1) break
            if (ratio > tolerance) continue
            val fitness = if (ratio < -0.5f) 0 else if (ratio <= 0.5f) 1 else if (ratio <= 1f) 2 else 3
            val line = (10 + 100 * abs(ratio).toDouble().pow(3)).pow(2)
            for (from in at[start]) {
                val demerits = from.demerits + line + if (abs(fitness - from.fitness) > 1) 3000 else 0
                if (demerits < (best[fitness]?.demerits ?: Double.MAX_VALUE)) best[fitness] = Break(end, fitness, demerits, from)
            }
        }
        at[end] = best.filterNotNull()
    }
    var step: Break? = at[words.size].minByOrNull { it.demerits } ?: return null
    return buildList {
        step = step?.previous
        while (step != null) {
            add(step!!.word)
            step = step!!.previous
        }
    }.reversed()
}

/** For a word that is wider than the line: every line gets as close to the width as it can. */
private fun nearest(words: List<Word>, width: Float): List<Int> = buildList {
    var start = 0
    while (start < words.size) {
        add(start)
        var natural = 0f
        var spaces = 0f
        var best = start + 1
        var distance = Float.MAX_VALUE
        for (end in start + 1..words.size) {
            natural += words[end - 1].width
            val off = abs(ratio(natural, spaces, width, false))
            if (natural - spaces / 3 > width) break
            if (off <= distance) {
                best = end
                distance = off
            }
            if (end == words.size) best = end
            natural += words[end - 1].space
            spaces += words[end - 1].space
        }
        start = best
    }
}
