package dev.streamforge.feature.mylist

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.streamforge.core.designsystem.theme.StreamForgeTheme
import dev.streamforge.core.navigation.LocalNavigator
import dev.streamforge.core.navigation.Navigator
import dev.streamforge.core.testing.FakeProfileRepository
import dev.streamforge.core.testing.FakeProgressRepository
import dev.streamforge.core.testing.FakeWatchlistRepository
import dev.streamforge.core.testing.TestData
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.Optional

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class MySpaceScreenTest {
    @get:Rule val compose = createComposeRule()

    private object NoNavigation : Navigator {
        override fun navigate(key: NavKey) = Unit
        override fun back() = Unit
        override fun switchTopLevel(key: NavKey) = Unit
        override fun replaceAll(key: NavKey) = Unit
    }

    /** Regression: the history row used a negative padding, so the screen crashed after watching anything. */
    @Test
    fun `opens with watch history and lines the row up with the other headings`() {
        val profiles = FakeProfileRepository().apply { active.value = TestData.adult }
        val progress = FakeProgressRepository().apply { historyItems.value = List(8) { TestData.title("t$it") } }
        compose.setContent {
            StreamForgeTheme {
                CompositionLocalProvider(LocalNavigator provides NoNavigation) {
                    MySpaceRoute(MySpaceViewModel(profiles, FakeWatchlistRepository(), progress, Optional.empty()))
                }
            }
        }
        compose.onNodeWithText("Recently watched").assertIsDisplayed()
        val history = compose.onNodeWithTag("history_rail").getUnclippedBoundsInRoot()
        assertThat(history.left).isEqualTo(0.dp)
        assertThat((history.right - history.left).value).isWithin(1f).of(411f)
        val heading = compose.onNodeWithText("My List").getUnclippedBoundsInRoot()
        assertThat(heading.left.value).isWithin(1f).of(compose.onNodeWithText("Recently watched").getUnclippedBoundsInRoot().left.value)
    }
}
