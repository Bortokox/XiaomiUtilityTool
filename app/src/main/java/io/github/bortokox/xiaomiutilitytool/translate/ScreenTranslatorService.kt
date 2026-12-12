package io.github.bortokox.xiaomiutilitytool.translate

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import io.github.bortokox.xiaomiutilitytool.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/**
 * On-screen translator. Shows a floating button; tapping it reads the text of the windows on
 * screen through the accessibility API, translates the Chinese parts and draws the
 * translations on top of the original text. Tap anywhere to close. Nothing in the
 * translated app is changed.
 */
class ScreenTranslatorService : AccessibilityService() {

    companion object {
        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running
        private var instance: ScreenTranslatorService? = null

        private fun prefs(c: Context) = c.getSharedPreferences("translate", Context.MODE_PRIVATE)
        fun bubbleEnabled(c: Context) = prefs(c).getBoolean("bubble", true)
        fun setBubbleEnabled(c: Context, on: Boolean) {
            prefs(c).edit().putBoolean("bubble", on).apply()
            instance?.updateBubble()
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var wm: WindowManager
    private var bubble: View? = null
    private var bubbleLabel: TextView? = null
    private var bubbleProgress: ProgressBar? = null
    private var overlay: FrameLayout? = null
    private var job: Job? = null
    private var overlayPackage: CharSequence? = null

    override fun onServiceConnected() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        instance = this
        _running.value = true
        updateBubble()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Close the translation when the user switches to another app.
        if (overlay != null && event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.packageName != null && event.packageName != overlayPackage && event.packageName != packageName &&
            event.packageName != "com.android.systemui"
        ) hideOverlay()
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        cleanup()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    private fun cleanup() {
        hideOverlay()
        removeBubble()
        scope.cancel()
        if (instance === this) instance = null
        _running.value = false
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun params(w: Int, h: Int, flags: Int) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, flags, PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }

    // ------------------------------------------------------------------ floating button

    fun updateBubble() {
        if (!::wm.isInitialized) return
        if (bubbleEnabled(this)) showBubble() else removeBubble()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showBubble() {
        if (bubble != null) return
        val size = dp(48)
        val label = TextView(this).apply {
            text = getString(R.string.tr_bubble)
            setTextColor(Color.WHITE)
            textSize = 15f
            gravity = Gravity.CENTER
        }
        val progress = ProgressBar(this).apply { visibility = View.GONE }
        val root = FrameLayout(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xE01565C0.toInt()) }
            elevation = dp(6).toFloat()
            addView(label, FrameLayout.LayoutParams(size, size))
            addView(progress, FrameLayout.LayoutParams(size, size).apply { gravity = Gravity.CENTER })
            contentDescription = getString(R.string.tr_bubble_cd)
        }
        val p = params(size, size, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        val sp = prefs(this)
        val dm = resources.displayMetrics
        p.x = sp.getInt("bubble_x", dm.widthPixels - size - dp(8))
        p.y = sp.getInt("bubble_y", dm.heightPixels / 3)

        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        root.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = p.x; startY = p.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (moved || abs(dx) > dp(6) || abs(dy) > dp(6)) {
                        moved = true
                        p.x = (startX + dx).toInt(); p.y = (startY + dy).toInt()
                        runCatching { wm.updateViewLayout(v, p) }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) sp.edit().putInt("bubble_x", p.x).putInt("bubble_y", p.y).apply()
                    else onBubbleTap()
                }
            }
            true
        }
        runCatching { wm.addView(root, p) }.onSuccess {
            bubble = root; bubbleLabel = label; bubbleProgress = progress
        }
    }

    private fun removeBubble() {
        bubble?.let { runCatching { wm.removeView(it) } }
        bubble = null; bubbleLabel = null; bubbleProgress = null
    }

    /** Keeps the floating button above the translation layer. */
    private fun raiseBubble() {
        val b = bubble ?: return
        val lp = b.layoutParams as WindowManager.LayoutParams
        runCatching { wm.removeView(b); wm.addView(b, lp) }
    }

    private fun setBusy(busy: Boolean) {
        bubbleLabel?.visibility = if (busy) View.GONE else View.VISIBLE
        bubbleProgress?.visibility = if (busy) View.VISIBLE else View.GONE
    }

    private fun onBubbleTap() {
        if (overlay != null || job?.isActive == true) {
            job?.cancel(); setBusy(false); hideOverlay()
        } else {
            translateScreen()
        }
    }

    // ------------------------------------------------------------------ translation

    private class Item(val text: String, val bounds: Rect)

    /** Reads the screen and shows the translation. Public so it can be bound to other triggers later. */
    fun translateScreen() {
        val items = collect()
        if (items.isEmpty()) {
            toast(R.string.tr_nothing_found)
            return
        }
        setBusy(true)
        job = scope.launch {
            val ready = runCatching { TranslationEngine.modelReady() }.getOrDefault(false)
            if (!ready) toast(R.string.tr_downloading_model)
            val result = runCatching { TranslationEngine.translateTexts(items.map { it.text }) }
            setBusy(false)
            result.onSuccess { tr ->
                val shown = items.zip(tr).mapNotNull { (it, t) -> t?.let { s -> Item(s, it.bounds) } }
                if (shown.isEmpty()) toast(R.string.tr_nothing_found) else showOverlay(shown)
            }.onFailure {
                Toast.makeText(this@ScreenTranslatorService, getString(R.string.tr_failed, it.message ?: it.toString()), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun collect(): List<Item> {
        val roots = runCatching {
            windows.filter { it.type != AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }.mapNotNull { it.root }
        }.getOrDefault(emptyList()).ifEmpty { listOfNotNull(rootInActiveWindow) }
        overlayPackage = rootInActiveWindow?.packageName
        val dm = resources.displayMetrics
        val screen = Rect(0, 0, dm.widthPixels, dm.heightPixels)
        val out = ArrayList<Item>()
        val seen = HashSet<String>()
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (out.size >= 400 || depth > 60) return
            if (n.packageName == packageName) return
            val text = n.text?.toString() ?: n.contentDescription?.toString()?.takeIf { n.childCount == 0 }
            if (text != null && Cjk.has(text) && n.isVisibleToUser) {
                val r = Rect().also { n.getBoundsInScreen(it) }
                if (r.width() > 0 && r.height() > 0 && Rect.intersects(r, screen) && seen.add("$text@$r")) out += Item(text, r)
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1) }
        }
        roots.forEach { walk(it, 0) }
        return out
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showOverlay(items: List<Item>) {
        hideOverlay()
        val root = FrameLayout(this).apply {
            setBackgroundColor(0x22000000)
            setOnClickListener { hideOverlay() }
        }
        val p = params(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        )
        runCatching { wm.addView(root, p) }.onFailure { return }
        overlay = root
        raiseBubble()
        // Place the boxes once we know where the layer really starts on screen.
        root.post {
            val loc = IntArray(2).also { root.getLocationOnScreen(it) }
            val minH = dp(20)
            items.forEach { item ->
                val r = item.bounds
                val tv = TextView(this).apply {
                    text = item.text
                    setTextColor(Color.BLACK)
                    background = GradientDrawable().apply { cornerRadius = dp(4).toFloat(); setColor(0xF2FFF8C4.toInt()) }
                    setPadding(dp(3), 0, dp(3), 0)
                    gravity = Gravity.CENTER_VERTICAL
                    setAutoSizeTextTypeUniformWithConfiguration(7, 18, 1, TypedValue.COMPLEX_UNIT_SP)
                    setOnClickListener { hideOverlay() }
                }
                val lp = FrameLayout.LayoutParams(max(r.width(), dp(40)), max(r.height(), minH)).apply {
                    leftMargin = r.left - loc[0]
                    topMargin = r.top - loc[1]
                }
                root.addView(tv, lp)
            }
        }
    }

    private fun hideOverlay() {
        overlay?.let { runCatching { wm.removeView(it) } }
        overlay = null
    }

    private fun toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_SHORT).show()
}
