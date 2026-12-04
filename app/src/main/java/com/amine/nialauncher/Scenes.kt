@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.amine.nialauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import java.io.File

/* ======================= Fonts (SIL Open Font License) ======================= */
private fun vf(res: Int) = FontFamily(
    Font(res, FontWeight.Black, variationSettings = FontVariation.Settings(FontVariation.weight(900))),
    Font(res, FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800))),
    Font(res, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    Font(res, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(res, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(res, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(res, FontWeight.Light, variationSettings = FontVariation.Settings(FontVariation.weight(300))),
    Font(res, FontWeight.ExtraLight, variationSettings = FontVariation.Settings(FontVariation.weight(200))),
    Font(res, FontWeight.Thin, variationSettings = FontVariation.Settings(FontVariation.weight(100))),
)
val SF = vf(R.font.inter)   // iPhone-like UI font
val CLOCK_FONTS: List<Pair<String, FontFamily>> = listOf(
    "Classique" to SF,
    "Arrondie" to vf(R.font.montserrat),
    "Condensée" to vf(R.font.oswald),
    "Affiche" to FontFamily(Font(R.font.bebas)),
    "Gras" to FontFamily(Font(R.font.anton)),
    "Élégante" to vf(R.font.playfair),
    "Moderne" to vf(R.font.spacegrotesk),
    "Manuscrite" to vf(R.font.dancing),
    "Rétro" to FontFamily(Font(R.font.pacifico)),
)
fun clockFont(i: Int) = CLOCK_FONTS[i.coerceIn(0, CLOCK_FONTS.size - 1)].second
val WEIGHTS = listOf(FontWeight.Thin, FontWeight.ExtraLight, FontWeight.Light, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold, FontWeight.Black)

/* ======================= Wallpapers ======================= */
val SCENES = listOf("ios" to "Liquid", "aurora" to "Aurore", "sunset" to "Couchant", "mountain" to "Montagne", "night" to "Nuit",
    "ocean" to "Océan", "dunes" to "Dunes", "forest" to "Forêt", "pastel" to "Pastel", "neon" to "Néon", "black" to "Noir")

object WallCache { val map = HashMap<String, Bitmap>() }

fun wallBitmap(ctx: Context, key: String): Bitmap? {
    WallCache.map[key]?.let { return it }
    val bmp = try {
        if (key.startsWith("file_")) { val f = File(ctx.filesDir, "wall_${key.removePrefix("file_")}.jpg"); if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null }
        else makeScene(ctx, key)
    } catch (_: Throwable) { null }
    if (bmp != null) WallCache.map[key] = bmp
    return bmp
}

fun makeScene(ctx: Context, kind: String): Bitmap {
    val dm = ctx.resources.displayMetrics
    val w = (dm.widthPixels.coerceAtLeast(720) / 1.5f); val h = (dm.heightPixels.coerceAtLeast(1280) / 1.5f)
    val b = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888); val c = Canvas(b)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    fun grad(vararg cols: Long, y0: Float = 0f, y1: Float = h) { p.shader = LinearGradient(0f, y0, 0f, y1, cols.map { it.toInt() }.toIntArray(), null, Shader.TileMode.CLAMP); c.drawRect(0f, y0, w, h, p); p.shader = null }
    fun glow(x: Float, y: Float, r: Float, col: Long) { p.shader = RadialGradient(x, y, r, intArrayOf(col.toInt(), (col and 0x00FFFFFF).toInt()), null, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w, h, p); p.shader = null }
    fun blobs(n: Int, y: Float, spread: Float, col: Int, minR: Float, maxR: Float, seed: Long, blur: Float) {
        val q = Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL) }
        val r = java.util.Random(seed)
        repeat(n) { q.color = col; q.alpha = 120 + r.nextInt(120); c.drawCircle(r.nextFloat() * w * 1.1f - w * .05f, y + r.nextFloat() * spread, minR + r.nextFloat() * (maxR - minR), q) }
    }
    when (kind) {
        "ios" -> { grad(0xFF0B1E4A, 0xFF1A0F3D, 0xFF05060F); glow(w * .2f, h * .25f, w * .9f, 0xCC2F6BFF); glow(w * .9f, h * .45f, w * .8f, 0xBBB14CFF); glow(w * .4f, h * .85f, w * .9f, 0xAA00C6FF) }
        "aurora" -> { grad(0xFF02111B, 0xFF062A2E, 0xFF000000); glow(w * .3f, h * .3f, w, 0xAA00FFA3); glow(w * .8f, h * .2f, w * .7f, 0x997B2FFF); glow(w * .5f, h * .7f, w * .8f, 0x6600B3FF) }
        "sunset" -> { grad(0xFF2B1055, 0xFFD53369, 0xFFFF9A44); glow(w * .5f, h * .62f, w * .5f, 0xCCFFE29F) }
        "night" -> {
            grad(0xFF050816, 0xFF0D1B3D, 0xFF1B2A55)
            val r = java.util.Random(3); val s = Paint(Paint.ANTI_ALIAS_FLAG)
            repeat(260) { s.color = android.graphics.Color.argb(80 + r.nextInt(175), 255, 255, 255); c.drawCircle(r.nextFloat() * w, r.nextFloat() * h * .7f, r.nextFloat() * 1.8f + .3f, s) }
            p.maskFilter = BlurMaskFilter(w * .06f, BlurMaskFilter.Blur.NORMAL); p.color = 0x55FFF8E1; c.drawCircle(w * .72f, h * .22f, w * .12f, p); p.maskFilter = null
            p.color = 0xFFFFF8E1.toInt(); c.drawCircle(w * .72f, h * .22f, w * .07f, p)
            p.color = 0xFF070B18.toInt(); c.drawPath(Path().apply { moveTo(0f, h * .72f); cubicTo(w * .3f, h * .62f, w * .6f, h * .78f, w, h * .66f); lineTo(w, h); lineTo(0f, h); close() }, p)
        }
        "dunes" -> {
            grad(0xFFFFE0B2, 0xFFFFB74D, 0xFFE65100)
            p.color = 0xFFFFF3E0.toInt(); c.drawCircle(w * .5f, h * .42f, w * .16f, p)
            listOf(0xFFD84315, 0xFFBF360C, 0xFF8D2A0B, 0xFF5D1A06).forEachIndexed { i, col ->
                val y = h * (.5f + i * .1f)
                p.color = col.toInt(); c.drawPath(Path().apply { moveTo(0f, y + 40f); cubicTo(w * .25f, y - 60f, w * .55f, y + 80f, w, y - 10f); lineTo(w, h); lineTo(0f, h); close() }, p)
            }
        }
        "ocean" -> {
            grad(0xFF81D4FA, 0xFF0288D1, 0xFF01579B, 0xFF002F6C)
            repeat(6) { i ->
                val y = h * (.45f + i * .09f)
                val wv = Path().apply { moveTo(0f, y); var x = 0f; while (x < w) { quadTo(x + w * .08f, y - 25f, x + w * .16f, y); x += w * .16f }; lineTo(w, h); lineTo(0f, h); close() }
                p.color = android.graphics.Color.argb(70 + i * 25, 0, 40 + i * 8, 90 + i * 10); c.drawPath(wv, p)
            }
        }
        "forest" -> {
            grad(0xFFCFD8DC, 0xFF90A4AE, 0xFF263238)
            val r = java.util.Random(11)
            listOf(0xFF78909C, 0xFF546E7A, 0xFF37474F, 0xFF1C2A20).forEachIndexed { layer, col ->
                p.color = col.toInt(); val base = h * (.5f + layer * .1f)
                var x = -20f
                while (x < w + 20f) { val th = h * (.08f + r.nextFloat() * .1f); val tw = w * (.05f + r.nextFloat() * .04f)
                    c.drawPath(Path().apply { moveTo(x, base); lineTo(x + tw / 2, base - th); lineTo(x + tw, base); close() }, p); x += tw * .7f }
                c.drawRect(0f, base, w, h, p)
            }
            blobs(30, h * .42f, h * .08f, 0xFFECEFF1.toInt(), w * .05f, w * .12f, 5, w * .05f)
        }
        "pastel" -> { grad(0xFFFCE4EC, 0xFFF3E5F5, 0xFFE1F5FE); blobs(6, h * .2f, h * .6f, 0xFFF8BBD0.toInt(), w * .2f, w * .35f, 2, w * .12f); blobs(5, h * .3f, h * .5f, 0xFFD1C4E9.toInt(), w * .2f, w * .3f, 9, w * .12f) }
        "neon" -> {
            grad(0xFF0B0014, 0xFF1A0033, 0xFF000000); glow(w * .5f, h * .45f, w * .6f, 0x88E040FB)
            val g = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x6600E5FF; strokeWidth = 1.5f }
            var y = h * .62f; var step = 6f; while (y < h) { c.drawLine(0f, y, w, y, g); y += step; step *= 1.25f }
            var x = -w; while (x < w * 2) { c.drawLine(w / 2, h * .62f, x, h, g); x += w / 8 }
        }
        "black" -> grad(0xFF000000, 0xFF0A0A0A, 0xFF111111)
        else -> { // mountain
            grad(0xFFF4F1F1, 0xFFE9E4E4, 0xFFD8D4D6, y1 = h * .55f)
            val peakX = w * .52f; val peakY = h * .335f; val base = h * .52f
            val m = Path().apply { moveTo(w * .12f, base); lineTo(w * .30f, h * .45f); lineTo(w * .38f, h * .41f); lineTo(w * .44f, h * .375f)
                lineTo(peakX, peakY); lineTo(w * .58f, h * .36f); lineTo(w * .63f, h * .385f); lineTo(w * .70f, h * .40f); lineTo(w * .80f, h * .45f); lineTo(w * .92f, base); close() }
            p.shader = LinearGradient(0f, peakY, 0f, base, intArrayOf(0xFF3A3A3F.toInt(), 0xFF1F1F23.toInt()), null, Shader.TileMode.CLAMP); c.drawPath(m, p)
            val lit = Path().apply { moveTo(peakX, peakY); lineTo(w * .44f, h * .375f); lineTo(w * .38f, h * .41f); lineTo(w * .30f, h * .45f); lineTo(w * .40f, h * .455f); lineTo(w * .47f, h * .42f); close() }
            p.shader = LinearGradient(w * .3f, peakY, peakX, h * .45f, intArrayOf(0xFFC89B7B.toInt(), 0xFF6E5A50.toInt()), null, Shader.TileMode.CLAMP); c.drawPath(lit, p); p.shader = null
            blobs(46, h * .445f, h * .075f, 0xFFF8F8FA.toInt(), w * .05f, w * .14f, 7, w * .05f)
            p.shader = LinearGradient(0f, h * .50f, 0f, h * .64f, intArrayOf(0x001C1C1E, 0xFF1C1C1E.toInt()), null, Shader.TileMode.CLAMP); c.drawRect(0f, h * .50f, w, h, p)
        }
    }
    return b
}
