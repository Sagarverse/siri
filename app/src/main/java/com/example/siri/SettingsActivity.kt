package com.example.siri

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.siri.databinding.ActivitySettingsBinding
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "Settings"

        loadSettings()

        binding.btnSave.setOnClickListener {
            saveSettings()
        }

        binding.btnDeviceAdmin.setOnClickListener {
            checkDeviceAdmin()
        }

        binding.btnVerifyApi.setOnClickListener {
            verifyApiKey()
        }

        binding.btnClearApi.setOnClickListener {
            binding.etApiKey.text?.clear()
            binding.tvApiStatus.text = "Status: Cleared"
            binding.tvApiStatus.setTextColor(getColor(android.R.color.darker_gray))
        }
    }

    private fun loadSettings() {
        val prefs = getSharedPreferences("SagiPrefs", Context.MODE_PRIVATE)
        binding.etAssistantName.setText(prefs.getString("assistant_name", "Siri"))
        binding.etWakeWord.setText(prefs.getString("wake_word", "Hey Siri"))
        binding.etApiKey.setText(prefs.getString("gemini_api_key", ""))
        binding.sliderSpeechRate.value = prefs.getFloat("speech_rate", 0.9f)
        binding.switchBackgroundListening.isChecked = prefs.getBoolean("background_listening", true)
        
        if (!binding.etApiKey.text.isNullOrBlank()) {
            binding.tvApiStatus.text = "Status: Key Present"
        }
    }

    private fun verifyApiKey() {
        val key = binding.etApiKey.text.toString().trim()
        if (key.isEmpty()) {
            Toast.makeText(this, "Please enter a key first", Toast.LENGTH_SHORT).show()
            return
        }

        binding.tvApiStatus.text = "Status: Verifying..."
        binding.tvApiStatus.setTextColor(getColor(android.R.color.holo_blue_bright))

        lifecycleScope.launch {
            try {
                val tempAi = AIManager(key, "Siri")
                val response = tempAi.getResponse("Hello")
                if (response.response_text.isNotEmpty()) {
                    binding.tvApiStatus.text = "Status: Verified ✅"
                    binding.tvApiStatus.setTextColor(getColor(android.R.color.holo_green_light))
                }
            } catch (e: Exception) {
                binding.tvApiStatus.text = "Status: Invalid Key ❌"
                binding.tvApiStatus.setTextColor(getColor(android.R.color.holo_red_light))
            }
        }
    }

    private fun saveSettings() {
        val name = binding.etAssistantName.text.toString().trim()
        val wakeWord = binding.etWakeWord.text.toString().trim()
        val apiKey = binding.etApiKey.text.toString().trim()
        val speechRate = binding.sliderSpeechRate.value
        val backgroundListening = binding.switchBackgroundListening.isChecked

        if (name.isEmpty() || wakeWord.isEmpty()) {
            Toast.makeText(this, "Name and Wake Word cannot be empty", Toast.LENGTH_SHORT).show()
            return
        }

        val prefs = getSharedPreferences("SagiPrefs", Context.MODE_PRIVATE).edit()
        prefs.putString("assistant_name", name)
        prefs.putString("wake_word", wakeWord)
        prefs.putString("gemini_api_key", apiKey)
        prefs.putFloat("speech_rate", speechRate)
        prefs.putBoolean("background_listening", backgroundListening)
        prefs.apply()

        Toast.makeText(this, "Settings Saved!", Toast.LENGTH_SHORT).show()
        
        // Restart or stop background service based on setting
        val serviceIntent = Intent(this, WakeWordService::class.java)
        if (backgroundListening) {
            stopService(serviceIntent)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
        } else {
            stopService(serviceIntent)
        }
        
        finish()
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
        } else {
            Toast.makeText(this, "Device Admin is already active", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}
