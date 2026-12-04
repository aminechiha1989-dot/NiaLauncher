package com.amine.nialauncher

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
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Xml
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import org.xmlpull.v1.XmlPullParser

/* ---------------- Icon packs (ADW / Nova format: appfilter.xml) ---------------- */
class IconPack(private val res: Resources, val pkg: String, private val map: Map<String, String>) {
    val names: List<String> by lazy { map.values.distinct().filter { res.getIdentifier(it, "drawable", pkg) != 0 }.sorted() }
    fun byName(n: String): Drawable? = try { val id = res.getIdentifier(n, "drawable", pkg); if (id != 0) res.getDrawable(id, null) else null } catch (_: Throwable) { null }
    fun icon(cn: ComponentName): Drawable? = try {
        val name = map["ComponentInfo{${cn.packageName}/${cn.className}}"] ?: return null
        byName(name)
    } catch (_: Throwable) { null }

    companion object {
        private val ACTIONS = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.gau.go.launcherex.theme", "com.teslacoilsw.launcher.THEME", "com.anddoes.launcher.THEME")
        fun list(ctx: Context): List<Pair<String, String>> {
            val pm = ctx.packageManager; val out = LinkedHashMap<String, String>()
            for (a in ACTIONS) try { pm.queryIntentActivities(Intent(a), 0).forEach { out[it.activityInfo.packageName] = it.loadLabel(pm).toString() } } catch (_: Throwable) {}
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

/* ---------------- Lock screen service ---------------- */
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
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    val off = System.currentTimeMillis()
                    val secure = try { c.getSystemService(android.app.KeyguardManager::class.java).isDeviceSecure } catch (_: Throwable) { false }
                    niaPrefs(c).edit().putLong("dg_off", off).putBoolean("dg_secure", secure).apply()
                    if (LockOverlay.mode(c) == 1) LockOverlay.show(c) else {
                        NiaLock.show(c); NiaLock.showViaNotification(c)
                        // Automatic fallback: if ColorOS blocked the lock activity, draw Nia's own lock window instead.
                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                            val p = niaPrefs(c)
                            if (p.getLong("dg_act", 0L) < off) { p.edit().putLong("dg_block", System.currentTimeMillis()).apply(); LockOverlay.show(c) }
                        }, 2500)
                    }
                }
                Intent.ACTION_SCREEN_ON -> if (niaPrefs(c).getBoolean("lockscreen", false)) {
                    if (LockOverlay.mode(c) == 1) LockOverlay.show(c) else NiaLock.show(c)
                }
            }
        }
    }
    companion object { var running = false }
    override fun onCreate() {
        super.onCreate()
        running = true
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("lock", "Écran verrouillé Nia", NotificationManager.IMPORTANCE_MIN))
        val n: Notification = NotificationCompat.Builder(this, "lock").setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("Écran verrouillé Nia actif").setPriority(NotificationCompat.PRIORITY_MIN).setOngoing(true).build()
        try {
            ServiceCompat.startForeground(this, 7, n, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        } catch (_: Throwable) { stopSelf(); return }
        ContextCompat.registerReceiver(this, rcv, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON) }, ContextCompat.RECEIVER_NOT_EXPORTED)
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY
    override fun onDestroy() { running = false; LockOverlay.hide(this); try { unregisterReceiver(rcv) } catch (_: Throwable) {}; super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { if (NiaLock.enabled(c)) NiaLock.start(c) }
}

fun canOverlay(ctx: Context) = Settings.canDrawOverlays(ctx)
