package com.crimson.launcher.intelligence

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class VoiceState(val listening: Boolean = false, val partial: String? = null, val error: String? = null, val offline: Boolean = false)

/**
 * Push-to-talk only. The recognizer is created when the user starts a session and destroyed when it
 * ends, so Crimson never keeps the microphone. No wake word, no background listening.
 */
class VoiceSession(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null
    private val _state = MutableStateFlow(VoiceState())
    val state: StateFlow<VoiceState> = _state.asStateFlow()

    fun available(): Boolean = SpeechRecognizer.isRecognitionAvailable(context) ||
        (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context))

    fun start(preferOffline: Boolean, onResult: (String) -> Unit) {
        stop()
        val onDevice = preferOffline && Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        val r = runCatching {
            if (onDevice) SpeechRecognizer.createOnDeviceSpeechRecognizer(context) else SpeechRecognizer.createSpeechRecognizer(context)
        }.getOrNull()
        if (r == null) { _state.value = VoiceState(error = "SPEECH RECOGNITION UNAVAILABLE"); return }
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { _state.value = VoiceState(listening = true, offline = onDevice) }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { _state.value = _state.value.copy(listening = false) }
            override fun onError(error: Int) {
                val msg = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "DIDN'T CATCH THAT"
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "OFFLINE SPEECH UNAVAILABLE"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "MICROPHONE PERMISSION NEEDED"
                    else -> "VOICE ERROR $error"
                }
                _state.value = VoiceState(error = msg)
                release()
            }
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                _state.value = VoiceState(partial = text)
                release()
                if (!text.isNullOrBlank()) onResult(text)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { _state.value = _state.value.copy(partial = it) }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        runCatching { r.startListening(intent); _state.value = VoiceState(listening = true, offline = onDevice) }
            .onFailure { _state.value = VoiceState(error = "COULD NOT START MICROPHONE"); release() }
    }

    /** Ends the session and releases the microphone immediately. */
    fun stop() {
        recognizer?.let { runCatching { it.stopListening() } }
        release()
        if (_state.value.listening) _state.value = _state.value.copy(listening = false)
    }

    private fun release() { recognizer?.let { runCatching { it.destroy() } }; recognizer = null }
}

/** Text-to-speech, created on demand and shut down after 30 s of silence. */
class Speaker(private val context: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false
    private val main = Handler(Looper.getMainLooper())
    private val shutdown = Runnable { tts?.shutdown(); tts = null; ready = false }

    fun say(text: String) {
        main.removeCallbacks(shutdown)
        val t = tts
        if (t != null && ready) { t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "crimson"); main.postDelayed(shutdown, 30_000); return }
        tts = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) { tts?.language = Locale.getDefault(); tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "crimson") }
            main.postDelayed(shutdown, 30_000)
        }
    }

    fun release() { main.removeCallbacks(shutdown); shutdown.run() }
}
