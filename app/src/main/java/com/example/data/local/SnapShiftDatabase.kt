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
import com.example.core.gamediscovery.GameDiscoveryEngine
import com.example.core.model.StabilizerMode
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "game_profiles")
data class GameProfileEntity(
    @PrimaryKey val id: String,
    val packageName: String,
    val secondaryPackageName: String? = null,
    val displayName: String,
    val category: String,
    val targetFps: Int = 60,
    val fallbackFps: Int = 30,
    val stabilizerMode: String = StabilizerMode.INTELLIGENT.name,
    val thermalProtectionEnabled: Boolean = true,
    val networkMonitoringEnabled: Boolean = true,
    val customCoverUri: String? = null,
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val totalPlaytimeSec: Long = 0L,
    val lastPlayedMs: Long = 0L,
    val supportedSettingsNote: String = "Supports 30–60 FPS in-game graphics presets"
)

@Entity(tableName = "session_logs")
data class SessionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val gameId: String,
    val gameName: String,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val durationSec: Long,
    val peakThermalLabel: String,
    val startTempC: Float,
    val peakTempC: Float,
    val avgFps: Float?,
    val networkQualityScore: Int?,
    val stabilizerState: String,
    val settingsRestored: Boolean
)

@Entity(tableName = "benchmark_results")
data class BenchmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val kind: String,
    val score: Int,
    val primaryMetricLabel: String,
    val p95FrameTimeMs: Float,
    val startTempC: Float,
    val endTempC: Float,
    val peakThermalLabel: String,
    val abortedForThermal: Boolean,
    val timestampMs: Long
)

@Dao
interface SnapShiftDao {
    @Query("SELECT * FROM game_profiles ORDER BY isFavorite DESC, lastPlayedMs DESC, displayName ASC")
    fun observeGameProfiles(): Flow<List<GameProfileEntity>>

    @Query("SELECT COUNT(*) FROM game_profiles")
    suspend fun countGames(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGameProfile(profile: GameProfileEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertGameProfilesIfMissing(profiles: List<GameProfileEntity>)

    @Query("DELETE FROM game_profiles WHERE id = :id")
    suspend fun deleteGameProfile(id: String)

    @Query("SELECT * FROM session_logs ORDER BY startedAtMs DESC LIMIT 50")
    fun observeSessionLogs(): Flow<List<SessionLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessionLog(log: SessionLogEntity)

    @Query("SELECT * FROM benchmark_results ORDER BY timestampMs DESC LIMIT 30")
    fun observeBenchmarks(): Flow<List<BenchmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBenchmark(entity: BenchmarkEntity)
}

@Database(
    entities = [GameProfileEntity::class, SessionLogEntity::class, BenchmarkEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SnapShiftDatabase : RoomDatabase() {
    abstract fun dao(): SnapShiftDao

    companion object {
        @Volatile
        private var INSTANCE: SnapShiftDatabase? = null

        fun getInstance(context: Context): SnapShiftDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SnapShiftDatabase::class.java,
                    "snapshift_db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class SnapShiftRepository(private val dao: SnapShiftDao) {

    val gameProfiles: Flow<List<GameProfileEntity>> = dao.observeGameProfiles()
    val sessionLogs: Flow<List<SessionLogEntity>> = dao.observeSessionLogs()
    val benchmarks: Flow<List<BenchmarkEntity>> = dao.observeBenchmarks()

    suspend fun ensureDefaultGamesSeeded() {
        val defaults = listOf(
            GameProfileEntity(
                id = "game.efootball",
                packageName = GameDiscoveryEngine.PKG_EFOOTBALL,
                displayName = "eFootball",
                category = "Sports",
                targetFps = 60,
                fallbackFps = 30,
                stabilizerMode = StabilizerMode.INTELLIGENT.name,
                thermalProtectionEnabled = true,
                networkMonitoringEnabled = true,
                isFavorite = true,
                supportedSettingsNote = "Verified target: eFootball 60 FPS / 30 FPS match presets"
            ),
            GameProfileEntity(
                id = "game.codm",
                packageName = GameDiscoveryEngine.PKG_CODM_GLOBAL,
                secondaryPackageName = GameDiscoveryEngine.PKG_CODM_GARENA,
                displayName = "Call of Duty: Mobile",
                category = "Tactical FPS",
                targetFps = 60,
                fallbackFps = 30,
                stabilizerMode = StabilizerMode.INTELLIGENT.name,
                thermalProtectionEnabled = true,
                networkMonitoringEnabled = true,
                isFavorite = true,
                supportedSettingsNote = "Verified target: CODM Global & Garena 30–60 FPS presets"
            )
        )
        dao.insertGameProfilesIfMissing(defaults)
    }

    suspend fun saveGameProfile(profile: GameProfileEntity) = dao.upsertGameProfile(profile)

    suspend fun removeCustomGame(id: String) = dao.deleteGameProfile(id)

    suspend fun recordSession(log: SessionLogEntity) = dao.insertSessionLog(log)

    suspend fun recordBenchmark(entity: BenchmarkEntity) = dao.insertBenchmark(entity)
}
