package com.example.siri

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.SpeechRecognizer
import android.view.View
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.view.animation.ScaleAnimation
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.siri.databinding.ActivityMainBinding
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var voiceManager: VoiceManager
    private var aiManager: AIManager? = null
    private lateinit var commandProcessor: CommandProcessor
    private lateinit var messageManager: MessageManager
    private lateinit var taskManager: TaskManager
    private var assistantName = "Nova"

    private val permissions = arrayOf(
        Manifest.permission.RECORD_AUDIO, Manifest.permission.SEND_SMS,
        Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS,
        Manifest.permission.READ_CONTACTS, Manifest.permission.SET_ALARM,
        Manifest.permission.MODIFY_AUDIO_SETTINGS, Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_ADMIN,
        Manifest.permission.ACCESS_WIFI_STATE, Manifest.permission.CHANGE_WIFI_STATE,
        Manifest.permission.POST_NOTIFICATIONS,
        Manifest.permission.CAMERA,
        Manifest.permission.CALL_PHONE
    )

    private val PERMISSION_REQUEST_CODE = 101

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        loadSettings()
        initializeManagers()

        if (!checkPermissions()) {
            requestPermissions()
        } else {
            maybeStartWakeWordService()
            checkDeviceAdmin()
        }

        binding.btnVoiceCard.setOnClickListener {
            voiceManager.stopSpeaking()
            startListening()
        }

        binding.btnMessagesCard.setOnClickListener {
            handleUserCommand("read my messages")
        }

        binding.btnNotesCard.setOnClickListener {
            handleUserCommand("show my notes")
        }

        binding.btnSend.setOnClickListener {
            val command = binding.etCommand.text.toString().trim()
            if (command.isNotEmpty()) {
                handleUserCommand(command)
                binding.etCommand.text?.clear()
                hideKeyboard()
            }
        }

        binding.navSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.navAnalytics.setOnClickListener {
            startActivity(Intent(this, InstructionsActivity::class.java))
        }

        binding.navNotes.setOnClickListener {
            handleUserCommand("show my notes")
        }

        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        loadSettings()
        initializeManagers()
        maybeStartWakeWordService()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra("START_LISTENING", false) == true) {
            voiceManager.stopSpeaking()
            startNovaActivation()
        }
    }

    private fun startNovaActivation() {
        showGlowAnimation(true)
        binding.tvStatus.text = "Activated"
        voiceManager.speak("How can I help you?") {
            runOnUiThread {
                showGlowAnimation(false)
                startListening()
            }
        }
    }

    private fun startListening() {
        if (::voiceManager.isInitialized) {
            voiceManager.startListening()
            binding.tvStatus.text = "Listening..."
            binding.statusProgress.visibility = View.VISIBLE
        }
    }

    private fun handleUserCommand(input: String) {
        binding.tvTranscription.text = input
        binding.statusProgress.visibility = View.INVISIBLE
        
        val offlineResponse = processOffline(input)
        if (offlineResponse != null) {
            executeResponse(offlineResponse)
            return
        }

        if (aiManager != null) {
            binding.tvStatus.text = "Thinking..."
            lifecycleScope.launch {
                val response = aiManager!!.getResponse(input)
                executeResponse(response)
            }
        } else {
            binding.tvStatus.text = "Gemini API key not set."
            val msg = "I heard you say $input, but I need an API key to handle that request."
            executeResponse(AiResponse("chat", emptyMap(), msg))
        }
    }

    private fun executeResponse(response: AiResponse) {
        binding.tvStatus.text = response.response_text
        showGlowAnimation(true)
        voiceManager.speak(response.response_text) {
            runOnUiThread {
                showGlowAnimation(false)
                commandProcessor.processCommand(response) { dynamicText ->
                    runOnUiThread {
                        binding.tvStatus.text = dynamicText
                        voiceManager.speak(dynamicText)
                    }
                }
            }
        }
    }

    private fun initializeManagers() {
        val prefs = getSharedPreferences("SagiPrefs", Context.MODE_PRIVATE)
        val apiKey = prefs.getString("gemini_api_key", "") ?: ""
        assistantName = prefs.getString("assistant_name", "Nova") ?: "Nova"

        aiManager = if (apiKey.isNotBlank()) AIManager(apiKey, assistantName) else null
        commandProcessor = CommandProcessor(this)
        messageManager = MessageManager(this)
        taskManager = TaskManager(this)
        
        voiceManager = VoiceManager(
            context = this,
            onResults = { result -> handleUserCommand(result) },
            onError = { error ->
                showGlowAnimation(false)
                binding.statusProgress.visibility = View.INVISIBLE
                binding.tvStatus.text = "$assistantName is Ready"
            }
        )
    }

    private fun processOffline(input: String): AiResponse? {
        val query = input.lowercase()
        return when {
            query.contains("open") -> {
                val app = query.substringAfter("open").trim()
                AiResponse("open_app", mapOf("app" to app), "Sure, opening $app")
            }
            query.contains("read") && (query.contains("message") || query.contains("sms")) -> {
                AiResponse("read_sms", emptyMap(), "Let me check your messages.")
            }
            query.contains("call") -> {
                val name = query.substringAfter("call").trim()
                val number = messageManager.getContactNumber(name)
                if (number != null) {
                    AiResponse("make_call", mapOf("number" to number), "Calling $name.")
                } else {
                    AiResponse("chat", emptyMap(), "I couldn't find a contact named $name.")
                }
            }
            query.contains("whatsapp") -> {
                val name = query.substringAfter("whatsapp").trim()
                val number = messageManager.getContactNumber(name)
                if (number != null) {
                    AiResponse("whatsapp_message", mapOf("number" to number, "message" to "Hi"), "Opening WhatsApp for $name.")
                } else {
                    AiResponse("chat", emptyMap(), "I couldn't find $name in your contacts.")
                }
            }
            query.contains("play") && query.contains("youtube") -> {
                val song = query.substringAfter("play").substringBefore("on youtube").trim()
                AiResponse("play_music", mapOf("query" to song), "Playing $song on YouTube.")
            }
            query.contains("search") -> {
                val searchTerm = query.substringAfter("search").trim()
                AiResponse("search_web", mapOf("query" to searchTerm), "Searching for $searchTerm.")
            }
            query.contains("add note") || query.contains("take a note") -> {
                val note = query.substringAfter("note").trim()
                if (note.isNotEmpty()) {
                    AiResponse("add_note", mapOf("message" to note), "Note saved: $note")
                } else {
                    AiResponse("chat", emptyMap(), "What would you like the note to say?")
                }
            }
            query.contains("show") && query.contains("notes") -> {
                lifecycleScope.launch {
                    val notes = taskManager.getAllNotes()
                    val result = if (notes.isEmpty()) "You have no notes." else "Your notes are: " + notes.joinToString { it.content }
                    runOnUiThread {
                        binding.tvStatus.text = result
                        voiceManager.speak(result)
                    }
                }
                AiResponse("chat", emptyMap(), "Checking your notes...")
            }
            (query.contains("lock") || query.contains("switch off")) && query.contains("screen") -> {
                AiResponse("control_device", mapOf("target" to "screen", "value" to "off"), "Okay, locking your screen.")
            }
            query.contains("power off") || query.contains("switch off my phone") -> {
                AiResponse("chat", emptyMap(), "Android doesn't allow me to power off your phone for security, but I can lock the screen for you.")
            }
            query.contains("timer") -> {
                val digits = query.filter { it.isDigit() }
                if (digits.isNotEmpty()) {
                    val minutes = digits.toInt()
                    AiResponse("start_timer", mapOf("seconds" to (minutes * 60).toString(), "message" to "$minutes min timer"), "Setting a timer for $minutes minutes.")
                } else null
            }
            query.contains("wifi") && (query.contains("on") || query.contains("turn on")) -> {
                AiResponse("control_device", mapOf("target" to "wifi", "value" to "on"), "Turning on Wi-Fi")
            }
            query.contains("wifi") && (query.contains("off") || query.contains("turn off")) -> {
                AiResponse("control_device", mapOf("target" to "wifi", "value" to "off"), "Turning off Wi-Fi")
            }
            query.contains("bluetooth") && (query.contains("on") || query.contains("turn on")) -> {
                AiResponse("control_device", mapOf("target" to "bluetooth", "value" to "on"), "Turning on Bluetooth")
            }
            query.contains("bluetooth") && (query.contains("off") || query.contains("turn off")) -> {
                AiResponse("control_device", mapOf("target" to "bluetooth", "value" to "off"), "Turning off Bluetooth")
            }
            query.contains("volume") && (query.contains("up") || query.contains("increase")) -> {
                AiResponse("control_device", mapOf("target" to "volume", "value" to "up"), "Increasing volume")
            }
            query.contains("volume") && (query.contains("down") || query.contains("decrease")) -> {
                AiResponse("control_device", mapOf("target" to "volume", "value" to "down"), "Decreasing volume")
            }
            query.contains("volume") && query.contains("max") -> {
                AiResponse("control_device", mapOf("target" to "volume", "value" to "max"), "Setting volume to maximum")
            }
            query.contains("volume") && query.contains("min") -> {
                AiResponse("control_device", mapOf("target" to "volume", "value" to "min"), "Muting volume")
            }
            query.contains("flashlight") && (query.contains("on") || query.contains("turn on")) -> {
                AiResponse("control_device", mapOf("target" to "flashlight", "value" to "on"), "Flashlight turned on")
            }
            query.contains("flashlight") && (query.contains("off") || query.contains("turn off")) -> {
                AiResponse("control_device", mapOf("target" to "flashlight", "value" to "off"), "Flashlight turned off")
            }
            query.contains("brightness") && query.contains("max") -> {
                AiResponse("control_device", mapOf("target" to "brightness", "value" to "max"), "Setting brightness to maximum")
            }
            query.contains("brightness") && query.contains("min") -> {
                AiResponse("control_device", mapOf("target" to "brightness", "value" to "min"), "Setting brightness to minimum")
            }
            query.contains("do not disturb") || query.contains("dnd") -> {
                val value = if (query.contains("on") || query.contains("enable")) "on" else "off"
                AiResponse("control_device", mapOf("target" to "dnd", "value" to value), "Do not disturb is now $value")
            }
            else -> null
        }
    }

    private fun showGlowAnimation(show: Boolean) {
        if (show) {
            binding.novaGlowBar.visibility = View.VISIBLE
            val anim = ScaleAnimation(0.1f, 1.0f, 1.0f, 1.0f, Animation.RELATIVE_TO_SELF, 0.5f, Animation.RELATIVE_TO_SELF, 0.5f)
            anim.duration = 400
            binding.novaGlowBar.startAnimation(anim)
        } else {
            val anim = AlphaAnimation(1.0f, 0.0f)
            anim.duration = 400
            anim.setAnimationListener(object : Animation.AnimationListener {
                override fun onAnimationStart(a: Animation?) {}
                override fun onAnimationRepeat(a: Animation?) {}
                override fun onAnimationEnd(a: Animation?) {
                    binding.novaGlowBar.visibility = View.INVISIBLE
                }
            })
            binding.novaGlowBar.startAnimation(anim)
        }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        if (currentFocus != null) {
            imm.hideSoftInputFromWindow(currentFocus!!.windowToken, 0)
        }
    }

    private fun checkDeviceAdmin() {
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(this, AppDeviceAdminReceiver::class.java)
        if (!dpm.isAdminActive(adminComponent)) {
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Nova needs this to lock your screen on command.")
            }
            startActivity(intent)
        }
    }

    private fun maybeStartWakeWordService() {
        val prefs = getSharedPreferences("SagiPrefs", Context.MODE_PRIVATE)
        val backgroundListening = prefs.getBoolean("background_listening", true)
        val serviceIntent = Intent(this, WakeWordService::class.java)
        
        if (backgroundListening) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
        } else {
            stopService(serviceIntent)
        }
    }

    private fun checkPermissions(): Boolean {
        return permissions.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }
    }

    private fun requestPermissions() {
        ActivityCompat.requestPermissions(this, permissions, PERMISSION_REQUEST_CODE)
    }

    private fun loadSettings() {
        val prefs = getSharedPreferences("SagiPrefs", Context.MODE_PRIVATE)
        assistantName = prefs.getString("assistant_name", "Nova") ?: "Nova"
        binding.tvHeader.text = "My $assistantName"
        binding.tvStatus.text = "$assistantName is Ready"
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
            maybeStartWakeWordService()
            checkDeviceAdmin()
        }
    }

    override fun onDestroy() {
        if (::voiceManager.isInitialized) voiceManager.destroy()
        super.onDestroy()
    }
}
