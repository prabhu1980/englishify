package com.purpledrops.honorenglish

import android.content.Context

class Prefs(c: Context) {
    val sp = c.getSharedPreferences("he", Context.MODE_PRIVATE)
    private fun b(k: String, d: Boolean) = sp.getBoolean(k, d)
    private fun set(k: String, v: Boolean) = sp.edit().putBoolean(k, v).apply()

    var autoEnglish get() = b("autoEnglish", true); set(v) = set("autoEnglish", v)
    var liveLayer get() = b("liveLayer", true); set(v) = set("liveLayer", v)
    var speakAssistant get() = b("speakAssistant", true); set(v) = set("speakAssistant", v)
    var quietAssistant get() = b("quietAssistant", true); set(v) = set("quietAssistant", v)
    var speakAll get() = b("speakAll", false); set(v) = set("speakAll", v)
    var preTranslate get() = b("preTranslate", true); set(v) = set("preTranslate", v)
    var imageOcr get() = b("imageOcr", true); set(v) = set("imageOcr", v)
    var askedShizuku get() = b("askedShizuku", false); set(v) = set("askedShizuku", v)

    fun isExcluded(pkg: String) = sp.getBoolean("off_$pkg", false)
    fun setExcluded(pkg: String, v: Boolean) = sp.edit().putBoolean("off_$pkg", v).apply()
}

object Assistants {
    private val known = setOf(
        "com.hihonor.vassistant", "com.huawei.vassistant", "com.hihonor.assistant",
        "com.hihonor.yoyo", "com.hihonor.magicvoice"
    )
    fun isAssistant(pkg: String) = pkg in known || pkg.contains("vassistant") || pkg.contains("yoyo")
}
