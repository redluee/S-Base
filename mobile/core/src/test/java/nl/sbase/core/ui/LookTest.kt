package nl.sbase.core.ui

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import nl.sbase.core.app.Modules
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {
    @After fun standard() = Look.show(Appearance())

    /** The same pairs as `backend/src/shared/color.test.ts`. */
    @Test fun `an accent is moved to where it can be read`() {
        val known = mapOf(
            "#00e3a4" to ("#00e3a4" to "#007653"), "#ffff00" to ("#ffff00" to "#6b6c06"), "#1e3a8a" to ("#6d93eb" to "#1e3a8a"),
            "#fe97b0" to ("#fe97b0" to "#a74964"), "#000000" to ("#959595" to "#000000"),
        )
        for ((color, looks) in known) assertEquals(color, looks, Accents.readable(color, false) to Accents.readable(color, true))
    }

    @Test fun `every preset and module can be read in both themes, with its ink on top`() {
        for (color in Look.PRESETS + Modules.all.map { it.identity }) for (light in listOf(false, true)) {
            val shown = Accents.readable(color, light)
            assertTrue("$color $light", Accents.contrast(shown, if (light) "#ffffff" else "#111111") >= 4.5)
        }
    }

    @Test fun `a module follows the general colour until it has its own`() {
        assertEquals(hex("#00e3a4"), Look.accent("recipes"))
        assertEquals(hex("#f7a921"), Look.identity("recipes"))
        Look.show(Appearance(accents = mapOf(Look.APP to "#5b9dff")))
        assertEquals(hex("#5b9dff"), Look.accent("recipes"))
        assertEquals(hex("#f7a921"), Look.identity("recipes"))
        Look.show(Appearance(accents = mapOf(Look.APP to "#5b9dff", "recipes" to "#ff6b5e")))
        assertEquals(hex("#ff6b5e"), Look.accent("recipes"))
        assertEquals(hex("#ff6b5e"), Look.identity("recipes"))
        assertEquals(hex("#5b9dff"), Look.accent("todo"))
    }

    @Test fun `the theme changes every scale`() {
        assertEquals(Color.Black, SignalPalette.background)
        Look.show(Appearance(ThemeChoice.Light))
        assertTrue(SignalPalette.isLight && FinPalette.isLight)
        assertEquals(TwLight.zinc500, Tw.zinc500)
    }

    @Test fun `a change shows before the server has it`() {
        val picked = Look.reduced(Appearance(ThemeChoice.Light, mapOf("todo" to "#5b9dff")), Look.accentChange(mapOf("recipes" to "#ff6b5e")))
        assertEquals(Appearance(ThemeChoice.Light, mapOf("todo" to "#5b9dff", "recipes" to "#ff6b5e")), picked)
        val back = Look.accentChange(mapOf("todo" to null))
        assertEquals(JsonNull, back.body!!.getValue("accents").jsonObject.getValue("todo"))
        assertEquals(mapOf("recipes" to "#ff6b5e"), Look.reduced(picked, back)!!.accents)
        assertEquals(ThemeChoice.System, Look.reduced(picked, Look.themeChange(ThemeChoice.System))!!.theme)
    }

    @Test fun `who logs out keeps the theme and loses the colours`() {
        Look.show(Appearance(ThemeChoice.Light, mapOf("todo" to "#5b9dff")))
        Look.forget()
        assertEquals(Appearance(ThemeChoice.Light), Look.appearance)
    }
}
