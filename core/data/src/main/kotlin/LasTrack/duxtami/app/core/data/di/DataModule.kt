package LasTrack.duxtami.app.core.data.di

import LasTrack.duxtami.app.core.data.db.LastTrackDatabase
import LasTrack.duxtami.app.core.data.db.RouteDao
import LasTrack.duxtami.app.core.data.db.SavedPlaceDao
import LasTrack.duxtami.app.core.data.prefs.DataStorePreferencesRepository
import LasTrack.duxtami.app.core.data.repository.RouteRepositoryImpl
import LasTrack.duxtami.app.core.data.repository.SavedPlacesRepositoryImpl
import LasTrack.duxtami.app.core.model.PreferencesRepository
import LasTrack.duxtami.app.core.model.RouteRepository
import LasTrack.duxtami.app.core.model.SavedPlacesRepository
import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

private val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE saved_places ADD COLUMN showOnMap INTEGER NOT NULL DEFAULT 1")
    }
}

private val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE saved_places ADD COLUMN iconColor INTEGER")
    }
}

private val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE saved_places ADD COLUMN customLabel TEXT")
        db.execSQL(
            "UPDATE saved_places SET customLabel = substr(category, 8), category = 'CUSTOM' " +
                "WHERE category LIKE 'CUSTOM:%'"
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindingsModule {
    @Binds abstract fun routeRepository(impl: RouteRepositoryImpl): RouteRepository
    @Binds abstract fun preferencesRepository(impl: DataStorePreferencesRepository): PreferencesRepository
    @Binds abstract fun savedPlacesRepository(impl: SavedPlacesRepositoryImpl): SavedPlacesRepository
}

@Module
@InstallIn(SingletonComponent::class)
object DataProvidersModule {
    @Provides @Singleton
    fun database(@ApplicationContext context: Context): LastTrackDatabase =
        Room.databaseBuilder(context, LastTrackDatabase::class.java, "lasttrack.db")
            .addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
            .fallbackToDestructiveMigrationFrom(1, 2)
            .build()

    @Provides
    fun routeDao(db: LastTrackDatabase): RouteDao = db.routeDao()

    @Provides
    fun savedPlaceDao(db: LastTrackDatabase): SavedPlaceDao = db.savedPlaceDao()

    @Provides @IoDispatcher
    fun ioDispatcher(): CoroutineDispatcher = Dispatchers.IO
}
