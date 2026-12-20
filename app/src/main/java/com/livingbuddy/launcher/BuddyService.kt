package com.livingbuddy.launcher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Choreographer
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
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
import kotlin.math.hypot

private class OverlayOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val controller = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()
    override val lifecycle: Lifecycle get() = registry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry

    init {
        controller.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
    }

    fun resume() { registry.currentState = Lifecycle.State.RESUMED }
    fun destroy() { registry.currentState = Lifecycle.State.DESTROYED; store.clear() }
}

@Composable
private fun BuddyCanvas(world: BuddyWorld, sim: BuddySim) {
    Canvas(Modifier.fillMaxSize()) {
        val t = world.tick
        if (t >= 0L) {
            try {
                val s = sim.sizePx(world.basePx)
                val lying = sim.act == Act.Sleep || sim.act == Act.Fall
                val ax = size.width / 2f - (if (lying) sim.facing * .45f * s else 0f)
                drawBuddyBodyAt(sim, world.basePx, null, ax, 1.1f * s)
            } catch (e: Exception) {
                world.lastError = e
            }
        }
    }
}

/**
 * Touch handling for one buddy window: tap (head / hands / body / feet differ), double tap, drag (raw screen coordinates,
 * so it does not jitter while the window itself moves) and a 3-second hold that opens the game menu.
 */
private class BuddyTouch(
    private val vm: LauncherViewModel,
    private val sim: BuddySim,
    private val handler: Handler,
    private val slop: Float,
) : View.OnTouchListener {
    private var downX = 0f
    private var downY = 0f
    private var grabDX = 0f
    private var grabDY = 0f
    private var dragging = false
    private var holdFired = false
    private var lastTapT = 0L
    private var pendingTap: Runnable? = null
    private val holdRun = Runnable { holdFired = true; vm.menuTarget = sim.profile.id }

    override fun onTouch(v: View, e: MotionEvent): Boolean {
        val world = vm.world
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX; downY = e.rawY
                grabDX = sim.x - e.rawX; grabDY = sim.y - e.rawY
                dragging = false; holdFired = false
                handler.postDelayed(holdRun, 3000L)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && hypot(e.rawX - downX, e.rawY - downY) > slop) {
                    dragging = true
                    handler.removeCallbacks(holdRun)
                    sim.dragging = true
                    world.userTouched(sim)
                }
                if (dragging) {
                    sim.x = (e.rawX + grabDX).coerceIn(0f, world.w)
                    sim.y = (e.rawY + grabDY).coerceIn(sim.sizePx(world.basePx), world.h)
                }
            }
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(holdRun)
                if (dragging) { sim.dragging = false; world.dropped(sim) }
                else if (!holdFired) tap(v, e)
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(holdRun)
                if (dragging) { sim.dragging = false; world.dropped(sim) }
            }
        }
        return true
    }

    private fun tap(v: View, e: MotionEvent) {
        val world = vm.world
        val s = sim.sizePx(world.basePx)
        val rx = ((e.x - (v.width / 2f - .4f * s)) / (.8f * s)).coerceIn(0f, 1f)
        val ry = ((e.y - .13f * s) / (.97f * s)).coerceIn(0f, 1f)
        val now = SystemClock.uptimeMillis()
        val pending = pendingTap
        if (pending != null && now - lastTapT < 300L) {
            handler.removeCallbacks(pending)
            pendingTap = null
            world.onDouble(sim)
        } else {
            lastTapT = now
            val r = Runnable { pendingTap = null; world.onTap(sim, rx, ry) }
            pendingTap = r
            handler.postDelayed(r, 280L)
        }
    }
}

/**
 * Foreground service that keeps the buddies on top of the user's normal home screen (any launcher).
 * It uses only Android-supported things: "draw over other apps" overlay windows, and Usage Access to know when the
 * home screen is the foreground app (buddies disappear when another app opens). No Accessibility Service.
 */
class BuddyService : Service() {
    companion object {
        var running by mutableStateOf(false)
        const val ACTION_STOP = "com.livingbuddy.launcher.STOP"
        private const val CHANNEL = "buddy"
    }

    private lateinit var vm: LauncherViewModel
    private lateinit var wm: WindowManager
    private lateinit var owner: OverlayOwner
    private val handler = Handler(Looper.getMainLooper())

    private var visible = false
    private var screenOn = true
    private var homePkgs: Set<String> = emptySet()
    private var lastFg: String? = null
    private var lastIds = ""
    private var lastFrameNs = 0L
    private var chatLaunched = false
    private var density = 3f

    private var effectsView: ComposeView? = null
    private val buddyViews = HashMap<String, ComposeView>()
    private val buddyLp = HashMap<String, WindowManager.LayoutParams>()
    private var hudView: ComposeView? = null
    private var menuView: ComposeView? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            screenOn = i?.action != Intent.ACTION_SCREEN_OFF
            evaluate()
        }
    }

    private val poll = object : Runnable {
        override fun run() { evaluate(); handler.postDelayed(this, 600L) }
    }

    private val frameCb = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!visible) return
            if (lastFrameNs == 0L) lastFrameNs = frameTimeNanos
            val dt = (frameTimeNanos - lastFrameNs) / 1_000_000_000f
            val minDt = if (vm.settings.battery.value) 1f / 15f else 1f / 30f
            if (dt >= minDt) {
                lastFrameNs = frameTimeNanos
                try {
                    step(dt.coerceAtMost(0.1f))
                } catch (e: Exception) {
                    vm.reportError(e)
                    stopSelf()
                    return
                }
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        CrashGuard.install(this)
        vm = LauncherViewModel.get(this)
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        density = resources.displayMetrics.density
        owner = OverlayOwner()
        owner.resume()
        val n = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        homePkgs = packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .map { it.activityInfo.packageName }.filter { it != "android" }.toSet()
        val f = IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON) }
        ContextCompat.registerReceiver(this, screenReceiver, f, ContextCompat.RECEIVER_NOT_EXPORTED)
        running = true
        handler.post(poll)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        try { unregisterReceiver(screenReceiver) } catch (e: Exception) { }
        if (visible) hideOverlay()
        owner.destroy()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ visibility (home screen only)
    private fun evaluate() {
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        var should = screenOn && vm.settings.enabled.value
        if (should) {
            val pkg = foregroundPackage()
            should = pkg != null && (pkg in homePkgs || pkg == packageName)
        }
        if (should != visible) {
            visible = should
            if (should) showOverlay() else hideOverlay()
        } else if (visible) {
            val (w, h) = screenSize()
            if (w.toFloat() != vm.world.w || h.toFloat() != vm.world.h) applySize(w, h)
        }
    }

    private fun foregroundPackage(): String? {
        return try {
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val span = if (lastFg == null) 10 * 60_000L else 15_000L
            val ev = usm.queryEvents(now - span, now)
            val e = UsageEvents.Event()
            var pkg: String? = null
            var t = 0L
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e)
                if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND && e.timeStamp >= t) { t = e.timeStamp; pkg = e.packageName }
            }
            if (pkg != null) lastFg = pkg
            lastFg
        } catch (e: Exception) {
            null
        }
    }

    private fun screenSize(): Pair<Int, Int> =
        if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.currentWindowMetrics.bounds
            b.width() to b.height()
        } else {
            val dm = DisplayMetrics()
            wm.defaultDisplay.getRealMetrics(dm)
            dm.widthPixels to dm.heightPixels
        }

    private fun applySize(w: Int, h: Int) {
        val world = vm.world
        world.w = w.toFloat(); world.h = h.toFloat()
        world.basePx = 150f * density
        world.groundY = h - 56f * density
    }

    // ------------------------------------------------------------------ windows
    private fun makeCompose(content: @Composable () -> Unit): ComposeView {
        val v = ComposeView(ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault))
        v.setViewTreeLifecycleOwner(owner)
        v.setViewTreeViewModelStoreOwner(owner)
        v.setViewTreeSavedStateRegistryOwner(owner)
        v.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        v.setContent { MaterialTheme(colorScheme = darkColorScheme()) { content() } }
        return v
    }

    private fun lp(w: Int, h: Int, touchable: Boolean): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        if (!touchable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        return WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
        }
    }

    private fun addView(v: View, p: WindowManager.LayoutParams): Boolean =
        try { wm.addView(v, p); true } catch (e: Exception) { false }

    private fun removeView(v: ComposeView?) {
        if (v == null) return
        try { v.disposeComposition() } catch (e: Exception) { }
        try { wm.removeViewImmediate(v) } catch (e: Exception) { }
    }

    private fun showOverlay() {
        val (w, h) = screenSize()
        applySize(w, h)
        val world = vm.world
        world.plats = emptyMap()
        vm.updateHomeVisible(true)
        val ev = makeCompose {
            Canvas(Modifier.fillMaxSize()) {
                val t = world.tick
                if (t >= 0L) {
                    try { drawWorld(world, drawBodies = false) } catch (e: Exception) { world.lastError = e }
                }
            }
        }
        // an alpha of at most 0.8 keeps this click-through layer from blocking touches on Android 12+
        val p = lp(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, false).also { it.alpha = 0.8f }
        if (addView(ev, p)) effectsView = ev
        lastFrameNs = 0L
        lastIds = ""
        Choreographer.getInstance().postFrameCallback(frameCb)
    }

    private fun hideOverlay() {
        Choreographer.getInstance().removeFrameCallback(frameCb)
        removeView(effectsView); effectsView = null
        for (v in buddyViews.values) removeView(v)
        buddyViews.clear(); buddyLp.clear()
        removeView(hudView); hudView = null
        removeView(menuView); menuView = null
        vm.updateHomeVisible(false)
    }

    private fun step(dt: Float) {
        val world = vm.world
        val ids = vm.settings.activeIds()
        val key = ids.joinToString(",")
        if (key != lastIds) { lastIds = key; world.syncActive(ids) }
        world.update(dt)
        val err = world.lastError
        if (err != null) { world.lastError = null; throw IllegalStateException("draw error", err) }
        syncBuddyWindows()
        syncHud()
        syncMenu()
        syncChat()
    }

    private fun syncBuddyWindows() {
        val world = vm.world
        val live = world.real
        val liveIds = live.map { it.profile.id }.toSet()
        for (id in buddyViews.keys.toList()) {
            if (id !in liveIds) { removeView(buddyViews.remove(id)); buddyLp.remove(id) }
        }
        val slop = ViewConfiguration.get(this).scaledTouchSlop.toFloat()
        for (sim in live) {
            val id = sim.profile.id
            val s = sim.sizePx(world.basePx)
            val ww = (s * 1.2f).toInt().coerceAtLeast(40)
            val hh = (s * 1.18f).toInt().coerceAtLeast(40)
            val x = (sim.x - ww / 2f).toInt()
            val y = (sim.y - 1.1f * s).toInt()
            val existing = buddyLp[id]
            if (existing == null) {
                val p = lp(ww, hh, true).also { it.x = x; it.y = y }
                val v = makeCompose { BuddyCanvas(world, sim) }
                v.setOnTouchListener(BuddyTouch(vm, sim, handler, slop))
                if (addView(v, p)) { buddyViews[id] = v; buddyLp[id] = p }
            } else if (existing.x != x || existing.y != y || existing.width != ww || existing.height != hh) {
                existing.x = x; existing.y = y; existing.width = ww; existing.height = hh
                try { wm.updateViewLayout(buddyViews[id], existing) } catch (e: Exception) { }
            }
        }
    }

    private fun syncHud() {
        val show = vm.world.rocket != null
        if (show && hudView == null) {
            val p = lp(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, true).also {
                it.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                it.y = (56f * density).toInt()
            }
            val v = makeCompose { RocketHudCard(vm) }
            if (addView(v, p)) hudView = v
        } else if (!show && hudView != null) {
            removeView(hudView); hudView = null
        }
    }

    private fun syncMenu() {
        val show = vm.menuTarget != null
        if (show && menuView == null) {
            val p = lp(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT, true).also {
                it.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                it.y = (24f * density).toInt()
            }
            val v = makeCompose { ActionMenuCard(vm) }
            if (addView(v, p)) menuView = v
        } else if (!show && menuView != null) {
            removeView(menuView); menuView = null
        }
    }

    private fun syncChat() {
        if (vm.chatTarget != null && !chatLaunched) {
            chatLaunched = true
            try {
                startActivity(
                    Intent(this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                )
            } catch (e: Exception) { vm.chatTarget = null }
        } else if (vm.chatTarget == null) chatLaunched = false
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Living Buddy", NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(
            this, 1, Intent(this, BuddyService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.star_on)
            .setContentTitle("Living Buddy")
            .setContentText("Your buddies live on the home screen")
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .setOngoing(true)
            .build()
    }
}
