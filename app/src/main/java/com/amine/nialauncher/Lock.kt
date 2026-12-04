package com.amine.nialauncher

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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

val LOCK_COLORS = listOf(0xFFFFFFFF, 0xFFF2F2F7, 0xFFFFD60A, 0xFFFF9F0A, 0xFFFF375F, 0xFFBF5AF2, 0xFF64D2FF, 0xFF30D158, 0xFF000000).map { it.toInt() }
val LOCK_SIZES = listOf("Compacte" to 70, "Standard" to 100, "Grande" to 130)

class LockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(false) }
        @Suppress("DEPRECATION")
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_FULLSCREEN)
        try { getSystemService(NotificationManager::class.java).cancel(8) } catch (_: Throwable) {}
        niaPrefs(this).edit().putLong("dg_shown", System.currentTimeMillis()).putString("dg_how", "écran Nia (au-dessus d'Oppo)").apply()
        setContent { BackHandler { }; IosLock(onUnlock = { unlock(it) }, onCustomize = {
            unlock { try { startActivity(Intent(this, MainActivity::class.java).putExtra("open", "lock").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) {} } }) }
    }
    private fun unlock(after: (() -> Unit)?) {
        val km = getSystemService(KeyguardManager::class.java)
        if (km != null && km.isKeyguardLocked) {
            km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() { after?.invoke(); finish() }
            })
        } else { after?.invoke(); finish() }
    }
}

@Composable
fun IosLock(onUnlock: ((() -> Unit)?) -> Unit, onCustomize: () -> Unit = {}, requirePin: Boolean = false) {
    var askPin by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val tryUnlock: ((() -> Unit)?) -> Unit = { after -> if (requirePin) { pending = after; askPin = true } else onUnlock(after) }
    Box {
        IosLockFace(tryUnlock, onCustomize)
        if (askPin) PinPad(onOk = { askPin = false; onUnlock(pending) }, onCancel = { askPin = false })
    }
}

@Composable
fun IosLockFace(onUnlock: ((() -> Unit)?) -> Unit, onCustomize: () -> Unit) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    val font = clockFont(p.getInt("lk_font", 0))
    val weight = WEIGHTS[p.getInt("lk_weight", 6).coerceIn(0, WEIGHTS.size - 1)]
    val size = p.getInt("lk_px", LOCK_SIZES[p.getInt("lk_size", 1).coerceIn(0, 2)].second)
    val dim = p.getInt("dim_lock", 0) / 100f
    val align = when (p.getInt("align_lock", 1)) { 0 -> Alignment.TopCenter; 2 -> Alignment.BottomCenter; else -> Alignment.Center }
    val color = Color(p.getInt("lk_color", LOCK_COLORS[0]))
    val showWidgets = p.getBoolean("lk_widgets", true); val showNotifs = p.getBoolean("lk_notifs", true); val showButtons = p.getBoolean("lk_buttons", true)
    val msg = p.getString("lk_msg", "") ?: ""
    val wallKey = (p.getString("wall_lock", "same") ?: "same").let { if (it == "same") p.getString("wall_home", "ios") ?: "ios" else it }
    val wall by produceState<ImageBitmap?>(WallCache.map[wallKey]?.asImageBitmap(), wallKey) { value = withContext(Dispatchers.Default) { wallBitmap(ctx, wallKey)?.asImageBitmap() } }
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(1000) } }
    val (bat, charging) = rememberBattery()
    val events by produceState(emptyList<Pair<String, Long>>()) { value = withContext(Dispatchers.IO) { nextEvents(ctx, 1) } }
    val alarm = remember { try { ctx.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime?.let { SimpleDateFormat("EEE HH:mm", Locale.FRANCE).format(Date(it)) } } catch (_: Throwable) { null } }
    var torch by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    val notifs = if (showNotifs) NotifService.items.take(3) else emptyList()

    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
        detectVerticalDragGestures(onDragEnd = { if (drag < -140f) onUnlock(null); drag = 0f }) { _, d -> drag += d }
    }.pointerInput(Unit) { detectTapGestures(onLongPress = { onCustomize() }) }) {
        wall?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = align) }
        if (dim > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x55000000), Color.Transparent, Color.Transparent, Color(0x66000000)))))
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("🔒", fontSize = 16.sp, modifier = Modifier.padding(top = 10.dp))
            Text(SimpleDateFormat("EEEE d MMMM", Locale.FRANCE).format(now).replaceFirstChar { it.uppercase() }, color = color.copy(alpha = .92f),
                fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, modifier = Modifier.padding(top = 10.dp))
            Text(SimpleDateFormat("HH:mm", Locale.FRANCE).format(now), color = color, fontFamily = font, fontWeight = weight, fontSize = size.sp,
                lineHeight = (size * 1.05f).sp, textAlign = TextAlign.Center)
            if (showWidgets) Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (p.contains("w_temp")) LockChip("${Weather.emoji(p.getInt("w_code", 0))} ${p.getInt("w_temp", 0)}°")
                LockChip("${if (charging) "⚡" else "🔋"} $bat %")
                alarm?.let { LockChip("⏰ $it") }
                events.firstOrNull()?.let { (t, b) -> LockChip("📅 ${SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(b))} ${t.take(14)}") }
            }
            if (msg.isNotBlank()) Text(msg, color = color.copy(alpha = .9f), fontFamily = SF, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
            Spacer(Modifier.weight(1f))
            notifs.forEach { n -> LockNotif(n) { onUnlock { sendPI(ctx, n.intent); NotifService.dismiss(n.key) } } }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (showButtons) Glass(Modifier.size(52.dp).clickable { torch = !torch; setTorch(ctx, torch) }, CircleShape, tint = !torch) {
                    Text("🔦", fontSize = 20.sp, modifier = Modifier.align(Alignment.Center)) }
                Spacer(Modifier.weight(1f))
                if (showButtons) Glass(Modifier.size(52.dp).clickable {
                    try { ctx.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) { onUnlock { safeStart(ctx, Intent(MediaStore.ACTION_IMAGE_CAPTURE)) } }
                }, CircleShape, tint = true) { Text("📷", fontSize = 20.sp, modifier = Modifier.align(Alignment.Center)) }
            }
            Text("Balayez vers le haut pour ouvrir · appui long pour personnaliser", color = Color.White.copy(alpha = .75f), fontFamily = SF, fontSize = 13.sp)
            Box(Modifier.padding(top = 8.dp, bottom = 10.dp).size(134.dp, 5.dp).clip(CircleShape).background(Color.White))
        }
    }
}

@Composable
fun LockChip(t: String) = Glass(shape = RoundedCornerShape(50)) {
    Text(t, color = Color.White, fontFamily = SF, fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
}

@Composable
fun LockNotif(n: NItem, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val icon = remember(n.pkg) { try { ctx.packageManager.getApplicationIcon(n.pkg).toBmp(64) } catch (_: Throwable) { null } }
    val app = remember(n.pkg) { try { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(n.pkg, 0)).toString() } catch (_: Throwable) { "" } }
    Glass(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onClick() }, RoundedCornerShape(22.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            icon?.let { Image(it, null, Modifier.size(36.dp).clip(RoundedCornerShape(9.dp))) }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Row { Text(n.title.ifBlank { app }, color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, modifier = Modifier.weight(1f))
                    Text(SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(n.time)), color = Color.White.copy(alpha = .6f), fontFamily = SF, fontSize = 12.sp) }
                Text(n.text, color = Color.White.copy(alpha = .85f), fontFamily = SF, fontSize = 13.sp, maxLines = 2)
            }
        }
    }
}

fun setTorch(ctx: Context, on: Boolean) {
    try {
        val cm = ctx.getSystemService(CameraManager::class.java)
        val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } ?: return
        cm.setTorchMode(id, on)
    } catch (_: Throwable) {}
}


@Composable
fun PinPad(onOk: () -> Unit, onCancel: () -> Unit) {
    val ctx = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Color(0xE6000000)).systemBarsPadding(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (wrong) "Code incorrect" else "Saisir le code", color = Color.White, fontFamily = SF, fontSize = 20.sp)
            Row(Modifier.padding(vertical = 18.dp)) { repeat(4) { i -> Box(Modifier.padding(8.dp).size(14.dp).clip(CircleShape).background(if (i < pin.length) Color.White else Color(0x44FFFFFF))) } }
            listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "⌫")).forEach { row ->
                Row {
                    row.forEach { k ->
                        Box(Modifier.padding(10.dp).size(78.dp).clip(CircleShape).background(if (k.isEmpty()) Color.Transparent else Color(0x33FFFFFF)).clickable(enabled = k.isNotEmpty()) {
                            if (k == "⌫") pin = pin.dropLast(1) else if (pin.length < 4) {
                                pin += k
                                if (pin.length == 4) { if (LockOverlay.checkPin(ctx, pin)) onOk() else { wrong = true; pin = "" } }
                            }
                        }, contentAlignment = Alignment.Center) { Text(k, color = Color.White, fontFamily = SF, fontSize = 32.sp) }
                    }
                }
            }
            Text("Annuler", color = Color.White, fontFamily = SF, fontSize = 17.sp, modifier = Modifier.padding(top = 16.dp).clickable { onCancel() })
        }
    }
}
