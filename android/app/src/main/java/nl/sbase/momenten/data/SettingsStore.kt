package nl.sbase.momenten.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import nl.sbase.momenten.net.Connection

data class Settings(
    val origin: String? = null,
    val username: String = "",
    val wifiOnly: Boolean = true,
    val videosOnMobile: Boolean = false,
    val chargingOnly: Boolean = false,
    val pauseOnPowerSave: Boolean = false,
    val includeVideos: Boolean = true,
    val onboarded: Boolean = false,
    val needsPairing: Boolean = false,
    val lastBackupAt: Long = 0,
    /** Name of the [nl.sbase.momenten.upload.StopReason] that ended the last run, empty when it went well. */
    val lastProblem: String = "",
) {
    val paired: Boolean get() = origin != null
}

private val Context.dataStore by preferencesDataStore("settings")

class SettingsStore(private val context: Context, private val box: SecretBox = SecretBox()) {
    @Serializable
    private data class Secrets(val token: String, val accessId: String = "", val accessSecret: String = "")

    val settings: Flow<Settings> = context.dataStore.data.map(::read)

    suspend fun current(): Settings = settings.first()

    private fun read(p: Preferences) = Settings(
        origin = p[ORIGIN],
        username = p[USERNAME].orEmpty(),
        wifiOnly = p[WIFI_ONLY] ?: true,
        videosOnMobile = p[VIDEOS_MOBILE] ?: false,
        chargingOnly = p[CHARGING_ONLY] ?: false,
        pauseOnPowerSave = p[PAUSE_ON_POWER_SAVE] ?: false,
        includeVideos = p[INCLUDE_VIDEOS] ?: true,
        onboarded = p[ONBOARDED] ?: false,
        needsPairing = p[NEEDS_PAIRING] ?: false,
        lastBackupAt = p[LAST_BACKUP] ?: 0,
        lastProblem = p[LAST_PROBLEM].orEmpty(),
    )

    suspend fun connection(): Connection? {
        val p = context.dataStore.data.first()
        val origin = p[ORIGIN] ?: return null
        val plain = p[SECRETS]?.let(box::open) ?: return null
        val secrets = runCatching { Json.decodeFromString<Secrets>(plain) }.getOrNull() ?: return null
        return Connection(origin, secrets.token, secrets.accessId, secrets.accessSecret)
    }

    suspend fun savePairing(connection: Connection, username: String) = edit {
        it[ORIGIN] = connection.origin
        it[USERNAME] = username
        it[SECRETS] = box.seal(
            Json.encodeToString(Secrets(connection.token.orEmpty(), connection.accessId, connection.accessSecret)),
        )
        it[NEEDS_PAIRING] = false
        it[LAST_PROBLEM] = ""
    }

    suspend fun unpair() = edit {
        it.remove(ORIGIN)
        it.remove(SECRETS)
        it.remove(USERNAME)
        it[NEEDS_PAIRING] = false
        it[LAST_PROBLEM] = ""
    }

    suspend fun setWifiOnly(value: Boolean) = edit { it[WIFI_ONLY] = value }
    suspend fun setVideosOnMobile(value: Boolean) = edit { it[VIDEOS_MOBILE] = value }
    suspend fun setChargingOnly(value: Boolean) = edit { it[CHARGING_ONLY] = value }
    suspend fun setPauseOnPowerSave(value: Boolean) = edit { it[PAUSE_ON_POWER_SAVE] = value }
    suspend fun setIncludeVideos(value: Boolean) = edit { it[INCLUDE_VIDEOS] = value }
    suspend fun setOnboarded() = edit { it[ONBOARDED] = true }
    suspend fun setNeedsPairing() = edit { it[NEEDS_PAIRING] = true }
    suspend fun setLastRun(problem: String, finishedAt: Long?) = edit {
        it[LAST_PROBLEM] = problem
        if (finishedAt != null) it[LAST_BACKUP] = finishedAt
    }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
    }

    private companion object {
        val ORIGIN = stringPreferencesKey("origin")
        val USERNAME = stringPreferencesKey("username")
        val SECRETS = stringPreferencesKey("secrets")
        val WIFI_ONLY = booleanPreferencesKey("wifiOnly")
        val VIDEOS_MOBILE = booleanPreferencesKey("videosOnMobile")
        val CHARGING_ONLY = booleanPreferencesKey("chargingOnly")
        val PAUSE_ON_POWER_SAVE = booleanPreferencesKey("pauseOnPowerSave")
        val INCLUDE_VIDEOS = booleanPreferencesKey("includeVideos")
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val NEEDS_PAIRING = booleanPreferencesKey("needsPairing")
        val LAST_BACKUP = longPreferencesKey("lastBackupAt")
        val LAST_PROBLEM = stringPreferencesKey("lastProblem")
    }
}
