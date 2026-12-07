package com.amine.nialauncher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.ActivityCompat
import java.io.File
import java.util.Locale

/* ======================= App model ======================= */
data class App(val label: String, val pkg: String, val cls: String, val icon: ImageBitmap?, val mono: ImageBitmap?,
               val color: Int, val cat: Int) { val key get() = "$pkg/$cls" }

object AppCache { val version = mutableIntStateOf(0); fun bump() { version.intValue++ } }

fun Drawable.toRaw(size: Int = 112): Bitmap? = try {
    val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); val c = Canvas(b); setBounds(0, 0, size, size); draw(c); b
} catch (_: Throwable) { null }
fun Drawable.toBmp(size: Int = 112): ImageBitmap? = toRaw(size)?.asImageBitmap()

/** Monochrome glyph (Android 13 themed icon layer) in white, or null when the app has none. */
fun monoIcon(d: Drawable, size: Int = 112): Bitmap? = try {
    val m = if (Build.VERSION.SDK_INT >= 33 && d is android.graphics.drawable.AdaptiveIconDrawable) d.monochrome else null
    if (m == null) null else {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        val mm = m.mutate(); mm.setTint(android.graphics.Color.WHITE)
        val inset = (size * 0.25f).toInt(); mm.setBounds(-inset, -inset, size + inset, size + inset); mm.draw(c); b
    }
} catch (_: Throwable) { null }

fun greyIcon(b: Bitmap): Bitmap = try {
    val o = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
    Canvas(o).drawBitmap(b, 0f, 0f, Paint().apply { colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(0f) }) }); o
} catch (_: Throwable) { b }

fun avgColor(b: Bitmap): Int = try { Bitmap.createScaledBitmap(b, 1, 1, true).getPixel(0, 0) or 0xFF000000.toInt() } catch (_: Throwable) { 0xFF888888.toInt() }

object IconCache { val map = HashMap<String, Triple<Long, Bitmap?, Bitmap?>>() }

fun loadApps(ctx: Context): List<App> {
    val la = ctx.getSystemService(LauncherApps::class.java) ?: return emptyList()
    val prefs = niaPrefs(ctx)
    val pack = prefs.getString("iconpack", "") ?: ""
    val ip = if (pack.isEmpty()) null else IconPack.load(ctx, pack)
    val packs = HashMap<String, IconPack?>()
    return la.getActivityList(null, Process.myUserHandle()).mapNotNull {
        try {
            if (it.componentName.packageName == ctx.packageName) null
            else {
                val key = "${it.componentName.packageName}/${it.componentName.className}"
                val label = prefs.getString("rn_$key", null) ?: it.label?.toString() ?: it.componentName.packageName
                val custom = prefs.getString("ic_$key", null)?.let { c -> packs.getOrPut(c.substringBefore(":")) { IconPack.load(ctx, c.substringBefore(":")) }?.byName(c.substringAfter(":")) }
                val needMono = prefs.getInt("iconmode", 0) != 0
                val stamp = (try { ctx.packageManager.getPackageInfo(it.componentName.packageName, 0).lastUpdateTime } catch (_: Throwable) { 0L }) +
                    (prefs.getString("ic_$key", "") ?: "").hashCode() + pack.hashCode() + (if (needMono) 1 else 0)
                val cached = IconCache.map[key]?.takeIf { c -> c.first == stamp }
                val raw: Bitmap?; val mono: Bitmap?
                if (cached != null) { raw = cached.second; mono = cached.third } else {
                    val base = try { it.getIcon(0) } catch (_: Throwable) { null }
                    val dr = custom ?: ip?.icon(it.componentName) ?: base
                    raw = dr?.toRaw(96)
                    mono = if (!needMono) null else base?.let { b -> monoIcon(b, 96) } ?: raw?.let { r -> greyIcon(r) }
                    IconCache.map[key] = Triple(stamp, raw, mono)
                }
                App(label, it.componentName.packageName, it.componentName.className, raw?.asImageBitmap(), mono?.asImageBitmap(),
                    raw?.let { r -> avgColor(r) } ?: 0xFF888888.toInt(), it.applicationInfo.category)
            }
        } catch (_: Throwable) { null }
    }.distinctBy { it.key }.sortedBy { it.label.lowercase(Locale.ROOT) }
}

fun launch(ctx: Context, a: App) {
    try {
        ctx.getSystemService(LauncherApps::class.java).startMainActivity(ComponentName(a.pkg, a.cls), Process.myUserHandle(), null, null)
        val p = niaPrefs(ctx)
        val rec = (listOf(a.key) + (p.getString("recent", "") ?: "").split("|").filter { it.isNotEmpty() && it != a.key }).take(8)
        p.edit().putString("recent", rec.joinToString("|")).apply()
    } catch (_: Throwable) {
        try { ctx.packageManager.getLaunchIntentForPackage(a.pkg)?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } catch (_: Throwable) {}
    }
}

fun safeStart(ctx: Context, i: Intent) {
    try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) { Toast.makeText(ctx, "Indisponible sur ce téléphone", Toast.LENGTH_SHORT).show() }
}

/* ======================= Home layout model (pages + dock) ======================= */
// page items: "pkg/cls" app, "f:Name" folder, "w:weather|calendar|battery|clock|music|screentime" built-in widget, "aw:<id>" Android widget
object HomeLayout {
    fun pages(p: SharedPreferences): MutableList<MutableList<String>> =
        (p.getString("pages", "") ?: "").split("\n").map { it.split("|").filter { s -> s.isNotEmpty() }.toMutableList() }.filter { it.isNotEmpty() }.toMutableList()
    fun savePages(p: SharedPreferences, pages: List<List<String>>) { p.edit().putString("pages", pages.filter { it.isNotEmpty() }.joinToString("\n") { it.joinToString("|") }).apply(); NiaState.bump() }
    fun dock(p: SharedPreferences): MutableList<String> = (p.getString("dock", "") ?: "").split("|").filter { it.isNotEmpty() }.toMutableList()
    fun saveDock(p: SharedPreferences, d: List<String>) { p.edit().putString("dock", d.take(4).joinToString("|")).apply(); NiaState.bump() }
    fun folder(p: SharedPreferences, n: String) = (p.getString("fd_$n", "") ?: "").split("|").filter { it.isNotEmpty() }.toMutableList()
    fun saveFolder(p: SharedPreferences, n: String, l: List<String>) { p.edit().putString("fd_$n", l.joinToString("|")).apply(); NiaState.bump() }
    fun base(item: String) = item.substringBefore("@")
    /** S = petit (2x2), M = moyen (4x2), L = grand (4x4) */
    fun size(item: String): Char = item.substringAfter("@", "").firstOrNull()
        ?: if (base(item) in setOf("w:weather", "w:music") || item.startsWith("aw:")) 'M' else 'S'
    fun span(item: String): Pair<Int, Int> = if (!item.startsWith("w:") && !item.startsWith("aw:")) 1 to 1
        else when (size(item)) { 'L' -> 4 to 4; 'M' -> 4 to 2; else -> 2 to 2 }
    fun widgetId(item: String) = item.removePrefix("aw:").substringBefore("@").toIntOrNull() ?: -1
    fun allOnHome(p: SharedPreferences): Set<String> {
        val s = HashSet<String>(); pages(p).forEach { pg -> pg.forEach { if (it.startsWith("f:")) s.addAll(folder(p, it.removePrefix("f:"))) else s.add(it) } }
        s.addAll(dock(p)); return s
    }

    private fun resolvePkg(ctx: Context, i: Intent): String? = try { ctx.packageManager.resolveActivity(i, 0)?.activityInfo?.packageName?.takeIf { it != "android" } } catch (_: Throwable) { null }

    /** First start: iPhone-like default layout. */
    fun initIfNeeded(ctx: Context, apps: List<App>) {
        val p = niaPrefs(ctx)
        if (p.contains("pages") || apps.isEmpty()) return
        val byPkg = apps.groupBy { it.pkg }
        fun appFor(pkg: String?) = pkg?.let { byPkg[it]?.firstOrNull()?.key }
        val dock = listOfNotNull(
            appFor(resolvePkg(ctx, Intent(Intent.ACTION_DIAL))),
            appFor("com.whatsapp") ?: appFor(resolvePkg(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")))),
            appFor("com.android.chrome") ?: appFor(resolvePkg(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")))),
            appFor(resolvePkg(ctx, Intent(MediaStore.ACTION_IMAGE_CAPTURE))),
        ).distinct()
        val popular = listOf("com.google.android.youtube", "com.instagram.android", "com.facebook.katana", "com.zhiliaoapp.musically", "com.google.android.gm",
            "com.google.android.apps.maps", "com.android.vending", "com.google.android.apps.photos", "com.android.settings", "com.coloros.gallery3d",
            "com.spotify.music", "com.facebook.orca", "com.snapchat.android", "org.telegram.messenger", "com.google.android.calendar", "com.coloros.calculator")
        val first = (popular.mapNotNull { appFor(it) } + apps.map { it.key }).distinct().filter { it !in dock }
        val page1 = mutableListOf("w:clock@M", "w:weather@S", "w:calendar@S") + first.take(8)
        val page2 = first.drop(8).take(24).toMutableList()
        savePages(p, listOf(page1, page2))
        saveDock(p, dock)
        p.edit().putStringSet("known", apps.map { it.key }.toSet()).apply()
    }

    /** New installs go to the last page (like iPhone), removed apps disappear. */
    fun sync(ctx: Context, apps: List<App>) {
        val p = niaPrefs(ctx)
        if (!p.contains("pages")) return
        val keys = apps.map { it.key }.toSet()
        val known = p.getStringSet("known", emptySet())!!.toMutableSet()
        val pages = pages(p); var changed = false
        pages.forEach { pg -> if (pg.removeAll { !it.contains(":") && it !in keys }) changed = true }
        val dock = dock(p); if (dock.removeAll { it !in keys }) saveDock(p, dock)
        if (p.getBoolean("newToHome", true)) {
            val fresh = keys - known
            fresh.forEach { k ->
                if (pages.isEmpty() || pages.last().size >= 24) pages.add(mutableListOf())
                pages.last().add(k); changed = true
            }
        }
        if (changed) savePages(p, pages)
        p.edit().putStringSet("known", keys).apply()
    }
}

/* ======================= Activity ======================= */
class MainActivity : ComponentActivity() {
    val resumeTick = mutableIntStateOf(0)
    val openPage = androidx.compose.runtime.mutableStateOf<String?>(null)
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); intent.getStringExtra("open")?.let { openPage.value = it } }
    lateinit var host: AppWidgetHost
    private var pendingId = -1
    private val REQ_CONFIG = 77
    private val prefs by lazy { niaPrefs(this) }
    private val bindLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) configureOrAdd(pendingId) else try { host.deleteAppWidgetId(pendingId) } catch (_: Throwable) {}
    }
    private val pkgCb = object : LauncherApps.Callback() {
        override fun onPackageRemoved(p: String?, u: android.os.UserHandle?) = AppCache.bump()
        override fun onPackageAdded(p: String?, u: android.os.UserHandle?) = AppCache.bump()
        override fun onPackageChanged(p: String?, u: android.os.UserHandle?) = AppCache.bump()
        override fun onPackagesAvailable(p: Array<out String>?, u: android.os.UserHandle?, r: Boolean) = AppCache.bump()
        override fun onPackagesUnavailable(p: Array<out String>?, u: android.os.UserHandle?, r: Boolean) = AppCache.bump()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try { enableEdgeToEdge() } catch (_: Throwable) {}
        host = AppWidgetHost(applicationContext, 1024)
        // New iOS model: start from a clean slate once (old settings, favourites and themes are erased).
        if (prefs.getInt("schema", 0) in 10 until 20) {
            val keep = listOf("lockscreen", "lk_mode", "lk_pin", "w_city", "w_lat", "w_lon", "w_temp", "w_code", "w_min", "w_max", "onboarded", "contacts_on", "locked", "hidden", "watch")
            val saved = prefs.all.filterKeys { it in keep }
            try { host.deleteHost() } catch (_: Throwable) {}
            val ed = prefs.edit().clear()
            saved.forEach { (k, v) -> when (v) { is Boolean -> ed.putBoolean(k, v); is Int -> ed.putInt(k, v); is Float -> ed.putFloat(k, v); is Long -> ed.putLong(k, v); is String -> ed.putString(k, v)
                is Set<*> -> ed.putStringSet(k, v.map { it.toString() }.toSet()) } }
            ed.putInt("schema", 20).putString("wall_home", "ios").commit()
        }
        if (prefs.getInt("schema", 0) < 10) {
            try { host.deleteHost() } catch (_: Throwable) {}
            NiaLock.stop(this)
            prefs.edit().clear().putInt("schema", 20).commit()
            listOf("poster_bg.jpg", "wall_home.jpg", "wall_lock.jpg").forEach { File(filesDir, it).delete() }
        }
        try { getSystemService(LauncherApps::class.java).registerCallback(pkgCb, android.os.Handler(mainLooper)) } catch (_: Throwable) {}
        intent?.getStringExtra("open")?.let { openPage.value = it }
        setContent { NiaRoot(this) }
    }
    override fun onStart() { super.onStart(); try { host.startListening() } catch (_: Throwable) {} }
    override fun onStop() { super.onStop(); try { host.stopListening() } catch (_: Throwable) {} }
    override fun onResume() {
        super.onResume(); resumeTick.intValue++; applyBars()
        if (NiaLock.enabled(this)) NiaLock.start(this)
    }

    /* ---- widgets ---- */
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
    private fun commit(id: Int) {
        val pages = HomeLayout.pages(prefs); if (pages.isEmpty()) pages.add(mutableListOf())
        pages[0].add(0, "aw:$id"); HomeLayout.savePages(prefs, pages)
        Toast.makeText(this, "Widget ajouté en haut de la page 1 ✔", Toast.LENGTH_SHORT).show()
    }
    fun removeWidget(id: Int) { try { host.deleteAppWidgetId(id) } catch (_: Throwable) {} }

    /* ---- permissions / auth ---- */
    fun askPerm(vararg perms: String) { try { ActivityCompat.requestPermissions(this, arrayOf(*perms), 5) } catch (_: Throwable) {} }
    private var afterAuth: (() -> Unit)? = null
    private val authLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (it.resultCode == RESULT_OK) afterAuth?.invoke(); afterAuth = null }
    fun authThen(f: () -> Unit) {
        val km = getSystemService(android.app.KeyguardManager::class.java)
        @Suppress("DEPRECATION") val i = try { km?.createConfirmDeviceCredentialIntent("Nia", "Déverrouille pour ouvrir l'app") } catch (_: Throwable) { null }
        if (i == null) { Toast.makeText(this, "Configure d'abord un code de verrouillage", Toast.LENGTH_SHORT).show(); f(); return }
        afterAuth = f; authLauncher.launch(i)
    }

    /* ---- wallpaper photos ---- */
    private var pickTarget = "home"
    private val bgPicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { u ->
        if (u != null) Thread {
            try {
                val dm = resources.displayMetrics
                val src = contentResolver.openInputStream(u)!!.use { android.graphics.BitmapFactory.decodeStream(it) }
                val scale = (dm.heightPixels.toFloat() / src.height).coerceAtMost(1f)
                val bmp = if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true) else src
                val targets = if (pickTarget == "both") listOf("home", "lock") else listOf(pickTarget)
                val dmScale = if (pickTarget == "widget") .6f else 1f
                targets.forEach { t ->
                    File(filesDir, "wall_$t.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                    WallCache.map.remove("file_$t")
                }
                runOnUiThread {
                    val ed = prefs.edit(); targets.forEach { t -> ed.putString("wall_$t", "file_$t") }; ed.apply()
                    NiaState.bump(); Toast.makeText(this, "Photo appliquée ✔", Toast.LENGTH_SHORT).show()
                    if (pickTarget != "widget") syncSystemWallpaper(this)
                }
            } catch (_: Throwable) { runOnUiThread { Toast.makeText(this, "Impossible de lire cette image", Toast.LENGTH_SHORT).show() } }
        }.start()
    }
    fun pickWallpaper(target: String) { pickTarget = target; try { bgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } catch (_: Throwable) {} }

    /* ---- backup ---- */
    private val exportL = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u -> u?.let { writeBackup(it) } }
    private val importL = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u -> u?.let { readBackup(it) } }
    fun backup() = try { exportL.launch("nia-sauvegarde.json") } catch (_: Throwable) {}
    fun restore() = try { importL.launch(arrayOf("application/json", "*/*")) } catch (_: Throwable) {}
    private fun writeBackup(u: Uri) {
        try {
            val o = org.json.JSONObject()
            prefs.all.forEach { (k, v) ->
                if (k == "crash") return@forEach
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
            ed.putInt("schema", 20).commit(); Toast.makeText(this, "Configuration restaurée ✔", Toast.LENGTH_SHORT).show(); recreate()
        } catch (_: Throwable) { Toast.makeText(this, "Fichier de sauvegarde invalide", Toast.LENGTH_SHORT).show() }
    }

    fun resetAll() {
        try { host.deleteHost() } catch (_: Throwable) {}
        NiaLock.stop(this)
        prefs.edit().clear().putInt("schema", 20).commit()
        listOf("wall_home.jpg", "wall_lock.jpg").forEach { File(filesDir, it).delete() }
        WallCache.map.clear()
        Toast.makeText(this, "Tout a été réinitialisé", Toast.LENGTH_SHORT).show()
        recreate()
    }
}

fun categoryName(c: Int): String = when (c) {
    ApplicationInfo.CATEGORY_SOCIAL -> "Réseaux sociaux"
    ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivité et finance"
    ApplicationInfo.CATEGORY_GAME -> "Jeux"
    ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> "Divertissement"
    ApplicationInfo.CATEGORY_IMAGE -> "Photo et vidéo"
    ApplicationInfo.CATEGORY_NEWS -> "Actualités et lecture"
    ApplicationInfo.CATEGORY_MAPS -> "Voyages"
    else -> "Utilitaires"
}


/** Also put Nia's wallpapers on the real Android/Oppo home + lock screen, so the change is visible everywhere. */
fun syncSystemWallpaper(ctx: Context) {
    val p = niaPrefs(ctx)
    if (!p.getBoolean("syncwall", true)) return
    Thread {
        try {
            val home = p.getString("wall_home", "ios") ?: "ios"
            val lock = Profiles.wallKey(p, Profiles.active(p))
            val wm = android.app.WallpaperManager.getInstance(ctx)
            wallBitmap(ctx, home)?.let { wm.setBitmap(it, null, true, android.app.WallpaperManager.FLAG_SYSTEM) }
            wallBitmap(ctx, lock)?.let { wm.setBitmap(it, null, true, android.app.WallpaperManager.FLAG_LOCK) }
        } catch (_: Throwable) {}
    }.start()
}
