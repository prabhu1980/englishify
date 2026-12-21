package com.purpledrops.honorenglish

internal object OverlayLabelFit {
    fun largest(minPx: Int, maxPx: Int, width: Int, height: Int, fits: (Int) -> Boolean): Int? {
        if (width <= 0 || height <= 0 || minPx <= 0 || maxPx < minPx) return null
        return (maxPx downTo minPx).firstOrNull(fits)
    }
}
