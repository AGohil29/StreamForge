package dev.streamforge.core.mockbackend

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.ByteArrayOutputStream
import kotlin.random.Random

/**
 * Procedural key art for the mock CDN (D7). Deterministic per id, so caches and screenshot tests are
 * stable, and the images are our own work (no third-party image licensing). Served as JPEG through
 * the normal Coil → OkHttp path, so image caching is exercised end to end.
 */
internal object ArtworkRenderer {

    enum class Kind(val width: Int, val height: Int) { POSTER(400, 600), BACKDROP(960, 540), STILL(480, 270) }

    private val palettes = listOf(
        intArrayOf(0xFF2B0F0A.toInt(), 0xFFC4501A.toInt(), 0xFFFFB067.toInt()),
        intArrayOf(0xFF0B1A2B.toInt(), 0xFF1F6F8B.toInt(), 0xFF9AD1D4.toInt()),
        intArrayOf(0xFF1A0B2B.toInt(), 0xFF6B2FA3.toInt(), 0xFFE0A3FF.toInt()),
        intArrayOf(0xFF0E1F14.toInt(), 0xFF2E7D4F.toInt(), 0xFFB5E3A1.toInt()),
        intArrayOf(0xFF2B2410.toInt(), 0xFFB08A1E.toInt(), 0xFFFFE08A.toInt()),
        intArrayOf(0xFF2B0B17.toInt(), 0xFFA3274F.toInt(), 0xFFFF9EB8.toInt()),
        intArrayOf(0xFF101317.toInt(), 0xFF3B4A5C.toInt(), 0xFFC9D4E0.toInt()),
    )

    fun render(kind: Kind, id: String, title: String, subtitle: String?): ByteArray {
        val rng = Random(id.hashCode())
        val pal = palettes[(id.hashCode() and Int.MAX_VALUE) % palettes.size]
        val bmp = Bitmap.createBitmap(kind.width, kind.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val w = kind.width.toFloat()
        val h = kind.height.toFloat()

        c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, w * 0.3f, h, pal[0], pal[1], Shader.TileMode.CLAMP) })
        // Soft glowing orbs.
        repeat(3) {
            val cx = rng.nextFloat() * w
            val cy = rng.nextFloat() * h * 0.8f
            val r = (0.25f + rng.nextFloat() * 0.35f) * maxOf(w, h)
            c.drawCircle(
                cx,
                cy,
                r,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(cx, cy, r, withAlpha(pal[2], 150), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                },
            )
        }
        // Diagonal light streaks.
        val streak = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(pal[2], 40)
            strokeWidth = w * 0.02f
            maskFilter = BlurMaskFilter(w * 0.01f, BlurMaskFilter.Blur.NORMAL)
        }
        repeat(5) {
            val x = rng.nextFloat() * w
            c.drawLine(x, 0f, x - h * 0.6f, h, streak)
        }
        // Bottom scrim for legible type.
        c.drawRect(
            0f,
            h * 0.45f,
            w,
            h,
            Paint().apply {
                shader = LinearGradient(0f, h * 0.45f, 0f, h, Color.TRANSPARENT, 0xE6000000.toInt(), Shader.TileMode.CLAMP)
            },
        )

        val pad = w * 0.07f
        val titleSize = when (kind) {
            Kind.POSTER -> w * 0.12f
            Kind.BACKDROP -> h * 0.11f
            Kind.STILL -> h * 0.12f
        }
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = titleSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.02f
        }
        val layout = StaticLayout.Builder.obtain(title.uppercase(), 0, title.length, tp, (w - pad * 2).toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(3)
            .setLineSpacing(0f, 0.92f)
            .build()
        val subSize = titleSize * 0.38f
        val textBlockHeight = layout.height + if (subtitle != null) subSize * 1.6f else 0f
        c.save()
        c.translate(pad, h - pad - textBlockHeight)
        layout.draw(c)
        c.restore()
        if (subtitle != null) {
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = pal[2]
                textSize = subSize
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                letterSpacing = 0.12f
            }
            c.drawText(subtitle.uppercase(), pad, h - pad, sp)
        }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
        bmp.recycle()
        return out.toByteArray()
    }

    private fun withAlpha(color: Int, alpha: Int) = (color and 0x00FFFFFF) or (alpha shl 24)
}
