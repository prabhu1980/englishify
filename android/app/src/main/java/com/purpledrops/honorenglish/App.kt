package com.purpledrops.honorenglish

import android.app.Application
import org.lsposed.hiddenapibypass.HiddenApiBypass

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        try { HiddenApiBypass.addHiddenApiExemptions("") } catch (_: Throwable) {}
        Notif.createChannel(this)
        Tr.init(this)
    }
    companion object { lateinit var instance: App }
}
