package com.jarvis.kh.core

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class VoiceNeuralBridge(
    private val context: Context,
    private val onFinalSpeech: (String) -> Unit
) {
    private var recognizer: SpeechRecognizer? = null
    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening
    private val _handsFreeLoop = MutableStateFlow(false)
    val handsFreeLoop: StateFlow<Boolean> = _handsFreeLoop
    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText
    private val _voiceStatus = MutableStateFlow("Mic Standby")
    val voiceStatus: StateFlow<String> = _voiceStatus

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun setHandsFree(enabled: Boolean, langCode: String = "en-IN") {
        _handsFreeLoop.value = enabled
        if (enabled) startListening(langCode) else stopListening()
    }

    fun startListening(langCode: String = "en-IN") {
        if (!hasMicPermission()) {
            _voiceStatus.value = "Mic permission required!"
            return
        }
        try {
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(p: Bundle?) { _isListening.value = true; _voiceStatus.value = "Listening..." }
                    override fun onBeginningOfSpeech() { _voiceStatus.value = "Hearing voice..." }
                    override fun onRmsChanged(r: Float) {}
                    override fun onBufferReceived(b: ByteArray?) {}
                    override fun onEndOfSpeech() { _isListening.value = false; _voiceStatus.value = "Processing..." }
                    override fun onError(e: Int) {
                        _isListening.value = false; _partialText.value = ""; _voiceStatus.value = "Mic idle ($e)"
                        if (_handsFreeLoop.value) startListening(langCode)
                    }
                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
                        _partialText.value = ""
                        if (text.isNotEmpty()) { _voiceStatus.value = "Heard: $text"; onFinalSpeech(text) }
                        if (_handsFreeLoop.value) startListening(langCode)
                    }
                    override fun onPartialResults(p: Bundle?) {
                        val t = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!t.isNullOrBlank()) _partialText.value = t
                    }
                    override fun onEvent(t: Int, p: Bundle?) {}
                })
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, langCode)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            _isListening.value = false
            _voiceStatus.value = "Mic error: ${e.message}"
        }
    }

    fun stopListening() {
        _isListening.value = false; _partialText.value = ""; _voiceStatus.value = "Mic Stopped"
        try { recognizer?.stopListening() } catch (_: Exception) {}
    }

    fun destroy() {
        _handsFreeLoop.value = false
        try { recognizer?.destroy() } catch (_: Exception) {}
    }
}
