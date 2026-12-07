@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.amine.nialauncher

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/* ======================= iOS settings look ======================= */
data class SC(val bg: Color, val cell: Color, val text: Color, val sub: Color, val sep: Color)
val LocalSC = compositionLocalOf { SC(Color.Black, Color(0xFF1C1C1E), Color.White, Color(0xFF8E8E93), Color(0xFF38383A)) }
fun scFor(dark: Boolean) = if (dark) SC(Color(0xFF0F0F12), Color(0xFF1E1E22), Color.White, Color(0xFF9A9AA2), Color(0xFF2E2E34))
else SC(Color(0xFFF1F2F6), Color.White, Color(0xFF15161A), Color(0xFF8A8C94), Color(0xFFE6E7EB))

data class Pg(val id: String, val title: String, val icon: String, val color: Color, val group: Int)
val PAGES = listOf(
    Pg("wallpaper", "Fond d'écran", "❀", IOS.cyan, 1), Pg("lock", "Écran verrouillé", "🔒", IOS.indigo, 1),
    Pg("home", "Écran d'accueil", "▦", IOS.blue, 1), Pg("appearance", "Personnalisation", "◐", IOS.purple, 1),
    Pg("notifications", "Notifications", "🔔", IOS.red, 2), Pg("widgets", "Widgets", "▤", IOS.orange, 2), Pg("weather", "Météo", "☁", IOS.cyan, 2),
    Pg("search", "Recherche", "🔍", IOS.gray, 2), Pg("gestures", "Gestes", "✋", IOS.teal, 2), Pg("screentime", "Temps d'écran", "⏳", IOS.purple, 2),
    Pg("repair", "Dépannage écran verrouillé", "🛠", IOS.red, 3), Pg("privacy", "Confidentialité et sécurité", "✋", IOS.blue, 3), Pg("battery", "Batterie et autorisations", "▮", IOS.green, 3), Pg("general", "Général", "⚙", IOS.gray, 3),
)

@Composable
fun IosSettings(act: MainActivity, apps: List<App>, start: String, onClose: () -> Unit) {
    val ui = LocalUi.current
    val stack = remember { mutableStateListOf<String>().apply { add("root"); if (start != "root") add(start) } }
    BackHandler { if (stack.size > 1) stack.removeAt(stack.size - 1) else onClose() }
    val sc = scFor(ui.darkSettings)
    CompositionLocalProvider(LocalSC provides sc) {
        Box(Modifier.fillMaxSize().background(sc.bg).systemBarsPadding()) {
            val page = stack.last()
            key(page) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                    Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (stack.size > 1) "‹ ${if (stack.size > 2) PAGES.firstOrNull { it.id == stack[stack.size - 2] }?.title ?: "Retour" else "Réglages"}" else "‹ Accueil",
                            color = IOS.blue, fontFamily = SF, fontSize = 17.sp, maxLines = 1,
                            modifier = Modifier.clickable { if (stack.size > 1) stack.removeAt(stack.size - 1) else onClose() }.padding(vertical = 8.dp))
                        Spacer(Modifier.weight(1f))
                        if (stack.size > 1) Text("OK", color = IOS.blue, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.clickable { onClose() }.padding(8.dp))
                    }
                    val title = when (page) { "root" -> "Paramètres"; "setup" -> "Configuration"; else -> PAGES.firstOrNull { it.id == page }?.title ?: "" }
                    Text(title, color = sc.text, fontFamily = SF, fontWeight = FontWeight.Bold, fontSize = if (page == "root") 34.sp else 28.sp, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                    when (page) {
                        "root" -> RootPage { stack.add(it) }
                        "setup" -> SetupPage(act)
                        "wallpaper" -> WallpaperPage(act)
                        "lock" -> LockPage(act)
                        "home" -> HomePage(act)
                        "appearance" -> AppearancePage()
                        "notifications" -> NotificationsPage()
                        "widgets" -> WidgetsPage(act)
                        "weather" -> WeatherPage()
                        "search" -> SearchPage(act)
                        "gestures" -> GesturesPage()
                        "screentime" -> ScreenTimePage(apps)
                        "privacy" -> PrivacyPage(apps)
                        "battery" -> PermissionsPage(act)
                        "general" -> GeneralPage(act)
                        "repair" -> RepairPage(act)
                    }
                    Spacer(Modifier.height(50.dp))
                }
            }
        }
    }
}

/* ---------------- building blocks ---------------- */
@Composable fun Header(t: String) = Text(t.uppercase(), color = LocalSC.current.sub, fontFamily = SF, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp, top = 22.dp, bottom = 7.dp))
@Composable fun Footer(t: String) = Text(t, color = LocalSC.current.sub, fontFamily = SF, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 7.dp))

@Composable
fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(LocalSC.current.cell), content = content)
}
@Composable fun Sep(indent: Boolean = true) = Box(Modifier.fillMaxWidth().padding(start = if (indent) 58.dp else 16.dp).height(0.5.dp).background(LocalSC.current.sep))

@Composable
fun IconSq(icon: String, color: Color) = Box(Modifier.size(32.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
    Text(icon, color = Color.White, fontSize = 15.sp, fontFamily = SF, fontWeight = FontWeight.Bold)
}

@Composable
fun Cell(title: String, icon: String? = null, color: Color = IOS.gray, value: String? = null, chevron: Boolean = true, titleColor: Color? = null, sub: String? = null, onClick: (() -> Unit)? = null) {
    val sc = LocalSC.current
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable { onClick() } else Modifier).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { IconSq(icon, color); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, color = titleColor ?: sc.text, fontFamily = SF, fontSize = 17.sp)
            if (sub != null) Text(sub, color = sc.sub, fontFamily = SF, fontSize = 13.sp)
        }
        if (value != null) Text(value, color = sc.sub, fontFamily = SF, fontSize = 17.sp, maxLines = 1)
        if (chevron && onClick != null) Text("  ›", color = sc.sub, fontSize = 22.sp)
    }
}

@Composable
fun ToggleCell(title: String, checked: Boolean, icon: String? = null, color: Color = IOS.gray, sub: String? = null, onChange: (Boolean) -> Unit) {
    val sc = LocalSC.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { IconSq(icon, color); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, color = sc.text, fontFamily = SF, fontSize = 17.sp)
            if (sub != null) Text(sub, color = sc.sub, fontFamily = SF, fontSize = 13.sp)
        }
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = LocalUi.current.accent, checkedThumbColor = Color.White, checkedBorderColor = LocalUi.current.accent,
            uncheckedTrackColor = Color(0x33787880), uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent))
    }
}

@Composable
fun Segmented(options: List<String>, sel: Int, onSel: (Int) -> Unit) {
    val sc = LocalSC.current
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(9.dp)).background(Color(0x3D767680)).padding(2.dp)) {
        options.forEachIndexed { i, o ->
            Box(Modifier.weight(1f).clip(RoundedCornerShape(7.dp)).background(if (i == sel) (if (sc.cell == Color.White) Color.White else Color(0xFF636366)) else Color.Transparent)
                .clickable { onSel(i) }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                Text(o, color = sc.text, fontFamily = SF, fontWeight = if (i == sel) FontWeight.SemiBold else FontWeight.Normal, fontSize = 13.sp, maxLines = 1)
            }
        }
    }
}

@Composable
fun Status(ok: Boolean?, title: String, sub: String? = null, onClick: () -> Unit) =
    Cell(title, icon = when (ok) { true -> "✓"; false -> "!"; null -> "›" }, color = when (ok) { true -> IOS.green; false -> IOS.orange; null -> IOS.blue },
        value = when (ok) { true -> "OK"; false -> "À faire"; null -> null }, sub = sub, onClick = onClick)

@Composable
fun rememberPrefs(): Pair<android.content.SharedPreferences, Int> {
    val ctx = LocalContext.current
    return remember { niaPrefs(ctx) } to NiaState.tick.intValue
}
fun android.content.SharedPreferences.set(f: android.content.SharedPreferences.Editor.() -> Unit) { edit().apply(f).apply(); NiaState.bump() }

/* ---------------- Root ---------------- */
@Composable
fun RootPage(go: (String) -> Unit) {
    val ctx = LocalContext.current
    val sc = LocalSC.current
    var q by remember { mutableStateOf("") }
    var r by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(2000); r++ } }
    val todo = remember(r) { setupTodo(ctx).count { !it } }
    // search
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0x3D767680)).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("🔍", fontSize = 13.sp)
        BasicTextField(q, { q = it }, singleLine = true, textStyle = TextStyle(color = sc.text, fontFamily = SF, fontSize = 17.sp), cursorBrush = SolidColor(IOS.blue),
            modifier = Modifier.weight(1f).padding(start = 8.dp),
            decorationBox = { inner -> if (q.isEmpty()) Text("Rechercher", color = sc.sub, fontFamily = SF, fontSize = 17.sp); inner() })
    }
    if (q.isNotBlank()) {
        Spacer(Modifier.height(16.dp))
        Group { PAGES.filter { it.title.contains(q, true) }.forEachIndexed { i, pg -> if (i > 0) Sep(); Cell(pg.title, pg.icon, pg.color) { go(pg.id) } } }
        return
    }
    Spacer(Modifier.height(16.dp))
    Group {
        Row(Modifier.fillMaxWidth().clickable { go("setup") }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(60.dp).clip(CircleShape).background(Brush.linearGradient(listOf(IOS.blue, IOS.purple))), contentAlignment = Alignment.Center) {
                Text("N", color = Color.White, fontFamily = SF, fontWeight = FontWeight.Bold, fontSize = 28.sp) }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text("Nia OS", color = sc.text, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 21.sp)
                Text("Inspiré de ColorOS 16", color = sc.sub, fontFamily = SF, fontSize = 13.sp)
            }
            Text("›", color = sc.sub, fontSize = 22.sp)
        }
        if (todo > 0) { Sep(false); Cell("Terminer la configuration", value = "$todo", titleColor = sc.text) { go("setup") } }
        if (!remember(r) { lockReady(ctx) }) { Sep(false); Cell("🔒 Activer l'écran verrouillé Nia", titleColor = IOS.orange, value = "Désactivé") { (ctx as? MainActivity)?.openPage?.value = "lockwizard" } }
    }
    listOf(1, 2, 3).forEach { g ->
        Spacer(Modifier.height(26.dp))
        Group { PAGES.filter { it.group == g }.forEachIndexed { i, pg -> if (i > 0) Sep(); Cell(pg.title, pg.icon, pg.color) { go(pg.id) } } }
    }
}

fun setupTodo(ctx: Context): List<Boolean> {
    val p = niaPrefs(ctx)
    return listOf(isDefaultLauncher(ctx), NotifService.enabled(ctx), (p.getString("w_city", "") ?: "").isNotBlank(), p.getBoolean("lockscreen", false) && canOverlay(ctx))
}

@Composable
fun SetupPage(act: MainActivity) {
    val ctx = LocalContext.current
    var r by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1500); r++ } }
    val s = remember(r) { setupTodo(ctx) }
    Footer("Touche chaque ligne orange, accepte, puis reviens ici. Les lignes deviennent vertes toutes seules.")
    Spacer(Modifier.height(10.dp))
    Group {
        Status(s[0], "Nia comme écran d'accueil", "Choisis « Nia Launcher »") { safeStart(ctx, Intent(Settings.ACTION_HOME_SETTINGS)) }; Sep()
        Status(s[1], "Notifications, badges et musique", "Active « Nia Launcher – Notifications »") { safeStart(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }; Sep()
        Status(s[2], "Ta ville pour la météo") { }
    }
    if (!s[2]) { Header("Météo"); WeatherPage() }
    Header("Écran verrouillé")
    LockSteps(act)
}

/* ---------------- Wallpaper ---------------- */
@Composable
fun Thumb(key: String, modifier: Modifier) {
    val ctx = LocalContext.current
    val img by produceState<ImageBitmap?>(null, key, NiaState.tick.intValue) { value = withContext(Dispatchers.Default) { wallBitmap(ctx, key)?.asImageBitmap() } }
    Box(modifier.background(Color.DarkGray)) { img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
}

@Composable
fun WallpaperPage(act: MainActivity) {
    val ctx = LocalContext.current
    val (p, t) = rememberPrefs()
    val scope = rememberCoroutineScope()
    val home = remember(t) { p.getString("wall_home", "ios") ?: "ios" }
    val lockRaw = remember(t) { p.getString("wall_lock", "same") ?: "same" }
    val lock = if (lockRaw == "same") home else lockRaw
    var target by remember { mutableIntStateOf(0) } // 0 les deux, 1 verrouillé, 2 accueil
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf("Écran verrouillé" to lock, "Écran d'accueil" to home).forEach { (n, k) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(120.dp, 240.dp).clip(RoundedCornerShape(18.dp))) {
                    Thumb(k, Modifier.fillMaxSize())
                    if (n.startsWith("Écran v")) Text("12:34", color = Color.White, fontFamily = clockFont(p.getInt("lk_font", 0)), fontWeight = WEIGHTS[p.getInt("lk_weight", 6).coerceIn(0, 8)],
                        fontSize = 32.sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = 26.dp))
                    else Glass(Modifier.align(Alignment.BottomCenter).padding(8.dp).fillMaxWidth().height(26.dp), RoundedCornerShape(10.dp)) {}
                }
                Text(n, color = LocalSC.current.sub, fontFamily = SF, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
    Header("Appliquer à")
    Segmented(listOf("Les deux", "Verrouillé", "Accueil"), target) { target = it }
    fun applyWall(k: String) {
        p.set { when (target) { 0 -> { putString("wall_home", k); putString("wall_lock", "same") }; 1 -> putString("wall_lock", k); else -> putString("wall_home", k) } }
        syncSystemWallpaper(ctx)
    }
    Header("Collection Nia")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SCENES.forEach { (k, n) ->
            Column(Modifier.clickable { applyWall(k) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Thumb(k, Modifier.size(70.dp, 126.dp).clip(RoundedCornerShape(12.dp)).border(if (k == home || k == lock) 2.dp else 0.dp, IOS.blue, RoundedCornerShape(12.dp)))
                Text(n, color = LocalSC.current.text, fontFamily = SF, fontSize = 11.sp)
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    Group {
        Cell("Choisir une photo", "🖼", IOS.blue) { act.pickWallpaper(when (target) { 0 -> "both"; 1 -> "lock"; else -> "home" }) }; Sep()
        Cell("Utiliser aussi comme fond d'écran du système", "📱", IOS.gray) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { try {
                    val wm = android.app.WallpaperManager.getInstance(ctx)
                    wm.setBitmap(wallBitmap(ctx, home), null, true, android.app.WallpaperManager.FLAG_SYSTEM)
                    wm.setBitmap(wallBitmap(ctx, lock), null, true, android.app.WallpaperManager.FLAG_LOCK); true } catch (_: Throwable) { false } }
                Toast.makeText(ctx, if (ok) "Fond d'écran appliqué ✔" else "Échec", Toast.LENGTH_SHORT).show()
            }
        }
    }
    Header("Cadrage et luminosité")
    Group {
        listOf("home" to "Écran d'accueil", "lock" to "Écran verrouillé").forEachIndexed { i, (k, n) ->
            if (i > 0) Sep(false)
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(n, color = LocalSC.current.text, fontFamily = SF, fontSize = 17.sp)
                Segmented(listOf("Haut", "Centre", "Bas"), remember(t) { p.getInt("align_$k", 1) }) { v -> p.set { putInt("align_$k", v) } }
                var d by remember(t) { mutableFloatStateOf(p.getInt("dim_$k", 0).toFloat()) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("☀", color = LocalSC.current.sub)
                    Slider(d, { d = it }, valueRange = 0f..70f, onValueChangeFinished = { p.set { putInt("dim_$k", d.toInt()) } }, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                    Text("🌙", color = LocalSC.current.sub)
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    Group { ToggleCell("Appliquer aussi au téléphone (accueil et écran verrouillé Oppo)", remember(t) { p.getBoolean("syncwall", true) }) { v -> p.set { putBoolean("syncwall", v) }; if (v) syncSystemWallpaper(ctx) } }
    Footer("Activé : le fond choisi s'affiche aussi sur l'écran verrouillé d'origine d'Oppo, même sans l'écran verrouillé Nia. L'heure d'Oppo, elle, ne peut être changée que dans les réglages d'Oppo.")
}

/* ---------------- Lock screen ---------------- */
@Composable
fun LockSteps(act: MainActivity) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    var r by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1500); r++ } }
    val overlay = remember(r) { canOverlay(ctx) }
    val notifs = remember(r) { NotificationManagerCompat.from(ctx).areNotificationsEnabled() }
    val fsi = remember(r) { if (Build.VERSION.SDK_INT >= 34) ctx.getSystemService(android.app.NotificationManager::class.java).canUseFullScreenIntent() else true }
    val battery = remember(r) { try { ctx.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName) } catch (_: Throwable) { false } }
    val on = remember(r) { p.getBoolean("lockscreen", false) }
    Group {
        Status(overlay, "Afficher par-dessus les autres apps") { safeStart(ctx, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))) }; Sep()
        Status(notifs, "Notifications de Nia") { if (Build.VERSION.SDK_INT >= 33) act.askPerm(Manifest.permission.POST_NOTIFICATIONS) else safeStart(ctx, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }; Sep()
        if (Build.VERSION.SDK_INT >= 34) { Status(fsi, "Notifications plein écran") { safeStart(ctx, Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${ctx.packageName}"))) }; Sep() }
        Status(battery, "Batterie sans restriction") { @Suppress("BatteryLife") safeStart(ctx, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))) }; Sep()
        Status(null, "Oppo : démarrage automatique") { openColorOs(ctx, listOf("com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity", "com.oplus.safecenter" to "com.oplus.safecenter.startupapp.StartupAppListActivity")) }; Sep()
        Status(null, "Oppo : fenêtres pop-up / écran verrouillé") { openColorOs(ctx, listOf("com.coloros.safecenter" to "com.coloros.safecenter.permission.floatwindow.FloatWindowListActivity", "com.oplus.safecenter" to "com.oplus.safecenter.permission.floatwindow.FloatWindowListActivity")) }; Sep()
        ToggleCell("Écran verrouillé Nia", on, "🔒", IOS.indigo) {
            if (it && !overlay) { Toast.makeText(ctx, "Autorise d'abord « Afficher par-dessus les autres apps »", Toast.LENGTH_SHORT).show(); return@ToggleCell }
            p.edit().putBoolean("lockscreen", it).apply(); if (it) NiaLock.start(ctx) else NiaLock.stop(ctx); r++
        }
    }
    Footer("Oppo : Paramètres › Applications › Nia Launcher › Autorisations › Autres autorisations › coche « Afficher sur l'écran de verrouillage » et « Fenêtres pop-up ». Ton code ou ton empreinte reste demandé.")
}

fun openColorOs(ctx: Context, comps: List<Pair<String, String>>) {
    for ((pk, cl) in comps) { try { ctx.startActivity(Intent().setComponent(ComponentName(pk, cl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: Throwable) {} }
    safeStart(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
}

@Composable
fun LockPage(act: MainActivity) {
    val ctx = LocalContext.current
    val (p, t) = rememberPrefs()
    val prof = remember(t) { Profiles.active(p) }
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    val sc = .5f
    // live preview of the current lock screen
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.size((conf.screenWidthDp * sc).dp, (conf.screenHeightDp * sc).dp).clip(RoundedCornerShape(24.dp)).clickable { act.openPage.value = "lockedit" }) {
            Box(Modifier.requiredSize(conf.screenWidthDp.dp, conf.screenHeightDp.dp).graphicsLayer { scaleX = sc; scaleY = sc }) { LockFace(prof, live = false) }
        }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(IOS.blue).clickable { act.openPage.value = "lockedit" }.padding(14.dp), contentAlignment = Alignment.Center) {
            Text("Personnaliser", color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 17.sp) }
        Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(LocalSC.current.cell).clickable { act.openPage.value = "lockstudio" }.padding(14.dp), contentAlignment = Alignment.Center) {
            Text("Mes écrans", color = IOS.blue, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 17.sp) }
    }
    Footer("Personnaliser : touche l'heure (police, épaisseur, taille, couleur), la ligne du haut (date, météo, rendez-vous, batterie) ou les widgets ; balaye à gauche/droite pour les filtres ; « Photo » pour ta photo. Sur l'écran verrouillé, un appui long ouvre aussi « Mes écrans ».")
    Spacer(Modifier.height(6.dp))
    Group { Cell("Assistant d'activation (pas à pas)", "🚀", IOS.orange) { act.openPage.value = "lockwizard" }; Sep(); Cell("Ça ne marche pas ? Dépannage automatique", "🛠", IOS.red) { act.openPage.value = "repair" }; Sep(); Cell("Tester maintenant", "👁", IOS.blue) { if (LockOverlay.mode(ctx) == 1) LockOverlay.show(ctx) else NiaLock.show(ctx) } }
    Header("Activation")
    LockSteps(act)
    LockModeAndDiag()
}

/* ---------------- Home screen ---------------- */
@Composable
fun HomePage(act: MainActivity) {
    val (p, t) = rememberPrefs()
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    Header("Apps nouvellement téléchargées")
    Group {
        val v = remember(t) { p.getBoolean("newToHome", true) }
        Cell("Ajouter à l'écran d'accueil", chevron = false, value = if (v) "✓" else "") { p.set { putBoolean("newToHome", true) } }; Sep(false)
        Cell("Bibliothèque d'apps uniquement", chevron = false, value = if (!v) "✓" else "") { p.set { putBoolean("newToHome", false) } }
    }
    Header("Affichage")
    Group {
        ToggleCell("Afficher les noms des apps", remember(t) { p.getBoolean("labels", true) }) { v -> p.set { putBoolean("labels", v) } }; Sep(false)
        ToggleCell("Pastilles de notification", remember(t) { p.getBoolean("badges", true) }) { v -> p.set { putBoolean("badges", v) } }
    }
    Header("Taille des icônes")
    Group {
        var s by remember { mutableFloatStateOf(p.getInt("iconsize", 60).toFloat()) }
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("A", fontSize = 12.sp, color = LocalSC.current.text)
            Slider(s, { s = it }, valueRange = 48f..72f, onValueChangeFinished = { p.set { putInt("iconsize", s.toInt()) } }, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
            Text("A", fontSize = 20.sp, color = LocalSC.current.text)
        }
    }
    Footer("Astuce : appui long sur le fond de l'écran d'accueil pour déplacer les icônes, créer des dossiers ou ajouter des widgets. Balaye vers la gauche après la dernière page pour la Bibliothèque d'apps.")
    Spacer(Modifier.height(20.dp))
    Group { Cell("Réinitialiser l'écran d'accueil", titleColor = IOS.red, chevron = false) { confirm = true } }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Réinitialiser l'écran d'accueil ?") },
        text = { Text("Les icônes, dossiers et widgets reviennent à la disposition d'origine.") },
        confirmButton = { TextButton({ confirm = false; p.edit().remove("pages").remove("dock").apply(); AppCache.bump(); Toast.makeText(ctx, "Disposition réinitialisée", Toast.LENGTH_SHORT).show() }) { Text("Réinitialiser", color = IOS.red) } },
        dismissButton = { TextButton({ confirm = false }) { Text("Annuler") } })
}

/* ---------------- Appearance ---------------- */
@Composable
fun AppearancePage() {
    val ctx = LocalContext.current
    val sc = LocalSC.current
    val (p, t) = rememberPrefs()
    Header("Réglages")
    Segmented(listOf("Automatique", "Clair", "Sombre"), remember(t) { p.getInt("appearance", 0) }) { i -> p.set { putInt("appearance", i) } }
    Header("Liquid Glass")
    Segmented(listOf("Transparent", "Teinté"), remember(t) { p.getInt("glass", 0) }) { i -> p.set { putInt("glass", i) } }
    Footer("Teinté rend les dossiers, le dock et les widgets plus opaques et plus lisibles.")
    Header("Icônes")
    val mode = remember(t) { p.getInt("iconmode", 0) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(sc.cell).padding(10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf("Par défaut", "Sombre", "Teinté", "Clair").forEachIndexed { i, n ->
            Column(Modifier.clip(RoundedCornerShape(12.dp)).background(if (i == mode) IOS.blue.copy(alpha = .2f) else Color.Transparent).clickable { p.set { putInt("iconmode", i) } }.padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(11.dp)).background(when (i) { 0 -> Brush.linearGradient(listOf(IOS.green, IOS.teal)); 1 -> Brush.linearGradient(listOf(Color(0xFF2C2C2E), Color(0xFF1C1C1E)))
                    2 -> Brush.linearGradient(listOf(Color(p.getInt("tint", TINTS[0])).copy(alpha = .5f), Color(0xFF111111))); else -> Brush.linearGradient(listOf(Color(0x66FFFFFF), Color(0x33FFFFFF))) }),
                    contentAlignment = Alignment.Center) { Text("✆", color = when (i) { 1 -> IOS.green; 2 -> Color(p.getInt("tint", TINTS[0])); else -> Color.White }, fontSize = 22.sp) }
                Text(n, color = sc.text, fontFamily = SF, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
    if (mode == 2) {
        Header("Teinte")
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(sc.cell).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            val cur = remember(t) { p.getInt("tint", TINTS[0]) }
            TINTS.forEach { c -> Box(Modifier.size(28.dp).clip(CircleShape).background(Color(c)).border(if (c == cur) 3.dp else 0.dp, sc.text, CircleShape).clickable { p.set { putInt("tint", c) } }) }
        }
    }
    Footer("Sombre, Teinté et Clair utilisent les icônes thématiques d'Android 13 ; les apps sans icône thématique sont affichées en gris.")
    Header("Pack d'icônes")
    val packs = remember { IconPack.list(ctx) }
    val cur = remember(t) { p.getString("iconpack", "") ?: "" }
    Group {
        Cell("Icônes d'origine", chevron = false, value = if (cur.isEmpty()) "✓" else "") { p.set { putString("iconpack", "") }; IconState.bump() }
        packs.forEach { (pkg, label) -> Sep(false); Cell(label, chevron = false, value = if (cur == pkg) "✓" else "") { p.set { putString("iconpack", pkg) }; IconState.bump() } }
    }
    Footer("Installe un pack d'icônes du Play Store (Arcticons, Delta, Whicons…) : il apparaîtra ici. Appui long sur une app › Changer l'icône pour une seule app.")
    Header("Style ColorOS")
    Group {
        ToggleCell("Couleurs adaptées au fond d'écran", remember(t) { p.getBoolean("flux", true) }, sub = "Dossiers, widgets et panneaux prennent la teinte du fond") { v -> p.set { putBoolean("flux", v) } }; Sep(false)
        ToggleCell("Barre de recherche sur l'accueil", remember(t) { p.getBoolean("searchbar", true) }) { v -> p.set { putBoolean("searchbar", v) } }; Sep(false)
        ToggleCell("Fond derrière le dock", remember(t) { p.getBoolean("dockbg", false) }) { v -> p.set { putBoolean("dockbg", v) } }; Sep(false)
        ToggleCell("Capsule d'infos en direct (musique, charge, rendez-vous)", remember(t) { p.getBoolean("aqua", true) }) { v -> p.set { putBoolean("aqua", v) } }
    }
    Header("Couleur d'accent")
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(sc.cell).padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        val cur = remember(t) { p.getInt("accent", ACCENTS[0]) }
        ACCENTS.forEach { c -> Box(Modifier.size(32.dp).clip(CircleShape).background(Color(c)).border(if (c == cur) 3.dp else 0.dp, sc.text, CircleShape).clickable { p.set { putInt("accent", c) } }) }
    }
    Header("Forme des icônes")
    Segmented(listOf("Arrondie", "Ronde", "Carrée"), remember(t) { p.getInt("iconshape", 0) }) { i -> p.set { putInt("iconshape", i) } }
    Header("Barre d'état")
    Group { ToggleCell("Masquer la barre d'état sur l'accueil", remember(t) { p.getBoolean("hidebar", false) }) { v -> p.set { putBoolean("hidebar", v) } } }
}

/* ---------------- Notifications ---------------- */
@Composable
fun NotificationsPage() {
    val ctx = LocalContext.current
    val (p, t) = rememberPrefs()
    var r by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1500); r++ } }
    val ok = remember(r) { NotifService.enabled(ctx) }
    Group { Status(ok, "Accès aux notifications", "Pastilles, écran verrouillé et musique") { safeStart(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }
    Header("Affichage")
    Group {
        ToggleCell("Pastilles sur les icônes", remember(t) { p.getBoolean("badges", true) }) { v -> p.set { putBoolean("badges", v) } }; Sep(false)
        ToggleCell("Sur l'écran verrouillé", remember(t) { p.getBoolean("lk_notifs", true) }) { v -> p.set { putBoolean("lk_notifs", v) } }
    }
}

/* ---------------- Widgets ---------------- */
@Composable
fun WidgetsPage(act: MainActivity) {
    val ctx = LocalContext.current
    val (p, t) = rememberPrefs()
    var gallery by remember { mutableStateOf(false) }
    val onHome = remember(t) { HomeLayout.pages(p).flatMapIndexed { i, pg -> pg.filter { it.startsWith("w:") || it.startsWith("aw:") }.map { i to it } } }
    Group { Cell("Ajouter un widget", "＋", IOS.blue) { gallery = true } }
    if (onHome.isNotEmpty()) {
        Header("Sur ton écran d'accueil")
        Group {
            onHome.forEachIndexed { i, (pg, w) ->
                if (i > 0) Sep(false)
                val name = when (w) { "w:weather" -> "Météo"; "w:calendar" -> "Calendrier"; "w:battery" -> "Batteries"; "w:clock" -> "Horloge"; "w:music" -> "Musique"
                    else -> try { AppWidgetManagerName(ctx, w.removePrefix("aw:").toInt()) } catch (_: Throwable) { "Widget" } }
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("$name · page ${pg + 1}", color = LocalSC.current.text, fontFamily = SF, fontSize = 17.sp, modifier = Modifier.weight(1f))
                    Text("Supprimer", color = IOS.red, fontFamily = SF, fontSize = 15.sp, modifier = Modifier.clickable {
                        if (w.startsWith("aw:")) act.removeWidget(w.removePrefix("aw:").toIntOrNull() ?: -1)
                        val pages = HomeLayout.pages(p); pages.forEach { it.remove(w) }; HomeLayout.savePages(p, pages) })
                }
            }
        }
    }
    Footer("Tu peux aussi ajouter un widget depuis l'accueil : appui long sur le fond › ＋.")
    if (gallery) WidgetGallery(act) { gallery = false }
}
fun AppWidgetManagerName(ctx: Context, id: Int): String = android.appwidget.AppWidgetManager.getInstance(ctx).getAppWidgetInfo(id)?.loadLabel(ctx.packageManager) ?: "Widget"

/* ---------------- Weather ---------------- */
@Composable
fun WeatherPage() {
    val ctx = LocalContext.current
    val sc = LocalSC.current
    val (p, t) = rememberPrefs()
    val scope = rememberCoroutineScope()
    var city by remember { mutableStateOf(p.getString("w_city", "") ?: "") }
    var busy by remember { mutableStateOf(false) }
    Group {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(city, { city = it }, singleLine = true, textStyle = TextStyle(color = sc.text, fontFamily = SF, fontSize = 17.sp), cursorBrush = SolidColor(IOS.blue),
                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                decorationBox = { inner -> if (city.isEmpty()) Text("Ville (ex. Hammamet)", color = sc.sub, fontFamily = SF, fontSize = 17.sp); inner() })
            Text(if (busy) "…" else "Valider", color = IOS.blue, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.clickable {
                if (city.isBlank()) return@clickable
                busy = true
                scope.launch {
                    val g = withContext(Dispatchers.IO) { Weather.geocode(city.trim()) }
                    if (g == null) Toast.makeText(ctx, "Ville introuvable (vérifie l'orthographe ou la connexion)", Toast.LENGTH_SHORT).show()
                    else { p.edit().putFloat("w_lat", g.first.toFloat()).putFloat("w_lon", g.second.toFloat()).putString("w_city", g.third).apply(); city = g.third
                        withContext(Dispatchers.IO) { Weather.refresh(ctx) }; NiaState.bump(); Toast.makeText(ctx, "Météo : ${g.third} ✔", Toast.LENGTH_SHORT).show() }
                    busy = false
                }
            }.padding(8.dp))
        }
        if (remember(t) { p.contains("w_temp") }) { Sep(false); Cell("Actuellement", value = "${Weather.emoji(p.getInt("w_code", 0))} ${p.getInt("w_temp", 0)}° · ${Weather.words(p.getInt("w_code", 0))}", chevron = false) }
    }
    Footer("Données Open-Meteo, mises à jour toutes les 30 minutes.")
}

/* ---------------- Search ---------------- */
@Composable
fun SearchPage(act: MainActivity) {
    val ctx = LocalContext.current
    val (p, t) = rememberPrefs()
    Group {
        ToggleCell("Rechercher dans les contacts", remember(t) { p.getBoolean("contacts_on", false) }, "👤", IOS.gray) { v ->
            p.set { putBoolean("contacts_on", v) }
            if (v && ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) != android.content.pm.PackageManager.PERMISSION_GRANTED) act.askPerm(Manifest.permission.READ_CONTACTS)
        }
    }
    Footer("Balaye vers le bas au milieu de l'écran d'accueil pour ouvrir la recherche. Elle trouve tes apps, tes contacts, fait les calculs (« 12*3+5 ») et cherche sur le web.")
}

/* ---------------- Gestures ---------------- */
@Composable
fun GesturesPage() {
    val ctx = LocalContext.current
    val (p, t) = rememberPrefs()
    var r by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1500); r++ } }
    val acc = remember(r) { LockService.instance != null }
    Group {
        ToggleCell("Toucher deux fois pour verrouiller", remember(t) { p.getBoolean("g_double", true) }) { v -> p.set { putBoolean("g_double", v) } }; Sep(false)
        Status(acc, "Service « Nia – Verrouillage »", "Nécessaire pour éteindre l'écran") { safeStart(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    }
    Header("Balayer vers le bas sur l'accueil")
    Segmented(listOf("Notif. / Contrôle", "Recherche", "Volet Oppo"), remember(t) { p.getInt("g_down", 0) }) { i -> p.set { putInt("g_down", i) } }
    Footer("« Notif. / Contrôle » (comme ColorOS) : à gauche le centre de notifications, à droite le centre de contrôle. Balayer vers le haut ouvre le tiroir d'applications.")
}

/* ---------------- Screen time ---------------- */
@Composable
fun ScreenTimePage(apps: List<App>) {
    val ctx = LocalContext.current
    val (p, t) = rememberPrefs()
    var r by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1500); r++ } }
    val ok = remember(r) { usageGranted(ctx) }
    val watched = remember(t) { p.getStringSet("watch", emptySet())!!.toSet() }
    Group { Status(ok, "Accès aux données d'utilisation") { safeStart(ctx, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } }
    Header("Limite par jour")
    val opts = listOf(15, 30, 60, 90, 120)
    Segmented(opts.map { "$it min" }, opts.indexOf(remember(t) { p.getInt("breaker_min", 30) }).coerceAtLeast(0)) { i -> p.set { putInt("breaker_min", opts[i]) } }
    Header("Apps limitées")
    Group {
        if (watched.isEmpty()) Cell("Aucune — appui long sur une app › Limiter le temps", chevron = false)
        watched.forEachIndexed { i, k ->
            if (i > 0) Sep(false)
            val a = apps.firstOrNull { it.key == k }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(a, 30.dp); Text(a?.label ?: k, color = LocalSC.current.text, fontFamily = SF, fontSize = 17.sp, modifier = Modifier.weight(1f).padding(start = 12.dp))
                if (ok && a != null) Text("${todayMinutes(ctx, a.pkg)} min", color = LocalSC.current.sub, fontFamily = SF, fontSize = 15.sp, modifier = Modifier.padding(end = 10.dp))
                Text("Retirer", color = IOS.red, fontFamily = SF, modifier = Modifier.clickable { p.set { putStringSet("watch", watched - k) } })
            }
        }
    }
}

/* ---------------- Privacy ---------------- */
@Composable
fun PrivacyPage(apps: List<App>) {
    val (p, t) = rememberPrefs()
    val locked = remember(t) { p.getStringSet("locked", emptySet())!!.toSet() }
    val hidden = remember(t) { p.getStringSet("hidden", emptySet())!!.toSet() }
    @Composable fun AppList(set: Set<String>, empty: String, action: String, onAct: (String) -> Unit) = Group {
        if (set.isEmpty()) Cell(empty, chevron = false)
        set.forEachIndexed { i, k ->
            if (i > 0) Sep(false)
            val a = apps.firstOrNull { it.key == k }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(a, 30.dp); Text(a?.label ?: k, color = LocalSC.current.text, fontFamily = SF, fontSize = 17.sp, modifier = Modifier.weight(1f).padding(start = 12.dp))
                Text(action, color = IOS.blue, fontFamily = SF, modifier = Modifier.clickable { onAct(k) })
            }
        }
    }
    Header("Apps protégées par code")
    AppList(locked, "Aucune — appui long sur une app › Exiger le code", "Retirer") { k -> p.set { putStringSet("locked", locked - k) } }
    Header("Apps masquées")
    AppList(hidden, "Aucune", "Afficher") { k -> p.set { putStringSet("hidden", hidden - k) } }
    Footer("Les apps masquées n'apparaissent plus dans la Bibliothèque ni la recherche.")
}

/* ---------------- Permissions ---------------- */
@Composable
fun PermissionsPage(act: MainActivity) {
    val ctx = LocalContext.current
    var r by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1500); r++ } }
    val def = remember(r) { isDefaultLauncher(ctx) }
    val cal = remember(r) { ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == android.content.pm.PackageManager.PERMISSION_GRANTED }
    Group {
        Status(def, "Écran d'accueil par défaut") { safeStart(ctx, Intent(Settings.ACTION_HOME_SETTINGS)) }; Sep()
        Status(remember(r) { NotifService.enabled(ctx) }, "Accès aux notifications") { safeStart(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }; Sep()
        Status(cal, "Calendrier (widget)") { act.askPerm(Manifest.permission.READ_CALENDAR) }
    }
    Header("Écran verrouillé et arrière-plan")
    LockSteps(act)
}

/* ---------------- General ---------------- */
@Composable
fun GeneralPage(act: MainActivity) {
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    Group {
        Cell("Informations", value = "Nia ${try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (_: Throwable) { "" }}", chevron = false); Sep(false)
        Cell("Écran d'accueil par défaut") { safeStart(ctx, Intent(Settings.ACTION_HOME_SETTINGS)) }
    }
    Header("Transférer ou réinitialiser")
    Group {
        Cell("Sauvegarder ma configuration") { act.backup() }; Sep(false)
        Cell("Restaurer une sauvegarde") { act.restore() }
    }
    Spacer(Modifier.height(20.dp))
    Group { Cell("Effacer tout le contenu et les réglages", titleColor = IOS.red, chevron = false) { confirm = true } }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Tout effacer ?") },
        text = { Text("Disposition, dossiers, widgets, fonds d'écran et réglages de Nia seront supprimés. Tes apps ne sont pas touchées.") },
        confirmButton = { TextButton({ confirm = false; act.resetAll() }) { Text("Effacer", color = IOS.red) } },
        dismissButton = { TextButton({ confirm = false }) { Text("Annuler") } })
}


@Composable
fun LockModeAndDiag() {
    val ctx = LocalContext.current
    val sc = LocalSC.current
    val (p, t) = rememberPrefs()
    var r by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1500); r++ } }
    val mode = remember(t) { p.getInt("lk_mode", 0) }
    var pinDialog by remember { mutableStateOf(false) }
    Header("Comment l'afficher")
    Segmented(listOf("Par-dessus Oppo", "Remplacer Oppo"), mode) { i -> p.set { putInt("lk_mode", i) } }
    Footer(if (mode == 0) "Nia s'affiche au-dessus de l'écran verrouillé d'Oppo. Sur certains Oppo, ColorOS le bloque : dans ce cas choisis « Remplacer Oppo »."
           else "Nia dessine son propre écran verrouillé, qui marche même quand ColorOS bloque l'autre méthode. Pour ne voir QUE celui de Nia, règle le verrouillage d'Oppo sur « Aucun » ou « Glisser ». Attention : le code Nia ci-dessous est plus simple et moins sûr que le code d'Oppo.")
    if (mode == 1) {
        Spacer(Modifier.height(8.dp))
        Group {
            Cell("Verrouillage d'Oppo (choisir Aucun / Glisser)", "🔐", IOS.gray) { safeStart(ctx, Intent(Settings.ACTION_SECURITY_SETTINGS)) }; Sep()
            Cell(if (LockOverlay.hasPin(ctx)) "Changer le code Nia" else "Créer un code Nia (4 chiffres)", "🔢", IOS.blue) { pinDialog = true }
            if (remember(t) { LockOverlay.hasPin(ctx) }) { Sep(); Cell("Supprimer le code Nia", titleColor = IOS.red, chevron = false) { p.set { remove("lk_pin") } } }
        }
    }
    Header("Diagnostic")
    val fmt = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.FRANCE)
    val rr = r
    fun ts(k: String): String { val v = p.getLong(k, 0L) + rr * 0; return if (v == 0L) "jamais" else fmt.format(java.util.Date(v)) }
    Group {
        Cell("Service actif", value = remember(r) { if (LockOverlayService.running) "Oui ✓" else "Non" }, chevron = false); Sep(false)
        Cell("Dernier écran éteint détecté", value = ts("dg_off"), chevron = false); Sep(false)
        Cell("Dernier affichage de l'écran Nia", value = ts("dg_shown"), chevron = false, sub = remember(r) { p.getString("dg_how", null) })
        remember(r) { p.getString("dg_err", null) }?.let { Sep(false); Cell("Erreur", sub = it, chevron = false) }
    }
    Footer("Éteins l'écran puis rallume-le, et reviens ici : si « Dernier écran éteint » change mais pas « Dernier affichage », c'est ColorOS qui bloque → choisis « Remplacer Oppo ». Si « Service actif » = Non, active l'écran verrouillé Nia et autorise la batterie sans restriction.")
    if (pinDialog) {
        var a by remember { mutableStateOf("") }; var b by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { pinDialog = false }, title = { Text("Code Nia") },
            text = { Column {
                OutlinedTextField(a, { if (it.length <= 4 && it.all(Char::isDigit)) a = it }, label = { Text("4 chiffres") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                OutlinedTextField(b, { if (it.length <= 4 && it.all(Char::isDigit)) b = it }, label = { Text("Confirmer") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
            } },
            confirmButton = { TextButton({
                if (a.length == 4 && a == b) { p.set { putString("lk_pin", LockOverlay.hash(a)) }; pinDialog = false; Toast.makeText(ctx, "Code enregistré ✔", Toast.LENGTH_SHORT).show() }
                else Toast.makeText(ctx, "Les deux codes doivent être identiques (4 chiffres)", Toast.LENGTH_SHORT).show() }) { Text("Enregistrer") } },
            dismissButton = { TextButton({ pinDialog = false }) { Text("Annuler") } })
    }
}


/* ---------------- Automatic troubleshooting ---------------- */
data class Finding(val ok: Boolean, val title: String, val detail: String, val fix: String? = null, val action: (() -> Unit)? = null)

@Composable
fun RepairPage(act: MainActivity) {
    val ctx = LocalContext.current
    val sc = LocalSC.current
    val p = remember { niaPrefs(ctx) }
    var r by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1500); r++ } }
    val version = remember { try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (_: Throwable) { "?" } }
    val fmt = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.FRANCE)
    fun ts(v: Long) = if (v == 0L) "jamais" else fmt.format(java.util.Date(v))
    val f = remember(r) {
        val on = p.getBoolean("lockscreen", false)
        val overlay = canOverlay(ctx)
        val notif = NotificationManagerCompat.from(ctx).areNotificationsEnabled()
        val batt = try { ctx.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName) } catch (_: Throwable) { false }
        val off = p.getLong("dg_off", 0L); val shown = p.getLong("dg_shown", 0L); val act0 = p.getLong("dg_act", 0L); val block = p.getLong("dg_block", 0L)
        val secure = try { ctx.getSystemService(android.app.KeyguardManager::class.java).isDeviceSecure } catch (_: Throwable) { false }
        val mode = p.getInt("lk_mode", 0)
        buildList {
            add(Finding(overlay, "Autorisation « par-dessus les autres apps »", if (overlay) "Accordée" else "Manquante : sans elle, Nia ne peut rien afficher quand l'écran se rallume.", "Autoriser") {
                safeStart(ctx, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${ctx.packageName}"))) })
            add(Finding(on, "Écran verrouillé Nia activé", if (on) "Oui" else "Non : il est désactivé (la mise à jour iOS a tout remis à zéro).", "Activer") {
                if (canOverlay(ctx)) { p.edit().putBoolean("lockscreen", true).apply(); NiaLock.start(ctx) } else Toast.makeText(ctx, "Accorde d'abord l'autorisation du dessus", Toast.LENGTH_SHORT).show() })
            add(Finding(LockOverlayService.running, "Service Nia en marche", if (LockOverlayService.running) "Oui" else "Non : ColorOS l'a arrêté ou il n'a jamais démarré.", "Démarrer") { NiaLock.start(ctx) })
            add(Finding(batt, "Batterie sans restriction", if (batt) "Oui" else "Non : ColorOS peut couper Nia quand l'écran est éteint.", "Corriger") {
                @Suppress("BatteryLife") safeStart(ctx, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:${ctx.packageName}"))) })
            add(Finding(notif, "Notifications de Nia", if (notif) "Autorisées" else "Bloquées : la méthode de secours (plein écran) ne peut pas marcher.", "Autoriser") {
                if (Build.VERSION.SDK_INT >= 33) act.askPerm(Manifest.permission.POST_NOTIFICATIONS)
                else safeStart(ctx, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) })
            add(Finding(off != 0L, "Écran éteint détecté par Nia", if (off != 0L) "Dernière fois : ${ts(off)}" else "Jamais : éteins puis rallume l'écran une fois, puis reviens ici."))
            if (off != 0L) add(Finding(shown >= off, "Écran Nia affiché après l'extinction", if (shown >= off) "Oui (${ts(shown)}, ${p.getString("dg_how", "")})"
                else "Non : ColorOS a bloqué l'affichage.", if (shown < off && mode == 0) "Utiliser « Remplacer Oppo »" else null) { p.edit().putInt("lk_mode", 1).apply(); NiaState.bump() })
            if (block != 0L && mode == 0) add(Finding(false, "Blocage ColorOS détecté", "À ${ts(block)}, ColorOS a empêché l'ouverture ; Nia a utilisé sa fenêtre de secours. Pour corriger : Paramètres › Applications › Nia Launcher › Autorisations › Autres autorisations › « Fenêtres pop-up » et « Afficher sur l'écran de verrouillage ».", "Ouvrir"
            ) { openColorOs(ctx, listOf("com.coloros.safecenter" to "com.coloros.safecenter.permission.floatwindow.FloatWindowListActivity", "com.oplus.safecenter" to "com.oplus.safecenter.permission.floatwindow.FloatWindowListActivity")) })
            if (secure && (mode == 1 || block != 0L)) add(Finding(false, "Le code d'Oppo s'affiche avant Nia",
                "Ton téléphone a un code/empreinte Oppo : l'écran d'Oppo passe devant la fenêtre Nia. Pour voir directement Nia, règle le verrouillage d'Oppo sur « Glisser » ou « Aucun » (et crée un code Nia dans Écran verrouillé si tu veux).", "Ouvrir les réglages") {
                safeStart(ctx, Intent(Settings.ACTION_SECURITY_SETTINGS)) })
            p.getString("crash", null)?.let { add(Finding(false, "Plantage enregistré", it.take(300), "Effacer") { p.edit().remove("crash").apply() }) }
            p.getString("dg_err", null)?.let { add(Finding(false, "Erreur d'affichage", it, "Effacer") { p.edit().remove("dg_err").apply() }) }
        }
    }
    val bad = f.count { !it.ok }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (bad == 0) Color(0x3334C759) else Color(0x33FF3B30)).padding(14.dp)) {
        Column {
            Text(if (bad == 0) "✅ Aucun blocage détecté" else "⚠ $bad problème(s) trouvé(s)", color = sc.text, fontFamily = SF, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("Version installée : Nia $version", color = sc.sub, fontFamily = SF, fontSize = 13.sp)
            Text("Touche les boutons bleus dans l'ordre, puis éteins et rallume l'écran pour vérifier.", color = sc.sub, fontFamily = SF, fontSize = 13.sp)
        }
    }
    Spacer(Modifier.height(12.dp))
    Group {
        f.forEachIndexed { i, x ->
            if (i > 0) Sep(false)
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.Top) {
                Text(if (x.ok) "✅" else "❌", fontSize = 18.sp)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(x.title, color = sc.text, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text(x.detail, color = sc.sub, fontFamily = SF, fontSize = 13.sp)
                }
                if (!x.ok && x.fix != null && x.action != null) Text(x.fix, color = Color.White, fontFamily = SF, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(50)).background(IOS.blue).clickable { x.action.invoke(); r++ }.padding(horizontal = 12.dp, vertical = 6.dp))
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    Group {
        Cell("Copier le rapport (à coller dans la conversation)", "📋", IOS.gray) {
            val txt = "Nia $version · Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}\n" + f.joinToString("\n") { (if (it.ok) "OK  " else "KO  ") + it.title + " — " + it.detail }
            (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("Nia", txt))
            Toast.makeText(ctx, "Rapport copié ✔", Toast.LENGTH_SHORT).show()
        }
    }
}
