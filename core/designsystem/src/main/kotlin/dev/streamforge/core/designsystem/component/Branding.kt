package dev.streamforge.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.streamforge.core.designsystem.theme.ForgeColors

/** Text wordmark: "STREAM" in bone, "FORGE" in an ember gradient. Original identity, no third-party marks. */
@Composable
fun Wordmark(modifier: Modifier = Modifier, fontSize: TextUnit = 22.sp) {
    val ember = Brush.linearGradient(listOf(ForgeColors.Molten, ForgeColors.Ember, ForgeColors.EmberDeep))
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = ForgeColors.Bone)) { append("STREAM") }
            withStyle(SpanStyle(brush = ember)) { append("FORGE") }
        },
        modifier = modifier.semantics { contentDescription = "StreamForge" },
        style = TextStyle(fontSize = fontSize, fontWeight = FontWeight.Black, letterSpacing = 2.sp),
    )
}

@Composable
fun MaturityBadge(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .border(1.dp, ForgeColors.Fog.copy(alpha = 0.6f), MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 6.dp, vertical = 1.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = ForgeColors.Fog)
    }
}

@Composable
fun SfTag(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .background(ForgeColors.Ember.copy(alpha = 0.16f), MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = ForgeColors.EmberBright)
    }
}
