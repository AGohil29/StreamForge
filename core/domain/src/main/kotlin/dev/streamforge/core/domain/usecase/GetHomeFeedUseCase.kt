package dev.streamforge.core.domain.usecase

import dev.streamforge.core.domain.repository.CatalogRepository
import dev.streamforge.core.domain.repository.PlaybackProgressRepository
import dev.streamforge.core.domain.repository.ProfileRepository
import dev.streamforge.core.model.HomeFeed
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/**
 * Combines three sources for the active profile: cached rails, locally-tracked continue-watching
 * and the profile's maturity cap. Justified as a use case because it spans repositories and owns
 * the kids-filter rule for the home surface.
 */
class GetHomeFeedUseCase @Inject constructor(
    private val profiles: ProfileRepository,
    private val catalog: CatalogRepository,
    private val progress: PlaybackProgressRepository,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<HomeFeed?> = profiles.activeProfile.flatMapLatest { profile ->
        if (profile == null) {
            flowOf(null)
        } else {
            combine(
                catalog.homeFeed(profile),
                progress.continueWatching(profile.id, profile.maxMaturityRank),
            ) { feed, continueWatching ->
                feed?.copy(
                    continueWatching = continueWatching,
                    rails = feed.rails.map { rail ->
                        rail.copy(items = rail.items.filter { it.maturity.rank <= profile.maxMaturityRank })
                    }.filter { it.items.isNotEmpty() },
                    featured = feed.featured?.takeIf { it.maturity.rank <= profile.maxMaturityRank },
                )
            }
        }
    }
}
