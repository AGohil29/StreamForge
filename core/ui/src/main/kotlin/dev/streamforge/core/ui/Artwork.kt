package dev.streamforge.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.streamforge.core.designsystem.theme.ForgeColors

/** Single entry point for artwork so placeholder, crossfade and sizing policy live in one place. */
@Composable
fun SfImage(url: String, contentDescription: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    Box(modifier.background(ForgeColors.Slate)) {
        AsyncImage(
            model = ImageRequest.Builder(LocalPlatformContext.current).data(url).crossfade(180).build(),
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
