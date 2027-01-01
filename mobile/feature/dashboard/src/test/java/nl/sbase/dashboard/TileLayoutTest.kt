package nl.sbase.dashboard

import kotlin.random.Random
import nl.sbase.core.app.Modules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The cases of `frontend/src/app/dashboard/tile-layout.test.ts`. */
class TileLayoutTest {
    private val ids = Modules.all.map { it.id }

    private fun check(ids: List<String>, layout: DashboardLayout) {
        val tiles = arrangeTiles(ids, layout)
        assertEquals(ids.toSet(), tiles.map { it.id }.toSet())
        assertEquals(ids.size, tiles.size)
        for (grid in listOf(2, 4)) {
            val open = tiles.filter { !it.isCompact }.map { it.id }.toSet()
            val cells = placeTiles(tiles, grid).filterKeys { it in open }.values
            val rows = cells.maxOfOrNull { it.row + it.rows } ?: 0
            val filled = cells.flatMap { cell -> (0 until cell.rows * cell.columns).map { (cell.row + it / cell.columns) * grid + cell.column + it % cell.columns } }
            assertTrue("Holes for $ids: $layout", filled.size == rows * grid && filled.toSet().size == filled.size)
        }
    }

    @Test fun `no holes for any combination of permissions`() {
        for (mask in 0 until (1 shl ids.size)) check(ids.filterIndexed { index, _ -> mask and (1 shl index) != 0 }, DashboardLayout())
    }

    @Test fun `no holes for any order, size and contraction`() {
        val pick = Random(7)
        repeat(20_000) {
            val open = ids.filter { pick.nextInt(4) > 0 }
            check(
                open,
                DashboardLayout(open.shuffled(pick), open.associateWith { listOf("small", "wide", "large")[pick.nextInt(3)] }, open.filter { pick.nextInt(5) == 0 }),
            )
        }
    }

    @Test fun `the first module is large and the ones with most to show are wide`() {
        val tiles = arrangeTiles(ids, DashboardLayout())
        assertEquals("todo" to TileSize.Large, tiles[0].id to tiles[0].size)
        assertEquals(listOf("finance", "photos", "movies"), tiles.filter { it.size == TileSize.Wide }.map { it.id })
    }

    @Test fun `follows the saved order, with new modules at the end`() {
        val layout = DashboardLayout(listOf("movies", "pulse", "finance"), mapOf("movies" to "wide", "finance" to "wide", "todo" to "wide"))
        assertEquals(listOf("movies", "finance", "todo"), arrangeTiles(listOf("todo", "finance", "movies"), layout).map { it.id })
    }

    private fun DashboardLayout.tile(id: String) = arrangeTiles(ids, this).first { it.id == id }

    @Test fun `steps from large to contracted and opens at the last size`() {
        var layout = DashboardLayout().resize("finance", TileSize.Large)
        assertNull(layout.tile("finance").larger)
        layout = layout.resize("finance", layout.tile("finance").smaller!!)
        assertEquals(TileSize.Wide, layout.tile("finance").size)
        layout = layout.resize("finance", TileSize.Compact)
        assertEquals(PlacedTile("finance", TileSize.Compact, larger = TileSize.Wide), layout.tile("finance"))
        assertEquals(TileSize.Wide, layout.reopen("finance").tile("finance").size)
    }

    @Test fun `moves a tile and keeps modules without access`() {
        val layout = DashboardLayout(listOf("todo", "pulse", "finance", "movies"), mapOf("todo" to "wide", "finance" to "wide", "movies" to "wide"))
        val tiles = arrangeTiles(listOf("todo", "finance", "movies"), layout)
        assertEquals(listOf("finance", "movies", "todo", "pulse"), layout.move(tiles, "todo", "movies").order)
        assertEquals(listOf("movies", "todo", "finance", "pulse"), layout.move(tiles, "movies", "todo").order)
    }

    @Test fun `steps stay among open or among contracted tiles`() {
        val tiles = arrangeTiles(listOf("todo", "finance", "movies"), DashboardLayout(collapsed = listOf("movies")))
        assertEquals("finance", neighbour(tiles, "todo", 1))
        assertNull(neighbour(tiles, "todo", -1))
        assertNull(neighbour(tiles, "finance", 1))
    }

    @Test fun `a money tile goes through everything, chart only and nothing`() {
        val chart = DashboardLayout().show("finance", Visibility.Chart)
        assertEquals(Visibility.Chart to Visibility.All, chart.visibilityOf("finance") to chart.visibilityOf("cashflow"))
        val none = chart.show("finance", Visibility.None)
        assertEquals(Visibility.None, none.visibilityOf("finance"))
        assertEquals(TileSize.Compact, none.tile("finance").size)
        assertEquals(Visibility.Chart, none.reopen("finance").visibilityOf("finance"))
        assertEquals(DashboardLayout(), none.show("finance", Visibility.All))
    }

    @Test fun `a reset never reveals amounts`() {
        val layout = DashboardLayout(listOf("you"), mapOf("you" to "large"), listOf("cashflow", "todo"), listOf("finance"))
        assertEquals(DashboardLayout(collapsed = listOf("cashflow"), chartOnly = listOf("finance")), layout.reset())
    }
}
