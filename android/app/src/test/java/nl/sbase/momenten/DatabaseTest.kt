package nl.sbase.momenten

import androidx.room.Room
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import nl.sbase.momenten.data.AppDatabase
import nl.sbase.momenten.data.FolderEntity
import nl.sbase.momenten.data.ManualEntity
import nl.sbase.momenten.data.UploadState
import nl.sbase.momenten.ui.Device
import nl.sbase.momenten.ui.Headline
import nl.sbase.momenten.ui.UiState
import nl.sbase.momenten.ui.headline
import nl.sbase.momenten.data.Counts
import nl.sbase.momenten.data.MediaAccess
import nl.sbase.momenten.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DatabaseTest {
    @Test
    fun `queue follows the folder settings and picked uploads mark files as safe`() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val dao = database.dao()
        dao.putFolders(
            listOf(
                FolderEntity(1, "Camera", "DCIM/Camera/", true, 0, false),
                FolderEntity(2, "Download", "Download/", false, 0, false),
                FolderEntity(3, "Signal", "Pictures/Signal/", true, 1_700_000_003, false),
            ),
        )
        dao.put(
            listOf(
                item(1, "a"),
                item(2, "b", video = true),
                item(3, "c").copy(bucketId = 2),
                item(2000, "d").copy(bucketId = 3, dateAdded = 1_700_000_002),
                item(4, "e").copy(bucketId = 3),
            ),
        )
        assertEquals(listOf(4L, 2L, 1L), dao.queue(true, 10).map { it.mediaId })
        assertEquals(listOf(4L, 1L), dao.queue(false, 10).map { it.mediaId })
        assertEquals(Counts(safe = 0, pending = 3, pendingVideos = 1, failed = 0), dao.counts(true).first())

        database.manualDao().markSafe(3, "hash", 1, 5)
        assertEquals(listOf(3L), dao.safeIds().first())

        database.manualDao().add(listOf(ManualEntity("media:1", 1, null, "a.jpg", null, false)))
        database.manualDao().add(listOf(ManualEntity("media:1", 1, null, "a.jpg", null, false)))
        assertEquals(1, database.manualDao().pending().size)

        dao.save(dao.all().first { it.mediaId == 1L }.copy(state = UploadState.FAILED, attempts = 3))
        dao.requeueFailed(3)
        assertEquals(listOf(4L, 2L), dao.queue(true, 10).map { it.mediaId })
        database.close()
    }

    @Test
    fun `the home screen says why nothing happens`() {
        val base = UiState(
            settings = Settings(origin = "https://sbase.example.com"),
            counts = Counts(1, 2, 0, 0),
            device = Device(access = MediaAccess.FULL),
        )
        assertEquals(Headline.PENDING, headline(base))
        assertEquals(Headline.WAITING_WIFI, headline(base.copy(device = base.device.copy(unmetered = false))))
        assertEquals(Headline.WAITING_CHARGER, headline(base.copy(settings = base.settings.copy(chargingOnly = true))))
        val saving = base.copy(device = base.device.copy(powerSave = true))
        assertEquals(Headline.PENDING, headline(saving))
        assertEquals(
            Headline.WAITING_POWER_SAVE,
            headline(saving.copy(settings = base.settings.copy(pauseOnPowerSave = true))),
        )
        assertEquals(Headline.PENDING, headline(base.copy(settings = base.settings.copy(pauseOnPowerSave = true))))
        assertEquals(Headline.REPAIR, headline(base.copy(settings = base.settings.copy(needsPairing = true))))
        assertEquals(Headline.STORAGE_FULL, headline(base.copy(settings = base.settings.copy(lastProblem = "STORAGE_FULL"))))
        assertEquals(Headline.SAFE, headline(base.copy(counts = Counts(1, 0, 0, 0))))
    }
}
