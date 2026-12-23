package com.jarvis.assistant

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale

class Speaker(ctx: Context, private val onReady: (() -> Unit)? = null) : TextToSpeech.OnInitListener {
    private val prefs = Prefs(ctx)
    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ok = false
    private var cb: (() -> Unit)? = null

    init {
        tts = TextToSpeech(ctx.applicationContext, this)
    }

    override fun onInit(status: Int) {
        ok = status == TextToSpeech.SUCCESS
        if (ok) {
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { fin() }
                override fun onError(utteranceId: String?) { fin() }
                override fun onError(utteranceId: String?, errorCode: Int) { fin() }
            })
            apply()
        }
        main.post { onReady?.invoke() }
    }

    private fun fin() {
        main.post {
            val c = cb
            cb = null
            c?.invoke()
        }
    }

    fun apply() {
        val t = tts ?: return
        if (!ok) return
        try {
            t.setLanguage(Locale.forLanguageTag(prefs.lang))
            if (prefs.voice.isNotEmpty()) {
                val v = t.voices?.firstOrNull { it.name == prefs.voice }
                if (v != null) t.setVoice(v)
            }
            t.setSpeechRate(prefs.rate)
            t.setPitch(prefs.pitch)
        } catch (e: Exception) {
        }
    }

    fun voices(): List<Voice> {
        return try { tts?.voices?.toList() ?: emptyList() } catch (e: Exception) { emptyList() }
    }

    fun speak(text: String, done: (() -> Unit)? = null) {
        val t = tts
        if (!ok || t == null) { done?.invoke(); return }
        apply()
        cb = done
        val r = t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "u" + System.nanoTime())
        if (r != TextToSpeech.SUCCESS) fin()
    }

    fun stop() { try { tts?.stop() } catch (e: Exception) { } }

    fun shutdown() {
        try { tts?.stop(); tts?.shutdown() } catch (e: Exception) { }
        tts = null
    }
}
