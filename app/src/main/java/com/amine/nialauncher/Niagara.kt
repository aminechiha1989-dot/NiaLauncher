@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.amine.nialauncher

import android.Manifest
import android.app.ActivityOptions
import android.app.AppOpsManager
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.CalendarContract
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Global "settings changed" signal so the home screen re-reads its preferences. */
object NiaState { val tick = mutableIntStateOf(0); fun bump() { tick.intValue++ } }

fun niaPrefs(ctx: Context): SharedPreferences = ctx.getSharedPreferences("nia", Context.MODE_PRIVATE)

/* ---------------- Theme Studio ---------------- */
val PALETTE = listOf(0xFF8AB4F8, 0xFFFFFFFF, 0xFFFFC107, 0xFFFF5252, 0xFFFF80AB, 0xFFE040FB, 0xFF7C4DFF,
    0xFF00E5FF, 0xFF1DE9B6, 0xFF69F0AE, 0xFFC6FF00, 0xFFFF9100).map { it.toInt() }

fun themeFor(p: SharedPreferences): NiaTheme {
    val i = p.getInt("theme", 0)
    if (i == 8) {
        val light = p.getBoolean("ct_light", false)
        val op = p.getInt("ct_op", 55) / 100f
        return NiaTheme("Mon thème", Color(p.getInt("ct_accent", PALETTE[0])), if (light) Color(0xFF111111) else Color.White,
            (if (light) Color.White else Color.Black).copy(alpha = op))
    }
    return THEMES[i.coerceIn(0, THEMES.size - 1)]
}

fun ComponentActivity.applyBars() {
    try {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        if (niaPrefs(this).getBoolean("hidebar", false)) c.hide(WindowInsetsCompat.Type.statusBars()) else c.show(WindowInsetsCompat.Type.statusBars())
    } catch (_: Throwable) {}
}

/* ---------------- Notifications (read & reply from home) ---------------- */
data class NItem(val key: String, val pkg: String, val title: String, val text: String, val time: Long,
                 val intent: PendingIntent?, val reply: Notification.Action?)

class NotifService : NotificationListenerService() {
    companion object {
        val items = mutableStateListOf<NItem>()
        var inst: NotifService? = null
        fun enabled(ctx: Context) = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
        fun dismiss(key: String) { try { inst?.cancelNotification(key) } catch (_: Throwable) {} }
    }
    override fun onListenerConnected() { inst = this; refresh() }
    override fun onListenerDisconnected() { inst = null }
    override fun onNotificationPosted(sbn: StatusBarNotification?) { refresh() }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) { refresh() }
    private fun refresh() {
        val list = try { activeNotifications?.toList() ?: emptyList() } catch (_: Throwable) { emptyList() }
        val out = list.filter { !it.isOngoing && (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 && it.packageName != packageName }
            .mapNotNull { s ->
                try {
                    val e = s.notification.extras
                    val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
                    val text = (e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: ""
                    if (title.isBlank() && text.isBlank()) null
                    else NItem(s.key, s.packageName, title, text, s.postTime, s.notification.contentIntent,
                        s.notification.actions?.firstOrNull { a -> a.remoteInputs?.isNotEmpty() == true })
                } catch (_: Throwable) { null }
            }.sortedByDescending { it.time }
        Handler(Looper.getMainLooper()).post { items.clear(); items.addAll(out) }
    }
}

fun sendPI(ctx: Context, pi: PendingIntent?, fill: Intent? = null) {
    if (pi == null) return
    try {
        val opts = if (Build.VERSION.SDK_INT >= 34) ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle() else null
        pi.send(ctx, 0, fill, null, null, null, opts)
    } catch (_: Throwable) {}
}

fun replyTo(ctx: Context, n: NItem, text: String): Boolean {
    val a = n.reply ?: return false
    val inputs = a.remoteInputs ?: return false
    val ri = inputs.firstOrNull() ?: return false
    return try {
        val i = Intent(); RemoteInput.addResultsToIntent(inputs, i, Bundle().apply { putCharSequence(ri.resultKey, text) })
        sendPI(ctx, a.actionIntent, i); true
    } catch (_: Throwable) { false }
}

/* ---------------- Weather (Open-Meteo, no key) ---------------- */
object Weather {
    fun emoji(c: Int) = when (c) { 0 -> "☀️"; 1, 2 -> "🌤"; 3 -> "☁️"; 45, 48 -> "🌫"; in 51..67 -> "🌧"; in 71..77 -> "❄️"; in 80..82 -> "🌦"; in 95..99 -> "⛈"; else -> "🌡" }
    private fun http(u: String): String = (URL(u).openConnection() as HttpURLConnection).run {
        connectTimeout = 8000; readTimeout = 8000; inputStream.bufferedReader().use { it.readText() } }
    fun geocode(city: String): Triple<Double, Double, String>? = try {
        val r = JSONObject(http("https://geocoding-api.open-meteo.com/v1/search?count=1&language=fr&name=" + URLEncoder.encode(city, "UTF-8")))
            .getJSONArray("results").getJSONObject(0)
        Triple(r.getDouble("latitude"), r.getDouble("longitude"), r.getString("name"))
    } catch (_: Throwable) { null }
    fun now(lat: Double, lon: Double): Pair<Int, Int>? = try {
        val c = JSONObject(http("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code")).getJSONObject("current")
        Math.round(c.getDouble("temperature_2m")).toInt() to c.getInt("weather_code")
    } catch (_: Throwable) { null }
}

/* ---------------- Calendar ---------------- */
fun nextEvents(ctx: Context): List<Pair<String, Long>> {
    if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return emptyList()
    val out = ArrayList<Pair<String, Long>>()
    try {
        val now = System.currentTimeMillis()
        val b = CalendarContract.Instances.CONTENT_URI.buildUpon(); ContentUris.appendId(b, now); ContentUris.appendId(b, now + 2 * 86400000L)
        ctx.contentResolver.query(b.build(), arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END),
            null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
            while (c.moveToNext() && out.size < 2) if (c.getLong(2) > now) out.add((c.getString(0) ?: "Événement") to c.getLong(1))
        }
    } catch (_: Throwable) {}
    return out
}

/* ---------------- Usage Breaker ---------------- */
fun usageGranted(ctx: Context): Boolean = try {
    val ops = ctx.getSystemService(AppOpsManager::class.java)
    @Suppress("DEPRECATION")
    val m = if (Build.VERSION.SDK_INT >= 29) ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
    else ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
    m == AppOpsManager.MODE_ALLOWED
} catch (_: Throwable) { false }

fun todayMinutes(ctx: Context, pkg: String): Long = try {
    val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }
    val usm = ctx.getSystemService(UsageStatsManager::class.java)
    (usm.queryAndAggregateUsageStats(cal.timeInMillis, System.currentTimeMillis())[pkg]?.totalTimeInForeground ?: 0L) / 60000
} catch (_: Throwable) { 0L }

/* ---------------- "At a glance": weather + agenda + music ---------------- */
@Composable
fun Glance(th: NiaTheme, tick: Int, apps: List<App> = emptyList(), onOpen: (App) -> Unit = {}) {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    val weatherOn = remember(tick) { p.getBoolean("weather_on", false) }
    val calOn = remember(tick) { p.getBoolean("cal_on", false) }
    val musicOn = remember(tick) { p.getBoolean("music_on", true) }
    val lat = remember(tick) { p.getFloat("w_lat", 999f) }; val lon = remember(tick) { p.getFloat("w_lon", 999f) }
    val city = remember(tick) { p.getString("w_city", "") ?: "" }
    var weather by remember { mutableStateOf(p.getString("w_last", "") ?: "") }
    var events by remember { mutableStateOf(emptyList<Pair<String, Long>>()) }
    LaunchedEffect(weatherOn, lat, lon) {
        if (!weatherOn || lat > 900f) return@LaunchedEffect
        while (true) {
            val r = withContext(Dispatchers.IO) { Weather.now(lat.toDouble(), lon.toDouble()) }
            if (r != null) { weather = "${Weather.emoji(r.second)}  ${r.first}°  $city"; p.edit().putString("w_last", weather).apply() }
            delay(30 * 60 * 1000L)
        }
    }
    LaunchedEffect(calOn, tick) {
        if (!calOn) { events = emptyList(); return@LaunchedEffect }
        while (true) { events = withContext(Dispatchers.IO) { nextEvents(ctx) }; delay(5 * 60 * 1000L) }
    }
    Column(Modifier.padding(bottom = 8.dp)) {
        if (weatherOn && weather.isNotBlank()) Text(weather, color = th.text, fontSize = 16.sp, modifier = Modifier.padding(bottom = 6.dp))
        if (calOn) events.forEach { (t, b) ->
            val f = SimpleDateFormat(if (isToday(b)) "HH:mm" else "EEE HH:mm", Locale.FRANCE).format(Date(b))
            Text("📅 $f  $t", color = th.text.copy(alpha = .9f), fontSize = 15.sp, maxLines = 1,
                modifier = Modifier.padding(bottom = 4.dp).clickable { safeStart(ctx, Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build())) })
        }
        if (musicOn) MediaCard(th)
        PlugAndPlay(th, tick, apps, onOpen)
    }
}

fun isToday(t: Long): Boolean { val a = Calendar.getInstance(); val b = Calendar.getInstance().apply { timeInMillis = t }; return a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR) && a.get(Calendar.YEAR) == b.get(Calendar.YEAR) }

@Composable
fun MediaCard(th: NiaTheme) {
    val ctx = LocalContext.current
    var ctrl by remember { mutableStateOf<MediaController?>(null) }
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            try {
                if (NotifService.enabled(ctx)) {
                    val l = ctx.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(ctx, NotifService::class.java))
                    val c = l.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: l.firstOrNull { it.metadata != null }
                    ctrl = c
                    title = c?.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: ""
                    artist = c?.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
                    playing = c?.playbackState?.state == PlaybackState.STATE_PLAYING
                }
            } catch (_: Throwable) {}
            delay(1500)
        }
    }
    val c = ctrl ?: return
    if (title.isBlank()) return
    Row(Modifier.padding(end = 12.dp, top = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(th.text.copy(alpha = .1f))
        .padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clickable { try { c.sessionActivity?.let { sendPI(ctx, it) } } catch (_: Throwable) {} }) {
            Text("♫ $title", color = th.text, fontSize = 15.sp, maxLines = 1, fontWeight = FontWeight.Medium)
            if (artist.isNotBlank()) Text(artist, color = th.text.copy(alpha = .7f), fontSize = 13.sp, maxLines = 1)
        }
        TextButton({ c.transportControls.skipToPrevious() }) { Text("⏮", color = th.text, fontSize = 18.sp) }
        TextButton({ if (playing) c.transportControls.pause() else c.transportControls.play(); playing = !playing }) { Text(if (playing) "⏸" else "▶", color = th.accent, fontSize = 20.sp) }
        TextButton({ c.transportControls.skipToNext() }) { Text("⏭", color = th.text, fontSize = 18.sp) }
    }
}

/* ---------------- Extra settings (Niagara features) ---------------- */
@Composable
fun NiaExtraSettings(th: NiaTheme, act: MainActivity, onTheme: (Int) -> Unit, onClock: (Int) -> Unit = {}, onFont: (Int) -> Unit = {}, part: String = "all") {
    val ctx = LocalContext.current
    val p = remember { niaPrefs(ctx) }
    val scope = rememberCoroutineScope()
    var v by remember { mutableIntStateOf(0) } // local refresh
    fun b(k: String, d: Boolean) = p.getBoolean(k, d)
    fun setB(k: String, x: Boolean) { p.edit().putBoolean(k, x).apply(); v++; NiaState.bump() }
    fun setI(k: String, x: Int) { p.edit().putInt(k, x).apply(); v++; NiaState.bump() }
    @Composable fun Toggle(label: String, k: String, d: Boolean, onOn: () -> Unit = {}) {
        key(v) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = Color.White, modifier = Modifier.weight(1f))
                Switch(b(k, d), { setB(k, it); if (it) onOn() })
            }
        }
    }
    @Composable fun Hint(t: String) = Text(t, color = Color(0xFF999999), fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp))

    if (part == "all" || part == "look") {
    Section("THÈMES COMPLETS (1 TOUCHE)", th)
    Hint("Applique d'un coup : couleurs, fond d'écran (accueil + verrouillage), horloge et police.")
    FlowRow {
        PRESETS.forEach { pr ->
            val w = WALLS[pr.wall]
            Column(Modifier.padding(end = 10.dp, bottom = 10.dp).clickable {
                onTheme(pr.theme); onClock(pr.clock); onFont(pr.font)
                p.edit().putInt("lockclock", pr.clock).apply(); NiaState.bump(); v++
                scope.launch {
                    withContext(Dispatchers.IO) { try { android.app.WallpaperManager.getInstance(ctx).setBitmap(makeWall(ctx, w), null, true, 3) } catch (_: Throwable) {} }
                    Toast.makeText(ctx, "Thème « ${pr.name} » appliqué ✔", Toast.LENGTH_SHORT).show()
                }
            }, horizontalAlignment = Alignment.CenterHorizontally) {
                val cols = w.colors.map { Color(it) }
                Box(Modifier.size(78.dp, 120.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (w.radial) androidx.compose.ui.graphics.Brush.radialGradient(cols) else androidx.compose.ui.graphics.Brush.linearGradient(cols)),
                    contentAlignment = Alignment.Center) {
                    Text("12:34", color = THEMES[pr.theme].text, fontSize = 18.sp, fontFamily = FONTS[pr.font].second)
                }
                Text(pr.name, color = Color.White, fontSize = 12.sp)
            }
        }
    }

    }
    if (part == "all" || part == "home") {
    Section("STYLE DES ICÔNES", th)
    key(v) { FlowRow { listOf("Origine", "Monochrome", "Points (Dots)", "Lettres").forEachIndexed { i, n -> Chip(n, p.getInt("iconstyle", 0) == i, th) { setI("iconstyle", i) } } } }
    Hint("Monochrome utilise les icônes thématiques d'Android 13+. Appui long sur une app → « Changer l'icône » pour choisir une icône d'un pack.")

    }
    if (part == "all" || part == "search") {
    Section("RECHERCHE", th)
    Hint("Calculatrice intégrée (tape « 12*3+5 ») et recherche web incluses.")
    Toggle("👤 Rechercher aussi dans les contacts", "contacts_on", false) {
        ActivityCompat.requestPermissions(act, arrayOf(Manifest.permission.READ_CONTACTS), 10)
    }

    }
    if (part == "all" || part == "infos") {
    Section("NOTIFICATIONS DANS LA LISTE", th)
    Toggle("Afficher les notifications sous les apps", "notif_on", true) {
        if (!NotifService.enabled(ctx)) safeStart(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }
    Toggle("Seulement sur les favoris (résumé calme)", "notif_favonly", false)
    if (!NotifService.enabled(ctx)) ActionRow("🔔 Autoriser l'accès aux notifications (Nia Launcher)") { safeStart(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
    Hint("Touche une notification pour l'ouvrir · appui long pour répondre ou effacer.")

    }
    if (part == "all" || part == "infos") {
    Section("AU PREMIER COUP D'ŒIL", th)
    Toggle("🎵 Lecteur de musique", "music_on", true) { if (!NotifService.enabled(ctx)) safeStart(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
    Toggle("📅 Prochains rendez-vous de l'agenda", "cal_on", false) {
        ActivityCompat.requestPermissions(act, arrayOf(Manifest.permission.READ_CALENDAR), 9)
    }
    Toggle("🌤 Météo", "weather_on", false)
    var city by remember { mutableStateOf(p.getString("w_city", "") ?: "") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextField(city, { city = it }, singleLine = true, placeholder = { Text("Ville (ex. Hammamet)") }, modifier = Modifier.weight(1f))
        TextButton({
            scope.launch {
                val g = withContext(Dispatchers.IO) { Weather.geocode(city.trim()) }
                if (g == null) Toast.makeText(ctx, "Ville introuvable (connexion ?)", Toast.LENGTH_SHORT).show()
                else {
                    p.edit().putFloat("w_lat", g.first.toFloat()).putFloat("w_lon", g.second.toFloat()).putString("w_city", g.third).putBoolean("weather_on", true).apply()
                    city = g.third; v++; NiaState.bump(); Toast.makeText(ctx, "Météo : ${g.third} ✔", Toast.LENGTH_SHORT).show()
                }
            }
        }) { Text("Valider") }
    }

    Toggle("🎧 Plug & Play : apps musique quand un casque est branché", "plug_on", true)

    }
    if (part == "all" || part == "home") {
    Section("WIDGETS", th)
    Toggle("Empiler les widgets (glisser de côté, max 4)", "wstack", false)

    }
    if (part == "all" || part == "gestures") {
    Section("GESTES", th)
    val acts = listOf("Verrouiller", "Notifications", "Recherche", "Rien")
    Text("Double-tap sur l'horloge", color = Color(0xFFBBBBBB), fontSize = 13.sp)
    key(v) { FlowRow { acts.forEachIndexed { i, n -> Chip(n, p.getInt("g_double", 0) == i, th) { setI("g_double", i) } } } }
    Text("Tirer la liste vers le bas", color = Color(0xFFBBBBBB), fontSize = 13.sp)
    key(v) { FlowRow { acts.forEachIndexed { i, n -> Chip(n, p.getInt("g_swipe", 1) == i, th) { setI("g_swipe", i) } } } }
    Toggle("Double-tap sur l'alphabet = éteindre l'écran", "g_alpha", true)
    Toggle("Masquer la barre d'état", "hidebar", false)
    Toggle("🔐 Verrouiller la disposition (empêche les modifications)", "layout_locked", false)
    LaunchedEffect(v) { act.applyBars() }

    }
    if (part == "all" || part == "wellbeing") {
    Section("BIEN-ÊTRE NUMÉRIQUE", th)
    Toggle("🧘 Mode concentration (seulement les favoris)", "focus", false)
    Toggle("⏳ Usage Breaker (rappel de temps passé)", "breaker", false) {
        if (!usageGranted(ctx)) safeStart(ctx, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }
    Text("Rappel après (par jour)", color = Color(0xFFBBBBBB), fontSize = 13.sp)
    key(v) { FlowRow { listOf(15, 30, 45, 60, 90, 120).forEach { m -> Chip("$m min", p.getInt("breaker_min", 30) == m, th) { setI("breaker_min", m) } } } }
    if (!usageGranted(ctx)) ActionRow("📊 Autoriser l'accès aux statistiques d'utilisation") { safeStart(ctx, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
    Hint("Appui long sur une app → « Surveiller le temps » pour l'ajouter au Usage Breaker.")

    }
    if (part == "all" || part == "system") {
    Section("SAUVEGARDE", th)
    ActionRow("💾 Sauvegarder ma configuration (fichier)") { act.backup() }
    ActionRow("📂 Restaurer une configuration") { act.restore() }
    Hint("Pratique pour un nouveau téléphone : favoris, dossiers, thèmes, noms et réglages.")

    }
    if (part == "all" || part == "look") {
    Section("THEME STUDIO", th)
    key(v) {
        val accent = p.getInt("ct_accent", PALETTE[0]); val light = p.getBoolean("ct_light", false); val op = p.getInt("ct_op", 55)
        Text("Couleur d'accent", color = Color(0xFFBBBBBB), fontSize = 13.sp)
        FlowRow {
            PALETTE.forEach { c ->
                Box(Modifier.padding(end = 8.dp, bottom = 8.dp).size(34.dp).clip(CircleShape).background(Color(c))
                    .border(if (c == accent) 3.dp else 0.dp, Color.White, CircleShape).clickable { setI("ct_accent", c) })
            }
        }
        FlowRow { Chip("Sombre", !light, th) { setB("ct_light", false) }; Chip("Clair", light, th) { setB("ct_light", true) } }
        Text("Opacité du voile sur le fond d'écran", color = Color(0xFFBBBBBB), fontSize = 13.sp)
        FlowRow { listOf(0, 20, 40, 55, 70, 85, 100).forEach { o -> Chip("$o %", op == o, th) { setI("ct_op", o) } } }
        val prev = NiaTheme("", Color(accent), if (light) Color(0xFF111111) else Color.White, (if (light) Color.White else Color.Black).copy(alpha = op / 100f))
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF3A6073)).background(prev.overlay).padding(16.dp)) {
            Column {
                Text("12:34", color = prev.text, fontSize = 40.sp, fontWeight = FontWeight.Light)
                Text("A", color = prev.accent, fontWeight = FontWeight.Bold)
                Text("Aperçu de ton thème", color = prev.text)
            }
        }
        ActionRow(if (p.getInt("theme", 0) == 8) "✔ Mon thème est appliqué" else "🎨 Appliquer mon thème") { onTheme(8); NiaState.bump(); v++ }
    }
    }
}

fun shortcutsOf(ctx: Context, pkg: String): List<android.content.pm.ShortcutInfo> = try {
    val la = ctx.getSystemService(android.content.pm.LauncherApps::class.java)
    if (!la.hasShortcutHostPermission()) emptyList() else {
        val q = android.content.pm.LauncherApps.ShortcutQuery().setPackage(pkg).setQueryFlags(
            android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        (la.getShortcuts(q, Process.myUserHandle()) ?: emptyList()).take(5)
    }
} catch (_: Throwable) { emptyList() }

fun startShortcut(ctx: Context, s: android.content.pm.ShortcutInfo) {
    try { ctx.getSystemService(android.content.pm.LauncherApps::class.java).startShortcut(s, null, null) } catch (_: Throwable) {}
}

fun colorInt(c: Color) = c.toArgb()
fun openUri(ctx: Context, u: String) = safeStart(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(u)))


/* ---------------- Curated themes (Pro "Themes") ---------------- */
data class Preset(val name: String, val theme: Int, val wall: Int, val clock: Int, val font: Int)
val PRESETS = listOf(
    Preset("Nature 🌿", 6, 2, 0, 2), Preset("Minimal ⚪", 1, 10, 1, 1), Preset("Cosy ☕", 3, 6, 4, 2),
    Preset("Cyber 🌃", 4, 7, 6, 3), Preset("Océan 🌊", 0, 4, 3, 0), Preset("Rose 🌸", 5, 9, 5, 4),
    Preset("Nuit 🌙", 0, 0, 2, 1), Preset("Or 👑", 3, 5, 1, 2),
)

/* ---------------- Plug & Play ---------------- */
val MUSIC_PKGS = setOf("com.spotify.music", "deezer.android.app", "com.anghami", "com.google.android.apps.youtube.music",
    "com.soundcloud.android", "com.apple.android.music", "com.amazon.mp3", "com.shazam.android", "com.coloros.music", "com.heytap.music",
    "com.oppo.music", "com.google.android.youtube", "com.audible.application", "fm.castbox.audiobook.radio.podcast", "com.google.android.apps.podcasts")

@Composable
fun PlugAndPlay(th: NiaTheme, tick: Int, apps: List<App>, onOpen: (App) -> Unit) {
    val ctx = LocalContext.current
    val on = remember(tick) { niaPrefs(ctx).getBoolean("plug_on", true) }
    var connected by remember { mutableStateOf(false) }
    DisposableEffect(on) {
        val am = ctx.getSystemService(android.media.AudioManager::class.java)
        val types = setOf(android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES, android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET,
            android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, android.media.AudioDeviceInfo.TYPE_USB_HEADSET, 26 /* BLE headset */, 27 /* BLE speaker */)
        fun check() { connected = try { am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).any { it.type in types } } catch (_: Throwable) { false } }
        val cb = object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(d: Array<out android.media.AudioDeviceInfo>?) = check()
            override fun onAudioDevicesRemoved(d: Array<out android.media.AudioDeviceInfo>?) = check()
        }
        if (on) { check(); try { am.registerAudioDeviceCallback(cb, Handler(Looper.getMainLooper())) } catch (_: Throwable) {} }
        onDispose { try { am.unregisterAudioDeviceCallback(cb) } catch (_: Throwable) {} }
    }
    if (!on || !connected) return
    val music = remember(apps) {
        apps.filter { a -> a.pkg in MUSIC_PKGS || try { ctx.packageManager.getApplicationInfo(a.pkg, 0).category == android.content.pm.ApplicationInfo.CATEGORY_AUDIO } catch (_: Throwable) { false } }.take(6)
    }
    if (music.isEmpty()) return
    Text("🎧 Casque connecté", color = th.accent, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
    Row(Modifier.padding(bottom = 6.dp)) {
        music.forEach { a ->
            Column(Modifier.padding(end = 14.dp).clickable { onOpen(a) }, horizontalAlignment = Alignment.CenterHorizontally) {
                a.icon?.let { androidx.compose.foundation.Image(it, null, Modifier.size(40.dp)) }
                Text(a.label, color = th.text, fontSize = 10.sp, maxLines = 1, modifier = Modifier.width(56.dp))
            }
        }
    }
}

/* ---------------- Search: calculator, contacts, web ---------------- */
object Calc {
    fun eval(raw: String): String? {
        val e = raw.replace(" ", "").replace(",", ".").replace("×", "*").replace("x", "*").replace("÷", "/")
        if (e.isEmpty() || e.none { it in "+-*/%^" } || e.any { it !in "0123456789.+-*/%^()" }) return null
        return try {
            val r = Parser(e).parse()
            if (r.isNaN() || r.isInfinite()) null
            else if (r == Math.floor(r) && Math.abs(r) < 1e15) r.toLong().toString() else "%.6f".format(Locale.US, r).trimEnd('0').trimEnd('.')
        } catch (_: Throwable) { null }
    }
    private class Parser(val s: String) {
        var i = 0
        fun parse(): Double { val v = expr(); if (i != s.length) throw IllegalArgumentException(); return v }
        fun expr(): Double { var v = term(); while (i < s.length && (s[i] == '+' || s[i] == '-')) { val o = s[i++]; val t = term(); v = if (o == '+') v + t else v - t }; return v }
        fun term(): Double { var v = pow(); while (i < s.length && (s[i] == '*' || s[i] == '/' || s[i] == '%')) { val o = s[i++]; val t = pow(); v = when (o) { '*' -> v * t; '/' -> v / t; else -> v * t / 100 } }; return v }
        fun pow(): Double { val b = unary(); return if (i < s.length && s[i] == '^') { i++; Math.pow(b, pow()) } else b }
        fun unary(): Double = if (i < s.length && s[i] == '-') { i++; -unary() } else if (i < s.length && s[i] == '+') { i++; unary() } else atom()
        fun atom(): Double {
            if (i < s.length && s[i] == '(') { i++; val v = expr(); if (i < s.length && s[i] == ')') i++; return v }
            val st = i; while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            return s.substring(st, i).toDouble()
        }
    }
}

data class Contact(val name: String, val number: String, val id: Long, val lookup: String)
fun searchContacts(ctx: Context, q: String): List<Contact> {
    if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return emptyList()
    val out = ArrayList<Contact>()
    try {
        val u = Uri.withAppendedPath(android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI, Uri.encode(q))
        ctx.contentResolver.query(u, arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER,
            android.provider.ContactsContract.CommonDataKinds.Phone.CONTACT_ID, android.provider.ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY), null, null, null)?.use { c ->
            while (c.moveToNext() && out.size < 12) out.add(Contact(c.getString(0) ?: "", c.getString(1) ?: "", c.getLong(2), c.getString(3) ?: ""))
        }
    } catch (_: Throwable) {}
    return out.distinctBy { it.id }.take(4)
}

fun webSearch(ctx: Context, q: String) = safeStart(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))))

@Composable
fun SearchExtras(q: String, contactsOn: Boolean, th: NiaTheme) {
    val ctx = LocalContext.current
    val calc = remember(q) { Calc.eval(q) }
    val contacts by produceState(emptyList<Contact>(), q, contactsOn) {
        value = if (contactsOn && q.length >= 2) withContext(Dispatchers.IO) { searchContacts(ctx, q) } else emptyList()
    }
    Column(Modifier.padding(top = 16.dp, end = 12.dp)) {
        if (calc != null) Text("= $calc", color = th.accent, fontSize = 34.sp, fontWeight = FontWeight.Light, modifier = Modifier.padding(bottom = 10.dp).clickable {
            try { (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("calc", calc)); Toast.makeText(ctx, "Copié", Toast.LENGTH_SHORT).show() } catch (_: Throwable) {}
        })
        contacts.forEach { c ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(th.accent.copy(alpha = .25f)), contentAlignment = Alignment.Center) { Text(c.name.take(1), color = th.text) }
                Column(Modifier.weight(1f).padding(start = 12.dp).clickable {
                    safeStart(ctx, Intent(Intent.ACTION_VIEW, android.provider.ContactsContract.Contacts.getLookupUri(c.id, c.lookup))) }) {
                    Text(c.name, color = th.text, fontSize = 16.sp); Text(c.number, color = th.text.copy(alpha = .6f), fontSize = 12.sp)
                }
                TextButton({ safeStart(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + c.number))) }) { Text("📞") }
                TextButton({ safeStart(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + c.number.filter { it.isDigit() }))) }) { Text("💬") }
            }
        }
        Text("🌐  Rechercher « $q » sur Google", color = th.text, fontSize = 15.sp, modifier = Modifier.padding(vertical = 8.dp).clickable { webSearch(ctx, q) })
        Text("🛍  Chercher « $q » sur le Play Store", color = th.text.copy(alpha = .8f), fontSize = 15.sp, modifier = Modifier.padding(vertical = 8.dp).clickable {
            safeStart(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(q)))) })
    }
}

/* ---------------- Icon picker (Icon Assistant) ---------------- */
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
                if (packs.isEmpty()) Text("Installe un pack d'icônes (ex. Arcticons, Delta, Whicons) depuis le Play Store, puis reviens ici.")
                FlowRow {
                    packs.forEach { (pkg, label) ->
                        Chip(label, pack?.pkg == pkg, THEMES[0]) {
                            loading = true
                            scope.launch { pack = withContext(Dispatchers.IO) { IconPack.load(ctx, pkg)?.also { it.names.size } }; loading = false }
                        }
                    }
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                pack?.let { ip ->
                    TextField(filter, { filter = it }, singleLine = true, placeholder = { Text("Filtrer (ex. ${a.label.take(5).lowercase()})") })
                    val names = remember(ip, filter) { ip.names.filter { filter.isBlank() || it.contains(filter.lowercase().replace(" ", "_")) } }
                    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(androidx.compose.foundation.lazy.grid.GridCells.Fixed(5), Modifier.height(300.dp)) {
                        items(names.size) { i ->
                            val n = names[i]
                            val bmp by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, ip, n) { value = withContext(Dispatchers.IO) { ip.byName(n)?.toBmp(96) } }
                            Box(Modifier.size(52.dp).padding(4.dp).clickable { p.edit().putString("ic_${a.key}", "${ip.pkg}:$n").apply(); onDone() }) {
                                bmp?.let { androidx.compose.foundation.Image(it, null, Modifier.fillMaxSize()) }
                            }
                        }
                    }
                }
            }
        })
}
