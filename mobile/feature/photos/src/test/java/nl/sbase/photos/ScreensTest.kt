package nl.sbase.photos

import nl.sbase.core.ui.SignalDark
import nl.sbase.core.ui.SbTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onRoot
import nl.sbase.photos.upload.UploadPillBody
import nl.sbase.photos.upload.UploadSummary
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonNull
import nl.sbase.core.app.Core
import nl.sbase.core.net.AppJson
import nl.sbase.photos.event.EventScreen
import nl.sbase.photos.event.ShareSheet
import nl.sbase.photos.map.MapScreen
import nl.sbase.photos.more.DevicesScreen
import nl.sbase.photos.more.SearchScreen
import nl.sbase.photos.more.TrashScreen
import nl.sbase.photos.people.PeopleScreen
import nl.sbase.photos.people.PersonScreen
import nl.sbase.photos.timeline.PhotosScreen
import nl.sbase.photos.upload.UploadBody
import nl.sbase.photos.upload.UploadItem
import nl.sbase.photos.upload.UploadState
import nl.sbase.photos.viewer.DetailsBody
import nl.sbase.photos.viewer.StoryContent
import nl.sbase.photos.viewer.ViewerContent
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.json
import nl.sbase.testkit.shot
import nl.sbase.testkit.show
import nl.sbase.testkit.testCore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "nl-rNL-w412dp-h892dp-420dpi")
class ScreensTest {
    @get:Rule val rule = createComposeRule()
    private val server = FakeServer()
    private lateinit var core: Core
    private val went = mutableListOf<String>()

    @Before fun start() {
        server.answer = { json("""{"error":"common.unavailable"}""", 503) }
        core = testCore(server)
        FakeLibrary.fill(core)
    }

    @After fun stop() = server.close()

    private fun show(content: @Composable () -> Unit) = rule.show(core, { went += it }, content)
    private fun changes() = runBlocking { core.store.pending.first().map { it.change } }
    private fun waitFor(test: () -> Boolean) = rule.waitUntil(8_000, test)
    private fun photo(index: Int = 0) = rule.onAllNodesWithContentDescription("Foto van", substring = true)[index]

    @Test fun moments() = show { PhotosScreen(null, null, false) }.also { rule.shot("moments") }
    @Test fun all() = show { PhotosScreen("all", null, false) }.also { rule.shot("all") }
    @Test fun years() = show { PhotosScreen("years", null, false) }.also { rule.shot("years") }
    @Test fun event() = show { EventScreen("e1") }.also { rule.shot("event") }
    @Test fun suggestion() = show { EventScreen("e2") }.also { rule.shot("suggestion") }
    @Test fun people() = show { PeopleScreen() }.also { rule.shot("people") }
    @Test fun person() = show { PersonScreen("h1") }.also { rule.shot("person") }
    @Test fun trash() = show { TrashScreen() }.also { rule.shot("trash") }
    @Test fun favorites() = show { FavoritesScreen() }.also { rule.shot("favorites") }
    @Test fun `without a place`() = show { WithoutPlaceScreen() }.also { rule.shot("without") }
    @Test fun place() = show { PlaceScreen("p1") }.also { rule.shot("place") }
    @Test fun ideas() = show { SearchScreen("") }.also { rule.shot("ideas") }
    @Test fun search() = show { SearchScreen("sam zeeland") }.also { rule.shot("search") }
    @Test fun devices() = show { DevicesScreen() }.also { rule.shot("devices") }
    @Test fun story() = show { StoryContent(flashbackStories(FakeLibrary.flashbacks), 0, {}, {}) }.also { rule.shot("story") }
    @Test fun viewer() = show { ViewerContent(FakeLibrary.trip, "a3", true, {}, {}) }.also { rule.shot("viewer") }
    /** Below the photo of the viewer, so dark in both themes. */
    @Test fun details() = show {
        SbTheme(SignalDark) { Column(Modifier.fillMaxSize().background(Color.Black)) { DetailsBody(FakeLibrary.trip[3], FakeLibrary.detail) {} } }
    }.also { rule.shot("details") }

    @Test fun map() {
        show { MapScreen() }
        waitFor { rule.onAllNodesWithContentDescription("Barcelona", substring = true).fetchSemanticsNodes().isNotEmpty() }
        Thread.sleep(800)
        rule.shot("map")
        rule.onAllNodesWithContentDescription("Zeeland", substring = true).onFirst().performClick()
        rule.shot("map-place")
    }

    @Test fun share() {
        runBlocking { core.store.put(PhotoDocs.share("e1"), AppJson.parseToJsonElement("""{"id":"s","eventId":"e1","token":"abcdefghijklmnopqrstuvwx","allowUpload":true,"allowDownload":false,"expiresAt":"2026-10-01T10:00:00Z"}""")) }
        show { ShareSheet(FakeLibrary.event) {} }
        sheetShot("share")
    }

    @Test fun `not shared yet`() {
        runBlocking { core.store.put(PhotoDocs.share("e1"), JsonNull) }
        show { ShareSheet(FakeLibrary.event) {} }
        sheetShot("share-new")
    }

    @Test fun upload() {
        fun item(name: String, state: UploadState, sent: Long = 0, error: String? = null) = UploadItem(name, "o", "s", name, 12_400_000, state = state, sent = sent, error = error)
        show {
            Column {
                UploadBody(
                    listOf(
                        item("IMG_1.HEIC", UploadState.Uploading, 7_000_000), item("IMG_2.HEIC", UploadState.Queued), item("IMG_3.HEIC", UploadState.Done, 12_400_000),
                        item("film.mov", UploadState.Error, error = "photos.fileNotFound"), item("IMG_4.HEIC", UploadState.Duplicate),
                    ), false, false, {}, {}, {}, {}, {}, {}, {}, {},
                )
            }
        }
        rule.shot("upload")
    }

    @Test fun `select and favourite`() {
        show { EventScreen("e1") }
        rule.onRoot().performTouchInput { swipeUp(startY = bottom * 0.9f, endY = bottom * 0.3f) }
        photo().performTouchInput { longClick() }
        photo(1).performClick()
        rule.shot("selection")
        rule.onAllNodesWithContentDescription("Favoriet", substring = true).onFirst().performClick()
        waitFor { changes().isNotEmpty() }
        assertEquals(PhotoChanges.FAVORITE, changes().single().kind)
        assertEquals(2, changes().single().arg<List<Asset>>("assets")?.size)
    }

    @Test fun `swipe answers a face`() {
        show { PeopleScreen() }
        rule.onNodeWithText("Is dit Sam?").performTouchInput { swipe(center, center + androidx.compose.ui.geometry.Offset(700f, 0f), 300) }
        waitFor { changes().isNotEmpty() }
        assertEquals(PhotoChanges.FACE_ANSWER, changes().single().kind)
    }

    @Test fun `split a moment`() {
        show { EventScreen("e1") }
        rule.onNodeWithContentDescription("Meer opties").performClick()
        rule.onNodeWithText("Moment splitsen").performClick()
        sheetShot("split")
        rule.onNodeWithText("za 15 aug 2026", substring = true).performClick()
        waitFor { went.isNotEmpty() && changes().isNotEmpty() }
        assertEquals(PhotoChanges.EVENT_SPLIT, changes().single().kind)
        val made = went.single().removePrefix("/photos/event/")
        assertEquals(15, runBlocking { core.store.peek(PhotoDocs.event(made)) }?.count)
        assertEquals(15, runBlocking { core.store.peek(PhotoDocs.assets(AssetQuery(eventId = made))) }?.total)
    }

    @Test fun `naming someone like someone else asks to merge`() {
        show { PersonScreen("h4") }
        rule.onNode(hasSetTextAction() and hasContentDescription("Naam")).performTextInput("noor")
        rule.onNodeWithText("Opslaan").performClick()
        sheetShot("merge-question")
        assertEquals(emptyList<Any>(), changes())
    }

    @Test fun month() = show { PhotosScreen("all", "2026-08", false) }.also { rule.shot("month") }

    @Test fun `event menu`() {
        show { EventScreen("e1") }
        rule.onNodeWithContentDescription("Meer opties").performClick()
        sheetShot("event-menu")
    }

    @Test fun `move and place`() {
        var moving by mutableStateOf(true)
        show { if (moving) MoveSheet(FakeLibrary.trip.take(2), rememberPhotoActions(), {}) {} else PlaceSheet({}, true) {} }
        sheetShot("move")
        moving = false
        sheetShot("place-pick")
    }

    @Test fun `who is it`() {
        show { PersonScreen("h1") }
        rule.onNodeWithText("Samenvoegen", substring = true).performClick()
        sheetShot("merge")
    }

    @Test fun `story while holding`() {
        show { StoryContent(flashbackStories(FakeLibrary.flashbacks), 0, {}, {}) }
        rule.mainClock.autoAdvance = false
        rule.onRoot().performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(800)
        rule.shot("story-hold")
        rule.onRoot().performTouchInput { up() }
    }

    @Test fun `upload pill`() = show {
        Box(Modifier.padding(24.dp)) { UploadPillBody(UploadSummary(5, 2, 3, 0, 0, 0.6f, 30_000_000, 50_000_000), true, {}) }
    }.also { rule.shot("upload-pill") }

    @Test fun `nothing there yet`() {
        runBlocking {
            core.store.put(PhotoDocs.people, emptyList())
            core.store.put(PhotoDocs.places, emptyList())
        }
        var people by mutableStateOf(true)
        show { if (people) PeopleScreen() else MapScreen() }
        rule.shot("people-empty")
        people = false
        rule.waitForIdle()
        Thread.sleep(800)
        rule.shot("map-empty")
    }

    @Test fun `not loaded`() = show { EventScreen("unknown") }.also { rule.shot("event-failed") }

    /** A yes slides onto the known face while the next one comes up. */
    @Test fun `answer in motion`() {
        show { PeopleScreen() }
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Ja").performClick()
        for (ms in listOf(96, 112, 160)) {
            rule.mainClock.advanceTimeBy(ms.toLong())
            rule.shot("review-$ms")
        }
        rule.mainClock.advanceTimeBy(1_000)
        rule.mainClock.autoAdvance = true
        waitFor { changes().isNotEmpty() }
    }

    @Test @Config(qualifiers = "nl-rNL-w360dp-h780dp-420dpi", fontScale = 1.3f)
    fun narrow() {
        var page by mutableIntStateOf(0)
        show {
            when (page) {
                0 -> PhotosScreen(null, null, false)
                1 -> EventScreen("e1")
                2 -> PeopleScreen()
                3 -> PersonScreen("h1")
                else -> TrashScreen()
            }
        }
        for (name in listOf("moments", "event", "people", "person", "trash")) {
            if (name == "trash") waitFor { rule.onAllNodesWithText("Wis").fetchSemanticsNodes().isNotEmpty() }
            rule.shot("narrow-$name")
            page++
        }
    }

    /** Sheets and dialogs have a window of their own. */
    private fun sheetShot(name: String) {
        rule.waitForIdle()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage(nl.sbase.testkit.shotPath(name))
    }
}
