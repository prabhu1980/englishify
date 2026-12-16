package com.purpledrops.honorenglish

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.FrameLayout
import android.widget.TextView

/**
 * Safety net: finds any Chinese text still on screen (every window: apps, status bar,
 * notifications, dialogs, assistant, keyboard when it exposes text) and covers it with
 * a solid English label. Unknown text is hidden at once and filled in when translated.
 */
class LiveTranslateService : AccessibilityService() {
    data class Lbl(val rect: Rect, val text: String, val pkg: String)

    private val main = Handler(Looper.getMainLooper())
    private lateinit var bg: Handler
    private lateinit var prefs: Prefs
    private var wm: WindowManager? = null
    private var overlay: FrameLayout? = null
    private val pool = ArrayList<TextView>()
    @Volatile private var pending = false
    private var speaker: Speaker? = null
    private val spoken = LinkedHashSet<String>()
    private var speakJob: Runnable? = null

    override fun onServiceConnected() {
        prefs = Prefs(this)
        bg = Handler(HandlerThread("scan").apply { start() }.looper)
        serviceInfo = serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or
                AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        }
        addOverlay()
        speaker = Speaker(this)
        instance = this
        EnglishService.start(this)
        schedule(0)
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
        if (!prefs.liveLayer) { main.post { hideAll() }; return }
        val fast = e.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED ||
            e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            e.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        schedule(if (fast) 16 else 40)
    }

    fun refresh() = schedule(0)

    private fun schedule(delay: Long) {
        if (!::bg.isInitialized || pending) return
        pending = true
        bg.postDelayed({ pending = false; scan() }, delay)
    }

    private fun scan() {
        if (!prefs.liveLayer) { main.post { hideAll() }; return }
        val out = ArrayList<Lbl>()
        val ws = try { windows } catch (_: Exception) { emptyList<AccessibilityWindowInfo>() }
        for (w in ws) {
            if (w.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue
            val r = try { w.root } catch (_: Exception) { null } ?: continue
            walk(r, out, r.packageName?.toString().orEmpty(), 0)
        }
        if (ws.isEmpty()) rootInActiveWindow?.let { walk(it, out, it.packageName?.toString().orEmpty(), 0) }

        val items = out.map { it to Tr.cached(it.text) }
        main.post { render(items) }
        for (l in out) if (Tr.cached(l.text) == null) Tr.translateAsync(l.text) { if (it != null) schedule(10) }
        maybeSpeak(items)
    }

    private fun walk(n: AccessibilityNodeInfo, out: MutableList<Lbl>, pkg: String, depth: Int) {
        if (depth > 80 || !n.isVisibleToUser) return
        if (pkg == packageName) return
        val t = n.text ?: if (n.childCount == 0 && n.className?.contains("Text") == true) n.contentDescription else null
        if (t != null && !n.isPassword && !(n.isEditable && n.isFocused) && Tr.hasHan(t)) {
            val r = Rect(); n.getBoundsInScreen(r)
            if (r.width() > 3 && r.height() > 3) out += Lbl(r, t.toString(), pkg)
        }
        for (i in 0 until n.childCount) {
            val ch = try { n.getChild(i) } catch (_: Exception) { null } ?: continue
            walk(ch, out, pkg, depth + 1)
        }
    }

    private fun night() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private fun makeLabel(): TextView {
        val d = resources.displayMetrics.density
        return TextView(this).apply {
            background = GradientDrawable().apply { cornerRadius = 4 * d }
            setPadding((3 * d).toInt(), 0, (3 * d).toInt(), 0)
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            includeFontPadding = false
            setAutoSizeTextTypeUniformWithConfiguration(6, 18, 1, TypedValue.COMPLEX_UNIT_SP)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = FrameLayout.LayoutParams(1, 1)
        }
    }

    private fun render(items: List<Pair<Lbl, String?>>) {
        val f = overlay ?: return
        val loc = IntArray(2); f.getLocationOnScreen(loc)
        val dark = night()
        val bgc = if (dark) 0xFF1F1F23.toInt() else 0xFFFFFFFF.toInt()
        val fgc = if (dark) 0xFFF2F2F5.toInt() else 0xFF15161A.toInt()
        while (pool.size < items.size) pool += makeLabel().also { f.addView(it) }
        items.forEachIndexed { i, (l, en) ->
            val tv = pool[i]
            (tv.background as GradientDrawable).setColor(bgc)
            tv.setTextColor(fgc)
            tv.text = en ?: "…"
            val lp = tv.layoutParams as FrameLayout.LayoutParams
            lp.width = l.rect.width(); lp.height = l.rect.height()
            lp.leftMargin = l.rect.left - loc[0]; lp.topMargin = l.rect.top - loc[1]
            tv.layoutParams = lp
            tv.visibility = View.VISIBLE
        }
        for (i in items.size until pool.size) pool[i].visibility = View.GONE
    }

    private fun hideAll() { pool.forEach { it.visibility = View.GONE } }

    /** Reads new assistant answers (or all new text, if chosen) aloud in English, once each. */
    private fun maybeSpeak(items: List<Pair<Lbl, String?>>) {
        val all = prefs.speakAll
        if (!all && !prefs.speakAssistant) return
        val fresh = items.filter { (l, en) -> en != null && (all || Assistants.isAssistant(l.pkg)) && l.text !in spoken }
            .sortedBy { it.first.rect.top }
        if (fresh.isEmpty()) return
        val text = fresh.joinToString(". ") { it.second!! }
        main.post {
            speakJob?.let { main.removeCallbacks(it) }
            val job = Runnable {
                fresh.forEach { spoken += it.first.text }
                while (spoken.size > 400) spoken.remove(spoken.first())
                speaker?.speak(text, prefs.quietAssistant)
            }
            speakJob = job
            main.postDelayed(job, 900)
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        try { overlay?.let { wm?.removeView(it) } } catch (_: Exception) {}
        speaker?.shutdown()
        super.onDestroy()
    }

    companion object { @Volatile var instance: LiveTranslateService? = null }
}
