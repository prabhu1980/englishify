package com.purpledrops.honorenglish

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Runs shell commands with Shizuku's shell-level rights (no root). */
object Sh {
    data class Res(val code: Int, val out: String, val err: String) {
        val ok get() = code == 0
        val message get() = (err.ifBlank { out }).take(300)
    }

    const val SHIZUKU_PKG = "moe.shizuku.privileged.api"

    fun running(): Boolean = try { Shizuku.pingBinder() } catch (_: Throwable) { false }

    fun granted(): Boolean = try {
        running() && !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) { false }

    fun ready() = granted()

    // Shizuku 13 keeps newProcess private; it is still the simplest stable way to run "sh -c".
    private val newProcess by lazy {
        Shizuku::class.java.getDeclaredMethod(
            "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java
        ).apply { isAccessible = true }
    }

    fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"

    fun run(cmd: String, timeoutSec: Long = 30): Res {
        if (!ready()) return Res(-1, "", "Shizuku is not connected")
        return try {
            val p = newProcess.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process
            val out = StringBuilder(); val err = StringBuilder()
            val t1 = thread { try { out.append(p.inputStream.bufferedReader().readText()) } catch (_: Exception) {} }
            val t2 = thread { try { err.append(p.errorStream.bufferedReader().readText()) } catch (_: Exception) {} }
            val done = p.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!done) p.destroy()
            t1.join(2000); t2.join(2000)
            Res(if (done) p.exitValue() else -2, out.toString().trim(), err.toString().trim())
        } catch (e: Throwable) {
            Res(-3, "", e.cause?.toString() ?: e.toString())
        }
    }
}
