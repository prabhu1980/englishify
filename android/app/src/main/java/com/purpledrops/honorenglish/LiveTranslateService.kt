package com.purpledrops.honorenglish

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.FrameLayout
import android.widget.TextView
import android.text.StaticLayout
import android.text.TextPaint
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions

/**
 * Safety net that works with or without Shizuku:
 *  - Text layer: finds Chinese in every window's text and covers it with a solid English label.
 *  - Picture layer: reads Chinese drawn inside pictures, graphics and video subtitles with
 *    on-device OCR (ML Kit) and covers it the same way.
 * App icons and launcher glyphs are never covered. Overlay fills sample the real surface
 * colour from the latest screenshot when one is available.
 * New text is hidden at once ("…") and filled in when translated.
 */
class LiveTranslateService : AccessibilityService() {
    data class Lbl(val rect: Rect, val text: String, val pkg: String)
    private data class Item(val rect: Rect, val zh: String, val bg: Int = 0, val fg: Int = 0)

    private val main = Handler(Looper.getMainLooper())
    private lateinit var bg: Handler
    private lateinit var prefs: Prefs
    private var wm: WindowManager? = null
    private var overlay: FrameLayout? = null
    private val pool = ArrayList<TextView>()
    @Volatile private var pending = false

    // Main-thread state
    private var textItems: List<Item> = emptyList()
    private var ocrItems: List<Item> = emptyList()
    private var iconBoxes: List<Box> = emptyList()
    private var launcherOnScreen = false

    // Picture layer
    private val recognizer by lazy { TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build()) }
    private var ocrBusy = false
    private var ocrQueued = false
    private var lastOcr = 0L
    private val ocrRun = Runnable { ocrQueued = false; runOcr() }

    override fun onServiceConnected() {
        prefs = Prefs(this)
        bg = Handler(HandlerThread("scan").apply { start() }.looper)
        serviceInfo = serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or
                AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        }
        addOverlay()
        instance = this
        schedule(0)
        scheduleOcr(1500, reset = true)
    }

    private fun addOverlay() {
        val w = getSystemService(WindowManager::class.java)
        val f = FrameLayout(this)
        f.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            setFitInsetsTypes(0)
        }
        try { w.addView(f, lp); overlay = f; wm = w } catch (_: Exception) {}
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e == null) return
        if (!prefs.liveLayer) { main.post { textItems = emptyList(); ocrItems = emptyList(); renderAll() }; return }
        val moved = e.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED ||
            e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            e.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        schedule(if (moved) 16 else 40)
        if (moved) {
            // Picture labels would drift when content moves: drop them and read again once it settles.
            main.post { if (ocrItems.isNotEmpty()) { ocrItems = emptyList(); renderAll() } }
            scheduleOcr(700, reset = true)
        } else if (e.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            scheduleOcr(900, reset = false)
        }
    }

    fun refresh() { schedule(0); scheduleOcr(300, reset = true) }

    private fun schedule(delay: Long) {
        if (!::bg.isInitialized || pending) return
        pending = true
        bg.postDelayed({ pending = false; scan() }, delay)
    }

    // ---------------- Text layer ----------------
    private fun scan() {
        if (!prefs.liveLayer) return
        val out = ArrayList<Lbl>()
        val icons = ArrayList<Box>()
        var launcher = false
        val ws = try { windows } catch (_: Exception) { emptyList<AccessibilityWindowInfo>() }
        for (w in ws) {
            if (w.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue
            val r = try { w.root } catch (_: Exception) { null } ?: continue
            val pkg = r.packageName?.toString().orEmpty()
            if (IconGuard.isLauncherPackage(pkg)) launcher = true
            walk(r, out, icons, pkg, 0)
        }
        if (ws.isEmpty()) rootInActiveWindow?.let {
            val pkg = it.packageName?.toString().orEmpty()
            if (IconGuard.isLauncherPackage(pkg)) launcher = true
            walk(it, out, icons, pkg, 0)
        }

        val items = out.map { Item(it.rect, it.text) }
        main.post {
            textItems = items
            iconBoxes = icons
            launcherOnScreen = launcher
            renderAll()
        }
        for (l in out) if (Tr.cached(l.text) == null) Tr.translateAsync(l.text) { if (it != null) schedule(10) }
        out.map { it.pkg }.distinct().forEach { LogStore.noteThrottled(this, it, LogStore.SCREEN, "Covered Chinese text on screen with English") }
    }

    private fun walk(n: AccessibilityNodeInfo, out: MutableList<Lbl>, icons: MutableList<Box>, pkg: String, depth: Int) {
        if (depth > 80 || !n.isVisibleToUser) return
        if (pkg == packageName) return
        val r = Rect(); n.getBoundsInScreen(r)
        val hint = NodeHint(
            className = n.className?.toString().orEmpty(),
            text = n.text?.toString(),
            contentDescription = n.contentDescription?.toString(),
            viewId = n.viewIdResourceName,
            clickable = n.isClickable,
            childCount = n.childCount,
            bounds = Box(r.left, r.top, r.right, r.bottom),
            pkg = pkg,
            password = n.isPassword,
            editableFocused = n.isEditable && n.isFocused,
        )
        if (IconGuard.isIconNode(hint) && r.width() > 3 && r.height() > 3) icons += hint.bounds
        val cover = IconGuard.coverText(hint)
        if (cover != null) out += Lbl(Rect(r), cover, pkg)
        for (i in 0 until n.childCount) {
            val ch = try { n.getChild(i) } catch (_: Exception) { null } ?: continue
            walk(ch, out, icons, pkg, depth + 1)
        }
    }

    // ---------------- Picture layer (OCR) ----------------
    private fun scheduleOcr(delay: Long, reset: Boolean) {
        if (!::prefs.isInitialized || !prefs.imageOcr || !prefs.liveLayer) return
        if (reset) { main.removeCallbacks(ocrRun); ocrQueued = false }
        if (ocrQueued) return
        ocrQueued = true
        main.postDelayed(ocrRun, delay)
    }

    private fun runOcr() {
        if (!prefs.imageOcr || !prefs.liveLayer || !Tr.ready) return
        if (ocrBusy) { scheduleOcr(400, reset = false); return }
        val now = SystemClock.uptimeMillis()
        if (now - lastOcr < 1100) { scheduleOcr(1100 - (now - lastOcr), reset = false); return }
        lastOcr = now
        ocrBusy = true
        try {
            val ws = try { windows } catch (_: Exception) { emptyList<AccessibilityWindowInfo>() }
            val target = ws.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isActive }
                ?: ws.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            val pkg = try { target?.root?.packageName?.toString() } catch (_: Exception) { null }
            if (pkg == packageName) { ocrBusy = false; return }
            if (Build.VERSION.SDK_INT >= 34 && target != null) {
                // Captures only that app's window, so our own labels are never read back.
                val b = Rect(); target.getBoundsInScreen(b)
                takeScreenshotOfWindow(target.id, mainExecutor, shotCallback(b.left, b.top, pkg.orEmpty(), exact = true))
            } else {
                takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, shotCallback(0, 0, pkg.orEmpty(), exact = false))
            }
        } catch (_: Throwable) { ocrBusy = false }
    }

    private fun shotCallback(dx: Int, dy: Int, pkg: String, exact: Boolean) = object : TakeScreenshotCallback {
        override fun onSuccess(r: ScreenshotResult) {
            val bmp = try {
                val hb = r.hardwareBuffer
                val w = Bitmap.wrapHardwareBuffer(hb, r.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                hb.close(); w
            } catch (_: Throwable) { null }
            if (bmp == null) { ocrBusy = false; return }
            val grid = BitmapGrid(bmp)
            recognizer.process(InputImage.fromBitmap(bmp, 0))
                .addOnSuccessListener { text ->
                    val found = ArrayList<Item>()
                    val launcher = launcherOnScreen || IconGuard.isLauncherPackage(pkg)
                    val icons = iconBoxes
                    val minSide = minOf(bmp.width, bmp.height)
                    for (block in text.textBlocks) for (line in block.lines) {
                        val box = line.boundingBox ?: continue
                        val rect = Rect(box.left + dx, box.top + dy, box.right + dx, box.bottom + dy)
                        val hit = OcrHit(line.text, Box(rect.left, rect.top, rect.right, rect.bottom), line.confidence)
                        if (!IconGuard.keepOcr(hit, launcher, icons, minSide)) continue
                        if (textItems.any { overlapMostly(it.rect, rect) }) continue // already covered by the text layer
                        found += styled(rect, line.text, grid, dx, dy)
                    }
                    ocrItems = if (exact) found else (ocrItems.filter { old -> found.none { Rect.intersects(it.rect, old.rect) } } + found).takeLast(120)
                    textItems = textItems.map { styled(it.rect, it.zh, grid, dx, dy) }
                    renderAll()
                    for (it in found) if (Tr.cached(it.zh) == null) Tr.translateAsync(it.zh) { en -> if (en != null) main.post { renderAll() } }
                    if (found.isNotEmpty() && pkg.isNotEmpty())
                        LogStore.noteThrottled(this@LiveTranslateService, pkg, LogStore.IMAGE, "Translated Chinese inside pictures or video")
                }
                .addOnCompleteListener { bmp.recycle(); ocrBusy = false }
        }
        override fun onFailure(errorCode: Int) { ocrBusy = false } // e.g. protected (secure) screens
    }

    private fun styled(rect: Rect, zh: String, grid: PixelGrid, dx: Int, dy: Int): Item {
        val local = Box(rect.left - dx, rect.top - dy, rect.right - dx, rect.bottom - dy)
        val sampled = OverlayPaint.sampleBackground(grid, local)
        return if (sampled == null) Item(rect, zh) else {
            val style = OverlayPaint.styleFor(sampled)
            Item(rect, zh, style.background, style.foreground)
        }
    }

    private fun overlapMostly(a: Rect, b: Rect): Boolean {
        val i = Rect()
        if (!i.setIntersect(a, b)) return false
        val area = (b.width() * b.height()).coerceAtLeast(1)
        return i.width() * i.height() > area / 2
    }

    // ---------------- Drawing ----------------
    private fun night() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private fun makeLabel(): TextView {
        val d = resources.displayMetrics.density
        return TextView(this).apply {
            background = GradientDrawable().apply { cornerRadius = 6 * d }
            setPadding((4 * d).toInt(), 0, (4 * d).toInt(), 0)
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            includeFontPadding = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = FrameLayout.LayoutParams(1, 1)
        }
    }

    private fun fittedLabelSize(view: TextView, text: String, rect: Rect): Int? {
        val metrics = resources.displayMetrics
        val width = rect.width() - view.compoundPaddingLeft - view.compoundPaddingRight
        val height = rect.height() - view.compoundPaddingTop - view.compoundPaddingBottom
        val minPx = kotlin.math.ceil(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10f, metrics)).toInt()
        val maxSp = (rect.height() / metrics.density * 0.58f).coerceIn(10f, 18f)
        val maxPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, maxSp, metrics).toInt().coerceAtLeast(minPx)
        val paint = TextPaint(view.paint)
        return OverlayLabelFit.largest(minPx, maxPx, width, height) { px ->
            paint.textSize = px.toFloat()
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setIncludePad(view.includeFontPadding)
                .setBreakStrategy(view.breakStrategy)
                .setHyphenationFrequency(view.hyphenationFrequency)
                .build()
            layout.height <= height && (0 until layout.lineCount).all { layout.getLineWidth(it) <= width }
        }
    }

    fun refreshFromSettings() {
        main.post {
            textItems = emptyList()
            ocrItems = emptyList()
            renderAll()
            if (prefs.liveLayer) {
                schedule(0)
                scheduleOcr(900, reset = true)
            }
        }
    }

    private fun renderAll() {
        val f = overlay ?: return
        if (!prefs.liveLayer) {
            pool.forEach { it.visibility = View.GONE }
            return
        }
        val items = textItems + ocrItems
        val loc = IntArray(2); f.getLocationOnScreen(loc)
        val fallback = OverlayPaint.themeFallback(night())
        val d = resources.displayMetrics.density
        while (pool.size < items.size) pool += makeLabel().also { f.addView(it) }
        items.forEachIndexed { i, it ->
            val tv = pool[i]
            val en = Tr.cached(it.zh)
            val px = en?.takeIf { it.isNotBlank() }?.let { text -> fittedLabelSize(tv, text, it.rect) }
            if (en == null || px == null) {
                tv.visibility = View.GONE // Keep the source visible rather than cover it with clipped text.
                return@forEachIndexed
            }
            val bgc = if (it.bg != 0) it.bg else fallback.background
            val fgc = if (it.fg != 0) it.fg else fallback.foreground
            val radius = (it.rect.height() * 0.22f).coerceIn(4 * d, 10 * d)
            (tv.background as GradientDrawable).apply { setColor(bgc); cornerRadius = radius }
            tv.setTextColor(fgc)
            tv.text = en
            tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, px.toFloat())
            val lp = tv.layoutParams as FrameLayout.LayoutParams
            lp.width = it.rect.width(); lp.height = it.rect.height()
            lp.leftMargin = it.rect.left - loc[0]; lp.topMargin = it.rect.top - loc[1]
            tv.layoutParams = lp
            tv.visibility = View.VISIBLE
        }
        for (i in items.size until pool.size) pool[i].visibility = View.GONE
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        main.removeCallbacks(ocrRun)
        try { overlay?.let { wm?.removeView(it) } } catch (_: Exception) {}
        try { recognizer.close() } catch (_: Exception) {}
        super.onDestroy()
    }

    companion object { @Volatile var instance: LiveTranslateService? = null }
}

private class BitmapGrid(private val bmp: Bitmap) : PixelGrid {
    override val width: Int get() = bmp.width
    override val height: Int get() = bmp.height
    override fun argb(x: Int, y: Int): Int = bmp.getPixel(x, y)
}
