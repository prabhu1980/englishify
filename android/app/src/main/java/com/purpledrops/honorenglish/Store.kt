package com.purpledrops.honorenglish

import android.content.Context

enum class Step(val label: String, val group: String) {
    NO_CHINESE("Already in English", "done"),
    LOCALE("Switched to English", "done"),
    RRO_ON("English text added", "done"),
    RRO_READY("English text can be added from a computer", "computer"),
    PC_EDIT("Can be rebuilt in English from a computer", "computer"),
    LIVE("Covered by screen translation", "screen"),
}

data class AppStatus(
    val step: Step, val versionCode: Long, val localeOk: Boolean,
    val chinese: Int, val uncovered: Int, val replaceable: Int, val translated: Int
)

object Store {
    private fun sp(c: Context) = c.getSharedPreferences("status", Context.MODE_PRIVATE)

    fun get(c: Context, pkg: String): AppStatus? = decode(sp(c).getString(pkg, null))

    fun put(c: Context, pkg: String, s: AppStatus) {
        sp(c).edit().putString(pkg, listOf(s.step.name, s.versionCode, if (s.localeOk) 1 else 0, s.chinese, s.uncovered, s.replaceable, s.translated).joinToString("|")).apply()
    }

    fun all(c: Context): Map<String, AppStatus> =
        sp(c).all.mapNotNull { (k, v) -> decode(v as? String)?.let { k to it } }.toMap()

    fun clear(c: Context) = sp(c).edit().clear().apply()
    fun remove(c: Context, pkg: String) = sp(c).edit().remove(pkg).apply()

    private fun decode(v: String?): AppStatus? = try {
        val p = v!!.split("|")
        AppStatus(Step.valueOf(p[0]), p[1].toLong(), p[2] == "1", p[3].toInt(), p[4].toInt(), p[5].toInt(), p[6].toInt())
    } catch (_: Exception) { null }
}
