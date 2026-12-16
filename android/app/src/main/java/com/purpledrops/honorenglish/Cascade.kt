package com.purpledrops.honorenglish

import android.content.Context
import android.content.pm.ApplicationInfo
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Per-app ladder, deepest fix first:
 *  1. Ask the app to use English (per-app language, through Shizuku).
 *  2. If the app's own English is missing, replace text with a resource overlay - only possible
 *     where the app marks its text as publicly replaceable (built + installed from a computer).
 *  3. For apps you installed yourself: rebuild the app with English text (computer step).
 *  4. Anything still Chinese is covered live on screen (always on as the safety net).
 * Every app's Chinese text is also translated ahead of time so the screen layer is instant.
 */
object Cascade {
    const val OVERLAY_PREFIX = "com.purpledrops.he.rro."
    private const val MAX_TRANSLATE = 2500

    fun exportDir(c: Context) = File(c.getExternalFilesDir(null), "export").apply { mkdirs() }

    fun process(c: Context, pkg: String) {
        val pm = c.packageManager
        val prefs = Prefs(c)
        val ai: ApplicationInfo = try { pm.getApplicationInfo(pkg, 0) } catch (_: Exception) { Store.remove(c, pkg); return }
        val vc = try { pm.getPackageInfo(pkg, 0).longVersionCode } catch (_: Exception) { 0L }
        val isSystem = ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0

        noteRebuilt(c, pkg)

        // 1. Per-app English (only with Shizuku)
        var localeOk = false
        if (prefs.autoEnglish && !prefs.isExcluded(pkg) && Sh.ready()) {
            val r = Setup.setAppEnglish(pkg)
            localeOk = r.ok
            val before = Store.get(c, pkg)?.localeOk == true
            if (r.ok && !before) LogStore.add(c, pkg, LogStore.LOCALE, "App language set to English (US)")
            else if (!r.ok) LogStore.add(c, pkg, LogStore.LOCALE_FAIL, "The phone refused: " + r.message.take(120))
        }

        val strs = Harvester.harvest(c, ai)
        if (strs.isEmpty()) {
            Store.put(c, pkg, AppStatus(Step.NO_CHINESE, vc, localeOk, 0, 0, 0, 0)); return
        }
        val missing = strs.filter { !it.hasEnglish }
        if (missing.size <= maxOf(2, strs.size / 20)) {
            Store.put(c, pkg, AppStatus(Step.LOCALE, vc, localeOk, strs.size, missing.size, 0, 0)); return
        }

        // Translate the missing text ahead of time (feeds the screen layer and the computer steps).
        var translated = 0
        if (prefs.preTranslate && Tr.ready) {
            for (s in missing.take(MAX_TRANSLATE)) {
                val t = Tr.translateBlocking(s.zh) ?: continue
                if (!Tr.hasHan(t) && Tr.formatSafe(s.zh, t)) { s.en = t; translated++ }
            }
        }

        // 2. Which text the app lets anyone replace
        val overlayables = ArscProbe.probe(ai.sourceDir)
        val publicIdToName = HashMap<Int, String>()
        overlayables.forEach { o -> o.publicIds.forEach { publicIdToName[it] = o.name } }
        val replaceable = missing.count { publicIdToName.containsKey(it.resId) }

        var overlayOn = false
        if (Sh.ready()) {
            val list = Sh.run("cmd overlay list " + Sh.q(pkg)).out
            for (line in list.lines()) {
                if (!line.contains(OVERLAY_PREFIX)) continue
                if (line.trimStart().startsWith("[x]")) overlayOn = true
                else if (line.trimStart().startsWith("[ ]")) {
                    val name = line.substringAfter("]").trim()
                    val ok = Sh.run("cmd overlay enable --user current " + Sh.q(name)).ok
                    if (ok) LogStore.add(c, pkg, LogStore.OVERLAY, "Turned on English text package " + name)
                    overlayOn = ok || overlayOn
                }
            }
        }

        writeExport(c, pkg, vc, isSystem, ai.sourceDir, overlayables, missing, publicIdToName)

        val step = when {
            overlayOn -> Step.RRO_ON
            replaceable > 0 -> Step.RRO_READY
            !isSystem -> Step.PC_EDIT
            else -> Step.LIVE
        }
        Store.put(c, pkg, AppStatus(step, vc, localeOk, strs.size, missing.size, replaceable, translated))
        LogStore.add(c, pkg, LogStore.CHECKED, step.label + " (" + missing.size + " of " + strs.size + " texts had no English, " + translated + " translated ahead)")
    }

    /** A rebuilt app (computer step 3) comes back with a different signing key. */
    private fun noteRebuilt(c: Context, pkg: String) {
        try {
            val info = c.packageManager.getPackageInfo(pkg, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
            val cert = info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()?.contentHashCode() ?: return
            val sp = c.getSharedPreferences("certs", Context.MODE_PRIVATE)
            val old = sp.getInt(pkg, 0)
            if (old != 0 && old != cert) LogStore.add(c, pkg, LogStore.REBUILT, "New signature found: the app was replaced, likely by the English rebuild")
            sp.edit().putInt(pkg, cert).apply()
        } catch (_: Exception) {}
    }

    private fun writeExport(
        c: Context, pkg: String, vc: Long, isSystem: Boolean, apk: String,
        ov: List<ArscProbe.Overlayable>, missing: List<Harvester.Str>, pub: Map<Int, String>
    ) {
        try {
            val o = JSONObject()
            o.put("package", pkg); o.put("versionCode", vc); o.put("system", isSystem); o.put("apk", apk)
            o.put("overlayables", JSONArray().apply {
                ov.forEach { put(JSONObject().put("name", it.name).put("actor", it.actor).put("publicCount", it.publicIds.size)) }
            })
            o.put("strings", JSONArray().apply {
                missing.forEach { s ->
                    put(JSONObject().put("name", s.name).put("type", s.type).put("zh", s.zh)
                        .put("en", s.en ?: JSONObject.NULL).put("overlayable", pub[s.resId] ?: JSONObject.NULL))
                }
            })
            File(exportDir(c), "$pkg.json").writeText(o.toString(1))
        } catch (_: Exception) {}
    }
}
