@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.amine.nialauncher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.BatteryManager
import android.os.Process
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/* ======================= Fonts (all SIL Open Font License) ======================= */
private fun vf(res: Int) = FontFamily(
    Font(res, FontWeight.Black, variationSettings = FontVariation.Settings(FontVariation.weight(900))),
    Font(res, FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800))),
    Font(res, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    Font(res, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(res, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
)
val Montserrat = vf(R.font.montserrat)
val POSTER_FONTS: List<Pair<String, FontFamily>> = listOf(
    "Montserrat" to Montserrat,
    "Bebas Neue" to FontFamily(Font(R.font.bebas)),
    "Anton" to FontFamily(Font(R.font.anton)),
    "Oswald" to vf(R.font.oswald),
    "Playfair" to vf(R.font.playfair),
    "Space Grotesk" to vf(R.font.spacegrotesk),
    "Pacifico" to FontFamily(Font(R.font.pacifico)),
    "Dancing" to vf(R.font.dancing),
    "Système" to FontFamily.SansSerif,
    "Serif" to FontFamily.Serif,
    "Mono" to FontFamily.Monospace,
)
fun pFont(i: Int) = POSTER_FONTS[i.coerceIn(0, POSTER_FONTS.size - 1)].second

val COLORS = listOf(0xFF1A1A1A, 0xFFFFFFFF, 0xFF8A8A8A, 0xFFF3F3F3, 0xFFFFC107, 0xFFFF7043, 0xFFFF5252, 0xFFFF80AB,
    0xFFE040FB, 0xFF7C4DFF, 0xFF448AFF, 0xFF00E5FF, 0xFF1DE9B6, 0xFF69F0AE, 0xFFC8A27A, 0xFF5D4037).map { it.toInt() }

/* ======================= Theme config ======================= */
data class PosterCfg(
    val bg: String, val shade: Int,
    val title: String, val titleFont: Int, val titleSize: Int, val titleColor: Int,
    val infoColor: Int, val infoSize: Int,
    val mainFont: Int, val mainSize: Int, val mainColor: Int, val homeMain: Int, val lockMain: Int,
    val iconColor: Int, val iconSize: Int, val showDock: Boolean, val showPill: Boolean, val pillColor: Int,
    val en: Boolean, val lockSame: Boolean,
)
// homeMain/lockMain: 0 = salutation, 1 = grande heure, 2 = les deux
fun posterCfg(p: SharedPreferences) = PosterCfg(
    p.getString("pz_bg", "mountain")!!, p.getInt("pz_shade", 0),
    p.getString("pz_title", "")!!, p.getInt("pz_tfont", 0), p.getInt("pz_tsize", 50), p.getInt("pz_tcolor", 0xFF1A1A1A.toInt()),
    p.getInt("pz_icolor", 0xFF1A1A1A.toInt()), p.getInt("pz_isize", 11),
    p.getInt("pz_mfont", 0), p.getInt("pz_msize", 38), p.getInt("pz_mcolor", 0xFFFFFFFF.toInt()), p.getInt("pz_hmain", 0), p.getInt("pz_lmain", 1),
    p.getInt("pz_iccolor", 0xFFFFFFFF.toInt()), p.getInt("pz_icsize", 34), p.getBoolean("pz_dock", true), p.getBoolean("pz_pill", true), p.getInt("pz_pillcolor", 0xFFF3F3F3.toInt()),
    p.getBoolean("poster_en", false), p.getBoolean("pz_lock", true),
)

data class PosterPreset(val name: String, val bg: String, val title: String, val tFont: Int, val tColor: Int, val iColor: Int,
                        val mFont: Int, val mColor: Int, val mSize: Int, val tSize: Int, val icColor: Int, val pill: Int, val shade: Int = 0, val lockMain: Int = 1)
val POSTER_PRESETS = listOf(
    PosterPreset("Montagne ⛰", "mountain", "", 0, 0xFF1A1A1A.toInt(), 0xFF1A1A1A.toInt(), 0, 0xFFFFFFFF.toInt(), 38, 50, 0xFFFFFFFF.toInt(), 0xFFF3F3F3.toInt()),
    PosterPreset("Nuit étoilée 🌙", "night", "", 1, 0xFFFFFFFF.toInt(), 0xFFB0BEC5.toInt(), 1, 0xFFFFFFFF.toInt(), 54, 64, 0xFFFFFFFF.toInt(), 0xFF263238.toInt()),
    PosterPreset("Dunes 🏜", "dunes", "", 4, 0xFF3E2723.toInt(), 0xFF5D4037.toInt(), 4, 0xFFFFF8E1.toInt(), 40, 48, 0xFFFFF8E1.toInt(), 0xFFFFF8E1.toInt()),
    PosterPreset("Océan 🌊", "ocean", "", 3, 0xFFFFFFFF.toInt(), 0xFFE0F7FA.toInt(), 3, 0xFFFFFFFF.toInt(), 44, 56, 0xFFFFFFFF.toInt(), 0xFFE0F7FA.toInt()),
    PosterPreset("Minimal noir ⚫", "black", "", 2, 0xFFFFFFFF.toInt(), 0xFF9E9E9E.toInt(), 2, 0xFFFFFFFF.toInt(), 46, 58, 0xFFFFFFFF.toInt(), 0xFF212121.toInt()),
    PosterPreset("Pastel 🌸", "pastel", "", 6, 0xFF4A148C.toInt(), 0xFF6A1B9A.toInt(), 6, 0xFF4A148C.toInt(), 40, 44, 0xFF4A148C.toInt(), 0xFFFFFFFF.toInt()),
    PosterPreset("Néon 🌃", "neon", "", 5, 0xFF00E5FF.toInt(), 0xFFE040FB.toInt(), 5, 0xFF00E5FF.toInt(), 42, 50, 0xFF00E5FF.toInt(), 0xFF1A0033.toInt()),
    PosterPreset("Forêt 🌲", "forest", "", 3, 0xFFE8F5E9.toInt(), 0xFFC8E6C9.toInt(), 3, 0xFFFFFFFF.toInt(), 42, 54, 0xFFFFFFFF.toInt(), 0xFFE8F5E9.toInt()),
)
val BG_NAMES = listOf("mountain" to "Montagne", "night" to "Nuit étoilée", "dunes" to "Dunes", "ocean" to "Océan", "forest" to "Forêt",
    "pastel" to "Pastel", "neon" to "Néon", "black" to "Noir")

fun applyPreset(p: SharedPreferences, pr: PosterPreset) {
    p.edit().putString("pz_bg", pr.bg).putString("pz_title", pr.title).putInt("pz_tfont", pr.tFont).putInt("pz_tcolor", pr.tColor)
        .putInt("pz_icolor", pr.iColor).putInt("pz_mfont", pr.mFont).putInt("pz_mcolor", pr.mColor).putInt("pz_msize", pr.mSize)
        .putInt("pz_tsize", pr.tSize).putInt("pz_iccolor", pr.icColor).putInt("pz_pillcolor", pr.pill).putInt("pz_shade", pr.shade)
        .putInt("pz_lmain", pr.lockMain).putInt("layout", 1).apply()
}

/* ======================= Backgrounds ======================= */
object BgCache { val map = HashMap<String, Bitmap>() }

fun posterBitmap(ctx: Context, key: String): Bitmap? {
    BgCache.map[key]?.let { return it }
    val bmp = try {
        if (key == "file") {
            val f = File(ctx.filesDir, "poster_bg.jpg"); if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
        } else makeScene(ctx, key)
    } catch (_: Throwable) { null }
    if (bmp != null) BgCache.map[key] = bmp
    return bmp
}

fun makeScene(ctx: Context, kind: String): Bitmap {
    val dm = ctx.resources.displayMetrics
    val w = (dm.widthPixels.coerceAtLeast(720) / 1.5f); val h = (dm.heightPixels.coerceAtLeast(1280) / 1.5f) // smaller = faster, still sharp after scaling
    val b = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888); val c = Canvas(b)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    fun grad(vararg cols: Long, y0: Float = 0f, y1: Float = h) { p.shader = LinearGradient(0f, y0, 0f, y1, cols.map { it.toInt() }.toIntArray(), null, Shader.TileMode.CLAMP); c.drawRect(0f, y0, w, h, p); p.shader = null }
    fun blobs(n: Int, y: Float, spread: Float, col: Int, minR: Float, maxR: Float, seed: Long, blur: Float) {
        val q = Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL) }
        val r = java.util.Random(seed)
        repeat(n) { q.color = col; q.alpha = 120 + r.nextInt(120); c.drawCircle(r.nextFloat() * w * 1.1f - w * .05f, y + r.nextFloat() * spread, minR + r.nextFloat() * (maxR - minR), q) }
    }
    when (kind) {
        "night" -> {
            grad(0xFF050816, 0xFF0D1B3D, 0xFF1B2A55)
            val r = java.util.Random(3); val s = Paint(Paint.ANTI_ALIAS_FLAG)
            repeat(260) { s.color = android.graphics.Color.argb(80 + r.nextInt(175), 255, 255, 255); c.drawCircle(r.nextFloat() * w, r.nextFloat() * h * .7f, r.nextFloat() * 1.8f + .3f, s) }
            p.maskFilter = BlurMaskFilter(w * .06f, BlurMaskFilter.Blur.NORMAL); p.color = 0x55FFF8E1; c.drawCircle(w * .72f, h * .22f, w * .12f, p); p.maskFilter = null
            p.color = 0xFFFFF8E1.toInt(); c.drawCircle(w * .72f, h * .22f, w * .07f, p)
            val hill = Path().apply { moveTo(0f, h * .72f); cubicTo(w * .3f, h * .62f, w * .6f, h * .78f, w, h * .66f); lineTo(w, h); lineTo(0f, h); close() }
            p.color = 0xFF070B18.toInt(); c.drawPath(hill, p)
        }
        "dunes" -> {
            grad(0xFFFFE0B2, 0xFFFFB74D, 0xFFE65100)
            p.color = 0xFFFFF3E0.toInt(); c.drawCircle(w * .5f, h * .42f, w * .16f, p)
            val cols = listOf(0xFFD84315, 0xFFBF360C, 0xFF8D2A0B, 0xFF5D1A06)
            cols.forEachIndexed { i, col ->
                val y = h * (.5f + i * .1f)
                val d = Path().apply { moveTo(0f, y + 40f); cubicTo(w * .25f, y - 60f, w * .55f, y + 80f, w, y - 10f); lineTo(w, h); lineTo(0f, h); close() }
                p.color = col.toInt(); c.drawPath(d, p)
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
        "pastel" -> {
            grad(0xFFFCE4EC, 0xFFF3E5F5, 0xFFE1F5FE)
            blobs(6, h * .2f, h * .6f, 0xFFF8BBD0.toInt(), w * .2f, w * .35f, 2, w * .12f)
            blobs(5, h * .3f, h * .5f, 0xFFD1C4E9.toInt(), w * .2f, w * .3f, 9, w * .12f)
        }
        "neon" -> {
            grad(0xFF0B0014, 0xFF1A0033, 0xFF000000)
            p.shader = RadialGradient(w * .5f, h * .45f, w * .6f, intArrayOf(0x88E040FB.toInt(), 0x0000E5FF), null, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w, h, p); p.shader = null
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
            p.color = 0xFFEDE6E2.toInt(); c.drawPath(Path().apply { moveTo(peakX, peakY); lineTo(w * .495f, h * .352f); lineTo(w * .515f, h * .35f); lineTo(w * .54f, h * .356f); close() }, p)
            blobs(46, h * .445f, h * .075f, 0xFFF8F8FA.toInt(), w * .05f, w * .14f, 7, w * .05f)
            p.shader = LinearGradient(0f, h * .50f, 0f, h * .64f, intArrayOf(0x001C1C1E, 0xFF1C1C1E.toInt()), null, Shader.TileMode.CLAMP); c.drawRect(0f, h * .50f, w, h, p)
        }
    }
    return b
}

fun greeting(en: Boolean): String {
    val hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return if (en) when (hr) { in 5..11 -> "Good\nMorning"; in 12..17 -> "Good\nAfternoon"; in 18..21 -> "Good\nEvening"; else -> "Good\nNight" }
    else when (hr) { in 5..11 -> "Bonne\nMatinée"; in 12..17 -> "Bon\nAprès-midi"; in 18..21 -> "Bonne\nSoirée"; else -> "Bonne\nNuit" }
}

fun weatherWords(code: Int, en: Boolean): String = if (en) when (code) {
    0 -> "clear sky"; 1, 2 -> "partly cloudy"; 3 -> "overcast"; 45, 48 -> "fog"; in 51..57 -> "drizzle"; in 61..67 -> "rain"
    in 71..77 -> "snow"; in 80..82 -> "showers"; in 95..99 -> "storm"; else -> "" }
else when (code) {
    0 -> "ciel dégagé"; 1, 2 -> "peu nuageux"; 3 -> "couvert"; 45, 48 -> "brouillard"; in 51..57 -> "bruine"; in 61..67 -> "pluie"
    in 71..77 -> "neige"; in 80..82 -> "averses"; in 95..99 -> "orage"; else -> "" }

/* ======================= Poster screen (home + lock) ======================= */
@Composable
fun PosterScreen(lock: Boolean, apps: List<App> = emptyList(), favApps: List<App> = emptyList(), onOpen: (App) -> Unit = {},
                 onUp: () -> Unit = {}, onSearch: () -> Unit = {}, onDouble: () -> Unit = {}, onLong: () -> Unit = {}, onDown: () -> Unit = {}) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    val tick = NiaState.tick.intValue
    val cfg = remember(tick) { posterCfg(p) }
    val en = cfg.en
    val title = cfg.title.ifBlank { if (en) "WELCOME" else "BIENVENUE" }
    val tc = Color(cfg.titleColor); val ic = Color(cfg.infoColor); val mc = Color(cfg.mainColor)
    val bg by produceState<ImageBitmap?>(BgCache.map[cfg.bg]?.asImageBitmap(), cfg.bg, tick) {
        value = withContext(Dispatchers.Default) { posterBitmap(ctx, cfg.bg)?.asImageBitmap() }
    }
    var now by remember { mutableStateOf(Date()) }
    var bat by remember { mutableIntStateOf(0) }
    var temp by remember { mutableStateOf(if (p.contains("w_temp")) p.getInt("w_temp", 0) else null) }
    var code by remember { mutableIntStateOf(p.getInt("w_code", 0)) }
    val city = remember(tick) { p.getString("w_city", "") ?: "" }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            bat = try { ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { it.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / it.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1) } ?: 0 } catch (_: Throwable) { 0 }
            delay(1000L * (60 - Calendar.getInstance().get(Calendar.SECOND)).coerceAtLeast(1))
        }
    }
    LaunchedEffect(tick) {
        val lat = p.getFloat("w_lat", 999f); val lon = p.getFloat("w_lon", 999f)
        if (lat > 900f) return@LaunchedEffect
        while (true) {
            withContext(Dispatchers.IO) { Weather.now(lat.toDouble(), lon.toDouble()) }?.let { temp = it.first; code = it.second; p.edit().putInt("w_temp", it.first).putInt("w_code", it.second).apply() }
            delay(30 * 60_000L)
        }
    }
    val dock = remember(apps, favApps) {
        val defaults = listOf("com.google.android.youtube", "com.whatsapp", "com.android.vending", "com.android.chrome", "com.instagram.android", "com.android.settings", "com.coloros.camera", "com.oplus.camera")
        (favApps + defaults.mapNotNull { d -> apps.firstOrNull { it.pkg == d } }).distinctBy { it.pkg }.take(6)
    }
    val monoIcons by produceState(emptyMap<String, ImageBitmap>(), dock) {
        value = withContext(Dispatchers.IO) {
            val la = ctx.getSystemService(LauncherApps::class.java)
            dock.mapNotNull { a -> try { la.resolveActivity(Intent().setComponent(ComponentName(a.pkg, a.cls)), Process.myUserHandle())?.getIcon(0)?.let { d -> monoIcon(d)?.asImageBitmap()?.let { a.key to it } } } catch (_: Throwable) { null } }.toMap()
        }
    }
    val loc = if (en) Locale.ENGLISH else Locale.FRANCE
    val day = SimpleDateFormat("EEEE", loc).format(now).replaceFirstChar { it.uppercase() }
    val date = SimpleDateFormat("d MMMM", loc).format(now)
    val time = SimpleDateFormat("HH:mm", Locale.FRANCE).format(now)
    val main = if (lock) cfg.lockMain else cfg.homeMain
    var drag by remember { mutableFloatStateOf(0f) }

    Box(Modifier.fillMaxSize().background(Color.Black)
        .pointerInput(lock) { detectTapGestures(onDoubleTap = { onDouble() }, onLongPress = { onLong() }) }
        .pointerInput(lock) { detectVerticalDragGestures(onDragEnd = { if (drag < -120f) onUp() else if (drag > 160f) onDown(); drag = 0f }) { _, d -> drag += d } }) {
        bg?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (cfg.shade > 0) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = cfg.shade / 100f)))))
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 26.dp)) {
            Spacer(Modifier.height(22.dp))
            Text(title, fontFamily = pFont(cfg.titleFont), fontWeight = FontWeight.Black, fontSize = cfg.titleSize.sp, lineHeight = (cfg.titleSize * 1.05f).sp, color = tc, maxLines = 2)
            Box(Modifier.padding(top = 2.dp).size(8.dp, 5.dp).background(tc))
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    val f = pFont(cfg.titleFont).takeIf { cfg.titleFont != 6 && cfg.titleFont != 7 } ?: Montserrat
                    Text(if (en) "It's $day" else "C'est $day", fontFamily = f, fontSize = cfg.infoSize.sp, color = ic)
                    if (temp != null) Text("${weatherWords(code, en)} ${temp}°C", fontFamily = f, fontSize = cfg.infoSize.sp, color = ic)
                    if (city.isNotBlank()) Text(city, fontFamily = f, fontSize = cfg.infoSize.sp, color = ic)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("$bat%", fontFamily = Montserrat, fontWeight = FontWeight.ExtraBold, fontSize = (cfg.infoSize * 2.2f).sp, color = ic)
                    Box(Modifier.padding(top = 4.dp).width(56.dp).height(3.dp).background(ic.copy(alpha = .25f))) { Box(Modifier.fillMaxHeight().fillMaxWidth(bat / 100f).background(ic)) }
                }
            }
            Spacer(Modifier.weight(1f))
            val mf = pFont(cfg.mainFont)
            if (main == 1 || main == 2) {
                Text(time, fontFamily = mf, fontWeight = FontWeight.Black, fontSize = (cfg.mainSize * (if (main == 1) 2.2f else 1.6f)).sp,
                    lineHeight = (cfg.mainSize * 2.2f).sp, color = mc, modifier = Modifier.align(Alignment.End))
                if (main == 1) Text("$day $date", fontFamily = mf, fontWeight = FontWeight.Bold, fontSize = (cfg.mainSize * .42f).sp, color = mc.copy(alpha = .9f), modifier = Modifier.align(Alignment.End))
            }
            if (main == 0 || main == 2) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.Bottom) {
                Column(Modifier.padding(end = 12.dp, bottom = 10.dp), horizontalAlignment = Alignment.End) {
                    Text(day, fontFamily = Montserrat, fontSize = 9.sp, color = mc.copy(alpha = .85f))
                    Text(date, fontFamily = Montserrat, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = mc)
                }
                Text(greeting(en), fontFamily = mf, fontWeight = FontWeight.Black, fontSize = cfg.mainSize.sp, lineHeight = cfg.mainSize.sp, color = mc, textAlign = TextAlign.End)
                if (main == 0) Text(time, fontFamily = Montserrat, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = mc, modifier = Modifier.align(Alignment.Top).padding(start = 6.dp, top = 14.dp))
            }
            Box(Modifier.align(Alignment.End).padding(top = 8.dp).size(20.dp, 3.dp).background(mc))
            Spacer(Modifier.height(28.dp))
            if (!lock && cfg.showDock) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    dock.forEach { a ->
                        Box(Modifier.size((cfg.iconSize + 10).dp).clip(CircleShape).clickable { onOpen(a) }, contentAlignment = Alignment.Center) {
                            val m = monoIcons[a.key]
                            if (m != null) Image(m, a.label, Modifier.size(cfg.iconSize.dp), colorFilter = ColorFilter.tint(Color(cfg.iconColor)))
                            else a.icon?.let { Image(it, a.label, Modifier.size(cfg.iconSize.dp)) }
                        }
                    }
                }
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).size(18.dp, 3.dp).clip(CircleShape).background(Color(cfg.iconColor).copy(alpha = .6f)))
                Spacer(Modifier.height(14.dp))
            }
            if (lock) Text(if (en) "︿\nSwipe up to unlock" else "︿\nGlisse vers le haut", color = mc.copy(alpha = .8f), fontSize = 13.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp))
            if (cfg.showPill) PosterPill(en, Color(cfg.pillColor), lock, onSearch)
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
fun PosterPill(en: Boolean, bgColor: Color, lock: Boolean, onSearch: () -> Unit) {
    val ctx = LocalContext.current
    var ctrl by remember { mutableStateOf<MediaController?>(null) }
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            try {
                if (NotifService.enabled(ctx)) {
                    val l = ctx.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(ctx, NotifService::class.java))
                    val c = l.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                    ctrl = c; title = c?.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: ""
                    artist = c?.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""; playing = c != null
                }
            } catch (_: Throwable) {}
            delay(2000)
        }
    }
    if (lock && !(playing && title.isNotBlank())) return
    val fg = if (bgColor.lum() > .5f) Color(0xFF1A1A1A) else Color.White
    Row(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(50)).background(bgColor).clickable {
        if (playing) ctrl?.sessionActivity?.let { sendPI(ctx, it) } else onSearch()
    }.padding(start = 8.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (playing && title.isNotBlank()) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(fg), contentAlignment = Alignment.Center) { Text("♫", color = bgColor, fontSize = 16.sp) }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(artist.ifBlank { if (en) "Music" else "Musique" }, fontFamily = Montserrat, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = fg, maxLines = 1)
                Text(title, fontFamily = Montserrat, fontSize = 11.sp, color = fg.copy(alpha = .7f), maxLines = 1)
            }
            Text("⏮", fontSize = 18.sp, color = fg, modifier = Modifier.clickable { ctrl?.transportControls?.skipToPrevious() }.padding(6.dp))
            Text("⏸", fontSize = 18.sp, color = fg, modifier = Modifier.clickable { ctrl?.transportControls?.pause() }.padding(6.dp))
            Text("⏭", fontSize = 18.sp, color = fg, modifier = Modifier.clickable { ctrl?.transportControls?.skipToNext() }.padding(6.dp))
        } else {
            Text(if (en) "Search Now" else "Rechercher", fontFamily = Montserrat, fontSize = 13.sp, color = fg.copy(alpha = .75f), modifier = Modifier.weight(1f).padding(start = 14.dp))
            Box(Modifier.size(40.dp).clip(CircleShape).background(fg), contentAlignment = Alignment.Center) { Text("→", color = bgColor, fontSize = 18.sp) }
        }
    }
}

fun Color.lum(): Float = (0.299f * red + 0.587f * green + 0.114f * blue)

/* ======================= Theme editor ======================= */
@Composable
fun PosterEditor(th: NiaTheme, act: MainActivity, onPreview: () -> Unit) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    val scope = rememberCoroutineScope()
    var v by remember { mutableIntStateOf(0) }
    val cfg = remember(v, NiaState.tick.intValue) { posterCfg(p) }
    fun put(f: SharedPreferences.Editor.() -> Unit) { p.edit().apply(f).apply(); v++; NiaState.bump() }
    @Composable fun Label(t: String) = Text(t, color = Color(0xFFBBBBBB), fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
    @Composable fun ColorRow(sel: Int, onPick: (Int) -> Unit) = FlowRow {
        COLORS.forEach { c -> Box(Modifier.padding(end = 7.dp, bottom = 7.dp).size(30.dp).clip(CircleShape).background(Color(c))
            .border(if (c == sel) 3.dp else 1.dp, if (c == sel) th.accent else Color(0x55FFFFFF), CircleShape).clickable { onPick(c) }) }
    }
    @Composable fun SizeSlider(value: Int, range: IntRange, onSet: (Int) -> Unit) {
        var x by remember(value) { mutableFloatStateOf(value.toFloat()) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Slider(x, { x = it }, valueRange = range.first.toFloat()..range.last.toFloat(), onValueChangeFinished = { onSet(x.toInt()) }, modifier = Modifier.weight(1f))
            Text("${x.toInt()}", color = Color.White, modifier = Modifier.width(36.dp), textAlign = TextAlign.End)
        }
    }
    @Composable fun FontRow(sel: Int, onPick: (Int) -> Unit) = FlowRow {
        POSTER_FONTS.forEachIndexed { i, (n, f) ->
            Surface(onClick = { onPick(i) }, shape = RoundedCornerShape(14.dp), color = if (i == sel) th.accent else Color(0x33FFFFFF), modifier = Modifier.padding(end = 8.dp, bottom = 8.dp)) {
                Text(n, fontFamily = f, color = if (i == sel) Color.Black else Color.White, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp), fontSize = 15.sp)
            }
        }
    }

    Section("THÈMES AFFICHE (ACCUEIL + VERROUILLAGE)", th)
    key(v) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Accueil en mode Affiche", color = Color.White, modifier = Modifier.weight(1f))
            Switch(p.getInt("layout", 0) == 1, { put { putInt("layout", if (it) 1 else 0) } })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Même thème sur l'écran de verrouillage", color = Color.White, modifier = Modifier.weight(1f))
            Switch(cfg.lockSame, { put { putBoolean("pz_lock", it) } })
        }
    }
    LockSetup(th, act)
    Text("Choisis un thème, puis personnalise tout en dessous :", color = Color(0xFF999999), fontSize = 12.sp)
    FlowRow {
        POSTER_PRESETS.forEach { pr ->
            Column(Modifier.padding(end = 10.dp, bottom = 10.dp).clickable {
                applyPreset(p, pr); v++; NiaState.bump()
                Toast.makeText(ctx, "Thème ${pr.name} appliqué ✔", Toast.LENGTH_SHORT).show()
            }, horizontalAlignment = Alignment.CenterHorizontally) {
                val img by produceState<ImageBitmap?>(null, pr.bg) { value = withContext(Dispatchers.Default) { posterBitmap(ctx, pr.bg)?.asImageBitmap() } }
                Box(Modifier.size(78.dp, 140.dp).clip(RoundedCornerShape(14.dp)).background(Color.DarkGray)
                    .border(if (cfg.bg == pr.bg) 3.dp else 0.dp, th.accent, RoundedCornerShape(14.dp))) {
                    img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    Text(if (cfg.en) "HELLO" else "SALUT", fontFamily = pFont(pr.tFont), fontWeight = FontWeight.Black, color = Color(pr.tColor), fontSize = 14.sp, modifier = Modifier.padding(6.dp))
                    Text("12:34", fontFamily = pFont(pr.mFont), fontWeight = FontWeight.Black, color = Color(pr.mColor), fontSize = 16.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp))
                }
                Text(pr.name, color = Color.White, fontSize = 11.sp)
            }
        }
    }
    ActionRow("👁 Voir l'accueil") { onPreview() }
    ActionRow("🔒 Voir l'écran de verrouillage") { NiaLock.show(ctx) }

    Label("🖼 Image d'arrière-plan")
    FlowRow { BG_NAMES.forEach { (k, n) -> Chip(n, cfg.bg == k, th) { put { putString("pz_bg", k) } } } ; Chip("📷 Ma photo", cfg.bg == "file", th) { act.pickPosterBg() } }
    ActionRow("📷 Choisir une photo de la galerie") { act.pickPosterBg() }
    Label("Assombrir le bas de l'image")
    SizeSlider(cfg.shade, 0..90) { put { putInt("pz_shade", it) } }
    ActionRow("🖥 Utiliser aussi comme fond d'écran du système") {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { try { android.app.WallpaperManager.getInstance(ctx).setBitmap(posterBitmap(ctx, cfg.bg), null, true, 3); true } catch (_: Throwable) { false } }
            Toast.makeText(ctx, if (ok) "Fond d'écran appliqué ✔" else "Échec", Toast.LENGTH_SHORT).show()
        }
    }

    Label("✍ Titre (laisse vide pour BIENVENUE / WELCOME)")
    var title by remember { mutableStateOf(cfg.title) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextField(title, { title = it }, singleLine = true, placeholder = { Text("ex. AMINE, HELLO, SALAM…") }, modifier = Modifier.weight(1f))
        TextButton({ put { putString("pz_title", title.trim()) } }) { Text("OK") }
    }
    Label("Police du titre"); FontRow(cfg.titleFont) { put { putInt("pz_tfont", it) } }
    Label("Taille du titre"); SizeSlider(cfg.titleSize, 20..90) { put { putInt("pz_tsize", it) } }
    Label("Couleur du titre"); ColorRow(cfg.titleColor) { put { putInt("pz_tcolor", it) } }
    Label("Couleur des infos (jour, météo, batterie)"); ColorRow(cfg.infoColor) { put { putInt("pz_icolor", it) } }
    Label("Taille des infos"); SizeSlider(cfg.infoSize, 8..20) { put { putInt("pz_isize", it) } }

    Label("🕒 Horloge sur l'ACCUEIL")
    key(v) { FlowRow { listOf("Salutation", "Grande heure", "Les deux").forEachIndexed { i, n -> Chip(n, cfg.homeMain == i, th) { put { putInt("pz_hmain", i) } } } } }
    Label("🕒 Horloge sur l'ÉCRAN DE VERROUILLAGE")
    key(v) { FlowRow { listOf("Salutation", "Grande heure", "Les deux").forEachIndexed { i, n -> Chip(n, cfg.lockMain == i, th) { put { putInt("pz_lmain", i) } } } } }
    Label("Police de l'horloge / salutation"); FontRow(cfg.mainFont) { put { putInt("pz_mfont", it) } }
    Label("Taille de l'horloge / salutation"); SizeSlider(cfg.mainSize, 20..80) { put { putInt("pz_msize", it) } }
    Label("Couleur de l'horloge / salutation"); ColorRow(cfg.mainColor) { put { putInt("pz_mcolor", it) } }

    Label("📱 Icônes du bas")
    key(v) { Row(verticalAlignment = Alignment.CenterVertically) { Text("Afficher les icônes", color = Color.White, modifier = Modifier.weight(1f)); Switch(cfg.showDock, { put { putBoolean("pz_dock", it) } }) } }
    Label("Taille des icônes"); SizeSlider(cfg.iconSize, 22..56) { put { putInt("pz_icsize", it) } }
    Label("Couleur des icônes"); ColorRow(cfg.iconColor) { put { putInt("pz_iccolor", it) } }
    Text("Les icônes du bas = tes 6 premiers favoris.", color = Color(0xFF999999), fontSize = 12.sp)

    Label("🔎 Barre de recherche / musique")
    key(v) { Row(verticalAlignment = Alignment.CenterVertically) { Text("Afficher la barre", color = Color.White, modifier = Modifier.weight(1f)); Switch(cfg.showPill, { put { putBoolean("pz_pill", it) } }) } }
    Label("Couleur de la barre"); ColorRow(cfg.pillColor) { put { putInt("pz_pillcolor", it) } }
    Label("Langue des textes")
    key(v) { FlowRow { Chip("Français", !cfg.en, th) { put { putBoolean("poster_en", false) } }; Chip("English", cfg.en, th) { put { putBoolean("poster_en", true) } } } }
    Text("Astuces : glisse vers le haut = toutes les apps · double-tap = verrouiller · appui long = réglages · ville météo : section « Au premier coup d'œil ».",
        color = Color(0xFF999999), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
}


/* ======================= Lock screen activation assistant ======================= */
fun openColorOs(ctx: Context, comps: List<Pair<String, String>>) {
    for ((pk, cl) in comps) {
        try { ctx.startActivity(Intent().setComponent(ComponentName(pk, cl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: Throwable) {}
    }
    safeStart(ctx, Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}")))
}

@Composable
fun LockSetup(th: NiaTheme, act: MainActivity) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    var r by remember { mutableIntStateOf(0) }
    // re-check every time the user comes back from a settings page
    LaunchedEffect(Unit) { while (true) { delay(1500); r++ } }
    val overlay = remember(r) { canOverlay(ctx) }
    val notifs = remember(r) { androidx.core.app.NotificationManagerCompat.from(ctx).areNotificationsEnabled() }
    val fsi = remember(r) { if (android.os.Build.VERSION.SDK_INT >= 34) ctx.getSystemService(android.app.NotificationManager::class.java).canUseFullScreenIntent() else true }
    val battery = remember(r) { try { ctx.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName) } catch (_: Throwable) { false } }
    val on = remember(r) { p.getBoolean("lockscreen", false) }
    val allOk = overlay && notifs && fsi && on

    @Composable fun Step(ok: Boolean?, label: String, onClick: () -> Unit) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x22FFFFFF)).clickable { onClick() }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(when (ok) { true -> "✅"; false -> "❌"; null -> "👉" }, fontSize = 18.sp)
            Spacer(Modifier.width(10.dp))
            Text(label, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
        }
    }
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(16.dp))
        .background(if (allOk) Color(0x2200C853) else Color(0x33FF5252)).padding(12.dp)) {
        Column {
            Text(if (allOk) "🔒 Écran de verrouillage Nia : ACTIF" else "🔒 Écran de verrouillage : à activer (touche chaque ligne ❌)",
                color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.padding(bottom = 8.dp))
            Step(overlay, "1. Autoriser « Afficher par-dessus les autres apps »") {
                safeStart(ctx, Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${ctx.packageName}")))
            }
            Step(notifs, "2. Autoriser les notifications") {
                if (android.os.Build.VERSION.SDK_INT >= 33) act.askNotifPermission()
                else safeStart(ctx, Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName))
            }
            if (android.os.Build.VERSION.SDK_INT >= 34) Step(fsi, "3. Autoriser les notifications plein écran") {
                safeStart(ctx, Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, android.net.Uri.parse("package:${ctx.packageName}")))
            }
            Step(battery, "4. Batterie : aucune restriction pour Nia") {
                @Suppress("BatteryLife")
                safeStart(ctx, Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:${ctx.packageName}")))
            }
            Step(null, "5. Oppo : autoriser le démarrage automatique") {
                openColorOs(ctx, listOf("com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
                    "com.oplus.safecenter" to "com.oplus.safecenter.startupapp.StartupAppListActivity",
                    "com.coloros.safecenter" to "com.coloros.privacypermissionsentry.PermissionTopActivity"))
            }
            Step(null, "6. Oppo : autoriser les « fenêtres pop-up » / « afficher sur l'écran de verrouillage »") {
                openColorOs(ctx, listOf("com.coloros.safecenter" to "com.coloros.safecenter.permission.floatwindow.FloatWindowListActivity",
                    "com.oplus.safecenter" to "com.oplus.safecenter.permission.floatwindow.FloatWindowListActivity",
                    "com.coloros.safecenter" to "com.coloros.safecenter.permission.PermissionManagerActivity"))
            }
            Step(on, if (on) "7. Écran de verrouillage Nia activé (toucher pour désactiver)" else "7. ACTIVER l'écran de verrouillage Nia") {
                if (!on && !overlay) { Toast.makeText(ctx, "Fais d'abord l'étape 1", Toast.LENGTH_SHORT).show(); return@Step }
                p.edit().putBoolean("lockscreen", !on).putBoolean("pz_lock", true).apply()
                if (!on) { NiaLock.start(ctx); Toast.makeText(ctx, "Activé ✔ Éteins puis rallume l'écran pour tester", Toast.LENGTH_LONG).show() } else NiaLock.stop(ctx)
                r++; NiaState.bump()
            }
            Text("Pour l'étape 6 : Paramètres → Applications → Nia Launcher → Autorisations → Autres autorisations → coche « Afficher sur l'écran de verrouillage » et « Fenêtres pop-up ».",
                color = Color(0xFFCCCCCC), fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
