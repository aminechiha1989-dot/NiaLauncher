package com.amine.nialauncher

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.delay

fun lockReady(ctx: Context) = niaPrefs(ctx).getBoolean("lockscreen", false) && canOverlay(ctx)

/** Banner on the home screen while the Nia lock screen is not active. */
@Composable
fun LockBanner(modifier: Modifier, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    var r by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(3000); r++ } }
    val ready = remember(r) { lockReady(ctx) && LockOverlayService.running }
    val hidden = remember(r) { niaPrefs(ctx).getLong("banner_hide", 0L) > System.currentTimeMillis() }
    if (ready || hidden) return
    Row(modifier.clip(RoundedCornerShape(22.dp)).background(Color(0xF2FF7A00)).clickable { onOpen() }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text("🔒", fontSize = 22.sp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Écran verrouillé Nia : pas encore activé", color = Color.White, fontFamily = SF, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text("Touche ici · 1 minute, étape par étape", color = Color.White.copy(alpha = .92f), fontFamily = SF, fontSize = 13.sp)
        }
        Text("✕", color = Color.White, fontSize = 16.sp, modifier = Modifier.clickable { niaPrefs(ctx).edit().putLong("banner_hide", System.currentTimeMillis() + 24 * 3600_000L).apply(); r++ }.padding(6.dp))
    }
}

/** Full-screen, one-step-at-a-time activation; each step turns green by itself when done. */
@Composable
fun LockWizard(act: MainActivity, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    val ui = LocalUi.current
    BackHandler { onClose() }
    var r by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); r++ } }
    var oppoDone by remember { mutableStateOf(p.getBoolean("wz_oppo", false)) }
    val overlay = remember(r) { canOverlay(ctx) }
    val notif = remember(r) { NotificationManagerCompat.from(ctx).areNotificationsEnabled() }
    val batt = remember(r) { try { ctx.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName) } catch (_: Throwable) { false } }
    val on = remember(r) { p.getBoolean("lockscreen", false) && LockOverlayService.running }
    val version = remember { try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (_: Throwable) { "?" } }
    val startedAt = remember { mutableLongStateOf(0L) }
    val off = remember(r) { p.getLong("dg_off", 0L) }; val shown = remember(r) { p.getLong("dg_shown", 0L) }
    val secure = remember { try { ctx.getSystemService(android.app.KeyguardManager::class.java).isDeviceSecure } catch (_: Throwable) { false } }

    data class Step(val done: Boolean, val title: String, val why: String, val button: String, val action: () -> Unit)
    val steps = listOf(
        Step(overlay, "Autoriser l'affichage par-dessus", "Sur la page qui s'ouvre, trouve « Nia OS » et active l'interrupteur, puis reviens ici.", "Ouvrir") {
            safeStart(ctx, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))) },
        Step(notif, "Autoriser les notifications", "Touche « Autoriser » dans la fenêtre qui apparaît.", "Autoriser") {
            if (Build.VERSION.SDK_INT >= 33) act.askPerm(Manifest.permission.POST_NOTIFICATIONS)
            else safeStart(ctx, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) },
        Step(batt || p.getBoolean("wz_skipbatt", false), "Batterie : sans restriction", "Choisis « Autoriser » pour que ColorOS ne coupe pas Nia quand l'écran est éteint.", "Ouvrir") {
            @Suppress("BatteryLife") safeStart(ctx, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))) },
        Step(oppoDone, "Autorisations Oppo", "Dans la page qui s'ouvre (ou Paramètres › Applications › Nia OS › Autorisations › Autres autorisations), active « Afficher sur l'écran de verrouillage » et « Fenêtres pop-up ». Puis touche « C'est fait ».", "Ouvrir") {
            openColorOs(ctx, listOf("com.coloros.safecenter" to "com.coloros.safecenter.permission.floatwindow.FloatWindowListActivity",
                "com.oplus.safecenter" to "com.oplus.safecenter.permission.floatwindow.FloatWindowListActivity")) },
        Step(on, "Activer l'écran verrouillé Nia", "Nia démarre son service et s'affichera à chaque allumage de l'écran.", "Activer") {
            if (!canOverlay(ctx)) return@Step
            p.edit().putBoolean("lockscreen", true).putInt("lk_mode", 0).apply(); NiaLock.start(ctx); startedAt.longValue = System.currentTimeMillis(); NiaState.bump() },
    )
    val current = steps.indexOfFirst { !it.done }.let { if (it < 0) steps.size else it }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0E1A33), Color(0xFF0B0B10)))).systemBarsPadding()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Fermer", color = ui.accent, fontFamily = SF, fontSize = 16.sp, modifier = Modifier.clickable { onClose() }.padding(6.dp))
                Spacer(Modifier.weight(1f)); Text("Nia OS $version", color = Color.White.copy(alpha = .5f), fontFamily = SF, fontSize = 12.sp)
            }
            Text("Activer l'écran verrouillé", color = Color.White, fontFamily = SF, fontWeight = FontWeight.Bold, fontSize = 28.sp, modifier = Modifier.padding(top = 10.dp))
            Text("Fais les étapes dans l'ordre. Chaque ligne devient verte toute seule quand c'est bon.", color = Color.White.copy(alpha = .75f), fontFamily = SF, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp, bottom = 16.dp))
            steps.forEachIndexed { i, s ->
                val active = i == current
                Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(20.dp))
                    .background(if (s.done) Color(0x2234C759) else if (active) Color.White.copy(alpha = .12f) else Color.White.copy(alpha = .05f)).padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(30.dp).clip(CircleShape).background(if (s.done) IOS.green else if (active) ui.accent else Color.White.copy(alpha = .2f)), contentAlignment = Alignment.Center) {
                            Text(if (s.done) "✓" else "${i + 1}", color = Color.White, fontFamily = SF, fontWeight = FontWeight.Bold) }
                        Text(s.title, color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f).padding(start = 12.dp))
                    }
                    if (active) {
                        Text(s.why, color = Color.White.copy(alpha = .8f), fontFamily = SF, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp, start = 42.dp))
                        Row(Modifier.padding(top = 12.dp, start = 42.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.clip(RoundedCornerShape(50)).background(ui.accent).clickable { s.action() }.padding(horizontal = 22.dp, vertical = 10.dp)) {
                                Text(s.button, color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold) }
                            if (i == 3) Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = .15f)).clickable { oppoDone = true; p.edit().putBoolean("wz_oppo", true).apply() }.padding(horizontal = 18.dp, vertical = 10.dp)) {
                                Text("C'est fait", color = Color.White, fontFamily = SF) }
                            if (i == 2) Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = .15f)).clickable { p.edit().putBoolean("wz_skipbatt", true).apply(); r++ }.padding(horizontal = 18.dp, vertical = 10.dp)) {
                                Text("Passer", color = Color.White, fontFamily = SF) }
                        }
                    }
                }
            }
            if (current >= steps.size) {
                Spacer(Modifier.height(14.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = .1f)).padding(16.dp)) {
                    Text("Dernière étape : le test", color = Color.White, fontFamily = SF, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("Appuie sur le bouton marche/arrêt pour éteindre l'écran, attends 2 secondes, rallume-le, puis reviens ici.", color = Color.White.copy(alpha = .8f), fontFamily = SF, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                    val tested = off > startedAt.longValue && off > 0L
                    val result = when {
                        !tested -> "⏳ En attente du test…"
                        shown >= off -> "✅ Ça marche : l'écran Nia s'est affiché."
                        else -> "❌ ColorOS a bloqué l'écran Nia."
                    }
                    Text(result, color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.padding(top = 12.dp))
                    if (tested && shown < off) {
                        Text("Solution : passer en mode « Remplacer Oppo ». Nia dessinera sa propre fenêtre." + if (secure) " Comme ton téléphone a un code, tu verras le code Oppo puis l'écran Nia. Pour ne voir que Nia, règle le verrouillage Oppo sur « Glisser »." else "",
                            color = Color.White.copy(alpha = .85f), fontFamily = SF, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                        Box(Modifier.padding(top = 10.dp).clip(RoundedCornerShape(50)).background(ui.accent).clickable { p.edit().putInt("lk_mode", 1).apply(); startedAt.longValue = System.currentTimeMillis(); NiaState.bump() }
                            .padding(horizontal = 22.dp, vertical = 10.dp)) { Text("Passer en « Remplacer Oppo » et retester", color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold) }
                    }
                    if (secure) Text("Note : ton téléphone a un code Oppo. Android affiche toujours le code d'Oppo en dernier rempart : Nia s'affiche au-dessus quand ColorOS l'autorise.",
                        color = Color.White.copy(alpha = .6f), fontFamily = SF, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
                    Box(Modifier.padding(top = 12.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = .15f)).clickable { act.openPage.value = "lockedit" }.padding(horizontal = 18.dp, vertical = 10.dp)) {
                        Text("Personnaliser mon écran verrouillé", color = Color.White, fontFamily = SF) }
                }
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}
