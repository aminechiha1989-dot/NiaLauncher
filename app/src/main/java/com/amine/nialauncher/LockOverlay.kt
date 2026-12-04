package com.amine.nialauncher

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import java.security.MessageDigest

/** Lifecycle for a Compose view that lives in a window owned by a service (not an activity). */
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val reg = LifecycleRegistry(this)
    private val ssrc = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()
    override val lifecycle: Lifecycle get() = reg
    override val savedStateRegistry: SavedStateRegistry get() = ssrc.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store
    fun start() { ssrc.performRestore(null); reg.handleLifecycleEvent(Lifecycle.Event.ON_CREATE); reg.handleLifecycleEvent(Lifecycle.Event.ON_START); reg.handleLifecycleEvent(Lifecycle.Event.ON_RESUME) }
    fun stop() { reg.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY); store.clear() }
}

/**
 * "Remplacer" mode: Nia draws its own full-screen lock window when the screen turns off.
 * Works on ColorOS even when activities are blocked; best with the Oppo screen lock set to "Aucun".
 */
object LockOverlay {
    private var view: View? = null
    private var owner: OverlayOwner? = null
    private val h = Handler(Looper.getMainLooper())
    val showing get() = view != null

    fun mode(ctx: Context) = niaPrefs(ctx).getInt("lk_mode", 0)          // 0 = par-dessus Oppo, 1 = remplacer
    fun hasPin(ctx: Context) = (niaPrefs(ctx).getString("lk_pin", "") ?: "").isNotEmpty()
    fun hash(pin: String) = MessageDigest.getInstance("SHA-256").digest(("nia-$pin").toByteArray()).joinToString("") { "%02x".format(it) }
    fun checkPin(ctx: Context, pin: String) = hash(pin) == niaPrefs(ctx).getString("lk_pin", "")

    fun show(ctx: Context) {
        if (view != null || !canOverlay(ctx)) return
        try {
            val app = ctx.applicationContext
            val wm = app.getSystemService(WindowManager::class.java)
            val o = OverlayOwner().also { it.start() }
            val cv = ComposeView(app).apply {
                setViewTreeLifecycleOwner(o); setViewTreeSavedStateRegistryOwner(o); setViewTreeViewModelStoreOwner(o)
                setContent {
                    IosLock(requirePin = hasPin(app), onUnlock = { after -> hide(app); after?.invoke() },
                        onCustomize = { hide(app); safeStart(app, Intent(app, MainActivity::class.java).putExtra("open", "lockstudio")) })
                }
            }
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            wm.addView(cv, lp); view = cv; owner = o
            niaPrefs(app).edit().putLong("dg_shown", System.currentTimeMillis()).putString("dg_how", "fenêtre Nia").apply()
            watchCalls(app)
        } catch (e: Throwable) {
            niaPrefs(ctx).edit().putString("dg_err", e.javaClass.simpleName + ": " + (e.message ?: "")).apply()
        }
    }

    fun hide(ctx: Context) {
        val v = view ?: return
        try { ctx.applicationContext.getSystemService(WindowManager::class.java).removeView(v) } catch (_: Throwable) {}
        owner?.stop(); view = null; owner = null
    }

    /** Never cover an incoming or ongoing phone call. */
    private fun watchCalls(ctx: Context) {
        val am = ctx.getSystemService(AudioManager::class.java)
        val r = object : Runnable {
            override fun run() {
                if (view == null) return
                val m = try { am.mode } catch (_: Throwable) { AudioManager.MODE_NORMAL }
                if (m == AudioManager.MODE_RINGTONE || m == AudioManager.MODE_IN_CALL || m == AudioManager.MODE_IN_COMMUNICATION) hide(ctx)
                else h.postDelayed(this, 800)
            }
        }
        h.postDelayed(r, 800)
    }
}
