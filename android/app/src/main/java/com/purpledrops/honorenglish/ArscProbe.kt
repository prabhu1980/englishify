package com.purpledrops.honorenglish

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipFile

/**
 * Reads an app's resource table to see which resources the app itself marks as replaceable
 * by anyone ("public" overlayable). Only those can be replaced by a self-signed overlay
 * without root; everything else needs a platform-signed or preinstalled overlay.
 */
object ArscProbe {
    data class Overlayable(val name: String, val actor: String, val publicIds: Set<Int>)

    private const val POLICY_PUBLIC = 0x1

    fun probe(apkPath: String): List<Overlayable> = try {
        ZipFile(apkPath).use { z ->
            val e = z.getEntry("resources.arsc") ?: return emptyList()
            val bytes = z.getInputStream(e).use { it.readBytes() }
            parse(ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN))
        }
    } catch (_: Throwable) { emptyList() }

    private fun u16(b: ByteBuffer, at: Int) = b.getShort(at).toInt() and 0xffff

    private fun parse(b: ByteBuffer): List<Overlayable> {
        val res = ArrayList<Overlayable>()
        if (b.limit() < 12 || u16(b, 0) != 0x0002) return res
        var off = u16(b, 2)
        val end = minOf(b.getInt(4), b.limit())
        while (off + 8 <= end) {
            val type = u16(b, off); val size = b.getInt(off + 4)
            if (size <= 0) break
            if (type == 0x0200) parsePackage(b, off, minOf(off + size, end), res)
            off += size
        }
        return res
    }

    private fun parsePackage(b: ByteBuffer, start: Int, end: Int, res: MutableList<Overlayable>) {
        var off = start + u16(b, start + 2)
        while (off + 8 <= end) {
            val type = u16(b, off); val size = b.getInt(off + 4)
            if (size <= 0) break
            if (type == 0x0204 && off + 8 + 1024 <= end) {
                val name = utf16(b, off + 8, 256)
                val actor = utf16(b, off + 8 + 512, 256)
                val ids = HashSet<Int>()
                var p = off + u16(b, off + 2)
                val oEnd = minOf(off + size, end)
                while (p + 16 <= oEnd) {
                    val t = u16(b, p); val s = b.getInt(p + 4)
                    if (s <= 0) break
                    if (t == 0x0205) {
                        val flags = b.getInt(p + 8); val count = b.getInt(p + 12)
                        val ph = u16(b, p + 2)
                        if (flags and POLICY_PUBLIC != 0) {
                            for (i in 0 until count) {
                                val at = p + ph + i * 4
                                if (at + 4 <= oEnd) ids += b.getInt(at)
                            }
                        }
                    }
                    p += s
                }
                res += Overlayable(name, actor, ids)
            }
            off += size
        }
    }

    private fun utf16(b: ByteBuffer, at: Int, max: Int): String {
        val sb = StringBuilder()
        for (i in 0 until max) {
            val c = b.getShort(at + i * 2).toInt().toChar()
            if (c == '\u0000') break
            sb.append(c)
        }
        return sb.toString()
    }
}
