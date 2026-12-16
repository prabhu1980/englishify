package com.purpledrops.honorenglish

import android.content.Context
import org.json.JSONObject
import java.io.File

/** Persistent record of what Englishify did in the background. Stays on the phone. */
object LogStore {
    const val LOCALE = "locale"
    const val LOCALE_FAIL = "locale_fail"
    const val OVERLAY = "overlay"
    const val REBUILT = "rebuilt"
    const val SCREEN = "screen"
    const val IMAGE = "image"
    const val SYSTEM = "system"
    const val CHECKED = "checked"

    data class Entry(val ts: Long, val pkg: String, val app: String, val action: String, val detail: String)

    fun title(action: String) = when (action) {
        LOCALE -> "Switched to English"
        LOCALE_FAIL -> "Couldn't switch language"
        OVERLAY -> "English text turned on"
        REBUILT -> "Rebuilt in English"
        SCREEN -> "Covered on screen"
        IMAGE -> "Picture text translated"
        SYSTEM -> "Phone language"
        else -> "Checked"
    }

    private const val MAX = 3000
    private const val KEEP = 2000
    private var adds = 0
    private val lastNoted = HashMap<String, Long>()

    private fun file(c: Context) = File(c.filesDir, "activity.jsonl")

    private fun label(c: Context, pkg: String): String = try {
        val pm = c.packageManager
        pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString()
    } catch (_: Exception) { pkg }

    @Synchronized
    fun add(c: Context, pkg: String, action: String, detail: String) {
        try {
            val o = JSONObject().put("t", System.currentTimeMillis()).put("p", pkg)
                .put("l", label(c, pkg)).put("a", action).put("d", detail)
            file(c).appendText(o.toString() + "\n")
            if (++adds % 200 == 0) trim(c)
        } catch (_: Exception) {}
    }

    /** Screen and picture events happen constantly; record each app at most once per half hour. */
    fun noteThrottled(c: Context, pkg: String, action: String, detail: String, windowMs: Long = 30 * 60_000L) {
        val key = "$pkg|$action"
        val now = System.currentTimeMillis()
        synchronized(lastNoted) {
            val last = lastNoted[key] ?: 0L
            if (now - last < windowMs) return
            lastNoted[key] = now
        }
        add(c, pkg, action, detail)
    }

    @Synchronized
    fun read(c: Context, limit: Int = 1500): List<Entry> = try {
        val f = file(c)
        if (!f.exists()) emptyList() else f.readLines().takeLast(limit).mapNotNull { line ->
            try {
                val o = JSONObject(line)
                Entry(o.getLong("t"), o.getString("p"), o.optString("l", o.getString("p")), o.getString("a"), o.optString("d"))
            } catch (_: Exception) { null }
        }.reversed()
    } catch (_: Exception) { emptyList() }

    @Synchronized
    fun rawLines(c: Context): List<String> = try { file(c).readLines() } catch (_: Exception) { emptyList() }

    @Synchronized
    fun clear(c: Context) { try { file(c).delete() } catch (_: Exception) {}; synchronized(lastNoted) { lastNoted.clear() } }

    @Synchronized
    fun restore(c: Context, lines: List<String>) {
        try { file(c).writeText(lines.joinToString("\n", postfix = if (lines.isEmpty()) "" else "\n")) } catch (_: Exception) {}
    }

    private fun trim(c: Context) {
        val f = file(c)
        val lines = f.readLines()
        if (lines.size > MAX) f.writeText(lines.takeLast(KEEP).joinToString("\n", postfix = "\n"))
    }
}
