package dev.streamforge.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.streamforge.core.database.dao.CatalogDao
import dev.streamforge.core.database.dao.DownloadDao
import dev.streamforge.core.database.dao.ProfileDao
import dev.streamforge.core.database.dao.ProgressDao
import dev.streamforge.core.database.dao.QoeDao
import dev.streamforge.core.database.dao.WatchlistDao
import dev.streamforge.core.database.entity.AnalyticsOutboxEntity
import dev.streamforge.core.database.entity.DownloadEntity
import dev.streamforge.core.database.entity.EpisodeEntity
import dev.streamforge.core.database.entity.GenreEntity
import dev.streamforge.core.database.entity.HomeMetaEntity
import dev.streamforge.core.database.entity.PlaybackProgressEntity
import dev.streamforge.core.database.entity.ProfileEntity
import dev.streamforge.core.database.entity.QoeEventEntity
import dev.streamforge.core.database.entity.QoeSessionEntity
import dev.streamforge.core.database.entity.RailEntity
import dev.streamforge.core.database.entity.RailItemEntity
import dev.streamforge.core.database.entity.RelatedEntity
import dev.streamforge.core.database.entity.SearchRemoteKeyEntity
import dev.streamforge.core.database.entity.SearchResultEntity
import dev.streamforge.core.database.entity.TitleEntity
import dev.streamforge.core.database.entity.TitleGenreEntity
import dev.streamforge.core.database.entity.WatchlistEntity
import javax.inject.Singleton

@Database(
    entities = [
        TitleEntity::class, GenreEntity::class, TitleGenreEntity::class, EpisodeEntity::class,
        RailEntity::class, RailItemEntity::class, HomeMetaEntity::class, RelatedEntity::class,
        SearchResultEntity::class, SearchRemoteKeyEntity::class, ProfileEntity::class,
        WatchlistEntity::class, PlaybackProgressEntity::class, DownloadEntity::class,
        QoeSessionEntity::class, QoeEventEntity::class, AnalyticsOutboxEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class StreamForgeDatabase : RoomDatabase() {
    abstract fun catalogDao(): CatalogDao
    abstract fun profileDao(): ProfileDao
    abstract fun watchlistDao(): WatchlistDao
    abstract fun progressDao(): ProgressDao
    abstract fun downloadDao(): DownloadDao
    abstract fun qoeDao(): QoeDao

    /** User data that must never leak across accounts. Catalog cache is account-agnostic and kept. */
    suspend fun clearUserData() = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        clearAllTablesExcept()
    }

    private fun clearAllTablesExcept() {
        val db = openHelper.writableDatabase
        db.beginTransaction()
        try {
            listOf("profile", "watchlist", "playback_progress", "rail", "rail_item", "home_meta", "qoe_event", "qoe_session", "analytics_outbox")
                .forEach { db.execSQL("DELETE FROM $it") }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides @Singleton
    fun database(@ApplicationContext context: Context): StreamForgeDatabase =
        Room.databaseBuilder(context, StreamForgeDatabase::class.java, "streamforge.db").build()

    @Provides fun catalogDao(db: StreamForgeDatabase) = db.catalogDao()
    @Provides fun profileDao(db: StreamForgeDatabase) = db.profileDao()
    @Provides fun watchlistDao(db: StreamForgeDatabase) = db.watchlistDao()
    @Provides fun progressDao(db: StreamForgeDatabase) = db.progressDao()
    @Provides fun downloadDao(db: StreamForgeDatabase) = db.downloadDao()
    @Provides fun qoeDao(db: StreamForgeDatabase) = db.qoeDao()
}
