package com.purpledrops.honorenglish

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconGuardTest {
    private val honorLauncher = "com.hihonor.android.launcher"
    private val instagramIcon = Box(80, 220, 200, 340)
    private val miniGameIcon = Box(48, 620, 168, 740)

    @Test
    fun honorAndOtherLaunchersAreDetected() {
        assertTrue(IconGuard.isLauncherPackage(honorLauncher))
        assertTrue(IconGuard.isLauncherPackage("com.huawei.android.launcher"))
        assertTrue(IconGuard.isLauncherPackage("com.android.launcher3"))
        assertTrue(IconGuard.isLauncherPackage("com.miui.home"))
        assertFalse(IconGuard.isLauncherPackage("com.instagram.android"))
        assertFalse(IconGuard.isLauncherPackage("com.hihonor.vassistant"))
    }

    @Test
    fun instagramEnglishIconIsNeverCovered() {
        val node = NodeHint(
            className = "android.widget.BubbleTextView",
            text = "Instagram",
            contentDescription = "Instagram",
            viewId = "com.hihonor.android.launcher:id/icon",
            clickable = true,
            childCount = 0,
            bounds = instagramIcon,
            pkg = honorLauncher,
        )
        assertTrue(IconGuard.isIconNode(node))
        assertNull(IconGuard.coverText(node))
    }

    @Test
    fun chineseAppIconGlyphIsNeverCovered() {
        val bubble = NodeHint(
            className = "com.hihonor.android.launcher.BubbleTextView",
            text = "小游戏",
            contentDescription = "小游戏",
            viewId = null,
            clickable = true,
            childCount = 0,
            bounds = miniGameIcon,
            pkg = honorLauncher,
        )
        assertTrue(IconGuard.isIconNode(bubble))
        assertNull(IconGuard.coverText(bubble))

        val image = bubble.copy(className = "android.widget.ImageView", text = null, contentDescription = "小游戏")
        assertTrue(IconGuard.isIconNode(image))
        assertNull(IconGuard.coverText(image))
    }

    @Test
    fun yoyoChipAndSettingsTextStayCoverable() {
        val chip = NodeHint(
            className = "android.widget.TextView",
            text = "今天天气怎么样",
            contentDescription = null,
            viewId = "com.hihonor.android.launcher:id/suggestion_text",
            clickable = true,
            childCount = 0,
            bounds = Box(40, 180, 520, 248),
            pkg = honorLauncher,
        )
        assertFalse(IconGuard.isIconNode(chip))
        assertEquals("今天天气怎么样", IconGuard.coverText(chip))

        val menu = NodeHint(
            className = "android.widget.TextView",
            text = "无线和网络",
            contentDescription = null,
            viewId = "android:id/title",
            clickable = false,
            childCount = 0,
            bounds = Box(72, 400, 640, 456),
            pkg = "com.android.settings",
        )
        assertEquals("无线和网络", IconGuard.coverText(menu))
    }

    @Test
    fun ocrHallucinationOnInstagramGlyphIsDropped() {
        val hit = OcrHit("返回", instagramIcon.inset(18), 0.41f)
        assertFalse(IconGuard.keepOcr(hit, launcher = true, iconBoxes = listOf(instagramIcon)))
        val confident = hit.copy(confidence = 0.88f)
        assertFalse(IconGuard.keepOcr(confident, launcher = true, iconBoxes = listOf(instagramIcon)))
        assertFalse(IconGuard.keepOcr(confident, launcher = true, iconBoxes = emptyList()))
    }

    @Test
    fun ocrOnMiniGameIconIsDroppedEvenWhenChineseIsReal() {
        val hit = OcrHit("小游戏", miniGameIcon.inset(10), 0.93f)
        assertFalse(IconGuard.keepOcr(hit, launcher = true, iconBoxes = listOf(miniGameIcon)))
        assertFalse(IconGuard.keepOcr(hit, launcher = true, iconBoxes = emptyList()))
    }

    @Test
    fun realPictureAndBannerTextIsKept() {
        val banner = OcrHit("限时优惠立即领取", Box(48, 360, 980, 430), 0.91f)
        assertTrue(IconGuard.keepOcr(banner, launcher = false, iconBoxes = emptyList()))
        val subtitle = OcrHit("我们明天再见面", Box(120, 1600, 900, 1664), 0.84f)
        assertTrue(IconGuard.keepOcr(subtitle, launcher = false, iconBoxes = listOf(instagramIcon)))
        val chip = OcrHit("打开微信", Box(240, 180, 620, 248), 0.8f)
        assertTrue(IconGuard.keepOcr(chip, launcher = true, iconBoxes = listOf(instagramIcon)))
    }

    @Test
    fun largeImageViewBannerIsNotTreatedAsAnIcon() {
        val bannerView = NodeHint(
            className = "android.widget.ImageView",
            text = null,
            contentDescription = "限时优惠立即领取",
            viewId = "com.example.shop:id/promo_banner",
            clickable = true,
            childCount = 0,
            bounds = Box(24, 280, 1056, 620),
            pkg = "com.example.shop",
        )
        assertFalse(IconGuard.isIconNode(bannerView))
        val hit = OcrHit("限时优惠立即领取", Box(48, 360, 980, 430), 0.91f)
        assertTrue(IconGuard.keepOcr(hit, launcher = false, iconBoxes = emptyList()))
    }

    @Test
    fun lowConfidenceAndTinyOcrAreDropped() {
        assertFalse(IconGuard.keepOcr(OcrHit("设置", Box(10, 10, 80, 40), 0.2f), false, emptyList()))
        assertFalse(IconGuard.keepOcr(OcrHit("设置", Box(10, 10, 14, 14), 0.9f), false, emptyList()))
        assertFalse(IconGuard.keepOcr(OcrHit("Hello", Box(10, 10, 200, 40), 0.9f), false, emptyList()))
    }

    private fun Box.inset(p: Int) = Box(left + p, top + p, right - p, bottom - p)
}
