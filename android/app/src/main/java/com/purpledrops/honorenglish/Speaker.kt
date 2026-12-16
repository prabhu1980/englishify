package com.purpledrops.honorenglish

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Reads translated text aloud in English. Uses the accessibility audio channel so that
 * the assistant's own (Chinese) voice on the media channel can be muted while we speak.
 */
class Speaker(private val c: Context) : TextToSpeech.OnInitListener {
    private val am = c.getSystemService(AudioManager::class.java)
    @Volatile var ok = false
        private set
    private var muted = false
    private val tts = TextToSpeech(c, this, if (Setup.installed(c, Setup.GOOGLE_TTS)) Setup.GOOGLE_TTS else null)

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        val r = tts.setLanguage(Locale.US)
        ok = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        )
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { if (!tts.isSpeaking) restore() }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) { restore() }
        })
    }

    fun speak(text: String, quietOthers: Boolean) {
        if (!ok || text.isBlank()) return
        if (quietOthers && !muted) {
            try { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0); muted = true } catch (_: Exception) {}
        }
        tts.speak(text.take(TextToSpeech.getMaxSpeechInputLength() - 1), TextToSpeech.QUEUE_FLUSH, null, "he" + System.nanoTime())
    }

    private fun restore() {
        if (muted) {
            try { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0) } catch (_: Exception) {}
            muted = false
        }
    }

    fun shutdown() { restore(); try { tts.shutdown() } catch (_: Exception) {} }
}
