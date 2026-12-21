package com.purpledrops.honorenglish

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrTest {
    @Test
    fun detectsChineseHanCharacters() {
        assertTrue(Tr.hasHan("设置"))
        assertTrue(Tr.hasHan("打开 WLAN"))
        assertFalse(Tr.hasHan("Settings"))
        assertFalse(Tr.hasHan(""))
        assertFalse(Tr.hasHan(null))
    }

    @Test
    fun keepsFormatPlaceholdersAligned() {
        assertTrue(Tr.formatSafe("Hello %s", "你好 %s"))
        assertTrue(Tr.formatSafe("%1\$d items", "%1\$d 项"))
        assertFalse(Tr.formatSafe("Hello %s", "你好"))
        assertFalse(Tr.formatSafe("%d of %d", "%d"))
    }
}
