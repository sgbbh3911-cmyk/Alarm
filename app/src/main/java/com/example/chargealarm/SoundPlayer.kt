package com.example.chargealarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.net.Uri
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import java.util.Locale

class SoundPlayer(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("alarm", Context.MODE_PRIVATE)
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingText: String? = null
    private var mp: MediaPlayer? = null
    private var tone: ToneGenerator? = null

    init {
        tts = TextToSpeech(ctx) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.setLanguage(Locale("id", "ID"))
                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                ttsReady = true
                pendingText?.let { speak(it); pendingText = null }
            }
        }
    }

    fun stop() {
        pendingText = null
        try { tts?.stop() } catch (e: Exception) {}
        try { mp?.release() } catch (e: Exception) {}
        mp = null
        try { tone?.stopTone(); tone?.release() } catch (e: Exception) {}
        tone = null
    }

    fun play(kind: String) {
        stop()
        when (prefs.getString("${kind}_mode", "beep")) {
            "text" -> {
                val t = prefs.getString("${kind}_text", "") ?: ""
                if (t.isNotBlank()) speak(t) else beep(kind)
            }
            "file" -> {
                val u = prefs.getString("${kind}_uri", null)
                if (u != null) playFile(Uri.parse(u), kind) else beep(kind)
            }
            else -> beep(kind)
        }
        if (prefs.getBoolean("vibrate", true)) {
            try {
                ctx.getSystemService(Vibrator::class.java)
                    ?.vibrate(VibrationEffect.createOneShot(250, VibrationEffect.DEFAULT_AMPLITUDE))
            } catch (e: Exception) {
            }
        }
    }

    private fun speak(text: String) {
        if (!ttsReady) {
            pendingText = text
            return
        }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "alarm")
    }

    private fun beep(kind: String) {
        try {
            tone?.release()
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 100)
            tone = tg
            tg.startTone(
                if (kind == "plug") ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_BEEP2,
                500
            )
        } catch (e: Exception) {
        }
    }

    private fun playFile(uri: Uri, kind: String) {
        try {
            mp?.release()
            val p = MediaPlayer()
            mp = p
            p.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            p.setDataSource(ctx, uri)
            p.setOnPreparedListener { it.start() }
            p.setOnCompletionListener {
                it.release()
                if (mp === it) mp = null
            }
            p.setOnErrorListener { player, _, _ ->
                player.release()
                if (mp === player) mp = null
                beep(kind)
                true
            }
            p.prepareAsync()
        } catch (e: Exception) {
            beep(kind)
        }
    }

    fun release() {
        stop()
        try { tts?.shutdown() } catch (e: Exception) {}
        tts = null
    }
}
