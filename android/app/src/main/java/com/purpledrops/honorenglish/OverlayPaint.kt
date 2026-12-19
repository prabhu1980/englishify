package com.purpledrops.honorenglish

/** Pixel grid used to sample overlay colours without depending on Android Bitmap in unit tests. */
interface PixelGrid {
    val width: Int
    val height: Int
    fun argb(x: Int, y: Int): Int
}

data class OverlayStyle(val background: Int, val foreground: Int)

/**
 * Picks a native-looking overlay fill and a crisp contrasting text colour.
 * Sampling stays cheap: a thin ring of pixels around the text box, then a per-channel median.
 */
object OverlayPaint {
    const val DARK_TEXT = 0xFF15161A.toInt()
    const val LIGHT_TEXT = 0xFFF6F6F9.toInt()
    const val FALLBACK_DARK_BG = 0xFF1C1C22.toInt()
    const val FALLBACK_LIGHT_BG = 0xFFF3F3F7.toInt()

    fun themeFallback(dark: Boolean): OverlayStyle =
        if (dark) OverlayStyle(FALLBACK_DARK_BG, LIGHT_TEXT) else OverlayStyle(FALLBACK_LIGHT_BG, DARK_TEXT)

    fun luminance(argb: Int): Double {
        fun lin(c: Int): Double {
            val s = c / 255.0
            return if (s <= 0.04045) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
        }
        val r = lin((argb shr 16) and 0xFF)
        val g = lin((argb shr 8) and 0xFF)
        val b = lin(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun contrastRatio(a: Int, b: Int): Double {
        val l1 = luminance(a)
        val l2 = luminance(b)
        val hi = maxOf(l1, l2)
        val lo = minOf(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }

    fun contrastText(background: Int): Int {
        val dark = contrastRatio(background, DARK_TEXT)
        val light = contrastRatio(background, LIGHT_TEXT)
        return if (dark >= light) DARK_TEXT else LIGHT_TEXT
    }

    fun styleFor(background: Int): OverlayStyle = OverlayStyle(background or 0xFF000000.toInt(), contrastText(background))

    fun sampleBackground(grid: PixelGrid, box: Box, pad: Int = 3): Int? {
        val samples = ArrayList<Int>(48)
        fun add(x: Int, y: Int) {
            if (x in 0 until grid.width && y in 0 until grid.height) samples += grid.argb(x, y) or 0xFF000000.toInt()
        }
        val stepX = maxOf(1, box.width / 8)
        val stepY = maxOf(1, box.height / 8)
        var x = box.left
        while (x < box.right) {
            add(x, box.top - pad)
            add(x, box.bottom + pad - 1)
            x += stepX
        }
        var y = box.top
        while (y < box.bottom) {
            add(box.left - pad, y)
            add(box.right + pad - 1, y)
            y += stepY
        }
        if (samples.size < 4) {
            add(box.left + 1, box.top + 1)
            add(box.right - 2, box.top + 1)
            add(box.left + 1, box.bottom - 2)
            add(box.right - 2, box.bottom - 2)
        }
        if (samples.isEmpty()) return null
        return medianColor(samples)
    }

    fun medianColor(samples: List<Int>): Int {
        fun channel(shift: Int): Int {
            val vals = IntArray(samples.size) { (samples[it] shr shift) and 0xFF }
            vals.sort()
            return vals[vals.size / 2]
        }
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }
}
