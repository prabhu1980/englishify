package com.purpledrops.honorenglish

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var state: TextView
    private lateinit var model: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        content.addView(TextView(this).apply { text = "Englishify · Android 11 test"; textSize = 24f })
        content.addView(TextView(this).apply {
            text = "Experimental Screen mode. Translation runs on this device after the language model downloads. Accessibility reads visible content; turn the service off before opening sensitive screens. No Shizuku or root is needed."
            textSize = 16f
        })
        state = TextView(this)
        content.addView(state)
        model = Button(this).apply {
            text = "Download Chinese model"
            setOnClickListener {
                isEnabled = false
                state.text = "Downloading translation model…"
                Tr.download { ok, _ -> runOnUiThread { if (ok) refresh() else {
                    isEnabled = true
                    state.text = "Download failed. Check your connection and retry."
                } } }
            }
        }
        content.addView(model)
        content.addView(Button(this).apply {
            text = "Open Accessibility settings"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })
        content.addView(Switch(this).apply {
            text = "Screen translation"
            isChecked = prefs.liveLayer
            setOnCheckedChangeListener { _, checked ->
                prefs.liveLayer = checked
                LiveTranslateService.instance?.refreshFromSettings()
            }
        })
        setContentView(ScrollView(this).apply { addView(content) })
    }

    override fun onResume() {
        super.onResume()
        refresh()
        Tr.refreshReady { runOnUiThread { refresh() } }
    }

    private fun refresh() {
        val component = ComponentName(this, LiveTranslateService::class.java)
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().split(':').any { ComponentName.unflattenFromString(it) == component }
        model.isEnabled = !Tr.ready && !Tr.downloading
        val a = if (enabled) "Accessibility enabled" else "Accessibility off"
        state.text = when {
            Tr.downloading -> "Downloading translation model…"
            Tr.ready -> "Model ready · $a"
            else -> "Model not downloaded · $a"
        }
    }
}
