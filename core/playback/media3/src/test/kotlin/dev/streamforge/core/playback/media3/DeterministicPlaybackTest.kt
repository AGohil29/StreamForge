package dev.streamforge.core.playback.media3

import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.preload.DefaultPreloadManager
import androidx.media3.test.utils.ExoPlayerTestRunner
import androidx.media3.test.utils.FakeMediaSource
import androidx.media3.test.utils.FakeTimeline
import androidx.media3.test.utils.TestExoPlayerBuilder
import androidx.media3.test.utils.robolectric.TestPlayerRunHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.streamforge.core.model.DrmScheme
import dev.streamforge.core.model.DrmSpec
import dev.streamforge.core.model.OfflineEntitlement
import dev.streamforge.core.model.PlaybackMarkers
import dev.streamforge.core.model.PlaybackSpec
import dev.streamforge.core.model.StreamFormat
import dev.streamforge.core.playback.MachineState
import dev.streamforge.core.playback.PlaybackEffect
import dev.streamforge.core.playback.PlaybackErrorCategory
import dev.streamforge.core.playback.PlaybackEvent
import dev.streamforge.core.playback.PlaybackPhase
import dev.streamforge.core.playback.PlaybackStateMachine
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/**
 * Deterministic playback tests: Media3's TestExoPlayerBuilder (fake clock, fake renderers) and
 * FakeMediaSource — no network, no device decoders, fully repeatable on the JVM.
 */
@UnstableApi
@RunWith(AndroidJUnit4::class)
class DeterministicPlaybackTest {

    private lateinit var exo: ExoPlayer
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Before fun setUp() {
        exo = TestExoPlayerBuilder(context).build()
    }

    @After fun tearDown() = exo.release()

    private fun fakeSource(item: MediaItem) = FakeMediaSource(FakeTimeline(FakeTimeline.TimelineWindowDefinition.Builder().setMediaItem(item).build()), ExoPlayerTestRunner.VIDEO_FORMAT)

    @Test
    fun `preloaded source is handed to the player instead of creating a new one`() {
        val item = MediaItem.Builder().setMediaId("sintel").setUri("https://cdn.test/sintel.mpd").build()
        val preloaded = fakeSource(item)
        val manager = mockk<DefaultPreloadManager> { every { getMediaSource(item) } returns preloaded }
        val factory = mockk<MediaSource.Factory>()
        val chosen = mutableListOf<Pair<String, Boolean>>()
        val player = PreloadAwarePlayer(exo, manager, factory) { id, hit -> chosen += id to hit }

        player.setMediaItem(item)
        player.prepare()
        TestPlayerRunHelper.run(exo).untilState(Player.STATE_READY)

        assertThat(chosen).containsExactly("sintel" to true)
        verify(exactly = 0) { factory.createMediaSource(any()) }
    }

    @Test
    fun `cache miss falls back to the regular media source factory`() {
        val item = MediaItem.Builder().setMediaId("tos").setUri("https://cdn.test/tos.m3u8").build()
        val manager = mockk<DefaultPreloadManager> { every { getMediaSource(any()) } returns null }
        val factory = mockk<MediaSource.Factory> { every { createMediaSource(item) } returns fakeSource(item) }
        var hit: Boolean? = null
        val player = PreloadAwarePlayer(exo, manager, factory) { _, h -> hit = h }

        player.setMediaItem(item, 0L)
        player.prepare()
        TestPlayerRunHelper.run(exo).untilState(Player.STATE_READY)

        assertThat(hit).isFalse()
        verify(exactly = 1) { factory.createMediaSource(item) }
    }

    @Test
    fun `real player IO failure drives the state machine into recovery and back to playing`() {
        val machine = PlaybackStateMachine()
        var state = machine.reduce(MachineState(), PlaybackEvent.LoadRequested("c")).state
        state = machine.reduce(state, PlaybackEvent.ControllerConnected).state

        // A null timeline means the source never finishes preparing, so ExoPlayer polls the error below.
        val failing = object : FakeMediaSource(null as androidx.media3.common.Timeline?, ExoPlayerTestRunner.VIDEO_FORMAT) {
            override fun maybeThrowSourceInfoRefreshError() = throw IOException("simulated network failure")
        }
        exo.setMediaSource(failing)
        exo.prepare()
        val error = TestPlayerRunHelper.run(exo).untilPlayerError()

        val info = PlaybackErrorMapper.map(error)
        assertThat(info.category).isEqualTo(PlaybackErrorCategory.NETWORK)
        val t = machine.reduce(state, PlaybackEvent.PlayerError(info))
        assertThat(t.state.phase).isEqualTo(PlaybackPhase.Recovering(1, PlaybackErrorCategory.NETWORK))
        assertThat(t.effects.filterIsInstance<PlaybackEffect.ScheduleRetry>()).isNotEmpty()

        // Recovery: the "network" is back — re-prepare with a healthy source.
        exo.setMediaSource(fakeSource(MediaItem.fromUri("https://cdn.test/ok.mpd")))
        exo.prepare()
        exo.play()
        TestPlayerRunHelper.run(exo).untilState(Player.STATE_READY)
        val recovered = machine.reduce(t.state, PlaybackEvent.PlayerReady(playWhenReady = true))
        assertThat(recovered.state.phase).isEqualTo(PlaybackPhase.Playing)
        assertThat(recovered.state.retryAttempts).isEqualTo(0)
    }

    @Test
    fun `http status codes map to the right recovery category`() {
        fun httpError(code: Int) = PlaybackException(
            "http",
            HttpDataSource.InvalidResponseCodeException(code, null, null, emptyMap(), DataSpec.Builder().setUri("https://cdn.test/x").build(), ByteArray(0)),
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        )
        assertThat(PlaybackErrorMapper.map(httpError(403)).category).isEqualTo(PlaybackErrorCategory.HTTP_EXPIRED_URL)
        assertThat(PlaybackErrorMapper.map(httpError(503)).category).isEqualTo(PlaybackErrorCategory.HTTP_SERVER)
        assertThat(PlaybackErrorMapper.map(PlaybackException("x", null, PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED)).retryable).isFalse()
        assertThat(PlaybackErrorMapper.map(PlaybackException("x", null, PlaybackException.ERROR_CODE_DRM_PROVISIONING_FAILED)).category).isEqualTo(PlaybackErrorCategory.DRM_PROVISIONING)
    }

    @Test
    fun `media item factory is deterministic so preload lookups by equality succeed`() {
        val factory = MediaItemFactory(ClearKeyRegistry())
        val spec = spec(DrmSpec(DrmScheme.WIDEVINE, licenseUrl = "https://license.test/wv"))
        assertThat(factory.create(spec)).isEqualTo(factory.create(spec))
        assertThat(factory.create(spec).localConfiguration?.drmConfiguration?.licenseUri.toString()).isEqualTo("https://license.test/wv")
    }

    @Test
    fun `clearkey keys become a W3C JWK set with base64url ids and keys`() {
        val registry = ClearKeyRegistry()
        MediaItemFactory(registry).create(spec(DrmSpec(DrmScheme.CLEARKEY, clearKeys = mapOf("9eb4050de44b4802932e27d75083e266" to "166634c675823c235a4a9446fad52e4d"))))
        val json = JSONObject(String(registry.keysFor("c1")!!))
        val key = json.getJSONArray("keys").getJSONObject(0)
        assertThat(key.getString("kty")).isEqualTo("oct")
        assertThat(key.getString("kid")).isEqualTo("nrQFDeRLSAKTLifXUIPiZg") // matches the dash.js sample encoding
        assertThat(key.getString("k")).isEqualTo("FmY0xnWCPCNaSpRG-tUuTQ")
    }

    private fun spec(drm: DrmSpec) = PlaybackSpec(
        contentId = "c1", titleId = "t1", title = "T", subtitle = null, artworkUrl = "https://cdn.test/a.jpg",
        streamUrl = "https://cdn.test/s.mpd", format = StreamFormat.DASH, drm = drm, sideloadedSubtitles = emptyList(),
        markers = PlaybackMarkers(), nextContentId = null, offline = OfflineEntitlement(true), streamLabel = "test", isDemoStream = true,
    )
}
