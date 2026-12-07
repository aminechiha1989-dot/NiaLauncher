@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.amine.nialauncher

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Swipe-up/down area that closes a full-screen panel. */
fun Modifier.swipeToClose(up: Boolean, onClose: () -> Unit) = pointerInput(up) {
    var d = 0f
    detectVerticalDragGestures(onDragStart = { d = 0f }, onDragEnd = { if ((up && d < -120f) || (!up && d > 120f)) onClose() }) { _, y -> d += y }
}

/* ======================= Aqua Dynamics (live capsule) ======================= */
@Composable
fun AquaCapsule(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val m = rememberMedia()
    val (bat, charging) = rememberBattery()
    val events by produceState(emptyList<Pair<String, Long>>()) { while (true) { value = withContext(Dispatchers.IO) { nextEvents(ctx, 1) }; delay(5 * 60_000L) } }
    val soon = events.firstOrNull()?.takeIf { it.second - System.currentTimeMillis() in 0..45 * 60_000L }
    val content: (@Composable RowScope.() -> Unit)? = when {
        m.playing && m.title.isNotBlank() -> { {
            Box(Modifier.size(22.dp).clip(CircleShape).background(IOS.pink), contentAlignment = Alignment.Center) { Text("♫", color = Color.White, fontSize = 12.sp) }
            Text(m.title, color = Color.White, fontFamily = SF, fontSize = 13.sp, maxLines = 1, modifier = Modifier.widthIn(max = 160.dp).padding(horizontal = 8.dp))
            Text("⏸", color = Color.White, fontSize = 14.sp, modifier = Modifier.clickable { m.ctrl?.transportControls?.pause() })
        } }
        charging -> { { Text("⚡", color = IOS.green, fontSize = 14.sp); Text(" En charge · $bat %", color = Color.White, fontFamily = SF, fontSize = 13.sp) } }
        soon != null -> { { Text("📅", fontSize = 13.sp); Text(" ${SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(soon.second))} ${soon.first}", color = Color.White, fontFamily = SF, fontSize = 13.sp, maxLines = 1, modifier = Modifier.widthIn(max = 200.dp)) } }
        else -> null
    }
    if (content != null) Row(modifier.clip(RoundedCornerShape(50)).background(Color(0xF0101012))
        .clickable { m.ctrl?.sessionActivity?.let { sendPI(ctx, it) } }.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, content = content)
}

/* ======================= App drawer ======================= */
@Composable
fun AppDrawer(apps: List<App>, counts: Map<String, Int>, onOpen: (App) -> Unit, onLong: (App) -> Unit, onClose: () -> Unit) {
    val ui = LocalUi.current
    var q by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("Tout") }
    BackHandler { onClose() }
    val cats = remember(apps) { listOf("Tout") + apps.map { categoryName(it.cat) }.distinct().sorted() }
    val shown = apps.filter { (cat == "Tout" || categoryName(it.cat) == cat) && (q.isBlank() || it.label.contains(q, true)) }
    Box(Modifier.fillMaxSize().background(Color(0xD9101014)).systemBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().swipeToClose(false, onClose).padding(top = 6.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(36.dp, 4.dp).clip(CircleShape).background(Color.White.copy(alpha = .5f))) }
            Glass(Modifier.fillMaxWidth().padding(16.dp), RoundedCornerShape(50)) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("🔍", fontSize = 14.sp)
                    BasicTextField(q, { q = it }, singleLine = true, textStyle = TextStyle(color = Color.White, fontFamily = SF, fontSize = 16.sp), cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.weight(1f).padding(start = 10.dp), decorationBox = { inner -> if (q.isEmpty()) Text("Rechercher des applications", color = Color.White.copy(alpha = .6f), fontFamily = SF, fontSize = 16.sp); inner() })
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
                cats.forEach { c -> Box(Modifier.padding(end = 8.dp).clip(RoundedCornerShape(50)).background(if (c == cat) ui.accent else Color.White.copy(alpha = .14f)).clickable { cat = c }) {
                    Text(c, color = Color.White, fontFamily = SF, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)) } }
            }
            LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxSize().padding(horizontal = 8.dp), contentPadding = PaddingValues(top = 14.dp, bottom = 40.dp)) {
                items(shown, key = { it.key }) { a ->
                    Column(Modifier.padding(vertical = 10.dp).combinedClickable(onClick = { onOpen(a) }, onLongClick = { onLong(a) }), horizontalAlignment = Alignment.CenterHorizontally) {
                        AppIcon(a, (ui.iconSize - 4).dp, counts[a.pkg] ?: 0)
                        AppLabel(a.label, 84.dp)
                    }
                }
                if (shown.isEmpty()) item(span = { GridItemSpan(4) }) { Text("Aucune application", color = Color.White.copy(alpha = .7f), fontFamily = SF, textAlign = TextAlign.Center, modifier = Modifier.padding(40.dp)) }
            }
        }
    }
}

/* ======================= Notification centre ======================= */
@Composable
fun NotificationCenter(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val ui = LocalUi.current
    BackHandler { onClose() }
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(10_000) } }
    val items = NotifService.items.toList()
    val enabled = remember { NotifService.enabled(ctx) }
    var replyTo by remember { mutableStateOf<NItem?>(null) }
    val pm = ctx.packageManager
    Box(Modifier.fillMaxSize().background(Color(0xE6101014)).systemBarsPadding()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(SimpleDateFormat("HH:mm", Locale.FRANCE).format(now), color = Color.White, fontFamily = SF, fontWeight = FontWeight.Light, fontSize = 46.sp)
                    Text(SimpleDateFormat("EEEE d MMMM", Locale.FRANCE).format(now).replaceFirstChar { it.uppercase() }, color = Color.White.copy(alpha = .8f), fontFamily = SF, fontSize = 15.sp)
                }
                if (items.isNotEmpty()) Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = .16f)).clickable { items.forEach { NotifService.dismiss(it.key) } }) {
                    Text("Tout effacer", color = Color.White, fontFamily = SF, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) }
            }
            if (!enabled) Glass(Modifier.fillMaxWidth().clickable { safeStart(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }, RoundedCornerShape(22.dp)) {
                Text("Touche ici pour autoriser Nia à afficher tes notifications", color = Color.White, fontFamily = SF, modifier = Modifier.padding(16.dp)) }
            else if (items.isEmpty()) Text("Aucune notification", color = Color.White.copy(alpha = .6f), fontFamily = SF, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 60.dp))
            LazyColumn(Modifier.weight(1f)) {
                items(items, key = { it.key }) { n ->
                    val st = rememberSwipeToDismissBoxState(confirmValueChange = { v -> if (v != SwipeToDismissBoxValue.Settled) NotifService.dismiss(n.key); true })
                    SwipeToDismissBox(st, backgroundContent = {}, modifier = Modifier.padding(vertical = 4.dp)) {
                        val icon = remember(n.pkg) { try { pm.getApplicationIcon(n.pkg).toBmp(64) } catch (_: Throwable) { null } }
                        val app = remember(n.pkg) { try { pm.getApplicationLabel(pm.getApplicationInfo(n.pkg, 0)).toString() } catch (_: Throwable) { "" } }
                        Glass(Modifier.fillMaxWidth().combinedClickable(onClick = { onClose(); sendPI(ctx, n.intent); NotifService.dismiss(n.key) }, onLongClick = { if (n.reply != null) replyTo = n }), RoundedCornerShape(22.dp)) {
                            Column(Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    icon?.let { Image(it, null, Modifier.size(18.dp).clip(CircleShape)) }
                                    Text(app, color = Color.White.copy(alpha = .75f), fontFamily = SF, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp).weight(1f))
                                    Text(SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(n.time)), color = Color.White.copy(alpha = .55f), fontFamily = SF, fontSize = 12.sp)
                                }
                                if (n.title.isNotBlank()) Text(n.title, color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, modifier = Modifier.padding(top = 6.dp))
                                if (n.text.isNotBlank()) Text(n.text, color = Color.White.copy(alpha = .85f), fontFamily = SF, fontSize = 14.sp, maxLines = 3)
                                if (n.reply != null) Text("Répondre", color = ui.accent, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                                    modifier = Modifier.padding(top = 8.dp).clickable { replyTo = n })
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(30.dp)) }
            }
            Box(Modifier.fillMaxWidth().swipeToClose(true, onClose).padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(40.dp, 5.dp).clip(CircleShape).background(Color.White.copy(alpha = .6f))) }
        }
    }
    replyTo?.let { n ->
        var txt by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { replyTo = null }, title = { Text(n.title.ifBlank { "Répondre" }) }, text = { TextField(txt, { txt = it }, placeholder = { Text("Message…") }) },
            confirmButton = { TextButton({ val ok = replyTo(ctx, n, txt); Toast.makeText(ctx, if (ok) "Envoyé ✔" else "Échec", Toast.LENGTH_SHORT).show(); replyTo = null }) { Text("Envoyer") } },
            dismissButton = { TextButton({ replyTo = null }) { Text("Annuler") } })
    }
}

/* ======================= Control centre ======================= */
data class Tile(val label: String, val icon: String, val on: Boolean?, val onClick: () -> Unit)

@Composable
fun ControlCenter(act: MainActivity, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val ui = LocalUi.current
    BackHandler { onClose() }
    var r by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1200); r++ } }
    var torch by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val cm = ctx.getSystemService(CameraManager::class.java)
        val cb = object : CameraManager.TorchCallback() { override fun onTorchModeChanged(id: String, enabled: Boolean) { torch = enabled } }
        try { cm.registerTorchCallback(cb, android.os.Handler(android.os.Looper.getMainLooper())) } catch (_: Throwable) {}
        onDispose { try { cm.unregisterTorchCallback(cb) } catch (_: Throwable) {} }
    }
    val am = remember { ctx.getSystemService(AudioManager::class.java) }
    val nm = remember { ctx.getSystemService(NotificationManager::class.java) }
    val canWrite = remember(r) { Settings.System.canWrite(ctx) }
    val wifi = remember(r) { try { ctx.applicationContext.getSystemService(WifiManager::class.java).isWifiEnabled } catch (_: Throwable) { null } }
    val airplane = remember(r) { Settings.Global.getInt(ctx.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1 }
    val loc = remember(r) { try { if (Build.VERSION.SDK_INT >= 28) ctx.getSystemService(LocationManager::class.java).isLocationEnabled else null } catch (_: Throwable) { null } }
    val rotation = remember(r) { Settings.System.getInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1 }
    val dnd = remember(r) { nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL }
    val ringer = remember(r) { am.ringerMode }
    fun panel(action: String) { onClose(); safeStart(ctx, Intent(action)) }
    fun needWrite() { Toast.makeText(ctx, "Autorise « Modifier les paramètres système » pour Nia", Toast.LENGTH_LONG).show(); safeStart(ctx, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}"))) }

    val tiles = listOf(
        Tile("Lampe", "🔦", torch) { setTorch(ctx, !torch) },
        Tile("Rotation", "⟳", rotation) { if (canWrite) { Settings.System.putInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (rotation) 0 else 1); r++ } else needWrite() },
        Tile("Ne pas déranger", "🌙", dnd) {
            if (nm.isNotificationPolicyAccessGranted) { nm.setInterruptionFilter(if (dnd) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY); r++ }
            else { Toast.makeText(ctx, "Autorise « Ne pas déranger » pour Nia", Toast.LENGTH_LONG).show(); safeStart(ctx, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) } },
        Tile(when (ringer) { AudioManager.RINGER_MODE_NORMAL -> "Sonnerie"; AudioManager.RINGER_MODE_VIBRATE -> "Vibreur"; else -> "Silence" }, when (ringer) { AudioManager.RINGER_MODE_NORMAL -> "🔔"; AudioManager.RINGER_MODE_VIBRATE -> "📳"; else -> "🔕" }, ringer != AudioManager.RINGER_MODE_NORMAL) {
            try { am.ringerMode = if (ringer == AudioManager.RINGER_MODE_NORMAL) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL } catch (_: Throwable) {}; r++ },
        Tile("Mode avion", "✈", airplane) { panel(Settings.ACTION_AIRPLANE_MODE_SETTINGS) },
        Tile("Bluetooth", "ᛒ", null) { panel(Settings.ACTION_BLUETOOTH_SETTINGS) },
        Tile("Localisation", "📍", loc) { panel(Settings.ACTION_LOCATION_SOURCE_SETTINGS) },
        Tile("Capture", "✂", null) { onClose(); android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (LockService.instance?.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT) != true)
                Toast.makeText(ctx, "Active « Nia – Verrouillage » dans Accessibilité", Toast.LENGTH_LONG).show() }, 500) },
        Tile("Verrouiller", "🔒", null) { onClose(); if (!LockService.lock()) Toast.makeText(ctx, "Active « Nia – Verrouillage » dans Accessibilité", Toast.LENGTH_LONG).show() },
        Tile("Partage de connexion", "📶", null) { onClose(); try { ctx.startActivity(Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) { safeStart(ctx, Intent(Settings.ACTION_WIRELESS_SETTINGS)) } },
        Tile("NFC", "◎", null) { panel(Settings.ACTION_NFC_SETTINGS) },
        Tile("Minuteur", "⏱", null) { onClose(); safeStart(ctx, Intent(AlarmClock.ACTION_SET_TIMER)) },
        Tile("Appareil photo", "📷", null) { onClose(); safeStart(ctx, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) },
        Tile("Calculatrice", "🧮", null) { onClose(); try { ctx.startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) {} },
        Tile("Réglages Nia", "⚙", null) { onClose(); act.openPage.value = "root" },
        Tile("Paramètres", "⚙", null) { panel(Settings.ACTION_SETTINGS) },
    )
    Box(Modifier.fillMaxSize().background(Color(0xE6101014)).systemBarsPadding()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date()), color = Color.White, fontFamily = SF, fontWeight = FontWeight.Light, fontSize = 34.sp, modifier = Modifier.weight(1f))
                val (bat, ch) = rememberBattery(); Text("${if (ch) "⚡" else "🔋"} $bat %", color = Color.White, fontFamily = SF, fontSize = 15.sp)
            }
            // big tiles (Wi-Fi / Données)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigTile("Wi‑Fi", if (wifi == true) "Activé" else "Désactivé", "📶", wifi == true, Modifier.weight(1f)) { panel(if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS) }
                BigTile("Données mobiles", "Internet", "⇅", null, Modifier.weight(1f)) { panel(if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_DATA_ROAMING_SETTINGS) }
            }
            Spacer(Modifier.height(14.dp))
            FlowRow(maxItemsInEachRow = 4, horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
                tiles.forEach { t ->
                    Column(Modifier.width(78.dp).clickable { t.onClick() }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(56.dp).clip(CircleShape).background(if (t.on == true) ui.accent else Color.White.copy(alpha = .16f)), contentAlignment = Alignment.Center) {
                            Text(t.icon, color = Color.White, fontSize = 22.sp) }
                        Text(t.label, color = Color.White, fontFamily = SF, fontSize = 11.sp, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 5.dp))
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            // brightness
            Glass(Modifier.fillMaxWidth(), RoundedCornerShape(26.dp)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    var b by remember { mutableFloatStateOf(Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("☀", color = Color.White, fontSize = 18.sp)
                        Slider(b, { v -> b = v; if (canWrite) try {
                            Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                            Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (v * 255).toInt().coerceIn(5, 255)) } catch (_: Throwable) {} },
                            onValueChangeFinished = { if (!canWrite) needWrite() }, modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = .25f)))
                    }
                    var v by remember { mutableFloatStateOf(am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("🔊", fontSize = 16.sp)
                        Slider(v, { x -> v = x; try { am.setStreamVolume(AudioManager.STREAM_MUSIC, (x * am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).toInt(), 0) } catch (_: Throwable) {} },
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = .25f)))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(120.dp)) { MusicWidget('M') }
            Box(Modifier.fillMaxWidth().swipeToClose(true, onClose).padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(40.dp, 5.dp).clip(CircleShape).background(Color.White.copy(alpha = .6f))) }
        }
    }
}

@Composable
fun BigTile(title: String, sub: String, icon: String, on: Boolean?, modifier: Modifier, onClick: () -> Unit) {
    val ui = LocalUi.current
    Row(modifier.height(64.dp).clip(RoundedCornerShape(22.dp)).background(if (on == true) ui.accent else Color.White.copy(alpha = .16f)).clickable { onClick() }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(icon, color = Color.White, fontSize = 20.sp)
        Column(Modifier.padding(start = 10.dp)) {
            Text(title, color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
            Text(sub, color = Color.White.copy(alpha = .8f), fontFamily = SF, fontSize = 12.sp, maxLines = 1)
        }
    }
}
