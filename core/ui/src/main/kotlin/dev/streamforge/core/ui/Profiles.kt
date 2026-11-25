package dev.streamforge.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val avatarPalettes = listOf(
    Color(0xFFFF8A3D) to Color(0xFFC4501A),
    Color(0xFF4CC38A) to Color(0xFF1F6F4F),
    Color(0xFF6BA4FF) to Color(0xFF2A4A9B),
    Color(0xFFE07AFF) to Color(0xFF6B2FA3),
    Color(0xFFFFD08A) to Color(0xFFB08A1E),
    Color(0xFFFF6B8A) to Color(0xFFA3274F),
)

/** Generated avatar (no stock imagery): gradient tile + initial. */
@Composable
fun ProfileAvatar(name: String, seed: Int, modifier: Modifier = Modifier, size: Dp = 96.dp) {
    val (a, b) = avatarPalettes[Math.floorMod(seed, avatarPalettes.size)]
    Box(
        modifier.size(size).clip(MaterialTheme.shapes.medium).background(Brush.linearGradient(listOf(a, b))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.firstOrNull()?.uppercase() ?: "?",
            color = Color(0xFF0B0B0D),
            fontWeight = FontWeight.Black,
            fontSize = (size.value * 0.42f).sp,
        )
    }
}

/** Implemented by the host activity so feature:player can drive Picture-in-Picture without knowing the activity. */
interface PipHost {
    val isInPictureInPicture: kotlinx.coroutines.flow.StateFlow<Boolean>

    /** Enables auto-enter (API 31+) or onUserLeaveHint entry (API 26–30) while video is playing. */
    fun updatePip(enabled: Boolean, sourceRect: android.graphics.Rect?)
    fun enterNow()
}

val LocalPipHost = androidx.compose.runtime.staticCompositionLocalOf<PipHost?> { null }
