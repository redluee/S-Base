package nl.sbase.minor

import kotlinx.serialization.json.JsonObject
import nl.sbase.core.net.body

/** A year of sprints, half way, with the words a student would use. */
internal object Sample {
    const val TODAY = "2026-10-22"
    val vacations = listOf(Vacation(1, "Herfstvakantie", "2026-10-19", "2026-10-25"), Vacation(2, "Kerstvakantie", "2026-12-21", "2027-01-03"))
    val types = DEFAULT_STORY_TYPES + StoryType(4, "TS", "Technical Story", "Infrastructuur en onderhoud", "#38bdf8", false, listOf(DefaultCriterion("Draait op staging"), DefaultCriterion("Met rollback", 1)))

    private fun criteria(start: Long, type: String, vararg texts: Pair<String, Boolean>) = texts.mapIndexed { index, (text, done) ->
        Criterion(start + index, type, index + 1, if (text.startsWith("↳")) 1 else 0, text.removePrefix("↳"), done)
    }

    val chat = Story(
        11, 2, "US", "US 1.0", "Chatbot die vragen over het rooster beantwoordt", "student", "in gewone taal kunnen vragen waar ik moet zijn",
        "ik niet door drie systemen hoef te klikken", listOf(1, 2), StoryStatus.Done, 1,
        body(
            "enabled" to true, "layout" to "auto", "listStyle" to "steps",
            "bullets" to listOf("Vraag komt binnen via de chat", "Rooster wordt live opgehaald", "Antwoord met bron en lokaal"),
            "websites" to listOf(mapOf("title" to "Demo op staging", "url" to "https://demo.example.com/chat")), "notes" to "Begin met de vraag over maandag.",
        ),
        criteria(100, ACCEPTANCE, "Antwoord binnen twee seconden" to true, "Verwijst altijd naar de bron" to true, "↳Ook bij een wijziging" to true) +
            criteria(110, QUALITY, "Definition of Done gehaald" to true, "Getest volgens acceptatiecriteria" to true),
        listOf(Evidence(1, "github", "Repository chatbot", "https://github.com/example/chatbot"), Evidence(2, "app", "Live demo", "https://demo.example.com/chat")),
    )
    val ethics = Story(
        12, 2, "RS", "RS 2.0", "Onderzoek naar vooringenomenheid in het model", "onderzoeker", "weten waar het model fout gaat", "we eerlijk blijven", listOf(3),
        StoryStatus.InProgress, 2, null,
        criteria(120, ACCEPTANCE, "Vijftig vragen per groep" to true, "Verschillen beschreven" to false) + criteria(130, QUALITY, "Conclusies onderbouwd met bronnen" to false),
        listOf(Evidence(3, "document", "Onderzoeksopzet.pdf", "/api/uploads/minor_a.pdf")),
    )
    val learn = Story(
        13, 2, "LS", "LS 3.0", "Promptontwerp leren en delen met de groep", learningOutcomes = listOf(4, 5), orderIndex = 3,
        criteria = criteria(140, ACCEPTANCE, "Workshop gevolgd" to false),
    )
    val concept = Story(20, null, "US", "US 4.0", "Melding als een les uitvalt", "student", "een bericht krijgen", "ik langer kan slapen", listOf(2), presentationData = JsonObject(emptyMap()))

    private fun head(id: Long, number: String, start: String, end: String, show: String, status: SprintStatus, extended: Int = 0, reason: String? = null) =
        Sprint(id, number, "Sprint $number", start, end, 14, show, extended, reason, status)

    val first = head(1, "1", "2026-09-07", "2026-09-20", "2026-09-16", SprintStatus.Completed)
    val second = head(2, "2", "2026-10-12", "2026-11-01", "2026-10-28", SprintStatus.Active, 7, "Herfstvakantie")
    val third = head(3, "3", "2026-11-02", "2026-11-15", "2026-11-11", SprintStatus.Planned)
    val sprints = listOf(first, second, third)

    private fun self(vararg levels: String) = levels.mapIndexed { index, level -> SelfEvaluation(index + 1L, index + 1, level, if (level == "-") "" else "Zie de chatbot en het onderzoek.") }
    private fun teacher(vararg levels: String) = levels.mapIndexed { index, level -> TeacherAssessment(index + 1L, index + 1, level, "", "2026-09-16") }

    val details = mapOf(
        1L to emptySprint(first).copy(
            stories = listOf(chat.copy(id = 1, sprintId = 1, title = "Eerste gesprekken met studenten", presentationData = null)),
            selfEvaluations = self("V", "V", "-", "V", "V"), teacherAssessments = teacher("V", "O", "-", "V", "-"),
            feedback = listOf(Feedback(1, "2026-09-16", "Docent", "Sterke start, scherp je vraag aan", "Hoofdvraag herschreven", 0)),
            reflection = Reflection(1, "2026-09-18", "Interviewen is een vak", "Elke dag kort terugkijken", "Eerder om hulp vragen"),
        ),
        2L to emptySprint(second).copy(
            stories = listOf(chat, ethics, learn),
            selfEvaluations = self("V", "V", "-", "-", "-"), teacherAssessments = teacher("-", "-", "-", "-", "-"),
            feedback = listOf(
                Feedback(2, "2026-10-21", "Medestudent uit groep B", "De chatbot is snel, maar zegt niet wanneer hij iets niet weet.", "Een eerlijk \"dat weet ik niet\" toevoegen", 0),
                Feedback(3, "2026-10-21", "Opdrachtgever", "Graag ook in het Engels.", "Opnemen in sprint 3", 0),
            ),
            reflection = Reflection(2, "2026-10-21", "Bronnen tonen wekt vertrouwen.", "", ""),
        ),
        3L to emptySprint(third),
    )
    val stories = listOf(concept) + details.values.flatMap { it.stories }
    val peerHelp = listOf(
        PeerHelp(2, 2, "2026-10-20", "Klasgenoot A", "Samen de API-koppeling doorgelopen en de foutafhandeling verbeterd.", "https://github.com/example/koppeling"),
        PeerHelp(1, 1, "2026-09-10", "Klasgenoot B", "Uitleg gegeven over embeddings."),
    )
    val settings = Settings("https://portfolio.example.com", "Voorbeeld")
}
