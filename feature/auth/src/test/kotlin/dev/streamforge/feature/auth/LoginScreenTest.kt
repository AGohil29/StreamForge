package dev.streamforge.feature.auth

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.streamforge.core.designsystem.theme.StreamForgeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Compose UI test on the JVM (Robolectric): state → UI rendering and callbacks, no device needed. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35]) // Robolectric 4.18 shadows are incomplete for API 37
class LoginScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `submit is disabled until both fields are filled and errors are shown`() {
        var demoClicks = 0
        compose.setContent {
            StreamForgeTheme {
                LoginScreen(
                    state = LoginUiState(email = "a@b.io", password = "", generalError = "Email or password is incorrect.", sessionExpired = true),
                    onEmailChange = {},
                    onPasswordChange = {},
                    onSubmit = {},
                    onDemo = { demoClicks++ },
                )
            }
        }
        compose.onNodeWithTag("login_submit").assertIsNotEnabled()
        compose.onNodeWithText("Email or password is incorrect.").assertExists()
        compose.onNodeWithText("Your session expired. Please sign in again.").assertExists()
        compose.onNodeWithTag("login_demo").performScrollTo().assertIsEnabled().performClick()
        assertThat(demoClicks).isEqualTo(1)
    }
}
