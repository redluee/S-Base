package nl.sbase.resume

/** Made-up data. */
object Samples {
    private const val TEXT = "Verantwoordelijk voor het ontwerp en de bouw van een platform waarmee scholen hun lessen plannen. " +
        "Samen met twee collega's het oude systeem stap voor stap vervangen, zonder dat gebruikers er last van hadden.\n" +
        "Ook het aanspreekpunt voor nieuwe collega's."

    val experiences = listOf(
        LibraryItem(11, jobTitle = "Softwareontwikkelaar", company = "Voorbeeld BV", place = "Utrecht", startMonth = 2, startYear = 2024, isCurrent = true, description = TEXT),
        LibraryItem(12, jobTitle = "Medewerker klantenservice", company = "Winkel & Co", place = "Zwolle", startMonth = 9, startYear = 2021, endMonth = 1, endYear = 2024, description = "Vragen van klanten beantwoorden via telefoon en chat, en bestellingen nakijken."),
        LibraryItem(13, jobTitle = "Bijbaan horeca", company = "Café De Proef", startMonth = 6, startYear = 2019, endMonth = 8, endYear = 2021),
    )
    val educations = listOf(
        LibraryItem(21, degree = "HBO Informatica", institution = "Hogeschool Voorbeeld", place = "Zwolle", startMonth = 9, startYear = 2022, isCurrent = true, description = "Richting software, met een minor over ontwerp."),
        LibraryItem(22, degree = "Havo, natuur en techniek", institution = "Het Testcollege", place = "Zwolle", startMonth = 8, startYear = 2015, endMonth = 6, endYear = 2020),
    )
    val profile = Profile(
        fullName = "Robin Voorbeeld", headline = "Ontwikkelaar met oog voor wat mensen nodig hebben", residence = "Zwolle",
        phone = "06 12345678", email = "robin@example.com", birthDate = "1 januari 2000", drivingLicense = "B",
        links = listOf(ResumeLink("Portfolio", "example.com/robin"), ResumeLink("Code", "https://example.com/(code)")),
        sections = listOf(
            ResumeSection("a", "Vaardigheden", listOf("Kotlin en TypeScript", "SQL", "Ontwerpen in Figma", "Testen")),
            ResumeSection("b", "Talen", listOf("Nederlands", "Engels", "Duits")),
            ResumeSection("c", "Hobby's", listOf("Hardlopen", "Koken", "Bordspellen")),
        ),
    )
    val resume = Resume(1, "CV algemeen", updatedAt = "2026-05-02T10:00:00.000Z")
    val full = ResumeFull(
        resume,
        experiences.map { Selected(Kind.Experience, it.id) } + educations.map { Selected(Kind.Education, it.id) },
    )
    val content get() = cvContent(full, profile, experiences, educations)
}
