package com.purpledrops.honorenglish

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayPaintTest {
    @Test
    fun lightBackgroundGetsDarkText() {
        val fg = OverlayPaint.contrastText(0xFFF4F1EA.toInt())
        assertEquals(OverlayPaint.DARK_TEXT, fg)
        assertTrue(OverlayPaint.contrastRatio(0xFFF4F1EA.toInt(), fg) >= 4.5)
    }

    @Test
    fun darkAndColouredPillsGetLightText() {
        val dark = OverlayPaint.contrastText(0xFF1A1A1F.toInt())
        assertEquals(OverlayPaint.LIGHT_TEXT, dark)
        assertTrue(OverlayPaint.contrastRatio(0xFF1A1A1F.toInt(), dark) >= 4.5)

        val deepPill = 0xFF0B6B3A.toInt()
        val lightOnPill = OverlayPaint.contrastText(deepPill)
        assertEquals(OverlayPaint.LIGHT_TEXT, lightOnPill)
        assertTrue(OverlayPaint.contrastRatio(deepPill, lightOnPill) >= 4.5)

        val wechatGreen = 0xFF07C160.toInt()
        val onGreen = OverlayPaint.contrastText(wechatGreen)
        val greenDark = OverlayPaint.contrastRatio(wechatGreen, OverlayPaint.DARK_TEXT)
        val greenLight = OverlayPaint.contrastRatio(wechatGreen, OverlayPaint.LIGHT_TEXT)
        assertEquals(if (greenDark >= greenLight) OverlayPaint.DARK_TEXT else OverlayPaint.LIGHT_TEXT, onGreen)
    }

    @Test
    fun themeFallbackIsNotHarshBlack() {
        val dark = OverlayPaint.themeFallback(true)
        val light = OverlayPaint.themeFallback(false)
        assertTrue(dark.background != 0xFF000000.toInt())
        assertTrue(light.background != 0xFF000000.toInt())
        assertEquals(OverlayPaint.LIGHT_TEXT, dark.foreground)
        assertEquals(OverlayPaint.DARK_TEXT, light.foreground)
        assertTrue(OverlayPaint.contrastRatio(dark.background, dark.foreground) >= 4.5)
        assertTrue(OverlayPaint.contrastRatio(light.background, light.foreground) >= 4.5)
    }

    @Test
    fun samplesPerimeterNotInteriorGlyphPixels() {
        val grid = FakeGrid(40, 40, fill = 0xFFE8D7C3.toInt())
        val box = Box(10, 10, 30, 30)
        for (y in 12 until 28) for (x in 12 until 28) grid.set(x, y, 0xFF111111.toInt())
        val sampled = OverlayPaint.sampleBackground(grid, box, pad = 2)
        assertEquals(0xFFE8D7C3.toInt(), sampled)
        val style = OverlayPaint.styleFor(sampled!!)
        assertEquals(OverlayPaint.DARK_TEXT, style.foreground)
    }

    @Test
    fun samplesDarkSurfaceAroundLightText() {
        val grid = FakeGrid(50, 30, fill = 0xFF20242C.toInt())
        val box = Box(8, 6, 42, 24)
        for (y in 8 until 22) for (x in 10 until 40) grid.set(x, y, 0xFFF2F2F2.toInt())
        val sampled = OverlayPaint.sampleBackground(grid, box, pad = 2)!!
        assertEquals(0xFF20242C.toInt(), sampled)
        assertEquals(OverlayPaint.LIGHT_TEXT, OverlayPaint.contrastText(sampled))
    }

    private class FakeGrid(override val width: Int, override val height: Int, fill: Int) : PixelGrid {
        private val px = IntArray(width * height) { fill }
        fun set(x: Int, y: Int, c: Int) { px[y * width + x] = c }
        override fun argb(x: Int, y: Int) = px[y * width + x]
    }
}
