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
) {
    fun json(): JSONObject = JSONObject().put("id", id).put("wall", wall).put("filter", filter).put("align", align).put("font", font).put("weight", weight)
        .put("color", color).put("px", px).put("top", top).put("widgets", JSONArray(widgets)).put("buttons", buttons).put("notifs", notifs).put("msg", msg).put("left", left).put("glow", glow)
    companion object {
        fun from(o: JSONObject) = LockProfile(o.optLong("id"), o.optString("wall", "same"), o.optInt("filter"), o.optInt("align", 1), o.optInt("font"), o.optInt("weight", 6),
            o.optInt("color", -1), o.optInt("px", 100), o.optInt("top"),
            o.optJSONArray("widgets")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
            o.optBoolean("buttons", true), o.optBoolean("notifs", true), o.optString("msg", ""), o.optBoolean("left", false), o.optBoolean("glow", true))
    }
}

val LOCK_FILTERS = listOf("Naturel", "Noir et blanc", "Sombre", "Flou", "Teinte", "Vif")
val LOCK_TOP = listOf("Date", "Météo", "Prochain rendez-vous", "Batterie")
val LOCK_WIDGETS = listOf("weather" to "🌤 Météo", "battery" to "🔋 Batterie", "alarm" to "⏰ Réveil", "event" to "📅 Agenda", "date" to "📆 Date")

object Profiles {
    fun all(p: SharedPreferences): MutableList<LockProfile> {
        val raw = p.getString("lk_profiles", null)
        if (raw != null) try { val a = JSONArray(raw); return (0 until a.length()).map { LockProfile.from(a.getJSONObject(it)) }.toMutableList() } catch (_: Throwable) {}
        // first time: build from the older single settings
        val first = LockProfile(wall = p.getString("wall_lock", "same") ?: "same", font = p.getInt("lk_font", 0), weight = p.getInt("lk_weight", 6),
            color = p.getInt("lk_color", -1), px = p.getInt("lk_px", 100), align = p.getInt("align_lock", 1),
            widgets = if (p.getBoolean("lk_widgets", true)) listOf("weather", "battery", "alarm") else emptyList(),
            buttons = p.getBoolean("lk_buttons", true), notifs = p.getBoolean("lk_notifs", true), msg = p.getString("lk_msg", "") ?: "")
        return mutableListOf(first.copy(font = 0, weight = 2, px = 110, left = true, widgets = listOf("weather", "battery")),
            LockProfile(id = 2, wall = "mountain", font = 4, weight = 8, color = 0xFFFFFFFF.toInt(), px = 140, top = 1),
            LockProfile(id = 3, wall = "night", font = 3, weight = 8, color = 0xFFFFD60A.toInt(), px = 150, top = 0),
            LockProfile(id = 4, wall = "bloom", font = 5, weight = 2, px = 120, widgets = listOf("event", "weather"), left = true))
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

/* ======================= The lock face (used live, in the gallery and in the editor) ======================= */
@Composable
fun LockFace(prof: LockProfile, live: Boolean, onUnlock: ((() -> Unit)?) -> Unit = {}, onLong: () -> Unit = {}, edit: ((String) -> Unit)? = null) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    val tick = NiaState.tick.intValue
    val key = Profiles.wallKey(p, prof)
    val wall by produceState<ImageBitmap?>(WallCache.map[key]?.asImageBitmap(), key, tick) {
        value = withContext(Dispatchers.Default) { (wallBitmap(ctx, key) ?: wallBitmap(ctx, "ios"))?.asImageBitmap() } }
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(1000) } }
    val (bat, charging) = rememberBattery()
    val events by produceState(emptyList<Pair<String, Long>>()) { value = withContext(Dispatchers.IO) { nextEvents(ctx, 1) } }
    val alarm = remember { try { ctx.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime?.let { SimpleDateFormat("EEE HH:mm", Locale.FRANCE).format(Date(it)) } } catch (_: Throwable) { null } }
    val color = Color(prof.color)
    var torch by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    val align = when (prof.align) { 0 -> Alignment.TopCenter; 2 -> Alignment.BottomCenter; else -> Alignment.Center }
    val editing = edit != null
    fun zone(id: String) = if (editing) Modifier.border(BorderStroke(1.5.dp, Color.White.copy(alpha = .75f)), RoundedCornerShape(14.dp)).clickable { edit!!(id) }.padding(horizontal = 10.dp, vertical = 2.dp) else Modifier
    val weatherTxt = if (p.contains("w_temp")) "${Weather.emoji(p.getInt("w_code", 0))} ${p.getInt("w_temp", 0)}°" else "🌤 --°"

    Box(Modifier.fillMaxSize().background(Color.Black).then(if (live) Modifier
        .pointerInput(Unit) { detectVerticalDragGestures(onDragEnd = { if (drag < -140f) onUnlock(null); drag = 0f }) { _, d -> drag += d } }
        .pointerInput(Unit) { detectTapGestures(onLongPress = { onLong() }) } else Modifier)) {
        wall?.let { img ->
            val m = when (prof.filter) { 1 -> Modifier; 3 -> if (Build.VERSION.SDK_INT >= 31) Modifier.blur(22.dp) else Modifier; else -> Modifier }
            val cf = when (prof.filter) { 1, 4 -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }); 5 -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.6f) }); else -> null }
            Image(img, null, Modifier.fillMaxSize().then(m), contentScale = ContentScale.Crop, alignment = align, colorFilter = cf)
        }
        when (prof.filter) { 2 -> Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .42f))); 4 -> Box(Modifier.fillMaxSize().background(color.copy(alpha = .35f))) }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x55000000), Color.Transparent, Color.Transparent, Color(0x66000000)))))
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp), horizontalAlignment = if (prof.left) Alignment.Start else Alignment.CenterHorizontally) {
            Text("🔒", fontSize = 16.sp, modifier = Modifier.padding(top = if (editing) 54.dp else 10.dp))
            val topTxt = when (prof.top) {
                1 -> "$weatherTxt  ${p.getString("w_city", "") ?: ""}"
                2 -> events.firstOrNull()?.let { (t, b) -> "📅 ${SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(b))} $t" } ?: "📅 Aucun rendez-vous"
                3 -> "${if (charging) "⚡" else "🔋"} $bat %"
                else -> SimpleDateFormat("EEEE d MMMM", Locale.FRANCE).format(now).replaceFirstChar { it.uppercase() }
            }
            Text(topTxt, color = color.copy(alpha = .92f), fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, maxLines = 1,
                modifier = Modifier.padding(top = 8.dp).then(zone("top")))
            Text(SimpleDateFormat("HH:mm", Locale.FRANCE).format(now), color = color, fontFamily = clockFont(prof.font), fontWeight = WEIGHTS[prof.weight.coerceIn(0, 8)],
                fontSize = prof.px.sp, lineHeight = (prof.px * 1.05f).sp, textAlign = if (prof.left) TextAlign.Start else TextAlign.Center, maxLines = 1, modifier = Modifier.then(zone("clock")),
                style = if (prof.glow) TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0x88000000), androidx.compose.ui.geometry.Offset(0f, 6f), 24f)) else TextStyle.Default)
            Row(Modifier.padding(top = 6.dp).then(zone("widgets")).defaultMinSize(minWidth = if (editing) 220.dp else 0.dp, minHeight = if (editing) 36.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                prof.widgets.forEach { w ->
                    when (w) {
                        "weather" -> LockChip(weatherTxt)
                        "battery" -> LockChip("${if (charging) "⚡" else "🔋"} $bat %")
                        "alarm" -> LockChip("⏰ ${alarm ?: "Aucun"}")
                        "event" -> LockChip(events.firstOrNull()?.let { (t, b) -> "📅 ${SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(b))} ${t.take(12)}" } ?: "📅 Libre")
                        "date" -> LockChip("📆 " + SimpleDateFormat("d MMM", Locale.FRANCE).format(now))
                    }
                }
                if (editing && prof.widgets.isEmpty()) Text("＋ Ajouter des widgets", color = Color.White, fontFamily = SF, fontSize = 14.sp)
            }
            if (prof.msg.isNotBlank()) Text(prof.msg, color = color.copy(alpha = .9f), fontFamily = SF, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
            Spacer(Modifier.weight(1f))
            if (live && prof.notifs) NotifService.items.take(3).forEach { n -> LockNotif(n) { onUnlock { sendPI(ctx, n.intent); NotifService.dismiss(n.key) } } }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (prof.buttons) Glass(Modifier.size(52.dp).then(if (live) Modifier.clickable { torch = !torch; setTorch(ctx, torch) } else Modifier), CircleShape, tint = !torch) {
                    Text("🔦", fontSize = 20.sp, modifier = Modifier.align(Alignment.Center)) }
                Spacer(Modifier.weight(1f))
                if (prof.buttons) Glass(Modifier.size(52.dp).then(if (live) Modifier.clickable {
                    try { ctx.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) { onUnlock { safeStart(ctx, Intent(MediaStore.ACTION_IMAGE_CAPTURE)) } }
                } else Modifier), CircleShape, tint = true) { Text("📷", fontSize = 20.sp, modifier = Modifier.align(Alignment.Center)) }
            }
            if (!editing) {
                Text(if (live) "Balayez vers le haut pour ouvrir" else " ", color = Color.White.copy(alpha = .75f), fontFamily = SF, fontSize = 13.sp)
                Box(Modifier.padding(top = 8.dp, bottom = 10.dp).size(134.dp, 5.dp).clip(CircleShape).background(Color.White))
            } else Spacer(Modifier.height(90.dp))
        }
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
        LockFace(prof, live = false, edit = { sheet = it })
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
            Text("Touche l'heure, la date ou les widgets · balaye ◀ ▶ pour les filtres", color = Color.White.copy(alpha = .8f), fontFamily = SF, fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp))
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
                    SheetTitle("Ajouter des widgets")
                    Text("Jusqu'à 4. Touche pour ajouter ou retirer.", color = IOS.gray, fontFamily = SF, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
                    LOCK_WIDGETS.forEach { (k, n) ->
                        val on = k in prof.widgets
                        SheetOption(n, on) { prof = prof.copy(widgets = if (on) prof.widgets - k else (prof.widgets + k).take(4)) }
                    }
                    if ("weather" in prof.widgets && (niaPrefs(ctx).getString("w_city", "") ?: "").isBlank())
                        Text("Pense à choisir ta ville dans Réglages › Météo.", color = IOS.orange, fontFamily = SF, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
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
