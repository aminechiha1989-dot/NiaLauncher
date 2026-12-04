package com.amine.nialauncher

import android.Manifest
import android.app.ActivityOptions
import android.app.AppOpsManager
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.usage.UsageStatsManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Calendar
import java.util.Locale

/** Global "settings changed" signal so screens re-read their preferences. */
object NiaState { val tick = mutableIntStateOf(0); fun bump() { tick.intValue++ } }
fun niaPrefs(ctx: Context): SharedPreferences = ctx.getSharedPreferences("nia", Context.MODE_PRIVATE)

fun ComponentActivity.applyBars() {
    try {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        if (niaPrefs(this).getBoolean("hidebar", false)) c.hide(WindowInsetsCompat.Type.statusBars()) else c.show(WindowInsetsCompat.Type.statusBars())
        c.isAppearanceLightStatusBars = false
    } catch (_: Throwable) {}
}

fun isDefaultLauncher(ctx: Context): Boolean = try {
    ctx.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
        ?.activityInfo?.packageName == ctx.packageName
} catch (_: Throwable) { false }

/* ---------------- Notifications ---------------- */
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

/* ---------------- Weather (Open-Meteo, free, no key) ---------------- */
object Weather {
    fun emoji(c: Int) = when (c) { 0 -> "☀️"; 1, 2 -> "🌤"; 3 -> "☁️"; 45, 48 -> "🌫"; in 51..67 -> "🌧"; in 71..77 -> "❄️"; in 80..82 -> "🌦"; in 95..99 -> "⛈"; else -> "🌡" }
    fun words(c: Int) = when (c) { 0 -> "Ensoleillé"; 1, 2 -> "Peu nuageux"; 3 -> "Couvert"; 45, 48 -> "Brouillard"; in 51..57 -> "Bruine"; in 61..67 -> "Pluie"
        in 71..77 -> "Neige"; in 80..82 -> "Averses"; in 95..99 -> "Orage"; else -> "" }
    private fun http(u: String): String = (URL(u).openConnection() as HttpURLConnection).run {
        connectTimeout = 8000; readTimeout = 8000; inputStream.bufferedReader().use { it.readText() } }
    fun geocode(city: String): Triple<Double, Double, String>? = try {
        val r = JSONObject(http("https://geocoding-api.open-meteo.com/v1/search?count=1&language=fr&name=" + URLEncoder.encode(city, "UTF-8")))
            .getJSONArray("results").getJSONObject(0)
        Triple(r.getDouble("latitude"), r.getDouble("longitude"), r.getString("name"))
    } catch (_: Throwable) { null }
    /** temp, code, min, max */
    fun now(lat: Double, lon: Double): IntArray? = try {
        val j = JSONObject(http("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min&forecast_days=1&timezone=auto"))
        val c = j.getJSONObject("current"); val d = j.getJSONObject("daily")
        intArrayOf(Math.round(c.getDouble("temperature_2m")).toInt(), c.getInt("weather_code"),
            Math.round(d.getJSONArray("temperature_2m_min").getDouble(0)).toInt(), Math.round(d.getJSONArray("temperature_2m_max").getDouble(0)).toInt())
    } catch (_: Throwable) { null }
    fun refresh(ctx: Context) {
        val p = niaPrefs(ctx); val lat = p.getFloat("w_lat", 999f); val lon = p.getFloat("w_lon", 999f)
        if (lat > 900f) return
        now(lat.toDouble(), lon.toDouble())?.let {
            p.edit().putInt("w_temp", it[0]).putInt("w_code", it[1]).putInt("w_min", it[2]).putInt("w_max", it[3]).putLong("w_time", System.currentTimeMillis()).apply()
        }
    }
}

/* ---------------- Calendar ---------------- */
fun nextEvents(ctx: Context, max: Int = 2): List<Pair<String, Long>> {
    if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return emptyList()
    val out = ArrayList<Pair<String, Long>>()
    try {
        val now = System.currentTimeMillis()
        val b = CalendarContract.Instances.CONTENT_URI.buildUpon(); ContentUris.appendId(b, now); ContentUris.appendId(b, now + 2 * 86400000L)
        ctx.contentResolver.query(b.build(), arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END),
            null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
            while (c.moveToNext() && out.size < max) if (c.getLong(2) > now) out.add((c.getString(0) ?: "Événement") to c.getLong(1))
        }
    } catch (_: Throwable) {}
    return out
}

/* ---------------- Screen time ---------------- */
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

/* ---------------- App shortcuts ---------------- */
fun shortcutsOf(ctx: Context, pkg: String): List<ShortcutInfo> = try {
    val la = ctx.getSystemService(LauncherApps::class.java)
    if (!la.hasShortcutHostPermission()) emptyList() else {
        val q = LauncherApps.ShortcutQuery().setPackage(pkg).setQueryFlags(
            LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        (la.getShortcuts(q, Process.myUserHandle()) ?: emptyList()).take(4)
    }
} catch (_: Throwable) { emptyList() }

fun startShortcut(ctx: Context, s: ShortcutInfo) { try { ctx.getSystemService(LauncherApps::class.java).startShortcut(s, null, null) } catch (_: Throwable) {} }

/* ---------------- Search helpers ---------------- */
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
        val u = Uri.withAppendedPath(ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI, Uri.encode(q))
        ctx.contentResolver.query(u, arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID, ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY), null, null, null)?.use { c ->
            while (c.moveToNext() && out.size < 12) out.add(Contact(c.getString(0) ?: "", c.getString(1) ?: "", c.getLong(2), c.getString(3) ?: ""))
        }
    } catch (_: Throwable) {}
    return out.distinctBy { it.id }.take(4)
}

fun webSearch(ctx: Context, q: String) = safeStart(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))))
