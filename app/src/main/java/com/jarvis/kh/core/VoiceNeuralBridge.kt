package com.jarvis.kh.core

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class VoiceNeuralBridge(
    private val context: Context,
    private val onBargeInInterrupt: () -> Unit,
    private val onFinalSpeech: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var activeLangCode = "en-IN"

    @Volatile
    var isAiSpeaking: Boolean = false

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
        activeLangCode = langCode
        if (enabled && !isAiSpeaking) startListening(langCode)
        else if (!enabled) stopListening()
    }

    fun onAiStartedSpeaking() {
        isAiSpeaking = true
        // Pause active recognition while AI speaks so speaker audio never loops back as user input
        mainHandler.post {
            try { recognizer?.cancel() } catch (_: Exception) {}
            _isListening.value = false
            _voiceStatus.value = "Speaking (Tap Mic to Interrupt)"
        }
    }

    fun onAiFinishedSpeaking() {
        isAiSpeaking = false
        if (_handsFreeLoop.value) {
            mainHandler.postDelayed({
                if (_handsFreeLoop.value && !isAiSpeaking) startListening(activeLangCode)
            }, 350)
        } else {
            _voiceStatus.value = "Mic Standby"
        }
    }

    fun startListening(langCode: String = "en-IN") {
        activeLangCode = langCode
        if (!hasMicPermission()) {
            _voiceStatus.value = "Mic Permission Needed"
            return
        }
        // Barge-in: if AI is currently talking, stop AI immediately when user taps mic
        if (isAiSpeaking) {
            isAiSpeaking = false
            onBargeInInterrupt()
        }
        mainHandler.post {
            try {
                if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                    _voiceStatus.value = "Google Speech Service Unavailable"
                    return@post
                }
                recognizer?.destroy()
                recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            _isListening.value = true
                            _voiceStatus.value = "Listening..."
                        }
                        override fun onBeginningOfSpeech() {
                            if (isAiSpeaking) {
                                isAiSpeaking = false
                                onBargeInInterrupt()
                            }
                            _voiceStatus.value = "Hearing voice..."
                        }
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() {
                            _isListening.value = false
                            _voiceStatus.value = "Processing..."
                        }
                        override fun onError(error: Int) {
                            _isListening.value = false
                            _partialText.value = ""
                            _voiceStatus.value = "Standby ($error)"
                            if (_handsFreeLoop.value && !isAiSpeaking) {
                                mainHandler.postDelayed({ startListening(activeLangCode) }, 700)
                            }
                        }
                        override fun onResults(results: Bundle?) {
                            _isListening.value = false
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val spoken = matches?.firstOrNull()?.trim().orEmpty()
                            _partialText.value = ""
                            _voiceStatus.value = "Mic Standby"
                            if (spoken.isNotEmpty() && !isAiSpeaking) {
                                onFinalSpeech(spoken)
                            }
                            if (_handsFreeLoop.value && !isAiSpeaking) {
                                mainHandler.postDelayed({ startListening(activeLangCode) }, 600)
                            }
                        }
                        override fun onPartialResults(partialResults: Bundle?) {
                            val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                            if (p.isNotEmpty() && !isAiSpeaking) _partialText.value = p
                        }
                        override fun onEvent(eventType: Int, params: Bundle?) {}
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
                _voiceStatus.value = "Mic Error"
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try { recognizer?.stopListening(); recognizer?.cancel() } catch (_: Exception) {}
            _isListening.value = false
            _partialText.value = ""
            _voiceStatus.value = "Mic Standby"
        }
    }

    fun destroy() {
        _handsFreeLoop.value = false
        mainHandler.post { try { recognizer?.destroy() } catch (_: Exception) {} }
    }
}
