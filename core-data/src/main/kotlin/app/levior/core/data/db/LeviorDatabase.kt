package app.levior.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        SavedPlaceEntity::class,
        HistoryLocationEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class LeviorDatabase : RoomDatabase() {
    abstract fun savedPlaceDao(): SavedPlaceDao
    abstract fun historyDao(): HistoryDao
}
