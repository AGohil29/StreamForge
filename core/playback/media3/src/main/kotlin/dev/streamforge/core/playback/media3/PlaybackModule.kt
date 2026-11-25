package dev.streamforge.core.playback.media3

import androidx.media3.common.util.UnstableApi
import dagger.Binds
import dagger.BindsOptionalOf
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.streamforge.core.playback.DeviceMediaInfo
import dev.streamforge.core.playback.PlaybackEngine
import dev.streamforge.core.playback.PreloadCoordinator

@UnstableApi
@Module
@InstallIn(SingletonComponent::class)
abstract class PlaybackModule {
    @Binds abstract fun engine(impl: MediaControllerPlaybackEngine): PlaybackEngine

    @Binds abstract fun preload(impl: PreloadCoordinatorImpl): PreloadCoordinator

    @Binds abstract fun deviceInfo(impl: DeviceMediaInfoImpl): DeviceMediaInfo

    @BindsOptionalOf abstract fun offlineLicenses(): OfflineLicenseLookup
}
