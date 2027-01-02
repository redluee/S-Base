package nl.sbase.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Readable accents: a port of `backend/src/shared/color.ts`, with the same known values in its test. */
object Accents {
    private const val TEXT_CONTRAST = 4.5
    private val DARK_GROUND = rgb("#2e2e31")
    private val LIGHT_GROUND = rgb("#e6e9e8")

    val DarkInk = Color(0xFF09090B)
    val LightInk = Color.White

    private fun rgb(hex: String): DoubleArray {
        val value = hex.removePrefix("#").toInt(16)
        return doubleArrayOf(linear((value shr 16) / 255.0), linear((value shr 8 and 255) / 255.0), linear((value and 255) / 255.0))
    }

    private fun linear(channel: Double) = if (channel <= 0.04045) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)
    private fun gamma(channel: Double) = if (channel <= 0.0031308) channel * 12.92 else 1.055 * channel.pow(1 / 2.4) - 0.055
    private fun luminance(c: DoubleArray) = 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2]

    private fun contrast(a: DoubleArray, b: DoubleArray): Double {
        val (one, two) = luminance(a) to luminance(b)
        return (max(one, two) + 0.05) / (min(one, two) + 0.05)
    }

    fun contrast(a: String, b: String): Double = contrast(rgb(a), rgb(b))

    private fun oklab(c: DoubleArray): DoubleArray {
        val l = cbrt(0.4122214708 * c[0] + 0.5363325363 * c[1] + 0.0514459929 * c[2])
        val m = cbrt(0.2119034982 * c[0] + 0.6806995451 * c[1] + 0.1073969566 * c[2])
        val s = cbrt(0.0883024619 * c[0] + 0.2817188376 * c[1] + 0.6299787005 * c[2])
        return doubleArrayOf(
            0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s,
        )
    }

    private fun fromOklab(lightness: Double, a: Double, b: Double): DoubleArray {
        val l = (lightness + 0.3963377774 * a + 0.2158037573 * b).pow(3)
        val m = (lightness - 0.1055613458 * a - 0.0638541728 * b).pow(3)
        val s = (lightness - 0.0894841775 * a - 1.291485548 * b).pow(3)
        return doubleArrayOf(
            4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
            -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
            -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s,
        )
    }

    /** The colour at another lightness, with as much of its chroma as a screen can show there. */
    private fun atLightness(lab: DoubleArray, lightness: Double): String {
        var keep = 1.0
        while (true) {
            val share = max(keep, 0.0)
            val linear = fromOklab(lightness, lab[1] * share, lab[2] * share)
            if (keep <= 0 || linear.all { it >= -0.0005 && it <= 1.0005 }) {
                return linear.joinToString("", "#") { "%02x".format((gamma(it.coerceIn(0.0, 1.0)) * 255).roundToInt()) }
            }
            keep -= 0.02
        }
    }

    private fun isReadable(hex: String, light: Boolean): Boolean {
        val color = rgb(hex)
        val ground = if (light) LIGHT_GROUND else DARK_GROUND
        return (luminance(color) < luminance(ground)) == light && contrast(color, ground) >= TEXT_CONTRAST
    }

    /**
     * The colour itself when it can be read as text on every surface of the theme, otherwise the nearest lightness that
     * can. The ink of the theme (dark on a light accent, white on a dark one) is then readable on it as well.
     */
    fun readable(hex: String, light: Boolean): String {
        val lab = oklab(rgb(hex))
        val step = if (light) -0.005 else 0.005
        var color = hex
        var lightness = lab[0]
        while (!isReadable(color, light)) {
            lightness += step
            color = atLightness(lab, lightness.coerceIn(0.0, 1.0))
        }
        return color
    }

    /** What is drawn on top of a colour that is not changed for the theme, such as the glyph of a badge. */
    fun inkOn(color: Color): Color = inkOn("#%06x".format(color.toArgb() and 0xFFFFFF))
    fun inkOn(hex: String): Color = if (contrast(hex, "#09090b") >= TEXT_CONTRAST) DarkInk else LightInk
}
