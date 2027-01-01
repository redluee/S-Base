package nl.sbase.lists

import nl.sbase.core.ui.Dates

object Sample {
    private val day = Dates.today()
    private val other = Schedule.weekdays[day.dayOfWeek.value % 7]
    private fun item(list: String, id: String, title: String, position: Int, group: String? = null) =
        ListItem(id, list, group, title, position = position.toDouble(), createdAt = "2026-01-01T10:00:00.000Z")

    val data = ListsSnapshot(
        lists = listOf(
            SList("wish", Kind.WISHLIST, null, "Verjaardagen", "coral", "gift", 0.0),
            SList("check", Kind.CHECKLIST, null, "Huis op orde", "teal", "home", 1.0),
            SList("quotes", Kind.COLLECTION, Style.QUOTES, "Mooie zinnen", "violet", "quote", 2.0),
            SList("stages", Kind.COLLECTION, Style.STAGES, "Boeken", "amber", "book", 3.0),
            SList("links", Kind.COLLECTION, Style.LINKS, "Om te lezen op internet", "sky", "globe", 4.0),
            SList("plain", Kind.COLLECTION, Style.PLAIN, "Klusjes", "lime", "wrench", 5.0),
            SList("none", Kind.WISHLIST, null, "Nieuwe keuken met een lange naam erbij", "pink", "utensils", 6.0),
        ),
        groups = listOf(
            ListGroup("g1", "wish", "Opa", position = 0.0), ListGroup("g2", "wish", "Zusje", position = 1.0),
            ListGroup("c1", "check", "Ochtend", Schedule.DAILY, 0.0), ListGroup("c2", "check", "Grote schoonmaak", other, 1.0),
            ListGroup("p", "plain", "Zolder", position = 0.0),
        ),
        items = listOf(
            item("wish", "w1", "Leeslamp voor naast de bank", 0, "g1").copy(
                url = "https://www.winkel.nl/p/leeslamp", note = "Met **warm** licht.\n\n- dimbaar\n- snoer van 2 meter",
                options = listOf(
                    ListOption("o1", "w1", "Messing, groot model", url = "https://www.winkel.nl/p/messing", priceCents = 8995, verdict = Verdict.CHOSEN),
                    ListOption("o2", "w1", "Zwart", "Kleiner", priceCents = 4500, position = 1.0),
                    ListOption("o3", "w1", "Wit", priceCents = 3900, verdict = Verdict.REJECTED, position = 2.0),
                ),
            ),
            item("wish", "w2", "Tent voor twee personen", 1, "g2").copy(priceCents = 12000, priceMaxCents = 18000, imageUrl = "/api/uploads/a.jpg"),
            item("wish", "w3", "Dagje uit", 2),
            item("wish", "w4", "Sokken", 3, "g1").copy(priceCents = 1250, status = Status.DONE, doneAt = "2026-02-01T10:00:00.000Z"),
            item("check", "h1", "Sleutels op het haakje", 0), item("check", "h2", "Bed opmaken", 0, "c1"),
            item("check", "h3", "Vaatwasser uitruimen en de keuken opruimen", 1, "c1").copy(note = "Glazen links"), item("check", "h4", "Ramen", 0, "c2"),
            item("quotes", "q1", "Wie een tuin heeft en een boekenkast, die ontbreekt het aan niets.", 0).copy(author = "Cicero"),
            item("quotes", "q2", "Haast je langzaam.", 1).copy(author = "Augustus"),
            item("quotes", "q3", "Ken uzelf.", 2),
            item("stages", "s1", "De lange reis", 0).copy(author = "A. Schrijver", status = Status.BUSY, page = 112),
            item("stages", "s2", "Korte verhalen", 1).copy(author = "B. Auteur", status = Status.BUSY), item("stages", "s3", "Nog te lezen", 2),
            item("links", "l1", "Hoe brood rijst", 0).copy(url = "https://www.bakken.example/brood"),
            item("links", "l2", "https://tuin.example/tips/snoeien-in-maart", 1).copy(url = "https://tuin.example/tips/snoeien-in-maart"), item("links", "l3", "Artikel nog zoeken", 2),
            item("plain", "p1", "Lamp ophangen", 0), item("plain", "p2", "Dozen uitzoeken", 0, "p"), item("plain", "p3", "Kraan vervangen", 1).copy(status = Status.DONE, doneAt = "2026-02-01T10:00:00.000Z"),
        ),
        runs = listOf(
            ListRun("r1", "check", "Week 9", startedAt = "2026-02-23T08:00:00.000Z", checks = listOf(ListCheck("h1", ""), ListCheck("h2", day.toString()))),
            ListRun(
                "r0", "check", "Week 8", "Ramen overgeslagen.", "2026-02-16T08:00:00.000Z", "2026-02-22T18:00:00.000Z",
                snapshot = listOf(
                    SnapshotGroup(null, listOf(SnapshotItem("Sleutels op het haakje", true))),
                    SnapshotGroup("Grote schoonmaak", listOf(SnapshotItem("Ramen", false))),
                ),
            ),
        ),
    )
}
