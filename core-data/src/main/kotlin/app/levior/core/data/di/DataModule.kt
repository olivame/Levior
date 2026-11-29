package app.levior.core.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import app.levior.core.data.db.HistoryDao
import app.levior.core.data.db.LeviorDatabase
import app.levior.core.data.db.SavedPlaceDao
import app.levior.core.data.db.SavedRouteDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private val Context.leviorDataStore: DataStore<Preferences> by preferencesDataStore(name = "levior_preferences")

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): LeviorDatabase {
        return Room.databaseBuilder(
            context,
            LeviorDatabase::class.java,
            "levior.db",
        )
            .addMigrations(LeviorDatabase.MIGRATION_1_2)
            .build()
    }

    @Provides
    fun provideSavedPlaceDao(db: LeviorDatabase): SavedPlaceDao = db.savedPlaceDao()

    @Provides
    fun provideSavedRouteDao(db: LeviorDatabase): SavedRouteDao = db.savedRouteDao()

    @Provides
    fun provideHistoryDao(db: LeviorDatabase): HistoryDao = db.historyDao()

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> = context.leviorDataStore
}
