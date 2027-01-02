package nl.sbase.photos

import nl.sbase.core.text.t

const val PHOTO_STORY_MS = 5_000L

data class Story(val id: String, val title: String, val subtitle: String, val assets: List<Asset>, val eventId: String? = null)

/** Ported from `stories/story-machine.ts`. */
data class StoryState(
    val story: Int = 0,
    val item: Int = 0,
    val elapsed: Long = 0,
    val holding: Boolean = false,
    val paused: Boolean = false,
    val loading: Boolean = true,
    val done: Boolean = false,
) {
    val isRunning get() = !holding && !paused && !loading && !done

    private fun goTo(story: Int, item: Int) = copy(story = story, item = item, elapsed = 0, loading = true)

    fun tick(stories: List<Story>, ms: Long): StoryState {
        if (!isRunning) return this
        val passed = elapsed + ms
        return if (passed >= storyDuration(stories.getOrNull(story)?.assets?.getOrNull(item))) next(stories) else copy(elapsed = passed)
    }

    fun next(stories: List<Story>): StoryState = when {
        item + 1 < stories[story].assets.size -> goTo(story, item + 1)
        else -> nextStory(stories)
    }

    fun previous(): StoryState = when {
        item > 0 -> goTo(story, item - 1)
        story > 0 -> goTo(story - 1, 0)
        else -> copy(elapsed = 0)
    }

    fun nextStory(stories: List<Story>): StoryState = if (story + 1 < stories.size) goTo(story + 1, 0) else copy(done = true)

    fun previousStory(): StoryState = when {
        story > 0 -> goTo(story - 1, 0)
        item > 0 -> goTo(0, 0)
        else -> copy(elapsed = 0)
    }
}

fun storyDuration(asset: Asset?): Long =
    if (asset?.isVideo == true && asset.durationMs != null) maxOf(1_000, asset.durationMs) else PHOTO_STORY_MS

/** A day with photos of a moment links to that moment as well. */
fun flashbackStories(flashbacks: List<Flashback>): List<Story> = flashbacks.filter { it.assets.isNotEmpty() }.map { flashback ->
    val about = flashback.title ?: flashback.assets.first().place?.name
    val eventId = flashback.eventId ?: flashback.assets.firstNotNullOfOrNull { it.eventId }
    Story(flashback.id, PhotoText.yearsAgo(flashback.yearsAgo), listOfNotNull(PhotoText.shortDay(flashback.date), about).joinToString(", "), flashback.assets, eventId)
}

fun eventStory(event: Event, assets: List<Asset>) =
    Story(event.id, PhotoText.title(event), PhotoText.range(event.startAt, event.endAt), assets.filter { it.isReady })

fun storyPosition(state: StoryState, stories: List<Story>) =
    t("photos.position", "index" to state.item + 1, "total" to (stories.getOrNull(state.story)?.assets?.size ?: 0))
