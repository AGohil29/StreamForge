package dev.streamforge.app

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import dev.streamforge.core.designsystem.theme.StreamForgeTheme
import dev.streamforge.core.ui.LocalPipHost
import dev.streamforge.core.ui.PipHost
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalComposeUiApi::class)
@AndroidEntryPoint
class MainActivity : ComponentActivity(), PipHost {

    private val appViewModel: AppViewModel by viewModels()
    private val pipState = MutableStateFlow(false)
    override val isInPictureInPicture: StateFlow<Boolean> = pipState
    private var pipEnabled = false
    private var pipRect: Rect? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { appViewModel.gate.value == AppGate.Loading }
        setContent {
            val gate by appViewModel.gate.collectAsStateWithLifecycle()
            StreamForgeTheme {
                CompositionLocalProvider(LocalPipHost provides this) {
                    // testTagsAsResourceId: lets UiAutomator (macrobenchmarks, baseline profiles) find Compose test tags.
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).semantics { testTagsAsResourceId = true }) {
                        StreamForgeApp(gate)
                    }
                }
            }
        }
    }

    private fun pipParams(): PictureInPictureParams = PictureInPictureParams.Builder()
        .setAspectRatio(Rational(16, 9))
        .apply { pipRect?.let { setSourceRectHint(it) } }
        .apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setAutoEnterEnabled(pipEnabled)
                setSeamlessResizeEnabled(true)
            }
        }
        .build()

    override fun updatePip(enabled: Boolean, sourceRect: Rect?) {
        pipEnabled = enabled
        pipRect = sourceRect
        runCatching { setPictureInPictureParams(pipParams()) }
    }

    override fun enterNow() {
        runCatching { enterPictureInPictureMode(pipParams()) }
    }

    /** API 26–30 have no auto-enter: enter PiP when the user leaves while video is playing. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (pipEnabled && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) enterNow()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipState.value = isInPictureInPictureMode
    }
}
