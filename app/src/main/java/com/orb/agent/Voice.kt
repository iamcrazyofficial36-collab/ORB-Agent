package com.orb.agent

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.util.Locale

class Recorder(private val ctx: Context) {
    private var rec: MediaRecorder? = null
    private var file: File? = null

    @Suppress("DEPRECATION")
    private fun newRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else MediaRecorder()

    fun start() {
        val f = File(ctx.cacheDir, "rec.m4a")
        if (f.exists()) f.delete()
        val r = newRecorder()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(64000)
            r.setAudioSamplingRate(16000)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
        } catch (e: Exception) {
            try {
                r.release()
            } catch (_: Exception) {
            }
            throw e
        }
        rec = r
        file = f
    }

    fun amplitude(): Int =
        try {
            rec?.maxAmplitude ?: 0
        } catch (e: Exception) {
            0
        }

    fun stop(): File? {
        val r = rec ?: return null
        rec = null
        return try {
            r.stop()
            r.release()
            file
        } catch (e: Exception) {
            try {
                r.release()
            } catch (_: Exception) {
            }
            null
        }
    }
}

class Speaker(ctx: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var ready = false
    private var tts: TextToSpeech? = null
    var onState: ((Boolean) -> Unit)? = null

    init {
        tts = TextToSpeech(ctx.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    main.post { onState?.invoke(true) }
                }

                override fun onDone(utteranceId: String?) {
                    main.post { onState?.invoke(false) }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    main.post { onState?.invoke(false) }
                }
            })
        }
    }

    fun speak(text: String) {
        if (!ready) return
        val clean = text.replace(Regex("[*#_`>]"), " ").trim()
        if (clean.isEmpty()) return
        val devanagari = clean.any { it in '\u0900'..'\u097F' }
        val loc = if (devanagari) Locale("hi", "IN") else Locale("en", "IN")
        tts?.setLanguage(loc)
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "orb")
    }

    fun isSpeaking(): Boolean = tts?.isSpeaking == true

    fun stop() {
        tts?.stop()
        main.post { onState?.invoke(false) }
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
    }
}
