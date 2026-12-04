package app.noor.di

import android.content.Context
import androidx.room.Room
import app.noor.data.db.ContentDao
import app.noor.data.db.NoorDatabase
import app.noor.data.db.PrayerDao
import app.noor.data.db.WallpaperDao
import app.noor.data.places.FallbackPlacesSource
import app.noor.data.repository.ContentRepositoryImpl
import app.noor.data.repository.PrayerRepositoryImpl
import app.noor.data.repository.WallpaperRepositoryImpl
import app.noor.domain.places.NearbyPlacesSource
import app.noor.domain.repository.ContentRepository
import app.noor.domain.repository.PrayerRepository
import app.noor.domain.repository.WallpaperRepository
import app.noor.platform.location.FusedLocationDataSource
import app.noor.platform.location.LocationDataSource
import app.noor.platform.wallpaper.AndroidWallpaperPlatform
import app.noor.platform.wallpaper.WallpaperPlatformDataSource
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): NoorDatabase =
        Room.databaseBuilder(context, NoorDatabase::class.java, NoorDatabase.NAME)
            // Production rule: add migrations for every schema bump; no destructive fallback.
            .build()

    @Provides fun contentDao(db: NoorDatabase): ContentDao = db.contentDao()
    @Provides fun wallpaperDao(db: NoorDatabase): WallpaperDao = db.wallpaperDao()
    @Provides fun prayerDao(db: NoorDatabase): PrayerDao = db.prayerDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds @Singleton abstract fun contentRepository(impl: ContentRepositoryImpl): ContentRepository
    @Binds @Singleton abstract fun prayerRepository(impl: PrayerRepositoryImpl): PrayerRepository
    @Binds @Singleton abstract fun wallpaperRepository(impl: WallpaperRepositoryImpl): WallpaperRepository
    @Binds @Singleton abstract fun wallpaperPlatform(impl: AndroidWallpaperPlatform): WallpaperPlatformDataSource
    @Binds @Singleton abstract fun locationDataSource(impl: FusedLocationDataSource): LocationDataSource

    // Nearby mosques: OpenStreetMap today; bind a Google Places implementation here to switch.
    @Binds @Singleton abstract fun nearbyPlacesSource(impl: FallbackPlacesSource): NearbyPlacesSource
}
