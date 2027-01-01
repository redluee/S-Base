package nl.sbase.lists

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same cases as the tests of the web app and the backend. */
class RulesTest {
    private fun wish(text: String) = parseWishInput(text)
    private fun item(id: String, group: String? = null, position: Double = 0.0, price: Long? = null, max: Long? = null, options: List<ListOption> = emptyList()) =
        ListItem(id, "l", group, id, position = position, priceCents = price, priceMaxCents = max, options = options)

    @Test fun `wishes with links and prices`() {
        assertEquals(ItemInput("Tent", priceCents = 15000), wish("Tent 150,-"))
        assertEquals(ItemInput("Fiets 28"), wish("Fiets 28"))
        assertEquals("https://www.winkel.nl/p/gouden-broodrooster", wish("https://www.winkel.nl/p/gouden-broodrooster").title)
        assertEquals("https://winkel.nl/x", wish("winkel.nl/x").url)
        assertEquals(ItemInput("Broodrooster", "https://winkel.nl/x", 4500), wish("Broodrooster https://winkel.nl/x €45"))
        for ((text, cents) in listOf("Lamp €10" to 1000L, "Lamp € 10,-" to 1000L, "Lamp 12,50" to 1250L, "Lamp 12.50 euro" to 1250L, "Lamp €1.299,00" to 129900L)) {
            assertEquals(text, ItemInput("Lamp", priceCents = cents), wish(text))
        }
        assertEquals(ItemInput("Fiets", priceCents = 3000, priceMaxCents = 8000), wish("Fiets €30 - €80"))
        assertEquals(ItemInput("Fiets", priceCents = 3000, priceMaxCents = 8000), wish("Fiets €80-30"))
        assertEquals(ItemInput("iPad 11"), wish("iPad 11"))
        assertEquals(ItemInput("Boek 10-20"), wish("Boek 10-20"))
        assertNull(wish("v2.0 gids").url)
        assertEquals(ItemInput("12,50"), wish("12,50"))
    }

    @Test fun `quotes with an author`() {
        val cases = mapOf(
            "“Wees jezelf” - Iemand" to ("Wees jezelf" to "Iemand"), "\"Een - twee\" — Naam Achternaam" to ("Een - twee" to "Naam Achternaam"),
            "Doe maar gewoon – Anoniem" to ("Doe maar gewoon" to "Anoniem"), "\"Een - twee\"" to ("Een - twee" to null),
            "Zelf-vertrouwen helpt" to ("Zelf-vertrouwen helpt" to null), "Tekst - " to ("Tekst -" to null),
        )
        for ((text, want) in cases) assertEquals(text, want, parseQuoteInput(text).let { it.title to it.author })
    }

    @Test fun `links and titles`() {
        assertEquals("winkel.nl", domainOf("https://www.winkel.nl/a"))
        assertNull(domainOf("nonsense"))
        assertEquals("Gouden broodrooster 2000", titleFromUrl("https://www.winkel.nl/producten/gouden-broodrooster-2000.html?x=1"))
        assertEquals("winkel.nl", titleFromUrl("https://winkel.nl/"))
        assertEquals("winkel.nl", titleFromUrl("https://winkel.nl/p/123456"))
        assertEquals("Lamp groot", displayTitle("https://winkel.nl/p/lamp-groot", "https://winkel.nl/p/lamp-groot"))
        assertEquals(listOf("a", "b", "c"), splitLines("a\n\n  b  \r\nc"))
        assertEquals("https://example.com/a", normalizeUrl("example.com/a"))
        assertEquals("http://example.com/", normalizeUrl("http://example.com"))
        for (bad in listOf("javascript:alert(1)", "ftp://example.com", "two words.com", "localhost", "", "https://example.com/" + "a".repeat(4000))) {
            assertNull(bad.take(30), normalizeUrl(bad))
        }
    }

    @Test fun `text from another app`() {
        val shared = "Mooie lamp https://winkel.nl/p/lamp"
        val links = SList("1", Kind.COLLECTION, Style.LINKS, "Links")
        assertEquals(listOf(ItemInput("Mooie lamp", "https://winkel.nl/p/lamp")), parseShared(links, shared))
        assertEquals("https://winkel.nl/p/lamp", parseShared(links.copy(kind = Kind.CHECKLIST, style = null), shared).single().note)
        assertEquals(listOf("een", "twee"), parseShared(links.copy(style = Style.PLAIN), "een\ntwee").map { it.title })
        assertEquals("een twee", parseShared(links.copy(style = Style.QUOTES), "een\ntwee").single().title)
        assertTrue(hasLink(shared))
    }

    @Test fun `prices in fields`() {
        assertEquals(129900L, parseAmount("1.299"))
        assertNull(parseAmount("abc"))
        assertEquals(1000L, parsePriceInput("€ 10,-"))
        assertEquals("€ 45", formatPrice(4500))
        assertEquals("€ 1.299,50", formatPrice(129950))
        assertEquals("€ 30 – € 80", formatRange(PriceRange(3000, 8000)))
        assertEquals("12,50", priceInputValue(1250))
        assertEquals(PriceEntry(3000, 8000), resolvePrice("80", "30"))
        assertEquals(PriceEntry(3000), resolvePrice("30", "30"))
        assertEquals(PriceEntry(), resolvePrice("", "50"))
        assertEquals(PriceEntry.Bad.Min, resolvePrice("abc", "").bad)
        assertEquals(PriceEntry.Bad.Max, resolvePrice("10", "x1").bad)
    }

    @Test fun `what a wish costs`() {
        fun option(price: Long, verdict: String) = ListOption("$price", "i", "o", priceCents = price, verdict = verdict)
        val rejected = option(500, Verdict.REJECTED)
        val open = option(700, Verdict.OPEN)
        assertEquals(PriceRange(900, 900), wishPrice(item("a", price = 100, options = listOf(rejected, option(900, Verdict.CHOSEN), open))))
        assertEquals(PriceRange(100, 300), wishPrice(item("a", price = 100, max = 300)))
        assertEquals(PriceRange(700, 700), wishPrice(item("a", options = listOf(rejected, open))))
        assertEquals(WishTotal(1500, 2500, 1), wishTotal(listOf(item("a", price = 1000, max = 2000), item("b", price = 500), item("c"))))
    }

    private val monday = LocalDate.parse("2026-03-02")

    @Test fun `a checklist has sections for today and later`() {
        val groups = listOf(
            ListGroup("g-b", "l", "Beta", "wed", 2.0), ListGroup("g-a", "l", "Alpha", "daily", 1.0), ListGroup("g-c", "l", "Gamma", "mon", 3.0),
        )
        val items = listOf(
            item("i1", "g-a", 1.0), item("i2", "g-a", 2.0), item("i3", "g-b", 1.0), item("i4", null, 1.0), item("i5", "g-c", 1.0), item("i6", "gone", 2.0),
        )
        val checks = listOf(ListCheck("i1", "2026-03-02"), ListCheck("i4", ""), ListCheck("i2", "2026-03-01"))
        val model = buildChecklist(groups, items, checks, monday)
        assertEquals(listOf(CheckSection.LOOSE, "g-a", "g-c"), model.due.map { it.id })
        assertEquals(listOf("i4", "i6"), model.due[0].rows.map { it.item.id })
        assertEquals(listOf("g-b"), model.later.map { it.id })
        assertEquals(Progress(2, 5), model.progress)
        assertEquals(Progress(2, 5), runProgress(items, groups, checks, monday))
        assertEquals(listOf("g-b", "g-c"), buildChecklist(groups, items, checks, monday.plusDays(1)).later.map { it.id })
        assertEquals(listOf(1, 6), listOf(laterRank("tue", monday), laterRank("sun", monday)))
        assertEquals(2, buildChecklist(groups.take(1), emptyList(), emptyList(), monday.plusDays(2), true).due.size)
    }

    @Test fun `a finished round keeps what was due or ticked`() {
        val groups = listOf(ListGroup("fri", "l", "fri", "fri", 2.0), ListGroup("wed", "l", "wed", "wed", 1.0))
        val items = listOf(item("a", "wed", 1.0), item("b", "fri", 1.0), item("c", "fri", 2.0), item("d", null, 1.0))
        val snapshot = buildRunSnapshot(groups, items, listOf(ListCheck("a", ""), ListCheck("c", "")), Instant.parse("2026-01-07T12:00:00Z"))
        assertEquals(
            listOf(
                SnapshotGroup(null, listOf(SnapshotItem("d", false))), SnapshotGroup("wed", listOf(SnapshotItem("a", true))),
                SnapshotGroup("fri", listOf(SnapshotItem("c", true))),
            ),
            snapshot,
        )
        val run = ListRun("r", "l", finishedAt = "2026-01-07T12:00:00.000Z", note = " ok ", snapshot = snapshot)
        assertTrue(runAsText(run, "Ronde", "2 van 3", "Notities").endsWith("[ ] d\n\nwed\n[x] a\n\nfri\n[x] c\n\nNotities\nok"))
    }

    @Test fun `moving rows`() {
        val rows = listOf(item("a", position = 1.0), item("b", position = 2.0), item("c", position = 3.0))
        assertEquals(listOf(Place("c", 1.5)), planMove(rows, "c", "a", "b"))
        assertEquals(listOf(Place("c", 0.0)), planMove(rows, "c", null, "a"))
        assertEquals(emptyList<Place>(), planMove(rows, "b", "a", "c"))
        val tight = listOf(item("a", position = 1.0), item("b", position = 1.0), item("c", position = 5.0))
        assertEquals(listOf("a", "c", "b"), planMove(tight, "c", "a", "b").associate { it.id to it.position }.let { new -> tight.sortedBy { new[it.id] ?: it.position }.map { it.id } })
    }

    @Test fun `quotes, pages and order`() {
        val quotes = listOf(item("a").copy(author = "Jip"), item("b").copy(author = "jip "), item("c").copy(author = "Ant"), item("d"))
        assertEquals(listOf(AuthorCount("jip", "Jip", 2), AuthorCount("ant", "Ant", 1)), authorsOf(quotes))
        assertEquals(listOf(null, 12, Limits.PAGE), listOf(parsePage("0"), parsePage("p. 012"), parsePage("1234567")))
        assertEquals("c", shuffledFrom(listOf("a", "b", "c"), "c").first())
        assertEquals(listOf(0, 1, 4), listOf(60, 61, 9000).map(::quoteTier))
    }

    @Test fun `search looks in everything and ignores accents`() {
        val data = ListsSnapshot(
            listOf(SList("l", Kind.WISHLIST, name = "Café")), listOf(ListGroup("g", "l", "Zoë")),
            listOf(item("Lamp", "g", options = listOf(ListOption("o", "Lamp", "Rode lamp")))),
        )
        assertEquals(listOf("list"), searchAll(ListsIndex(data), "cafe").flatMap { it.hits }.map { it.kind })
        assertEquals(listOf("group", "item"), searchAll(ListsIndex(data), "zoe").flatMap { it.hits }.map { it.kind })
        assertEquals(listOf("option"), searchAll(ListsIndex(data), "rode lamp").flatMap { it.hits }.map { it.kind })
    }
}
