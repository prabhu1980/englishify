package com.purpledrops.honorenglish

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs(this).apply { speakAssistant = false; speakAll = false; quietAssistant = false }
        Tr.init(this)
    }
}
