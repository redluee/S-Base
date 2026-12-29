package nl.sbase.momenten.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import nl.sbase.momenten.upload.ManualStore
import nl.sbase.momenten.upload.UploadStore

enum class UploadState { PENDING, DONE, DUPLICATE, DELETED_ON_SERVER, FAILED }

/** One photo or video on the phone and what happened to it. The primary key is the MediaStore id. */
@Entity(tableName = "upload")
data class UploadEntity(
    @PrimaryKey val mediaId: Long,
    val video: Boolean,
    val bucketId: Long,
    val name: String,
    val size: Long,
    val dateModified: Long,
    val generation: Long,
    val dateAdded: Long,
    val takenAt: Long,
    val mime: String? = null,
    /** True when MediaStore did not recognise it as an image or video and it was found by its extension. */
    val generic: Boolean = false,
    val sha256: String? = null,
    val hashedSize: Long = 0,
    val state: UploadState = UploadState.PENDING,
    val error: String? = null,
    val attempts: Int = 0,
    val doneAt: Long = 0,
)

@Entity(tableName = "folder")
data class FolderEntity(
    @PrimaryKey val bucketId: Long,
    val name: String,
    val relativePath: String,
    val enabled: Boolean,
    /** 0 means everything; otherwise only files added to the phone from this moment on. */
    val sinceSeconds: Long,
    val isNew: Boolean,
)

/** MANUAL: a file the owner picked or shared into the app, uploaded once regardless of the folder settings. */
enum class ManualState { PENDING, SENT, EXISTED, FAILED }

@Entity(tableName = "manual")
data class ManualEntity(
    /** "media:<id>" for something in MediaStore, "file:<uuid>" for a copy of a shared file. */
    @PrimaryKey val key: String,
    val mediaId: Long?,
    val path: String?,
    val name: String,
    val mime: String?,
    val video: Boolean,
    val generic: Boolean = false,
    val dateModified: Long = 0,
    val folder: String? = null,
    val sha256: String? = null,
    val hashedSize: Long = 0,
    val state: ManualState = ManualState.PENDING,
    val error: String? = null,
    /** The owner agreed to send this one over mobile data. */
    val mobileOk: Boolean = false,
    val addedAt: Long = 0,
)

@Dao
interface ManualDao : ManualStore {
    @Query("SELECT * FROM manual WHERE state = 'PENDING' ORDER BY addedAt, `key`")
    override suspend fun pending(): List<ManualEntity>

    @Update
    override suspend fun save(item: ManualEntity)

    @Query(
        "UPDATE upload SET state = 'DONE', sha256 = :sha256, hashedSize = :size, error = NULL, attempts = 0, " +
            "doneAt = :at WHERE mediaId = :mediaId",
    )
    override suspend fun markSafe(mediaId: Long, sha256: String, size: Long, at: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(items: List<ManualEntity>)

    @Query("SELECT * FROM manual")
    suspend fun all(): List<ManualEntity>

    @Query("SELECT * FROM manual ORDER BY addedAt, `key`")
    fun watch(): Flow<List<ManualEntity>>

    @Query("UPDATE manual SET mobileOk = 1 WHERE state = 'PENDING'")
    suspend fun allowMobile()

    @Query("UPDATE manual SET state = 'PENDING', error = NULL WHERE state = 'FAILED'")
    suspend fun retry()

    @Query("DELETE FROM manual WHERE `key` IN (:keys)")
    suspend fun delete(keys: List<String>)
}

data class Counts(val safe: Int, val pending: Int, val pendingVideos: Int, val failed: Int)

private const val WANTED = "FROM upload u JOIN folder f ON u.bucketId = f.bucketId " +
    "WHERE f.enabled = 1 AND u.dateAdded >= f.sinceSeconds AND (:includeVideos = 1 OR u.video = 0)"

@Dao
interface UploadDao : UploadStore {
    @Query("SELECT u.* $WANTED AND u.state = 'PENDING' ORDER BY u.takenAt DESC, u.mediaId DESC LIMIT :limit")
    override suspend fun queue(includeVideos: Boolean, limit: Int): List<UploadEntity>

    @Query("SELECT COUNT(*) $WANTED AND u.state = 'PENDING'")
    suspend fun pendingCount(includeVideos: Boolean): Int

    @Update
    override suspend fun save(item: UploadEntity)

    @Query("DELETE FROM upload WHERE mediaId = :mediaId")
    override suspend fun remove(mediaId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(items: List<UploadEntity>)

    @Query("SELECT * FROM upload")
    suspend fun all(): List<UploadEntity>

    @Query("DELETE FROM upload WHERE mediaId IN (:ids)")
    suspend fun removeAll(ids: List<Long>)

    @Query("UPDATE upload SET state = 'PENDING' WHERE state = 'FAILED' AND attempts < :maxAttempts")
    suspend fun requeueFailed(maxAttempts: Int)

    @Query("UPDATE upload SET state = 'PENDING', attempts = 0, error = NULL WHERE state = 'FAILED'")
    suspend fun retryFailed()

    /** After pairing again the server may be another one: ask it about everything, but keep the hashes. */
    @Query("UPDATE upload SET state = 'PENDING', attempts = 0, error = NULL, doneAt = 0")
    suspend fun resetForNewServer()

    @Query(
        "SELECT " +
            "(SELECT COUNT(*) FROM upload WHERE state IN ('DONE','DUPLICATE')) AS safe, " +
            "(SELECT COUNT(*) $WANTED AND u.state = 'PENDING') AS pending, " +
            "(SELECT COUNT(*) $WANTED AND u.state = 'PENDING' AND u.video = 1) AS pendingVideos, " +
            "(SELECT COUNT(*) $WANTED AND u.state = 'FAILED') AS failed",
    )
    fun counts(includeVideos: Boolean): Flow<Counts>

    @Query("SELECT * FROM upload WHERE state IN ('DONE','DUPLICATE') ORDER BY doneAt DESC, takenAt DESC LIMIT 4")
    fun latestSafe(): Flow<List<UploadEntity>>

    @Query("SELECT * FROM upload WHERE state = 'FAILED' ORDER BY takenAt DESC LIMIT 5")
    fun latestFailed(): Flow<List<UploadEntity>>

    @Query("SELECT mediaId FROM upload WHERE state IN ('DONE','DUPLICATE')")
    fun safeIds(): Flow<List<Long>>

    @Query("SELECT * FROM folder")
    fun folders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folder")
    suspend fun folderList(): List<FolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putFolders(folders: List<FolderEntity>)

    @Query("UPDATE folder SET isNew = 0")
    suspend fun markFoldersSeen()
}

@Database(entities = [UploadEntity::class, FolderEntity::class, ManualEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): UploadDao
    abstract fun manualDao(): ManualDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "momenten.db").build()
    }
}
