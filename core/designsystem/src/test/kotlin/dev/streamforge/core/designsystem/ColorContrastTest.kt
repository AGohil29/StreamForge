package dev.streamforge.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.google.common.truth.Truth.assertWithMessage
import dev.streamforge.core.designsystem.theme.ForgeColors
import org.junit.Test

/** WCAG 2.x contrast for the text/background pairs the app actually uses. AA = 4.5:1 for body text. */
class ColorContrastTest {

    private fun contrast(a: Color, b: Color): Double {
        val l1 = maxOf(a.luminance(), b.luminance()) + 0.05
        val l2 = minOf(a.luminance(), b.luminance()) + 0.05
        return l1.toDouble() / l2
    }

    @Test
    fun `text pairs meet WCAG AA`() {
        val pairs = mapOf(
            "bone on ash" to (ForgeColors.Bone to ForgeColors.Ash),
            "bone on coal" to (ForgeColors.Bone to ForgeColors.Coal),
            "fog on coal" to (ForgeColors.Fog to ForgeColors.Coal),
            "smoke on ash (secondary)" to (ForgeColors.Smoke to ForgeColors.Ash),
            "ash on ember (primary button)" to (ForgeColors.Ash to ForgeColors.Ember),
            "ember on ash (links/accents)" to (ForgeColors.Ember to ForgeColors.Ash),
            "fog on slate" to (ForgeColors.Fog to ForgeColors.Slate),
        )
        pairs.forEach { (name, pair) ->
            val ratio = contrast(pair.first, pair.second)
            assertWithMessage("$name contrast was %s", "%.2f".format(ratio)).that(ratio).isAtLeast(4.5)
        }
    }
}
