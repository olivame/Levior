package app.levior.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedPlaceDao {
    @Query("SELECT * FROM saved_places ORDER BY pinned DESC, updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<SavedPlaceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SavedPlaceEntity): Long

    @Query("UPDATE saved_places SET pinned = :pinned, updatedAtEpochMs = :updatedAt WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean, updatedAt: Long)

    @Query("UPDATE saved_places SET name = :name, groupName = :groupName, updatedAtEpochMs = :updatedAt WHERE id = :id")
    suspend fun updateMetadata(id: Long, name: String, groupName: String, updatedAt: Long)

    @Query("DELETE FROM saved_places WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SavedRouteDao {
    @Query("SELECT * FROM saved_routes ORDER BY pinned DESC, updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<SavedRouteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SavedRouteEntity): Long

    @Query("UPDATE saved_routes SET pinned = :pinned, updatedAtEpochMs = :updatedAt WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean, updatedAt: Long)

    @Query("UPDATE saved_routes SET name = :name, groupName = :groupName, updatedAtEpochMs = :updatedAt WHERE id = :id")
    suspend fun updateMetadata(id: Long, name: String, groupName: String, updatedAt: Long)

    @Query("DELETE FROM saved_routes WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history_locations ORDER BY usedAtEpochMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<HistoryLocationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: HistoryLocationEntity): Long

    @Query("DELETE FROM history_locations WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM history_locations WHERE usedAtEpochMs < :cutoffEpochMs")
    suspend fun deleteOlderThan(cutoffEpochMs: Long)

    @Query("DELETE FROM history_locations")
    suspend fun clearAll()
}
