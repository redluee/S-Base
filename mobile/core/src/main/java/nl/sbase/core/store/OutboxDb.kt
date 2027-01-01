package nl.sbase.core.store

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update

/** A change that still has to reach the server. */
@Entity(tableName = "outbox")
data class OutboxRow(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0,
    @ColumnInfo(index = true) val owner: String,
    val module: String,
    val key: String,
    /** The [Change] as JSON. */
    val change: String,
    val createdAt: Long,
    val attempts: Int = 0,
    /** Set when the server refused it: it waits for a decision of the user. */
    val error: String? = null,
)

/** What a temporary id or file turned into. */
@Entity(tableName = "known_values", primaryKeys = ["owner", "token"])
data class KnownValue(val owner: String, val token: String, val value: String, val at: Long)

@Dao
abstract class OutboxDao {
    @Query("SELECT * FROM outbox WHERE owner = :owner ORDER BY seq")
    abstract suspend fun all(owner: String): List<OutboxRow>

    @Query("SELECT * FROM outbox")
    abstract suspend fun everyone(): List<OutboxRow>

    @Query("SELECT COUNT(*) FROM outbox WHERE owner = :owner")
    abstract suspend fun count(owner: String): Int

    @Insert
    abstract suspend fun insert(row: OutboxRow): Long

    @Update
    abstract suspend fun update(row: OutboxRow)

    @Query("DELETE FROM outbox WHERE seq = :seq")
    abstract suspend fun delete(seq: Long)

    @Query("SELECT * FROM known_values WHERE owner = :owner")
    abstract suspend fun known(owner: String): List<KnownValue>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun learn(values: List<KnownValue>)

    @Query("DELETE FROM known_values WHERE at < :before")
    abstract suspend fun forget(before: Long)

    /** The change was accepted: drop it and give the others the real values, all or nothing. */
    @Transaction
    open suspend fun settle(done: OutboxRow, learned: List<KnownValue>, others: List<OutboxRow>) {
        delete(done.seq)
        if (learned.isNotEmpty()) learn(learned)
        for (row in others) update(row)
    }
}

@Database(entities = [OutboxRow::class, KnownValue::class], version = 1, exportSchema = false)
abstract class OutboxDb : RoomDatabase() {
    abstract fun outbox(): OutboxDao
}
