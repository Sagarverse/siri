package com.example.siri

import android.Manifest
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.speech.SpeechRecognizer
import android.view.LayoutInflater
import android.view.View
import android.view.animation.*
import android.view.inputmethod.InputMethodManager
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.siri.databinding.ActivityMainBinding
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var voiceManager: VoiceManager
    private var aiManager: AIManager? = null
    private lateinit var commandProcessor: CommandProcessor
    private lateinit var messageManager: MessageManager
    private lateinit var taskManager: TaskManager
    
    private var assistantName = "Siri"
    private var currentTimer: CountDownTimer? = null

    private val permissions = arrayOf(
        Manifest.permission.RECORD_AUDIO, Manifest.permission.SEND_SMS,
        Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS,
        Manifest.permission.READ_CONTACTS, Manifest.permission.SET_ALARM,
        Manifest.permission.MODIFY_AUDIO_SETTINGS, Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_ADMIN,
        Manifest.permission.ACCESS_WIFI_STATE, Manifest.permission.CHANGE_WIFI_STATE,
        Manifest.permission.POST_NOTIFICATIONS,
        Manifest.permission.CAMERA,
        Manifest.permission.CALL_PHONE,
        Manifest.permission.ACCESS_FINE_LOCATION
    )

    private val PERMISSION_REQUEST_CODE = 101

    private val shortcutLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val command = result.data?.getStringExtra("EXECUTE_COMMAND")
            if (!command.isNullOrEmpty()) {
                handleUserCommand(command)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupUI()
        loadSettings()
        initializeManagers()

        if (!checkPermissions()) {
            requestPermissions()
        } else {
            maybeStartWakeWordService()
            checkDeviceAdmin()
        }

        handleIntent(intent)
    }

    private fun setupUI() {
        binding.btnVoiceCard.setOnClickListener {
            voiceManager.stopSpeaking()
            startListening()
        }

        binding.btnMessagesCard.setOnClickListener {
            handleUserCommand("read my messages")
        }

        binding.btnNotesCard.setOnClickListener {
            startActivity(Intent(this, NotesActivity::class.java))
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
            startActivity(Intent(this, NotesActivity::class.java))
        }

        binding.navHome.setOnClickListener {
            shortcutLauncher.launch(Intent(this, ShortcutsActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        loadSettings()
        initializeManagers()
        sendBroadcast(Intent("com.example.siri.PAUSE_LISTENING"))
    }

    override fun onPause() {
        super.onPause()
        sendBroadcast(Intent("com.example.siri.RESUME_LISTENING"))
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
        runOnUiThread {
            showGlowAnimation(true)
            binding.tvStatus.text = "Activated"
            voiceManager.speak("How can I help you?") {
                runOnUiThread {
                    showGlowAnimation(false)
                    startListening()
                }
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
        runOnUiThread {
            binding.tvStatus.text = response.response_text
            showGlowAnimation(true)
            showVisualWidget(response)
        }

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

    private fun showVisualWidget(response: AiResponse) {
        binding.widgetContainer.removeAllViews()
        binding.widgetContainer.visibility = View.VISIBLE
        
        val inflater = LayoutInflater.from(this)
        
        when (response.action) {
            "start_timer" -> {
                val view = inflater.inflate(R.layout.widget_timer, binding.widgetContainer, true)
                val tvCountdown = view.findViewById<TextView>(R.id.tvCountdown)
                val progress = view.findViewById<ProgressBar>(R.id.timerProgress)
                val seconds = response.parameters["seconds"]?.toLongOrNull() ?: 0L
                startVisualTimer(seconds, tvCountdown, progress)
            }
            "get_time" -> {
                val view = inflater.inflate(R.layout.widget_time, binding.widgetContainer, true)
                val tvTime = view.findViewById<TextView>(R.id.tvCurrentTime)
                val sdf = SimpleDateFormat("hh:mm a", Locale.getDefault())
                tvTime.text = sdf.format(Date())
            }
            "get_weather" -> {
                val view = inflater.inflate(R.layout.widget_weather, binding.widgetContainer, true)
                view.findViewById<TextView>(R.id.tvTemperature).text = "24°C"
                view.findViewById<TextView>(R.id.tvCondition).text = "Partly Cloudy"
            }
            "get_battery" -> {
                val view = inflater.inflate(R.layout.widget_battery, binding.widgetContainer, true)
                val level = getBatteryLevel()
                view.findViewById<TextView>(R.id.tvBatteryPercent).text = "$level%"
                view.findViewById<ProgressBar>(R.id.batteryProgress).progress = level
            }
            "set_alarm" -> {
                val view = inflater.inflate(R.layout.widget_time, binding.widgetContainer, true)
                view.findViewById<TextView>(R.id.tvTimeLabel).text = "Alarm Set For"
                view.findViewById<TextView>(R.id.tvCurrentTime).text = response.parameters["time"] ?: "Scheduled"
            }
            "add_note", "remind_me" -> {
                val view = inflater.inflate(R.layout.widget_reminder, binding.widgetContainer, true)
                view.findViewById<TextView>(R.id.tvReminderContent).text = response.parameters["message"] ?: ""
            }
            else -> {
                binding.widgetContainer.visibility = View.GONE
            }
        }
    }

    private fun getBatteryLevel(): Int {
        val batteryStatus: Intent? = IntentFilter(Intent.ACTION_BATTERY_CHANGED).let { filter ->
            baseContext.registerReceiver(null, filter)
        }
        val level: Int = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale: Int = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return (level * 100 / scale.toFloat()).toInt()
    }

    private fun startVisualTimer(seconds: Long, textView: TextView, progress: ProgressBar) {
        currentTimer?.cancel()
        val millis = seconds * 1000
        progress.max = seconds.toInt()
        
        currentTimer = object : CountDownTimer(millis, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                val sec = millisUntilFinished / 1000
                val min = sec / 60
                val s = sec % 60
                textView.text = String.format("%02d:%02d", min, s)
                progress.progress = sec.toInt()
            }

            override fun onFinish() {
                textView.text = "00:00"
                progress.progress = 0
            }
        }.start()
    }

    private fun initializeManagers() {
        val prefs = getSharedPreferences("SagiPrefs", Context.MODE_PRIVATE)
        val apiKey = prefs.getString("gemini_api_key", "") ?: ""
        assistantName = prefs.getString("assistant_name", "Siri") ?: "Siri"

        aiManager = if (apiKey.isNotBlank()) AIManager(apiKey, assistantName) else null
        commandProcessor = CommandProcessor(this)
        messageManager = MessageManager(this)
        taskManager = TaskManager(this)
        
        voiceManager = VoiceManager(
            context = this,
            onResults = { result -> handleUserCommand(result) },
            onError = { error ->
                runOnUiThread {
                    showGlowAnimation(false)
                    binding.statusProgress.visibility = View.INVISIBLE
                    binding.tvStatus.text = "$assistantName is Ready"
                }
            }
        )
    }

    private fun processOffline(input: String): AiResponse? {
        val query = input.lowercase()
        return when {
            query.contains("time") && query.contains("what") -> {
                AiResponse("get_time", emptyMap(), "The time is " + SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date()))
            }
            query.contains("weather") -> {
                AiResponse("get_weather", emptyMap(), "Currently it is 24 degrees and partly cloudy.")
            }
            query.contains("battery") -> {
                AiResponse("get_battery", emptyMap(), "Your battery is at " + getBatteryLevel() + " percent.")
            }
            query.contains("open") && query.contains("youtube") && query.contains("search") -> {
                val song = if (query.contains("search")) query.substringAfter("search").trim() else ""
                AiResponse("play_music", mapOf("query" to song), "Searching for $song on YouTube.")
            }
            query.contains("open") && query.contains("whatsapp") && query.contains("send") -> {
                val name = query.substringAfter("to").trim()
                val msg = query.substringAfter("send").substringBefore("to").trim()
                val number = messageManager.getContactNumber(name)
                if (number != null) {
                    AiResponse("whatsapp_message", mapOf("number" to number, "message" to msg), "Sending WhatsApp to $name.")
                } else {
                    AiResponse("chat", emptyMap(), "I couldn't find $name.")
                }
            }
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
            query.contains("play") && query.contains("youtube") -> {
                val song = query.substringAfter("play").substringBefore("on youtube").trim()
                AiResponse("play_music", mapOf("query" to song), "Playing $song on YouTube.")
            }
            query.contains("search") -> {
                val searchTerm = query.substringAfter("search").trim()
                AiResponse("search_web", mapOf("query" to searchTerm), "Searching for $searchTerm.")
            }
            query.contains("remind me") -> {
                val msg = query.substringAfter("remind me to").trim()
                AiResponse("add_note", mapOf("message" to msg), "Okay, I'll remind you to $msg.")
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
                startActivity(Intent(this, NotesActivity::class.java))
                AiResponse("chat", emptyMap(), "Opening your notes.")
            }
            (query.contains("lock") || query.contains("switch off")) && query.contains("screen") -> {
                AiResponse("control_device", mapOf("target" to "screen", "value" to "off"), "Okay, locking your screen.")
            }
            query.contains("timer") -> {
                val digits = query.filter { it.isDigit() }
                if (digits.isNotEmpty()) {
                    val minutes = digits.toInt()
                    AiResponse("start_timer", mapOf("seconds" to (minutes * 60).toString(), "message" to "$minutes min timer"), "Setting a timer for $minutes minutes.")
                } else null
            }
            query.contains("wifi") -> {
                AiResponse("control_device", mapOf("target" to "wifi", "value" to "panel"), "Opening Wi-Fi settings.")
            }
            query.contains("bluetooth") -> {
                AiResponse("control_device", mapOf("target" to "bluetooth", "value" to "panel"), "Opening Bluetooth settings.")
            }
            query.contains("volume") && (query.contains("up") || query.contains("increase")) -> {
                AiResponse("control_device", mapOf("target" to "volume", "value" to "up"), "Increasing volume")
            }
            query.contains("volume") && (query.contains("down") || query.contains("decrease")) -> {
                AiResponse("control_device", mapOf("target" to "volume", "value" to "down"), "Decreasing volume")
            }
            query.contains("flashlight") && (query.contains("on") || query.contains("turn on")) -> {
                AiResponse("control_device", mapOf("target" to "flashlight", "value" to "on"), "Flashlight turned on")
            }
            query.contains("flashlight") && (query.contains("off") || query.contains("turn off")) -> {
                AiResponse("control_device", mapOf("target" to "flashlight", "value" to "off"), "Flashlight turned off")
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
                putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Siri needs this to lock your screen on command.")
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
        assistantName = prefs.getString("assistant_name", "Siri") ?: "Siri"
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
        currentTimer?.cancel()
        if (::voiceManager.isInitialized) voiceManager.destroy()
        super.onDestroy()
    }
}
