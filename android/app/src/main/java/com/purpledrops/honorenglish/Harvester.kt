package com.purpledrops.honorenglish

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import java.util.Locale

/** Reads an app's own text resources on the phone, as a Chinese phone and an English phone would see them. */
object Harvester {
    data class Str(
        val name: String, val type: String, val zh: String,
        val hasEnglish: Boolean, val resId: Int, var en: String? = null
    )

    private fun resFor(c: Context, loc: Locale): Resources {
        val cfg = Configuration(c.resources.configuration)
        cfg.setLocales(LocaleList(loc))
        return c.createConfigurationContext(cfg).resources
    }

    fun harvest(ctx: Context, ai: ApplicationInfo, cap: Int = 8000): List<Str> {
        val pc = try { ctx.createPackageContext(ai.packageName, Context.CONTEXT_IGNORE_SECURITY) } catch (_: Exception) { return emptyList() }
        val zh = resFor(pc, Locale.SIMPLIFIED_CHINESE)
        val en = resFor(pc, Locale.US)
        val pkgId = when {
            ai.packageName == "android" -> 0x01
            ai.labelRes != 0 && (ai.labelRes ushr 24) > 1 -> ai.labelRes ushr 24
            else -> 0x7f
        }
        val out = ArrayList<Str>()
        for (type in 1..0x40) {
            val base = (pkgId shl 24) or (type shl 16)
            val tname = typeName(zh, base) ?: continue
            if (tname != "string" && tname != "array") continue
            var miss = 0
            var e = 0
            while (miss < 300 && e <= 0xFFFF && out.size < cap) {
                val id = base or e
                e++
                val name = try { zh.getResourceEntryName(id) } catch (_: Exception) { miss++; null } ?: continue
                miss = 0
                if (tname == "string") {
                    val z = try { zh.getText(id).toString() } catch (_: Exception) { null } ?: continue
                    if (!Tr.hasHan(z)) continue
                    val e1 = try { en.getText(id).toString() } catch (_: Exception) { z }
                    out += Str(name, "string", z, !Tr.hasHan(e1), id)
                } else {
                    val za = try { zh.getStringArray(id) } catch (_: Exception) { null } ?: continue
                    val ea = try { en.getStringArray(id) } catch (_: Exception) { za }
                    za.forEachIndexed { i, z ->
                        if (z != null && Tr.hasHan(z)) out += Str("$name[$i]", "array", z, i < ea.size && !Tr.hasHan(ea[i]), id)
                    }
                }
            }
        }
        return out
    }

    private fun typeName(r: Resources, base: Int): String? {
        for (e in 0..16) {
            try { return r.getResourceTypeName(base or e) } catch (_: Exception) {}
        }
        return null
    }
}
