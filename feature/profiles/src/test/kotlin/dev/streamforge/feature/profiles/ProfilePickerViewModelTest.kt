package dev.streamforge.feature.profiles

import com.google.common.truth.Truth.assertThat
import dev.streamforge.core.domain.repository.ProfileRepository
import dev.streamforge.core.testing.FakeProfileRepository
import dev.streamforge.core.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test

class ProfilePickerViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    @Test fun `navigation waits until the selected profile is stored`() {
        val stored = CompletableDeferred<Unit>()
        val fake = FakeProfileRepository()
        val slow = object : ProfileRepository by fake {
            override suspend fun select(profileId: String) {
                stored.await()
                fake.select(profileId)
            }
        }
        var activeWhenNavigating: String? = null
        var navigated = false
        ProfilePickerViewModel(slow).select("p-1") {
            navigated = true
            activeWhenNavigating = fake.active.value?.id
        }
        assertThat(navigated).isFalse()
        stored.complete(Unit)
        assertThat(navigated).isTrue()
        assertThat(activeWhenNavigating).isEqualTo("p-1")
    }
}
