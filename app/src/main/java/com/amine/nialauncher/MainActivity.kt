package com.amine.nialauncher

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

data class App(val label: String, val pkg: String, val cls: String, val icon: ImageBitmap)

class MainActivity : ComponentActivity() {
    private val reload = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { Launcher(reload.intValue) } }
    }

    override fun onResume() { super.onResume(); reload.intValue++ }
}

fun Drawable.toBmp(size: Int = 112): ImageBitmap {
    val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(b); setBounds(0, 0, size, size); draw(c)
    return b.asImageBitmap()
}

fun loadApps(ctx: Context): List<App> {
    val la = ctx.getSystemService(LauncherApps::class.java)
    return la.getActivityList(null, Process.myUserHandle())
        .filter { it.applicationInfo.packageName != ctx.packageName }
        .map { App(it.label.toString(), it.componentName.packageName, it.componentName.className, it.getBadgedIcon(0).toBmp()) }
        .sortedBy { it.label.lowercase(Locale.ROOT) }
}

fun letterOf(s: String): String {
    val c = s.firstOrNull()?.uppercaseChar() ?: '#'
    return if (c in 'A'..'Z') c.toString() else "#"
}

fun launch(ctx: Context, a: App) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(a.pkg, a.cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {}
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Launcher(reloadKey: Int) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("nia", Context.MODE_PRIVATE) }
    var apps by remember { mutableStateOf(emptyList<App>()) }
    var favs by remember { mutableStateOf(prefs.getString("favs", "")!!.split("|").filter { it.isNotEmpty() }) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var menuApp by remember { mutableStateOf<App?>(null) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(reloadKey) {
        apps = loadApps(ctx); query = ""; searching = false
        listState.scrollToItem(0)
    }
    fun saveFavs(l: List<String>) { favs = l; prefs.edit().putString("favs", l.joinToString("|")).apply() }

    BackHandler { query = ""; searching = false; scope.launch { listState.animateScrollToItem(0) } }

    val favApps = favs.mapNotNull { k -> apps.find { it.pkg + "/" + it.cls == k } }
    val shown = if (query.isBlank()) apps else apps.filter { it.label.contains(query, true) }
    val grouped = shown.groupBy { letterOf(it.label) }
    val letters = grouped.keys.toList()

    // item index of each letter header (after header items)
    val headerCount = if (query.isBlank()) 2 + favApps.size else 1
    val letterIndex = remember(shown, favApps.size) {
        val m = mutableMapOf<String, Int>(); var i = headerCount
        grouped.forEach { (l, list) -> m[l] = i; i += 1 + list.size }; m
    }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x99000000), Color(0xCC000000))))) {
        Row(Modifier.fillMaxSize().systemBarsPadding()) {
            LazyColumn(Modifier.weight(1f).fillMaxHeight(), state = listState, contentPadding = PaddingValues(start = 24.dp, bottom = 120.dp)) {
                item { Clock() }
                if (query.isBlank()) {
                    item { Text(if (favApps.isEmpty()) "Appui long sur une app → ★ Favori" else "FAVORIS", color = Color(0xFF9AA0A6), fontSize = 12.sp, letterSpacing = 2.sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)) }
                    items(favApps, key = { "f" + it.pkg + it.cls }) { a ->
                        AppRow(a, big = true, onClick = { launch(ctx, a) }, onLong = { menuApp = a })
                    }
                }
                grouped.forEach { (l, list) ->
                    item(key = "h$l") { Text(l, color = Color(0xFF8AB4F8), fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp)) }
                    items(list, key = { it.pkg + it.cls }) { a ->
                        AppRow(a, big = false, onClick = { launch(ctx, a) }, onLong = { menuApp = a })
                    }
                }
            }
            AlphabetBar(letters) { l -> letterIndex[l]?.let { scope.launch { listState.scrollToItem(it) } } }
        }

        // Search bar
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp)) {
            if (searching) {
                TextField(query, { query = it }, singleLine = true, placeholder = { Text("Rechercher une app…") },
                    shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth(),
                    colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { shown.firstOrNull()?.let { launch(ctx, it) } }),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Go))
            } else {
                Surface(onClick = { searching = true }, shape = RoundedCornerShape(28.dp), color = Color(0x33FFFFFF)) {
                    Text("🔍  Rechercher", color = Color.White, modifier = Modifier.padding(horizontal = 28.dp, vertical = 14.dp))
                }
            }
        }

        menuApp?.let { a ->
            val key = a.pkg + "/" + a.cls; val isFav = key in favs
            AlertDialog(onDismissRequest = { menuApp = null }, title = { Text(a.label) },
                text = {
                    Column {
                        TextButton({ saveFavs(if (isFav) favs - key else favs + key); menuApp = null }) { Text(if (isFav) "☆ Retirer des favoris" else "★ Ajouter aux favoris") }
                        if (isFav && favs.indexOf(key) > 0) TextButton({
                            val l = favs.toMutableList(); val i = l.indexOf(key); Collections.swap(l, i, i - 1); saveFavs(l); menuApp = null
                        }) { Text("↑ Monter dans les favoris") }
                        TextButton({ ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}"))); menuApp = null }) { Text("ⓘ Infos de l'app") }
                        TextButton({ ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}"))); menuApp = null }) { Text("🗑 Désinstaller") }
                    }
                }, confirmButton = {})
        }
    }
}

@Composable
fun Clock() {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(1000) } }
    Column(Modifier.padding(top = 48.dp, bottom = 24.dp)) {
        Text(SimpleDateFormat("HH:mm", Locale.FRANCE).format(now), color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Light)
        Text(SimpleDateFormat("EEEE d MMMM", Locale.FRANCE).format(now).replaceFirstChar { it.uppercase() }, color = Color(0xFFCCCCCC), fontSize = 16.sp)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppRow(a: App, big: Boolean, onClick: () -> Unit, onLong: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = onClick, onLongClick = onLong)
        .padding(vertical = if (big) 10.dp else 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(a.icon, null, Modifier.size(if (big) 40.dp else 32.dp))
        Spacer(Modifier.width(16.dp))
        Text(a.label, color = Color.White, fontSize = if (big) 20.sp else 16.sp, maxLines = 1)
    }
}

// Niagara-style letter rail: drag your thumb along it to jump
@Composable
fun AlphabetBar(letters: List<String>, onLetter: (String) -> Unit) {
    var h by remember { mutableIntStateOf(1) }
    var active by remember { mutableStateOf<String?>(null) }
    fun pick(y: Float) {
        if (letters.isEmpty()) return
        val i = ((y / h) * letters.size).toInt().coerceIn(0, letters.size - 1)
        if (letters[i] != active) { active = letters[i]; onLetter(letters[i]) }
    }
    Box(Modifier.width(36.dp).fillMaxHeight().padding(vertical = 140.dp)) {
        Column(Modifier.fillMaxSize().onSizeChanged { h = it.height }
            .pointerInput(letters) { detectVerticalDragGestures(onDragStart = { pick(it.y) }, onDragEnd = { active = null }) { c, _ -> pick(c.position.y) } },
            verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
            letters.forEach { l ->
                Text(l, fontSize = if (l == active) 18.sp else 11.sp, fontWeight = if (l == active) FontWeight.Bold else FontWeight.Normal,
                    color = if (l == active) Color(0xFF8AB4F8) else Color(0xAAFFFFFF))
            }
        }
    }
}
