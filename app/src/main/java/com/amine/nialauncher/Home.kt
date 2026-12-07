@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.amine.nialauncher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.BatteryManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

object IconState { val v = mutableIntStateOf(0); fun bump() { v.intValue++ } }

/* ======================= Root ======================= */
@Composable
fun NiaRoot(act: MainActivity) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    val tick = NiaState.tick.intValue
    val sysDark = isSystemInDarkTheme()
    val homeWall = remember(tick) { p.getString("wall_home", "ios") ?: "ios" }
    val wallTint by produceState(Color(0xFF3A4A6A), homeWall) { value = withContext(Dispatchers.Default) { wallBitmap(ctx, homeWall)?.let { Color(avgColor(it)) } ?: Color(0xFF3A4A6A) } }
    val ui = remember(tick, sysDark, wallTint) { readUi(p, sysDark, wallTint) }
    var apps by remember { mutableStateOf(emptyList<App>()) }
    val appsVersion = AppCache.version.intValue
    val iconV = IconState.v.intValue
    LaunchedEffect(appsVersion, iconV) {
        apps = withContext(Dispatchers.IO) {
            val l = try { loadApps(ctx) } catch (_: Throwable) { emptyList() }
            HomeLayout.initIfNeeded(ctx, l); HomeLayout.sync(ctx, l); l
        }
        NiaState.bump()
    }
    LaunchedEffect(tick / 1000) { while (true) { withContext(Dispatchers.IO) { Weather.refresh(ctx) }; NiaState.bump(); delay(30 * 60_000L) } }
    var settingsPage by remember { mutableStateOf<String?>(null) }
    var welcome by remember { mutableStateOf(!p.getBoolean("onboarded", false)) }
    LaunchedEffect(act.resumeTick.intValue) { if (act.resumeTick.intValue > 1 && act.openPage.value == null) settingsPage = null }
    val openReq = act.openPage.value
    var lockStudio by remember { mutableIntStateOf(0) }
    var lockWizard by remember { mutableStateOf(false) }   // 0 = fermé, 1 = galerie, 2 = éditeur
    LaunchedEffect(openReq) {
        if (openReq != null) {
            welcome = false
            when (openReq) { "lockstudio" -> lockStudio = 1; "lockedit" -> lockStudio = 2; "lockwizard" -> lockWizard = true; else -> settingsPage = openReq }
            act.openPage.value = null
        }
    }

    CompositionLocalProvider(LocalUi provides ui) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HomeScreen(act, apps, resume = act.resumeTick.intValue, onSettings = { settingsPage = it })
            AnimatedVisibility(settingsPage != null, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                IosSettings(act, apps, start = settingsPage ?: "root", onClose = { settingsPage = null })
            }
            if (lockStudio != 0) LockStudio(act, startEdit = lockStudio == 2) { lockStudio = 0 }
            if (lockWizard) LockWizard(act) { lockWizard = false }
            if (welcome) Welcome(onSetup = { welcome = false; p.edit().putBoolean("onboarded", true).apply(); settingsPage = "setup" },
                onLater = { welcome = false; p.edit().putBoolean("onboarded", true).apply() })
        }
    }
}

@Composable
fun Welcome(onSetup: () -> Unit, onLater: () -> Unit) {
    val words = listOf("Bonjour", "Hello", "مرحبا", "Hola", "Ciao", "Hallo")
    var i by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1800); i = (i + 1) % words.size } }
    BackHandler { onLater() }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0B1E4A), Color(0xFF1A0F3D), Color.Black))).systemBarsPadding()) {
        Crossfade(words[i], Modifier.align(Alignment.Center), animationSpec = tween(700), label = "hello") { w ->
            Text(w, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 56.sp, color = Color.White)
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Nia OS — l'esprit ColorOS 16", color = Color(0xFFBBBBBB), fontFamily = SF, fontSize = 15.sp)
            Surface(onClick = onSetup, shape = RoundedCornerShape(16.dp), color = IOS.blue, modifier = Modifier.fillMaxWidth().padding(top = 18.dp)) {
                Text("Configurer", color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(16.dp))
            }
            TextButton(onLater) { Text("Plus tard", color = IOS.blue, fontFamily = SF, fontSize = 16.sp) }
        }
    }
}

/* ======================= Home ======================= */
@Composable
fun HomeScreen(act: MainActivity, apps: List<App>, resume: Int, onSettings: (String) -> Unit) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    val ui = LocalUi.current
    val tick = NiaState.tick.intValue
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val pages = remember(tick) { HomeLayout.pages(p) }
    val dock = remember(tick) { HomeLayout.dock(p) }
    val byKey = remember(apps) { apps.associateBy { it.key } }
    val hidden = remember(tick) { p.getStringSet("hidden", emptySet())!!.toSet() }
    val locked = remember(tick) { p.getStringSet("locked", emptySet())!!.toSet() }
    val counts = NotifService.items.groupingBy { it.pkg }.eachCount()
    val pageCount = rememberUpdatedState(pages.size.coerceAtLeast(1))
    val pager = rememberPagerState { pageCount.value }
    var edit by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<String?>(null) }
    var spotlight by remember { mutableStateOf(false) }
    var openFolder by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf<App?>(null) }
    var rename by remember { mutableStateOf<App?>(null) }
    var iconPick by remember { mutableStateOf<App?>(null) }
    var breaker by remember { mutableStateOf<Pair<App, Long>?>(null) }
    var addWidget by remember { mutableStateOf(false) }
    var drawer by remember { mutableStateOf(false) }
    var notifCenter by remember { mutableStateOf(false) }
    var control by remember { mutableStateOf(false) }
    val wallKey = remember(tick) { p.getString("wall_home", "ios") ?: "ios" }
    val wall by produceState<ImageBitmap?>(WallCache.map[wallKey]?.asImageBitmap(), wallKey) { value = withContext(Dispatchers.Default) { wallBitmap(ctx, wallKey)?.asImageBitmap() } }

    LaunchedEffect(resume) { edit = false; selected = null; spotlight = false; openFolder = null; menu = null; drawer = false; notifCenter = false; control = false; try { pager.animateScrollToPage(0) } catch (_: Throwable) {} }
    BackHandler(edit || spotlight || openFolder != null || drawer || notifCenter || control) { drawer = false; notifCenter = false; control = false; if (spotlight) spotlight = false else if (openFolder != null) openFolder = null else { edit = false; selected = null } }

    fun open(a: App) {
        if (edit) return
        if (a.key in locked) { act.authThen { launch(ctx, a) }; return }
        val watched = p.getStringSet("watch", emptySet())!!
        if (a.key in watched && usageGranted(ctx)) {
            val m = todayMinutes(ctx, a.pkg); val lim = p.getInt("breaker_min", 30)
            if (m >= lim) { breaker = a to m; return }
        }
        launch(ctx, a)
    }
    fun lockScreen() { if (!LockService.lock()) { Toast.makeText(ctx, "Active « Nia – Verrouillage » dans Accessibilité (Réglages › Gestes)", Toast.LENGTH_LONG).show() } }
    fun notifShade() { if (!LockService.notifications()) try { val sb = ctx.getSystemService("statusbar"); Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(sb) } catch (_: Throwable) {} }

    /* --- layout editing --- */
    fun removeEverywhere(item: String, pg: MutableList<MutableList<String>>, dk: MutableList<String>) {
        pg.forEach { it.remove(item) }; dk.remove(item)
        pg.filter { true }.forEach { page -> page.filter { it.startsWith("f:") }.forEach { f -> val n = f.removePrefix("f:"); val l = HomeLayout.folder(p, n); if (l.remove(item)) HomeLayout.saveFolder(p, n, l) } }
    }
    fun moveTo(item: String, pageIdx: Int, index: Int?) {
        val pg = HomeLayout.pages(p); val dk = HomeLayout.dock(p)
        removeEverywhere(item, pg, dk)
        while (pg.size <= pageIdx) pg.add(mutableListOf())
        val target = pg[pageIdx]
        if (index == null || index > target.size) target.add(item) else target.add(index, item)
        HomeLayout.savePages(p, pg); HomeLayout.saveDock(p, dk)
    }
    fun toDock(item: String, index: Int?) {
        val pg = HomeLayout.pages(p); val dk = HomeLayout.dock(p)
        if (dk.size >= 4 && item !in dk) { Toast.makeText(ctx, "Le dock est plein (4 apps)", Toast.LENGTH_SHORT).show(); return }
        removeEverywhere(item, pg, dk)
        if (index == null || index > dk.size) dk.add(item) else dk.add(index, item)
        HomeLayout.savePages(p, pg); HomeLayout.saveDock(p, dk)
    }
    fun removeFromHome(item: String) {
        val pg = HomeLayout.pages(p); val dk = HomeLayout.dock(p)
        if (item.startsWith("aw:")) act.removeWidget(HomeLayout.widgetId(item))
        if (item.startsWith("f:")) p.edit().remove("fd_${item.removePrefix("f:")}").apply()
        pg.forEach { it.remove(item) }; dk.remove(item)
        HomeLayout.savePages(p, pg); HomeLayout.saveDock(p, dk)
    }
    fun tapItem(item: String, pageIdx: Int) {
        val sel = selected
        when {
            sel == null -> selected = item
            sel == item -> selected = null
            item.startsWith("f:") && !sel.contains(":") -> {
                val n = item.removePrefix("f:"); val pg = HomeLayout.pages(p); val dk = HomeLayout.dock(p)
                removeEverywhere(sel, pg, dk); HomeLayout.savePages(p, pg); HomeLayout.saveDock(p, dk)
                HomeLayout.saveFolder(p, n, (HomeLayout.folder(p, n) + sel).distinct()); selected = null
                Toast.makeText(ctx, "Ajouté au dossier $n", Toast.LENGTH_SHORT).show()
            }
            else -> { val idx = pages.getOrNull(pageIdx)?.indexOf(item) ?: -1; moveTo(sel, pageIdx, if (idx >= 0) idx else null); selected = null }
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    val onLibrary = false
    val libraryFrac = 0f

    Box(Modifier.fillMaxSize()) {
        val hAlign = remember(tick) { when (p.getInt("align_home", 1)) { 0 -> Alignment.TopCenter; 2 -> Alignment.BottomCenter; else -> Alignment.Center } }
        val hDim = remember(tick) { p.getInt("dim_home", 0) / 100f }
        wall?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = hAlign) }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = hDim + .45f * libraryFrac + (if (spotlight || openFolder != null) .35f else 0f))))
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            if (edit) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Glass(Modifier.size(38.dp).clickable { addWidget = true }, CircleShape) { Text("＋", color = Color.White, fontSize = 20.sp, modifier = Modifier.align(Alignment.Center)) }
                Spacer(Modifier.weight(1f))
                Glass(Modifier.clickable { edit = false; selected = null }, RoundedCornerShape(50)) {
                    Text("Terminé", color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
                }
            } else Spacer(Modifier.height(12.dp))

            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 1) { page ->
                if (page < pages.size) {
                    Box(Modifier.fillMaxSize()
                        .pointerInput(edit) { detectTapGestures(onLongPress = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); edit = true },
                            onDoubleTap = { if (!edit && p.getBoolean("g_double", true)) lockScreen() },
                            onTap = { if (edit && selected != null) { moveTo(selected!!, page, null); selected = null } }) }
                        .pointerInput(edit) { var startX = 0f; var dy = 0f
                            detectVerticalDragGestures(onDragStart = { startX = it.x; dy = 0f }, onDragEnd = {
                                if (!edit && dy > 90f) { when (p.getInt("g_down", 0)) { 1 -> spotlight = true; 2 -> notifShade(); else -> if (startX < size.width / 2) notifCenter = true else control = true } }
                                else if (!edit && dy < -90f) drawer = true
                            }) { _, d -> dy += d } }) {
                        HomeGrid(pages[page], byKey, counts, edit, selected, act,
                            onTap = { item -> if (edit) tapItem(item, page) else when {
                                item.startsWith("f:") -> openFolder = item.removePrefix("f:")
                                item.startsWith("w:weather") && (p.getString("w_city", "") ?: "").isBlank() -> onSettings("weather")
                                else -> byKey[item]?.let { open(it) } } },
                            onLong = { item -> if (!edit) { byKey[item]?.let { menu = it } ?: run { edit = true; selected = item } } },
                            onRemove = { removeFromHome(it) }, onOpenApp = { open(it) })
                    }
                } else AppLibrary(apps.filter { it.key !in hidden }, counts, onOpen = { open(it) }, onLong = { menu = it }, onSearch = { spotlight = true })
            }

            // page dots + ColorOS global search bar
            if (pages.size > 1) Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.Center) {
                repeat(pages.size) { i -> Box(Modifier.padding(horizontal = 3.dp).size(if (i == pager.currentPage) 7.dp else 5.dp).clip(CircleShape).background(if (i == pager.currentPage) Color.White else Color.White.copy(alpha = .4f))) }
            }
            if (ui.searchBar && !edit) Glass(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp).clickable { spotlight = true }, RoundedCornerShape(50)) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("🔍", fontSize = 13.sp); Text("  Rechercher", color = Color.White.copy(alpha = .85f), fontFamily = SF, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text("▦", color = Color.White.copy(alpha = .8f), fontSize = 16.sp, modifier = Modifier.clickable { drawer = true })
                }
            } else Spacer(Modifier.height(8.dp))
            // Dock
            AnimatedVisibility(!onLibrary) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 10.dp).height(ui.iconSize.dp + 28.dp)
                    .then(if (ui.dockBg) Modifier.clip(RoundedCornerShape(30.dp)).background(Color.White.copy(alpha = .2f)) else Modifier)) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        dock.forEachIndexed { i, k ->
                            val a = byKey[k]
                            Jiggle(edit, i) {
                                Box(Modifier.combinedClickable(onClick = { if (edit) { val s = selected; if (s != null && s != k) { toDock(s, i); selected = null } else selected = if (s == k) null else k } else a?.let { open(it) } },
                                    onLongClick = { if (!edit) a?.let { menu = it } })) {
                                    AppIcon(a, ui.iconSize.dp, counts[a?.pkg] ?: 0, if (selected == k) Modifier.background(Color.White.copy(alpha = .3f), RoundedCornerShape(16.dp)) else Modifier)
                                    if (edit) RemoveBadge(Modifier.align(Alignment.TopStart)) { val dk = HomeLayout.dock(p); dk.remove(k); HomeLayout.saveDock(p, dk) }
                                }
                            }
                        }
                        if (edit && dock.size < 4 && selected != null) Glass(Modifier.size(ui.iconSize.dp).clickable { toDock(selected!!, null); selected = null }, RoundedCornerShape(16.dp)) {
                            Text("＋", color = Color.White, fontSize = 22.sp, modifier = Modifier.align(Alignment.Center)) }
                    }
                }
            }
        }

        // edit helper bar
        if (edit) Glass(Modifier.align(Alignment.TopCenter).padding(top = 64.dp, start = 16.dp, end = 16.dp), RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (selected == null) "Touche une icône pour la choisir, puis touche l'endroit où la mettre" else "Touche l'endroit où la placer (autre icône, dossier, dock ou espace vide)",
                    color = Color.White, fontFamily = SF, fontSize = 13.sp, textAlign = TextAlign.Center)
                val selW = selected
                if (selW != null && (selW.startsWith("w:") || selW.startsWith("aw:"))) {
                    fun replaceItem(n: String) { val pg = HomeLayout.pages(p); pg.forEach { page -> val i = page.indexOf(selW); if (i >= 0) page[i] = n }; HomeLayout.savePages(p, pg); selected = n }
                    val b = HomeLayout.base(selW); val sz = HomeLayout.size(selW)
                    Text("Taille", color = Color.White.copy(alpha = .7f), fontFamily = SF, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                    Row(Modifier.padding(top = 4.dp)) { listOf('S' to "Petit", 'M' to "Moyen", 'L' to "Grand").forEach { (k, n) -> EditChip(if (sz == k) "● $n" else n) { replaceItem("$b@$k") } } }
                    if (selW.startsWith("w:")) {
                        val st = p.getInt("ws_$b", 0)
                        Text("Fond", color = Color.White.copy(alpha = .7f), fontFamily = SF, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                        Row(Modifier.padding(top = 4.dp)) {
                            listOf(0 to "Couleur", 1 to "Verre", 2 to "Photo").forEach { (k, n) -> EditChip(if (st == k) "● $n" else n) {
                                p.edit().putInt("ws_$b", k).apply(); NiaState.bump()
                                if (k == 2 && !java.io.File(ctx.filesDir, "wall_widget.jpg").exists()) act.pickWallpaper("widget") } }
                            if (st == 2) EditChip("🖼 Changer") { act.pickWallpaper("widget") }
                        }
                        if (b == "w:clock") {
                            val m = p.getInt("clockw_model", 0)
                            Text("Modèle", color = Color.White.copy(alpha = .7f), fontFamily = SF, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                            FlowRow(Modifier.padding(top = 4.dp)) { CLOCK_MODELS.forEachIndexed { i, n -> EditChip(if (m == i) "● $n" else n) { p.edit().putInt("clockw_model", i).apply(); NiaState.bump() } } }
                        }
                    }
                }
                if (selected != null) Row(Modifier.padding(top = 8.dp)) {
                    val s = selected!!
                    if (!s.contains(":")) EditChip("📁 Nouveau dossier") {
                        val pg = HomeLayout.pages(p); var n = 1; while (p.contains("fd_Dossier $n")) n++
                        val name = "Dossier $n"; val pi = pg.indexOfFirst { s in it }
                        if (pi >= 0) { val idx = pg[pi].indexOf(s); pg[pi][idx] = "f:$name" } else { (pg.getOrNull(pager.currentPage) ?: pg.firstOrNull())?.add("f:$name"); HomeLayout.dock(p).let { d -> d.remove(s); HomeLayout.saveDock(p, d) } }
                        HomeLayout.savePages(p, pg); HomeLayout.saveFolder(p, name, listOf(s)); selected = null
                    }
                    if (pager.currentPage + 1 <= pages.size) EditChip("Page suivante ›") { moveTo(s, pager.currentPage + 1, null); selected = null; scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }
                }
            }
        }

        // Aqua Dynamics capsule
        if (!edit && p.getBoolean("aqua", true)) AquaCapsule(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 4.dp))
        if (!edit) LockBanner(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 14.dp, end = 14.dp, bottom = ui.iconSize.dp + 96.dp)) { act.openPage.value = "lockwizard" }
        // ColorOS-style edit tabs
        if (edit) Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(Triple("🖼", "Fonds d'écran") { onSettings("wallpaper") }, Triple("▤", "Widgets") { addWidget = true },
                Triple("🎨", "Apparence") { onSettings("appearance") }, Triple("⚙", "Paramètres") { onSettings("home") }).forEach { (i, l, f) ->
                Glass(Modifier.clickable { f() }, RoundedCornerShape(20.dp), tint = true) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(i, fontSize = 20.sp, color = Color.White); Text(l, color = Color.White, fontFamily = SF, fontSize = 11.sp) }
                }
            }
        }
        AnimatedVisibility(drawer, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            AppDrawer(apps.filter { it.key !in hidden }, counts, onOpen = { drawer = false; open(it) }, onLong = { menu = it }, onClose = { drawer = false })
        }
        AnimatedVisibility(notifCenter, enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) { NotificationCenter { notifCenter = false } }
        AnimatedVisibility(control, enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) { ControlCenter(act) { control = false } }
        // Spotlight
        AnimatedVisibility(spotlight, enter = fadeIn() + slideInVertically { -it / 6 }, exit = fadeOut()) {
            Spotlight(apps.filter { it.key !in hidden }, onOpen = { spotlight = false; open(it) }, onClose = { spotlight = false })
        }
        // Folder
        openFolder?.let { name ->
            FolderOverlay(name, byKey, counts, onOpen = { open(it) }, onClose = { openFolder = null },
                onRemove = { k -> HomeLayout.saveFolder(p, name, HomeLayout.folder(p, name) - k); moveTo(k, pager.currentPage.coerceAtMost(pages.size - 1).coerceAtLeast(0), null) },
                onRename = { nn ->
                    val pg = HomeLayout.pages(p); pg.forEach { page -> val i = page.indexOf("f:$name"); if (i >= 0) page[i] = "f:$nn" }
                    HomeLayout.saveFolder(p, nn, HomeLayout.folder(p, name)); p.edit().remove("fd_$name").apply(); HomeLayout.savePages(p, pg); openFolder = nn })
        }
    }

    menu?.let { a ->
        val onHome = remember(tick, a.key) { a.key in HomeLayout.allOnHome(p) }
        AppMenu(a, onHome, a.key in locked, onDismiss = { menu = null },
            onEdit = { menu = null; edit = true; selected = a.key },
            onToggleHome = { menu = null; if (onHome) removeFromHome(a.key) else moveTo(a.key, (pages.size - 1).coerceAtLeast(0), null) },
            onRename = { menu = null; rename = a }, onIcon = { menu = null; iconPick = a })
    }
    rename?.let { a -> RenameDialog(a) { rename = null } }
    iconPick?.let { a -> IconPicker(a) { iconPick = null; IconState.bump() } }
    breaker?.let { (a, m) ->
        AlertDialog(onDismissRequest = { breaker = null }, title = { Text("⏳ Limite atteinte") },
            text = { Text("Tu as déjà passé $m min sur ${a.label} aujourd'hui.") },
            confirmButton = { TextButton({ breaker = null; launch(ctx, a) }) { Text("Ignorer pour aujourd'hui") } },
            dismissButton = { TextButton({ breaker = null }) { Text("OK") } })
    }
    if (addWidget) WidgetGallery(act, onDone = { addWidget = false })
}

@Composable
fun EditChip(t: String, onClick: () -> Unit) = Glass(Modifier.padding(horizontal = 4.dp).clickable { onClick() }, RoundedCornerShape(50), tint = true) {
    Text(t, color = Color.White, fontFamily = SF, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
}

@Composable
fun RemoveBadge(modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.offset((-6).dp, (-6).dp).size(22.dp).clip(CircleShape).background(Color(0xE6555558)).clickable { onClick() }, contentAlignment = Alignment.Center) {
        Text("−", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Jiggle(on: Boolean, seed: Int, content: @Composable () -> Unit) {
    if (!on) { content(); return }
    val t = rememberInfiniteTransition(label = "j")
    val a by t.animateFloat(-1.6f, 1.6f, infiniteRepeatable(tween(130 + (seed % 3) * 15, easing = LinearEasing), RepeatMode.Reverse), label = "r")
    Box(Modifier.rotate(if (seed % 2 == 0) a else -a)) { content() }
}

/* ======================= Grid with iOS widgets ======================= */
@Composable
fun HomeGrid(items: List<String>, byKey: Map<String, App>, counts: Map<String, Int>, edit: Boolean, selected: String?, act: MainActivity,
             onTap: (String) -> Unit, onLong: (String) -> Unit, onRemove: (String) -> Unit, onOpenApp: (App) -> Unit) {
    val ui = LocalUi.current
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        val cellW = maxWidth / 4
        val cellH = ui.iconSize.dp + (if (ui.labels) 30.dp else 16.dp)
        // place items in a 4-column grid
        val placed = remember(items.joinToString("|")) { val occ = ArrayList<BooleanArray>(); items.map { item ->
            val (w, h) = HomeLayout.span(item)
            var r = 0; var c = 0
            outer@ while (true) {
                while (occ.size < r + h) occ.add(BooleanArray(4))
                c = 0
                while (c + w <= 4) {
                    var ok = true
                    for (rr in r until r + h) for (cc in c until c + w) if (occ[rr][cc]) ok = false
                    if (ok) break@outer
                    c++
                }
                r++
            }
            for (rr in r until r + h) for (cc in c until c + w) occ[rr][cc] = true
            Triple(item, r, c)
        } }
        placed.forEachIndexed { idx, (item, r, c) ->
            val (w, h) = HomeLayout.span(item)
            Box(Modifier.offset(cellW * c, cellH * r).size(cellW * w, cellH * h), contentAlignment = Alignment.TopCenter) {
                Jiggle(edit, idx) {
                    Box(Modifier.combinedClickable(onClick = { onTap(item) }, onLongClick = { onLong(item) })
                        .then(if (selected == item) Modifier.background(Color.White.copy(alpha = .25f), RoundedCornerShape(18.dp)) else Modifier)) {
                        when {
                            item.startsWith("w:") || item.startsWith("aw:") ->
                                Box(Modifier.size(cellW * w - 12.dp, cellH * h - 10.dp).padding(top = 2.dp)) { BuiltInWidget(item, act, onOpenApp) }
                            item.startsWith("f:") -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                FolderTile(item.removePrefix("f:"), byKey, counts)
                                if (ui.labels) AppLabel(item.removePrefix("f:"), cellW)
                            }
                            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                val a = byKey[item]
                                AppIcon(a, ui.iconSize.dp, counts[a?.pkg] ?: 0)
                                if (ui.labels) AppLabel(a?.label ?: "", cellW)
                            }
                        }
                        if (edit) RemoveBadge(Modifier.align(Alignment.TopStart)) { onRemove(item) }
                    }
                }
            }
        }
    }
}

@Composable
fun FolderTile(name: String, byKey: Map<String, App>, counts: Map<String, Int>) {
    val ctx = LocalContext.current
    val ui = LocalUi.current
    val tick = NiaState.tick.intValue
    val inside = remember(tick, name, byKey) { HomeLayout.folder(niaPrefs(ctx), name).mapNotNull { byKey[it] } }
    val s = ui.iconSize.dp
    Box {
        Glass(Modifier.size(s), RoundedCornerShape(s * 0.235f)) {
            FlowRow(Modifier.padding(s * 0.12f), maxItemsInEachRow = 3, horizontalArrangement = Arrangement.spacedBy(s * 0.04f), verticalArrangement = Arrangement.spacedBy(s * 0.04f)) {
                inside.take(9).forEach { a -> a.icon?.let { Image(it, null, Modifier.size(s * 0.22f).clip(RoundedCornerShape(3.dp))) } }
            }
        }
        val b = inside.sumOf { counts[it.pkg] ?: 0 }
        if (b > 0 && ui.badges) Box(Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).size(22.dp).clip(CircleShape).background(IOS.red), contentAlignment = Alignment.Center) {
            Text("$b", color = Color.White, fontSize = 12.sp, fontFamily = SF) }
    }
}

@Composable
fun FolderOverlay(name: String, byKey: Map<String, App>, counts: Map<String, Int>, onOpen: (App) -> Unit, onClose: () -> Unit, onRemove: (String) -> Unit, onRename: (String) -> Unit) {
    val ctx = LocalContext.current
    val ui = LocalUi.current
    val tick = NiaState.tick.intValue
    val keys = remember(tick, name) { HomeLayout.folder(niaPrefs(ctx), name) }
    var renaming by remember { mutableStateOf(false) }
    var txt by remember(name) { mutableStateOf(name) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .35f)).pointerInput(Unit) { detectTapGestures { onClose() } }, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (renaming) Glass(Modifier.padding(bottom = 16.dp), RoundedCornerShape(14.dp)) {
                BasicTextField(txt, { txt = it }, singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 26.sp, fontFamily = SF, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                    cursorBrush = SolidColor(Color.White), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { renaming = false; if (txt.isNotBlank() && txt != name) onRename(txt.trim().replace("|", "")) }),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).widthIn(min = 160.dp))
            } else Text(name, color = Color.White, fontFamily = SF, fontWeight = FontWeight.Bold, fontSize = 30.sp,
                modifier = Modifier.padding(bottom = 16.dp).clickable { renaming = true })
            Glass(Modifier.padding(horizontal = 28.dp).pointerInput(Unit) { detectTapGestures { } }, RoundedCornerShape(38.dp)) {
                FlowRow(Modifier.padding(20.dp), maxItemsInEachRow = 3, horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    keys.mapNotNull { byKey[it] }.forEach { a ->
                        Column(Modifier.combinedClickable(onClick = { onClose(); onOpen(a) }, onLongClick = { onRemove(a.key) }), horizontalAlignment = Alignment.CenterHorizontally) {
                            AppIcon(a, ui.iconSize.dp, counts[a.pkg] ?: 0)
                            AppLabel(a.label, ui.iconSize.dp + 16.dp)
                        }
                    }
                }
            }
            Text("Touche le nom pour renommer · appui long sur une app pour la sortir", color = Color.White.copy(alpha = .7f), fontSize = 12.sp, fontFamily = SF, modifier = Modifier.padding(top = 14.dp))
        }
    }
}

/* ======================= Built-in widgets ======================= */
val CLOCK_MODELS = listOf("Classique", "Sombre", "Numérique", "Empilé", "Minimal", "ColorOS")

@Composable
fun BuiltInWidget(item: String, act: MainActivity, onOpenApp: (App) -> Unit) {
    val size = HomeLayout.size(item)
    when (HomeLayout.base(item)) {
        "w:weather" -> WeatherWidget(size)
        "w:calendar" -> CalendarWidget(size)
        "w:battery" -> BatteryWidget(size)
        "w:clock" -> ClockWidget(size)
        "w:music" -> MusicWidget(size)
        else -> if (item.startsWith("aw:")) AndroidWidget(act.host, HomeLayout.widgetId(item)) else Glass(Modifier.fillMaxSize()) {}
    }
}

/** Widget background: 0 = its own colour, 1 = Liquid Glass, 2 = your photo. Content gets `true` when it sits on a dark background. */
@Composable
fun WidgetFrame(base: String, default: Brush?, defaultDark: Boolean, content: @Composable BoxScope.(Boolean) -> Unit) {
    val ctx = LocalContext.current
    val tick = NiaState.tick.intValue
    val style = remember(tick) { niaPrefs(ctx).getInt("ws_$base", 0) }
    val shape = RoundedCornerShape(24.dp)
    if (style == 2) {
        val img by produceState<ImageBitmap?>(WallCache.map["file_widget"]?.asImageBitmap(), tick) { value = withContext(Dispatchers.Default) { wallBitmap(ctx, "file_widget")?.asImageBitmap() } }
        Box(Modifier.fillMaxSize().clip(shape).background(Color(0xFF333333))) {
            img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x22000000), Color(0x77000000)))))
            content(true)
        }
    } else if (style == 1 || default == null) Glass(Modifier.fillMaxSize(), shape) { content(true) }
    else Box(Modifier.fillMaxSize().clip(shape).background(default)) { content(defaultDark) }
}

@Composable
fun AndroidWidget(host: AppWidgetHost, id: Int) {
    val ctx = LocalContext.current
    val info = remember(id) { try { AppWidgetManager.getInstance(ctx).getAppWidgetInfo(id) } catch (_: Throwable) { null } }
    if (info == null) { Glass(Modifier.fillMaxSize()) { Text("Widget indisponible", color = Color.White, modifier = Modifier.align(Alignment.Center)) }; return }
    Glass(Modifier.fillMaxSize()) {
        AndroidView(factory = { c -> host.createView(c, id, info).apply { setAppWidget(id, info) } }, modifier = Modifier.fillMaxSize().padding(4.dp))
    }
}

@Composable
fun WeatherWidget(size: Char) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    val tick = NiaState.tick.intValue
    val city = remember(tick) { p.getString("w_city", "") ?: "" }
    val has = remember(tick) { p.contains("w_temp") }
    val code = remember(tick) { p.getInt("w_code", 0) }
    val night = Calendar.getInstance().get(Calendar.HOUR_OF_DAY).let { it < 6 || it >= 19 }
    val bg = if (night) listOf(Color(0xFF0F1C3F), Color(0xFF2B3A67)) else when (code) { 0, 1 -> listOf(Color(0xFF2E7CF6), Color(0xFF68B5FF)); 2, 3 -> listOf(Color(0xFF5B7DA6), Color(0xFF8FA9C6)); else -> listOf(Color(0xFF4C5E77), Color(0xFF7A8BA1)) }
    val big = size == 'L'
    WidgetFrame("w:weather", Brush.verticalGradient(bg), true) { _ ->
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            if (city.isBlank()) { Text("Météo", color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 15.sp); Text("Touche pour choisir ta ville", color = Color.White.copy(alpha = .85f), fontFamily = SF, fontSize = 13.sp); return@Column }
            Text("$city ➤", color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = if (big) 20.sp else 15.sp, maxLines = 1)
            Text(if (has) "${p.getInt("w_temp", 0)}°" else "--°", color = Color.White, fontFamily = SF, fontWeight = FontWeight.Light,
                fontSize = when (size) { 'L' -> 84.sp; 'M' -> 44.sp; else -> 38.sp }, lineHeight = when (size) { 'L' -> 88.sp; else -> 46.sp })
            Spacer(Modifier.weight(1f))
            Text("${Weather.emoji(code)}  ${Weather.words(code)}", color = Color.White, fontFamily = SF, fontWeight = FontWeight.Medium, fontSize = if (big) 18.sp else 13.sp, maxLines = 1)
            if (has) Text("H:${p.getInt("w_max", 0)}°  B:${p.getInt("w_min", 0)}°", color = Color.White, fontFamily = SF, fontSize = if (big) 16.sp else 12.sp)
        }
    }
}

@Composable
fun CalendarWidget(size: Char) {
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(Date()) }
    val events by produceState(emptyList<Pair<String, Long>>()) { while (true) { value = withContext(Dispatchers.IO) { nextEvents(ctx, 5) }; now = Date(); delay(5 * 60_000L) } }
    WidgetFrame("w:calendar", Brush.verticalGradient(listOf(Color.White, Color.White)), false) { dark ->
        val fg = if (dark) Color.White else Color.Black; val sub = if (dark) Color.White.copy(alpha = .75f) else Color(0xFF8E8E93)
        Column(Modifier.fillMaxSize().clickable { safeStart(ctx, Intent(Intent.ACTION_VIEW, android.provider.CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build())) }.padding(12.dp)) {
            Text(SimpleDateFormat("EEEE", Locale.FRANCE).format(now).uppercase(), color = IOS.red, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = if (size == 'L') 15.sp else 11.sp)
            Text(SimpleDateFormat("d", Locale.FRANCE).format(now), color = fg, fontFamily = SF, fontWeight = FontWeight.Light, fontSize = if (size == 'L') 64.sp else 38.sp, lineHeight = if (size == 'L') 66.sp else 40.sp)
            if (events.isEmpty()) Text("Aucun événement", color = sub, fontFamily = SF, fontSize = 11.sp)
            events.take(when (size) { 'L' -> 5; 'M' -> 2; else -> 2 }).forEach { (t, b) ->
                Row(Modifier.padding(top = 3.dp)) {
                    Box(Modifier.width(3.dp).height(26.dp).clip(RoundedCornerShape(2.dp)).background(IOS.purple))
                    Column(Modifier.padding(start = 5.dp)) {
                        Text(t, color = fg, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, maxLines = 1)
                        Text(SimpleDateFormat("EEE HH:mm", Locale.FRANCE).format(Date(b)), color = sub, fontFamily = SF, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun rememberBattery(): Pair<Int, Boolean> {
    val ctx = LocalContext.current
    val v by produceState(0 to false) {
        while (true) {
            value = try { ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let {
                (it.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / it.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)) to
                    (it.getIntExtra(BatteryManager.EXTRA_STATUS, -1) == BatteryManager.BATTERY_STATUS_CHARGING) } ?: (0 to false) } catch (_: Throwable) { 0 to false }
            delay(30_000)
        }
    }
    return v
}

@Composable
fun BatteryWidget(size: Char) {
    val (lvl, charging) = rememberBattery()
    val col = if (lvl <= 20 && !charging) IOS.red else IOS.green
    val ring = when (size) { 'L' -> 160.dp; 'M' -> 88.dp; else -> 72.dp }
    WidgetFrame("w:battery", null, true) { _ ->
        Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(ring)) {
                    drawArc(Color.White.copy(alpha = .2f), 0f, 360f, false, style = Stroke(ring.toPx() / 9f, cap = StrokeCap.Round))
                    drawArc(col, -90f, 360f * lvl / 100f, false, style = Stroke(ring.toPx() / 9f, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (charging) "⚡" else "📱", fontSize = if (size == 'L') 34.sp else 20.sp)
                    if (size == 'S') Text("$lvl %", color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
            if (size != 'S') Column(Modifier.padding(start = 18.dp)) {
                Text("$lvl %", color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = if (size == 'L') 40.sp else 28.sp)
                Text(if (charging) "En charge" else "Téléphone", color = Color.White.copy(alpha = .75f), fontFamily = SF, fontSize = 14.sp)
            }
        }
    }
}

@Composable
fun ClockWidget(size: Char) {
    val ctx = LocalContext.current
    val tick = NiaState.tick.intValue
    val model = remember(tick) { niaPrefs(ctx).getInt("clockw_model", 5) }
    var now by remember { mutableStateOf(Calendar.getInstance()) }
    LaunchedEffect(Unit) { while (true) { now = Calendar.getInstance(); delay(1000) } }
    val fmt = { f: String -> SimpleDateFormat(f, Locale.FRANCE).format(now.time) }
    val faceBg = if (model == 5) null else if (model == 1) Brush.verticalGradient(listOf(Color(0xFF1C1C1E), Color(0xFF000000))) else Brush.verticalGradient(listOf(Color(0xFF1C1C1E), Color(0xFF2C2C2E)))
    WidgetFrame("w:clock", faceBg, true) { _ ->
        when (model) {
            5 -> Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.Center) {   // ColorOS Flux clock
                val p = niaPrefs(ctx)
                Text(fmt("HH:mm"), color = Color.White, fontFamily = SF, fontWeight = FontWeight.Light, fontSize = when (size) { 'L' -> 92.sp; 'M' -> 58.sp; else -> 40.sp }, lineHeight = when (size) { 'L' -> 94.sp; 'M' -> 60.sp; else -> 42.sp })
                Text(fmt("EEE d MMMM").replaceFirstChar { it.uppercase() } + if (p.contains("w_temp") && size != 'S') "  ·  ${Weather.emoji(p.getInt("w_code", 0))} ${p.getInt("w_temp", 0)}°" else "",
                    color = Color.White.copy(alpha = .88f), fontFamily = SF, fontWeight = FontWeight.Medium, fontSize = if (size == 'S') 11.sp else 15.sp, maxLines = 1)
            }
            2 -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {   // numérique
                Text(fmt("HH:mm"), color = Color.White, fontFamily = SF, fontWeight = FontWeight.Bold, fontSize = when (size) { 'L' -> 96.sp; 'M' -> 64.sp; else -> 44.sp })
                Text(fmt("EEEE d MMMM").replaceFirstChar { it.uppercase() }, color = Color.White.copy(alpha = .8f), fontFamily = SF, fontSize = if (size == 'S') 11.sp else 15.sp)
            }
            3 -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {   // empilé
                val fs = when (size) { 'L' -> 110.sp; 'M' -> 58.sp; else -> 52.sp }
                Text(fmt("HH"), color = Color.White, fontFamily = SF, fontWeight = FontWeight.Black, fontSize = fs, lineHeight = fs)
                Text(fmt("mm"), color = IOS.orange, fontFamily = SF, fontWeight = FontWeight.Black, fontSize = fs, lineHeight = fs)
            }
            4 -> Text(fmt("HH:mm"), color = Color.White, fontFamily = SF, fontWeight = FontWeight.Thin, fontSize = when (size) { 'L' -> 110.sp; 'M' -> 72.sp; else -> 50.sp },
                modifier = Modifier.align(Alignment.Center))
            else -> Row(Modifier.fillMaxSize().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                AnalogFace(now, model == 1, Modifier.fillMaxHeight().aspectRatio(1f))
                if (size == 'M') Column(Modifier.padding(start = 16.dp)) {
                    Text(fmt("HH:mm"), color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 40.sp)
                    Text(fmt("EEEE d MMM").replaceFirstChar { it.uppercase() }, color = Color.White.copy(alpha = .75f), fontFamily = SF, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
fun AnalogFace(now: Calendar, darkFace: Boolean, modifier: Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2; val c = center
        val face = if (darkFace) Color(0xFF111111) else Color.White; val ink = if (darkFace) Color.White else Color.Black
        drawCircle(face, r)
        for (i in 0 until 60) { val a = Math.toRadians(i * 6.0 - 90); val l = if (i % 5 == 0) .86f else .92f
            drawLine(ink.copy(alpha = if (i % 5 == 0) .9f else .35f), Offset(c.x + r * l * cos(a).toFloat(), c.y + r * l * sin(a).toFloat()),
                Offset(c.x + r * .96f * cos(a).toFloat(), c.y + r * .96f * sin(a).toFloat()), if (i % 5 == 0) r / 30f else r / 60f) }
        fun hand(v: Float, per: Float, len: Float, w: Float, col: Color) { val a = Math.toRadians(v / per * 360.0 - 90)
            drawLine(col, c, Offset(c.x + r * len * cos(a).toFloat(), c.y + r * len * sin(a).toFloat()), w, StrokeCap.Round) }
        val h = now.get(Calendar.HOUR) + now.get(Calendar.MINUTE) / 60f; val m = now.get(Calendar.MINUTE) + now.get(Calendar.SECOND) / 60f
        hand(h, 12f, .5f, r / 9f, ink); hand(m, 60f, .75f, r / 14f, ink); hand(now.get(Calendar.SECOND).toFloat(), 60f, .82f, r / 40f, IOS.orange)
        drawCircle(IOS.orange, r / 18f)
    }
}

data class MediaInfo(val ctrl: MediaController?, val title: String, val artist: String, val playing: Boolean)
@Composable
fun rememberMedia(): MediaInfo {
    val ctx = LocalContext.current
    val v by produceState(MediaInfo(null, "", "", false)) {
        while (true) {
            value = try {
                if (NotifService.enabled(ctx)) {
                    val l = ctx.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(ctx, NotifService::class.java))
                    val c = l.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: l.firstOrNull { it.metadata != null }
                    MediaInfo(c, c?.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "", c?.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "",
                        c?.playbackState?.state == PlaybackState.STATE_PLAYING)
                } else MediaInfo(null, "", "", false)
            } catch (_: Throwable) { MediaInfo(null, "", "", false) }
            delay(2500)
        }
    }
    return v
}

@Composable
fun MusicWidget(size: Char) {
    val ctx = LocalContext.current
    val m = rememberMedia()
    WidgetFrame("w:music", null, true) { _ ->
        val art = when (size) { 'L' -> 140.dp; 'M' -> 64.dp; else -> 52.dp }
        val content = @Composable {
            Box(Modifier.size(art).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(IOS.pink, IOS.orange))), contentAlignment = Alignment.Center) { Text("♫", fontSize = (art.value / 2.4f).sp, color = Color.White) }
        }
        val info = @Composable {
            Text(m.title.ifBlank { "Aucune musique" }, color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = if (size == 'L') 20.sp else 15.sp, maxLines = 1)
            Text(if (m.ctrl == null && !NotifService.enabled(ctx)) "Autorise les notifications dans Réglages" else m.artist, color = Color.White.copy(alpha = .7f), fontFamily = SF, fontSize = 13.sp, maxLines = 1)
            Row(Modifier.padding(top = 6.dp)) {
                val fs = if (size == 'L') 30.sp else 22.sp
                Text("⏮", fontSize = fs, color = Color.White, modifier = Modifier.clickable { m.ctrl?.transportControls?.skipToPrevious() }.padding(horizontal = 8.dp))
                Text(if (m.playing) "⏸" else "▶", fontSize = fs, color = Color.White, modifier = Modifier.clickable { if (m.playing) m.ctrl?.transportControls?.pause() else m.ctrl?.transportControls?.play() }.padding(horizontal = 8.dp))
                Text("⏭", fontSize = fs, color = Color.White, modifier = Modifier.clickable { m.ctrl?.transportControls?.skipToNext() }.padding(horizontal = 8.dp))
            }
        }
        if (size == 'L') Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { content(); Spacer(Modifier.height(10.dp)); info() }
        else if (size == 'S') Column(Modifier.fillMaxSize().padding(10.dp)) { content(); Text(m.title.ifBlank { "Musique" }, color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
            Text(if (m.playing) "⏸" else "▶", fontSize = 20.sp, color = Color.White, modifier = Modifier.clickable { if (m.playing) m.ctrl?.transportControls?.pause() else m.ctrl?.transportControls?.play() }) }
        else Row(Modifier.fillMaxSize().padding(14.dp), verticalAlignment = Alignment.CenterVertically) { content(); Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { info() } }
    }
}

@Composable
fun WidgetGallery(act: MainActivity, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    val providers = remember { try { AppWidgetManager.getInstance(ctx).installedProviders.sortedBy { it.loadLabel(ctx.packageManager).lowercase() } } catch (_: Throwable) { emptyList() } }
    fun addBuiltIn(k: String) {
        val pg = HomeLayout.pages(p); if (pg.isEmpty()) pg.add(mutableListOf()); pg[0].add(0, k); HomeLayout.savePages(p, pg)
        Toast.makeText(ctx, "Ajouté en haut de la page 1 ✔", Toast.LENGTH_SHORT).show(); onDone()
    }
    ModalBottomSheet(onDismissRequest = onDone, containerColor = Color(0xFF1C1C1E)) {
        LazyColumn(Modifier.padding(horizontal = 18.dp).heightIn(max = 620.dp)) {
            item { Text("Widgets", color = Color.White, fontFamily = SF, fontWeight = FontWeight.Bold, fontSize = 28.sp, modifier = Modifier.padding(bottom = 10.dp)) }
            item { Text("WIDGETS NIA", color = IOS.gray, fontFamily = SF, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp)) }
            item { Text("Après l'ajout : appui long sur le fond › touche le widget pour changer sa taille, son fond (couleur, verre, photo) et le modèle d'horloge.", color = IOS.gray, fontFamily = SF, fontSize = 12.sp) }
            items(listOf("w:weather" to "🌤 Météo", "w:calendar" to "📅 Calendrier", "w:battery" to "🔋 Batteries", "w:clock" to "🕒 Horloge", "w:music" to "🎵 Musique")) { (k, n) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF2C2C2E)).clickable { addBuiltIn(k) }.padding(14.dp)) {
                    Text(n, color = Color.White, fontFamily = SF, fontSize = 16.sp, modifier = Modifier.weight(1f)); Text("＋", color = IOS.blue, fontSize = 18.sp)
                }
            }
            item { Text("WIDGETS DE TES APPS", color = IOS.gray, fontFamily = SF, fontSize = 12.sp, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp)) }
            items(providers) { pr ->
                val ic = remember(pr) { try { pr.loadIcon(ctx, 0)?.toBmp(72) } catch (_: Throwable) { null } }
                val app = remember(pr) { try { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pr.provider.packageName, 0)).toString() } catch (_: Throwable) { "" } }
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF2C2C2E)).clickable { onDone(); act.addWidget(pr) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (ic != null) Image(ic, null, Modifier.size(34.dp)) else Spacer(Modifier.size(34.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(pr.loadLabel(ctx.packageManager), color = Color.White, fontFamily = SF, fontSize = 15.sp, maxLines = 1)
                        Text(app, color = IOS.gray, fontFamily = SF, fontSize = 12.sp, maxLines = 1)
                    }
                    Text("＋", color = IOS.blue, fontSize = 18.sp)
                }
            }
            item { Spacer(Modifier.height(30.dp)) }
        }
    }
}

/* ======================= App Library ======================= */
@Composable
fun AppLibrary(apps: List<App>, counts: Map<String, Int>, onOpen: (App) -> Unit, onLong: (App) -> Unit, onSearch: () -> Unit) {
    val ctx = LocalContext.current
    val ui = LocalUi.current
    val tick = NiaState.tick.intValue
    val byKey = remember(apps) { apps.associateBy { it.key } }
    val recent = remember(tick, apps) { (niaPrefs(ctx).getString("recent", "") ?: "").split("|").mapNotNull { byKey[it] }.take(4) }
    val cats = remember(apps) { apps.groupBy { categoryName(it.cat) }.toList().sortedByDescending { it.second.size } }
    var catOpen by remember { mutableStateOf<Pair<String, List<App>>?>(null) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        item {
            Glass(Modifier.fillMaxWidth().padding(vertical = 8.dp).clickable { onSearch() }, RoundedCornerShape(14.dp)) {
                Text("🔍  Bibliothèque d'apps", color = Color.White.copy(alpha = .8f), fontFamily = SF, fontSize = 16.sp, modifier = Modifier.padding(12.dp))
            }
        }
        val groups = (if (recent.isNotEmpty()) listOf("Suggestions" to recent) else emptyList()) + cats
        items(groups.chunked(2)) { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { (name, list) ->
                    Column(Modifier.weight(1f)) {
                        Glass(Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(26.dp)) {
                            Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                                list.take(4).chunked(2).forEachIndexed { ri, pair ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                        pair.forEachIndexed { ci, a ->
                                            if (ri == 1 && ci == 1 && list.size > 4) Glass(Modifier.size(56.dp).clickable { catOpen = name to list }, RoundedCornerShape(14.dp), tint = true) {
                                                FlowRow(Modifier.padding(6.dp), maxItemsInEachRow = 2) { list.drop(3).take(4).forEach { x -> x.icon?.let { Image(it, null, Modifier.size(20.dp).padding(1.dp)) } } }
                                            } else AppIcon(a, 56.dp, counts[a.pkg] ?: 0, Modifier.combinedClickable(onClick = { onOpen(a) }, onLongClick = { onLong(a) }))
                                        }
                                    }
                                }
                            }
                        }
                        Text(name, style = labelStyle, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).clickable { catOpen = name to list })
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        item { Text("Toutes les apps", color = Color.White, fontFamily = SF, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp)) }
        items(apps, key = { "all" + it.key }) { a ->
            Row(Modifier.fillMaxWidth().combinedClickable(onClick = { onOpen(a) }, onLongClick = { onLong(a) }).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(a, 40.dp, counts[a.pkg] ?: 0)
                Text(a.label, color = Color.White, fontFamily = SF, fontSize = 16.sp, modifier = Modifier.padding(start = 14.dp))
            }
        }
        item { Spacer(Modifier.height(60.dp)) }
    }
    catOpen?.let { (name, list) ->
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .5f)).pointerInput(Unit) { detectTapGestures { catOpen = null } }, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(name, color = Color.White, fontFamily = SF, fontWeight = FontWeight.Bold, fontSize = 26.sp, modifier = Modifier.padding(bottom = 14.dp))
                Glass(Modifier.padding(horizontal = 24.dp).heightIn(max = 520.dp), RoundedCornerShape(34.dp)) {
                    FlowRow(Modifier.padding(18.dp).verticalScroll(rememberScrollState()), maxItemsInEachRow = 4, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        list.forEach { a -> Column(Modifier.clickable { catOpen = null; onOpen(a) }, horizontalAlignment = Alignment.CenterHorizontally) {
                            AppIcon(a, ui.iconSize.dp - 6.dp, counts[a.pkg] ?: 0); AppLabel(a.label, ui.iconSize.dp + 6.dp) } }
                    }
                }
            }
        }
    }
}

/* ======================= Spotlight ======================= */
@Composable
fun Spotlight(apps: List<App>, onOpen: (App) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    var q by remember { mutableStateOf("") }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(150); try { fr.requestFocus() } catch (_: Throwable) {} }
    BackHandler { onClose() }
    val byKey = remember(apps) { apps.associateBy { it.key } }
    val recent = remember { (p.getString("recent", "") ?: "").split("|").mapNotNull { byKey[it] }.take(8) }
    val res = remember(q, apps) { if (q.isBlank()) emptyList() else apps.filter { it.label.contains(q, true) }.sortedBy { !it.label.startsWith(q, true) }.take(8) }
    val calc = remember(q) { Calc.eval(q) }
    val contacts by produceState(emptyList<Contact>(), q) { value = if (p.getBoolean("contacts_on", false) && q.length >= 2) withContext(Dispatchers.IO) { searchContacts(ctx, q) } else emptyList() }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .55f)).systemBarsPadding().pointerInput(Unit) { detectTapGestures { onClose() } }) {
        Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
            Glass(Modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures { } }, RoundedCornerShape(16.dp)) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("🔍", fontSize = 15.sp)
                    BasicTextField(q, { q = it }, singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 18.sp, fontFamily = SF), cursorBrush = SolidColor(IOS.blue),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { res.firstOrNull()?.let { onOpen(it) } ?: if (q.isNotBlank()) webSearch(ctx, q) else Unit }),
                        modifier = Modifier.weight(1f).padding(start = 10.dp).focusRequester(fr),
                        decorationBox = { inner -> if (q.isEmpty()) Text("Rechercher", color = Color.White.copy(alpha = .55f), fontSize = 18.sp, fontFamily = SF); inner() })
                    if (q.isNotEmpty()) Text("✕", color = Color.White.copy(alpha = .7f), modifier = Modifier.clickable { q = "" }.padding(start = 8.dp))
                }
            }
            val list = if (q.isBlank()) recent else res
            if (list.isNotEmpty()) {
                Text(if (q.isBlank()) "Suggestions" else "Applications", color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
                Glass(Modifier.fillMaxWidth(), RoundedCornerShape(22.dp)) {
                    FlowRow(Modifier.padding(12.dp), maxItemsInEachRow = 4, horizontalArrangement = Arrangement.SpaceEvenly, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        list.forEach { a -> Column(Modifier.width(74.dp).clickable { onOpen(a) }, horizontalAlignment = Alignment.CenterHorizontally) { AppIcon(a, 54.dp); AppLabel(a.label, 74.dp) } }
                    }
                }
            }
            if (calc != null) Glass(Modifier.fillMaxWidth().padding(top = 14.dp), RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(16.dp)) { Text("Calculatrice", color = IOS.gray, fontFamily = SF, fontSize = 13.sp); Text("= $calc", color = Color.White, fontFamily = SF, fontWeight = FontWeight.Light, fontSize = 36.sp) }
            }
            if (contacts.isNotEmpty()) {
                Text("Contacts", color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
                Glass(Modifier.fillMaxWidth(), RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(8.dp)) {
                        contacts.forEach { c ->
                            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(38.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xFFA5A5AA), Color(0xFF6E6E73)))), contentAlignment = Alignment.Center) {
                                    Text(c.name.take(1).uppercase(), color = Color.White, fontFamily = SF, fontWeight = FontWeight.SemiBold) }
                                Column(Modifier.weight(1f).padding(start = 12.dp).clickable { safeStart(ctx, Intent(Intent.ACTION_VIEW, android.provider.ContactsContract.Contacts.getLookupUri(c.id, c.lookup))) }) {
                                    Text(c.name, color = Color.White, fontFamily = SF, fontSize = 16.sp); Text(c.number, color = IOS.gray, fontFamily = SF, fontSize = 12.sp) }
                                Text("📞", fontSize = 20.sp, modifier = Modifier.clickable { safeStart(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + c.number))) }.padding(8.dp))
                                Text("💬", fontSize = 20.sp, modifier = Modifier.clickable { safeStart(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + c.number.filter { it.isDigit() }))) }.padding(8.dp))
                            }
                        }
                    }
                }
            }
            if (q.isNotBlank()) Glass(Modifier.fillMaxWidth().padding(top = 14.dp), RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(6.dp)) {
                    Text("🌐  Rechercher « $q » sur le web", color = Color.White, fontFamily = SF, fontSize = 15.sp, modifier = Modifier.fillMaxWidth().clickable { webSearch(ctx, q) }.padding(12.dp))
                    Text("🛍  Chercher « $q » sur le Play Store", color = Color.White, fontFamily = SF, fontSize = 15.sp, modifier = Modifier.fillMaxWidth().clickable {
                        safeStart(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(q)))) }.padding(12.dp))
                }
            }
        }
    }
}

/* ======================= Context menu & dialogs ======================= */
@Composable
fun AppMenu(a: App, onHome: Boolean, isLocked: Boolean, onDismiss: () -> Unit, onEdit: () -> Unit, onToggleHome: () -> Unit, onRename: () -> Unit, onIcon: () -> Unit) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    val shortcuts = remember(a.key) { shortcutsOf(ctx, a.pkg) }
    val watched = remember { p.getStringSet("watch", emptySet())!!.toSet() }
    @Composable fun Row1(t: String, icon: String, color: Color = Color.White, onClick: () -> Unit) {
        Row(Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t, color = color, fontFamily = SF, fontSize = 16.sp, modifier = Modifier.weight(1f)); Text(icon, fontSize = 17.sp, color = color)
        }
    }
    @Composable fun Divider1() = Box(Modifier.fillMaxWidth().padding(start = 18.dp).height(0.5.dp).background(Color(0x33FFFFFF)))
    @Composable fun Group(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF2C2C2E)), content = content)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF1C1C1E)) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 30.dp).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
                AppIcon(a, 52.dp)
                Text(a.label, color = Color.White, fontFamily = SF, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.padding(start = 14.dp), maxLines = 1)
            }
            if (shortcuts.isNotEmpty()) Group { shortcuts.forEachIndexed { i, s -> if (i > 0) Divider1(); Row1((s.shortLabel ?: s.longLabel ?: "Raccourci").toString(), "↗") { startShortcut(ctx, s); onDismiss() } } }
            Group {
                Row1("Modifier l'écran d'accueil", "▦") { onEdit() }; Divider1()
                Row1(if (onHome) "Retirer de l'écran d'accueil" else "Ajouter à l'écran d'accueil", if (onHome) "⊖" else "⊕") { onToggleHome() }; Divider1()
                Row1("Renommer", "✎") { onRename() }; Divider1()
                Row1("Changer l'icône", "◐") { onIcon() }
            }
            Group {
                Row1(if (isLocked) "Ne plus exiger le code" else "Exiger le code / empreinte", "🔒") {
                    val s = p.getStringSet("locked", emptySet())!!.toMutableSet(); if (isLocked) s.remove(a.key) else s.add(a.key)
                    p.edit().putStringSet("locked", s).apply(); NiaState.bump(); onDismiss() }; Divider1()
                Row1(if (a.key in watched) "Retirer la limite de temps" else "Limiter le temps (Temps d'écran)", "⏳") {
                    val s = p.getStringSet("watch", emptySet())!!.toMutableSet(); if (a.key in s) s.remove(a.key) else s.add(a.key)
                    p.edit().putStringSet("watch", s).apply()
                    if (!usageGranted(ctx)) { Toast.makeText(ctx, "Autorise « Accès aux données d'utilisation » pour Nia", Toast.LENGTH_LONG).show(); safeStart(ctx, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                    onDismiss() }; Divider1()
                Row1("Masquer l'app", "👁") { val s = p.getStringSet("hidden", emptySet())!!.toMutableSet(); s.add(a.key); p.edit().putStringSet("hidden", s).apply()
                    val pg = HomeLayout.pages(p); pg.forEach { it.remove(a.key) }; HomeLayout.savePages(p, pg); onDismiss() }; Divider1()
                Row1("Infos sur l'app", "ⓘ") { safeStart(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}"))); onDismiss() }
            }
            Group { Row1("Supprimer l'app", "🗑", IOS.red) { safeStart(ctx, Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}"))); onDismiss() } }
        }
    }
}

@Composable
fun RenameDialog(a: App, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    var txt by remember { mutableStateOf(a.label) }
    AlertDialog(onDismissRequest = onDone, title = { Text("Renommer") }, text = { TextField(txt, { txt = it }, singleLine = true) },
        confirmButton = { TextButton({ p.edit().apply { if (txt.isBlank()) remove("rn_${a.key}") else putString("rn_${a.key}", txt.trim()) }.apply(); IconState.bump(); onDone() }) { Text("OK") } },
        dismissButton = { TextButton({ p.edit().remove("rn_${a.key}").apply(); IconState.bump(); onDone() }) { Text("Nom d'origine") } })
}

@Composable
fun IconPicker(a: App, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    val packs = remember { IconPack.list(ctx) }
    var pack by remember { mutableStateOf<IconPack?>(null) }
    var filter by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(onDismissRequest = onDone, title = { Text("Icône de ${a.label}") }, confirmButton = {},
        dismissButton = { TextButton({ p.edit().remove("ic_${a.key}").apply(); onDone() }) { Text("Icône d'origine") } },
        text = {
            Column {
                if (packs.isEmpty()) Text("Installe un pack d'icônes depuis le Play Store (ex. Arcticons, Delta, Whicons), puis reviens ici.")
                FlowRow {
                    packs.forEach { (pkg, label) ->
                        FilterChip(pack?.pkg == pkg, { loading = true; scope.launch { pack = withContext(Dispatchers.IO) { IconPack.load(ctx, pkg)?.also { it.names.size } }; loading = false } },
                            { Text(label) }, Modifier.padding(end = 6.dp))
                    }
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                pack?.let { ip ->
                    TextField(filter, { filter = it }, singleLine = true, placeholder = { Text("Filtrer") })
                    val names = remember(ip, filter) { ip.names.filter { filter.isBlank() || it.contains(filter.lowercase().replace(" ", "_")) } }
                    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(androidx.compose.foundation.lazy.grid.GridCells.Fixed(5), Modifier.height(300.dp)) {
                        items(names.size) { i ->
                            val n = names[i]
                            val bmp by produceState<ImageBitmap?>(null, ip, n) { value = withContext(Dispatchers.IO) { ip.byName(n)?.toBmp(96) } }
                            Box(Modifier.size(52.dp).padding(4.dp).clickable { p.edit().putString("ic_${a.key}", "${ip.pkg}:$n").apply(); onDone() }) {
                                bmp?.let { Image(it, null, Modifier.fillMaxSize()) }
                            }
                        }
                    }
                }
            }
        })
}
