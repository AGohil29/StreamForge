package dev.streamforge.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import dev.streamforge.core.designsystem.component.MaturityBadge
import dev.streamforge.core.designsystem.component.SfMessageState
import dev.streamforge.core.designsystem.component.SfPrimaryButton
import dev.streamforge.core.designsystem.component.SfProgressBar
import dev.streamforge.core.designsystem.component.SfSecondaryButton
import dev.streamforge.core.designsystem.component.SfTag
import dev.streamforge.core.designsystem.component.Wordmark
import dev.streamforge.core.designsystem.icon.SfIcons
import dev.streamforge.core.designsystem.theme.StreamForgeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Roborazzi golden images. Record: ./gradlew recordRoborazziDebug — verify: verifyRoborazziDebug. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class DesignSystemScreenshotTest {

    @get:Rule val compose = createComposeRule()

    @Test
    fun components() {
        compose.setContent {
            StreamForgeTheme {
                Column(
                    Modifier.background(MaterialTheme.colorScheme.background).padding(16.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Wordmark()
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SfPrimaryButton("Play", onClick = {}, icon = SfIcons.Play)
                        SfSecondaryButton("My List", onClick = {}, icon = SfIcons.Add)
                    }
                    SfPrimaryButton("Signing in", onClick = {}, loading = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MaturityBadge("13+")
                        SfTag("NEW EPISODES")
                    }
                    SfProgressBar(0.42f, Modifier.width(200.dp).height(3.dp))
                    SfMessageState("You're offline", "Showing downloaded and cached titles.", actionLabel = "Retry", onAction = {})
                }
            }
        }
        compose.onRoot().captureRoboImage()
    }
}
