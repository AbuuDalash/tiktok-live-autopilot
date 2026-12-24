package com.saudilive.autopilot.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "title_history")
data class TitleHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val usedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "activity_logs")
data class ActivityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val level: String,
    val message: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Dao
interface TitleHistoryDao {
    @Insert
    suspend fun insert(entry: TitleHistoryEntity)

    @Query("SELECT title FROM title_history ORDER BY usedAtMs DESC LIMIT :limit")
    suspend fun getRecentTitles(limit: Int = 20): List<String>
}

@Dao
interface ActivityLogDao {
    @Insert
    suspend fun insert(entry: ActivityLogEntity)

    @Query("SELECT * FROM activity_logs ORDER BY createdAtMs DESC LIMIT :limit")
    fun observeRecentLogs(limit: Int = 60): Flow<List<ActivityLogEntity>>

    @Query("DELETE FROM activity_logs WHERE id NOT IN (SELECT id FROM activity_logs ORDER BY createdAtMs DESC LIMIT 200)")
    suspend fun trimOldLogs()
}

@Database(
    entities = [TitleHistoryEntity::class, ActivityLogEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun titleHistoryDao(): TitleHistoryDao
    abstract fun activityLogDao(): ActivityLogDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "saudi_live_autopilot.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
