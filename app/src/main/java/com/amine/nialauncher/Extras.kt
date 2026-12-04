package com.amine.nialauncher

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.util.Xml
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import org.xmlpull.v1.XmlPullParser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/* ---------------- Icon packs (ADW / Nova format: appfilter.xml) ---------------- */
class IconPack(private val res: Resources, val pkg: String, private val map: Map<String, String>) {
    val names: List<String> by lazy { map.values.distinct().filter { res.getIdentifier(it, "drawable", pkg) != 0 }.sorted() }
    fun byName(n: String): Drawable? = try { val id = res.getIdentifier(n, "drawable", pkg); if (id != 0) res.getDrawable(id, null) else null } catch (_: Throwable) { null }
    fun icon(cn: ComponentName): Drawable? = try {
        val name = map["ComponentInfo{${cn.packageName}/${cn.className}}"] ?: return null
        val id = res.getIdentifier(name, "drawable", pkg)
        if (id != 0) res.getDrawable(id, null) else null
    } catch (_: Throwable) { null }

    companion object {
        private val ACTIONS = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.gau.go.launcherex.theme", "com.teslacoilsw.launcher.THEME", "com.anddoes.launcher.THEME")
        fun list(ctx: Context): List<Pair<String, String>> {
            val pm = ctx.packageManager; val out = LinkedHashMap<String, String>()
            for (a in ACTIONS) try {
                pm.queryIntentActivities(Intent(a), 0).forEach { out[it.activityInfo.packageName] = it.loadLabel(pm).toString() }
            } catch (_: Throwable) {}
            return out.map { it.key to it.value }.sortedBy { it.second.lowercase() }
        }
        fun load(ctx: Context, pkg: String): IconPack? = try {
            val res = ctx.packageManager.getResourcesForApplication(pkg)
            val map = HashMap<String, String>()
            val xid = res.getIdentifier("appfilter", "xml", pkg)
            val parser: XmlPullParser = if (xid != 0) res.getXml(xid) else
                Xml.newPullParser().apply { setInput(ctx.createPackageContext(pkg, 0).assets.open("appfilter.xml"), "utf-8") }
            var ev = parser.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG && parser.name == "item") {
                    val c = parser.getAttributeValue(null, "component"); val d = parser.getAttributeValue(null, "drawable")
                    if (c != null && d != null) map[c] = d
                }
                ev = parser.next()
            }
            IconPack(res, pkg, map)
        } catch (_: Throwable) { null }
    }
}

/* ---------------- Custom lock screen ---------------- */
object NiaLock {
    fun enabled(ctx: Context) = ctx.getSharedPreferences("nia", Context.MODE_PRIVATE).getBoolean("lockscreen", false)
    fun start(ctx: Context) { try { ContextCompat.startForegroundService(ctx, Intent(ctx, LockOverlayService::class.java)) } catch (_: Throwable) {} }
    fun stop(ctx: Context) { try { ctx.stopService(Intent(ctx, LockOverlayService::class.java)) } catch (_: Throwable) {} }
    fun intent(ctx: Context) = Intent(ctx, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
    fun show(ctx: Context) { try { ctx.startActivity(intent(ctx)) } catch (_: Throwable) {} }
    /** Second path that works even when ColorOS blocks background pop-ups: a full-screen-intent notification. */
    fun showViaNotification(ctx: Context) {
        try {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("lockfs", "Affichage écran verrouillé", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); enableVibration(false) })
            val pi = android.app.PendingIntent.getActivity(ctx, 3, intent(ctx), android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(ctx, "lockfs").setSmallIcon(android.R.drawable.ic_lock_idle_lock).setContentTitle("Nia")
                .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_ALARM).setSilent(true)
                .setFullScreenIntent(pi, true).setAutoCancel(true).build()
            nm.notify(8, n)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ try { nm.cancel(8) } catch (_: Throwable) {} }, 4000)
        } catch (_: Throwable) {}
    }
}

class LockOverlayService : Service() {
    private val rcv = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { if (i.action == Intent.ACTION_SCREEN_OFF) { NiaLock.show(c); NiaLock.showViaNotification(c) } }
    }
    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("lock", "Écran de verrouillage Nia", NotificationManager.IMPORTANCE_MIN))
        val n: Notification = NotificationCompat.Builder(this, "lock").setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("Écran de verrouillage Nia actif").setPriority(NotificationCompat.PRIORITY_MIN).setOngoing(true).build()
        try {
            ServiceCompat.startForeground(this, 7, n, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        } catch (_: Throwable) { stopSelf(); return }
        ContextCompat.registerReceiver(this, rcv, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY
    override fun onDestroy() { try { unregisterReceiver(rcv) } catch (_: Throwable) {}; super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { if (NiaLock.enabled(c)) NiaLock.start(c) }
}

class LockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(false) }
        try { getSystemService(NotificationManager::class.java).cancel(8) } catch (_: Throwable) {}
        @Suppress("DEPRECATION")
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_FULLSCREEN)
        val p = getSharedPreferences("nia", Context.MODE_PRIVATE)
        val th = themeFor(p)
        val clock = p.getInt("lockclock", 1).coerceIn(0, CLOCKS.size - 1)
        val font = FONTS[p.getInt("font", 0).coerceIn(0, FONTS.size - 1)].second
        val showBat = p.getBoolean("lockbat", true); val showAlarm = p.getBoolean("lockalarm", true)
        val msg = p.getString("lockmsg", "") ?: ""
        val poster = p.getInt("layout", 0) == 1 && p.getBoolean("pz_lock", true)
        if (poster) { setContent { BackHandler { }; PosterScreen(true, onUp = { unlock() }) }; return }
        setContent {
            BackHandler { }
            var drag by remember { mutableFloatStateOf(0f) }
            var bat by remember { mutableIntStateOf(battery()) }
            LaunchedEffect(Unit) { while (true) { delay(30000); bat = battery() } }
            Box(Modifier.fillMaxSize().background(th.overlay).pointerInput(Unit) {
                detectVerticalDragGestures(onDragEnd = { if (drag < -180f) unlock(); drag = 0f }) { _, d -> drag += d }
            }) {
                Column(Modifier.fillMaxSize().systemBarsPadding().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(60.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { ClockView(clock, th, font) }
                    if (showAlarm) nextAlarm()?.let { Text("⏰ $it", color = th.text.copy(alpha = .85f), fontSize = 15.sp) }
                    if (msg.isNotBlank()) Text(msg, color = th.accent, fontSize = 17.sp, modifier = Modifier.padding(top = 12.dp))
                    Spacer(Modifier.weight(1f))
                    if (showBat) Text("🔋 $bat %", color = th.text.copy(alpha = .85f), fontSize = 15.sp)
                    Text("︿\nGlisse vers le haut pour déverrouiller", color = th.text.copy(alpha = .7f), fontSize = 14.sp,
                        modifier = Modifier.padding(top = 10.dp, bottom = 24.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
    private fun battery(): Int = try {
        registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { it.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / it.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1) } ?: 0
    } catch (_: Throwable) { 0 }
    private fun nextAlarm(): String? = try {
        getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime?.let { SimpleDateFormat("EEE HH:mm", Locale.FRANCE).format(Date(it)) }
    } catch (_: Throwable) { null }
    private fun unlock() {
        val km = getSystemService(KeyguardManager::class.java)
        if (km != null && km.isKeyguardLocked) {
            km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() { finish() }
            })
        } else finish()
    }
}

fun canOverlay(ctx: Context) = Settings.canDrawOverlays(ctx)
