package nl.sbase.momenten.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import nl.sbase.momenten.R
import nl.sbase.momenten.app
import nl.sbase.momenten.backup.isPowerSave
import nl.sbase.momenten.backup.isUnmetered
import nl.sbase.momenten.backup.powerSaveChanges
import nl.sbase.momenten.core.ManualSummary
import nl.sbase.momenten.data.ManualEntity
import nl.sbase.momenten.data.ManualState
import nl.sbase.momenten.data.Snapshot
import nl.sbase.momenten.core.AddressRules
import nl.sbase.momenten.core.FolderRules
import nl.sbase.momenten.core.PairingLink
import nl.sbase.momenten.data.granted
import nl.sbase.momenten.data.mediaAccess
import nl.sbase.momenten.data.mediaUri
import nl.sbase.momenten.net.ApiException
import nl.sbase.momenten.net.Connection
import nl.sbase.momenten.net.PhotosApi
import java.io.IOException

data class PairForm(
    val address: String = "",
    val code: String = "",
    val accessId: String = "",
    val accessSecret: String = "",
    val busy: Boolean = false,
    val error: PairError? = null,
    /** Set when a link or QR code filled the form in. */
    val fromLink: Boolean = false,
)

enum class PairError { ADDRESS, INSECURE, CODE, TOO_MANY, ACCESS, UNREACHABLE, SERVER, SCAN }

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.app
    private val snapshot = MutableStateFlow(Snapshot())

    /** Ask whether hand-picked files may use mobile data. */
    val askMobile = MutableStateFlow(false)

    /** A share was accepted: show the home screen. */
    val shareArrived = MutableStateFlow(false)

    val media = combine(snapshot, app.dao.safeIds()) { found, safe ->
        val known = safe.toHashSet()
        found.items.map {
            val item = it.entity
            PickerItem(
                id = item.mediaId,
                uri = mediaUri(item).toString(),
                video = item.video,
                folderId = item.bucketId,
                folder = it.folder,
                takenAt = item.takenAt,
                safe = item.mediaId in known,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val device = MutableStateFlow(Device())

    val form = MutableStateFlow(PairForm())

    /** Set when a pairing link arrived and the pairing screen should open. */
    val linkArrived = MutableStateFlow(false)

    private val counts = app.settings.settings.map { it.includeVideos }.distinctUntilChanged()
        .flatMapLatest { app.dao.counts(it) }

    private val folders = combine(snapshot, app.dao.folders()) { found, saved ->
        val byId = saved.associateBy { it.bucketId }
        found.buckets.map {
            val entity = byId[it.id]
            FolderUi(
                id = it.id,
                name = it.name,
                count = it.count,
                bytes = it.bytes,
                cover = it.coverUri,
                camera = FolderRules.isCamera(it.relativePath),
                enabled = entity?.enabled == true,
                sinceSeconds = entity?.sinceSeconds ?: 0,
                isNew = entity?.isNew == true,
            )
        }
    }

    private val files = combine(app.dao.latestSafe(), app.dao.latestFailed()) { safe, failed ->
        safe.map { Thumb(mediaUri(it).toString(), it.name) } to failed.map { Failure(it.name, it.error.orEmpty()) }
    }

    private val base = combine(app.settings.settings, counts, folders, files) { settings, counts, folders, files ->
        UiState(settings = settings, counts = counts, folders = folders, latest = files.first, failures = files.second)
    }

    private val manual = app.manual.watch().map(ManualSummary::of)

    val state = combine(base, manual, app.runner.progress, device) { base, manual, progress, device ->
        base.copy(manual = manual, progress = progress, device = device)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState(loading = true))

    private val connectivity = application.getSystemService(ConnectivityManager::class.java)
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) = readDevice()
        override fun onLost(network: Network) = readDevice()
    }

    init {
        connectivity.registerDefaultNetworkCallback(networkCallback)
        viewModelScope.launch { app.powerSaveChanges().collect { readDevice() } }
    }

    override fun onCleared() {
        connectivity.unregisterNetworkCallback(networkCallback)
    }

    private fun readDevice() {
        val context: Context = app
        val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        device.value = Device(
            access = context.mediaAccess(),
            location = context.granted(Manifest.permission.ACCESS_MEDIA_LOCATION),
            notifications = Build.VERSION.SDK_INT < 33 || context.granted(Manifest.permission.POST_NOTIFICATIONS),
            batteryExempt = context.getSystemService(PowerManager::class.java)
                .isIgnoringBatteryOptimizations(context.packageName),
            online = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
            unmetered = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true,
            charging = context.getSystemService(BatteryManager::class.java).isCharging,
            powerSave = context.isPowerSave(),
        )
    }

    /** Re-reads permissions and folders, for example after returning from system settings. */
    fun refresh() {
        readDevice()
        viewModelScope.launch {
            snapshot.value = app.library.sync()
            app.scheduler.manualNow()
            if (app.settings.current().onboarded) app.scheduler.backupSoon()
        }
    }

    private fun schedule(block: suspend () -> Unit) {
        viewModelScope.launch {
            block()
            app.scheduler.apply()
        }
    }

    fun setWifiOnly(value: Boolean) = schedule { app.settings.setWifiOnly(value) }
    fun setVideosOnMobile(value: Boolean) = schedule { app.settings.setVideosOnMobile(value) }
    fun setChargingOnly(value: Boolean) = schedule { app.settings.setChargingOnly(value) }
    fun setPauseOnPowerSave(value: Boolean) = schedule { app.settings.setPauseOnPowerSave(value) }
    fun setIncludeVideos(value: Boolean) = schedule { app.settings.setIncludeVideos(value) }

    fun setFolder(id: Long, enabled: Boolean, onlyNew: Boolean = false) {
        viewModelScope.launch {
            val folder = app.dao.folderList().firstOrNull { it.bucketId == id } ?: return@launch
            val since = if (enabled && onlyNew) System.currentTimeMillis() / 1000 else 0
            app.dao.putFolders(listOf(folder.copy(enabled = enabled, sinceSeconds = since, isNew = false)))
            if (app.settings.current().onboarded) app.scheduler.backupSoon()
        }
    }

    fun foldersSeen() {
        viewModelScope.launch { app.dao.markFoldersSeen() }
    }

    fun backupNow() {
        viewModelScope.launch { app.scheduler.backupNow() }
    }

    fun stopBackup() {
        viewModelScope.launch { app.scheduler.stopRun() }
    }

    fun retryFailed() {
        viewModelScope.launch {
            app.dao.retryFailed()
            app.scheduler.backupNow()
        }
    }

    fun finishOnboarding() {
        viewModelScope.launch {
            app.settings.setOnboarded()
            app.scheduler.apply()
            app.scheduler.backupNow()
        }
    }

    fun unpair() = schedule {
        clearManual()
        app.settings.unpair()
    }

    private suspend fun clearManual() {
        app.scheduler.cancelManual()
        app.manual.delete(app.manual.all().map { it.key })
        app.manualSource.discardAll()
    }

    /** Queues media picked in the app. */
    fun upload(ids: Set<Long>) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val items = snapshot.value.items.filter { it.entity.mediaId in ids }.map {
                val item = it.entity
                ManualEntity(
                    key = "media:${item.mediaId}",
                    mediaId = item.mediaId,
                    path = null,
                    name = item.name,
                    mime = item.mime,
                    video = item.video,
                    generic = item.generic,
                    dateModified = item.dateModified,
                    folder = it.folder,
                    addedAt = now,
                )
            }
            queue(items)
        }
    }

    /** Files sent to the app with "Delen". */
    fun share(uris: List<Uri>) {
        viewModelScope.launch {
            if (!app.settings.current().paired) {
                toast(app.getString(R.string.share_not_paired))
                return@launch
            }
            val imported = app.manualSource.import(uris, System.currentTimeMillis())
            val items = imported.filterNotNull()
            val rejected = imported.size - items.size
            if (rejected > 0) toast(app.resources.getQuantityString(R.plurals.share_rejected, rejected, rejected))
            if (items.isNotEmpty()) {
                queue(items)
                shareArrived.value = true
            }
        }
    }

    private suspend fun queue(items: List<ManualEntity>) {
        if (items.isEmpty()) return
        // A new selection starts a new count, unless an earlier one is still busy.
        val old = app.manual.all()
        if (old.none { it.state == ManualState.PENDING }) discard(old)
        app.manual.add(items)
        if (app.isUnmetered()) app.scheduler.manualNow() else askMobile.value = true
    }

    fun answerMobile(useMobile: Boolean) {
        askMobile.value = false
        viewModelScope.launch {
            if (useMobile) app.manual.allowMobile()
            app.scheduler.manualNow()
        }
    }

    /** Cancels what is waiting, or clears the finished result. */
    fun clearUpload() {
        viewModelScope.launch {
            app.scheduler.cancelManual()
            discard(app.manual.all())
        }
    }

    private suspend fun discard(items: List<ManualEntity>) {
        items.forEach(app.manualSource::discard)
        items.map { it.key }.chunked(500).forEach { app.manual.delete(it) }
    }

    fun retryUpload() {
        viewModelScope.launch {
            app.manual.retry()
            app.scheduler.manualNow()
        }
    }

    private fun toast(text: String) = Toast.makeText(app, text, Toast.LENGTH_LONG).show()

    fun edit(change: (PairForm) -> PairForm) {
        form.value = change(form.value).copy(error = null)
    }

    fun offer(link: PairingLink) {
        form.value = form.value.copy(address = link.url, code = link.code, error = null, fromLink = true)
        linkArrived.value = true
    }

    fun scanned(text: String?) {
        val link = text?.let(PairingLink::parse)
        if (link == null) form.value = form.value.copy(error = PairError.SCAN) else offer(link)
    }

    fun pair(onDone: () -> Unit) {
        val input = form.value
        if (input.busy) return
        val origin = when (val address = AddressRules.normalize(input.address)) {
            is AddressRules.Result.Ok -> address.origin
            AddressRules.Result.Insecure -> return fail(PairError.INSECURE)
            AddressRules.Result.Invalid -> return fail(PairError.ADDRESS)
        }
        form.value = input.copy(busy = true, error = null)
        viewModelScope.launch {
            val connection = Connection(origin, null, input.accessId.trim(), input.accessSecret.trim())
            try {
                val claim = PhotosApi(connection).claim(input.code.trim(), "${Build.MANUFACTURER} ${Build.MODEL}")
                clearManual()
                app.dao.resetForNewServer()
                app.settings.savePairing(connection.copy(token = claim.token), claim.username)
                form.value = PairForm()
                if (app.settings.current().onboarded) app.scheduler.apply()
                onDone()
            } catch (e: ApiException.AccessLogin) {
                fail(PairError.ACCESS)
            } catch (e: ApiException.Insecure) {
                fail(PairError.INSECURE)
            } catch (e: ApiException.Unauthorized) {
                fail(PairError.CODE)
            } catch (e: ApiException.Http) {
                fail(
                    when (e.code) {
                        429 -> PairError.TOO_MANY
                        400, 404, 409, 410, 422 -> PairError.CODE
                        else -> PairError.SERVER
                    },
                )
            } catch (e: IOException) {
                fail(PairError.UNREACHABLE)
            }
        }
    }

    private fun fail(error: PairError) {
        form.value = form.value.copy(busy = false, error = error)
    }
}
