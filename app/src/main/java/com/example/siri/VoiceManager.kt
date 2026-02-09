package com.example.siri

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import java.util.Locale

class VoiceManager(
    private val context: Context,
    private val onResults: (String) -> Unit,
    private val onError: (String) -> Unit
) : RecognitionListener {

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private val mainHandler = Handler(Looper.getMainLooper())

    init {
        initializeTts()
        initializeSpeechRecognizer()
    }

    private fun initializeSpeechRecognizer() {
        mainHandler.post {
            try {
                if (SpeechRecognizer.isRecognitionAvailable(context)) {
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)
                    speechRecognizer?.setRecognitionListener(this)
                }
            } catch (e: Exception) {
                Log.e("VoiceManager", "Failed to init SpeechRecognizer", e)
            }
        }
    }

    private fun initializeTts() {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.apply {
                    language = Locale.US
                    setSpeechRate(0.85f)
                    setPitch(1.0f)
                    
                    val availableVoices = voices
                    if (!availableVoices.isNullOrEmpty()) {
                        val bestVoice = availableVoices.find { 
                            it.name.contains("en-us", ignoreCase = true) && 
                            it.name.contains("female", ignoreCase = true) 
                        } ?: availableVoices.firstOrNull()
                        bestVoice?.let { voice = it }
                    }
                }
                isTtsReady = true
            }
        }
    }

    fun startListening() {
        stopSpeaking()
        mainHandler.post {
            try {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                }
                speechRecognizer?.startListening(intent)
            } catch (e: Exception) {
                onError("Microphone busy")
            }
        }
    }

    fun speak(text: String, onComplete: (() -> Unit)? = null) {
        if (!isTtsReady) {
            onComplete?.invoke()
            return
        }
        
        mainHandler.post {
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { mainHandler.post { onComplete?.invoke() } }
                override fun onError(utteranceId: String?) { mainHandler.post { onComplete?.invoke() } }
            })
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "siri_out")
        }
    }

    fun stopSpeaking() {
        if (tts?.isSpeaking == true) tts?.stop()
    }

    fun destroy() {
        mainHandler.post {
            speechRecognizer?.destroy()
            tts?.stop()
            tts?.shutdown()
        }
    }

    override fun onResults(results: Bundle?) {
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        if (!matches.isNullOrEmpty()) onResults(matches[0])
    }

    override fun onError(error: Int) {
        val msg = when(error) {
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Busy"
            SpeechRecognizer.ERROR_NO_MATCH -> "No match"
            else -> "Error $error"
        }
        onError(msg)
    }

    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onPartialResults(partialResults: Bundle?) {}
    override fun onEvent(eventType: Int, params: Bundle?) {}
}
