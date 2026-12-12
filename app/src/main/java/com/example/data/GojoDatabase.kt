package com.example.data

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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val timeLabel: String,
    val isCompleted: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "command_logs")
data class CommandLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userCommand: String,
    val actionType: String,
    val outcomeSummary: String,
    val verifiedSuccess: Boolean,
    val providerUsed: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Dao
interface GojoDao {
    @Query("SELECT * FROM reminders ORDER BY isCompleted ASC, createdAtMillis DESC")
    fun observeReminders(): Flow<List<ReminderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReminder(reminder: ReminderEntity): Long

    @Query("UPDATE reminders SET isCompleted = :completed WHERE id = :id")
    suspend fun setReminderCompleted(id: Long, completed: Boolean)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteReminder(id: Long)

    @Query("SELECT * FROM command_logs ORDER BY createdAtMillis DESC LIMIT 50")
    fun observeCommandLogs(): Flow<List<CommandLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCommandLog(log: CommandLogEntity): Long

    @Query("DELETE FROM command_logs")
    suspend fun clearCommandLogs()
}

@Database(
    entities = [ReminderEntity::class, CommandLogEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class GojoDatabase : RoomDatabase() {
    abstract fun gojoDao(): GojoDao

    companion object {
        @Volatile
        private var INSTANCE: GojoDatabase? = null

        fun getInstance(context: Context): GojoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    GojoDatabase::class.java,
                    "gojo_assistant.db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
