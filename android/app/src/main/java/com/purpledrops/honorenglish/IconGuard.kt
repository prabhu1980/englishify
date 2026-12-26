package com.purpledrops.honorenglish

/**
 * Keeps translation overlays off app icons and launcher glyphs.
 * Pure Kotlin so the rules can be unit-tested without a device.
 */
data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val area: Int get() = (width * height).coerceAtLeast(0)
    val aspect: Float get() = if (height <= 0) 99f else width.toFloat() / height.toFloat()

    fun intersects(o: Box): Boolean = left < o.right && o.left < right && top < o.bottom && o.top < bottom

    fun overlapArea(o: Box): Int {
        val l = maxOf(left, o.left)
        val t = maxOf(top, o.top)
        val r = minOf(right, o.right)
        val b = minOf(bottom, o.bottom)
        return if (r > l && b > t) (r - l) * (b - t) else 0
    }

    fun overlapsMostly(o: Box, fraction: Float = 0.4f): Boolean {
        val smaller = minOf(area, o.area).coerceAtLeast(1)
        return overlapArea(o) >= smaller * fraction
    }
}

data class NodeHint(
    val className: String,
    val text: String?,
    val contentDescription: String?,
    val viewId: String?,
    val clickable: Boolean,
    val childCount: Int,
    val bounds: Box,
    val pkg: String,
    val password: Boolean = false,
    val editableFocused: Boolean = false,
)

data class OcrHit(
    val text: String,
    val box: Box,
    val confidence: Float,
)

object IconGuard {
    private val launchers = setOf(
        "com.hihonor.android.launcher",
        "com.huawei.android.launcher",
        "com.android.launcher",
        "com.android.launcher3",
        "com.google.android.apps.nexuslauncher",
        "com.miui.home",
        "com.oppo.launcher",
        "com.bbk.launcher2",
        "com.vivo.launcher",
        "com.sec.android.app.launcher",
        "com.hihonor.hiboard",
    )

    fun hasHan(s: CharSequence?): Boolean {
        if (s == null) return false
        for (ch in s) {
            val c = ch.code
            if (c in 0x3400..0x4DBF || c in 0x4E00..0x9FFF || c in 0xF900..0xFAFF) return true
        }
        return false
    }

    fun isLauncherPackage(pkg: String): Boolean {
        if (pkg.isBlank()) return false
        if (pkg in launchers) return true
        val p = pkg.lowercase()
        return p.contains("launcher") || p.endsWith(".home") || p.contains("hiboard")
    }

    fun isNamedIconClass(className: String): Boolean {
        val c = className.lowercase()
        return c.contains("bubbletextview") || c.contains("appicon") ||
            c.contains("shortcuticon") || c.contains("iconview") ||
            c.contains("launchericon") || c.contains("foldericon")
    }

    fun isImageClass(className: String): Boolean {
        val c = className.lowercase()
        return c.contains("imageview") || c.contains("imagebutton")
    }

    fun isIconClass(className: String): Boolean = isNamedIconClass(className) || isImageClass(className)

    fun looksLikeIconBox(box: Box): Boolean {
        if (box.width < 24 || box.height < 24) return false
        if (box.width > 280 || box.height > 280) return false
        return box.aspect in 0.72f..1.38f
    }

    fun isIconNode(n: NodeHint): Boolean {
        if (isNamedIconClass(n.className)) return true
        // Photos and banners are often ImageViews. Only treat compact square images as icons.
        if (isImageClass(n.className) && looksLikeIconBox(n.bounds)) return true
        val id = n.viewId.orEmpty().lowercase()
        if (id.contains("icon") && !id.contains("text") && !id.contains("label") && !id.contains("title") &&
            looksLikeIconBox(n.bounds)
        ) return true
        val launcher = isLauncherPackage(n.pkg)
        if (launcher && looksLikeIconBox(n.bounds) && (n.clickable || n.childCount == 0)) return true
        if (launcher && n.className.contains("Text", ignoreCase = true) && looksLikeIconBox(n.bounds)) return true
        return false
    }

    /** Chinese text that is safe to cover. Null means leave the node alone. */
    fun coverText(n: NodeHint): String? {
        if (n.password || n.editableFocused) return null
        if (n.bounds.width <= 3 || n.bounds.height <= 3) return null
        if (isIconNode(n)) return null
        val raw = n.text ?: if (n.childCount == 0 && n.className.contains("Text")) n.contentDescription else null
        val t = raw?.trim().orEmpty()
        if (t.isEmpty() || !hasHan(t)) return null
        return t
    }

    fun keepOcr(
        hit: OcrHit,
        launcher: Boolean,
        iconBoxes: List<Box>,
        screenMinSide: Int = 1080,
    ): Boolean {
        val text = hit.text.trim()
        if (text.isEmpty() || !hasHan(text)) return false
        if (hit.box.width < 8 || hit.box.height < 8) return false
        if (hit.confidence > 0f && hit.confidence < 0.55f) return false
        if (iconBoxes.any { hit.box.overlapsMostly(it) || it.overlapsMostly(hit.box) }) return false

        val squareGlyph = looksLikeIconBox(hit.box) || (hit.box.aspect in 0.65f..1.45f && hit.box.height <= screenMinSide / 6)
        if (launcher && squareGlyph) return false
        if (squareGlyph && text.length <= 2 && hit.box.height <= 160) return false
        if (launcher && hit.box.aspect in 0.6f..1.5f && hit.box.width <= 240) return false
        return true
    }
}
