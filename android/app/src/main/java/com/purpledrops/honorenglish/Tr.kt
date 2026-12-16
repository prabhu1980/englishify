package com.purpledrops.honorenglish

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import java.io.File
import java.io.FileWriter
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Chinese -> English on the phone with ML Kit. Offline once the model is downloaded. */
object Tr {
    private val HAN = Regex("[\u3400-\u4DBF\u4E00-\u9FFF\uF900-\uFAFF]")
    private val FMT = Regex("%(\\d+\\$)?[-#+ 0,(]*\\d*(\\.\\d+)?[a-zA-Z%]")

    fun hasHan(s: CharSequence?) = s != null && HAN.containsMatchIn(s)

    /** A translation is only usable in an app if it keeps the same %s / %1$d placeholders. */
    fun formatSafe(src: String, out: String): Boolean =
        FMT.findAll(src).map { it.value }.sorted().toList() == FMT.findAll(out).map { it.value }.sorted().toList()

    private lateinit var client: Translator
    private lateinit var file: File
    private var writer: FileWriter? = null
    private val mem = object : LinkedHashMap<String, String>(4096, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, String>?) = size > 40000
    }
    private val inflight = HashSet<String>()

    @Volatile var ready = false
        private set
    @Volatile var downloading = false
        private set
    @Volatile var lastError: String? = null

    fun init(c: Context) {
        client = Translation.getClient(
            TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.CHINESE)
                .setTargetLanguage(TranslateLanguage.ENGLISH).build()
        )
        file = File(c.filesDir, "translations.tsv")
        thread(name = "tr-load") { load() }
        refreshReady()
    }

    fun refreshReady(cb: ((Boolean) -> Unit)? = null) {
        RemoteModelManager.getInstance()
            .isModelDownloaded(TranslateRemoteModel.Builder(TranslateLanguage.CHINESE).build())
            .addOnSuccessListener { ready = it; cb?.invoke(it) }
            .addOnFailureListener { cb?.invoke(false) }
    }

    fun download(cb: (Boolean, String?) -> Unit) {
        if (downloading) return
        downloading = true
        client.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .addOnSuccessListener { ready = true; downloading = false; lastError = null; cb(true, null) }
            .addOnFailureListener { downloading = false; lastError = it.message; cb(false, it.message) }
    }

    fun cached(s: String): String? = synchronized(mem) { mem[s] }
    fun cacheSize(): Int = synchronized(mem) { mem.size }

    /** Call from a background thread only. */
    fun translateBlocking(s: String, ms: Long = 5000): String? {
        cached(s)?.let { return it }
        if (!ready) return null
        return try {
            val out = clean(Tasks.await(client.translate(s), ms, TimeUnit.MILLISECONDS))
            put(s, out); out
        } catch (_: Exception) { null }
    }

    fun translateAsync(s: String, cb: (String?) -> Unit) {
        cached(s)?.let { cb(it); return }
        if (!ready) { cb(null); return }
        synchronized(inflight) { if (!inflight.add(s)) return }
        client.translate(s)
            .addOnSuccessListener { val o = clean(it); put(s, o); synchronized(inflight) { inflight.remove(s) }; cb(o) }
            .addOnFailureListener { synchronized(inflight) { inflight.remove(s) }; cb(null) }
    }

    private fun clean(s: String) = s.trim()

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")
    private fun unesc(s: String): String {
        val b = StringBuilder(); var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '\\' && i + 1 < s.length) {
                when (s[i + 1]) { 'n' -> b.append('\n'); 't' -> b.append('\t'); else -> b.append(s[i + 1]) }
                i += 2
            } else { b.append(ch); i++ }
        }
        return b.toString()
    }

    private fun put(k: String, v: String) {
        synchronized(mem) {
            mem[k] = v
            try {
                if (writer == null) writer = FileWriter(file, true)
                writer!!.append(esc(k)).append('\t').append(esc(v)).append('\n')
                writer!!.flush()
            } catch (_: Exception) {}
        }
    }

    private fun load() {
        try {
            if (!file.exists()) return
            file.forEachLine { line ->
                val i = line.indexOf('\t')
                if (i > 0) synchronized(mem) { mem[unesc(line.substring(0, i))] = unesc(line.substring(i + 1)) }
            }
        } catch (_: Exception) {}
    }
}
