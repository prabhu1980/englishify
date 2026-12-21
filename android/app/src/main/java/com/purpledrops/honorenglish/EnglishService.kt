package com.purpledrops.honorenglish

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Process
import androidx.core.content.ContextCompat

/** Quiet background worker: walks through every app slowly, remembers progress, resumes after restarts. */
class EnglishService : Service() {
    private lateinit var h: Handler
    private val queue = ArrayDeque<String>()
    private var running = false
    private var total = 0
    private var done = 0

    private val pkgRx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val pkg = i.data?.schemeSpecificPart ?: return
            h.post {
                Store.remove(this@EnglishService, pkg)
                queue.remove(pkg); queue.addFirst(pkg); total++
                kick()
            }
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startQuietForeground()
        h = Handler(HandlerThread("english", Process.THREAD_PRIORITY_BACKGROUND).apply { start() }.looper)
        ContextCompat.registerReceiver(this, pkgRx, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REPLACED); addDataScheme("package")
        }, ContextCompat.RECEIVER_EXPORTED)
        h.post {
            Setup.enableA11y(this)
            if (!Tr.ready && Prefs(this).preTranslate) Tr.download { _, _ -> }
            fill(); kick()
        }
    }

    private fun startQuietForeground() {
        val notification = Notif.build(this, "Working quietly in the background.")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            startForeground(Notif.ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else if (Build.VERSION.SDK_INT >= 29) {
            startForeground(Notif.ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MANIFEST)
        } else {
            startForeground(Notif.ID, notification)
        }
    }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        when (i?.action) {
            ACTION_ALL -> h.post {
                if (Sh.ready()) Setup.grantAll(this)
                Setup.enableA11y(this)
                Setup.ttsEnglish(this)
                Store.clear(this); fill(); kick()
            }
            ACTION_RESCAN -> h.post { fill(); kick() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        try { unregisterReceiver(pkgRx) } catch (_: Exception) {}
        super.onDestroy()
    }

    private fun fill() {
        val pm = packageManager
        val apps = try { pm.getInstalledApplications(0) } catch (_: Exception) { emptyList() }
        val known = Store.all(this)
        val todo = apps.filter { it.packageName != packageName }.filter { ai ->
            val s = known[ai.packageName] ?: return@filter true
            val vc = try { pm.getPackageInfo(ai.packageName, 0).longVersionCode } catch (_: Exception) { 0L }
            s.versionCode != vc || (!s.localeOk && Sh.ready() && Prefs(this).autoEnglish)
        }.sortedWith(compareBy<ApplicationInfo>(
            { if (Assistants.isAssistant(it.packageName)) 0 else 1 },
            { if (pm.getLaunchIntentForPackage(it.packageName) != null) 0 else 1 },
        )).map { it.packageName }
        queue.clear(); queue.addAll(todo)
        total = todo.size; done = 0
    }

    private fun kick() { if (!running) { running = true; h.post(::step) } }

    private fun step() {
        val pkg = queue.removeFirstOrNull()
        if (pkg == null) {
            running = false
            Notif.update(this, "All apps checked. Translating the screen when needed.")
            return
        }
        try { Cascade.process(this, pkg) } catch (_: Throwable) {}
        done++
        if (done % 5 == 0 || queue.isEmpty()) Notif.update(this, "Checking apps: $done of $total")
        h.postDelayed(::step, 800)
    }

    companion object {
        const val ACTION_ALL = "he.ALL"
        const val ACTION_RESCAN = "he.RESCAN"
        fun start(c: Context, action: String? = null) {
            try { c.startForegroundService(Intent(c, EnglishService::class.java).setAction(action)) } catch (_: Exception) {}
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Setup.enableA11y(c)
        EnglishService.start(c)
    }
}
