@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.amine.nialauncher

import android.app.WallpaperManager
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.cos
import kotlin.math.sin

data class App(val label: String, val pkg: String, val cls: String, val icon: ImageBitmap?, val color: Int = 0xFF888888.toInt()) { val key get() = "$pkg/$cls" }

object AppCache { val version = mutableIntStateOf(0); fun bump() { version.intValue++ } }

data class NiaTheme(val name: String, val accent: Color, val text: Color, val overlay: Color)
val THEMES = listOf(
    NiaTheme("Nuit", Color(0xFF8AB4F8), Color.White, Color(0x88000000)),
    NiaTheme("Noir pur (AMOLED)", Color(0xFFFFFFFF), Color.White, Color(0xFF000000)),
    NiaTheme("Transparent", Color(0xFFFFD54F), Color.White, Color(0x22000000)),
    NiaTheme("Or", Color(0xFFFFC107), Color(0xFFFFF3D6), Color(0x99100A00)),
    NiaTheme("Néon", Color(0xFF00E5FF), Color(0xFFE0FFFF), Color(0x99000814)),
    NiaTheme("Rose", Color(0xFFFF80AB), Color.White, Color(0x8826001A)),
    NiaTheme("Forêt", Color(0xFF69F0AE), Color(0xFFE8F5E9), Color(0x88001A0D)),
    NiaTheme("Clair", Color(0xFF1565C0), Color(0xFF111111), Color(0xCCFFFFFF)),
)
val CLOCKS = listOf("Minimal", "Grand gras", "Avec secondes", "Analogique", "En mots", "Empilé", "Néon", "Aucune")
val FONTS = listOf("Défaut" to FontFamily.Default, "Fin" to FontFamily.SansSerif, "Serif" to FontFamily.Serif, "Mono" to FontFamily.Monospace, "Cursive" to FontFamily.Cursive)
data class Wall(val name: String, val colors: List<Int>, val radial: Boolean = false)
val WALLS = listOf(
    Wall("Minuit", listOf(0xFF0F2027.toInt(), 0xFF203A43.toInt(), 0xFF2C5364.toInt())),
    Wall("Coucher soleil", listOf(0xFFFF512F.toInt(), 0xFFDD2476.toInt())),
    Wall("Aurore", listOf(0xFF00C9FF.toInt(), 0xFF92FE9D.toInt())),
    Wall("Violet", listOf(0xFF41295A.toInt(), 0xFF2F0743.toInt())),
    Wall("Océan", listOf(0xFF2E3192.toInt(), 0xFF1BFFFF.toInt())),
    Wall("Or noir", listOf(0xFF000000.toInt(), 0xFF434343.toInt(), 0xFFB8860B.toInt())),
    Wall("Pêche", listOf(0xFFFFB88C.toInt(), 0xFFDE6262.toInt())),
    Wall("Néon", listOf(0xFFFC00FF.toInt(), 0xFF00DBDE.toInt())),
    Wall("Halo bleu", listOf(0xFF3A7BD5.toInt(), 0xFF000000.toInt()), true),
    Wall("Halo rose", listOf(0xFFEC008C.toInt(), 0xFF120012.toInt()), true),
    Wall("Noir AMOLED", listOf(0xFF000000.toInt(), 0xFF000000.toInt())),
    Wall("Lavande", listOf(0xFFE0C3FC.toInt(), 0xFF8EC5FC.toInt())),
)

class MainActivity : ComponentActivity() {
    private val reload = mutableIntStateOf(0)
    lateinit var host: AppWidgetHost
    val widgetIds = mutableStateListOf<Int>()
    private var pendingId = -1
    private val REQ_CONFIG = 77
    private val prefs by lazy { getSharedPreferences("nia", Context.MODE_PRIVATE) }
    private val bindLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) configureOrAdd(pendingId) else try { host.deleteAppWidgetId(pendingId) } catch (_: Throwable) {}
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try { enableEdgeToEdge() } catch (_: Throwable) {}
        host = AppWidgetHost(applicationContext, 1024)
        widgetIds.addAll(prefs.getString("widgets", "")!!.split(",").mapNotNull { it.toIntOrNull() })
        try { getSystemService(LauncherApps::class.java).registerCallback(pkgCb, android.os.Handler(mainLooper)) } catch (_: Throwable) {}
        setContent { Launcher(reload.intValue, this) }
    }
    override fun onStart() { super.onStart(); try { host.startListening() } catch (_: Throwable) {} }
    override fun onStop() { super.onStop(); try { host.stopListening() } catch (_: Throwable) {} }
    override fun onResume() {
        super.onResume(); reload.intValue++; applyBars()
        if (NiaLock.enabled(this)) NiaLock.start(this)
    }

    private val pkgCb = object : LauncherApps.Callback() {
        override fun onPackageRemoved(p: String?, u: android.os.UserHandle?) = AppCache.bump()
        override fun onPackageAdded(p: String?, u: android.os.UserHandle?) = AppCache.bump()
        override fun onPackageChanged(p: String?, u: android.os.UserHandle?) = AppCache.bump()
        override fun onPackagesAvailable(p: Array<out String>?, u: android.os.UserHandle?, r: Boolean) = AppCache.bump()
        override fun onPackagesUnavailable(p: Array<out String>?, u: android.os.UserHandle?, r: Boolean) = AppCache.bump()
    }
    private var afterAuth: (() -> Unit)? = null
    private val authLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (it.resultCode == RESULT_OK) afterAuth?.invoke(); afterAuth = null }
    fun authThen(f: () -> Unit) {
        val km = getSystemService(android.app.KeyguardManager::class.java)
        @Suppress("DEPRECATION") val i = try { km?.createConfirmDeviceCredentialIntent("Nia Launcher", "Déverrouille pour ouvrir l'app") } catch (_: Throwable) { null }
        if (i == null) { Toast.makeText(this, "Configure un code de verrouillage d'abord", Toast.LENGTH_SHORT).show(); f(); return }
        afterAuth = f; authLauncher.launch(i)
    }
    private val exportL = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u -> u?.let { writeBackup(it) } }
    private val importL = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u -> u?.let { readBackup(it) } }
    private val bgPicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { u ->
        if (u != null) Thread {
            try {
                val dm = resources.displayMetrics
                val src = contentResolver.openInputStream(u)!!.use { android.graphics.BitmapFactory.decodeStream(it) }
                val scale = (dm.heightPixels.toFloat() / src.height).coerceAtMost(1f)
                val bmp = if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true) else src
                java.io.File(filesDir, "poster_bg.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                BgCache.map.remove("file")
                runOnUiThread { prefs.edit().putString("pz_bg", "file").apply(); NiaState.bump(); Toast.makeText(this, "Photo appliquée ✔", Toast.LENGTH_SHORT).show() }
            } catch (_: Throwable) { runOnUiThread { Toast.makeText(this, "Impossible de lire cette image", Toast.LENGTH_SHORT).show() } }
        }.start()
    }
    fun pickPosterBg() = try { bgPicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } catch (_: Throwable) {}

    fun backup() = try { exportL.launch("nia-launcher-sauvegarde.json") } catch (_: Throwable) {}
    fun restore() = try { importL.launch(arrayOf("application/json", "*/*")) } catch (_: Throwable) {}
    private fun writeBackup(u: Uri) {
        try {
            val o = org.json.JSONObject()
            prefs.all.forEach { (k, v) ->
                if (k == "crash" || k == "widgets" || k.startsWith("wh_")) return@forEach
                val e = org.json.JSONObject()
                when (v) {
                    is Boolean -> e.put("t", "b").put("v", v); is Int -> e.put("t", "i").put("v", v); is Long -> e.put("t", "l").put("v", v)
                    is Float -> e.put("t", "f").put("v", v.toDouble()); is String -> e.put("t", "s").put("v", v)
                    is Set<*> -> e.put("t", "S").put("v", org.json.JSONArray(v.map { it.toString() }))
                    else -> return@forEach
                }
                o.put(k, e)
            }
            contentResolver.openOutputStream(u)?.use { it.write(o.toString(2).toByteArray()) }
            Toast.makeText(this, "Sauvegarde enregistrée ✔", Toast.LENGTH_SHORT).show()
        } catch (_: Throwable) { Toast.makeText(this, "Échec de la sauvegarde", Toast.LENGTH_SHORT).show() }
    }
    private fun readBackup(u: Uri) {
        try {
            val o = org.json.JSONObject(contentResolver.openInputStream(u)!!.bufferedReader().use { it.readText() })
            val ed = prefs.edit()
            o.keys().forEach { k ->
                val e = o.getJSONObject(k)
                when (e.getString("t")) {
                    "b" -> ed.putBoolean(k, e.getBoolean("v")); "i" -> ed.putInt(k, e.getInt("v")); "l" -> ed.putLong(k, e.getLong("v"))
                    "f" -> ed.putFloat(k, e.getDouble("v").toFloat()); "s" -> ed.putString(k, e.getString("v"))
                    "S" -> { val a = e.getJSONArray("v"); ed.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet()) }
                }
            }
            ed.commit(); Toast.makeText(this, "Configuration restaurée ✔", Toast.LENGTH_SHORT).show(); recreate()
        } catch (_: Throwable) { Toast.makeText(this, "Fichier de sauvegarde invalide", Toast.LENGTH_SHORT).show() }
    }

    private fun saveWidgets() = prefs.edit().putString("widgets", widgetIds.joinToString(",")).apply()
    fun addWidget(p: AppWidgetProviderInfo) {
        try {
            val id = host.allocateAppWidgetId(); pendingId = id
            if (AppWidgetManager.getInstance(this).bindAppWidgetIdIfAllowed(id, p.provider)) configureOrAdd(id)
            else bindLauncher.launch(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, p.provider))
        } catch (_: Throwable) { Toast.makeText(this, "Impossible d'ajouter ce widget", Toast.LENGTH_SHORT).show() }
    }
    private fun configureOrAdd(id: Int) {
        val info = try { AppWidgetManager.getInstance(this).getAppWidgetInfo(id) } catch (_: Throwable) { null }
        if (info?.configure != null) {
            pendingId = id
            try { host.startAppWidgetConfigureActivityForResult(this, id, 0, REQ_CONFIG, null) } catch (_: Throwable) { commit(id) }
        } else commit(id)
    }
    @Deprecated("") @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQ_CONFIG) { if (resultCode == RESULT_OK) commit(pendingId) else try { host.deleteAppWidgetId(pendingId) } catch (_: Throwable) {} }
        else super.onActivityResult(requestCode, resultCode, data)
    }
    private fun commit(id: Int) { if (id !in widgetIds) widgetIds.add(id); saveWidgets() }
    fun removeWidget(id: Int) { try { host.deleteAppWidgetId(id) } catch (_: Throwable) {}; widgetIds.remove(id); prefs.edit().remove("wh_$id").apply(); saveWidgets() }
    fun moveWidgetUp(id: Int) { val i = widgetIds.indexOf(id); if (i > 0) { widgetIds.removeAt(i); widgetIds.add(i - 1, id); saveWidgets() } }
    fun askNotifPermission() { if (Build.VERSION.SDK_INT >= 33) ActivityCompat.requestPermissions(this, arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 5) }
}

@Composable
fun WidgetView(host: AppWidgetHost, id: Int, heightDp: Int) {
    val ctx = LocalContext.current
    val info = remember(id) { try { AppWidgetManager.getInstance(ctx).getAppWidgetInfo(id) } catch (_: Throwable) { null } } ?: return
    AndroidView(factory = { c -> host.createView(c, id, info).apply { setAppWidget(id, info) } },
        modifier = Modifier.fillMaxWidth().padding(end = 12.dp, bottom = 12.dp).height(heightDp.dp).clip(RoundedCornerShape(16.dp)))
}

fun defaultWidgetHeight(ctx: Context, id: Int): Int {
    val info = try { AppWidgetManager.getInstance(ctx).getAppWidgetInfo(id) } catch (_: Throwable) { null }
    val d = ctx.resources.displayMetrics.density
    return ((info?.minHeight ?: 300) / d).toInt().coerceIn(80, 500)
}

fun Drawable.toBmp(size: Int = 96): ImageBitmap? = try {
    val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(b); setBounds(0, 0, size, size); draw(c); b.asImageBitmap()
} catch (_: Throwable) { null }

fun Drawable.toRaw(size: Int = 96): Bitmap? = try {
    val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(b); setBounds(0, 0, size, size); draw(c); b
} catch (_: Throwable) { null }

fun monoIcon(d: Drawable, size: Int = 96): Bitmap? = try {
    val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); val c = Canvas(b)
    val m = if (Build.VERSION.SDK_INT >= 33 && d is android.graphics.drawable.AdaptiveIconDrawable) d.monochrome else null
    if (m != null) {
        val mm = m.mutate(); mm.setTint(android.graphics.Color.WHITE)
        val inset = (size * 0.25f).toInt(); mm.setBounds(-inset, -inset, size + inset, size + inset); mm.draw(c)
    } else {
        val p = Paint().apply { colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(0f) }) }
        d.toRaw(size)?.let { c.drawBitmap(it, 0f, 0f, p) }
    }
    b
} catch (_: Throwable) { null }

fun avgColor(b: Bitmap): Int = try { Bitmap.createScaledBitmap(b, 1, 1, true).getPixel(0, 0) or 0xFF000000.toInt() } catch (_: Throwable) { 0xFF888888.toInt() }

fun loadApps(ctx: Context, pack: String?, style: Int = 0): List<App> {
    val la = ctx.getSystemService(LauncherApps::class.java) ?: return emptyList()
    val prefs = ctx.getSharedPreferences("nia", Context.MODE_PRIVATE)
    val ip = if (pack.isNullOrEmpty()) null else IconPack.load(ctx, pack)
    val packs = HashMap<String, IconPack?>()
    return la.getActivityList(null, Process.myUserHandle()).mapNotNull {
        try {
            if (it.componentName.packageName == ctx.packageName) null
            else {
                val key = "${it.componentName.packageName}/${it.componentName.className}"
                val label = prefs.getString("rn_$key", null) ?: it.label?.toString() ?: it.componentName.packageName
                val custom = prefs.getString("ic_$key", null)?.let { c -> packs.getOrPut(c.substringBefore(":")) { IconPack.load(ctx, c.substringBefore(":")) }?.byName(c.substringAfter(":")) }
                val dr = custom ?: ip?.icon(it.componentName) ?: try { it.getIcon(0) } catch (_: Throwable) { null }
                val raw = dr?.toRaw()
                val bmp = if (style == 1 && dr != null && custom == null) monoIcon(dr) else raw
                App(label, it.componentName.packageName, it.componentName.className, bmp?.asImageBitmap(), raw?.let { r -> avgColor(r) } ?: 0xFF888888.toInt())
            }
        } catch (_: Throwable) { null }
    }.distinctBy { it.key }.sortedBy { it.label.lowercase(Locale.ROOT) }
}

fun letterOf(s: String): String { val c = s.firstOrNull()?.uppercaseChar() ?: '#'; return if (c in 'A'..'Z') c.toString() else "#" }

fun launch(ctx: Context, a: App) {
    try {
        ctx.getSystemService(LauncherApps::class.java)
            .startMainActivity(ComponentName(a.pkg, a.cls), Process.myUserHandle(), null, null)
    } catch (_: Throwable) {
        try { ctx.packageManager.getLaunchIntentForPackage(a.pkg)?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } catch (_: Throwable) {}
    }
}

fun safeStart(ctx: Context, i: Intent) { try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) { Toast.makeText(ctx, "Indisponible sur ce téléphone", Toast.LENGTH_SHORT).show() } }

fun makeWall(ctx: Context, w: Wall): Bitmap {
    val dm = ctx.resources.displayMetrics
    val wd = dm.widthPixels.coerceAtLeast(720); val ht = dm.heightPixels.coerceAtLeast(1280)
    val b = Bitmap.createBitmap(wd, ht, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = if (w.radial) RadialGradient(wd * .5f, ht * .35f, ht * .7f, w.colors.toIntArray(), null, Shader.TileMode.CLAMP)
    else LinearGradient(0f, 0f, wd.toFloat(), ht.toFloat(), w.colors.toIntArray(), null, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, wd.toFloat(), ht.toFloat(), p); return b
}

fun wordTime(d: Date): String {
    val c = Calendar.getInstance().apply { time = d }
    val n = listOf("minuit", "une", "deux", "trois", "quatre", "cinq", "six", "sept", "huit", "neuf", "dix", "onze")
    val five = listOf("", "cinq", "dix", "et quart", "vingt", "vingt-cinq", "et demie")
    var h = c.get(Calendar.HOUR_OF_DAY); val r = ((c.get(Calendar.MINUTE) + 2) / 5) * 5
    if (r > 30) h += 1
    val x = h % 24
    val hh = when (x) { 0 -> "minuit"; 12 -> "midi"; else -> { val k = if (x > 12) x - 12 else x; n[k] + if (k == 1) " heure" else " heures" } }
    val mm = when {
        r == 0 || r == 60 -> ""
        r <= 30 -> " " + five[r / 5]
        r == 45 -> " moins le quart"
        else -> " moins " + five[(60 - r) / 5]
    }
    return "Il est\n$hh$mm"
}

@Composable
fun Launcher(reloadKey: Int, act: MainActivity) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("nia", Context.MODE_PRIVATE) }
    val tick = NiaState.tick.intValue
    var apps by remember { mutableStateOf(emptyList<App>()) }
    var favs by remember { mutableStateOf(prefs.getString("favs", "")!!.split("|").filter { it.isNotEmpty() }) }
    var themeI by remember { mutableIntStateOf(prefs.getInt("theme", 0)) }
    var clockI by remember { mutableIntStateOf(prefs.getInt("clock", 0).coerceIn(0, CLOCKS.size - 1)) }
    var fontI by remember { mutableIntStateOf(prefs.getInt("font", 0).coerceIn(0, FONTS.size - 1)) }
    var showIcons by remember { mutableStateOf(prefs.getBoolean("icons", true)) }
    var dblLock by remember { mutableStateOf(prefs.getBoolean("dbllock", true)) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var menuApp by remember { mutableStateOf<App?>(null) }
    var crash by remember { mutableStateOf(prefs.getString("crash", null)) }
    var iconPack by remember { mutableStateOf(prefs.getString("iconpack", "") ?: "") }
    var iconSize by remember { mutableIntStateOf(prefs.getInt("iconsize", 32)) }
    var hidden by remember { mutableStateOf(prefs.getStringSet("hidden", emptySet())!!.toSet()) }
    var renameApp by remember { mutableStateOf<App?>(null) }
    var relabel by remember { mutableIntStateOf(0) }
    var openFolder by remember { mutableStateOf<String?>(null) }
    var folderMenu by remember { mutableStateOf<String?>(null) }
    var folderPick by remember { mutableStateOf<App?>(null) }
    var notifMenu by remember { mutableStateOf<NItem?>(null) }
    var breaker by remember { mutableStateOf<Pair<App, Long>?>(null) }
    var folderTick by remember { mutableIntStateOf(0) }
    var iconPick by remember { mutableStateOf<App?>(null) }
    var drawerOpen by remember { mutableStateOf(false) }
    var settingsPage by remember { mutableStateOf(if (prefs.getBoolean("onboarded", false)) "home" else "wizard") }
    LaunchedEffect(Unit) { if (!prefs.getBoolean("onboarded", false)) settings = true }
    val layout = remember(tick) { prefs.getInt("layout", 0) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val th = remember(themeI, tick) { themeFor(prefs) }
    val font = FONTS[fontI].second
    val gDouble = remember(tick) { prefs.getInt("g_double", if (prefs.getBoolean("dbllock", true)) 0 else 3) }
    val gSwipe = remember(tick) { prefs.getInt("g_swipe", 1) }
    val focus = remember(tick) { prefs.getBoolean("focus", false) }
    val notifOn = remember(tick) { prefs.getBoolean("notif_on", true) }
    val notifFavOnly = remember(tick) { prefs.getBoolean("notif_favonly", false) }
    val wstack = remember(tick) { prefs.getBoolean("wstack", false) }
    val breakerOn = remember(tick) { prefs.getBoolean("breaker", false) }
    val breakerMin = remember(tick) { prefs.getInt("breaker_min", 30) }
    var watched by remember { mutableStateOf(prefs.getStringSet("watch", emptySet())!!.toSet()) }

    val iconStyle = remember(tick) { prefs.getInt("iconstyle", 0) }
    val contactsOn = remember(tick) { prefs.getBoolean("contacts_on", false) }
    val layoutLocked = remember(tick) { prefs.getBoolean("layout_locked", false) }
    val alphaDouble = remember(tick) { prefs.getBoolean("g_alpha", true) }
    var locked by remember { mutableStateOf(prefs.getStringSet("locked", emptySet())!!.toSet()) }
    val appsVersion = AppCache.version.intValue
    LaunchedEffect(appsVersion, iconPack, relabel, iconStyle) {
        apps = withContext(Dispatchers.IO) { try { loadApps(ctx, iconPack, iconStyle) } catch (_: Throwable) { emptyList() } }
    }
    LaunchedEffect(reloadKey) {
        query = ""; searching = false; menuApp = null; drawerOpen = false
        try { listState.scrollToItem(0) } catch (_: Throwable) {}
    }
    fun saveHidden(s: Set<String>) { hidden = s; prefs.edit().putStringSet("hidden", HashSet(s)).apply() }
    fun saveFavs(l: List<String>) { favs = l; prefs.edit().putString("favs", l.joinToString("|")).apply() }
    fun folderApps(name: String): List<String> = prefs.getString("fd_$name", "")!!.split("|").filter { it.isNotEmpty() }
    fun saveFolder(name: String, l: List<String>) { prefs.edit().putString("fd_$name", l.joinToString("|")).apply(); folderTick++ }
    fun lockNow() {
        if (!LockService.lock()) {
            Toast.makeText(ctx, "Active « Nia Launcher – Verrouillage » dans Accessibilité", Toast.LENGTH_LONG).show()
            safeStart(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }
    fun doAction(a: Int) {
        when (a) {
            0 -> lockNow()
            1 -> { haptic.performHapticFeedback(HapticFeedbackType.LongPress); if (!LockService.notifications()) expandNotif(ctx) }
            2 -> searching = true
        }
    }
    fun open(a: App) {
        if (a.key in locked) { act.authThen { launch(ctx, a) }; return }
        if (breakerOn && a.key in watched && usageGranted(ctx)) {
            val m = todayMinutes(ctx, a.pkg)
            if (m >= breakerMin) { breaker = a to m; return }
        }
        launch(ctx, a)
    }
    val swipeAction by rememberUpdatedState(gSwipe)
    val pull = remember {
        object : NestedScrollConnection {
            var acc = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0f) { acc += available.y; if (acc > 220f) { acc = -100000f; doAction(swipeAction) } }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity { acc = 0f; return Velocity.Zero }
        }
    }

    BackHandler { if (settings) settings = false else if (drawerOpen) { drawerOpen = false; query = ""; searching = false } else { query = ""; searching = false; scope.launch { try { listState.animateScrollToItem(0) } catch (_: Throwable) {} } } }

    val light = th.text.red < 0.5f
    MaterialTheme(colorScheme = if (light) lightColorScheme(primary = th.accent) else darkColorScheme(primary = th.accent)) {
        val visible = apps.filter { it.key !in hidden }
        val byKey = apps.associateBy { it.key }
        val favEntries = favs.filter { it.startsWith("folder:") || byKey.containsKey(it) }
        val shown = if (query.isBlank()) visible else visible.filter { it.label.contains(query, true) }
        val showList = query.isNotBlank() || !focus
        val grouped = if (showList) shown.groupBy { letterOf(it.label) } else emptyMap()
        val letters = grouped.keys.toList()
        val wids = act.widgetIds.toList()
        val widgetItems = if (wids.isEmpty()) 0 else if (wstack && wids.size > 1) 1 else wids.size
        val headerCount = if (query.isBlank()) 2 + widgetItems + favEntries.size + (if (focus) 1 else 0) else 1
        val letterIndex = HashMap<String, Int>().also { m -> var i = headerCount; grouped.forEach { (l, list) -> m[l] = i; i += 1 + list.size } }
        val notifs = if (notifOn) NotifService.items.toList() else emptyList()
        val byPkg = notifs.groupBy { it.pkg }

        @Composable
        fun Entry(a: App, big: Boolean) {
            val ns = if (!notifFavOnly || big) byPkg[a.pkg] ?: emptyList() else emptyList()
            Column {
                AppRow(a, big, showIcons, iconSize, th, font, { open(a) }, { menuApp = a }, badge = ns.size, style = iconStyle)
                ns.take(2).forEach { n ->
                    Row(Modifier.fillMaxWidth().padding(start = if (showIcons) (iconSize + 24).dp else 8.dp, end = 12.dp, bottom = 6.dp)
                        .clip(RoundedCornerShape(10.dp)).background(th.text.copy(alpha = .08f))
                        .combinedClickable(onClick = { sendPI(ctx, n.intent); NotifService.dismiss(n.key) }, onLongClick = { notifMenu = n })
                        .padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Column(Modifier.weight(1f)) {
                            if (n.title.isNotBlank()) Text(n.title, color = th.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            if (n.text.isNotBlank()) Text(n.text, color = th.text.copy(alpha = .75f), fontSize = 13.sp, maxLines = 2)
                        }
                        Text(SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(n.time)), color = th.text.copy(alpha = .5f), fontSize = 11.sp)
                    }
                }
                if (ns.size > 2) Text("+${ns.size - 2} autres", color = th.accent, fontSize = 12.sp, modifier = Modifier.padding(start = if (showIcons) (iconSize + 24).dp else 8.dp, bottom = 6.dp))
            }
        }

        val showPoster = layout == 1 && !drawerOpen && !searching && query.isBlank()
        Box(Modifier.fillMaxSize().background(if (showPoster) Color.Transparent else th.overlay)) {
            if (showPoster) PosterScreen(false, apps, favEntries.mapNotNull { byKey[it] }, onOpen = { open(it) },
                onUp = { drawerOpen = true }, onSearch = { drawerOpen = true; searching = true }, onDouble = { doAction(gDouble) },
                onLong = { settings = true }, onDown = { doAction(1) })
            else {
            Row(Modifier.fillMaxSize().systemBarsPadding()) {
                LazyColumn(Modifier.weight(1f).fillMaxHeight().nestedScroll(pull), state = listState, contentPadding = PaddingValues(start = 24.dp, bottom = 120.dp)) {
                    item(key = "clock") {
                        Column(Modifier.fillMaxWidth()
                            .pointerInput(gDouble) { detectTapGestures(onDoubleTap = { doAction(gDouble) }, onLongPress = { settings = true }) }) {
                            ClockView(clockI, th, font)
                            Glance(th, tick, apps) { open(it) }
                        }
                    }
                    if (query.isBlank()) {
                        if (wstack && wids.size > 1) item(key = "wstack") { WidgetStack(act, wids.take(4), prefs, th) }
                        else items(wids, key = { "w$it" }) { id -> WidgetView(act.host, id, prefs.getInt("wh_$id", defaultWidgetHeight(ctx, id))) }
                        item(key = "favtitle") { Text(if (favEntries.isEmpty()) "Appui long sur une app → ★ Favori" else "FAVORIS", color = th.text.copy(alpha = .6f), fontSize = 12.sp, letterSpacing = 2.sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)) }
                        items(favEntries, key = { "f$it" }) { k ->
                            if (k.startsWith("folder:")) {
                                val name = k.removePrefix("folder:")
                                val inside = remember(folderTick, apps) { folderApps(name).mapNotNull { byKey[it] } }
                                FolderRow(name, inside, th, font, iconSize, { openFolder = name }, { folderMenu = name },
                                    badge = inside.sumOf { (byPkg[it.pkg] ?: emptyList()).size })
                            } else byKey[k]?.let { Entry(it, true) }
                        }
                        if (focus) item(key = "focus") { Text("🧘 Mode concentration — utilise la recherche pour les autres apps", color = th.text.copy(alpha = .55f), fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp)) }
                    }
                    grouped.forEach { (l, list) ->
                        item(key = "h$l") { Text(l, color = th.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp)) }
                        items(list, key = { "a" + it.key }) { a -> Box(Modifier.animateItem()) { Entry(a, false) } }
                    }
                    if (query.isNotBlank()) item(key = "search_extra") { SearchExtras(query, contactsOn, th) }
                }
                if (letters.isNotEmpty()) AlphabetBar(letters, th, onDouble = { if (alphaDouble) lockNow() }) { l ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    letterIndex[l]?.let { idx -> scope.launch { try { listState.scrollToItem(idx) } catch (_: Throwable) {} } }
                }
            }

            Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (searching) {
                    TextField(query, { query = it }, singleLine = true, placeholder = { Text("Rechercher une app…") },
                        shape = RoundedCornerShape(28.dp), modifier = Modifier.weight(1f),
                        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                        keyboardActions = KeyboardActions(onGo = { shown.firstOrNull()?.let { open(it) } ?: webSearch(ctx, query) }),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go))
                } else {
                    Surface(onClick = { searching = true }, shape = RoundedCornerShape(28.dp), color = th.text.copy(alpha = .15f)) {
                        Text("🔍  Rechercher", color = th.text, modifier = Modifier.padding(horizontal = 28.dp, vertical = 14.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Surface(onClick = { settings = true }, shape = CircleShape, color = th.text.copy(alpha = .15f)) {
                        Text("⚙", color = th.text, fontSize = 20.sp, modifier = Modifier.padding(12.dp))
                    }
                }
            }

            }

            menuApp?.let { a ->
                val isFav = a.key in favs
                val shortcuts = remember(a.key) { shortcutsOf(ctx, a.pkg) }
                val isWatched = a.key in watched
                val isLocked = a.key in locked
                fun close() { menuApp = null }
                ModalBottomSheet(onDismissRequest = { close() }, containerColor = Color(0xFF1B1B1F)) {
                    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 30.dp).verticalScroll(rememberScrollState())) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
                            a.icon?.let { Image(it, null, Modifier.size(44.dp)) }
                            Text(a.label, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp), maxLines = 1)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            if (!layoutLocked) SheetAction(if (isFav) "★" else "☆", if (isFav) "Retirer favori" else "Favori") { saveFavs(if (isFav) favs - a.key else favs + a.key); close() }
                            if (!layoutLocked) SheetAction("📁", "Dossier") { folderPick = a; close() }
                            SheetAction("✏", "Renommer") { renameApp = a; close() }
                            SheetAction("🎨", "Icône") { iconPick = a; close() }
                            SheetAction("ⓘ", "Infos") { safeStart(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}"))); close() }
                        }
                        if (shortcuts.isNotEmpty()) {
                            Text("RACCOURCIS", color = Color(0xFF9E9E9E), fontSize = 12.sp, letterSpacing = 2.sp, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                            shortcuts.forEach { sc -> SheetItem("➜", (sc.shortLabel ?: sc.longLabel ?: "Raccourci").toString()) { startShortcut(ctx, sc); close() } }
                        }
                        Text("PLUS", color = Color(0xFF9E9E9E), fontSize = 12.sp, letterSpacing = 2.sp, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                        if (isFav && !layoutLocked && favs.indexOf(a.key) > 0) SheetItem("↑", "Monter dans les favoris") { val l = favs.toMutableList(); val i = l.indexOf(a.key); Collections.swap(l, i, i - 1); saveFavs(l); close() }
                        if (isFav && !layoutLocked && favs.indexOf(a.key) < favs.size - 1) SheetItem("↓", "Descendre dans les favoris") { val l = favs.toMutableList(); val i = l.indexOf(a.key); Collections.swap(l, i, i + 1); saveFavs(l); close() }
                        SheetItem(if (isLocked) "🔓" else "🔒", if (isLocked) "Retirer la protection" else "Protéger par code / empreinte") {
                            locked = if (isLocked) locked - a.key else locked + a.key; prefs.edit().putStringSet("locked", HashSet(locked)).apply(); close() }
                        SheetItem("⏳", if (isWatched) "Ne plus limiter le temps" else "Limiter le temps (rappel)") {
                            watched = if (isWatched) watched - a.key else watched + a.key
                            prefs.edit().putStringSet("watch", HashSet(watched)).apply()
                            if (!isWatched) { prefs.edit().putBoolean("breaker", true).apply(); NiaState.bump()
                                if (!usageGranted(ctx)) { Toast.makeText(ctx, "Autorise « Accès aux données d'utilisation » pour Nia", Toast.LENGTH_LONG).show(); safeStart(ctx, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } }
                            close() }
                        SheetItem("🙈", "Cacher de la liste") { saveHidden(hidden + a.key); close() }
                        SheetItem("🗑", "Désinstaller") { safeStart(ctx, Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}"))); close() }
                    }
                }
            }

            folderPick?.let { a ->
                var newName by remember { mutableStateOf("") }
                val existing = favs.filter { it.startsWith("folder:") }.map { it.removePrefix("folder:") }
                fun addTo(name: String) {
                    val n = name.trim().replace("|", "")
                    if (n.isEmpty()) return
                    saveFolder(n, (folderApps(n) + a.key).distinct())
                    if ("folder:$n" !in favs) saveFavs(favs + "folder:$n")
                    folderPick = null
                }
                AlertDialog(onDismissRequest = { folderPick = null }, title = { Text("Dossier pour ${a.label}") },
                    text = {
                        Column {
                            existing.forEach { n -> TextButton({ addTo(n) }) { Text("📁 $n") } }
                            TextField(newName, { newName = it }, singleLine = true, placeholder = { Text("Nouveau dossier (ex. Réseaux)") })
                        }
                    },
                    confirmButton = { TextButton({ addTo(newName) }) { Text("Créer") } },
                    dismissButton = { TextButton({ folderPick = null }) { Text("Annuler") } })
            }

            openFolder?.let { name ->
                val inside = remember(folderTick, apps, name) { folderApps(name).mapNotNull { byKey[it] } }
                AlertDialog(onDismissRequest = { openFolder = null }, title = { Text(name) }, confirmButton = {},
                    text = {
                        Column {
                            FlowRow {
                                inside.forEach { a ->
                                    Column(Modifier.width(76.dp).padding(bottom = 12.dp).combinedClickable(
                                        onClick = { openFolder = null; open(a) },
                                        onLongClick = { saveFolder(name, folderApps(name) - a.key) }),
                                        horizontalAlignment = Alignment.CenterHorizontally) {
                                        a.icon?.let { Image(it, null, Modifier.size(48.dp)) }
                                        Text(a.label, fontSize = 12.sp, maxLines = 1)
                                    }
                                }
                            }
                            Text("Appui long sur une app = la retirer du dossier", fontSize = 11.sp, color = Color.Gray)
                        }
                    })
            }

            folderMenu?.let { name ->
                AlertDialog(onDismissRequest = { folderMenu = null }, title = { Text("📁 $name") }, confirmButton = {},
                    text = {
                        Column {
                            val k = "folder:$name"
                            if (favs.indexOf(k) > 0) TextButton({ val l = favs.toMutableList(); val i = l.indexOf(k); Collections.swap(l, i, i - 1); saveFavs(l); folderMenu = null }) { Text("↑ Monter") }
                            if (favs.indexOf(k) < favs.size - 1) TextButton({ val l = favs.toMutableList(); val i = l.indexOf(k); Collections.swap(l, i, i + 1); saveFavs(l); folderMenu = null }) { Text("↓ Descendre") }
                            TextButton({ saveFavs(favs - k); prefs.edit().remove("fd_$name").apply(); folderMenu = null }) { Text("🗑 Supprimer le dossier (les apps restent)") }
                        }
                    })
            }

            notifMenu?.let { n ->
                var reply by remember(n.key) { mutableStateOf("") }
                AlertDialog(onDismissRequest = { notifMenu = null }, title = { Text(n.title.ifBlank { "Notification" }) },
                    text = {
                        Column {
                            Text(n.text, modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()))
                            if (n.reply != null) TextField(reply, { reply = it }, placeholder = { Text("Répondre…") }, modifier = Modifier.padding(top = 10.dp))
                        }
                    },
                    confirmButton = {
                        Row {
                            if (n.reply != null) TextButton({
                                if (reply.isNotBlank()) { val ok = replyTo(ctx, n, reply); Toast.makeText(ctx, if (ok) "Envoyé ✔" else "Échec", Toast.LENGTH_SHORT).show() }
                                notifMenu = null }) { Text("Envoyer") }
                            TextButton({ sendPI(ctx, n.intent); NotifService.dismiss(n.key); notifMenu = null }) { Text("Ouvrir") }
                        }
                    },
                    dismissButton = { TextButton({ NotifService.dismiss(n.key); notifMenu = null }) { Text("Effacer") } })
            }

            iconPick?.let { a -> IconPicker(a, onDone = { iconPick = null; relabel++ }) }

            breaker?.let { (a, m) ->
                AlertDialog(onDismissRequest = { breaker = null }, title = { Text("⏳ Petite pause ?") },
                    text = { Text("Tu as déjà passé $m min sur ${a.label} aujourd'hui (limite : $breakerMin min).") },
                    confirmButton = { TextButton({ breaker = null; launch(ctx, a) }) { Text("Ouvrir quand même") } },
                    dismissButton = { TextButton({ breaker = null }) { Text("Pas maintenant") } })
            }

            renameApp?.let { a ->
                var txt by remember(a.key) { mutableStateOf(a.label) }
                AlertDialog(onDismissRequest = { renameApp = null }, title = { Text("Renommer") },
                    text = { TextField(txt, { txt = it }, singleLine = true) },
                    confirmButton = { TextButton({
                        prefs.edit().apply { if (txt.isBlank()) remove("rn_${a.key}") else putString("rn_${a.key}", txt.trim()) }.apply()
                        renameApp = null; relabel++ }) { Text("OK") } },
                    dismissButton = { TextButton({ prefs.edit().remove("rn_${a.key}").apply(); renameApp = null; relabel++ }) { Text("Nom d'origine") } })
            }

            crash?.let { c ->
                AlertDialog(onDismissRequest = { crash = null; prefs.edit().remove("crash").apply() }, title = { Text("Erreur précédente") },
                    text = { Text(c.take(1500), fontSize = 10.sp, modifier = Modifier.verticalScroll(rememberScrollState())) },
                    confirmButton = { TextButton({ crash = null; prefs.edit().remove("crash").apply() }) { Text("OK") } })
            }

            if (settings) SettingsScreen(
                th, themeI, clockI, fontI, showIcons, dblLock,
                onTheme = { themeI = it; prefs.edit().putInt("theme", it).apply(); NiaState.bump() },
                onClock = { clockI = it; prefs.edit().putInt("clock", it).apply() },
                onFont = { fontI = it; prefs.edit().putInt("font", it).apply() },
                onIcons = { showIcons = it; prefs.edit().putBoolean("icons", it).apply() },
                onDbl = { dblLock = it; prefs.edit().putBoolean("dbllock", it).putInt("g_double", if (it) 0 else 3).apply(); NiaState.bump() },
                onLockNow = { lockNow() },
                onClose = { settings = false; settingsPage = "home"; prefs.edit().putBoolean("onboarded", true).apply() },
                act = act, apps = apps,
                iconPack = iconPack, onIconPack = { iconPack = it; prefs.edit().putString("iconpack", it).apply() },
                iconSize = iconSize, onIconSize = { iconSize = it; prefs.edit().putInt("iconsize", it).apply() },
                hidden = hidden, onUnhide = { saveHidden(hidden - it) }, startPage = settingsPage)
        }
    }
}

@Composable
fun FolderRow(name: String, inside: List<App>, th: NiaTheme, font: FontFamily, sz: Int, onClick: () -> Unit, onLong: () -> Unit, badge: Int) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = onClick, onLongClick = onLong)
        .padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size((sz + 8).dp).clip(RoundedCornerShape(10.dp)).background(th.text.copy(alpha = .15f)).padding(3.dp)) {
            FlowRow(maxItemsInEachRow = 2) {
                inside.take(4).forEach { a -> a.icon?.let { Image(it, null, Modifier.size(((sz + 2) / 2).dp).padding(1.dp)) } }
            }
        }
        Spacer(Modifier.width(16.dp))
        Text(name, color = th.text, fontSize = 20.sp, fontFamily = font, maxLines = 1)
        if (badge > 0) Box(Modifier.padding(start = 8.dp).size(8.dp).clip(CircleShape).background(th.accent))
    }
}

@Composable
fun WidgetStack(act: MainActivity, ids: List<Int>, prefs: android.content.SharedPreferences, th: NiaTheme) {
    val ctx = LocalContext.current
    val pager = rememberPagerState { ids.size }
    val h = ids.maxOf { prefs.getInt("wh_$it", defaultWidgetHeight(ctx, it)) }
    Column {
        HorizontalPager(pager, Modifier.fillMaxWidth().height((h + 12).dp)) { page -> WidgetView(act.host, ids[page], h) }
        Row(Modifier.fillMaxWidth().padding(end = 12.dp, bottom = 8.dp), horizontalArrangement = Arrangement.Center) {
            repeat(ids.size) { i -> Box(Modifier.padding(3.dp).size(if (i == pager.currentPage) 8.dp else 6.dp).clip(CircleShape).background(if (i == pager.currentPage) th.accent else th.text.copy(alpha = .4f))) }
        }
    }
}

fun expandNotif(ctx: Context) {
    try { val sb = ctx.getSystemService("statusbar"); Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(sb) } catch (_: Throwable) {}
}

@Composable
fun ClockView(style: Int, th: NiaTheme, font: FontFamily) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(1000) } }
    fun f(p: String) = SimpleDateFormat(p, Locale.FRANCE).format(now)
    val date = f("EEEE d MMMM").replaceFirstChar { it.uppercase() }
    val sub = th.text.copy(alpha = .8f)
    Column(Modifier.padding(top = 48.dp, bottom = 24.dp)) {
        when (style) {
            0 -> { Text(f("HH:mm"), color = th.text, fontSize = 64.sp, fontWeight = FontWeight.Light, fontFamily = font); Text(date, color = sub, fontSize = 16.sp, fontFamily = font) }
            1 -> { Text(f("HH:mm"), color = th.text, fontSize = 96.sp, fontWeight = FontWeight.Black, fontFamily = font, lineHeight = 96.sp); Text(date.uppercase(), color = th.accent, fontSize = 14.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Bold) }
            2 -> {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(f("HH:mm"), color = th.text, fontSize = 64.sp, fontFamily = font)
                    Text(f(":ss"), color = th.accent, fontSize = 28.sp, fontFamily = font, modifier = Modifier.padding(bottom = 10.dp))
                }
                Text(date, color = sub, fontSize = 16.sp)
            }
            3 -> { AnalogClock(now, th); Spacer(Modifier.height(12.dp)); Text(date, color = sub, fontSize = 16.sp, fontFamily = font) }
            4 -> { Text(wordTime(now), color = th.text, fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.Light, fontFamily = font); Text(date, color = th.accent, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp)) }
            5 -> {
                Text(f("HH"), color = th.text, fontSize = 88.sp, fontWeight = FontWeight.Bold, lineHeight = 84.sp, fontFamily = font)
                Text(f("mm"), color = th.accent, fontSize = 88.sp, fontWeight = FontWeight.Bold, lineHeight = 84.sp, fontFamily = font)
                Text(date, color = sub, fontSize = 15.sp)
            }
            6 -> {
                Text(f("HH:mm"), fontSize = 72.sp, fontFamily = FontFamily.Monospace, color = th.accent, style = TextStyle(shadow = Shadow(th.accent, Offset.Zero, 40f)))
                Text(date, color = th.accent.copy(alpha = .8f), fontSize = 15.sp, fontFamily = FontFamily.Monospace, style = TextStyle(shadow = Shadow(th.accent, Offset.Zero, 16f)))
            }
            else -> Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun AnalogClock(now: Date, th: NiaTheme) {
    val c = Calendar.getInstance().apply { time = now }
    val h = c.get(Calendar.HOUR) + c.get(Calendar.MINUTE) / 60f
    val m = c.get(Calendar.MINUTE) + c.get(Calendar.SECOND) / 60f
    val s = c.get(Calendar.SECOND).toFloat()
    androidx.compose.foundation.Canvas(Modifier.size(170.dp)) {
        val r = size.minDimension / 2; val ctr = center
        drawCircle(th.text.copy(alpha = .12f), r)
        for (i in 0 until 12) {
            val a = Math.toRadians(i * 30.0 - 90)
            drawLine(th.text.copy(alpha = .6f), Offset(ctr.x + r * .85f * cos(a).toFloat(), ctr.y + r * .85f * sin(a).toFloat()),
                Offset(ctr.x + r * .95f * cos(a).toFloat(), ctr.y + r * .95f * sin(a).toFloat()), 4f, StrokeCap.Round)
        }
        fun hand(v: Float, per: Float, len: Float, w: Float, col: Color) {
            val a = Math.toRadians(v / per * 360.0 - 90)
            drawLine(col, ctr, Offset(ctr.x + r * len * cos(a).toFloat(), ctr.y + r * len * sin(a).toFloat()), w, StrokeCap.Round)
        }
        hand(h, 12f, .5f, 12f, th.text); hand(m, 60f, .75f, 8f, th.text); hand(s, 60f, .85f, 3f, th.accent)
        drawCircle(th.accent, 8f)
    }
}

@Composable
fun AppRow(a: App, big: Boolean, icons: Boolean, sz: Int, th: NiaTheme, font: FontFamily, onClick: () -> Unit, onLong: () -> Unit, badge: Int = 0, style: Int = 0) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = onClick, onLongClick = onLong)
        .padding(vertical = if (big) 10.dp else 7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icons) {
            val ic = a.icon
            val s = if (big) (sz + 8).dp else sz.dp
            if (style == 2) Box(Modifier.size(s), contentAlignment = Alignment.Center) { Box(Modifier.size(s * 0.45f).clip(CircleShape).background(Color(a.color))) }
            else if (style == 3) Box(Modifier.size(s).clip(CircleShape).background(th.accent.copy(alpha = .22f)), contentAlignment = Alignment.Center) {
                Text(a.label.take(1).uppercase(), color = th.text, fontWeight = FontWeight.Bold, fontSize = (s.value * 0.45f).sp) }
            else if (ic != null) Image(ic, null, Modifier.size(s))
            else Box(Modifier.size(sz.dp).clip(CircleShape).background(th.accent.copy(alpha = .4f)))
            Spacer(Modifier.width(16.dp))
        }
        Text(a.label, color = th.text, fontSize = if (big) 20.sp else 16.sp, maxLines = 1, fontFamily = font)
        if (badge > 0) Box(Modifier.padding(start = 8.dp).size(8.dp).clip(CircleShape).background(th.accent))
    }
}

@Composable
fun AlphabetBar(letters: List<String>, th: NiaTheme, onDouble: () -> Unit = {}, onLetter: (String) -> Unit) {
    var h by remember { mutableIntStateOf(1) }
    var active by remember { mutableStateOf<String?>(null) }
    var touchY by remember { mutableFloatStateOf(-1f) }
    val density = LocalDensity.current
    val spread = with(density) { 60.dp.toPx() }
    fun pick(y: Float) {
        touchY = y
        if (letters.isEmpty() || h <= 0) return
        val i = ((y / h) * letters.size).toInt().coerceIn(0, letters.size - 1)
        if (letters[i] != active) { active = letters[i]; onLetter(letters[i]) }
    }
    fun release() { active = null; touchY = -1f }
    Box(Modifier.width(44.dp).fillMaxHeight().padding(vertical = 120.dp)) {
        Column(Modifier.fillMaxSize().onSizeChanged { h = it.height }
            .pointerInput(letters) { detectVerticalDragGestures(onDragStart = { pick(it.y) }, onDragEnd = { release() }, onDragCancel = { release() }) { c, _ -> pick(c.position.y) } }
            .pointerInput(letters) { detectTapGestures(onDoubleTap = { onDouble() }, onPress = { pick(it.y); tryAwaitRelease(); release() }) },
            verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
            letters.forEachIndexed { i, l ->
                val cy = (i + 0.5f) * h / letters.size
                val f = if (touchY < 0f) 0f else kotlin.math.exp(-((cy - touchY) / spread).let { it * it })
                Text(l, fontSize = 11.sp, fontWeight = if (l == active) FontWeight.Bold else FontWeight.Normal,
                    color = if (l == active) th.accent else th.text.copy(alpha = .65f + .35f * f),
                    modifier = Modifier.graphicsLayer {
                        scaleX = 1f + 1.4f * f; scaleY = 1f + 1.4f * f
                        translationX = -with(density) { 34.dp.toPx() } * f
                    })
            }
        }
    }
}

@Composable
fun Section(t: String, th: NiaTheme) = Text(t, color = th.accent, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 2.sp, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))

@Composable
fun Chip(label: String, sel: Boolean, th: NiaTheme, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(20.dp), color = if (sel) th.accent else Color(0x33FFFFFF), modifier = Modifier.padding(end = 8.dp, bottom = 8.dp)) {
        Text(label, color = if (sel) Color.Black else Color.White, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), fontSize = 14.sp)
    }
}

@Composable
fun ActionRow(label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = Color(0x22FFFFFF), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Text(label, color = Color.White, modifier = Modifier.padding(16.dp))
    }
}

@Composable
fun SettingsScreen(th: NiaTheme, themeI: Int, clockI: Int, fontI: Int, icons: Boolean, dbl: Boolean,
                   onTheme: (Int) -> Unit, onClock: (Int) -> Unit, onFont: (Int) -> Unit, onIcons: (Boolean) -> Unit, onDbl: (Boolean) -> Unit,
                   onLockNow: () -> Unit, onClose: () -> Unit,
                   act: MainActivity, apps: List<App>,
                   iconPack: String, onIconPack: (String) -> Unit, iconSize: Int, onIconSize: (Int) -> Unit,
                   hidden: Set<String>, onUnhide: (String) -> Unit, startPage: String = "home") {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("nia", Context.MODE_PRIVATE) }
    var picker by remember { mutableStateOf(false) }
    var whTick by remember { mutableIntStateOf(0) }
    val packs = remember { IconPack.list(ctx) }
    var lockOn by remember { mutableStateOf(prefs.getBoolean("lockscreen", false)) }
    var lockClock by remember { mutableIntStateOf(prefs.getInt("lockclock", 1)) }
    var lockBat by remember { mutableStateOf(prefs.getBoolean("lockbat", true)) }
    var lockAlarm by remember { mutableStateOf(prefs.getBoolean("lockalarm", true)) }
    var lockMsg by remember { mutableStateOf(prefs.getString("lockmsg", "") ?: "") }
    fun setLock(on: Boolean) {
        if (on && !canOverlay(ctx)) {
            Toast.makeText(ctx, "Autorise « Afficher par-dessus les autres apps » pour Nia, puis réactive", Toast.LENGTH_LONG).show()
            safeStart(ctx, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))); return
        }
        lockOn = on; prefs.edit().putBoolean("lockscreen", on).apply()
        if (on) { act.askNotifPermission(); NiaLock.start(ctx); Toast.makeText(ctx, "Écran de verrouillage Nia activé ✔", Toast.LENGTH_SHORT).show() } else NiaLock.stop(ctx)
    }
    val scope = rememberCoroutineScope()
    var wallTarget by remember { mutableIntStateOf(3) } // 1 accueil, 2 verrouillage, 3 les deux
    var busy by remember { mutableStateOf(false) }
    fun setWall(w: Wall) {
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try { WallpaperManager.getInstance(ctx).setBitmap(makeWall(ctx, w), null, true, wallTarget); true } catch (_: Throwable) { false }
            }
            busy = false
            Toast.makeText(ctx, if (ok) "Fond d'écran appliqué ✔" else "Échec du fond d'écran", Toast.LENGTH_SHORT).show()
        }
    }

    var page by remember { mutableStateOf(startPage) }
    BackHandler { if (page != "home") page = "home" else onClose() }
    val pageTitle = SETTINGS_PAGES.firstOrNull { it.id == page }?.title ?: "Réglages"

    Box(Modifier.fillMaxSize().background(Color(0xF7101014)).systemBarsPadding()) {
        key(page) { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (page != "home") TextButton({ page = "home" }) { Text("←", fontSize = 22.sp) }
                Text(if (page == "home") "Réglages" else pageTitle, color = Color.White, fontSize = if (page == "home") 30.sp else 22.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
                TextButton(onClose) { Text("Fermer ✕") }
            }

            if (picker) {
                val providers = remember {
                    try { AppWidgetManager.getInstance(ctx).installedProviders.sortedBy { it.loadLabel(ctx.packageManager).lowercase() } } catch (_: Throwable) { emptyList() }
                }
                AlertDialog(onDismissRequest = { picker = false }, title = { Text("Choisir un widget") }, confirmButton = {},
                    dismissButton = { TextButton({ picker = false }) { Text("Annuler") } },
                    text = {
                        LazyColumn(Modifier.heightIn(max = 480.dp)) {
                            items(providers) { p ->
                                val appName = remember(p) { try { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(p.provider.packageName, 0)).toString() } catch (_: Throwable) { p.provider.packageName } }
                                val ic = remember(p) { try { p.loadIcon(ctx, 0)?.toBmp(72) } catch (_: Throwable) { null } }
                                Row(Modifier.fillMaxWidth().clickable { picker = false; act.addWidget(p) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (ic != null) Image(ic, null, Modifier.size(36.dp)) else Spacer(Modifier.size(36.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(p.loadLabel(ctx.packageManager), fontSize = 15.sp, maxLines = 1)
                                        Text(appName, fontSize = 12.sp, color = Color.Gray, maxLines = 1)
                                    }
                                }
                            }
                        }
                    })
            }

            when (page) {
                "home" -> SettingsHome(th, onOpen = { page = it })
                "wizard" -> SetupWizard(th, act, onTheme, onClock, onFont, onGo = { page = it }, onFinish = { niaPrefs(ctx).edit().putBoolean("onboarded", true).apply(); onClose() })
                "poster" -> PosterEditor(th, act) { onClose() }
                "look" -> {
                    NiaExtraSettings(th, act, onTheme, onClock, onFont, part = "look")
            Section("HORLOGE", th)
            FlowRow { CLOCKS.forEachIndexed { i, n -> Chip(n, i == clockI, th) { onClock(i) } } }
            Section("POLICE", th)
            FlowRow { FONTS.forEachIndexed { i, n -> Chip(n.first, i == fontI, th) { onFont(i) } } }

            Section("THÈME", th)
            FlowRow {
                THEMES.forEachIndexed { i, t ->
                    Surface(onClick = { onTheme(i) }, shape = RoundedCornerShape(16.dp), color = t.overlay.copy(alpha = 1f),
                        border = BorderStroke(if (i == themeI) 3.dp else 1.dp, if (i == themeI) t.accent else Color(0x55FFFFFF)),
                        modifier = Modifier.padding(end = 8.dp, bottom = 8.dp)) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(14.dp).clip(CircleShape).background(t.accent)); Spacer(Modifier.width(8.dp)); Text(t.name, color = t.text, fontSize = 14.sp)
                        }
                    }
                }
            }
            Section("FOND D'ÉCRAN", th)
            Text("Appliquer sur :", color = Color(0xFFBBBBBB), fontSize = 13.sp)
            FlowRow {
                Chip("Accueil", wallTarget == 1, th) { wallTarget = 1 }
                Chip("Verrouillage", wallTarget == 2, th) { wallTarget = 2 }
                Chip("Les deux", wallTarget == 3, th) { wallTarget = 3 }
            }
            FlowRow {
                WALLS.forEach { w ->
                    Column(Modifier.padding(end = 10.dp, bottom = 10.dp).clickable(enabled = !busy) { setWall(w) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        val cols = w.colors.map { Color(it) }
                        Box(Modifier.size(70.dp, 120.dp).clip(RoundedCornerShape(12.dp)).background(if (w.radial) Brush.radialGradient(cols) else Brush.linearGradient(cols)))
                        Text(w.name, color = Color.White, fontSize = 11.sp, modifier = Modifier.width(70.dp), maxLines = 1)
                    }
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            ActionRow("🖼 Choisir une photo de la galerie") { safeStart(ctx, Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Fond d'écran")) }
            ActionRow("✨ Fonds d'écran animés (live)") { safeStart(ctx, Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) }
                }
                "home_screen" -> {
                    HomeModeSwitch(th)
            Section("WIDGETS", th)
            ActionRow("➕ Ajouter un widget (météo, agenda, musique, horloge…)") { picker = true }
            key(whTick) {
                act.widgetIds.toList().forEach { id ->
                    val info = remember(id) { try { AppWidgetManager.getInstance(ctx).getAppWidgetInfo(id) } catch (_: Throwable) { null } }
                    val h = prefs.getInt("wh_$id", defaultWidgetHeight(ctx, id))
                    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x22FFFFFF)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(info?.loadLabel(ctx.packageManager) ?: "Widget", color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1)
                        TextButton({ act.moveWidgetUp(id) }) { Text("↑") }
                        TextButton({ prefs.edit().putInt("wh_$id", (h - 40).coerceAtLeast(60)).apply(); whTick++ }) { Text("−") }
                        TextButton({ prefs.edit().putInt("wh_$id", (h + 40).coerceAtMost(700)).apply(); whTick++ }) { Text("+") }
                        TextButton({ act.removeWidget(id) }) { Text("🗑") }
                    }
                }
            }
            Section("ICÔNES", th)
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Afficher les icônes", color = Color.White, modifier = Modifier.weight(1f)); Switch(icons, onIcons) }
            Text("Taille", color = Color(0xFFBBBBBB), fontSize = 13.sp)
            FlowRow { listOf("Petites" to 26, "Moyennes" to 32, "Grandes" to 40, "Très grandes" to 48).forEach { (n, v) -> Chip(n, iconSize == v, th) { onIconSize(v) } } }
            Text("Pack d'icônes", color = Color(0xFFBBBBBB), fontSize = 13.sp)
            FlowRow {
                Chip("Icônes d'origine", iconPack.isEmpty(), th) { onIconPack("") }
                packs.forEach { (pkg, label) -> Chip(label, iconPack == pkg, th) { onIconPack(pkg) } }
            }
            if (packs.isEmpty()) Text("Aucun pack installé. Installe-en un depuis le Play Store (ex. « Arcticons », « Lawnicons », « Delta », « Whicons »), il apparaîtra ici.", color = Color(0xFF999999), fontSize = 12.sp)
            if (hidden.isNotEmpty()) {
                Text("Apps cachées (touche pour réafficher)", color = Color(0xFFBBBBBB), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                FlowRow { hidden.forEach { k -> Chip("👁 " + (apps.find { it.key == k }?.label ?: k.substringBefore("/")), false, th) { onUnhide(k) } } }
            }
            Text("Astuce : appui long sur une app → Renommer / Cacher.", color = Color(0xFF999999), fontSize = 12.sp)
                    NiaExtraSettings(th, act, onTheme, onClock, onFont, part = "home")
                }
                "lock" -> {
                    LockSetup(th, act)
            Section("ÉCRAN DE VERROUILLAGE NIA", th)
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Activer mon écran de verrouillage", color = Color.White, modifier = Modifier.weight(1f)); Switch(lockOn, { setLock(it) }) }
            Text("Horloge de l'écran verrouillé", color = Color(0xFFBBBBBB), fontSize = 13.sp)
            FlowRow { CLOCKS.forEachIndexed { i, n -> Chip(n, i == lockClock, th) { lockClock = i; prefs.edit().putInt("lockclock", i).apply() } } }
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Afficher la batterie", color = Color.White, modifier = Modifier.weight(1f)); Switch(lockBat, { lockBat = it; prefs.edit().putBoolean("lockbat", it).apply() }) }
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Afficher le prochain réveil", color = Color.White, modifier = Modifier.weight(1f)); Switch(lockAlarm, { lockAlarm = it; prefs.edit().putBoolean("lockalarm", it).apply() }) }
            TextField(lockMsg, { lockMsg = it; prefs.edit().putString("lockmsg", it).apply() }, singleLine = true,
                placeholder = { Text("Message personnel (ex. « Si trouvé : 2x xxx xxx »)") }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            ActionRow("👁 Aperçu de l'écran de verrouillage") { NiaLock.show(ctx) }
            Text("Le thème, la police et le fond « Verrouillage » choisis plus haut s'appliquent aussi. Ton code / empreinte reste demandé après le glissement.",
                color = Color(0xFF999999), fontSize = 12.sp)
            Section("VERROUILLAGE & SÉCURITÉ", th)
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Double-tap sur l'horloge = verrouiller", color = Color.White, modifier = Modifier.weight(1f)); Switch(dbl, onDbl) }
            ActionRow("1️⃣ Activer le service (Accessibilité → Nia Launcher – Verrouillage)") { safeStart(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            ActionRow("🔒 Tester : verrouiller maintenant") { onLockNow() }
            ActionRow("🔐 Code / empreinte / visage") { safeStart(ctx, Intent(Settings.ACTION_SECURITY_SETTINGS)) }
            ActionRow("🕒 Horloge & affichage de l'écran verrouillé (ColorOS)") {
                val i = Intent().setClassName("com.oplus.lockscreen", "com.oplus.lockscreen.settings.LockScreenSettingsActivity")
                try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) { safeStart(ctx, Intent(Settings.ACTION_DISPLAY_SETTINGS)) }
            }
                }
                "infos" -> NiaExtraSettings(th, act, onTheme, onClock, onFont, part = "infos")
                "gestures" -> NiaExtraSettings(th, act, onTheme, onClock, onFont, part = "gestures")
                "wellbeing" -> NiaExtraSettings(th, act, onTheme, onClock, onFont, part = "wellbeing")
                "search" -> NiaExtraSettings(th, act, onTheme, onClock, onFont, part = "search")
                "system" -> {
                    Section("ESSENTIEL", th)
                    ActionRow("🏠 Définir Nia comme écran d'accueil par défaut") { safeStart(ctx, Intent(Settings.ACTION_HOME_SETTINGS)) }
                    ActionRow("🔋 Batterie : autoriser en arrière-plan (évite les fermetures)") { safeStart(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) }
                    ActionRow("🚀 Relancer l'assistant de configuration") { page = "wizard" }
                    NiaExtraSettings(th, act, onTheme, onClock, onFont, part = "system")
                    Text("Nia Launcher · version ${try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (_: Throwable) { "" }}",
                        color = Color(0xFF777777), fontSize = 12.sp, modifier = Modifier.padding(top = 20.dp))
                }
            }
            Spacer(Modifier.height(60.dp))
        } }
    }
}
