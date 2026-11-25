package dev.streamforge.feature.details

import com.google.common.truth.Truth.assertThat
import dev.streamforge.core.model.PlaybackProgress
import dev.streamforge.core.testing.TestData
import org.junit.Test

class PlayActionTest {
    private fun p(id: String, pos: Long, done: Boolean, at: Long) = PlaybackProgress(id, "show", pos, 1_000, done, at)

    @Test fun `movie resumes when partially watched`() {
        val a = DetailsViewModel.playActionFor(TestData.movieDetails("m"), mapOf("m" to PlaybackProgress("m", "m", 400, 1_000, false, 1)))
        assertThat(a).isEqualTo(PlayAction("m", "Resume", 400))
    }

    @Test fun `series starts at S1E1 with no history`() {
        assertThat(DetailsViewModel.playActionFor(TestData.series("show"), emptyMap()).contentId).isEqualTo("show-s1e1")
    }

    @Test fun `series resumes the most recently watched unfinished episode`() {
        val progress = listOf(p("show-s1e1", 1_000, true, 1), p("show-s1e2", 300, false, 5)).associateBy { it.contentId }
        assertThat(DetailsViewModel.playActionFor(TestData.series("show"), progress)).isEqualTo(PlayAction("show-s1e2", "Resume S1:E2", 300))
    }

    @Test fun `series moves to the next episode across seasons after completing one`() {
        val progress = mapOf("show-s1e3" to p("show-s1e3", 1_000, true, 9))
        assertThat(DetailsViewModel.playActionFor(TestData.series("show"), progress).contentId).isEqualTo("show-s2e1")
    }
}
