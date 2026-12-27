package LasTrack.duxtami.app.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [RouteEntity::class, SavedPlaceEntity::class], version = 6, exportSchema = true)
abstract class LastTrackDatabase : RoomDatabase() {
    abstract fun routeDao(): RouteDao
    abstract fun savedPlaceDao(): SavedPlaceDao
}
