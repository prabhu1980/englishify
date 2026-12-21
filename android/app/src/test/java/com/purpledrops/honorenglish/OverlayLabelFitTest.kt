package com.purpledrops.honorenglish

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OverlayLabelFitTest {
    @Test fun choosesLargestSizeThatFitsLongTranslation() {
        assertEquals(12, OverlayLabelFit.largest(10, 18, 120, 30) { it <= 12 })
    }

    @Test fun preservesOriginalWhenNoReadableSizeFits() {
        assertNull(OverlayLabelFit.largest(10, 18, 40, 30) { false })
        assertNull(OverlayLabelFit.largest(10, 18, 0, 30) { error("no text measurement expected") })
    }
}
