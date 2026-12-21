package com.purpledrops.honorenglish

import android.os.Build

/**
 * Android version gates used by the standard Android 12+ build and the
 * experimental Android 11 (API 30) build. Pass [sdk] in unit tests.
 */
object Sdk {
    const val ANDROID_11 = 30
    const val ANDROID_12 = 31
    const val ANDROID_13 = 33
    const val ANDROID_14 = 34

    fun sdkInt(): Int = Build.VERSION.SDK_INT

    /** [android.app.Notification.Builder.setForegroundServiceBehavior] arrived in Android 12. */
    fun canSetForegroundServiceBehavior(sdk: Int = sdkInt()) = sdk >= ANDROID_12

    /**
     * Keep the existing specialUse foreground-service start on Android 12+.
     * Android 11 uses the typed start with the manifest value, because
     * SPECIAL_USE itself was added in Android 14.
     */
    fun useSpecialUseForegroundType(sdk: Int = sdkInt()) = sdk >= ANDROID_12

    /** Window-only accessibility screenshots arrived in Android 14. */
    fun canScreenshotAppWindow(sdk: Int = sdkInt()) = sdk >= ANDROID_14

    /** Runtime notification permission arrived in Android 13. */
    fun needsNotificationPermission(sdk: Int = sdkInt()) = sdk >= ANDROID_13

    /** Per-app language shell commands arrived in Android 13. */
    fun supportsPerAppLocales(sdk: Int = sdkInt()) = sdk >= ANDROID_13
}
