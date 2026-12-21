package com.purpledrops.honorenglish

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SdkTest {
    @Test
    fun android11CannotUseAndroid12NotificationBehavior() {
        assertFalse(Sdk.canSetForegroundServiceBehavior(Sdk.ANDROID_11))
        assertTrue(Sdk.canSetForegroundServiceBehavior(Sdk.ANDROID_12))
        assertTrue(Sdk.canSetForegroundServiceBehavior(Sdk.ANDROID_14))
    }

    @Test
    fun specialUseForegroundStartStaysOnAndroid12Plus() {
        assertFalse(Sdk.useSpecialUseForegroundType(Sdk.ANDROID_11))
        assertTrue(Sdk.useSpecialUseForegroundType(Sdk.ANDROID_12))
        assertTrue(Sdk.useSpecialUseForegroundType(36))
    }

    @Test
    fun windowScreenshotRequiresAndroid14() {
        assertFalse(Sdk.canScreenshotAppWindow(Sdk.ANDROID_11))
        assertFalse(Sdk.canScreenshotAppWindow(Sdk.ANDROID_12))
        assertFalse(Sdk.canScreenshotAppWindow(Sdk.ANDROID_13))
        assertTrue(Sdk.canScreenshotAppWindow(Sdk.ANDROID_14))
    }

    @Test
    fun notificationPermissionStartsAtAndroid13() {
        assertFalse(Sdk.needsNotificationPermission(Sdk.ANDROID_11))
        assertFalse(Sdk.needsNotificationPermission(Sdk.ANDROID_12))
        assertTrue(Sdk.needsNotificationPermission(Sdk.ANDROID_13))
    }

    @Test
    fun perAppLocalesStartAtAndroid13() {
        assertFalse(Sdk.supportsPerAppLocales(Sdk.ANDROID_11))
        assertFalse(Sdk.supportsPerAppLocales(Sdk.ANDROID_12))
        assertTrue(Sdk.supportsPerAppLocales(Sdk.ANDROID_13))
    }
}
