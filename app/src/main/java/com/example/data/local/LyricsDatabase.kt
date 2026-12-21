package com.example.data.local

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

@Entity(tableName = "cached_lyrics")
data class CachedLyricsEntity(
    @PrimaryKey val trackKey: String,
    val trackName: String,
    val artistName: String,
    val albumName: String,
    val durationMs: Long,
    val syncedLrc: String?,
    val plainLyrics: String?,
    val instrumental: Boolean,
    val lastUpdatedMs: Long,
)

@Dao
interface LyricsDao {
    @Query("SELECT * FROM cached_lyrics ORDER BY lastUpdatedMs DESC")
    fun observeAll(): Flow<List<CachedLyricsEntity>>

    @Query("SELECT * FROM cached_lyrics WHERE trackKey = :key LIMIT 1")
    suspend fun getByKey(key: String): CachedLyricsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CachedLyricsEntity)

    @Query("DELETE FROM cached_lyrics WHERE trackKey = :key")
    suspend fun deleteByKey(key: String)

    @Query("DELETE FROM cached_lyrics")
    suspend fun clearAll()
}

@Database(
    entities = [CachedLyricsEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class LyricsDatabase : RoomDatabase() {
    abstract fun lyricsDao(): LyricsDao

    companion object {
        @Volatile
        private var INSTANCE: LyricsDatabase? = null

        fun getInstance(context: Context): LyricsDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LyricsDatabase::class.java,
                    "versebar_lyrics.db",
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
