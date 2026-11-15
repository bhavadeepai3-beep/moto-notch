package com.motonotch

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.VibratorManager
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import kotlin.math.abs
import kotlin.math.max

class NotchService : AccessibilityService() {

    companion object {
        @Volatile var instance: NotchService? = null
        val TIMER_PRESETS_MIN = listOf(1, 5, 10, 15, 30)
    }

    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private val main = Handler(Looper.getMainLooper())

    private var zone: ZoneView? = null
    private var pill: PillView? = null
    private var currentPkg = ""

    // Pill state
    private var tempBuilder: (() -> PillContent)? = null
    private val tempEnd = Runnable {
        tempBuilder = null
        render()
    }

    // Timer state
    private var timerEnd = 0L
    private var timerRinging = false
    private var ringtone: Ringtone? = null
    private val ticker = object : Runnable {
        override fun run() {
            if (timerEnd == 0L) return
            if (SystemClock.elapsedRealtime() >= timerEnd) timerFinished() else {
                render()
                main.postDelayed(this, 1000)
            }
        }
    }
    private val autoStopRing = Runnable { stopRing() }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        main.post { layoutOverlays() }
    }

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            if (i?.action == Intent.ACTION_POWER_DISCONNECTED) showBattery()
        }
    }

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { captureClip() }

    override fun onServiceConnected() {
        instance = this
        prefs = Prefs(this)
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        zone = ZoneView(this, { g -> prefs.action(g).type != ActionType.NONE }, { g -> handleGesture(g) })
        pill = PillView(this)
        layoutOverlays()

        prefs.sp.registerOnSharedPreferenceChangeListener(prefListener)
        registerReceiver(powerReceiver, IntentFilter(Intent.ACTION_POWER_DISCONNECTED), Context.RECEIVER_NOT_EXPORTED)
        getSystemService(ClipboardManager::class.java).addPrimaryClipChangedListener(clipListener)
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName || pkg == "com.android.systemui") return
        currentPkg = pkg
        applyVisibility()
    }

    override fun onInterrupt() {}

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        main.post { layoutOverlays() }
    }

    override fun onDestroy() {
        instance = null
        try { prefs.sp.unregisterOnSharedPreferenceChangeListener(prefListener) } catch (_: Exception) {}
        try { unregisterReceiver(powerReceiver) } catch (_: Exception) {}
        try { getSystemService(ClipboardManager::class.java).removePrimaryClipChangedListener(clipListener) } catch (_: Exception) {}
        main.removeCallbacksAndMessages(null)
        stopRing()
        zone?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        pill?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        zone = null
        pill = null
        super.onDestroy()
    }

    // ---------- Overlay layout ----------

    private fun notchRect(): Rect {
        val dm = resources.displayMetrics
        val d = dm.density
        val cut = try {
            wm.currentWindowMetrics.windowInsets.displayCutout?.boundingRects
                ?.filter { it.top <= 1 }
                ?.minByOrNull { abs(it.centerX() - dm.widthPixels / 2) }
        } catch (e: Exception) {
            null
        }
        return cut ?: Rect(
            (dm.widthPixels / 2 - 60 * d).toInt(), 0,
            (dm.widthPixels / 2 + 60 * d).toInt(), (36 * d).toInt()
        )
    }

    private fun baseParams(w: Int, h: Int): WindowManager.LayoutParams {
        val lp = WindowManager.LayoutParams(
            w, h,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        return lp
    }

    private fun layoutOverlays() {
        val z = zone ?: return
        val p = pill ?: return
        val d = resources.displayMetrics.density
        val r = notchRect()
        val padding = (8 * d).toInt()
        val minSize = (24 * d).toInt()
        val w = max(minSize, r.width() + padding * 2 + (prefs.widthAdj * d).toInt())
        val h = max(minSize, r.height() + (prefs.heightAdj * d).toInt())

        val zp = baseParams(w, h)
        zp.gravity = Gravity.TOP or Gravity.START
        zp.x = r.centerX() - w / 2 + (prefs.xOff * d).toInt()
        zp.y = r.top + (prefs.yOff * d).toInt()

        val pp = baseParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT)
        pp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        pp.x = r.centerX() - resources.displayMetrics.widthPixels / 2 + (prefs.xOff * d).toInt()
        pp.y = r.top + (prefs.yOff * d).toInt()
        p.minimumHeight = h
        p.minimumWidth = w

        z.setOutline(prefs.showOutline)
        try {
            if (z.parent == null) wm.addView(z, zp) else wm.updateViewLayout(z, zp)
            if (p.parent == null) wm.addView(p, pp) else wm.updateViewLayout(p, pp)
        } catch (e: Exception) {
            // Overlay could not be added; nothing else to do.
        }
        applyVisibility()
    }

    private fun applyVisibility() {
        zone?.visibility = if (currentPkg in prefs.blocked) View.GONE else View.VISIBLE
    }

    // ---------- Gestures ----------

    private fun handleGesture(g: Gesture) {
        val a = prefs.action(g)
        if (a.type == ActionType.NONE) return
        vibrate(15)
        try {
            ActionRunner.run(this, a)
        } catch (e: Exception) {
            showTemp(2500) { PillContent("Action failed") }
        }
    }

    private fun vibrate(ms: Long) {
        try {
            getSystemService(VibratorManager::class.java).defaultVibrator
                .vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {}
    }

    // ---------- Pill ----------

    private fun showTemp(ms: Long, builder: () -> PillContent) {
        tempBuilder = builder
        main.removeCallbacks(tempEnd)
        main.postDelayed(tempEnd, ms)
        render()
    }

    private fun render() {
        val content = tempBuilder?.invoke() ?: timerContent()
        if (content == null) pill?.hide() else pill?.show(content)
    }

    fun showBattery() {
        val pct = getSystemService(BatteryManager::class.java)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        main.post { showTemp(3000) { PillContent("Battery $pct%") } }
    }

    fun showMusic() {
        main.post {
            showTemp(6000) {
                val c = MediaState.controller
                if (c == null) {
                    PillContent("No music playing")
                } else {
                    val title = MediaState.title().ifBlank { "Unknown track" }
                    val artist = MediaState.artist()
                    val text = if (artist.isBlank()) title else "$title - $artist"
                    PillContent(
                        text,
                        listOf(
                            "⏮" to { c.transportControls.skipToPrevious(); extendTemp() },
                            (if (MediaState.playing()) "⏸" else "▶") to {
                                if (MediaState.playing()) c.transportControls.pause() else c.transportControls.play()
                                main.postDelayed({ render() }, 250)
                                extendTemp()
                            },
                            "⏭" to { c.transportControls.skipToNext(); extendTemp() }
                        )
                    )
                }
            }
        }
    }

    private fun extendTemp() {
        main.removeCallbacks(tempEnd)
        main.postDelayed(tempEnd, 6000)
        main.postDelayed({ render() }, 400)
    }

    fun showTimerTiles() {
        main.post {
            showTemp(8000) {
                PillContent(
                    "Timer",
                    TIMER_PRESETS_MIN.map { m -> "${m}m" to { startTimer(m) } }
                )
            }
        }
    }

    // ---------- Timer ----------

    private fun startTimer(minutes: Int) {
        stopRing()
        timerEnd = SystemClock.elapsedRealtime() + minutes * 60_000L
        tempBuilder = null
        main.removeCallbacks(tempEnd)
        main.removeCallbacks(ticker)
        main.post(ticker)
        render()
    }

    private fun cancelTimer() {
        timerEnd = 0L
        main.removeCallbacks(ticker)
        render()
    }

    private fun timerContent(): PillContent? {
        if (timerRinging) return PillContent("Time's up", listOf("OK" to { stopRing() }))
        if (timerEnd == 0L) return null
        val rem = max(0L, (timerEnd - SystemClock.elapsedRealtime()) / 1000)
        return PillContent(String.format("%02d:%02d", rem / 60, rem % 60), listOf("✕" to { cancelTimer() }))
    }

    private fun timerFinished() {
        timerEnd = 0L
        timerRinging = true
        main.removeCallbacks(ticker)
        try {
            getSystemService(VibratorManager::class.java).defaultVibrator
                .vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 400), -1))
            ringtone = RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
            ringtone?.play()
        } catch (_: Exception) {}
        main.postDelayed(autoStopRing, 30_000)
        render()
    }

    private fun stopRing() {
        main.removeCallbacks(autoStopRing)
        try { ringtone?.stop() } catch (_: Exception) {}
        ringtone = null
        if (timerRinging) {
            timerRinging = false
            render()
        }
    }

    // ---------- Clipboard capture (best effort) ----------

    private fun captureClip() {
        try {
            val cm = getSystemService(ClipboardManager::class.java)
            val clip = cm.primaryClip ?: return
            if (clip.itemCount == 0) return
            if (clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true) return
            val item = clip.getItemAt(0)
            val uri = item.uri
            if (uri != null && clip.description.hasMimeType("image/*")) {
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null && bytes.size < 5_000_000) ClipStore.add(this, true, bytes)
            } else {
                val t = item.text?.toString()
                if (!t.isNullOrBlank()) ClipStore.add(this, false, t.toByteArray())
            }
        } catch (_: Exception) {
            // Android may refuse background clipboard access; that is expected.
        }
    }
}
