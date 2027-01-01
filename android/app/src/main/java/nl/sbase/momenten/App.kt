package nl.sbase.momenten

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import nl.sbase.momenten.backup.BackupRunner
import nl.sbase.momenten.backup.Notifications
import nl.sbase.momenten.backup.Scheduler
import nl.sbase.momenten.backup.powerSaveChanges
import nl.sbase.momenten.data.AppDatabase
import nl.sbase.momenten.data.ManualSource
import nl.sbase.momenten.data.MediaLibrary
import nl.sbase.momenten.data.SettingsStore

class App : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val database by lazy { AppDatabase.create(this) }
    val dao by lazy { database.dao() }
    val manual by lazy { database.manualDao() }
    val manualSource by lazy { ManualSource(this, library) }
    val settings by lazy { SettingsStore(this) }
    val library by lazy { MediaLibrary(this, dao) }
    val scheduler by lazy { Scheduler(this) }
    val runner by lazy { BackupRunner(this) }

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        scope.launch {
            powerSaveChanges().collect { on -> if (!on) scheduler.powerSaveEnded() }
        }
    }
}

val Context.app: App get() = applicationContext as App
