package com.example.siri

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import java.util.*

class WakeWordService : Service(), RecognitionListener {

    private var speechRecognizer: SpeechRecognizer? = null
    private var assistantName = "Siri"
    private var wakeWord = "Hey Siri"
    private val CHANNEL_ID = "WakeWordServiceChannel"
    private var isPaused = false
    private val mainHandler = Handler(Looper.getMainLooper())

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                "com.example.siri.PAUSE_LISTENING" -> {
                    isPaused = true
                    stopListening()
                    Log.d("WakeWordService", "Listening Paused")
                }
                "com.example.siri.RESUME_LISTENING" -> {
                    isPaused = false
                    startListening()
                    Log.d("WakeWordService", "Listening Resumed")
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        loadSettings()
        createNotificationChannel()
        startForeground(1, createNotification())
        
        val filter = IntentFilter().apply {
            addAction("com.example.siri.PAUSE_LISTENING")
            addAction("com.example.siri.RESUME_LISTENING")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receiver, filter)
        }
        
        startListening()
    }

    private fun loadSettings() {
        val prefs = getSharedPreferences("SagiPrefs", Context.MODE_PRIVATE)
        assistantName = prefs.getString("assistant_name", "Siri") ?: "Siri"
        wakeWord = prefs.getString("wake_word", "Hey $assistantName") ?: "Hey $assistantName"
    }

    private fun startListening() {
        if (isPaused) return
        
        mainHandler.post {
            try {
                if (speechRecognizer == null) {
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
                    speechRecognizer?.setRecognitionListener(this)
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                }
                speechRecognizer?.startListening(intent)
            } catch (e: Exception) {
                Log.e("WakeWordService", "Error starting listening", e)
            }
        }
    }

    private fun stopListening() {
        mainHandler.post {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID, "Wake Word Service",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(serviceChannel)
        }
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("$assistantName is Active")
            .setContentText("Listening for: \"$wakeWord\"")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        loadSettings()
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(1, createNotification())
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        unregisterReceiver(receiver)
        speechRecognizer?.destroy()
        super.onDestroy()
    }

    override fun onResults(results: Bundle?) {
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        matches?.forEach { text ->
            val query = text.lowercase()
            val activation = wakeWord.lowercase()
            
            if (query.contains(activation)) {
                Log.d("WakeWordService", "Wake word detected: $query")
                val intent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra("START_LISTENING", true)
                }
                startActivity(intent)
            }
        }
        if (!isPaused) startListening()
    }

    override fun onError(error: Int) {
        if (!isPaused) startListening()
    }

    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onPartialResults(partialResults: Bundle?) {}
    override fun onEvent(eventType: Int, params: Bundle?) {}
}
