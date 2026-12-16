package com.purpledrops.honorenglish

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.LocaleList
import android.provider.Settings
import java.util.Locale

/** One-time permission grants and system-wide English switches. Everything here is undoable. */
object Setup {
    const val GOOGLE_TTS = "com.google.android.tts"

    fun has(c: Context, perm: String) = c.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED

    fun installed(c: Context, pkg: String) = try { c.packageManager.getPackageInfo(pkg, 0); true } catch (_: Exception) { false }

    /** Grants that survive reboots, so the app keeps working even when Shizuku is not running. */
    fun grantAll(c: Context): List<String> {
        val pkg = c.packageName
        val log = ArrayList<String>()
        fun g(cmd: String) { val r = Sh.run(cmd); log += (if (r.ok) "ok  " else "fail ") + cmd + (if (r.ok) "" else " -> " + r.message) }
        g("pm grant $pkg android.permission.WRITE_SECURE_SETTINGS")
        g("pm grant $pkg android.permission.CHANGE_CONFIGURATION")
        g("pm grant $pkg android.permission.POST_NOTIFICATIONS")
        g("dumpsys deviceidle whitelist +$pkg")
        g("cmd appops set $pkg RUN_ANY_IN_BACKGROUND allow")
        return log
    }

    // ---------- Screen translation service ----------
    fun a11yComponent(c: Context) = ComponentName(c, LiveTranslateService::class.java).flattenToString()

    fun a11yOn(c: Context): Boolean {
        val cur = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return cur.split(':').any { it.equals(a11yComponent(c), true) }
    }

    /** Turns the screen-translation service on by itself (needs WRITE_SECURE_SETTINGS, granted via Shizuku). */
    fun enableA11y(c: Context): Boolean {
        if (a11yOn(c)) return true
        val comp = a11yComponent(c)
        if (has(c, Manifest.permission.WRITE_SECURE_SETTINGS)) {
            return try {
                val cr = c.contentResolver
                val cur = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
                val next = if (cur.isBlank()) comp else "$cur:$comp"
                Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, next)
                Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
                true
            } catch (_: Exception) { false }
        }
        if (Sh.ready()) {
            val cur = Sh.run("settings get secure enabled_accessibility_services").out.let { if (it == "null") "" else it }
            val next = if (cur.isBlank()) comp else "$cur:$comp"
            val r = Sh.run("settings put secure enabled_accessibility_services " + Sh.q(next) + " && settings put secure accessibility_enabled 1")
            return r.ok
        }
        return false
    }

    // ---------- Language ----------
    fun setAppEnglish(pkg: String) = Sh.run("cmd locale set-app-locales " + Sh.q(pkg) + " --locales en-US")
    fun resetAppLanguage(pkg: String) = Sh.run("cmd locale set-app-locales " + Sh.q(pkg))
    fun appLanguage(pkg: String) = Sh.run("cmd locale get-app-locales " + Sh.q(pkg))

    /**
     * Switches the whole phone to English (United States).
     * 1) Live switch through the system's own language picker code (needs CHANGE_CONFIGURATION).
     * 2) Fallback: saves the setting so it applies after a restart.
     */
    fun systemEnglish(c: Context): String {
        if (!has(c, "android.permission.CHANGE_CONFIGURATION") && Sh.ready())
            Sh.run("pm grant " + c.packageName + " android.permission.CHANGE_CONFIGURATION")
        val live = try {
            val cls = Class.forName("com.android.internal.app.LocalePicker")
            cls.getMethod("updateLocales", LocaleList::class.java).invoke(null, LocaleList(Locale.US))
            true
        } catch (_: Throwable) { false }
        if (live) return "Phone language is now English."
        if (Sh.ready()) {
            val r = Sh.run("settings put system system_locales en-US")
            if (r.ok) return "Phone language saved as English. Restart the phone to finish."
        }
        return "Couldn't change the phone language. Open Settings > System > Language and pick English."
    }

    // ---------- Voice ----------
    /** Makes Google's English voice the default reader, when it is installed. */
    fun ttsEnglish(c: Context): Boolean {
        if (!installed(c, GOOGLE_TTS)) return false
        val cr = c.contentResolver
        return try {
            if (has(c, Manifest.permission.WRITE_SECURE_SETTINGS)) {
                Settings.Secure.putString(cr, "tts_default_synth", GOOGLE_TTS)
                Settings.Secure.putString(cr, "tts_default_locale", "$GOOGLE_TTS:en-US")
                true
            } else if (Sh.ready()) {
                Sh.run("settings put secure tts_default_synth $GOOGLE_TTS && settings put secure tts_default_locale $GOOGLE_TTS:en-US").ok
            } else false
        } catch (_: Exception) { false }
    }
}
