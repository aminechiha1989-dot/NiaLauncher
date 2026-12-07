@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.amine.nialauncher

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/* ======================= Lock screen profiles (like the iOS lock screen gallery) ======================= */
data class LockProfile(
    val id: Long = System.currentTimeMillis(),
    val wall: String = "same", val filter: Int = 0, val align: Int = 1,
    val font: Int = 0, val weight: Int = 6, val color: Int = 0xFFFFFFFF.toInt(), val px: Int = 100,
    val top: Int = 0, val widgets: List<String> = listOf("weather", "battery"),
    val buttons: Boolean = true, val notifs: Boolean = true, val msg: String = "", val left: Boolean = false, val glow: Boolean = true,
    val style: Int = 0, val cx: Float = -1f, val cy: Float = -1f, val wpos: Int = 0, val note: String = "",
) {
    fun json(): JSONObject = JSONObject().put("id", id).put("wall", wall).put("filter", filter).put("align", align).put("font", font).put("weight", weight)
        .put("color", color).put("px", px).put("top", top).put("widgets", JSONArray(widgets)).put("buttons", buttons).put("notifs", notifs).put("msg", msg)
        .put("left", left).put("glow", glow).put("style", style).put("cx", cx.toDouble()).put("cy", cy.toDouble()).put("wpos", wpos).put("note", note)
    companion object {
        fun from(o: JSONObject) = LockProfile(o.optLong("id"), o.optString("wall", "same"), o.optInt("filter"), o.optInt("align", 1), o.optInt("font"), o.optInt("weight", 6),
            o.optInt("color", -1), o.optInt("px", 100), o.optInt("top"),
            o.optJSONArray("widgets")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
            o.optBoolean("buttons", true), o.optBoolean("notifs", true), o.optString("msg", ""), o.optBoolean("left", false), o.optBoolean("glow", true),
            o.optInt("style"), o.optDouble("cx", -1.0).toFloat(), o.optDouble("cy", -1.0).toFloat(), o.optInt("wpos"), o.optString("note", ""))
    }
}

val LOCK_FILTERS = listOf("Naturel", "Noir et blanc", "Sombre", "Flou", "Teinte", "Vif")
val LOCK_TOP = listOf("Date", "Météo", "Prochain rendez-vous", "Batterie", "Rien")
val LOCK_STYLES = listOf("Normale", "Étirée", "Live", "Verre dépoli", "Contour", "Empilée")
val LOCK_WIDGETS = listOf("weather" to "🌤 Météo", "battery" to "🔋 Batterie", "alarm" to "⏰ Réveil", "event" to "📅 Agenda", "date" to "📆 Date",
    "music" to "🎵 Musique", "torch" to "🔦 Lampe", "note" to "📝 Note")
fun wType(w: String) = w.substringBefore("@")
fun wSize(w: String) = if (w.endsWith("@M")) 2 else 1
fun wCells(l: List<String>) = l.sumOf { wSize(it) }

object Profiles {
    fun all(p: SharedPreferences): MutableList<LockProfile> {
        val raw = p.getString("lk_profiles", null)
        if (raw != null) try { val a = JSONArray(raw); return (0 until a.length()).map { LockProfile.from(a.getJSONObject(it)) }.toMutableList() } catch (_: Throwable) {}
        return mutableListOf(
            LockProfile(id = 1, wall = "same", font = 0, weight = 2, px = 112, left = true, cx = .07f, cy = .1f, widgets = listOf("weather@M", "battery", "date")),
            LockProfile(id = 2, wall = "mountain", font = 4, weight = 8, px = 132, top = 1, style = 1, widgets = listOf("battery", "alarm", "event@M")),
            LockProfile(id = 3, wall = "ios", font = 0, weight = 8, px = 150, style = 2, widgets = listOf("music@M", "weather", "torch")),
            LockProfile(id = 4, wall = "night", font = 3, weight = 8, color = 0xFFFFD60A.toInt(), px = 140, style = 5, cy = .14f, widgets = listOf("weather", "battery", "alarm", "date")),
            LockProfile(id = 5, wall = "bloom", font = 5, weight = 2, px = 120, style = 3, widgets = listOf("event@M", "weather@M"), wpos = 1),
            LockProfile(id = 6, wall = "black", font = 6, weight = 4, px = 120, style = 4, color = 0xFF64D2FF.toInt(), widgets = listOf("note@M", "battery", "torch"), note = "Bonne journée ✨"),
        )
    }
    fun save(p: SharedPreferences, l: List<LockProfile>) { p.edit().putString("lk_profiles", JSONArray(l.map { it.json() }).toString()).apply(); NiaState.bump() }
    fun activeIndex(p: SharedPreferences, size: Int) = p.getInt("lk_active", 0).coerceIn(0, (size - 1).coerceAtLeast(0))
    fun active(p: SharedPreferences): LockProfile { val l = all(p); return l[activeIndex(p, l.size)] }
    fun wallKey(p: SharedPreferences, prof: LockProfile) = if (prof.wall == "same") p.getString("wall_home", "ios") ?: "ios" else prof.wall
}

fun syncLockWallpaper(ctx: Context) {
    val p = niaPrefs(ctx)
    if (!p.getBoolean("syncwall", true)) return
    Thread { try { wallBitmap(ctx, Profiles.wallKey(p, Profiles.active(p)))?.let {
        android.app.WallpaperManager.getInstance(ctx).setBitmap(it, null, true, android.app.WallpaperManager.FLAG_LOCK) } } catch (_: Throwable) {} }.start()
}

/** Places a child at a fraction of the parent's size (x anchored left or centre), kept inside the screen. */
fun Modifier.placeAt(fx: Float, fy: Float, centerX: Boolean) = this.then(Modifier.layout { m, c ->
    val pl = m.measure(c.copy(minWidth = 0, minHeight = 0))
    layout(c.maxWidth, c.maxHeight) {
        val x = (fx * c.maxWidth - if (centerX) pl.width / 2f else 0f).toInt().coerceIn(0, (c.maxWidth - pl.width).coerceAtLeast(0))
        val y = (fy * c.maxHeight).toInt().coerceIn(0, (c.maxHeight - pl.height).coerceAtLeast(0))
        pl.place(x, y)
    }
})

/* ======================= The lock face (used live, in the gallery and in the editor) ======================= */
@Composable
fun LockFace(prof: LockProfile, live: Boolean, onUnlock: ((() -> Unit)?) -> Unit = {}, onLong: () -> Unit = {}, edit: ((String) -> Unit)? = null,
             onMove: ((Float, Float) -> Unit)? = null) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    val tick = NiaState.tick.intValue
    val key = Profiles.wallKey(p, prof)
    val wall by produceState<ImageBitmap?>(WallCache.map[key]?.asImageBitmap(), key, tick) {
        value = withContext(Dispatchers.Default) { (wallBitmap(ctx, key) ?: wallBitmap(ctx, "ios"))?.asImageBitmap() } }
    // light: refresh on each new minute only
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(60_000L - System.currentTimeMillis() % 60_000L + 50) } }
    val color = Color(prof.color)
    var drag by remember { mutableFloatStateOf(0f) }
    val align = when (prof.align) { 0 -> Alignment.TopCenter; 2 -> Alignment.BottomCenter; else -> Alignment.Center }
    val editing = edit != null
    val left = prof.left
    val fx = if (prof.cx >= 0f) prof.cx else if (left) .07f else .5f
    val fy = if (prof.cy >= 0f) prof.cy else .1f
    val (bat, charging) = rememberBattery()
    val weatherTxt = if (p.contains("w_temp")) "${Weather.emoji(p.getInt("w_code", 0))} ${p.getInt("w_temp", 0)}°" else "🌤 --°"
    val events by produceState(emptyList<Pair<String, Long>>()) { value = withContext(Dispatchers.IO) { nextEvents(ctx, 1) } }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).then(if (live) Modifier
        .pointerInput(Unit) { detectVerticalDragGestures(onDragEnd = { if (drag < -140f) onUnlock(null); drag = 0f }) { _, d -> drag += d } }
        .pointerInput(Unit) { detectTapGestures(onLongPress = { onLong() }) } else Modifier)) {
        val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
        wall?.let { img ->
            val m = if (prof.filter == 3 && Build.VERSION.SDK_INT >= 31) Modifier.blur(22.dp) else Modifier
            val cf = when (prof.filter) { 1, 4 -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }); 5 -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.6f) }); else -> null }
            Image(img, null, Modifier.fillMaxSize().then(m), contentScale = ContentScale.Crop, alignment = align, colorFilter = cf)
        }
        when (prof.filter) { 2 -> Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .42f))); 4 -> Box(Modifier.fillMaxSize().background(color.copy(alpha = .35f))) }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x55000000), Color.Transparent, Color.Transparent, Color(0x66000000)))))

        Box(Modifier.fillMaxSize().systemBarsPadding()) {
            Text("🔒", fontSize = 16.sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = if (editing) 54.dp else 8.dp))
            // ---- clock block (movable) ----
            Column(Modifier.fillMaxSize().placeAt(fx, fy + if (editing) .04f else 0f, !left), horizontalAlignment = if (left) Alignment.Start else Alignment.CenterHorizontally) {
                Column(horizontalAlignment = if (left) Alignment.Start else Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 18.dp).then(if (editing) Modifier.border(BorderStroke(1.5.dp, Color.White.copy(alpha = .75f)), RoundedCornerShape(16.dp))
                        .pointerInput(Unit) { detectDragGestures { ch, d -> ch.consume(); onMove?.invoke(d.x / W, d.y / H) } }
                        .pointerInput(Unit) { detectTapGestures { edit?.invoke("clock") } }.padding(horizontal = 10.dp, vertical = 2.dp) else Modifier)) {
                    if (prof.top != 4) {
                        val topTxt = when (prof.top) {
                            1 -> "$weatherTxt  ${p.getString("w_city", "") ?: ""}"
                            2 -> events.firstOrNull()?.let { (t, b) -> "📅 ${SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(b))} $t" } ?: "📅 Aucun rendez-vous"
                            3 -> "${if (charging) "⚡" else "🔋"} $bat %"
                            else -> SimpleDateFormat("EEEE d MMMM", Locale.FRANCE).format(now).replaceFirstChar { it.uppercase() }
                        }
                        Text(topTxt, color = color.copy(alpha = .92f), fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, maxLines = 1,
                            modifier = if (editing) Modifier.clickable { edit?.invoke("top") } else Modifier)
                    }
                    LockClock(prof, now, wall)
                }
                if (prof.wpos == 0) LockWidgetGrid(prof, editing, edit, now, bat, charging, weatherTxt, events, W)
                if (prof.msg.isNotBlank()) Text(prof.msg, color = color.copy(alpha = .9f), fontFamily = SF, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp, start = 18.dp, end = 18.dp))
            }
            // ---- bottom block ----
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (prof.wpos == 1) LockWidgetGrid(prof, editing, edit, now, bat, charging, weatherTxt, events, W)
                if (live && prof.notifs) NotifService.items.take(3).forEach { n -> LockNotif(n) { onUnlock { sendPI(ctx, n.intent); NotifService.dismiss(n.key) } } }
                LockButtons(prof, live, onUnlock)
                if (!editing) {
                    Text(if (live) "Balayez vers le haut pour ouvrir" else " ", color = Color.White.copy(alpha = .75f), fontFamily = SF, fontSize = 13.sp)
                    Box(Modifier.padding(top = 8.dp, bottom = 10.dp).size(134.dp, 5.dp).clip(CircleShape).background(Color.White))
                } else Spacer(Modifier.height(96.dp))
            }
        }
    }
}

@Composable
fun LockClock(prof: LockProfile, now: Date, wall: ImageBitmap?) {
    val color = Color(prof.color)
    val font = clockFont(prof.font); val weight = WEIGHTS[prof.weight.coerceIn(0, 8)]
    val shadow = if (prof.glow) androidx.compose.ui.graphics.Shadow(Color(0x88000000), androidx.compose.ui.geometry.Offset(0f, 6f), 24f) else null
    val txt = SimpleDateFormat(if (prof.style == 5) "HH\nmm" else "HH:mm", Locale.FRANCE).format(now)
    val align = if (prof.left) TextAlign.Start else TextAlign.Center
    val base = TextStyle(fontFamily = font, fontWeight = weight, fontSize = prof.px.sp, lineHeight = (prof.px * (if (prof.style == 5) .92f else 1.05f)).sp, textAlign = align)
    val style = when (prof.style) {
        2 -> if (wall != null) base.copy(brush = androidx.compose.ui.graphics.ShaderBrush(androidx.compose.ui.graphics.ImageShader(wall)), shadow = androidx.compose.ui.graphics.Shadow(Color(0x66000000), androidx.compose.ui.geometry.Offset(0f, 3f), 10f)) else base.copy(color = color)
        3 -> base.copy(color = color.copy(alpha = .55f), shadow = androidx.compose.ui.graphics.Shadow(Color.White.copy(alpha = .7f), androidx.compose.ui.geometry.Offset.Zero, 28f))
        4 -> base.copy(color = color, drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = prof.px / 22f))
        else -> base.copy(color = color, shadow = shadow)
    }
    Text(txt, style = style, maxLines = 2, modifier = if (prof.style == 1) Modifier.graphicsLayer { scaleY = 1.65f; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 0f) }.padding(bottom = (prof.px * .62f).dp) else Modifier)
}

@Composable
fun LockWidgetGrid(prof: LockProfile, editing: Boolean, edit: ((String) -> Unit)?, now: Date, bat: Int, charging: Boolean, weatherTxt: String, events: List<Pair<String, Long>>, W: Float) {
    val ctx = LocalContext.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val total = with(density) { W.toDp() } - 40.dp
    val cell = (total - 30.dp) / 4
    val m = if (prof.widgets.any { wType(it) == "music" }) rememberMedia() else null
    var torch by remember { mutableStateOf(false) }
    FlowRow(Modifier.padding(top = 10.dp, start = 18.dp, end = 18.dp).then(if (editing) Modifier.border(BorderStroke(1.5.dp, Color.White.copy(alpha = .75f)), RoundedCornerShape(16.dp)).clickable { edit?.invoke("widgets") }.padding(6.dp) else Modifier)
        .widthIn(max = total), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), maxItemsInEachRow = 4) {
        prof.widgets.forEach { w ->
            val big = wSize(w) == 2
            Glass(Modifier.width(if (big) cell * 2 + 10.dp else cell).height(cell * .92f), RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = if (big) Alignment.Start else Alignment.CenterHorizontally) {
                    val (a, b) = when (wType(w)) {
                        "weather" -> weatherTxt to (if (big) (niaPrefs(ctx).getString("w_city", "") ?: "").ifBlank { Weather.words(niaPrefs(ctx).getInt("w_code", 0)) } else "")
                        "battery" -> "${if (charging) "⚡" else "🔋"} $bat%" to (if (big) (if (charging) "En charge" else "Batterie") else "")
                        "alarm" -> ("⏰ " + (try { ctx.getSystemService(android.app.AlarmManager::class.java).nextAlarmClock?.triggerTime?.let { SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(it)) } } catch (_: Throwable) { null } ?: "--")) to (if (big) "Prochain réveil" else "")
                        "event" -> (events.firstOrNull()?.let { "📅 " + SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(it.second)) } ?: "📅 Libre") to (if (big) events.firstOrNull()?.first ?: "Aucun rendez-vous" else "")
                        "date" -> SimpleDateFormat("d", Locale.FRANCE).format(now) to SimpleDateFormat(if (big) "EEEE MMMM" else "EEE", Locale.FRANCE).format(now)
                        "music" -> (if (m?.playing == true) "⏸" else "▶") to (if (big) m?.title?.ifBlank { "Musique" } ?: "Musique" else "")
                        "torch" -> "🔦" to (if (big) (if (torch) "Allumée" else "Lampe") else "")
                        else -> (if (big) "📝" else "📝") to (if (big) prof.note.ifBlank { "Ta note" } else "")
                    }
                    Text(a, color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = if (big) 18.sp else 15.sp, maxLines = 1,
                        modifier = when (wType(w)) {
                            "music" -> Modifier.clickable(enabled = !editing) { if (m?.playing == true) m.ctrl?.transportControls?.pause() else m?.ctrl?.transportControls?.play() }
                            "torch" -> Modifier.clickable(enabled = !editing) { torch = !torch; setTorch(ctx, torch) }
                            else -> Modifier })
                    if (b.isNotBlank()) Text(b, color = Color.White.copy(alpha = .8f), fontFamily = SF, fontSize = 12.sp, maxLines = if (big) 2 else 1)
                }
            }
        }
        if (editing && prof.widgets.isEmpty()) Text("＋ Ajouter des widgets", color = Color.White, fontFamily = SF, fontSize = 14.sp, modifier = Modifier.padding(10.dp))
    }
}

@Composable
fun LockButtons(prof: LockProfile, live: Boolean, onUnlock: ((() -> Unit)?) -> Unit) {
    val ctx = LocalContext.current
    var torch by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (prof.buttons) Glass(Modifier.size(52.dp).then(if (live) Modifier.clickable { torch = !torch; setTorch(ctx, torch) } else Modifier), CircleShape, tint = !torch) {
            Text("🔦", fontSize = 20.sp, modifier = Modifier.align(Alignment.Center)) }
        Spacer(Modifier.weight(1f))
        if (prof.buttons) Glass(Modifier.size(52.dp).then(if (live) Modifier.clickable {
            try { ctx.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) { onUnlock { safeStart(ctx, Intent(MediaStore.ACTION_IMAGE_CAPTURE)) } }
        } else Modifier), CircleShape, tint = true) { Text("📷", fontSize = 20.sp, modifier = Modifier.align(Alignment.Center)) }
    }
}

/* ======================= Gallery + on-screen editor (iOS style) ======================= */
@Composable
fun LockStudio(act: MainActivity, startEdit: Boolean, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    val profiles = remember { Profiles.all(p).toMutableStateList() }
    val active = remember { mutableIntStateOf(Profiles.activeIndex(p, profiles.size)) }
    var editing by remember { mutableStateOf<Int?>(if (startEdit) active.intValue else null) }
    fun persist() { Profiles.save(p, profiles); p.edit().putInt("lk_active", active.intValue).apply(); syncLockWallpaper(ctx) }

    val e = editing
    if (e != null && e < profiles.size) {
        LockEditor(act, profiles[e], onCancel = { editing = null; if (startEdit) onClose() },
            onDone = { np -> profiles[e] = np; active.intValue = e; persist(); editing = null
                Toast.makeText(ctx, "Écran verrouillé enregistré ✔", Toast.LENGTH_SHORT).show(); if (startEdit) onClose() })
        return
    }
    BackHandler { onClose() }
    val pager = rememberPagerState(active.intValue) { profiles.size + 1 }
    val conf = LocalConfiguration.current
    val scale = .64f
    Box(Modifier.fillMaxSize().background(Color(0xFF0B0B0F)).systemBarsPadding()) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Fermer", color = IOS.blue, fontFamily = SF, fontSize = 17.sp, modifier = Modifier.clickable { onClose() }.padding(6.dp))
                Spacer(Modifier.weight(1f))
                Text("Écrans verrouillés", color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Spacer(Modifier.weight(1f)); Spacer(Modifier.width(60.dp))
            }
            HorizontalPager(pager, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = ((conf.screenWidthDp * (1 - scale)) / 2).dp), pageSpacing = 14.dp) { i ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                    Box(Modifier.size((conf.screenWidthDp * scale).dp, (conf.screenHeightDp * scale).dp).clip(RoundedCornerShape(28.dp))
                        .border(if (i == active.intValue) 3.dp else 0.dp, IOS.blue, RoundedCornerShape(28.dp))
                        .clickable { if (i < profiles.size) { active.intValue = i; persist(); Toast.makeText(ctx, "Écran activé ✔", Toast.LENGTH_SHORT).show() } else {
                            profiles.add(LockProfile(id = System.currentTimeMillis(), wall = SCENES.random().first, font = (0..8).random(), color = LOCK_COLORS.random()))
                            editing = profiles.size - 1 } }) {
                        if (i < profiles.size) Box(Modifier.requiredSize(conf.screenWidthDp.dp, conf.screenHeightDp.dp).graphicsLayer { scaleX = scale; scaleY = scale }) { LockFace(profiles[i], live = false) }
                        else Box(Modifier.fillMaxSize().background(Color(0xFF1C1C1E)), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("＋", color = IOS.blue, fontSize = 54.sp); Text("Nouvel écran", color = Color.White, fontFamily = SF) } }
                    }
                    if (i < profiles.size) Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Glass(Modifier.clickable { editing = i }, RoundedCornerShape(50), tint = true) {
                            Text("Personnaliser", color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp)) }
                        if (profiles.size > 1) Text("🗑", fontSize = 20.sp, modifier = Modifier.padding(start = 14.dp).clickable {
                            profiles.removeAt(i); if (active.intValue >= profiles.size) active.intValue = profiles.size - 1; persist() })
                    }
                    Text(if (i == active.intValue) "Utilisé actuellement" else if (i < profiles.size) "Touche pour l'utiliser" else " ", color = Color.White.copy(alpha = .6f), fontFamily = SF, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
            Text("Balaye pour voir tes écrans · ＋ à droite pour en créer un", color = Color.White.copy(alpha = .5f), fontFamily = SF, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
        }
    }
}

@Composable
fun LockEditor(act: MainActivity, start: LockProfile, onCancel: () -> Unit, onDone: (LockProfile) -> Unit) {
    val ctx = LocalContext.current
    var prof by remember { mutableStateOf(start) }
    var sheet by remember { mutableStateOf<String?>(null) }
    var filterHint by remember { mutableStateOf(false) }
    var dx by remember { mutableFloatStateOf(0f) }
    BackHandler { if (sheet != null) sheet = null else onCancel() }
    LaunchedEffect(prof.filter) { filterHint = true; delay(1400); filterHint = false }

    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
        detectHorizontalDragGestures(onDragEnd = {
            if (dx < -90f) prof = prof.copy(filter = (prof.filter + 1) % LOCK_FILTERS.size)
            else if (dx > 90f) prof = prof.copy(filter = (prof.filter - 1 + LOCK_FILTERS.size) % LOCK_FILTERS.size)
            dx = 0f }) { _, d -> dx += d }
    }) {
        LockFace(prof, live = false, edit = { sheet = it }, onMove = { dx, dy ->
            val cx = (if (prof.cx >= 0f) prof.cx else if (prof.left) .07f else .5f) + dx
            val cy = (if (prof.cy >= 0f) prof.cy else .1f) + dy
            prof = prof.copy(cx = cx.coerceIn(0f, 1f), cy = cy.coerceIn(0f, .8f)) })
        // top bar
        Row(Modifier.fillMaxWidth().systemBarsPadding().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Glass(Modifier.clickable { onCancel() }, RoundedCornerShape(50)) { Text("Annuler", color = Color.White, fontFamily = SF, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
            Spacer(Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(50)).background(IOS.blue).clickable { onDone(prof) }) {
                Text("OK", color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp)) }
        }
        AnimatedVisibility(filterHint, Modifier.align(Alignment.Center), enter = fadeIn(), exit = fadeOut()) {
            Glass(shape = RoundedCornerShape(50), tint = true) { Text("◀  ${LOCK_FILTERS[prof.filter]}  ▶", color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) }
        }
        // bottom tools
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Fais glisser l'heure pour la déplacer · touche-la pour la modifier · touche les widgets", color = Color.White.copy(alpha = .8f), fontFamily = SF, fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolBtn("🖼", "Photo") { val t = "lk_${prof.id}"; prof = prof.copy(wall = "file_$t"); act.pickWallpaper(t) }
                ToolBtn("❀", "Fonds") { sheet = "wall" }
                ToolBtn("◐", "Filtre") { sheet = "filter" }
                ToolBtn("⚙", "Options") { sheet = "options" }
            }
        }
    }

    if (sheet != null) ModalBottomSheet(onDismissRequest = { sheet = null }, containerColor = Color(0xF21C1C1E)) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 30.dp)) {
            when (sheet) {
                "clock" -> {
                    SheetTitle("Police et couleur")
                    SheetLabel("Style")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LOCK_STYLES.forEachIndexed { i, n -> SmallChip(n, prof.style == i) { prof = prof.copy(style = i) } }
                        SmallChip("⌖ Recentrer", false) { prof = prof.copy(cx = -1f, cy = -1f) }
                    }
                    SheetLabel("Police")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CLOCK_FONTS.forEachIndexed { i, (n, f) ->
                            Column(Modifier.clip(RoundedCornerShape(14.dp)).background(if (i == prof.font) Color(0xFF3A3A3C) else Color(0xFF2C2C2E))
                                .border(if (i == prof.font) 2.dp else 0.dp, Color.White, RoundedCornerShape(14.dp)).clickable { prof = prof.copy(font = i) }.padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("12", color = Color.White, fontFamily = f, fontWeight = FontWeight.Bold, fontSize = 30.sp); Text(n, color = IOS.gray, fontFamily = SF, fontSize = 11.sp)
                            }
                        }
                    }
                    SheetLabel("Épaisseur")
                    Slider(prof.weight.toFloat(), { prof = prof.copy(weight = it.toInt()) }, valueRange = 0f..8f, steps = 7)
                    SheetLabel("Taille")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { LOCK_SIZES.forEach { (n, v) -> SmallChip(n, prof.px == v) { prof = prof.copy(px = v) } } }
                    Slider(prof.px.toFloat(), { prof = prof.copy(px = it.toInt()) }, valueRange = 50f..170f)
                    SheetLabel("Couleur")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LOCK_COLORS.forEach { c -> Box(Modifier.size(34.dp).clip(CircleShape).background(Color(c)).border(if (c == prof.color) 3.dp else 1.dp, if (c == prof.color) IOS.blue else Color(0x55FFFFFF), CircleShape).clickable { prof = prof.copy(color = c) }) }
                    }
                    SheetLabel("Position et effet")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallChip("Centrée", !prof.left) { prof = prof.copy(left = false) }; SmallChip("À gauche", prof.left) { prof = prof.copy(left = true) }
                        SmallChip("Ombre lumineuse", prof.glow) { prof = prof.copy(glow = !prof.glow) } }
                    SheetLabel("Nuance")
                    val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(prof.color, it) }
                    Slider(hsv[0], { prof = prof.copy(color = android.graphics.Color.HSVToColor(floatArrayOf(it, .65f, 1f))) }, valueRange = 0f..359f)
                }
                "top" -> {
                    SheetTitle("Au-dessus de l'heure")
                    LOCK_TOP.forEachIndexed { i, n -> SheetOption(n, prof.top == i) { prof = prof.copy(top = i) } }
                }
                "widgets" -> {
                    SheetTitle("Widgets de l'écran verrouillé")
                    Text("Jusqu'à 8 cases (petit = 1, moyen = 2). Utilise ◀ ▶ pour l'ordre et la taille.", color = IOS.gray, fontFamily = SF, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SmallChip("Sous l'heure", prof.wpos == 0) { prof = prof.copy(wpos = 0) }; SmallChip("En bas", prof.wpos == 1) { prof = prof.copy(wpos = 1) } }
                    SheetLabel("Sur l'écran (${wCells(prof.widgets)}/8)")
                    prof.widgets.forEachIndexed { i, w ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF2C2C2E)).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(LOCK_WIDGETS.firstOrNull { it.first == wType(w) }?.second ?: w, color = Color.White, fontFamily = SF, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            fun move(d: Int) { val l = prof.widgets.toMutableList(); val j = i + d; if (j in l.indices) { java.util.Collections.swap(l, i, j); prof = prof.copy(widgets = l) } }
                            Text("◀", color = Color.White, modifier = Modifier.clickable { move(-1) }.padding(8.dp))
                            Text("▶", color = Color.White, modifier = Modifier.clickable { move(1) }.padding(8.dp))
                            SmallChip(if (wSize(w) == 2) "Moyen" else "Petit", wSize(w) == 2) {
                                val l = prof.widgets.toMutableList(); val nw = if (wSize(w) == 2) wType(w) else wType(w) + "@M"
                                l[i] = nw; if (wCells(l) <= 8) prof = prof.copy(widgets = l) }
                            Text("✕", color = IOS.red, modifier = Modifier.clickable { prof = prof.copy(widgets = prof.widgets - w) }.padding(8.dp))
                        }
                    }
                    SheetLabel("Ajouter")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LOCK_WIDGETS.forEach { (k, n) -> SmallChip(n, false) { if (wCells(prof.widgets) < 8) prof = prof.copy(widgets = prof.widgets + k) } }
                    }
                    if (prof.widgets.any { wType(it) == "note" }) {
                        SheetLabel("Texte de la note")
                        BasicTextField(prof.note, { prof = prof.copy(note = it) }, singleLine = true, textStyle = TextStyle(color = Color.White, fontFamily = SF, fontSize = 17.sp),
                            cursorBrush = SolidColor(IOS.blue), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF2C2C2E)).padding(14.dp))
                    }
                    if (prof.widgets.any { wType(it) == "weather" } && (niaPrefs(ctx).getString("w_city", "") ?: "").isBlank())
                        Text("Pense à choisir ta ville dans Paramètres › Météo.", color = IOS.orange, fontFamily = SF, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
                "wall" -> {
                    SheetTitle("Fonds d'écran")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        (listOf("same" to "Comme l'accueil") + SCENES).forEach { (k, n) ->
                            Column(Modifier.clickable { prof = prof.copy(wall = k) }, horizontalAlignment = Alignment.CenterHorizontally) {
                                Thumb(if (k == "same") niaPrefs(ctx).getString("wall_home", "ios") ?: "ios" else k,
                                    Modifier.size(62.dp, 112.dp).clip(RoundedCornerShape(12.dp)).border(if (prof.wall == k) 3.dp else 0.dp, IOS.blue, RoundedCornerShape(12.dp)))
                                Text(n, color = Color.White, fontFamily = SF, fontSize = 10.sp, maxLines = 1, modifier = Modifier.width(66.dp), textAlign = TextAlign.Center)
                            }
                        }
                    }
                    SheetLabel("Cadrage de la photo")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Haut", "Centre", "Bas").forEachIndexed { i, n -> SmallChip(n, prof.align == i) { prof = prof.copy(align = i) } } }
                }
                "filter" -> {
                    SheetTitle("Filtre")
                    LOCK_FILTERS.forEachIndexed { i, n -> SheetOption(n, prof.filter == i) { prof = prof.copy(filter = i) } }
                }
                "options" -> {
                    SheetTitle("Options")
                    SheetOption("Lampe torche et appareil photo", prof.buttons) { prof = prof.copy(buttons = !prof.buttons) }
                    SheetOption("Afficher les notifications", prof.notifs) { prof = prof.copy(notifs = !prof.notifs) }
                    SheetLabel("Message (ex. numéro si téléphone perdu)")
                    BasicTextField(prof.msg, { prof = prof.copy(msg = it) }, singleLine = true, textStyle = TextStyle(color = Color.White, fontFamily = SF, fontSize = 17.sp),
                        cursorBrush = SolidColor(IOS.blue), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF2C2C2E)).padding(14.dp))
                }
            }
        }
    }
}

@Composable fun SheetTitle(t: String) = Text(t, color = Color.White, fontFamily = SF, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.padding(bottom = 12.dp))
@Composable fun SheetLabel(t: String) = Text(t, color = IOS.gray, fontFamily = SF, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
@Composable fun SmallChip(t: String, sel: Boolean, onClick: () -> Unit) = Box(Modifier.clip(RoundedCornerShape(50)).background(if (sel) IOS.blue else Color(0xFF2C2C2E)).clickable { onClick() }) {
    Text(t, color = Color.White, fontFamily = SF, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)) }
@Composable fun SheetOption(t: String, on: Boolean, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF2C2C2E)).clickable { onClick() }.padding(14.dp),
    verticalAlignment = Alignment.CenterVertically) { Text(t, color = Color.White, fontFamily = SF, fontSize = 16.sp, modifier = Modifier.weight(1f)); if (on) Text("✓", color = IOS.blue, fontSize = 18.sp) }
@Composable fun ToolBtn(icon: String, label: String, onClick: () -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onClick() }) {
    Glass(Modifier.size(52.dp), CircleShape, tint = true) { Text(icon, fontSize = 20.sp, color = Color.White, modifier = Modifier.align(Alignment.Center)) }
    Text(label, color = Color.White, fontFamily = SF, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
}
