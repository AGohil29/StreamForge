package dev.streamforge.core.playback.media3

import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import dev.streamforge.core.playback.PreloadCoordinator
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-process preloading (D1). Candidates are resolved through the same coordinator cache the session
 * uses, so the MediaItem the session later plays is *equal* to the preloaded one and the preload
 * manager can hand over its source. The item currently playing is never evicted (removing it would
 * release a source the player still uses).
 */
@UnstableApi
@Singleton
class PreloadCoordinatorImpl @Inject constructor(
    private val components: PlaybackComponents,
    private val coordinator: PlaybackCoordinator,
) : PreloadCoordinator {
    private val scope = MainScope()
    private val active = LinkedHashMap<String, MediaItem>()
    private var job: Job? = null

    override fun setPreloadCandidates(contentIds: List<String>) {
        job?.cancel()
        job = scope.launch {
            val manager = components.preloadManager
            val wanted = contentIds.take(MAX_CANDIDATES)
            (active.keys - wanted.toSet()).filter { it != coordinator.currentContentId }.forEach { id ->
                active.remove(id)?.let(manager::remove)
            }
            wanted.forEachIndexed { rank, id ->
                if (active.containsKey(id)) return@forEachIndexed
                val item = coordinator.resolve(id) ?: return@forEachIndexed
                manager.add(item, rank)
                active[id] = item
            }
            manager.setCurrentPlayingIndex(0)
            manager.invalidate()
            Timber.d("Preloading ${active.keys}")
        }
    }

    override fun clear() {
        job?.cancel()
        val manager = components.preloadManager
        active.keys.filter { it != coordinator.currentContentId }.forEach { id -> active.remove(id)?.let(manager::remove) }
    }

    private companion object {
        const val MAX_CANDIDATES = 3
    }
}
